"""
Future Cloud Provider Implementations
====================================
Stubs and factory hooks for OpenAI, Anthropic, Gemini, and other cloud providers.
"""

from typing import Dict, Any, List, Optional, AsyncIterator
from backend.ai.providers.base_provider import (
    BaseProvider,
    ModelInfo,
    ModelResponse,
    ProviderHealth,
    ModelCapability,
    ProviderError
)


class GenericCloudProvider(BaseProvider):
    """Generic cloud provider scaffold for future cloud integrations."""

    def __init__(self, name: str, api_key: Optional[str] = None):
        super().__init__(name=name, is_local=False)
        self.api_key = api_key

    async def generate(self, prompt: str, **kwargs) -> ModelResponse:
        raise ProviderError(f"Provider '{self.name}' is not yet configured.", provider=self.name)

    async def stream(self, prompt: str, **kwargs) -> AsyncIterator[str]:
        raise ProviderError(f"Provider '{self.name}' is not yet configured.", provider=self.name)
        yield ""

    async def health_check(self) -> ProviderHealth:
        return ProviderHealth(is_healthy=False, provider=self.name, error_message="Provider stub only")

    def get_model_info(self, model: Optional[str] = None) -> ModelInfo:
        return ModelInfo(name=model or "default", provider=self.name, capabilities=[ModelCapability.CHAT], is_local=False)
