"""ALONE AI — Neural Chain API Routes.

Exposes REST and SSE endpoints for initiating, streaming, observing,
and interacting with Neural Chains, strictly authenticated by Supabase User UID.
"""

import json
import logging
from typing import Any, Dict, List, Optional
from fastapi import APIRouter, Depends, Header, HTTPException, Query, status
from fastapi.responses import StreamingResponse

from core.neural_chain import (
    NeuralChainEngine,
    NeuralChainRecord,
    NeuralChainTree,
    NeuralExecuteRequest,
    NeuralNodeCreate,
    NeuralNodeRecord,
    SupabaseNeuralChainStore,
)

logger = logging.getLogger("neural_chain_api")

router = APIRouter(prefix="/neural", tags=["Neural Chain"])

# Shared engine & store
store = SupabaseNeuralChainStore()
engine = NeuralChainEngine(store=store)


def _get_auth_context(authorization: Optional[str] = Header(None)) -> Dict[str, Any]:
    """Validates Supabase JWT and enforces authenticated User UID."""
    try:
        from api.index import extract_supabase_user
        user = extract_supabase_user(authorization, required=True)
    except (ImportError, AttributeError):
        from security.jwt_verifier import SupabaseJWTVerifier
        if not authorization or not authorization.lower().startswith("bearer "):
            raise HTTPException(status_code=401, detail="Bearer token required")
        user = SupabaseJWTVerifier.verify_token(authorization.split(" ", 1)[1].strip())
    user_id = user.get("user_id") or user.get("sub") or user.get("id")
    if not user_id:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Authenticated user UID could not be resolved from token",
        )
    user["user_id"] = str(user_id)
    return user


def _extract_token(authorization: Optional[str]) -> Optional[str]:
    if authorization and authorization.lower().startswith("bearer "):
        return authorization.split(" ", 1)[1].strip()
    return None


@router.post("/chain/execute", response_model=NeuralChainTree)
async def execute_neural_chain(
    payload: NeuralExecuteRequest,
    authorization: Optional[str] = Header(None),
):
    """Executes a full Neural Chain synchronously for authenticated User UID."""
    user = _get_auth_context(authorization)
    user_id = user["user_id"]
    token = _extract_token(authorization)

    try:
        tree = await engine.execute_chain(request=payload, user_id=user_id, user_token=token)
        return tree
    except Exception as e:
        logger.error(f"Error executing neural chain for user {user_id}: {e}", exc_info=True)
        raise HTTPException(status_code=500, detail=str(e))


@router.post("/chain/stream")
async def stream_neural_chain(
    payload: NeuralExecuteRequest,
    authorization: Optional[str] = Header(None),
):
    """
    Streams a full Neural Chain step-by-step using Server-Sent Events (SSE).
    Emits thought deltas, node creations, action executions, and verification in real-time.
    """
    user = _get_auth_context(authorization)
    user_id = user["user_id"]
    token = _extract_token(authorization)

    async def event_generator():
        try:
            async for evt in engine.stream_chain(request=payload, user_id=user_id, user_token=token):
                event_line = f"event: {evt.event}\n"
                data_line = f"data: {json.dumps(evt.data)}\n\n"
                yield (event_line + data_line).encode("utf-8")
        except Exception as e:
            logger.error(f"SSE stream error for user {user_id}: {e}", exc_info=True)
            err_data = json.dumps({"error": str(e)})
            yield f"event: error\ndata: {err_data}\n\n".encode("utf-8")

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )


@router.get("/chain/{chain_id}", response_model=NeuralChainTree)
async def get_neural_chain(
    chain_id: str,
    authorization: Optional[str] = Header(None),
):
    """Retrieves full Neural Chain tree and thought nodes for authenticated User UID."""
    user = _get_auth_context(authorization)
    user_id = user["user_id"]
    token = _extract_token(authorization)

    tree = store.get_chain_tree(chain_id=chain_id, user_id=user_id, user_token=token)
    if not tree:
        raise HTTPException(
            status_code=404,
            detail=f"Neural Chain {chain_id} not found or access denied for this user UID",
        )
    return tree


@router.get("/chains", response_model=List[Dict[str, Any]])
async def list_user_neural_chains(
    limit: int = Query(20, ge=1, le=100),
    status: Optional[str] = Query(None),
    authorization: Optional[str] = Header(None),
):
    """Lists recent Neural Chains for the authenticated user UID."""
    user = _get_auth_context(authorization)
    user_id = user["user_id"]
    token = _extract_token(authorization)

    chains = store.list_user_chains(
        user_id=user_id,
        limit=limit,
        status=status,
        user_token=token,
    )
    return chains


@router.post("/chain/{chain_id}/node", response_model=NeuralNodeRecord)
async def append_chain_node(
    chain_id: str,
    payload: NeuralNodeCreate,
    authorization: Optional[str] = Header(None),
):
    """Appends an ad-hoc thought/action node to a Neural Chain."""
    user = _get_auth_context(authorization)
    user_id = user["user_id"]
    token = _extract_token(authorization)

    node = store.append_node(
        chain_id=chain_id,
        user_id=user_id,
        node_type=payload.node_type,
        title=payload.title,
        thought_chain=payload.thought_chain,
        parent_node_id=payload.parent_node_id,
        input_payload=payload.input_payload,
        action_plan=payload.action_plan,
        user_token=token,
    )
    return node
