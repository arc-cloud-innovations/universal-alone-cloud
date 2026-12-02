"""ALONE — Dual-Chat Conversation Gateway FastAPI Router (/v1/conversations/*)."""

from typing import Any, Dict, Optional
from fastapi import APIRouter, Header, Request
from pydantic import BaseModel, Field

from cloud.supabase_client import SupabaseServiceClient
from integrations.antigravity.conversation_gateway import DualChatConversationGateway
from integrations.antigravity.runtime_adapter import RuntimeMode
from security.device_auth import verify_supabase_jwt
from security.request_signing import verify_worker_signature

router = APIRouter(prefix="/v1/conversations", tags=["ALONE Dual-Chat Gateway"])


def _get_gateway() -> DualChatConversationGateway:
    return DualChatConversationGateway(SupabaseServiceClient())


class CreateLinkedConversationRequest(BaseModel):
    title: str = "Antigravity Agent Chat"
    runtime_mode: str = RuntimeMode.EXISTING_MAC_AGENT.value
    workspace_id: Optional[str] = None


class SendDualChatMessageRequest(BaseModel):
    alone_conversation_id: Optional[str] = None
    client_message_id: str = Field(..., min_length=1)
    content: str = Field(..., min_length=1, max_length=8000)
    content_type: str = "text"
    runtime_mode: str = RuntimeMode.EXISTING_MAC_AGENT.value
    workspace_id: Optional[str] = None


class WorkerRecordResponseRequest(BaseModel):
    user_id: str
    antigravity_conversation_id: str
    content: str
    delivery_id: Optional[str] = None
    external_message_id: Optional[str] = None
    metadata: Optional[Dict[str, Any]] = None


@router.post("/linked")
async def create_linked_conversation(
    req: CreateLinkedConversationRequest,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    gw = _get_gateway()
    res = await gw.create_or_get_linked_conversation(
        user_id=user["user_id"],
        title=req.title,
        runtime_mode=req.runtime_mode,
        workspace_id=req.workspace_id,
    )
    return {"success": True, **res}


@router.post("/messages")
async def send_dual_chat_message(
    req: SendDualChatMessageRequest,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    gw = _get_gateway()
    res = await gw.send_user_message(
        user_id=user["user_id"],
        alone_conversation_id=req.alone_conversation_id,
        client_message_id=req.client_message_id,
        content=req.content,
        content_type=req.content_type,
        runtime_mode=req.runtime_mode,
        workspace_id=req.workspace_id,
    )
    return {"success": True, **res}


@router.get("/{alone_conversation_id}/messages")
async def get_dual_chat_messages(
    alone_conversation_id: str,
    authorization: Optional[str] = Header(None),
):
    user = verify_supabase_jwt(authorization)
    gw = _get_gateway()
    res = await gw.get_conversation_messages(
        user_id=user["user_id"],
        alone_conversation_id=alone_conversation_id,
    )
    return {"success": True, **res}


@router.post("/worker/responses")
async def worker_record_response(
    req: WorkerRecordResponseRequest,
    request: Request,
    x_alone_worker_id: Optional[str] = Header(None),
    x_alone_timestamp: Optional[str] = Header(None),
    x_alone_signature: Optional[str] = Header(None),
):
    body = await request.body()
    verify_worker_signature(
        worker_id=x_alone_worker_id or "",
        timestamp=x_alone_timestamp or "",
        signature=x_alone_signature or "",
        body_bytes=body,
    )
    gw = _get_gateway()
    res = await gw.record_agent_response(
        user_id=req.user_id,
        antigravity_conversation_id=req.antigravity_conversation_id,
        content=req.content,
        delivery_id=req.delivery_id,
        external_message_id=req.external_message_id,
        metadata=req.metadata,
    )
    return {"success": True, **res}
