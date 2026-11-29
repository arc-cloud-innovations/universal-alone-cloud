#!/usr/bin/env bash
# ALONE — Oracle Cloud (OCI) Always Free Ubuntu VM Setup for Antigravity CLI Worker
# Connects 24/7 directly to Vercel (https://aloneengine.vercel.app), Supabase, and GitHub (via SSH keys).
set -euo pipefail

APP_DIR="${APP_DIR:-$HOME/ALONE/BACKEND/alone_engine}"
REPO_URL="${REPO_URL:-https://github.com/arc-cloud-innovations/universal-alone-cloud.git}"

echo "=== 1. Installing system dependencies ==="
sudo apt-get update -y
sudo apt-get install -y git curl python3 python3-venv python3-pip openssh-client ca-certificates

echo "=== 2. Installing Antigravity CLI (agy) ==="
if [ ! -x "$HOME/.local/bin/agy" ]; then
  curl -fsSL https://antigravity.google/cli/install.sh | bash
fi
export PATH="$HOME/.local/bin:$PATH"
agy --version

echo "=== 3. Setting up ALONE backend workspace ==="
if [ ! -d "$APP_DIR" ]; then
  mkdir -p "$(dirname "$APP_DIR")"
  git clone "$REPO_URL" "$HOME/ALONE_CLOUD_REPO"
  APP_DIR="$HOME/ALONE_CLOUD_REPO"
fi

cd "$APP_DIR"
python3 -m venv .venv
source .venv/bin/activate
pip install --upgrade pip
if [ -f "api/requirements.txt" ]; then
  pip install -r api/requirements.txt
fi

echo "=== 4. Installing systemd service (alone-agy-worker) ==="
SERVICE_FILE="/etc/systemd/system/alone-agy-worker.service"
sudo tee "$SERVICE_FILE" >/dev/null <<EOF
[Unit]
Description=ALONE Antigravity CLI Cloud Daemon (Oracle Always Free)
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=$USER
WorkingDirectory=$APP_DIR
Environment=PATH=$HOME/.local/bin:/usr/local/bin:/usr/bin:/bin
Environment=ALONE_VERCEL_URL=https://aloneengine.vercel.app
ExecStart=$APP_DIR/.venv/bin/python3 $APP_DIR/alone_antigravity_cloud_daemon.py
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl daemon-reload
echo ""
echo "✅ Setup complete!"
echo "Next steps:"
echo "  1. Authenticate Antigravity CLI once:  agy"
echo "  2. Start the 24/7 worker service:      sudo systemctl enable --now alone-agy-worker"
echo "  3. Check live logs:                    journalctl -u alone-agy-worker -f"
