"""ALONE — Antigravity ACP (Agent Client Protocol) Client Adapter."""

from automation.mac_bridge.acp.acp_client import AntigravityAcpClient, AcpSessionManager
from automation.mac_bridge.acp.acp_transport import AcpProcessManager, AcpJsonRpcTransport

__all__ = [
    "AntigravityAcpClient",
    "AcpSessionManager",
    "AcpProcessManager",
    "AcpJsonRpcTransport",
]
