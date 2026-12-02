"""Vision Providers module."""
from backend.stone.vision.providers.base import VisionProvider, TextDetectionProvider
from backend.stone.vision.providers.local import LocalVisionProvider, LocalTextDetectionProvider
from backend.stone.vision.providers.remote import RemoteVisionProvider

__all__ = [
    "VisionProvider",
    "TextDetectionProvider",
    "LocalVisionProvider",
    "LocalTextDetectionProvider",
    "RemoteVisionProvider"
]
