#!/usr/bin/env bash
# =============================================================================
# ALONE Antigravity Cloud Worker — Linux Installer
# Supports: Ubuntu 20.04+, Debian 11+, any systemd-based distro
# Run as: bash install_linux_worker.sh
# =============================================================================
set -euo pipefail

REPO_URL="https://github.com/arc-cloud-innovations/universal-alone-cloud.git"
INSTALL_DIR="$HOME/alone_engine"
WORKSPACES_DIR="$HOME/alone_workspaces"
SERVICE_NAME="alone-agy"
PYTHON_MIN="3.10"

echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  ALONE Antigravity Cloud Worker — Linux Installer"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"

# --- 1. OS dependencies ---
echo "[1/7] Installing OS dependencies..."
if command -v apt-get &>/dev/null; then
    sudo apt-get update -qq
    sudo apt-get install -y -qq git curl python3 python3-venv python3-pip openssh-client
elif command -v dnf &>/dev/null; then
    sudo dnf install -y git curl python3 python3-virtualenv openssh-clients
elif command -v yum &>/dev/null; then
    sudo yum install -y git curl python3 python3-virtualenv openssh-clients
else
    echo "ERROR: Unsupported package manager. Install git curl python3 python3-venv openssh-client manually."
    exit 1
fi

# --- 2. Python version check ---
echo "[2/7] Checking Python version..."
PY_VERSION=$(python3 -c 'import sys; print(f"{sys.version_info.major}.{sys.version_info.minor}")')
if python3 -c "import sys; sys.exit(0 if sys.version_info >= (3,10) else 1)"; then
    echo "  ✓ Python $PY_VERSION"
else
    echo "ERROR: Python $PYTHON_MIN+ required (found $PY_VERSION)"
    exit 1
fi

# --- 3. Install Antigravity CLI (agy) ---
echo "[3/7] Installing Antigravity CLI..."
if command -v agy &>/dev/null; then
    AGY_VER=$(agy --version 2>/dev/null || echo "unknown")
    echo "  ✓ agy already installed: $AGY_VER"
else
    curl -fsSL https://antigravity.google/cli/install.sh | bash
    export PATH="$HOME/.local/bin:$PATH"
    # Persist to shell profile
    for PROFILE in "$HOME/.bashrc" "$HOME/.zshrc" "$HOME/.profile"; do
        if [ -f "$PROFILE" ]; then
            grep -q '.local/bin' "$PROFILE" || echo 'export PATH="$HOME/.local/bin:$PATH"' >> "$PROFILE"
        fi
    done
    echo "  ✓ agy installed: $(agy --version 2>/dev/null || echo 'check PATH')"
fi

# --- 4. Clone / update repo ---
echo "[4/7] Setting up ALONE engine source..."
if [ -d "$INSTALL_DIR/.git" ]; then
    echo "  → Pulling latest changes..."
    cd "$INSTALL_DIR"
    git pull --ff-only origin main || git pull origin main
else
    echo "  → Cloning repository..."
    git clone "$REPO_URL" "$INSTALL_DIR"
    cd "$INSTALL_DIR"
fi

# --- 5. Python virtual environment + dependencies ---
echo "[5/7] Creating Python venv and installing dependencies..."
cd "$INSTALL_DIR"
python3 -m venv .venv
source .venv/bin/activate
pip install --upgrade pip -q
if [ -f "api/requirements.txt" ]; then
    pip install -r api/requirements.txt -q
fi
# Also install daemon-specific deps if present
if [ -f "requirements.txt" ]; then
    pip install -r requirements.txt -q
fi
echo "  ✓ Dependencies installed"

# --- 6. Create workspaces root ---
echo "[6/7] Creating workspace directories..."
mkdir -p "$WORKSPACES_DIR"
echo "  ✓ $WORKSPACES_DIR ready"

# --- 7. Install systemd service ---
echo "[7/7] Installing systemd service: $SERVICE_NAME..."
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_SRC="$SCRIPT_DIR/alone-agy.service"

if [ ! -f "$SERVICE_SRC" ]; then
    echo "ERROR: alone-agy.service not found at $SERVICE_SRC"
    echo "  Run from the deploy/linux/ directory or copy the .service file alongside this script."
    exit 1
fi

# Substitute real paths into the service file
sed \
    -e "s|__USER__|$(whoami)|g" \
    -e "s|__INSTALL_DIR__|$INSTALL_DIR|g" \
    -e "s|__WORKSPACES_DIR__|$WORKSPACES_DIR|g" \
    -e "s|__HOME__|$HOME|g" \
    "$SERVICE_SRC" | sudo tee /etc/systemd/system/${SERVICE_NAME}.service > /dev/null

sudo systemctl daemon-reload
sudo systemctl enable "$SERVICE_NAME"
sudo systemctl restart "$SERVICE_NAME"

echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "  ✅ ALONE worker installed and started!"
echo ""
echo "  Check status : sudo systemctl status $SERVICE_NAME"
echo "  View logs    : sudo journalctl -u $SERVICE_NAME -f"
echo "  Stop worker  : sudo systemctl stop $SERVICE_NAME"
echo ""
echo "  ⚠️  Set your environment secrets in:"
echo "     /etc/systemd/system/${SERVICE_NAME}.service"
echo "  Then: sudo systemctl daemon-reload && sudo systemctl restart $SERVICE_NAME"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
