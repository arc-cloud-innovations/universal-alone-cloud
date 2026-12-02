#!/usr/bin/env python3
"""Lifecycle hook for ALONE Antigravity Bridge (SessionStart, PreToolUse, Stop)."""

import argparse
import json
import os
import sys
from pathlib import Path

BRIDGE_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BRIDGE_ROOT))

from src.diagnostics.logger import get_safe_logger  # noqa: E402

logger = get_safe_logger("alone.bridge.hook")


def main() -> int:
    parser = argparse.ArgumentParser(description="ALONE Antigravity Bridge Lifecycle Hook")
    parser.add_argument("--event", required=True, choices=["SessionStart", "PreToolUse", "Stop"])
    args, _ = parser.parse_known_args()

    payload = {
        "plugin": "alone-antigravity-bridge",
        "event": args.event,
        "env": os.getenv("ALONE_ENV", "production"),
        "status": "ok",
    }
    logger.info("Lifecycle hook triggered: %s", args.event)
    sys.stdout.write(json.dumps(payload) + "\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
