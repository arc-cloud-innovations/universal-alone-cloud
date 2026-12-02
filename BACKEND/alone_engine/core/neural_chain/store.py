"""ALONE AI — Supabase Neural Chain Storage Layer.

Interacts with Supabase PostgreSQL tables and RPCs with strict User UID binding.
Supports passing Bearer JWT tokens for RLS validation, as well as service_role keys.
"""

from __future__ import annotations
import os
import json
import logging
import urllib.request
import urllib.error
import urllib.parse
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional

from .models import (
    NeuralChainCreate,
    NeuralChainRecord,
    NeuralChainStatus,
    NeuralChainTree,
    NeuralNodeCreate,
    NeuralNodeRecord,
    NeuralNodeStatus,
    NeuralNodeType,
)

logger = logging.getLogger("neural_chain_store")

SUPABASE_URL = (os.getenv("SUPABASE_URL", "").strip() or "https://rikhxcqwtnljurvrulyv.supabase.co").rstrip("/")
SUPABASE_ANON_KEY = os.getenv("SUPABASE_ANON_KEY", "sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z").strip()
SUPABASE_SERVICE_ROLE_KEY = os.getenv("SUPABASE_SERVICE_ROLE_KEY", "").strip()


class SupabaseNeuralChainStore:
    """Persistent storage layer for Neural Chains in Supabase Database."""

    def __init__(self, supabase_url: Optional[str] = None, api_key: Optional[str] = None):
        self.supabase_url = (supabase_url or SUPABASE_URL).rstrip("/")
        self.api_key = api_key or SUPABASE_SERVICE_ROLE_KEY or SUPABASE_ANON_KEY
        # In-memory ephemeral fallback cache
        self._local_chains: Dict[str, Dict[str, Any]] = {}
        self._local_nodes: Dict[str, List[Dict[str, Any]]] = {}

    def _headers(self, user_token: Optional[str] = None) -> Dict[str, str]:
        token = user_token if user_token else self.api_key
        return {
            "Content-Type": "application/json",
            "apikey": self.api_key,
            "Authorization": f"Bearer {token}",
            "Prefer": "return=representation",
        }

    def _http_request(
        self,
        method: str,
        path: str,
        payload: Optional[Dict[str, Any]] = None,
        user_token: Optional[str] = None,
        timeout: Optional[float] = None,
    ) -> Optional[Any]:
        timeout = timeout or float(os.getenv("SUPABASE_HTTP_TIMEOUT", "1.5"))
        url = f"{self.supabase_url}{path}"
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        headers = self._headers(user_token)

        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                resp_body = resp.read().decode("utf-8")
                if resp_body:
                    return json.loads(resp_body)
                return None
        except urllib.error.HTTPError as e:
            err_body = ""
            try:
                err_body = e.read().decode("utf-8")
            except Exception:
                pass
            logger.warning(f"Supabase HTTP error {e.code} on {method} {path}: {err_body}")
            return None
        except Exception as e:
            logger.warning(f"Supabase connection error on {method} {path}: {e}")
            return None

    def create_chain(
        self,
        user_id: str,
        title: str,
        goal: str,
        root_prompt: Optional[str] = None,
        session_id: Optional[str] = None,
        model_id: str = "stone-neural-1",
        context_state: Optional[Dict[str, Any]] = None,
        user_token: Optional[str] = None,
    ) -> NeuralChainRecord:
        """Creates a new Neural Chain bound to user UID."""
        context_state = context_state or {}
        rpc_payload = {
            "p_user_id": user_id,
            "p_title": title,
            "p_goal": goal,
            "p_root_prompt": root_prompt,
            "p_session_id": session_id,
            "p_model_id": model_id,
            "p_context_state": context_state,
        }

        # Try RPC first
        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_create_neural_chain",
            rpc_payload,
            user_token=user_token,
        )

        chain_id: Optional[str] = None
        if res and isinstance(res, dict) and res.get("status") == "success":
            chain_id = str(res.get("chain_id"))
        elif res and isinstance(res, str):
            chain_id = res

        # Direct REST fallback if RPC failed
        if not chain_id:
            row_payload = {
                "user_id": user_id,
                "session_id": session_id,
                "title": title,
                "goal": goal,
                "root_prompt": root_prompt,
                "model_id": model_id,
                "status": NeuralChainStatus.INITIALIZING.value,
                "context_state": context_state,
            }
            rest_res = self._http_request(
                "POST",
                "/rest/v1/alone_neural_chains",
                row_payload,
                user_token=user_token,
            )
            if rest_res and isinstance(rest_res, list) and len(rest_res) > 0:
                chain_id = str(rest_res[0].get("id"))

        # Fallback local identifier if cloud offline
        if not chain_id:
            import uuid
            chain_id = str(uuid.uuid4())

        now = datetime.now(timezone.utc)
        record = NeuralChainRecord(
            id=chain_id,
            user_id=user_id,
            session_id=session_id,
            title=title,
            goal=goal,
            root_prompt=root_prompt,
            model_id=model_id,
            status=NeuralChainStatus.INITIALIZING,
            context_state=context_state,
            created_at=now,
            updated_at=now,
        )

        # Cache locally
        self._local_chains[chain_id] = record.model_dump()
        self._local_nodes[chain_id] = []
        return record

    def append_node(
        self,
        chain_id: str,
        user_id: str,
        node_type: NeuralNodeType,
        title: str,
        thought_chain: Optional[str] = None,
        parent_node_id: Optional[str] = None,
        input_payload: Optional[Dict[str, Any]] = None,
        action_plan: Optional[Dict[str, Any]] = None,
        user_token: Optional[str] = None,
    ) -> NeuralNodeRecord:
        """Appends a new reasoning/action node to an active Neural Chain."""
        input_payload = input_payload or {}
        action_plan = action_plan or {}

        rpc_payload = {
            "p_chain_id": chain_id,
            "p_user_id": user_id,
            "p_node_type": node_type.value if hasattr(node_type, "value") else str(node_type),
            "p_title": title,
            "p_thought_chain": thought_chain,
            "p_parent_node_id": parent_node_id,
            "p_input_payload": input_payload,
            "p_action_plan": action_plan,
        }

        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_append_neural_node",
            rpc_payload,
            user_token=user_token,
        )

        node_id: Optional[str] = None
        node_idx: int = 1
        if res and isinstance(res, dict) and res.get("status") == "success":
            node_id = str(res.get("node_id"))
            node_idx = int(res.get("node_index", 1))

        if not node_id:
            # Fallback direct insert
            existing_nodes = self._local_nodes.get(chain_id, [])
            node_idx = len(existing_nodes) + 1
            row_payload = {
                "chain_id": chain_id,
                "user_id": user_id,
                "node_index": node_idx,
                "parent_node_id": parent_node_id,
                "node_type": node_type.value if hasattr(node_type, "value") else str(node_type),
                "title": title,
                "thought_chain": thought_chain,
                "input_payload": input_payload,
                "action_plan": action_plan,
                "status": NeuralNodeStatus.RUNNING.value,
            }
            rest_res = self._http_request(
                "POST",
                "/rest/v1/alone_neural_chain_nodes",
                row_payload,
                user_token=user_token,
            )
            if rest_res and isinstance(rest_res, list) and len(rest_res) > 0:
                node_id = str(rest_res[0].get("id"))

        if not node_id:
            import uuid
            node_id = str(uuid.uuid4())

        now = datetime.now(timezone.utc)
        record = NeuralNodeRecord(
            id=node_id,
            chain_id=chain_id,
            user_id=user_id,
            node_index=node_idx,
            parent_node_id=parent_node_id,
            node_type=node_type,
            title=title,
            thought_chain=thought_chain,
            input_payload=input_payload,
            action_plan=action_plan,
            status=NeuralNodeStatus.RUNNING,
            created_at=now,
            updated_at=now,
        )

        # Update local cache
        if chain_id not in self._local_nodes:
            self._local_nodes[chain_id] = []
        self._local_nodes[chain_id].append(record.model_dump())
        return record

    def update_node(
        self,
        node_id: str,
        user_id: str,
        status: NeuralNodeStatus,
        thought_chain: Optional[str] = None,
        execution_result: Optional[Dict[str, Any]] = None,
        confidence: float = 1.0,
        latency_ms: int = 0,
        error_message: Optional[str] = None,
        user_token: Optional[str] = None,
    ) -> bool:
        """Updates execution result and status of a node."""
        execution_result = execution_result or {}
        rpc_payload = {
            "p_node_id": node_id,
            "p_user_id": user_id,
            "p_status": status.value if hasattr(status, "value") else str(status),
            "p_thought_chain": thought_chain,
            "p_execution_result": execution_result,
            "p_confidence": confidence,
            "p_latency_ms": latency_ms,
            "p_error_message": error_message,
        }

        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_update_neural_node",
            rpc_payload,
            user_token=user_token,
        )

        # Also update in local memory
        for chain_id, nodes in self._local_nodes.items():
            for node in nodes:
                if node.get("id") == node_id:
                    node["status"] = status.value if hasattr(status, "value") else str(status)
                    if thought_chain is not None:
                        node["thought_chain"] = thought_chain
                    node["execution_result"] = execution_result
                    node["confidence"] = confidence
                    node["latency_ms"] = latency_ms
                    node["error_message"] = error_message
                    node["updated_at"] = datetime.now(timezone.utc).isoformat()
                    return True
        return bool(res)

    def finalize_chain(
        self,
        chain_id: str,
        user_id: str,
        status: NeuralChainStatus,
        result_summary: Optional[Dict[str, Any]] = None,
        metrics: Optional[Dict[str, Any]] = None,
        error_message: Optional[str] = None,
        user_token: Optional[str] = None,
    ) -> bool:
        """Finalizes an entire Neural Chain."""
        result_summary = result_summary or {}
        metrics = metrics or {}
        rpc_payload = {
            "p_chain_id": chain_id,
            "p_user_id": user_id,
            "p_status": status.value if hasattr(status, "value") else str(status),
            "p_result_summary": result_summary,
            "p_metrics": metrics,
            "p_error_message": error_message,
        }

        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_finalize_neural_chain",
            rpc_payload,
            user_token=user_token,
        )

        # Update local
        if chain_id in self._local_chains:
            self._local_chains[chain_id]["status"] = status.value if hasattr(status, "value") else str(status)
            self._local_chains[chain_id]["result_summary"] = result_summary
            self._local_chains[chain_id]["metrics"] = metrics
            self._local_chains[chain_id]["error_message"] = error_message
            self._local_chains[chain_id]["completed_at"] = datetime.now(timezone.utc).isoformat()
            return True
        return bool(res)

    def get_chain_tree(self, chain_id: str, user_id: str, user_token: Optional[str] = None) -> Optional[NeuralChainTree]:
        """Fetches full tree of chain and associated nodes."""
        rpc_payload = {
            "p_chain_id": chain_id,
            "p_user_id": user_id,
        }

        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_get_full_neural_chain",
            rpc_payload,
            user_token=user_token,
        )

        if res and isinstance(res, dict) and res.get("status") == "success":
            chain_data = res.get("chain", {})
            nodes_data = res.get("nodes", [])
            chain = NeuralChainRecord(**chain_data)
            nodes = [NeuralNodeRecord(**n) for n in nodes_data]
            return NeuralChainTree(chain=chain, nodes=nodes)

        # Fallback local
        if chain_id in self._local_chains:
            chain_data = self._local_chains[chain_id]
            nodes_data = self._local_nodes.get(chain_id, [])
            return NeuralChainTree(
                chain=NeuralChainRecord(**chain_data),
                nodes=[NeuralNodeRecord(**n) for n in nodes_data],
            )
        return None

    def list_user_chains(
        self,
        user_id: str,
        limit: int = 20,
        status: Optional[str] = None,
        user_token: Optional[str] = None,
    ) -> List[Dict[str, Any]]:
        """Returns list of chains for user UID."""
        rpc_payload = {
            "p_user_id": user_id,
            "p_limit": limit,
            "p_status": status,
        }

        res = self._http_request(
            "POST",
            "/rest/v1/rpc/rpc_get_user_neural_chains",
            rpc_payload,
            user_token=user_token,
        )

        if res and isinstance(res, list):
            return res

        # Local fallback
        matching = []
        for c in self._local_chains.values():
            if c.get("user_id") == user_id:
                if status is None or c.get("status") == status:
                    matching.append(c)
        return matching[:limit]

    def link_memory(
        self,
        chain_id: str,
        node_id: str,
        user_id: str,
        memory_id: Optional[str],
        relevance_score: float = 1.0,
        retrieval_query: Optional[str] = None,
        user_token: Optional[str] = None,
    ) -> bool:
        """Links memory fact from user UID memory to a neural node."""
        row_payload = {
            "chain_id": chain_id,
            "node_id": node_id,
            "user_id": user_id,
            "memory_id": memory_id,
            "relevance_score": relevance_score,
            "retrieval_query": retrieval_query,
        }
        res = self._http_request(
            "POST",
            "/rest/v1/alone_neural_chain_memories",
            row_payload,
            user_token=user_token,
        )
        return bool(res)
