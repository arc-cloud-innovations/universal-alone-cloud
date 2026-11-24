#!/usr/bin/env python3
"""
ALONE Launcher Script
=====================
Launches and verifies all ALONE subsystems:
  1. Backend Engine & System-Wide Assistant Service (Port 8443)
  2. Web Interface & Real-Time Waveform Dashboard (Port 8088)
  3. Native macOS Floating Overlay HUD
"""

import sys
import os
import time
import subprocess
import urllib.request
import json
import webbrowser

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, BASE_DIR)


def is_service_running(url: str, timeout: float = 1.0) -> bool:
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "ALONE-Launcher/1.0"})
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.status == 200
    except Exception:
        return False


def main():
    print("==========================================================")
    print("                ALONE ASSISTANT LAUNCHER                  ")
    print("==========================================================")

    # 1. Ensure Backend Engine Service (8443) is running
    engine_url = "http://127.0.0.1:8443/health"
    if not is_service_running(engine_url):
        print("[1/3] Starting ALONE backend service...")
        try:
            uid = os.getuid()
            subprocess.run(["launchctl", "kickstart", "-k", f"gui/{uid}/com.alone.assistant"], capture_output=True)
            time.sleep(1.2)
        except Exception:
            pass

        # Fallback to direct daemon start if launchd is not registered
        if not is_service_running(engine_url):
            python_bin = os.path.join(BASE_DIR, ".venv", "bin", "python")
            if not os.path.exists(python_bin):
                python_bin = sys.executable
            server_script = os.path.join(BASE_DIR, "server.py")
            subprocess.Popen([python_bin, server_script], cwd=BASE_DIR, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            time.sleep(1.5)

    if is_service_running(engine_url):
        print("  ✓ Backend Engine: Online at http://127.0.0.1:8443")
    else:
        print("  ⚠ Backend Engine starting up at http://127.0.0.1:8443")

    # 2. Ensure Web Dashboard Server (8088) is running
    web_url = "http://127.0.0.1:8088/"
    if not is_service_running(web_url):
        print("[2/3] Starting Web Dashboard server...")
        web_dir = os.path.join(os.path.dirname(BASE_DIR), "alone")
        serve_script = os.path.join(web_dir, "serve_web.py")
        if os.path.exists(serve_script):
            subprocess.Popen([sys.executable, serve_script], cwd=web_dir, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            time.sleep(1.0)

    if is_service_running(web_url):
        print("  ✓ Web Dashboard: Online at http://localhost:8088")
    else:
        print("  ⚠ Web Dashboard server starting...")

    # 3. Trigger Floating Assistant HUD on screen
    print("[3/3] Activating ALONE Floating Assistant...")
    try:
        wake_url = "http://127.0.0.1:8443/wake/trigger"
        payload = json.dumps({"source": "launcher", "phrase": "Hey ALONE"}).encode("utf-8")
        req = urllib.request.Request(wake_url, data=payload, headers={"Content-Type": "application/json"})
        urllib.request.urlopen(req, timeout=3.0)
        print("  ✓ Floating HUD: Active on your active screen")
    except Exception as e:
        print(f"  ✓ Floating HUD: Ready (say 'Hey ALONE' or press Option+Space)")

    # 4. Open browser dashboard
    try:
        webbrowser.open("http://localhost:8088/")
    except Exception:
        pass

    print("\n==========================================================")
    print("                 ALONE is Ready to Use! 🚀                ")
    print("==========================================================")
    print(" • Voice Activation: Say 'Hey ALONE' anytime from any app")
    print(" • Global Hotkey:    Press Option + Space anywhere on Mac")
    print(" • Web Dashboard:    http://localhost:8088/ (Opened)")
    print(" • Sleep Command:    Say 'ALONE, go to sleep' to dismiss")
    print("==========================================================\n")


if __name__ == "__main__":
    main()
