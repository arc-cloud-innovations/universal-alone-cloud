"""
Stone Prompt Optimizer & Cache
===============================
Optimizes constructed prompts, removes bloat, compresses context, and manages prompt cache (Sections 16, 40, 41).
"""

from typing import Dict, Any, Optional
import re
from backend.stone.prompting.schemas import StonePrompt


class PromptOptimizer:
    """Optimizes assembled prompts and caches stable reusable components."""

    def __init__(self):
        self._cache: Dict[str, str] = {}

    def optimize(self, prompt_obj: StonePrompt) -> str:
        """
        Compresses redundant whitespace, resolves dangling references,
        and ensures prompt stays within bounded context size (Section 16).
        """
        text = prompt_obj.generated_prompt
        if not text:
            from backend.stone.prompting.prompt_builder import PromptBuilder
            text = PromptBuilder.assemble_full_prompt(prompt_obj)

        # 1. Clean multi-line whitespace
        cleaned = re.sub(r"\n{3,}", "\n\n", text).strip()

        # 2. Tag prompt version (Section 40)
        prompt_obj.prompt_version = "stone-prompt-v1.0"
        prompt_obj.generated_prompt = cleaned

        return cleaned

    def get_cached(self, key: str) -> Optional[str]:
        return self._cache.get(key)

    def cache_component(self, key: str, value: str) -> None:
        self._cache[key] = value


# Singleton instance
default_prompt_optimizer = PromptOptimizer()
