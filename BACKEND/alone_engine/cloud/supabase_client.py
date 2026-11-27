"""ALONE Cloud — Trusted Supabase Service-Role REST/RPC Client (Server-side only)."""

import os
import logging
from typing import Any, Dict, List, Optional
import httpx

logger = logging.getLogger("alone.cloud.supabase")


class SupabaseServiceClient:
    """Server-side Supabase client using SUPABASE_SERVICE_ROLE_KEY exclusively on Vercel/Worker."""

    def __init__(
        self,
        url: Optional[str] = None,
        service_key: Optional[str] = None,
        transport: Optional[httpx.AsyncBaseTransport] = None,
    ):
        self.url = (url or os.environ.get("SUPABASE_URL", "https://rikhxcqwtnljurvrulyv.supabase.co")).rstrip("/")
        self.service_key = (
            service_key
            or os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "")
            or os.environ.get("SUPABASE_KEY", "")
        ).strip()
        self._transport = transport

    @property
    def is_configured(self) -> bool:
        return bool(self.url and self.service_key)

    def _headers(self, prefer: Optional[str] = None) -> Dict[str, str]:
        h = {
            "apikey": self.service_key,
            "Authorization": f"Bearer {self.service_key}",
            "Content-Type": "application/json",
        }
        if prefer:
            h["Prefer"] = prefer
        return h

    def _client(self) -> httpx.AsyncClient:
        kwargs: Dict[str, Any] = {"timeout": 10.0}
        if self._transport is not None:
            kwargs["transport"] = self._transport
        return httpx.AsyncClient(**kwargs)

    async def select(self, table: str, query_params: str = "") -> List[Dict[str, Any]]:
        if not self.is_configured:
            raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY is not configured on backend")
        endpoint = f"{self.url}/rest/v1/{table}"
        if query_params:
            endpoint = f"{endpoint}?{query_params}"
        async with self._client() as client:
            resp = await client.get(endpoint, headers=self._headers())
            resp.raise_for_status()
            data = resp.json()
            return data if isinstance(data, list) else []

    async def insert(self, table: str, payload: Any, upsert: bool = False) -> List[Dict[str, Any]]:
        if not self.is_configured:
            raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY is not configured on backend")
        prefer = "resolution=merge-duplicates,return=representation" if upsert else "return=representation"
        endpoint = f"{self.url}/rest/v1/{table}"
        async with self._client() as client:
            resp = await client.post(endpoint, json=payload, headers=self._headers(prefer=prefer))
            resp.raise_for_status()
            data = resp.json()
            return data if isinstance(data, list) else ([data] if isinstance(data, dict) else [])

    async def update(self, table: str, match_query: str, payload: Dict[str, Any]) -> List[Dict[str, Any]]:
        if not self.is_configured:
            raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY is not configured on backend")
        endpoint = f"{self.url}/rest/v1/{table}?{match_query}"
        async with self._client() as client:
            resp = await client.patch(endpoint, json=payload, headers=self._headers(prefer="return=representation"))
            resp.raise_for_status()
            data = resp.json()
            return data if isinstance(data, list) else []

    async def rpc(self, fn_name: str, payload: Dict[str, Any]) -> Any:
        if not self.is_configured:
            raise RuntimeError("SUPABASE_SERVICE_ROLE_KEY is not configured on backend")
        endpoint = f"{self.url}/rest/v1/rpc/{fn_name}"
        async with self._client() as client:
            resp = await client.post(endpoint, json=payload, headers=self._headers())
            resp.raise_for_status()
            return resp.json() if resp.text else None
