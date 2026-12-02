#!/usr/bin/env python3
import os
import sys
import subprocess
import shutil

ROOT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def run():
    print("========================================")
    print("       ALONE Environment Setup")
    print("========================================")

    # 1. Check Python version
    major, minor = sys.version_info[:2]
    if (major, minor) < (3, 10):
        print(f"Error: Python 3.10+ is required. Found {major}.{minor}.")
        sys.exit(1)
    print(f"✓ Python version: {major}.{minor}")

    # 2. Copy .env.example to .env if not exists
    env_file = os.path.join(ROOT_DIR, ".env")
    env_example = os.path.join(ROOT_DIR, ".env.example")
    if not os.path.exists(env_file) and os.path.exists(env_example):
        shutil.copyfile(env_example, env_file)
        print("✓ Created .env configuration from .env.example")
    else:
        print("✓ .env file present")

    # 3. Verify SQLite DB path
    from app.database.database import Database
    db = Database(os.path.join(ROOT_DIR, "alone.db"))
    print("✓ SQLite database initialized")

    print("\nSetup successfully completed!")
    print("Run `python scripts/start.py --text` to start ALONE in text mode.")


if __name__ == "__main__":
    run()
