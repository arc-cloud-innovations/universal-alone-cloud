"""ALONE — Dual-Chat Conversation Gateway Service.

Coordinates:
- alone_chat_conversations / alone_chat_messages
- antigravity_chat_conversations / antigravity_chat_messages
- conversation_links
- antigravity_agent_sessions
- conversation_message_deliveries
- antigravity_agent_tasks / antigravity_agent_events
"""

import uuid
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional
from fastapi import HTTPException

from cloud.supabase_client import SupabaseServiceClient
from integrations.antigravity.runtime_adapter import RuntimeMode, check_runtime_capability


class DualChatConversationGateway:
    """Service layer synchronizing ALONE Chat and Antigravity Agent Chat in Supabase."""

    def __init__(self, db: SupabaseServiceClient):
        self.db = db

    async def create_or_get_linked_conversation(
        self,
        *,
        user_id: str,
        alone_conversation_id: Optional[str] = None,
        title: str = "Antigravity Agent Chat",
        runtime_mode: str = RuntimeMode.EXISTING_MAC_AGENT.value,
        workspace_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        now_iso = datetime.now(timezone.utc).isoformat()

        if alone_conversation_id:
            existing_alone = await self.db.select(
                "alone_chat_conversations",
                f"id=eq.{alone_conversation_id}&limit=1",
            )
            if not existing_alone:
                raise HTTPException(status_code=404, detail="ALONE conversation not found")
            if existing_alone[0]["user_id"] != user_id:
                raise HTTPException(status_code=403, detail="Cross-user conversation access forbidden")
            alone_conv = existing_alone[0]
        else:
            alone_id = str(uuid.uuid4())
            rows = await self.db.insert(
                "alone_chat_conversations",
                {
                    "id": alone_id,
                    "user_id": user_id,
                    "title": title,
                    "conversation_type": "antigravity_linked",
                    "provider": "alone",
                    "status": "ACTIVE",
                    "active_workspace_id": workspace_id,
                    "created_at": now_iso,
                    "updated_at": now_iso,
                    "last_message_at": now_iso,
                },
            )
            alone_conv = rows[0]

        links = await self.db.select(
            "conversation_links",
            f"alone_conversation_id=eq.{alone_conv['id']}&is_active=eq.true&limit=1",
        )
        if links:
            link = links[0]
            agy_convs = await self.db.select(
                "antigravity_chat_conversations",
                f"id=eq.{link['antigravity_conversation_id']}&limit=1",
            )
            sessions = await self.db.select(
                "antigravity_agent_sessions",
                f"antigravity_conversation_id=eq.{link['antigravity_conversation_id']}&limit=1",
            )
            return {
                "alone_conversation": alone_conv,
                "antigravity_conversation": agy_convs[0] if agy_convs else None,
                "link": link,
                "session": sessions[0] if sessions else None,
            }

        agy_id = str(uuid.uuid4())
        agy_rows = await self.db.insert(
            "antigravity_chat_conversations",
            {
                "id": agy_id,
                "user_id": user_id,
                "title": title,
                "provider": "antigravity",
                "runtime_mode": runtime_mode,
                "workspace_id": workspace_id,
                "status": "ACTIVE",
                "last_activity_at": now_iso,
                "created_at": now_iso,
                "updated_at": now_iso,
            },
        )
        agy_conv = agy_rows[0]

        link_rows = await self.db.insert(
            "conversation_links",
            {
                "id": str(uuid.uuid4()),
                "user_id": user_id,
                "alone_conversation_id": alone_conv["id"],
                "antigravity_conversation_id": agy_id,
                "connection_mode": runtime_mode,
                "workspace_id": workspace_id,
                "is_active": True,
                "created_at": now_iso,
                "updated_at": now_iso,
            },
        )

        sess_rows = await self.db.insert(
            "antigravity_agent_sessions",
            {
                "id": str(uuid.uuid4()),
                "user_id": user_id,
                "antigravity_conversation_id": agy_id,
                "runtime_mode": runtime_mode,
                "runtime_provider": "agy-acp" if runtime_mode == RuntimeMode.EXISTING_MAC_AGENT.value else "agy-remote-agent",
                "connection_status": "CONNECTED" if runtime_mode == RuntimeMode.EXISTING_MAC_AGENT.value else "DISCONNECTED",
                "execution_status": "IDLE",
                "last_activity_at": now_iso,
            },
        )

        return {
            "alone_conversation": alone_conv,
            "antigravity_conversation": agy_conv,
            "link": link_rows[0],
            "session": sess_rows[0],
        }

    async def send_user_message(
        self,
        *,
        user_id: str,
        content: str,
        client_message_id: str,
        alone_conversation_id: Optional[str] = None,
        content_type: str = "text",
        runtime_mode: str = RuntimeMode.EXISTING_MAC_AGENT.value,
        workspace_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        # Idempotency check on client_message_id
        existing = await self.db.select(
            "alone_chat_messages",
            f"user_id=eq.{user_id}&client_message_id=eq.{client_message_id}&limit=1",
        )
        if existing:
            return {"deduplicated": True, "alone_message": existing[0]}

        cap = check_runtime_capability(runtime_mode)
        bundle = await self.create_or_get_linked_conversation(
            user_id=user_id,
            alone_conversation_id=alone_conversation_id,
            runtime_mode=runtime_mode,
            workspace_id=workspace_id,
        )
        alone_conv = bundle["alone_conversation"]
        agy_conv = bundle["antigravity_conversation"]
        session = bundle["session"]
        now_iso = datetime.now(timezone.utc).isoformat()

        alone_msg_id = str(uuid.uuid4())
        alone_msg = (
            await self.db.insert(
                "alone_chat_messages",
                {
                    "id": alone_msg_id,
                    "conversation_id": alone_conv["id"],
                    "user_id": user_id,
                    "client_message_id": client_message_id,
                    "role": "user",
                    "content": content,
                    "content_type": content_type,
                    "provider": "alone",
                    "delivery_status": "PENDING" if cap["supported_headless"] else "FAILED",
                    "created_at": now_iso,
                },
            )
        )[0]

        agy_msg = (
            await self.db.insert(
                "antigravity_chat_messages",
                {
                    "id": str(uuid.uuid4()),
                    "conversation_id": agy_conv["id"],
                    "user_id": user_id,
                    "source_message_id": alone_msg_id,
                    "role": "user",
                    "content": content,
                    "content_type": content_type,
                    "execution_status": "QUEUED" if cap["supported_headless"] else "FAILED",
                    "created_at": now_iso,
                },
            )
        )[0]

        delivery_status = "PENDING" if cap["supported_headless"] else "FAILED"
        delivery = (
            await self.db.insert(
                "conversation_message_deliveries",
                {
                    "id": str(uuid.uuid4()),
                    "user_id": user_id,
                    "source_message_id": alone_msg_id,
                    "target_conversation_id": agy_conv["id"],
                    "delivery_provider": runtime_mode,
                    "idempotency_key": f"deliv_{user_id}_{client_message_id}",
                    "delivery_status": delivery_status,
                    "last_error": None if cap["supported_headless"] else cap.get("detail"),
                    "created_at": now_iso,
                    "updated_at": now_iso,
                },
            )
        )[0]

        task = None
        if cap["supported_headless"]:
            task = (
                await self.db.insert(
                    "antigravity_agent_tasks",
                    {
                        "id": str(uuid.uuid4()),
                        "user_id": user_id,
                        "conversation_id": agy_conv["id"],
                        "session_id": session["id"] if session else None,
                        "task_type": "CHAT_TURN",
                        "instruction": content,
                        "task_status": "PENDING",
                        "idempotency_key": f"task_{user_id}_{client_message_id}",
                        "created_at": now_iso,
                    },
                )
            )[0]

        return {
            "deduplicated": False,
            "runtime_capability": cap,
            "alone_conversation": alone_conv,
            "antigravity_conversation": agy_conv,
            "alone_message": alone_msg,
            "antigravity_message": agy_msg,
            "delivery": delivery,
            "task": task,
        }

    async def record_agent_response(
        self,
        *,
        user_id: str,
        antigravity_conversation_id: str,
        content: str,
        delivery_id: Optional[str] = None,
        external_message_id: Optional[str] = None,
        metadata: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Saves actual Antigravity response and synchronizes it back to ALONE Chat."""
        now_iso = datetime.now(timezone.utc).isoformat()
        agy_msg = (
            await self.db.insert(
                "antigravity_chat_messages",
                {
                    "id": str(uuid.uuid4()),
                    "conversation_id": antigravity_conversation_id,
                    "user_id": user_id,
                    "external_message_id": external_message_id,
                    "role": "assistant",
                    "content": content,
                    "content_type": "text",
                    "execution_status": "COMPLETED",
                    "metadata": metadata or {},
                    "created_at": now_iso,
                },
            )
        )[0]

        links = await self.db.select(
            "conversation_links",
            f"antigravity_conversation_id=eq.{antigravity_conversation_id}&is_active=eq.true&limit=1",
        )
        alone_msg = None
        if links:
            alone_conv_id = links[0]["alone_conversation_id"]
            alone_msg = (
                await self.db.insert(
                    "alone_chat_messages",
                    {
                        "id": str(uuid.uuid4()),
                        "conversation_id": alone_conv_id,
                        "user_id": user_id,
                        "client_message_id": f"agy_resp_{agy_msg['id']}",
                        "role": "assistant",
                        "content": content,
                        "content_type": "text",
                        "provider": "antigravity",
                        "metadata": {**(metadata or {}), "antigravity_message_id": agy_msg["id"]},
                        "delivery_status": "DELIVERED",
                        "created_at": now_iso,
                    },
                )
            )[0]

        if delivery_id:
            await self.db.update(
                "conversation_message_deliveries",
                f"id=eq.{delivery_id}",
                {"delivery_status": "DELIVERED", "delivered_at": now_iso, "updated_at": now_iso},
            )

        return {"antigravity_message": agy_msg, "alone_message": alone_msg}

    async def get_conversation_messages(self, *, user_id: str, alone_conversation_id: str) -> Dict[str, Any]:
        convs = await self.db.select("alone_chat_conversations", f"id=eq.{alone_conversation_id}&limit=1")
        if not convs:
            raise HTTPException(status_code=404, detail="Conversation not found")
        if convs[0]["user_id"] != user_id:
            raise HTTPException(status_code=403, detail="Cross-user conversation access forbidden")

        alone_msgs = await self.db.select(
            "alone_chat_messages",
            f"conversation_id=eq.{alone_conversation_id}&order=created_at.asc",
        )
        links = await self.db.select(
            "conversation_links",
            f"alone_conversation_id=eq.{alone_conversation_id}&is_active=eq.true&limit=1",
        )
        agy_msgs: List[Dict[str, Any]] = []
        if links:
            agy_msgs = await self.db.select(
                "antigravity_chat_messages",
                f"conversation_id=eq.{links[0]['antigravity_conversation_id']}&order=created_at.asc",
            )
        return {"alone_messages": alone_msgs, "antigravity_messages": agy_msgs, "link": links[0] if links else None}
