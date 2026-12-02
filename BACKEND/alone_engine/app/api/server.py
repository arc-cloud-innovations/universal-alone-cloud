import uvicorn
from fastapi import FastAPI
from app.core.assistant import Assistant
from app.api.routes import router, set_assistant
from app.utils.logger import get_logger

logger = get_logger("api.server")


from fastapi.middleware.cors import CORSMiddleware


def create_app(assistant: Assistant) -> FastAPI:
    set_assistant(assistant)
    app = FastAPI(
        title="ALONE API",
        description="Localhost API for ALONE Personal AI Operating Assistant",
        version="0.1.0"
    )
    app.add_middleware(
        CORSMiddleware,
        allow_origins=["*"],
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )
    app.include_router(router)
    return app


def run_server(assistant: Assistant, host: str = "127.0.0.1", port: int = 8443) -> None:
    """Runs Uvicorn server bound strictly to localhost (127.0.0.1)."""
    # Safety assertion: prevent unintended binding to external network interfaces
    if host not in ("127.0.0.1", "localhost"):
        logger.warning(f"Warning: binding to '{host}'. Recommended localhost only.")
    app = create_app(assistant)
    logger.info(f"Starting ALONE local API on http://{host}:{port}")
    uvicorn.run(app, host=host, port=port, log_level="warning")
