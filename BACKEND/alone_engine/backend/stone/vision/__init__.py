"""
Stone 4.0 - Vision & Screen Understanding Engine
================================================
Gives Stone the ability to perceive, analyze, ground, and safely interact
with Android screen interfaces without vendor lock-in or prompt injection vulnerabilities.
"""

from backend.stone.vision.models import (
    UIElement,
    ScreenContext,
    VisualRegion,
    VisualAction,
    VisionSession,
    ScreenDiff
)
from backend.stone.vision.service import StoneVisionService, stone_vision_service
from backend.stone.vision.analyzer import ScreenAnalyzer
from backend.stone.vision.grounding import VisualGroundingEngine
from backend.stone.vision.privacy import ScreenPrivacyManager
from backend.stone.vision.sanitizer import ScreenSanitizer
from backend.stone.vision.permissions import VisionPermissionManager
from backend.stone.vision.coordinate_mapper import CoordinateMapper
from backend.stone.vision.cache import ScreenCacheManager

__all__ = [
    "UIElement",
    "ScreenContext",
    "VisualRegion",
    "VisualAction",
    "VisionSession",
    "ScreenDiff",
    "StoneVisionService",
    "stone_vision_service",
    "ScreenAnalyzer",
    "VisualGroundingEngine",
    "ScreenPrivacyManager",
    "ScreenSanitizer",
    "VisionPermissionManager",
    "CoordinateMapper",
    "ScreenCacheManager"
]
