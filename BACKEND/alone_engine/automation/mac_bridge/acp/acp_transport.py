"""ALONE — ACP Process Manager & Async JSON-RPC Stdio Transport."""

import asyncio
import json
import logging
import os
import shutil
from typing import Any, Awaitable, Callable, Dict, Optional

logger = logging.getLogger("alone.acp.transport")


class AcpProcessManager:
    """Manages `agy acp --stdio` child process lifecycle with isolated stderr."""

    DEFAULT_PATHS = [
        os.path.expanduser("~/.local/bin/agy"),
        os.path.expanduser("~/.gemini/bin/agy"),
        "/usr/local/bin/agy",
        "/usr/bin/agy",
    ]

    def __init__(self, workspace_path: str, dangerously_skip_permissions: bool = False):
        self.workspace_path = workspace_path
        self.dangerously_skip_permissions = dangerously_skip_permissions
        self.executable = self._locate_executable()
        self.process: Optional[asyncio.subprocess.Process] = None
        self._stderr_task: Optional[asyncio.Task] = None
        self._started_env_sig: Optional[tuple] = None

    def _locate_executable(self) -> str:
        found = shutil.which("agy")
        if found and os.path.isfile(found) and os.access(found, os.X_OK):
            return found
        for c in self.DEFAULT_PATHS:
            if os.path.isfile(c) and os.access(c, os.X_OK):
                return c
        return "agy"

    @property
    def is_running(self) -> bool:
        return self.process is not None and self.process.returncode is None

    async def start(self) -> None:
        env_sig = (os.environ.get("GH_TOKEN", ""), os.environ.get("GIT_SSH_COMMAND", ""))
        if self.is_running:
            if self._started_env_sig == env_sig:
                return
            logger.info("GitHub environment changed; restarting ACP server to propagate credentials.")
            await self.stop()
        cmd = [self.executable, "acp", "--stdio"]
        if self.dangerously_skip_permissions:
            cmd.append("--dangerously-skip-permissions")
        logger.info(f"Starting ACP server: {' '.join(cmd)} in {self.workspace_path}")
        self.process = await asyncio.create_subprocess_exec(
            *cmd,
            stdin=asyncio.subprocess.PIPE,
            stdout=asyncio.subprocess.PIPE,
            stderr=asyncio.subprocess.PIPE,
            cwd=self.workspace_path,
            env=os.environ.copy(),
        )
        self._started_env_sig = env_sig
        self._stderr_task = asyncio.create_task(self._drain_stderr())

    async def _drain_stderr(self) -> None:
        if not self.process or not self.process.stderr:
            return
        try:
            while self.is_running:
                line = await self.process.stderr.readline()
                if not line:
                    break
                logger.debug(f"[agy-acp stderr] {line.decode('utf-8', errors='replace').rstrip()}")
        except Exception:
            pass

    async def stop(self) -> None:
        if self._stderr_task:
            self._stderr_task.cancel()
        if self.process and self.process.returncode is None:
            self.process.terminate()
            try:
                await asyncio.wait_for(self.process.wait(), timeout=3.0)
            except asyncio.TimeoutError:
                self.process.kill()
        self.process = None


class AcpJsonRpcTransport:
    """Bidirectional JSON-RPC 2.0 transport over ACP stdin/stdout."""

    def __init__(
        self,
        proc_manager: AcpProcessManager,
        on_server_request: Optional[Callable[[str, Dict[str, Any]], Awaitable[Dict[str, Any]]]] = None,
    ):
        self.proc_manager = proc_manager
        self.on_server_request = on_server_request
        self._next_id = 1
        self._pending: Dict[int, asyncio.Future] = {}
        self.notifications: asyncio.Queue[Dict[str, Any]] = asyncio.Queue()
        self._reader_task: Optional[asyncio.Task] = None
        self._write_lock = asyncio.Lock()

    async def start(self) -> None:
        await self.proc_manager.start()
        if self._reader_task is None or self._reader_task.done():
            self._reader_task = asyncio.create_task(self._read_loop())

    async def _read_loop(self) -> None:
        proc = self.proc_manager.process
        if not proc or not proc.stdout:
            return
        while self.proc_manager.is_running:
            raw = await proc.stdout.readline()
            if not raw:
                break
            text = raw.decode("utf-8", errors="replace").strip()
            if not text:
                continue
            try:
                msg = json.loads(text)
            except json.JSONDecodeError:
                logger.warning(f"Malformed JSON-RPC line from ACP: {text[:120]}")
                continue

            # Response to our request
            if "id" in msg and ("result" in msg or "error" in msg):
                req_id = msg["id"]
                fut = self._pending.pop(req_id, None)
                if fut and not fut.done():
                    if "error" in msg:
                        fut.set_exception(RuntimeError(str(msg["error"])))
                    else:
                        fut.set_result(msg.get("result"))
            # Server-initiated request (e.g., session/request_permission)
            elif "id" in msg and "method" in msg:
                asyncio.create_task(self._handle_server_request(msg["id"], msg["method"], msg.get("params") or {}))
            # Async notification (e.g., session/update)
            elif "method" in msg:
                await self.notifications.put(msg)

    async def _handle_server_request(self, req_id: Any, method: str, params: Dict[str, Any]) -> None:
        try:
            if self.on_server_request:
                result = await self.on_server_request(method, params)
            else:
                result = {"outcome": {"outcome": "cancelled"}}
            await self._send_raw({"jsonrpc": "2.0", "id": req_id, "result": result})
        except Exception as exc:
            await self._send_raw({"jsonrpc": "2.0", "id": req_id, "error": {"code": -32000, "message": str(exc)}})

    async def _send_raw(self, payload: Dict[str, Any]) -> None:
        proc = self.proc_manager.process
        if not proc or not proc.stdin:
            raise RuntimeError("ACP process stdin unavailable")
        async with self._write_lock:
            line = json.dumps(payload) + "\n"
            proc.stdin.write(line.encode("utf-8"))
            await proc.stdin.drain()

    async def request(self, method: str, params: Optional[Dict[str, Any]] = None, timeout: float = 120.0) -> Any:
        if not self.proc_manager.is_running:
            await self.start()
        req_id = self._next_id
        self._next_id += 1
        loop = asyncio.get_running_loop()
        fut: asyncio.Future = loop.create_future()
        self._pending[req_id] = fut
        await self._send_raw({"jsonrpc": "2.0", "id": req_id, "method": method, "params": params or {}})
        try:
            return await asyncio.wait_for(fut, timeout=timeout)
        finally:
            self._pending.pop(req_id, None)

    async def notify(self, method: str, params: Optional[Dict[str, Any]] = None) -> None:
        await self._send_raw({"jsonrpc": "2.0", "method": method, "params": params or {}})

    async def close(self) -> None:
        if self._reader_task:
            self._reader_task.cancel()
        await self.proc_manager.stop()
