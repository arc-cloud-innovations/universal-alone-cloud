"""
ALONE — SparkLLM Client (iFlytek Spark Cognitive Model Integration).
Connects ALONE Assistant and Engine to iFlytek Spark Large Language Models.
Supports OpenAI-compatible MaaS REST API, streaming completions, and fallback handling.
"""

import asyncio
import json
import logging
import os
from typing import Any, AsyncGenerator, Dict, List, Optional

try:
    import httpx
except ImportError:
    httpx = None

logger = logging.getLogger("alone_spark")

SPARK_MODELS = {
    "spark-4.0-ultra": {
        "id": "spark-4.0-ultra",
        "api_model": "4.0Ultra",
        "name": "Spark 4.0 Ultra",
        "provider": "iFlytek Spark",
        "parameters": "Ultra",
        "role": "Cognitive Reasoning & Advanced Problem Solving",
        "context_length": 8192,
    },
    "spark-max-3.5": {
        "id": "spark-max-3.5",
        "api_model": "generalv3.5",
        "name": "Spark Max 3.5",
        "provider": "iFlytek Spark",
        "parameters": "3.5",
        "role": "Rapid Dialogue & Multi-Turn Synthesis",
        "context_length": 8192,
    },
    "spark-pro": {
        "id": "spark-pro",
        "api_model": "generalv3",
        "name": "Spark Pro",
        "provider": "iFlytek Spark",
        "parameters": "Pro",
        "role": "High-Efficiency Task Execution",
        "context_length": 8192,
    },
    "spark-lite": {
        "id": "spark-lite",
        "api_model": "general",
        "name": "Spark Lite",
        "provider": "iFlytek Spark",
        "parameters": "Lite",
        "role": "Low-Latency Instant Voice Completion",
        "context_length": 4096,
    },
}


class SparkLLMClient:
    """Client for iFlytek SparkLLM supporting synchronous and streaming inference."""

    DEFAULT_BASE_URL = "https://maas-api.cn-huabei-1.xf-yun.com/v1"

    @classmethod
    def get_api_key(cls) -> str:
        """Retrieves Spark API key from environment."""
        return (
            os.getenv("SPARK_API_KEY")
            or os.getenv("IFLYTEK_SPARK_API_KEY")
            or os.getenv("SPARKAI_API_KEY")
            or ""
        ).strip()

    @classmethod
    def get_base_url(cls) -> str:
        """Retrieves Spark base URL or default MaaS endpoint."""
        return (
            os.getenv("SPARK_BASE_URL")
            or os.getenv("SPARKAI_BASE_URL")
            or cls.DEFAULT_BASE_URL
        ).strip().rstrip("/")

    @classmethod
    def is_available(cls) -> bool:
        """Checks if SparkLLM credentials are configured."""
        return bool(cls.get_api_key())

    @classmethod
    async def chat_completion(
        cls,
        model_id: str,
        messages: List[Dict[str, str]],
        temperature: float = 0.7,
        max_tokens: int = 1024,
    ) -> Optional[str]:
        """Executes a single non-streaming chat completion with SparkLLM."""
        api_key = cls.get_api_key()
        if not api_key:
            logger.debug("SparkLLM API key not set; skipping live Spark call")
            return None

        if httpx is None:
            logger.warning("httpx is required for SparkLLM integration")
            return None

        model_spec = SPARK_MODELS.get(model_id, SPARK_MODELS["spark-max-3.5"])
        target_model = model_spec["api_model"]
        base_url = cls.get_base_url()

        headers = {
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
        }

        payload = {
            "model": target_model,
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "stream": False,
        }

        try:
            async with httpx.AsyncClient(timeout=30.0) as client:
                resp = await client.post(
                    f"{base_url}/chat/completions",
                    headers=headers,
                    json=payload,
                )
                if resp.status_code == 200:
                    data = resp.json()
                    choices = data.get("choices") or []
                    if choices:
                        return choices[0].get("message", {}).get("content", "").strip()
                else:
                    logger.warning(
                        f"SparkLLM HTTP {resp.status_code}: {resp.text[:200]}"
                    )
        except Exception as e:
            logger.warning(f"SparkLLM API request failed: {e}")

        return None

    @classmethod
    async def stream_chat_completion(
        cls,
        model_id: str,
        messages: List[Dict[str, str]],
        temperature: float = 0.7,
        max_tokens: int = 1024,
    ) -> AsyncGenerator[str, None]:
        """Streams live tokens from SparkLLM."""
        api_key = cls.get_api_key()
        if not api_key:
            logger.debug("SparkLLM API key not configured")
            return

        if httpx is None:
            return

        model_spec = SPARK_MODELS.get(model_id, SPARK_MODELS["spark-max-3.5"])
        target_model = model_spec["api_model"]
        base_url = cls.get_base_url()

        headers = {
            "Authorization": f"Bearer {api_key}",
            "Content-Type": "application/json",
            "Accept": "text/event-stream",
        }

        payload = {
            "model": target_model,
            "messages": messages,
            "temperature": temperature,
            "max_tokens": max_tokens,
            "stream": True,
        }

        try:
            async with httpx.AsyncClient(timeout=45.0) as client:
                async with client.stream(
                    "POST",
                    f"{base_url}/chat/completions",
                    headers=headers,
                    json=payload,
                ) as response:
                    if response.status_code != 200:
                        err_text = await response.aread()
                        logger.warning(
                            f"SparkLLM stream error {response.status_code}: {err_text[:200].decode('utf-8', errors='ignore')}"
                        )
                        return

                    async for line in response.aiter_lines():
                        if not line:
                            continue
                        line = line.strip()
                        if line.startswith("data: "):
                            data_str = line[6:].strip()
                            if data_str == "[DONE]":
                                break
                            try:
                                chunk = json.loads(data_str)
                                choices = chunk.get("choices") or []
                                if choices:
                                    delta = choices[0].get("delta", {})
                                    content = delta.get("content", "")
                                    if content:
                                        yield content
                            except Exception:
                                pass
        except Exception as e:
            logger.warning(f"SparkLLM streaming interrupted: {e}")
