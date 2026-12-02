#!/usr/bin/env bash
set -e

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ALONE_DIR="$(cd "$DIR/.." && pwd)"
BACKEND_DIR="$ALONE_DIR/backend/alone_engine"
DATABASE_PATH="$ALONE_DIR/database/alone.db"

echo "=================================================="
echo "          STARTING ALONE FASTAPI ENGINE           "
echo "=================================================="
echo "Database: $DATABASE_PATH"
echo "Backend:  $BACKEND_DIR"

export ALONE_DB_PATH="$DATABASE_PATH"

cd "$BACKEND_DIR"

if [ ! -f "$DATABASE_PATH" ]; then
    echo "⚠️ Warning: Database file not found at $DATABASE_PATH. Initializing..."
    touch "$DATABASE_PATH"
fi

echo "🚀 Launching uvicorn server on http://0.0.0.0:8000 (WebSocket: ws://0.0.0.0:8000/ws)..."
uvicorn server:app --host 0.0.0.0 --port 8000 --reload
