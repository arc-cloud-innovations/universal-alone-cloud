"""
ALONE — Antigravity Process Manager.
Spawns and manages the persistent `agy` CLI process:
- Locates authenticated agy binary
- Spawns subprocess with `--input-format stream-json --output-format stream-json`
- Maintains stdin / stdout / stderr streaming pipes
- Feeds user turn prompts and consumes structured JSON events asynchronously
- Automatically detects crashes and recovers sessions
"""

import asyncio
import json
import logging
import os
import shutil
from typing import Any, AsyncGenerator, Dict, List, Optional
from automation.mac_bridge.antigravity_stream_parser import (
    AgentInitEvent,
    AgentResultEvent,
    AgentStepUpdateEvent,
    AntigravityStreamParser,
)

logger = logging.getLogger("alone_agy_process")


class AntigravityProcessManager:
    """Manages the lifecycle of continuous agy headless process sessions."""

    DEFAULT_PATHS = [
        os.path.expanduser("~/.local/bin/agy"),
        os.path.expanduser("~/.gemini/bin/agy"),
        "/usr/local/bin/agy",
        "/usr/bin/agy",
    ]

    def __init__(self, workspace_path: str):
        self.workspace_path = workspace_path
        self._executable = self._locate_executable()
        self._process: Optional[asyncio.subprocess.Process] = None
        self._conversation_id: Optional[str] = None
        self._is_ready = False
        self._lock = asyncio.Lock()

    def _locate_executable(self) -> str:
        which_path = shutil.which("agy")
        if which_path and os.path.isfile(which_path) and os.access(which_path, os.X_OK):
            return which_path
        for candidate in self.DEFAULT_PATHS:
            if os.path.isfile(candidate) and os.access(candidate, os.X_OK):
                return candidate
        return "agy"

    @property
    def executable_path(self) -> str:
        return self._executable

    @property
    def is_running(self) -> bool:
        return self._process is not None and self._process.returncode is None

    @property
    def conversation_id(self) -> Optional[str]:
        return self._conversation_id

    async def verify_cli_health(self) -> Dict[str, Any]:
        """Runs a health check on the installed agy executable."""
        try:
            proc = await asyncio.create_subprocess_exec(
                self._executable,
                "--version",
                stdout=asyncio.subprocess.PIPE,
                stderr=asyncio.subprocess.PIPE,
            )
            stdout, stderr = await asyncio.wait_for(proc.communicate(), timeout=5.0)
            version_str = stdout.decode().strip()
            return {
                "installed": True,
                "executable": self._executable,
                "version": version_str,
                "returncode": proc.returncode,
            }
        except Exception as e:
            return {
                "installed": False,
                "executable": self._executable,
                "error": str(e),
            }

    async def start_session(self) -> None:
        """Starts a persistent continuous headless agy process."""
        async with self._lock:
            if self.is_running:
                return

            logger.info(f"Starting persistent agy stream-json process in: {self.workspace_path}")
            self._process = await asyncio.create_subprocess_exec(
                self._executable,
                "--input-format",
                "stream-json",
                "--output-format",
                "stream-json",
                "--dangerously-skip-permissions",
                stdin=asyncio.subprocess.PIPE,
                stdout=asyncio.subprocess.PIPE,
                stderr=asyncio.subprocess.PIPE,
                cwd=self.workspace_path,
            )
            self._is_ready = True

    async def send_prompt_and_stream(
        self, prompt_text: str
    ) -> AsyncGenerator[Dict[str, Any], None]:
        """Submits a development prompt to the continuous agy process and streams back events."""
        if not self.is_running:
            await self.start_session()

        if not self._process or not self._process.stdin or not self._process.stdout:
            raise RuntimeError("Antigravity process pipes not initialized")

        # Format turn message conforming to Google Antigravity stream-json input specification
        payload = {
            "event": "user",
            "message": {
                "content": prompt_text
            }
        }
        line_to_send = json.dumps(payload) + "\n"
        self._process.stdin.write(line_to_send.encode("utf-8"))
        await self._process.stdin.drain()

        # Stream lines until turn result is reached
        while self.is_running:
            raw_line = await self._process.stdout.readline()
            if not raw_line:
                break

            decoded = raw_line.decode("utf-8", errors="replace").strip()
            if not decoded:
                continue

            event_obj = AntigravityStreamParser.extract_event(decoded)
            if not event_obj:
                continue

            if isinstance(event_obj, AgentInitEvent):
                self._conversation_id = event_obj.conversation_id
                yield {
                    "event_type": "INIT",
                    "conversation_id": event_obj.conversation_id,
                    "cwd": event_obj.cwd,
                    "tools_count": len(event_obj.tools),
                }

            elif isinstance(event_obj, AgentStepUpdateEvent):
                yield {
                    "event_type": "STEP_UPDATE",
                    "step_index": event_obj.step_index,
                    "state": event_obj.state,
                    "step_type": event_obj.step_type,
                    "text_delta": event_obj.text_delta,
                    "duration_seconds": event_obj.duration_seconds,
                    "usage": event_obj.usage,
                }

            elif isinstance(event_obj, AgentResultEvent):
                yield {
                    "event_type": "RESULT",
                    "status": event_obj.status,
                    "response": event_obj.response,
                    "duration_seconds": event_obj.duration_seconds,
                    "num_turns": event_obj.num_turns,
                    "usage": event_obj.usage,
                }
                # End of current turn
                break

            elif isinstance(event_obj, dict):
                yield event_obj

    async def terminate(self) -> None:
        """Gracefully terminates the persistent agy process."""
        async with self._lock:
            if self._process and self._process.returncode is None:
                try:
                    self._process.terminate()
                    await asyncio.wait_for(self._process.wait(), timeout=3.0)
                except Exception:
                    self._process.kill()
            self._process = None
            self._is_ready = False
