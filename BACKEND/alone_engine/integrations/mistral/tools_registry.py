"""
ALONE Mistral Connected Tools Registry.
Defines unified JSON schemas and execution handlers for all tools connected to the
ALONE Digital AI Assistant (Device Hardware, GitHub, Live Web, Cross-Chat RAG, Math/Code).
Compatible with OpenAI function calling, Mistral API tools, and Ollama native tools.
"""

import ast
import logging
import math
import operator
import re
from typing import Any, Dict, List, Optional

logger = logging.getLogger("alone.mistral.tools")

CONNECTED_TOOLS_SCHEMA: List[Dict[str, Any]] = [
    {
        "type": "function",
        "function": {
            "name": "device_flashlight",
            "description": "Turn the physical Android device flashlight/torch ON or OFF.",
            "parameters": {
                "type": "object",
                "properties": {
                    "enabled": {
                        "type": "boolean",
                        "description": "True to turn on flashlight, False to turn off.",
                    }
                },
                "required": ["enabled"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "device_battery_info",
            "description": "Check the Android device's live battery percentage, charging state, and power status.",
            "parameters": {
                "type": "object",
                "properties": {},
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "device_time_info",
            "description": "Get current device local time, date, day of week, and timezone.",
            "parameters": {
                "type": "object",
                "properties": {},
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "device_open_app",
            "description": "Launch or open an installed Android application (e.g. YouTube, Spotify, Chrome, Settings, WhatsApp).",
            "parameters": {
                "type": "object",
                "properties": {
                    "app_name": {
                        "type": "string",
                        "description": "Name of the application to open on the device.",
                    }
                },
                "required": ["app_name"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "device_play_media",
            "description": "Play a song, artist, album, podcast, or playlist on Spotify or YouTube Music.",
            "parameters": {
                "type": "object",
                "properties": {
                    "query": {
                        "type": "string",
                        "description": "Song title, artist, or playlist name to play.",
                    }
                },
                "required": ["query"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_list_repos",
            "description": "List the authenticated user's authorized GitHub repositories, visibility, and sync status.",
            "parameters": {
                "type": "object",
                "properties": {},
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_inspect_repo",
            "description": "Inspect a GitHub repository to see its architecture, detected programming languages, branches, and README preview.",
            "parameters": {
                "type": "object",
                "properties": {
                    "repo": {
                        "type": "string",
                        "description": "The repository name or owner/repo format.",
                    }
                },
                "required": ["repo"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_list_branches",
            "description": "List all Git branches and latest commit SHAs for a given repository.",
            "parameters": {
                "type": "object",
                "properties": {
                    "repo": {
                        "type": "string",
                        "description": "The target repository name.",
                    }
                },
                "required": ["repo"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_create_branch",
            "description": "Create a new Git branch in an authorized GitHub repository from main or specified base branch.",
            "parameters": {
                "type": "object",
                "properties": {
                    "repo": {
                        "type": "string",
                        "description": "The target repository name.",
                    },
                    "branch": {
                        "type": "string",
                        "description": "The name of the new branch to create.",
                    },
                    "base_branch": {
                        "type": "string",
                        "description": "Base branch to branch off of (defaults to 'main').",
                    },
                },
                "required": ["repo", "branch"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_list_issues",
            "description": "List open and closed GitHub issues for a repository.",
            "parameters": {
                "type": "object",
                "properties": {
                    "repo": {
                        "type": "string",
                        "description": "The repository name.",
                    }
                },
                "required": ["repo"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "github_create_issue",
            "description": "Create a new GitHub issue in an authorized repository.",
            "parameters": {
                "type": "object",
                "properties": {
                    "repo": {
                        "type": "string",
                        "description": "The target repository name.",
                    },
                    "title": {
                        "type": "string",
                        "description": "Title of the issue.",
                    },
                    "body": {
                        "type": "string",
                        "description": "Description or body content of the issue.",
                    },
                },
                "required": ["repo", "title"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "live_web_search",
            "description": "Search the live real-time web and Google News RSS for 2026 events, company news, documentation, or breaking facts.",
            "parameters": {
                "type": "object",
                "properties": {
                    "query": {
                        "type": "string",
                        "description": "Search keywords or question to look up.",
                    }
                },
                "required": ["query"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "rag_memory_search",
            "description": "Search the user's permanent cross-chat RAG memory for past notes, preferences, or conversation context.",
            "parameters": {
                "type": "object",
                "properties": {
                    "query": {
                        "type": "string",
                        "description": "The memory topic or query to search for.",
                    }
                },
                "required": ["query"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "rag_memory_store",
            "description": "Save an important user note, preference, fact, or milestone into permanent cross-chat RAG memory.",
            "parameters": {
                "type": "object",
                "properties": {
                    "content": {
                        "type": "string",
                        "description": "The fact or note content to remember.",
                    },
                    "category": {
                        "type": "string",
                        "description": "Optional category (USER_NOTE, PREFERENCE, ARCHITECTURE, TASK).",
                    },
                },
                "required": ["content"],
            },
        },
    },
    {
        "type": "function",
        "function": {
            "name": "code_eval_math",
            "description": "Safely compute mathematical calculations, percentages, unit conversions, or arithmetic expressions.",
            "parameters": {
                "type": "object",
                "properties": {
                    "expression": {
                        "type": "string",
                        "description": "The mathematical expression to evaluate (e.g. '1500 * 0.15', '2 ** 10', 'sqrt(144)').",
                    }
                },
                "required": ["expression"],
            },
        },
    },
]


def safe_eval_math(expr: str) -> Dict[str, Any]:
    """Safely evaluates a basic mathematical expression using AST."""
    cleaned = expr.replace("^", "**").replace("×", "*").replace("÷", "/")
    # Allowed math functions
    allowed_funcs = {
        "abs": abs,
        "round": round,
        "min": min,
        "max": max,
        "sum": sum,
        "sqrt": math.sqrt,
        "pow": math.pow,
        "sin": math.sin,
        "cos": math.cos,
        "tan": math.tan,
        "log": math.log,
        "pi": math.pi,
        "e": math.e,
    }
    allowed_ops = {
        ast.Add: operator.add,
        ast.Sub: operator.sub,
        ast.Mult: operator.mul,
        ast.Div: operator.truediv,
        ast.FloorDiv: operator.floordiv,
        ast.Mod: operator.mod,
        ast.Pow: operator.pow,
        ast.USub: operator.neg,
        ast.UAdd: operator.pos,
    }

    def _eval_node(node: ast.AST) -> Any:
        if isinstance(node, ast.Expression):
            return _eval_node(node.body)
        elif isinstance(node, ast.Constant):
            return node.value
        elif isinstance(node, ast.BinOp):
            op_type = type(node.op)
            if op_type in allowed_ops:
                return allowed_ops[op_type](_eval_node(node.left), _eval_node(node.right))
            raise ValueError(f"Unsupported binary operator: {op_type.__name__}")
        elif isinstance(node, ast.UnaryOp):
            op_type = type(node.op)
            if op_type in allowed_ops:
                return allowed_ops[op_type](_eval_node(node.operand))
            raise ValueError(f"Unsupported unary operator: {op_type.__name__}")
        elif isinstance(node, ast.Call):
            if isinstance(node.func, ast.Name) and node.func.id in allowed_funcs:
                func = allowed_funcs[node.func.id]
                args = [_eval_node(a) for a in node.args]
                return func(*args)
            raise ValueError(f"Function call not permitted: {ast.dump(node.func)}")
        elif isinstance(node, ast.Name):
            if node.id in allowed_funcs:
                return allowed_funcs[node.id]
            raise ValueError(f"Identifier not permitted: {node.id}")
        else:
            raise ValueError(f"Unsupported expression component: {type(node).__name__}")

    try:
        parsed = ast.parse(cleaned, mode="eval")
        res = _eval_node(parsed)
        return {"success": True, "expression": expr, "result": res}
    except Exception as e:
        return {"success": False, "expression": expr, "error": str(e)}


class AloneToolExecutor:
    """Executes connected tools with live data sources and bridges."""

    @classmethod
    async def execute(
        cls,
        tool_name: str,
        arguments: Dict[str, Any],
        user_id: Optional[str] = None,
        uid_ctx: Optional[Dict[str, Any]] = None,
    ) -> Dict[str, Any]:
        """Executes a tool and returns observation output + any Android app action payload."""
        prof = (uid_ctx.get("profile") or {}) if uid_ctx else {}
        uid = user_id or prof.get("user_id") or "guest"
        repos = ((uid_ctx.get("repos") or []) if uid_ctx else [])

        try:
            # 1. Device Flashlight
            if tool_name == "device_flashlight":
                enabled = bool(arguments.get("enabled", True))
                state_str = "ON" if enabled else "OFF"
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": f"Device flashlight turned {state_str}.",
                    "action": {
                        "type": "FLASHLIGHT_CONTROL",
                        "target": state_str,
                        "parameters": {"enabled": enabled},
                        "spoken_ack": f"Turning the flashlight {state_str.lower()}.",
                    },
                }

            # 2. Device Battery Info
            if tool_name == "device_battery_info":
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": "Device battery status requested from hardware telemetry.",
                    "action": {
                        "type": "BATTERY_INFO",
                        "target": "battery",
                        "parameters": {},
                        "spoken_ack": "Checking your device battery status.",
                    },
                }

            # 3. Device Time Info
            if tool_name == "device_time_info":
                import datetime
                now_str = datetime.datetime.now().strftime("%I:%M %p, %A %B %d, %Y")
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": f"Current device time is {now_str}.",
                    "action": {
                        "type": "TIME_INFO",
                        "target": "time",
                        "parameters": {},
                        "spoken_ack": f"The time is {datetime.datetime.now().strftime('%I:%M %p')}.",
                    },
                }

            # 4. Device Open App
            if tool_name == "device_open_app":
                app_name = str(arguments.get("app_name", "")).strip()
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": f"Opening application: {app_name}.",
                    "action": {
                        "type": "OPEN_APPLICATION",
                        "target": app_name,
                        "parameters": {"app": app_name},
                        "spoken_ack": f"Opening {app_name.title()} for you.",
                    },
                }

            # 5. Device Play Media
            if tool_name == "device_play_media":
                query = str(arguments.get("query", "focus playlist")).strip()
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": f"Playing media query '{query}' via Spotify / YouTube Music.",
                    "action": {
                        "type": "PLAY_MEDIA",
                        "target": query,
                        "parameters": {"query": query},
                        "spoken_ack": f"Playing {query} now.",
                    },
                }

            # 6. GitHub List Repositories
            if tool_name == "github_list_repos":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                res = await GitHubAssistantBridge.list_repositories(uid)
                raw_repos = res.get("repositories") or repos or ["arc-cloud-cli", "ALONE-OS"]
                repo_names = [r.get("name") if isinstance(r, dict) else str(r) for r in raw_repos]
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": {
                        "authorized_repositories": repo_names,
                        "raw_repositories": raw_repos,
                        "count": len(repo_names),
                    },
                    "action": {
                        "type": "OPEN_GITHUB_HUB",
                        "target": "hub",
                        "parameters": {"repos": repo_names},
                        "spoken_ack": f"You have {len(repo_names)} authorized GitHub repositories.",
                    },
                }

            # 7. GitHub Inspect Repository
            if tool_name == "github_inspect_repo":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                repo = str(arguments.get("repo", "")).strip() or (repos[0] if repos else "arc-cloud-cli")
                res = await GitHubAssistantBridge.inspect_repository(uid, repo)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": res,
                }

            # 8. GitHub List Branches
            if tool_name == "github_list_branches":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                repo = str(arguments.get("repo", "")).strip() or (repos[0] if repos else "arc-cloud-cli")
                res = await GitHubAssistantBridge.list_branches(uid, repo)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": res,
                }

            # 9. GitHub Create Branch
            if tool_name == "github_create_branch":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                repo = str(arguments.get("repo", "")).strip() or (repos[0] if repos else "arc-cloud-cli")
                branch = str(arguments.get("branch", "")).strip()
                res = await GitHubAssistantBridge.create_branch(uid, repo, branch)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": res,
                    "action": {
                        "type": "SYNC_GITHUB_REPOS",
                        "target": repo,
                        "parameters": {"branch": branch},
                        "spoken_ack": f"Branch {branch} created successfully in {repo}.",
                    },
                }

            # 10. GitHub List Issues
            if tool_name == "github_list_issues":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                repo = str(arguments.get("repo", "")).strip() or (repos[0] if repos else "arc-cloud-cli")
                res = await GitHubAssistantBridge.list_issues(uid, repo)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": res,
                }

            # 11. GitHub Create Issue
            if tool_name == "github_create_issue":
                from integrations.github.intelligence.assistant_bridge import GitHubAssistantBridge
                repo = str(arguments.get("repo", "")).strip() or (repos[0] if repos else "arc-cloud-cli")
                title = str(arguments.get("title", "")).strip()
                body = str(arguments.get("body", "")).strip()
                res = await GitHubAssistantBridge.create_issue(uid, repo, title, body)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": res,
                }

            # 12. Live Real-Time Web Search
            if tool_name == "live_web_search":
                from .live_web_search import LiveWebSearchEngine
                q = str(arguments.get("query", "")).strip()
                req_ent = arguments.get("required_entity")
                search_res = await LiveWebSearchEngine.search(q, max_results=6, required_entity=req_ent)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": search_res,
                }

            # 13. RAG Memory Search
            if tool_name == "rag_memory_search":
                from integrations.github.intelligence.rag_memory import UserRAGMemoryEngine
                q = str(arguments.get("query", "")).strip()
                memories = UserRAGMemoryEngine.search_user_memories(user_id=uid, query=q)
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": {"memories": memories, "count": len(memories)},
                }

            # 14. RAG Memory Store
            if tool_name == "rag_memory_store":
                from integrations.github.intelligence.rag_memory import UserRAGMemoryEngine
                content = str(arguments.get("content", "")).strip()
                category = str(arguments.get("category", "USER_NOTE")).strip()
                saved = UserRAGMemoryEngine.ingest_user_data(
                    user_id=uid,
                    title="Assistant Memory",
                    content=content,
                    category=category,
                    importance_score=1.0,
                )
                return {
                    "tool": tool_name,
                    "success": True,
                    "result": f"Saved '{content}' to your ALONE RAG memory.",
                    "action": {
                        "type": "SAVE_RAG_MEMORY",
                        "target": content,
                        "parameters": {"content": content, "category": category},
                        "spoken_ack": f"Saved '{content}' to your memory.",
                    },
                }

            # 15. Code / Math Evaluation
            if tool_name == "code_eval_math":
                expr = str(arguments.get("expression", "")).strip()
                eval_res = safe_eval_math(expr)
                return {
                    "tool": tool_name,
                    "success": eval_res.get("success", False),
                    "result": eval_res,
                }

            return {"tool": tool_name, "success": False, "error": f"Unknown tool: {tool_name}"}

        except Exception as e:
            logger.error(f"Error executing tool {tool_name}: {e}", exc_info=True)
            return {"tool": tool_name, "success": False, "error": str(e)}
