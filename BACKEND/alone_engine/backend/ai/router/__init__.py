"""
ALONE Model Router Package
==========================
Exposes routing components:
- ModelRouter, get_model_router
- ModelRegistry, get_model_registry
- RoutingPolicy, RouteSelection
- CapabilityResolver, CapabilityRequirements, LatencyTier, ComplexityTier
"""

from backend.ai.router.model_router import ModelRouter, get_model_router
from backend.ai.router.model_registry import ModelRegistry, get_model_registry
from backend.ai.router.routing_policy import RoutingPolicy, RouteSelection, TaskType
from backend.ai.router.capability_resolver import (

    CapabilityResolver,
    CapabilityRequirements,
    LatencyTier,
    ComplexityTier,
)

__all__ = [
    "ModelRouter",
    "get_model_router",
    "ModelRegistry",
    "get_model_registry",
    "RoutingPolicy",
    "RouteSelection",
    "CapabilityResolver",
    "CapabilityRequirements",
    "LatencyTier",
    "ComplexityTier",
]
