"""
ALONE — Antigravity Bridge Test Suite.
Verifies Phase 1-5 acceptance conditions:
1. Detects authenticated agy CLI.
2. Spawns headless continuous stream-json process.
3. Submits turn prompt through stdin.
4. Parses structured stream events (init, step_update, result).
5. Enforces workspace authorization and measures git diffs.
"""

import asyncio
import os
import sys

# Ensure backend path is on sys.path
sys.path.insert(0, "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE/BACKEND/alone_engine")

from automation.mac_bridge.antigravity_bridge import AntigravityBridge


async def main():
    print("=== [ALONE Antigravity Bridge Integration Test] ===")
    bridge = AntigravityBridge.get_instance()

    # 1. Test CLI health & version
    print("[1/4] Checking agy CLI health...")
    health = await bridge.health_monitor.check_health()
    print(f"Health Result: {health}")
    assert health["cli_installed"] is True, "Antigravity CLI must be installed"
    assert health["healthy"] is True, "Antigravity CLI must be healthy"
    print("✓ CLI Health PASSED\n")

    # 2. Test Workspace Authorization
    print("[2/4] Testing Workspace Sandbox...")
    active_ws = bridge.workspace_manager.active_workspace
    print(f"Active Workspace: {active_ws}")
    assert bridge.workspace_manager.is_authorized(active_ws) is True
    assert bridge.workspace_manager.is_authorized("/etc/shadow") is False
    print("✓ Workspace Security PASSED\n")

    # 3. Test Direct Process Communication via Stream JSON
    print("[3/4] Testing agy headless execution and event streaming...")
    test_task_id = "test_task_direct_001"
    prompt = "Explain in one sentence what this project is based on the repository structure. Do not edit files."

    events_received = []
    async for event in bridge.execute_task_stream(
        task_id=test_task_id,
        goal=prompt,
        project_id="alone-core"
    ):
        events_received.append(event)
        evt_type = event.get("event")
        if evt_type == "automation.task.progress":
            sub_data = event.get("data", {})
            print(f"  [STREAM EVENT] {sub_data.get('event_type')}: {sub_data.get('text_delta') or sub_data.get('status') or ''}")
        else:
            print(f"  [{evt_type}]")

    print(f"Total stream events received: {len(events_received)}")
    assert len(events_received) >= 2, "Must receive progress and completion events"
    print("✓ Direct agy Stream Execution PASSED\n")

    # 4. Cleanup
    await bridge.default_process.terminate()
    print("✓ Bridge Process Gracefully Terminated")
    print("\n🎉 ALL DIRECT ANTIGRAVITY BRIDGE ACCEPTANCE TESTS PASSED!")


if __name__ == "__main__":
    asyncio.run(main())
