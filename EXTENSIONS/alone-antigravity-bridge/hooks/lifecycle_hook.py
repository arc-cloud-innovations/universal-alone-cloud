#!/usr/bin/env python3
"""Lifecycle hook for ALONE Antigravity Bridge (SessionStart, Stop)."""

import argparse
import os
import sys
from pathlib import Path

BRIDGE_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BRIDGE_ROOT))

from src.connection.connection_manager import AloneConnectionManager  # noqa: E402
from src.diagnostics.logger import get_safe_logger  # noqa: E402

logger = get_safe_logger("alone.bridge.hook")


def main() -> int:
    parser = argparse.ArgumentParser(description="ALONE Antigravity Bridge Lifecycle Hook")
    parser.add_argument("--event", required=True, choices=["SessionStart", "Stop"])
    args, _ = parser.parse_known_args()

    conn = AloneConnectionManager()
    conn.timeout_s = 3
    status = "ONLINE" if args.event == "SessionStart" else "IDLE"
    if conn.has_credentials():
        try:
            conn.post_signed(
                "/v1/cloud/worker/heartbeat",
                {
                    "connection_id": os.getenv("ALONE_CONNECTION_ID", "conn_antigravity_ide"),
                    "worker_id": conn.auth.device_id,
                    "status": status,
                    "mode": "ANTIGRAVITY_IDE",
                },
            )
        except Exception as exc:
            logger.debug("IDE heartbeat skipped: %s", exc)

    logger.info("Lifecycle hook triggered: %s (env=%s, status=%s)", args.event, conn.env_name, status)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
