#!/usr/bin/env python3
import sys
import os

# Ensure the root package is in sys.path
sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from app.main import cli

if __name__ == "__main__":
    cli()
