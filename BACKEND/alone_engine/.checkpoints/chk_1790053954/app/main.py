"""
ALONE Main Dispatcher
Starts the minimal ALONE server for the 'alone' Flutter project.
"""
import sys
import os
import uvicorn

# Ensure alone_engine root is on sys.path
BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if BASE_DIR not in sys.path:
    sys.path.insert(0, BASE_DIR)

from server import app


def main():
    print("================================================")
    print("      ALONE Minimal Engine Server Starting      ")
    print("      Connected to: http://127.0.0.1:8443       ")
    print("================================================")
    uvicorn.run(app, host="127.0.0.1", port=8443, log_level="info")


if __name__ == "__main__":
    main()
