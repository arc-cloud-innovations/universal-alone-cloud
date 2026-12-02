#!/usr/bin/env python3
"""Generates a standalone macOS ALONE.app Application Bundle.

Allows double-clicking ALONE.app directly from Finder, Spotlight, or Dock
without ever needing to open or interact with the Terminal.
"""

import os
import sys
import stat

PROJECT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
APP_BUNDLE = os.path.join(PROJECT_DIR, "ALONE.app")
CONTENTS_DIR = os.path.join(APP_BUNDLE, "Contents")
MACOS_DIR = os.path.join(CONTENTS_DIR, "MacOS")
RESOURCES_DIR = os.path.join(CONTENTS_DIR, "Resources")


def build_app_bundle():
    print(f"Generating ALONE macOS Application Bundle at: {APP_BUNDLE}")
    os.makedirs(MACOS_DIR, exist_ok=True)
    os.makedirs(RESOURCES_DIR, exist_ok=True)

    # 1. Write Info.plist
    info_plist = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleExecutable</key>
    <string>ALONE</string>
    <key>CFBundleIdentifier</key>
    <string>ai.alone.desktop</string>
    <key>CFBundleName</key>
    <string>ALONE</string>
    <key>CFBundleDisplayName</key>
    <string>ALONE Assistant</string>
    <key>CFBundlePackageType</key>
    <string>APPL</string>
    <key>CFBundleShortVersionString</key>
    <string>1.0.0</string>
    <key>CFBundleVersion</key>
    <string>1</string>
    <key>LSMinimumSystemVersion</key>
    <string>11.0</string>
    <key>NSHighResolutionCapable</key>
    <true/>
    <key>LSRequiresNativeExecution</key>
    <true/>
    <key>LSArchitecturePriority</key>
    <array>
        <string>arm64</string>
    </array>
    <key>NSMicrophoneUsageDescription</key>
    <string>ALONE requires microphone access for voice command detection.</string>
</dict>
</plist>
"""
    with open(os.path.join(CONTENTS_DIR, "Info.plist"), "w") as f:
        f.write(info_plist)

    # 2. Write executable launcher script
    venv_python = os.path.join(PROJECT_DIR, ".venv", "bin", "python")
    python_bin = venv_python if os.path.exists(venv_python) else sys.executable
    log_file = os.path.join(PROJECT_DIR, "alone_app.log")

    launcher_script = f"""#!/bin/bash
cd "{PROJECT_DIR}"
export PYTHONPATH="{PROJECT_DIR}:$PYTHONPATH"
export LANG="en_US.UTF-8"
export LC_ALL="en_US.UTF-8"

# Enforce native architecture on Apple Silicon to prevent Rosetta x86_64 incompatibility
CURRENT_ARCH=$(uname -m)
if [ "$CURRENT_ARCH" = "arm64" ]; then
    exec arch -arm64 "{python_bin}" "{os.path.join(PROJECT_DIR, 'scripts', 'launch_app.py')}" "$@" > "{log_file}" 2>&1
else
    exec "{python_bin}" "{os.path.join(PROJECT_DIR, 'scripts', 'launch_app.py')}" "$@" > "{log_file}" 2>&1
fi
"""

    launcher_path = os.path.join(MACOS_DIR, "ALONE")
    with open(launcher_path, "w") as f:
        f.write(launcher_script)

    # Make executable
    os.chmod(launcher_path, os.stat(launcher_path).st_mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH)

    print("✓ Successfully generated ALONE.app bundle!")
    print(f"  Double-click '{APP_BUNDLE}' in Finder to launch ALONE without Terminal.")


if __name__ == "__main__":
    build_app_bundle()
