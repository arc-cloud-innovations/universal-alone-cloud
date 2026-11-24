"""
ALONE — Standalone Local Automation Agent Bridge Server.
Listens on port 8000 and connects device requests directly to the Mac repository workspace.
"""

import uvicorn
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from automation.api.automation_routes import router as automation_router

app = FastAPI(
    title="ALONE Automation Agent Live Bridge",
    description="Local runtime bridge executing real Antigravity automation tasks on the ALONE codebase.",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(automation_router)


@app.get("/health")
def health_check():
    return {"status": "ok", "service": "alone-automation-agent-live-bridge"}


if __name__ == "__main__":
    uvicorn.run("alone_automation_server:app", host="0.0.0.0", port=8000, reload=False)
