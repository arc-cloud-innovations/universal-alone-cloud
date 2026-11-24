"""STONE 1.0 Cognitive Client for ALONE.
Provides local reasoning, research intelligence, and search synthesis.
Strictly zero external LLM dependencies (No Mistral, Ollama, OpenAI, Gemini).
"""

from typing import Dict, Any, List, Optional
import os
import logging
from stone.research.researcher import StoneResearcher
from stone.model.stone_model import StoneModel
from stone.model.config import StoneConfig
from stone.model.generation import StoneGenerator
from stone.tokenizer.stone_tokenizer import StoneTokenizer

logger = logging.getLogger(__name__)

STONE_MODEL_NAME = "Stone 1.0"
FAST_MODEL = "Stone-1.0-Fast"
REASONING_MODEL = "Stone-1.0-Research"


class StoneClient:
    """Stone 1.0 Intelligence Client providing synthesis and research capabilities."""

    def __init__(self):
        self.researcher = StoneResearcher()
        self._model: Optional[StoneModel] = None
        self._tokenizer: Optional[StoneTokenizer] = None

    def _get_model(self) -> Optional[StoneModel]:
        if self._model is None:
            ckpt_path = os.environ.get("STONE_CHECKPOINT_PATH", "checkpoints/stone_final.pt")
            if os.path.exists(ckpt_path):
                import torch
                ckpt = torch.load(ckpt_path, map_location="cpu")
                cfg = StoneConfig(**ckpt.get("config", {}))
                self._model = StoneModel(cfg)
                self._model.load_state_dict(ckpt["model_state_dict"])
                self._model.eval()
        return self._model

    def _get_tokenizer(self) -> StoneTokenizer:
        if self._tokenizer is None:
            tok_path = os.environ.get("STONE_TOKENIZER_PATH", "stone_tokenizer.json")
            if os.path.exists(tok_path):
                self._tokenizer = StoneTokenizer.load(tok_path)
            else:
                self._tokenizer = StoneTokenizer()
        return self._tokenizer

    def complete(self, prompt: str, temperature: float = 0.3, max_tokens: int = 500) -> str:
        """Completes prompt using Stone Foundation Model or Stone Research synthesis."""
        model = self._get_model()
        if model is not None:
            tokenizer = self._get_tokenizer()
            generator = StoneGenerator(model, tokenizer)
            return generator.generate(prompt, max_new_tokens=max_tokens, temperature=temperature)

        # Use Stone Research Engine if it's an inquiry
        res = self.researcher.fast_search(prompt)
        return res.get("response", "Stone 1.0 processed query.")

    async def generate_chat(self, messages: List[Dict[str, str]], **kwargs) -> Dict[str, Any]:
        """Asynchronously executes cognitive reasoning and research."""
        user_query = ""
        for m in reversed(messages):
            if m.get("role") == "user":
                user_query = m.get("content", "")
                break

        res = self.researcher.execute_research(user_query, mode="deep")
        return {
            "choices": [
                {
                    "message": {
                        "content": res.get("response", ""),
                        "role": "assistant",
                    }
                }
            ],
            "metrics": res.get("metrics", {}),
            "sources": res.get("sources", []),
        }

    def generate_chat_sync(self, messages: List[Dict[str, str]], **kwargs) -> Dict[str, Any]:
        """Synchronously executes cognitive reasoning and research."""
        user_query = ""
        for m in reversed(messages):
            if m.get("role") == "user":
                user_query = m.get("content", "")
                break

        res = self.researcher.execute_research(user_query, mode="deep")
        return {
            "choices": [
                {
                    "message": {
                        "content": res.get("response", ""),
                        "role": "assistant",
                    }
                }
            ],
            "metrics": res.get("metrics", {}),
            "sources": res.get("sources", []),
        }


stone_client = StoneClient()


def get_stone_client() -> StoneClient:
    return stone_client
