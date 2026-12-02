"""FastAPI routes for ALONE Models catalog (/api/v1/models).

Lists all Mistral AI models registered under the top-level Models/ directory.
Each model folder must contain a model_manifest.json file.
"""

from __future__ import annotations

import json
import os
from typing import Any, Dict, List, Optional

from fastapi import APIRouter, HTTPException
from pydantic import BaseModel

router = APIRouter(prefix="/api/v1/models", tags=["Models Catalog"])

# Root of the project — go two levels up from api/v1/ → api/ → alone_engine/ → BACKEND/ → ALONE/
_THIS_DIR = os.path.dirname(os.path.abspath(__file__))
_ENGINE_DIR = os.path.dirname(os.path.dirname(_THIS_DIR))   # alone_engine
_ALONE_ROOT = os.path.dirname(os.path.dirname(_ENGINE_DIR)) # ALONE
_MODELS_DIR = os.path.join(_ALONE_ROOT, "Models")


class ModelInfo(BaseModel):
    model_key: str
    name: str
    hf_path: Optional[str] = None
    parameters: Optional[str] = None
    context_length: Optional[int] = None
    status: Optional[str] = None
    accuracy_score: Optional[float] = None
    folder: str


class ModelsCatalogResponse(BaseModel):
    success: bool
    count: int
    models: List[ModelInfo]


def _load_manifests() -> List[ModelInfo]:
    """Walk Models/ and parse every model_manifest.json found."""
    if not os.path.isdir(_MODELS_DIR):
        return []
    result: List[ModelInfo] = []
    for folder_name in sorted(os.listdir(_MODELS_DIR)):
        folder_path = os.path.join(_MODELS_DIR, folder_name)
        if not os.path.isdir(folder_path):
            continue
        manifest_path = os.path.join(folder_path, "model_manifest.json")
        if not os.path.isfile(manifest_path):
            # Minimal entry with just folder name
            result.append(ModelInfo(
                model_key=folder_name,
                name=folder_name,
                folder=folder_name,
            ))
            continue
        try:
            with open(manifest_path, "r", encoding="utf-8") as f:
                data: Dict[str, Any] = json.load(f)
            result.append(ModelInfo(
                model_key=data.get("model_key", folder_name),
                name=data.get("name", folder_name),
                hf_path=data.get("hf_path"),
                parameters=data.get("parameters"),
                context_length=data.get("context_length"),
                status=data.get("status"),
                accuracy_score=data.get("accuracy_score"),
                folder=folder_name,
            ))
        except Exception:
            result.append(ModelInfo(
                model_key=folder_name,
                name=folder_name,
                folder=folder_name,
            ))
    return result


@router.get("", response_model=ModelsCatalogResponse)
@router.get("/", response_model=ModelsCatalogResponse)
async def list_models():
    """Return every Mistral AI model available in the ALONE Models catalog."""
    models = _load_manifests()
    return ModelsCatalogResponse(success=True, count=len(models), models=models)


@router.get("/{model_key}", response_model=ModelInfo)
async def get_model(model_key: str):
    """Return details for a specific model by its model_key or folder name."""
    models = _load_manifests()
    for m in models:
        if m.model_key == model_key or m.folder == model_key:
            return m
    raise HTTPException(status_code=404, detail=f"Model '{model_key}' not found.")
