"""ALONE Model Router — Powered by STONE 1.0.
Central routing intelligence for the ALONE AI Assistant.
Resolves incoming requests to STONE 1.0 Foundation Model or Research Intelligence.
Zero external LLM dependencies.
"""

from typing import Dict, Any, List, Optional, Union
from backend.ai.router.capability_resolver import CapabilityResolver
from backend.ai.router.routing_policy import RoutingPolicy, RouteSelection, TaskType
from backend.ai.router.model_registry import ModelRegistry, get_model_registry
from backend.ai.providers.base_provider import (
    BaseProvider,
    ModelResponse,
    ProviderHealth,
)
from app.ai.stone_client import StoneClient, get_stone_client
from app.utils.logger import get_logger

logger = get_logger("ai.router.model_router")


class StoneRouterProvider(BaseProvider):
    """Bridge BaseProvider executing through Stone 1.0 Client."""

    def __init__(self, name: str = "stone"):
        super().__init__(name=name, default_model="stone-1.0")
        self.client = get_stone_client()

    async def generate(self, prompt: str, **kwargs) -> ModelResponse:
        chat_res = await self.client.generate_chat([{"role": "user", "content": prompt}], **kwargs)
        content = chat_res["choices"][0]["message"]["content"]
        return ModelResponse(
            content=content,
            provider_name=self.name,
            model_name=kwargs.get("model", self.default_model),
        )

    async def health_check(self) -> ProviderHealth:
        return ProviderHealth(
            healthy=True,
            is_healthy=True,
            provider_name=self.name,
            provider=self.name,
        )

    async def stream(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        model: Optional[str] = None,
        system: Optional[str] = None,
        temperature: float = 0.2,
        max_tokens: int = 1024,
        **kwargs
    ):
        res = await self.generate(
            prompt=prompt,
            messages=messages,
            model=model,
            system=system,
            temperature=temperature,
            max_tokens=max_tokens,
            **kwargs
        )
        yield res.content

    def get_model_info(self, model: Optional[str] = None):
        from backend.ai.providers.base_provider import ModelInfo, ModelCapability
        return ModelInfo(
            name=model or self.default_model,
            provider=self.name,
            capabilities=[ModelCapability.CHAT, ModelCapability.PLANNING, ModelCapability.REASONING],
            context_window=8192,
            is_local=True,
            description="Stone 1.0 Autonomous Research and Intelligence Engine"
        )


class ModelRouter:
    """Master Model Router for ALONE STONE 1.0 Platform."""

    def __init__(
        self,
        config: Optional[Any] = None,
        registry: Optional[ModelRegistry] = None,
        policy: Optional[RoutingPolicy] = None,
        resolver: Optional[CapabilityResolver] = None,
    ):
        from backend.ai.config import AIConfig
        self.config = config or AIConfig()
        self.registry = registry or get_model_registry()
        self.policy = policy or RoutingPolicy(
            default_provider="stone",
            fallback_provider="none",
        )
        self.resolver = resolver or CapabilityResolver()
        self._providers: Dict[str, BaseProvider] = {
            "stone": StoneRouterProvider("stone"),
        }

    def register_provider(self, name: str, provider: BaseProvider) -> None:
        self._providers[name.lower()] = provider
        logger.info("Registered provider '%s'", name)

    def get_provider(self, name: str) -> Optional[BaseProvider]:
        return self._providers.get(name.lower())

    def list_providers(self) -> List[str]:
        return list(self._providers.keys())

    async def health_check(self) -> Dict[str, ProviderHealth]:
        results: Dict[str, ProviderHealth] = {}
        for name, provider in self._providers.items():
            try:
                results[name] = await provider.health_check()
            except Exception as e:
                results[name] = ProviderHealth(
                    healthy=False,
                    is_healthy=False,
                    provider_name=name,
                    provider=name,
                    error_message=str(e),
                )
        return results

    async def generate(
        self,
        prompt: str,
        task_type: Union[TaskType, str] = TaskType.CHAT,
        model: Optional[str] = None,
        provider: Optional[str] = None,
        **kwargs
    ) -> ModelResponse:
        target_name = provider.lower() if provider else "stone"
        target_provider = self._providers.get(target_name) or self._providers.get("stone")
        if not target_provider:
            target_provider = StoneRouterProvider("stone")
            self._providers["stone"] = target_provider

        return await target_provider.generate(prompt=prompt, model=model, **kwargs)


_model_router: Optional[ModelRouter] = None


def get_model_router() -> ModelRouter:
    global _model_router
    if _model_router is None:
        _model_router = ModelRouter()
    return _model_router
