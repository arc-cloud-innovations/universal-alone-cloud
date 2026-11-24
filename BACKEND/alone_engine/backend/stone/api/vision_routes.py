"""
FastAPI REST routes for Stone 4.0 Vision & Screen Understanding.
================================================================
Section 40 Endpoints:
- POST /api/stone/vision/analyze
- POST /api/stone/vision/screen
- POST /api/stone/vision/ground
- POST /api/stone/vision/compare
- GET  /api/stone/vision/context/{session_id}
"""

import logging
from typing import Optional, List, Dict, Any
from fastapi import APIRouter, HTTPException, Path
from pydantic import BaseModel

from backend.stone.vision.models import ScreenContext
from backend.stone.vision.schemas import (
    AnalyzeScreenRequest, AnalyzeScreenResponse,
    ScreenCaptureInput,
    GroundElementRequest, GroundElementResponse,
    CompareScreenRequest, CompareScreenResponse
)
from backend.stone.vision.service import stone_vision_service

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/stone/vision", tags=["stone_vision"])


@router.post("/analyze", response_model=AnalyzeScreenResponse)
async def analyze_screen(req: AnalyzeScreenRequest) -> AnalyzeScreenResponse:
    """Analyzes the Android screen or answers questions regarding the current screen (Section 40)."""
    try:
        return stone_vision_service.analyze(req)
    except Exception as e:
        logger.error(f"Vision analyze error: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Screen analysis failed: {str(e)}")


@router.post("/screen", response_model=ScreenContext)
async def ingest_screen(req: ScreenCaptureInput) -> ScreenContext:
    """Ingests screen hierarchy and capture from the Android device (Section 40)."""
    try:
        session_id = "default_session"
        context = stone_vision_service.ingest_screen(
            session_id=session_id,
            ui_hierarchy=req.ui_hierarchy,
            package_name=req.package_name,
            app_name=req.app_name,
            width=req.width,
            height=req.height,
            orientation=req.orientation
        )
        return context
    except Exception as e:
        logger.error(f"Screen ingestion error: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Screen ingestion failed: {str(e)}")


@router.post("/ground", response_model=GroundElementResponse)
async def ground_element(req: GroundElementRequest) -> GroundElementResponse:
    """Grounds a natural-language query to an interactive UI element on screen (Section 40)."""
    try:
        return stone_vision_service.ground(req)
    except Exception as e:
        logger.error(f"Vision grounding error: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Visual grounding failed: {str(e)}")


@router.post("/compare", response_model=CompareScreenResponse)
async def compare_screens(req: CompareScreenRequest) -> CompareScreenResponse:
    """Compares two consecutive screen contexts to detect UI diffs and state transitions (Section 40)."""
    try:
        return stone_vision_service.compare(req)
    except Exception as e:
        logger.error(f"Screen compare error: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=f"Screen comparison failed: {str(e)}")


@router.get("/context/{session_id}", response_model=ScreenContext)
async def get_screen_context(session_id: str = Path(..., description="Vision Session ID")) -> ScreenContext:
    """Retrieves active screen context for a given vision session."""
    sess = stone_vision_service.sessions.get(session_id)
    if not sess or not sess.current_context:
        raise HTTPException(status_code=404, detail="Screen context not found or session expired")

    if sess.is_expired:
        raise HTTPException(status_code=410, detail="Vision session has expired")

    return sess.current_context
