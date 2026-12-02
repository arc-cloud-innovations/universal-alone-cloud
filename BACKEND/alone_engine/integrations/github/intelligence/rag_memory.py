"""SupabaseRAGMemoryEngine — ALONE Neural RAG backbone.

Provides:
  - chunk_text        : Split text into overlapping chunks.
  - embed_text        : 384-dim semantic vector via Mistral embeddings API
                        (falls back to deterministic hash-vector on error).
  - cosine_similarity : Pure-Python cosine distance.
  - ingest_movement   : Store a movement/event into alone_movement_memories.
  - retrieve_relevant_history : Vector similarity search via Supabase RPC.
  - analyze_past_and_present  : Split retrieved memories into past/present buckets.
  - format_rag_context        : Render memories as a compact LLM-readable string.
"""

from __future__ import annotations

import hashlib
import json
import logging
import math
import os
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone, timedelta
from typing import Any, Dict, List, Optional

logger = logging.getLogger("alone.rag_memory")

# ──────────────────────────────────────────────
# Constants
# ──────────────────────────────────────────────
VECTOR_DIMS: int = 384  # must match embedding vector(384) in Supabase migration

_MISTRAL_EMBED_URL = "https://api.mistral.ai/v1/embeddings"
_MISTRAL_EMBED_MODEL = "mistral-embed"

# ──────────────────────────────────────────────
# Lazy Env Helpers
# ──────────────────────────────────────────────

def _env(key: str, default: str = "") -> str:
    return os.environ.get(key, default).strip()


def _supabase_headers(service_role: bool = True) -> Dict[str, str]:
    anon_key = _env("SUPABASE_ANON_KEY", "sb_publishable_sGfli4SsYMGo7CdbSe74kg_wP18647Z")
    service_key = _env("SUPABASE_SERVICE_ROLE_KEY")
    key = service_key if service_role and service_key else anon_key
    return {
        "Content-Type": "application/json",
        "apikey": key,
        "Authorization": f"Bearer {key}",
        "Prefer": "return=representation",
    }


def _supabase_url() -> str:
    url = _env("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co")
    return url.rstrip("/") if url else "https://rikhxcqwtnljurvrulyv.supabase.co"


# ──────────────────────────────────────────────
# HTTP Helper (stdlib only — no httpx/aiohttp)
# ──────────────────────────────────────────────

def _post(url: str, body: Any, headers: Dict[str, str], timeout: int = 20) -> Any:
    data = json.dumps(body).encode()
    req = urllib.request.Request(url, data=data, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read())
    except urllib.error.HTTPError as exc:
        body_text = exc.read().decode(errors="replace")
        logger.warning("HTTP %s from %s: %s", exc.code, url, body_text[:300])
        raise
    except Exception as exc:
        logger.warning("Request failed (%s): %s", url, exc)
        raise


def _get(url: str, headers: Dict[str, str], timeout: int = 15) -> Any:
    req = urllib.request.Request(url, headers=headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read())
    except Exception as exc:
        logger.warning("GET failed (%s): %s", url, exc)
        raise


# ──────────────────────────────────────────────
# Fallback Deterministic Vector
# ──────────────────────────────────────────────

def _hash_vector(text: str, dims: int = VECTOR_DIMS) -> List[float]:
    """Reproducible pseudo-embedding from SHA-256 when API unavailable."""
    digest = hashlib.sha256(text.encode()).digest()
    vec: List[float] = []
    for i in range(dims):
        byte_val = digest[i % len(digest)]
        vec.append((byte_val / 127.5) - 1.0)
    # L2-normalise
    mag = math.sqrt(sum(v * v for v in vec)) or 1.0
    return [v / mag for v in vec]


# ──────────────────────────────────────────────
# Main Engine
# ──────────────────────────────────────────────

