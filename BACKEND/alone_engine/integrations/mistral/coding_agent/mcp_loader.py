"""
Model Context Protocol (MCP) Integration Loader for the ALONE Mistral Coding Agent.
Uses `langchain-mcp-adapters` (`MultiServerMCPClient`) to dynamically bind external
MCP tools (GitHub, Postgres, Filesystem, Brave Search, etc.) whenever configured.
"""

from __future__ import annotations

import logging
import os
from typing import Any

logger = logging.getLogger("alone.mistral.coding_agent.mcp")


def build_default_mcp_server_config() -> dict[str, dict[str, Any]]:
    """Constructs MCP server definitions from active environment variables."""
    servers: dict[str, dict[str, Any]] = {}

    gh_token = os.environ.get("GITHUB_PERSONAL_ACCESS_TOKEN") or os.environ.get("GITHUB_TOKEN") or os.environ.get("GITHUB_PAT")
    if gh_token:
        servers["github"] = {
            "command": "npx",
            "args": ["-y", "@modelcontextprotocol/server-github"],
            "env": {"GITHUB_PERSONAL_ACCESS_TOKEN": gh_token},
            "transport": "stdio",
        }

    pg_url = os.environ.get("MCP_POSTGRES_URL")
    if pg_url:
        servers["postgres"] = {
            "command": "npx",
            "args": ["-y", "@modelcontextprotocol/server-postgres", pg_url],
            "transport": "stdio",
        }

    return servers


async def load_mcp_tools(
    server_config: dict[str, dict[str, Any]] | None = None,
) -> list[Any]:
    """Loads LangChain-compatible tools from configured MCP servers cleanly."""
    config = server_config if server_config is not None else build_default_mcp_server_config()
    if not config:
        return []

    try:
        from langchain_mcp_adapters.client import MultiServerMCPClient

        client = MultiServerMCPClient(config)
        tools = await client.get_tools()
        logger.info("Loaded %d MCP tools across %d server(s).", len(tools), len(config))
        return list(tools)
    except ImportError:
        logger.warning("langchain-mcp-adapters not installed; skipping external MCP servers.")
        return []
    except (OSError, RuntimeError, ValueError) as e:
        logger.warning("MCP server connection failed (%s); continuing with local coding tools.", e)
        return []
