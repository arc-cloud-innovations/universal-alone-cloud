"""Backend API Package."""
from backend.api.routes import router
from backend.api.ai_routes import router as ai_router

__all__ = ["router", "ai_router"]
