"""
ALONE Engine Entrypoint
Directly launches the minimal server connected to the alone project.
"""
import uvicorn
from server import app

if __name__ == "__main__":
    uvicorn.run(app, host="127.0.0.1", port=8443, log_level="info")
