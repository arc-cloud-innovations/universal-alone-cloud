#!/usr/bin/env bash
# ==============================================================================
# ALONE Antigravity Supabase Cloud Bridge Service Controller
# ==============================================================================

PROJECT_DIR="/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"
DAEMON_SCRIPT="$PROJECT_DIR/BACKEND/alone_engine/alone_antigravity_cloud_daemon.py"
PYTHON_BIN="$PROJECT_DIR/BACKEND/alone_engine/.venv-coding-agent/bin/python3"
PID_FILE="/tmp/alone_antigravity_daemon.pid"
LOG_FILE="/tmp/alone_antigravity_daemon.log"
PLIST_NAME="com.alone.antigravity.daemon"
PLIST_PATH="$HOME/Library/LaunchAgents/${PLIST_NAME}.plist"

cd "$PROJECT_DIR" || exit 1

case "$1" in
  start)
    if [ -f "$PID_FILE" ] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
      echo "ALONE Antigravity Cloud Daemon is already running (PID: $(cat "$PID_FILE"))."
      exit 0
    fi
    echo "Starting ALONE Antigravity Cloud Daemon..."
    nohup "$PYTHON_BIN" "$DAEMON_SCRIPT" > "$LOG_FILE" 2>&1 &
    echo $! > "$PID_FILE"
    sleep 2
    if kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
      echo "Daemon started successfully (PID: $(cat "$PID_FILE"))."
      echo "Logs: $LOG_FILE"
    else
      echo "Failed to start daemon. Check logs at $LOG_FILE"
    fi
    ;;

  stop)
    if [ -f "$PID_FILE" ]; then
      PID=$(cat "$PID_FILE")
      echo "Stopping ALONE Antigravity Cloud Daemon (PID: $PID)..."
      kill "$PID" 2>/dev/null || true
      rm -f "$PID_FILE"
      echo "Daemon stopped."
    else
      # Check if running by process match
      PIDS=$(pgrep -f "alone_antigravity_cloud_daemon.py")
      if [ -n "$PIDS" ]; then
        echo "Killing matching processes: $PIDS"
        kill $PIDS
      else
        echo "ALONE Antigravity Cloud Daemon is not running."
      fi
    fi
    ;;

  restart)
    $0 stop
    sleep 2
    $0 start
    ;;

  status)
    echo "=== ALONE Antigravity Cloud Bridge Status ==="
    RUNNING=false
    if [ -f "$PID_FILE" ] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
      echo "Local Process: RUNNING (PID: $(cat "$PID_FILE"))"
      RUNNING=true
    else
      PIDS=$(pgrep -f "alone_antigravity_cloud_daemon.py")
      if [ -n "$PIDS" ]; then
        echo "Local Process: RUNNING (PIDs: $PIDS)"
        RUNNING=true
      else
        echo "Local Process: STOPPED"
      fi
    fi

    echo ""
    echo "Querying Supabase Cloud for worker status..."
    "$PYTHON_BIN" -c "
import urllib.request, json
url = 'https://rikhxcqwtnljurvrulyv.supabase.co/rest/v1/automation_workers?select=*'
headers = {
    'apikey': 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8',
    'Authorization': 'Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InJpa2h4Y3F3dG5sanVydnJ1bHl2Iiwicm9sZSI6InNlcnZpY2Vfcm9sZSIsImlhdCI6MTc5MDU1NjkxOCwiZXhwIjoyMTA2MTMyOTE4fQ.2YvdpBBNn3RT7HqGbarGbpw32H7FJ1kEBgg3gFmcmz8'
}
try:
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=5) as resp:
        data = json.loads(resp.read().decode('utf-8'))
        if data:
            w = data[0]
            print(f'Supabase Cloud Worker: {w.get(\"worker_id\")} [{w.get(\"status\")}]')
            print(f'Last Heartbeat:        {w.get(\"last_heartbeat\")}')
            print(f'AGY CLI Version:       {w.get(\"agy_cli_version\")}')
            print(f'Active Workspace:      {w.get(\"active_workspace\")}')
        else:
            print('No worker record found in Supabase Cloud.')
except Exception as e:
    print(f'Failed to query Supabase: {e}')
"
    ;;

  logs)
    if [ -f "$LOG_FILE" ]; then
      tail -f "$LOG_FILE"
    else
      echo "No log file found at $LOG_FILE"
    fi
    ;;

  install-service)
    echo "Creating LaunchAgent: $PLIST_PATH"
    mkdir -p "$HOME/Library/LaunchAgents"
    cat <<EOF > "$PLIST_PATH"
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>Label</key>
    <string>${PLIST_NAME}</string>
    <key>ProgramArguments</key>
    <array>
        <string>${PYTHON_BIN}</string>
        <string>${DAEMON_SCRIPT}</string>
    </array>
    <key>WorkingDirectory</key>
    <string>${PROJECT_DIR}/BACKEND/alone_engine</string>
    <key>RunAtLoad</key>
    <true/>
    <key>KeepAlive</key>
    <true/>
    <key>StandardOutPath</key>
    <string>${LOG_FILE}</string>
    <key>StandardErrorPath</key>
    <string>${LOG_FILE}</string>
    <key>EnvironmentVariables</key>
    <dict>
        <key>PATH</key>
        <string>/Users/revengecompany/.local/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin:/opt/homebrew/bin</string>
    </dict>
</dict>
</plist>
EOF
    echo "Loading LaunchAgent..."
    launchctl unload "$PLIST_PATH" 2>/dev/null || true
    launchctl load "$PLIST_PATH"
    echo "LaunchAgent installed & started! It will automatically start on macOS boot."
    ;;

  uninstall-service)
    echo "Unloading and removing LaunchAgent: $PLIST_PATH"
    launchctl unload "$PLIST_PATH" 2>/dev/null || true
    rm -f "$PLIST_PATH"
    echo "LaunchAgent removed."
    ;;

  *)
    echo "Usage: $0 {start|stop|restart|status|logs|install-service|uninstall-service}"
    exit 1
    ;;
esac
