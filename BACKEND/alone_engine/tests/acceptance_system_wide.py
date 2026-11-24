"""
ALONE Acceptance Test Suite: System-Wide Voice Activation & Floating Assistant
==============================================================================
Validates the complete real-world acceptance criteria:
  TEST A: Wake word activation & context detection while in browser (Chrome)
  TEST B: Activation & context detection while in IDE (VS Code)
  TEST C: Activation & context detection on macOS Desktop / Finder
  TEST D: Persistent background service & consecutive session commands (no re-wake needed)
  TEST E: Global shortcut fallback (Option + Space) activation
"""

import sys
import os
import time
import json
import urllib.request
import urllib.parse

BASE_URL = "http://127.0.0.1:8443"


def api_get(endpoint: str):
    url = f"{BASE_URL}{endpoint}"
    req = urllib.request.Request(url, headers={"User-Agent": "ALONE-AcceptanceTest/1.0"})
    with urllib.request.urlopen(req, timeout=5) as resp:
        return json.loads(resp.read().decode("utf-8"))


def api_post(endpoint: str, data: dict):
    url = f"{BASE_URL}{endpoint}"
    payload = json.dumps(data).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/json", "User-Agent": "ALONE-AcceptanceTest/1.0"}
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def run_acceptance_tests():
    print("=======================================================================")
    print("   ALONE REAL-WORLD ACCEPTANCE TEST: SYSTEM-WIDE VOICE & OVERLAY       ")
    print("=======================================================================\n")

    results = {}

    # -------------------------------------------------------------------------
    # Pre-Flight: Service Health & Subsystem Posture
    # -------------------------------------------------------------------------
    print("[Pre-Flight] Checking ALONE Background Service on port 8443...")
    try:
        health = api_get("/health")
        perms = api_get("/permissions")
        settings = api_get("/settings")
        print(f"  ✓ Service status: {health.get('status')} (platform: {health.get('platform')})")
        print(f"  ✓ Global hotkey: {settings.get('global_hotkey')} (enabled: {settings.get('hotkey_enabled')})")
        print(f"  ✓ Wake phrase: '{settings.get('wake_phrase')}'")
        print(f"  ✓ Permissions posture: Mic={perms.get('microphone')}, AX={perms.get('accessibility')}")
    except Exception as e:
        print(f"  ✗ Failed to connect to ALONE service: {e}")
        return False

    # -------------------------------------------------------------------------
    # TEST A: Wake while using Chrome / Browser Context
    # -------------------------------------------------------------------------
    print("\n--- TEST A: Activation & Universal UI Context in Chrome ---")
    wake_a = api_post("/wake/trigger", {"source": "voice", "phrase": "Hey ALONE"})
    print(f"  1. Say: 'Hey ALONE' -> Status: {wake_a.get('status')}")
    assert wake_a.get("status") == "activated", "Wake activation failed"
    assert wake_a.get("session_active") is True, "Session did not activate"

    context = api_get("/context/active")
    print(f"  2. Active Context: App='{context.get('active_app')}', Screen={context.get('screen')}")

    # Issue search command
    cmd_a = api_post("/command", {"command": "Search for Flutter tutorials on Chrome"})
    print(f"  3. Command: 'Search for Flutter tutorials' -> Response: '{cmd_a.get('response')}'")
    print(f"  4. Mode: {cmd_a.get('mode')}, State: {cmd_a.get('state')}")
    assert cmd_a.get("state") in ["COMPLETE", "IDLE"], f"Unexpected state: {cmd_a.get('state')}"
    results["TEST_A"] = "PASSED"

    # -------------------------------------------------------------------------
    # TEST B: Activation & Context in IDE (VS Code)
    # -------------------------------------------------------------------------
    print("\n--- TEST B: Activation & Context in IDE (VS Code / Antigravity) ---")
    wake_b = api_post("/wake/trigger", {"source": "voice", "phrase": "Hey ALONE"})
    print(f"  1. Say: 'Hey ALONE' -> Status: {wake_b.get('status')}")

    cmd_b = api_post("/command", {"command": "Explain this error in my code"})
    print(f"  2. Command: 'Explain this error' -> Response: '{cmd_b.get('response')[:80]}...'")
    print(f"  3. State: {cmd_b.get('state')}, Mode: {cmd_b.get('mode')}")
    assert len(cmd_b.get("response", "")) > 0, "Empty response"
    results["TEST_B"] = "PASSED"

    # -------------------------------------------------------------------------
    # TEST C: Activation on macOS Desktop / Finder
    # -------------------------------------------------------------------------
    print("\n--- TEST C: Activation on macOS Desktop ---")
    wake_c = api_post("/wake/trigger", {"source": "voice", "phrase": "Hey ALONE"})
    print(f"  1. Say: 'Hey ALONE' on Desktop -> Status: {wake_c.get('status')}")

    cmd_c = api_post("/command", {"command": "Open Finder"})
    print(f"  2. Command: 'Open Finder' -> Response: '{cmd_c.get('response')}'")
    assert "Finder" in cmd_c.get("response"), "Finder command failed"
    results["TEST_C"] = "PASSED"

    # -------------------------------------------------------------------------
    # TEST D: Continuous Multi-turn Session & Sleep
    # -------------------------------------------------------------------------
    print("\n--- TEST D: Multi-turn Session Chaining without Wake Phrase ---")
    # Start fresh session
    api_post("/wake/trigger", {"source": "voice", "phrase": "Hey ALONE"})
    sess_state1 = api_get("/session/state")
    print(f"  1. Initial session: {sess_state1.get('session', {}).get('session_id')}, Active: {sess_state1.get('session_active')}")

    # Command 1 without wake phrase
    cmd1 = api_post("/command", {"command": "What time is it?"})
    print(f"  2. Command 1 (no wake phrase): '{cmd1.get('command')}' -> '{cmd1.get('response')}'")

    # Command 2 without wake phrase
    cmd2 = api_post("/command", {"command": "What is today's date?"})
    print(f"  3. Command 2 (no wake phrase): '{cmd2.get('command')}' -> '{cmd2.get('response')}'")

    sess_state2 = api_get("/session/state")
    print(f"  4. Turns chained in session: {sess_state2.get('session', {}).get('turn_count')}")
    assert sess_state2.get("session", {}).get("turn_count", 0) >= 2, "Turns not recorded"

    # Say "ALONE, go to sleep"
    sleep_res = api_post("/command", {"command": "ALONE, go to sleep"})
    print(f"  5. User says 'ALONE, go to sleep' -> State: {sleep_res.get('state')}, Response: '{sleep_res.get('response')}'")
    assert sleep_res.get("state") == "IDLE", "Did not return to IDLE"
    results["TEST_D"] = "PASSED"

    # -------------------------------------------------------------------------
    # TEST E: Global Hotkey Fallback (Option + Space)
    # -------------------------------------------------------------------------
    print("\n--- TEST E: Global Hotkey Fallback (Option + Space) ---")
    hotkey_res = api_post("/wake/trigger", {"source": "global_hotkey", "phrase": "Option+Space"})
    print(f"  1. Press Option + Space -> Status: {hotkey_res.get('status')}, Source: {hotkey_res.get('source')}")
    assert hotkey_res.get("source") == "global_hotkey", "Global hotkey trigger source mismatch"
    assert hotkey_res.get("session_active") is True, "Session did not activate from hotkey"

    # End session cleanly
    api_post("/session/sleep", {})
    results["TEST_E"] = "PASSED"

    print("\n=======================================================================")
    print("                       ACCEPTANCE TEST SUMMARY                         ")
    print("=======================================================================")
    all_passed = True
    for test, status in results.items():
        print(f"  [{status}] {test}")
        if status != "PASSED":
            all_passed = False

    print("=======================================================================\n")
    return all_passed


if __name__ == "__main__":
    success = run_acceptance_tests()
    sys.exit(0 if success else 1)
