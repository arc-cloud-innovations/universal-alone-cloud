# =============================================================================
# ALONE Antigravity Cloud Worker — Docker Image
# Build : docker build -t alone-agy-worker .
# Run   : docker run -d --env-file .env alone-agy-worker
# =============================================================================
FROM python:3.12-slim

# --- OS dependencies ---
RUN apt-get update && apt-get install -y --no-install-recommends \
        git \
        curl \
        openssh-client \
    && rm -rf /var/lib/apt/lists/*

# --- Antigravity CLI (agy) ---
RUN curl -fsSL https://antigravity.google/cli/install.sh | bash
ENV PATH="/root/.local/bin:$PATH"

# --- Python app ---
WORKDIR /alone_engine
COPY . .

# Install Python dependencies
RUN python3 -m venv .venv && \
    .venv/bin/pip install --upgrade pip --quiet && \
    if [ -f "api/requirements.txt" ]; then .venv/bin/pip install -r api/requirements.txt --quiet; fi && \
    if [ -f "requirements.txt" ]; then .venv/bin/pip install -r requirements.txt --quiet; fi

# --- Cross-platform env (no /Users/revengecompany paths) ---
ENV ALONE_WORKSPACE_DIR=/alone_engine
ENV ALONE_WORKSPACES_ROOT=/alone_workspaces
ENV ALONE_BACKEND_URL=https://aloneengine.vercel.app

# --- Workspace volume mount point ---
RUN mkdir -p /alone_workspaces

# --- Healthcheck: verify agy is reachable ---
HEALTHCHECK --interval=30s --timeout=10s --start-period=15s --retries=3 \
    CMD agy --version || exit 1

CMD ["/alone_engine/.venv/bin/python3", "/alone_engine/alone_antigravity_cloud_daemon.py"]
