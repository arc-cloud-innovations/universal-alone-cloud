"""ALONE Backend Connection Manager supporting Development, Staging, and Production."""

import json
import os
from pathlib import Path
from typing import Any, Dict, Optional
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from src.authentication.auth_manager import AuthenticationManager
from src.diagnostics.logger import ConnectionStatus, DiagnosticsSnapshot, get_safe_logger

logger = get_safe_logger("alone.bridge.connection")


class AloneConnectionManager:
    """Connects the Antigravity Bridge plugin to ALONE's Vercel backend over HTTPS."""

    def __init__(
        self,
        env_name: Optional[str] = None,
        config_path: Optional[Path] = None,
        auth_manager: Optional[AuthenticationManager] = None,
    ) -> None:
        cfg_file = config_path or (Path(__file__).resolve().parents[2] / "configuration" / "default.json")
        raw = json.loads(cfg_file.read_text(encoding="utf-8"))
        self.env_name = (env_name or os.getenv("ALONE_ENV") or raw.get("default_environment", "production")).lower()
        envs = raw.get("environments", {})
        if self.env_name not in envs:
            raise ValueError(f"Unsupported ALONE_ENV: {self.env_name}")
        self.env_cfg: Dict[str, Any] = envs[self.env_name]
        self.backend_url = (os.getenv("ALONE_BACKEND_URL") or self.env_cfg["backend_url"]).rstrip("/")
        self.timeout_s = int(self.env_cfg.get("request_timeout_s", 20))
        self.user_token = os.getenv("ALONE_USER_TOKEN", "").strip()
        self.auth = auth_manager or AuthenticationManager(
            device_id=os.getenv("ALONE_BRIDGE_DEVICE_ID", "bridge_antigravity_host"),
            shared_secret=os.getenv("ALONE_WORKER_HMAC_SECRET", ""),
        )
        self.diagnostics = DiagnosticsSnapshot(connection_status=ConnectionStatus.DISCONNECTED)

    def has_credentials(self) -> bool:
        return bool(self.auth._secret or self.user_token or os.getenv("ALONE_USER_TOKEN", "").strip())

    def _auth_headers(self, body: bytes = b"") -> Dict[str, str]:
        headers: Dict[str, str] = {}
        if self.auth._secret:
            headers.update(self.auth.sign_request(body))
        tok = self.user_token or os.getenv("ALONE_USER_TOKEN", "").strip()
        if tok:
            headers["Authorization"] = f"Bearer {tok}"
        return headers

    def validate_service_identity(self) -> bool:
        self.diagnostics.connection_status = ConnectionStatus.CONNECTING
        try:
            req = Request(f"{self.backend_url}/health", method="GET")
            with urlopen(req, timeout=self.timeout_s) as resp:
                ok = 200 <= resp.status < 300
                self.diagnostics.connection_status = ConnectionStatus.READY if ok else ConnectionStatus.ERROR
                self.diagnostics.auth_status = "AUTHENTICATED" if (ok and self.has_credentials()) else ("PUBLIC_HEALTH_ONLY" if ok else "ERROR")
                return ok
        except (URLError, HTTPError, TimeoutError) as exc:
            self.diagnostics.connection_status = ConnectionStatus.ERROR
            self.diagnostics.record_error(f"Service identity check failed: {exc}")
            return False

    def post_signed(self, path: str, payload: Dict[str, Any]) -> Dict[str, Any]:
        body = json.dumps(payload).encode("utf-8")
        headers = {"Content-Type": "application/json"}
        headers.update(self._auth_headers(body))
        req = Request(f"{self.backend_url}{path}", data=body, headers=headers, method="POST")
        with urlopen(req, timeout=self.timeout_s) as resp:
            return json.loads(resp.read().decode("utf-8"))

    def get_json(self, path: str, bearer_token: Optional[str] = None) -> Dict[str, Any]:
        headers = self._auth_headers()
        if bearer_token:
            headers["Authorization"] = f"Bearer {bearer_token}"
        req = Request(f"{self.backend_url}{path}", headers=headers, method="GET")
        with urlopen(req, timeout=self.timeout_s) as resp:
            return json.loads(resp.read().decode("utf-8"))
