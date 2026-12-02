"""
ALONE Base Provider Interface
=============================
Defines the uniform provider abstraction for local and cloud LLM engines.
Any model backend (Ollama, Mistral, OpenAI, Claude, etc.) must implement
this abstract contract.
"""

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from enum import Enum
from typing import Dict, Any, List, Optional, AsyncIterator


class ModelCapability(str, Enum):
    """Capabilities supported by language models."""
    CHAT = "chat"
    PLANNING = "planning"
    REASONING = "reasoning"
    TOOL_CALLING = "tool_calling"
    TOOL_USE = "tool_calling"
    CODING = "coding"
    CODE = "coding"
    VISION = "vision"
    STREAMING = "streaming"


@dataclass
class ModelInfo:
    """Metadata describing a specific model."""
    name: str
    provider: str
    capabilities: List[ModelCapability] = field(default_factory=list)
    context_window: int = 4096
    context_length: int = 4096
    is_local: bool = True
    parameters: Optional[str] = None
    description: str = ""

    def __post_init__(self):
        if self.context_length != 4096 and self.context_window == 4096:
            self.context_window = self.context_length
        elif self.context_window != 4096 and self.context_length == 4096:
            self.context_length = self.context_window


@dataclass
class ModelResponse:
    """Normalized response returned by any LLM provider."""
    content: str
    model: str = ""
    provider: str = ""
    model_name: str = ""
    provider_name: str = ""
    latency_ms: float = 0.0
    finish_reason: str = "stop"
    usage: Dict[str, int] = field(default_factory=dict)
    raw_response: Optional[Dict[str, Any]] = None
    metadata: Dict[str, Any] = field(default_factory=dict)

    def __post_init__(self):
        if not self.model and self.model_name:
            self.model = self.model_name
        elif not self.model_name and self.model:
            self.model_name = self.model
        if not self.provider and self.provider_name:
            self.provider = self.provider_name
        elif not self.provider_name and self.provider:
            self.provider_name = self.provider


@dataclass
class ProviderHealth:
    """Health check status for a provider."""
    is_healthy: bool = False
    healthy: bool = False
    provider: str = ""
    provider_name: str = ""
    latency_ms: float = 0.0
    available_models: List[str] = field(default_factory=list)
    error_message: Optional[str] = None

    def __post_init__(self):
        if self.healthy and not self.is_healthy:
            self.is_healthy = self.healthy
        elif self.is_healthy and not self.healthy:
            self.healthy = self.is_healthy
        if self.provider_name and not self.provider:
            self.provider = self.provider_name
        elif self.provider and not self.provider_name:
            self.provider_name = self.provider


class ProviderError(Exception):
    """Base exception for provider failures."""
    def __init__(self, message: str, provider: str, status_code: Optional[int] = None):
        super().__init__(f"[{provider}] {message}")
        self.provider = provider
        self.status_code = status_code


class ProviderConnectionError(ProviderError):
    """Raised when the provider endpoint cannot be reached."""
    pass


class ModelNotFoundError(ProviderError):
    """Raised when the requested model is not found on the provider."""
    pass


class ProviderTimeoutError(ProviderError):
    """Raised when the request exceeds the timeout deadline."""
    pass


class BaseProvider(ABC):
    """Abstract Base Class for all AI model providers in ALONE."""

    def __init__(
        self,
        name: str,
        is_local: bool = True,
        default_model: str = "",
        timeout: float = 30.0,
    ):
        self.name = name
        self.is_local = is_local
        self.default_model = default_model
        self.timeout = timeout

    @abstractmethod
    async def generate(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        model: Optional[str] = None,
        system: Optional[str] = None,
        temperature: float = 0.2,
        max_tokens: int = 1024,
        response_format: Optional[Dict[str, Any]] = None,
        **kwargs
    ) -> ModelResponse:
        """Asynchronously executes a prompt or chat turn and returns a ModelResponse."""
        pass

    @abstractmethod
    async def stream(
        self,
        prompt: str,
        messages: Optional[List[Dict[str, str]]] = None,
        model: Optional[str] = None,
        system: Optional[str] = None,
        temperature: float = 0.2,
        max_tokens: int = 1024,
        **kwargs
    ) -> AsyncIterator[str]:
        """Asynchronously streams chunks of text output."""
        pass

    @abstractmethod
    async def health_check(self) -> ProviderHealth:
        """Inspects connection and lists available models."""
        pass

    @abstractmethod
    def get_model_info(self, model: Optional[str] = None) -> ModelInfo:
        """Returns metadata for the requested model."""
        pass

    async def aclose(self) -> None:
        """Gracefully releases any active HTTP connections or resources."""
        pass