class SupabaseRAGMemoryEngine:
    """Stateless engine bridging ALONE neural pipeline ↔ Supabase pgvector."""

    # ── Text Utilities ──────────────────────────

    @staticmethod
    def chunk_text(text: str, max_chars: int = 600, overlap: int = 100) -> List[str]:
        """Split *text* into overlapping chunks of at most *max_chars* characters."""
        text = (text or "").strip()
        if not text:
            return []
        if len(text) <= max_chars:
            return [text]
        chunks: List[str] = []
        start = 0
        while start < len(text):
            end = start + max_chars
            chunks.append(text[start:end])
            start += max_chars - overlap
        return [c for c in chunks if c.strip()]

    @staticmethod
    def embed_text(text: str, dims: int = VECTOR_DIMS) -> List[float]:
        """Return a *dims*-dimensional embedding vector for *text*.

        Tries Mistral embeddings API first; falls back to deterministic hash
        vector so the pipeline never hard-fails.
        """
        api_key = _env("MISTRAL_API_KEY")
        if api_key:
            try:
                resp = _post(
                    _MISTRAL_EMBED_URL,
                    {"model": _MISTRAL_EMBED_MODEL, "input": [text]},
                    {
                        "Content-Type": "application/json",
                        "Authorization": f"Bearer {api_key}",
                    },
                )
                vec = resp["data"][0]["embedding"]
                # Supabase column is 384-dim; truncate or pad if needed
                if len(vec) > dims:
                    vec = vec[:dims]
                elif len(vec) < dims:
                    vec = vec + [0.0] * (dims - len(vec))
                # Re-normalise after resize
                mag = math.sqrt(sum(v * v for v in vec)) or 1.0
                return [v / mag for v in vec]
            except Exception as exc:
                logger.warning("Mistral embedding failed (%s), using hash fallback.", exc)
        return _hash_vector(text, dims)

    @staticmethod
    def cosine_similarity(vec_a: List[float], vec_b: List[float]) -> float:
        dot = sum(a * b for a, b in zip(vec_a, vec_b))
        mag_a = math.sqrt(sum(a * a for a in vec_a)) or 1e-9
        mag_b = math.sqrt(sum(b * b for b in vec_b)) or 1e-9
        return dot / (mag_a * mag_b)

    # ── Ingest ──────────────────────────────────

    @staticmethod
    def ingest_movement(
        user_id: str,
        action_name: str,
        content: str,
        repository_full_name: Optional[str] = None,
        category: str = "MOVEMENT",
        success_score: float = 1.0,
        metadata: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Chunk *content*, embed each chunk, and upsert into Supabase."""
        chunks = SupabaseRAGMemoryEngine.chunk_text(content)
        if not chunks:
            return {"saved": 0, "chunks": 0, "pgvector": False}

        base_url = _supabase_url()
        if not base_url:
            logger.info("Supabase URL not configured — returning local empty memories.")
            return []
        insert_url = f"{base_url}/rest/v1/alone_movement_memories"
        headers = _supabase_headers(service_role=True)

        saved = 0
        pgvector_ok = False
        for idx, chunk in enumerate(chunks):
            vec = SupabaseRAGMemoryEngine.embed_text(chunk)
            row = {
                "user_id": user_id,
                "category": category,
                "action_name": action_name,
                "chunk_index": idx,
                "content": chunk,
                "embedding": vec,
                "success_score": float(success_score),
                "metadata": metadata or {},
            }
            if repository_full_name:
                row["repository_full_name"] = repository_full_name
            try:
                _post(insert_url, row, headers)
                saved += 1
                pgvector_ok = True
            except Exception as exc:
                logger.error("Failed to ingest chunk %d: %s", idx, exc)

        return {"saved": saved, "chunks": len(chunks), "pgvector": pgvector_ok}

    # ── Retrieval ───────────────────────────────

    @staticmethod
    def retrieve_relevant_history(
        user_id: str,
        query: str,
        repository_full_name: Optional[str] = None,
        since_iso: Optional[str] = None,
        until_iso: Optional[str] = None,
        top_k: int = 5,
    ) -> List[Dict[str, Any]]:
        """Vector-search *alone_movement_memories* via Supabase RPC."""
        query_vec = SupabaseRAGMemoryEngine.embed_text(query)
        base_url = _supabase_url()
        if not base_url:
            logger.info("Supabase URL not configured — returning local empty memories.")
            return []
        rpc_url = f"{base_url}/rest/v1/rpc/match_alone_movement_memories"
        headers = _supabase_headers(service_role=True)
        body: Dict[str, Any] = {
            "query_embedding": query_vec,
            "match_user_id": user_id,
            "match_count": top_k,
        }
        if repository_full_name:
            body["match_repo"] = repository_full_name
        if since_iso:
            body["since_ts"] = since_iso
        if until_iso:
            body["until_ts"] = until_iso
        try:
            rows = _post(rpc_url, body, headers)
            return rows if isinstance(rows, list) else []
        except Exception as exc:
            logger.error("retrieve_relevant_history RPC failed: %s", exc)
            return []

    # ── Analysis ────────────────────────────────

    @staticmethod
    def analyze_past_and_present(
        user_id: str,
        query: str,
        repository_full_name: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Compare present (<24 h) vs past (>24 h) memory success scores."""
        cutoff_iso = (datetime.now(timezone.utc) - timedelta(hours=24)).isoformat()

        present_mems = SupabaseRAGMemoryEngine.retrieve_relevant_history(
            user_id=user_id,
            query=query,
            repository_full_name=repository_full_name,
            since_iso=cutoff_iso,
            top_k=10,
        )
        past_mems = SupabaseRAGMemoryEngine.retrieve_relevant_history(
            user_id=user_id,
            query=query,
            repository_full_name=repository_full_name,
            until_iso=cutoff_iso,
            top_k=10,
        )

        def avg_score(mems: List[Dict]) -> float:
            if not mems:
                return 0.0
            return sum(float(m.get("success_score", 0.0)) for m in mems) / len(mems)

        present_avg = round(avg_score(present_mems), 3)
        past_avg = round(avg_score(past_mems), 3)
        trend = "IMPROVING" if present_avg > past_avg else ("DECLINING" if present_avg < past_avg else "STABLE")

        summary = f"Analyzed {len(present_mems)} present and {len(past_mems)} past memories. Trend: {trend}."
        return {
            "success": True,
            "query": query,
            "present_count": len(present_mems),
            "past_count": len(past_mems),
            "present_avg_score": present_avg,
            "past_avg_score": past_avg,
            "trend": trend,
            "summary": summary,
            "memories": present_mems + past_mems,
            "present_memories": present_mems,
            "past_memories": past_mems,
        }

    # ── Formatting ──────────────────────────────

    @staticmethod
    def format_rag_context(memories: List[Dict[str, Any]]) -> str:
        """Render memories as a compact plain-text block for LLM context injection."""
        if not memories:
            return "No prior context found."
        lines: List[str] = []
        for m in memories:
            ts = m.get("created_at", "")[:10]
            score = float(m.get("success_score", 1.0))
            action = m.get("action_name", "unknown")
            content = (m.get("content") or "")[:200]
            sim = m.get("similarity")
            sim_str = f" sim={sim:.2f}" if sim is not None else ""
            lines.append(f"[{ts}] {action} (score={score:.2f}{sim_str}): {content}")
        return "\n".join(lines)


# ──────────────────────────────────────────────
# Dedicated User Data RAG Memory Engine (By UID)
# ──────────────────────────────────────────────

class UserRAGMemoryEngine:
    """Specialized RAG engine managing user-specific knowledge, profile data,
    repository semantic context, and interaction memories strictly partitioned
    by authenticated user UID in Supabase pgvector."""

    @staticmethod
    def ingest_user_data(
        user_id: str,
        title: str,
        content: str,
        category: str = "USER_DATA",
        metadata: Optional[Dict[str, Any]] = None,
        importance_score: float = 1.0,
    ) -> Dict[str, Any]:
        """Chunks content, generates 384-d vector embeddings, and stores in user_rag_memories."""
        user_id = str(user_id).strip()
        if not user_id:
            return {"success": False, "error": "user_id is required", "saved": 0}

        chunks = SupabaseRAGMemoryEngine.chunk_text(content, max_chars=600, overlap=100)
        if not chunks:
            return {"success": False, "error": "empty content", "saved": 0}

        base_url = _supabase_url()
        if not base_url:
            return {"success": False, "error": "Supabase not configured", "saved": 0}

        insert_url = f"{base_url}/rest/v1/user_rag_memories"
        headers = _supabase_headers(service_role=True)

        saved = 0
        now_iso = datetime.now(timezone.utc).isoformat()
        for idx, chunk in enumerate(chunks):
            embedding = SupabaseRAGMemoryEngine.embed_text(chunk)
            row = {
                "user_id": user_id,
                "category": category,
                "title": f"{title} (Part {idx + 1})" if len(chunks) > 1 else title,
                "content": chunk,
                "embedding": embedding,
                "importance_score": float(importance_score),
                "metadata": metadata or {},
                "chunk_index": idx,
                "created_at": now_iso,
                "updated_at": now_iso
            }
            try:
                _post(insert_url, row, headers)
                saved += 1
            except Exception as e:
                logger.error("Failed to insert user RAG chunk %d for UID %s: %s", idx, user_id, e)

        return {"success": True, "saved": saved, "chunks": len(chunks), "user_id": user_id}

    @staticmethod
    def search_user_memories(
        user_id: str,
        query: str,
        category: Optional[str] = None,
        top_k: int = 5,
        min_similarity: float = 0.25,
    ) -> List[Dict[str, Any]]:
        """Queries match_user_rag_memories RPC in Supabase with user UID partition."""
        user_id = str(user_id).strip()
        if not user_id:
            return []

        base_url = _supabase_url()
        if not base_url:
            return []

        query_vec = SupabaseRAGMemoryEngine.embed_text(query)
        rpc_url = f"{base_url}/rest/v1/rpc/match_user_rag_memories"
        headers = _supabase_headers(service_role=True)

        body: Dict[str, Any] = {
            "query_embedding": query_vec,
            "match_user_id": user_id,
            "match_count": top_k,
        }
        if category:
            body["match_category"] = category
        if min_similarity > 0.0:
            body["min_similarity"] = float(min_similarity)

        try:
            rows = _post(rpc_url, body, headers)
            return rows if isinstance(rows, list) else []
        except Exception as e:
            logger.error("search_user_memories RPC failed for UID %s: %s", user_id, e)
            return []

    @staticmethod
    def ingest_user_profile(user_id: str, profile: Dict[str, Any]) -> Dict[str, Any]:
        """Transforms user profile information into semantic RAG content for UID."""
        email = profile.get("email") or ""
        gh_user = profile.get("github_username") or ""
        name = profile.get("full_name") or gh_user or "User"
        tier = profile.get("tier") or "Developer"

        content = (
            f"User Profile for authenticated UID '{user_id}': "
            f"Name: {name}. GitHub username: '{gh_user}'. Primary email: '{email}'. "
            f"Account tier: {tier}. Integrated with ALONE Cloud Engine & GitHub App Authorization. "
            f"Role: Owner / Authorized Developer."
        )

        return UserRAGMemoryEngine.ingest_user_data(
            user_id=user_id,
            title="User Profile & Identity Context",
            content=content,
            category="USER_PROFILE",
            metadata={"github_username": gh_user, "email": email, "type": "profile"},
            importance_score=1.0
        )

    @staticmethod
    def ingest_user_repositories(user_id: str, repositories: List[Any]) -> Dict[str, Any]:
        """Embeds authorized repositories as searchable semantic context for UID."""
        saved_count = 0
        for repo in repositories:
            full_name = getattr(repo, "full_name", None) or (repo.get("full_name") if isinstance(repo, dict) else "")
            name = getattr(repo, "name", None) or (repo.get("name") if isinstance(repo, dict) else "")
            is_private = getattr(repo, "private", None) or (repo.get("is_private") if isinstance(repo, dict) else False)
            branch = getattr(repo, "default_branch", None) or (repo.get("default_branch") if isinstance(repo, dict) else "main")
            html_url = getattr(repo, "html_url", None) or (repo.get("html_url") if isinstance(repo, dict) else f"https://github.com/{full_name}")

            content = (
                f"Authorized GitHub Repository for user UID '{user_id}': "
                f"Full Name: '{full_name}'. Repository Name: '{name}'. "
                f"Default Branch: '{branch}'. Visibility: {'Private' if is_private else 'Public'}. "
                f"URL: {html_url}. Access granted via official ALONE GitHub App."
            )

            res = UserRAGMemoryEngine.ingest_user_data(
                user_id=user_id,
                title=f"Repository: {full_name}",
                content=content,
                category="GITHUB_REPOSITORY",
                metadata={"full_name": full_name, "is_private": is_private, "branch": branch},
                importance_score=0.9
            )
            if res.get("success"):
                saved_count += res.get("saved", 0)

        return {"success": True, "saved_repositories": len(repositories), "chunks_saved": saved_count}

    @staticmethod
    def delete_user_rag(user_id: str) -> int:
        """Purges all user RAG memories from Supabase when the user deletes their account."""
        user_id = str(user_id).strip()
        if not user_id:
            return 0

        base_url = _supabase_url()
        if not base_url:
            return 0

        rpc_url = f"{base_url}/rest/v1/rpc/delete_user_rag_memories_by_uid"
        headers = _supabase_headers(service_role=True)
        try:
            count = _post(rpc_url, {"target_user_id": user_id}, headers)
            return int(count) if isinstance(count, (int, float)) else 0
        except Exception as e:
            logger.error("delete_user_rag failed for UID %s: %s", user_id, e)
            return 0

    @staticmethod
    def format_user_rag_context(memories: List[Dict[str, Any]]) -> str:
        """Renders retrieved user RAG memories into a clean prompt context block."""
        if not memories:
            return "No prior user memory context found."
        blocks = []
        for m in memories:
            category = m.get("category", "USER_DATA")
            title = m.get("title", "Memory")
            sim = m.get("similarity", 0.0)
            content = m.get("content", "")
            blocks.append(f"[{category}] {title} (Similarity: {sim:.2f}):\n{content}")
        return "\n\n".join(blocks)
