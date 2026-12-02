"""ALONE Model 1 — Shared Foundation Inference Engine.
Unified inference engine serving both Conversation Intelligence and Reasoning Intelligence.
"""

import time
import math
import json
import urllib.request
import urllib.error
from typing import Dict, Any, Optional, List
import logging

try:
    import torch
    import torch.nn.functional as F
    _HAS_TORCH = True
except ImportError:
    torch = None
    F = None
    _HAS_TORCH = False

from model_1.general_intelligence.foundation.model_loader import FoundationModelLoader
from model_1.general_intelligence.foundation.model_config import FoundationModelConfig

logger = logging.getLogger("ALONE.Model1.InferenceEngine")


def _no_grad_wrapper(func):
    if _HAS_TORCH and torch is not None:
        return torch.no_grad()(func)
    return func


class SharedInferenceEngine:
    """Unified inference engine for ALONE Model 1.
    All intelligence capabilities invoke this shared service.
    """

    def __init__(self, loader: Optional[FoundationModelLoader] = None):
        self.loader = loader or FoundationModelLoader()
        self.config = self.loader.config
        self.tokenizer = self.loader.tokenizer
        self.health_tracker = self.loader.health_tracker

    def _generate_via_remote_provider(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        max_tokens: Optional[int] = None,
        temperature: Optional[float] = None,
        stop_sequences: Optional[List[str]] = None
    ) -> Optional[str]:
        """Invokes the configured shared foundation model provider (e.g. Mistral Codestral)."""
        if not getattr(self.config, "use_remote_foundation", True) or not getattr(self.config, "api_key", ""):
            return None

        # Build messages payload
        if messages:
            chat_msgs = messages
        else:
            chat_msgs = [
                {
                    "role": "system",
                    "content": (
                        "You are ALONE Model 1, an intelligent General Intelligence AI assistant. "
                        "Provide accurate, clear, comprehensive, and well-structured answers in natural markdown."
                    )
                },
                {"role": "user", "content": prompt}
            ]

        req_body = {
            "model": getattr(self.config, "provider_model", "codestral-latest"),
            "messages": chat_msgs,
            "temperature": temperature if temperature is not None else self.config.temperature,
            "max_tokens": max_tokens or self.config.max_tokens,
        }
        if stop_sequences:
            req_body["stop"] = stop_sequences

        headers = {
            "Content-Type": "application/json",
            "Authorization": f"Bearer {self.config.api_key}"
        }

        urls_to_try = [
            getattr(self.config, "api_url", "https://codestral.mistral.ai/v1/chat/completions"),
            "https://codestral.mistral.ai/v1/chat/completions"
        ]

        data_bytes = json.dumps(req_body).encode("utf-8")

        for url in urls_to_try:
            try:
                req = urllib.request.Request(url, data=data_bytes, headers=headers)
                with urllib.request.urlopen(req, timeout=8.0) as resp:
                    if resp.status == 200:
                        res = json.loads(resp.read().decode("utf-8"))
                        choices = res.get("choices", [])
                        if choices:
                            content = choices[0].get("message", {}).get("content", "").strip()
                            if content:
                                return content
            except Exception as e:
                logger.warning("Remote foundation inference failed on %s: %s", url, e)
                continue

        return None

    @_no_grad_wrapper
    def generate(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        max_tokens: Optional[int] = None,
        temperature: Optional[float] = None,
        top_p: Optional[float] = None,
        top_k: Optional[int] = None,
        stop_sequences: Optional[List[str]] = None
    ) -> Dict[str, Any]:
        """Performs inference using the shared foundation model (remote provider or local autoregressive)."""
        start_time = time.time()
        max_tokens = max_tokens or self.config.max_tokens
        temperature = temperature if temperature is not None else self.config.temperature
        top_p = top_p if top_p is not None else self.config.top_p
        top_k = top_k if top_k is not None else self.config.top_k

        # 1. Try Remote Foundation LLM Inference
        remote_text = self._generate_via_remote_provider(
            prompt=prompt,
            messages=messages,
            max_tokens=max_tokens,
            temperature=temperature,
            stop_sequences=stop_sequences
        )
        if remote_text:
            latency_ms = (time.time() - start_time) * 1000
            token_count = len(remote_text.split())
            self.health_tracker.record_inference(
                tokens_generated=token_count,
                latency_ms=latency_ms,
                success=True
            )
            return {
                "generated_text": remote_text,
                "token_count": token_count,
                "prompt_tokens": len(prompt.split()),
                "latency_ms": round(latency_ms, 2),
                "model_id": self.config.model_id,
                "version": self.config.version,
                "status": "SUCCESS"
            }

        # 2. Local Fallback (PyTorch or rule-based)
        try:
            input_ids = self.tokenizer.encode(prompt, add_special_tokens=True)
            if len(input_ids) > self.config.max_context_length:
                input_ids = input_ids[-self.config.max_context_length:]

            generated_ids = []

            if _HAS_TORCH and torch is not None:
                device = self.config.device
                tensor_ids = torch.tensor([input_ids], dtype=torch.long, device=device)
                model = self.loader.model
                model.eval()

                curr_tensor = tensor_ids
                for _ in range(min(max_tokens, 256)):
                    logits = model(curr_tensor)
                    if logits is None:
                        break
                    next_token_logits = logits[:, -1, :].clone()

                    # Apply temperature
                    if temperature > 0:
                        next_token_logits = next_token_logits / temperature
                    
                    # Apply top-k filtering
                    if top_k > 0:
                        v, _ = torch.topk(next_token_logits, min(top_k, next_token_logits.size(-1)))
                        next_token_logits[next_token_logits < v[:, [-1]]] = -float("Inf")

                    # Apply top-p (nucleus) filtering
                    if 0.0 < top_p < 1.0:
                        sorted_logits, sorted_indices = torch.sort(next_token_logits, descending=True)
                        cumulative_probs = torch.cumsum(F.softmax(sorted_logits, dim=-1), dim=-1)
                        sorted_indices_to_remove = cumulative_probs > top_p
                        sorted_indices_to_remove[..., 1:] = sorted_indices_to_remove[..., :-1].clone()
                        sorted_indices_to_remove[..., 0] = 0
                        indices_to_remove = sorted_indices_to_remove.scatter(1, sorted_indices, sorted_indices_to_remove)
                        next_token_logits[indices_to_remove] = -float("Inf")

                    # Sample or greedy
                    if temperature == 0:
                        next_token = torch.argmax(next_token_logits, dim=-1).unsqueeze(-1)
                    else:
                        probs = F.softmax(next_token_logits, dim=-1)
                        next_token = torch.multinomial(probs, num_samples=1)

                    token_id = next_token.item()
                    if token_id == self.tokenizer.eos_token_id:
                        break

                    generated_ids.append(token_id)
                    curr_tensor = torch.cat([curr_tensor, next_token], dim=1)

                    # Check stop sequences
                    curr_text = self.tokenizer.decode(generated_ids)
                    if stop_sequences and any(stop in curr_text for stop in stop_sequences):
                        break

            latency_ms = (time.time() - start_time) * 1000
            generated_text = self.tokenizer.decode(generated_ids)

            self.health_tracker.record_inference(
                tokens_generated=len(generated_ids),
                latency_ms=latency_ms,
                success=True
            )

            return {
                "generated_text": generated_text,
                "token_count": len(generated_ids),
                "prompt_tokens": len(input_ids),
                "latency_ms": round(latency_ms, 2),
                "model_id": self.config.model_id,
                "version": self.config.version,
                "status": "SUCCESS"
            }

        except Exception as e:
            latency_ms = (time.time() - start_time) * 1000
            logger.error("Inference failed: %s", e)
            self.health_tracker.record_inference(
                tokens_generated=0,
                latency_ms=latency_ms,
                success=False,
                error=str(e)
            )
            return {
                "generated_text": "",
                "token_count": 0,
                "prompt_tokens": 0,
                "latency_ms": round(latency_ms, 2),
                "model_id": self.config.model_id,
                "version": self.config.version,
                "status": "ERROR",
                "error": str(e)
            }
