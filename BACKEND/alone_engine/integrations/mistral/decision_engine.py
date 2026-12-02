"""
ALONE Autonomous Task & Command Decision Engine.
Understands user tasks and commands using deep Mistral NLU, decides on required tools,
executes connected tools (Device hardware, GitHub, Live Web, Cross-Chat RAG, Math),
and synthesizes the observations into polished, factual assistant responses.
"""

import logging
import re
import time
from typing import Any, Dict, List, Optional

from .live_web_search import LiveWebSearchEngine
from .tools_registry import CONNECTED_TOOLS_SCHEMA, AloneToolExecutor

logger = logging.getLogger("alone.mistral.decision")


class AloneDecisionEngine:
    """Autonomous Decision & Tool Calling Engine for ALONE Assistant."""

    @classmethod
    def analyze_task_intent(
        cls,
        query: str,
        uid_ctx: Optional[Dict[str, Any]] = None,
        active_entity: Optional[str] = None,
    ) -> List[Dict[str, Any]]:
        """
        Analyzes the user's task or command and decides which connected tool(s) to execute.
        Returns a list of structured tool calls: [{"tool": tool_name, "arguments": {...}}].
        """
        ql = query.lower().strip()
        tool_calls: List[Dict[str, Any]] = []
        repos = (uid_ctx.get("repos") if uid_ctx else None) or []
        default_repo = repos[0] if repos else "arc-cloud-cli"

        # --- 1. DEVICE HARDWARE: Flashlight / Torch ---
        if any(w in ql for w in ["flashlight", "torch"]):
            turn_off = any(w in ql for w in ["off", "disable", "stop", "close", "shut"])
            tool_calls.append({
                "tool": "device_flashlight",
                "arguments": {"enabled": not turn_off},
            })

        # --- 2. DEVICE HARDWARE: Battery Info ---
        if any(k in ql for k in ["battery", "battery percentage", "battery level", "how much charge", "check battery"]):
            tool_calls.append({
                "tool": "device_battery_info",
                "arguments": {},
            })

        # --- 3. DEVICE HARDWARE: Time & Date Info ---
        if any(k in ql for k in ["what time is it", "current time", "tell me the time", "what's the time", "today's date", "what day is it"]):
            tool_calls.append({
                "tool": "device_time_info",
                "arguments": {},
            })

        # --- 4. DEVICE APPLICATION: Open App ---
        open_match = re.search(r"\b(?:open|launch|start)\s+(?:the\s+)?([a-zA-Z0-9 ._-]{2,32})(?:\s+app)?\b", ql)
        if open_match and not any(w in ql for w in ["what", "how", "why", "explain", "news", "feature", "2026", "branch", "repo"]):
            app_cand = open_match.group(1).strip()
            if app_cand not in ("a", "the", "my", "this", "it", "source", "ai", "web", "browser", "flashlight", "torch", "battery"):
                tool_calls.append({
                    "tool": "device_open_app",
                    "arguments": {"app_name": app_cand},
                })

        # --- 5. DEVICE AUDIO: Play Media ---
        media_match = re.search(r"\b(?:play|put on|stream)\s+(.+?)(?:\s+on\s+(?:spotify|youtube|music))?$", ql)
        if media_match and not any(w in ql for w in ["role", "game", "branch", "issue"]):
            song = media_match.group(1).strip()
            if song not in ("the flashlight", "torch"):
                tool_calls.append({
                    "tool": "device_play_media",
                    "arguments": {"query": song},
                })

        # --- 6. GITHUB: Create Branch ---
        branch_create_match = re.search(r"\b(?:create|make|checkout|add)\s+(?:a\s+)?(?:new\s+)?branch\s+(?:called\s+|named\s+)?['\"`]?([a-zA-Z0-9/._-]+)['\"`]?(?:\s+(?:in|on|for)\s+([a-zA-Z0-9/._-]+))?", ql)
        if branch_create_match:
            b_name = branch_create_match.group(1).strip()
            r_name = (branch_create_match.group(2) or default_repo).strip()
            tool_calls.append({
                "tool": "github_create_branch",
                "arguments": {"repo": r_name, "branch": b_name, "base_branch": "main"},
            })

        # --- 7. GITHUB: List Branches ---
        elif any(k in ql for k in ["list branches", "what branches", "check branches", "installed branch", "show branches"]):
            repo_match = re.search(r"\b(?:in|on|for)\s+([a-zA-Z0-9/._-]+)", ql)
            r_name = (repo_match.group(1) if repo_match else default_repo).strip()
            tool_calls.append({
                "tool": "github_list_branches",
                "arguments": {"repo": r_name},
            })

        # --- 8. GITHUB: Create Issue ---
        issue_create_match = re.search(r"\b(?:create|open|file)\s+(?:a\s+)?(?:new\s+)?issue\s+(?:titled\s+|called\s+)?['\"`]?([^'\"`]+)['\"`]?(?:\s+(?:in|on)\s+([a-zA-Z0-9/._-]+))?", ql)
        if issue_create_match:
            title = issue_create_match.group(1).strip()
            r_name = (issue_create_match.group(2) or default_repo).strip()
            tool_calls.append({
                "tool": "github_create_issue",
                "arguments": {"repo": r_name, "title": title, "body": f"Created via ALONE Assistant from command: {query}"},
            })

        # --- 9. GITHUB: List Issues ---
        elif any(k in ql for k in ["list issues", "show issues", "what issues", "check issues", "open issues"]):
            repo_match = re.search(r"\b(?:in|on|for)\s+([a-zA-Z0-9/._-]+)", ql)
            r_name = (repo_match.group(1) if repo_match else default_repo).strip()
            tool_calls.append({
                "tool": "github_list_issues",
                "arguments": {"repo": r_name},
            })

        # --- 10. GITHUB: Inspect Repo / Tree ---
        elif any(k in ql for k in ["inspect repo", "inspect repository", "repo architecture", "repo structure", "analyze repo", "analyze repository", "analyze my github", "check my repo", "explore repository"]):
            repo_match = re.search(r"\b(?:inspect|check|explore|analyze)\s+(?:my\s+)?(?:github\s+)?(?:repo|repository)(?:\s+([a-zA-Z0-9/._-]+))?", ql)
            r_name = (repo_match.group(1) if repo_match and repo_match.group(1) else default_repo).strip()
            tool_calls.append({
                "tool": "github_inspect_repo",
                "arguments": {"repo": r_name},
            })

        # --- 11. GITHUB: List Repositories / Sync ---
        elif any(k in ql for k in ["my repos", "my repositories", "authorized repos", "list repos", "show repositories", "sync repos", "github hub"]):
            tool_calls.append({
                "tool": "github_list_repos",
                "arguments": {},
            })

        # --- 12. RAG MEMORY: Store Note ---
        store_match = re.search(r"\b(?:remember|save to memory|take note that|don't forget)\s+(?:that\s+)?(.+)$", ql)
        if store_match:
            note_content = store_match.group(1).strip()
            tool_calls.append({
                "tool": "rag_memory_store",
                "arguments": {"content": note_content, "category": "USER_NOTE"},
            })

        # --- 13. RAG MEMORY: Search Note ---
        elif any(k in ql for k in ["what did i say about", "search memory for", "do you remember", "my note about", "what were my notes"]):
            q_match = re.search(r"\b(?:about|for)\s+(.+)$", ql)
            mem_query = (q_match.group(1) if q_match else query).strip()
            tool_calls.append({
                "tool": "rag_memory_search",
                "arguments": {"query": mem_query},
            })

        # --- 14. MATH / CODE EVALUATION ---
        math_match = re.search(r"\b(?:calculate|what is|compute|solve)\s+([0-9\s\+\-\*\/\^\(\)\.\%÷×]+)\b", ql)
        if math_match and re.search(r"[0-9]", math_match.group(1)) and re.search(r"[\+\-\*\/\^\%÷×]", math_match.group(1)):
            tool_calls.append({
                "tool": "code_eval_math",
                "arguments": {"expression": math_match.group(1).strip()},
            })

        # --- 15. LIVE WEB SEARCH (2026, Fresh News, Temporal Events) ---
        # Triggered ONLY if no hardware or github tool matched, and query needs temporal grounding
        if not tool_calls and LiveWebSearchEngine.needs_live_web_search(query):
            tool_args: Dict[str, Any] = {"query": LiveWebSearchEngine.refine_search_query(query)}
            if active_entity:
                tool_args["required_entity"] = active_entity
            tool_calls.append({
                "tool": "live_web_search",
                "arguments": tool_args,
            })

        return tool_calls

    @classmethod
    async def execute_decided_tools(
        cls,
        tool_calls: List[Dict[str, Any]],
        user_id: Optional[str] = None,
        uid_ctx: Optional[Dict[str, Any]] = None,
        conversation_id: Optional[str] = None,
    ) -> List[Dict[str, Any]]:
        """Executes all decided tools and returns results."""
        results: List[Dict[str, Any]] = []
        for tc in tool_calls:
            tname = tc["tool"]
            args = tc.get("arguments", {})
            logger.info(f"ALONE Decision Engine executing tool: {tname} with args: {args}")
            t_start = time.time()
            res = await AloneToolExecutor.execute(
                tool_name=tname,
                arguments=args,
                user_id=user_id,
                uid_ctx=uid_ctx,
            )
            lat = round((time.time() - t_start) * 1000.0, 1)
            results.append(res)

            # Persist execution telemetry to Supabase tool_executions table
            try:
                from .knowledge_acquisition.supabase_store import AloneSupabaseClient
                is_failed = bool(res.get("error"))
                AloneSupabaseClient.log_tool_execution(
                    tool_name=tname,
                    parameters=args,
                    conversation_id=conversation_id,
                    user_id=user_id,
                    status="FAILED" if is_failed else "SUCCESS",
                    result=res.get("result"),
                    error_message=res.get("error"),
                    latency_ms=lat,
                )
            except Exception as _ste:
                logger.debug(f"Supabase tool_executions log error: {_ste}")

        return results

    @classmethod
    def synthesize_tool_observations(
        cls,
        query: str,
        tool_results: List[Dict[str, Any]],
        today_date: str,
        target_language: str = "english",
    ) -> Dict[str, Any]:
        """
        Synthesizes one or more executed tool observations into a polished,
        editorial response for the user, extracting any native Android app action.
        """
        if not tool_results:
            return {"answer": None, "action": None}

        # Find primary Android action if any
        primary_action = None
        for tr in tool_results:
            if tr.get("action"):
                primary_action = tr["action"]
                break

        # Synthesize observation into clean text
        parts: List[str] = []
        for tr in tool_results:
            tname = tr.get("tool")
            res = tr.get("result")

            # 1. Device Flashlight
            if tname == "device_flashlight":
                enabled = "on" if "turned ON" in str(res) else "off"
                parts.append(f"Turned the flashlight {enabled} for you.")

            # 2. Device Battery Info
            elif tname == "device_battery_info":
                parts.append("Checking your device battery status now.")

            # 3. Device Time Info
            elif tname == "device_time_info":
                parts.append(str(res))

            # 4. Device Open App
            elif tname == "device_open_app":
                app_name = tr.get("action", {}).get("target", "Application")
                parts.append(f"Opening {app_name.title()} on your device.")

            # 5. Device Play Media
            elif tname == "device_play_media":
                q = tr.get("action", {}).get("target", "music")
                parts.append(f"Streaming {q} now.")

            # 6. GitHub List Repos
            elif tname == "github_list_repos":
                r_list = (res or {}).get("authorized_repositories") or []
                clean_names = [r.get("name") if isinstance(r, dict) else str(r) for r in r_list]
                if clean_names:
                    parts.append(f"You have {len(clean_names)} authorized repositories: {', '.join(clean_names)}.")
                else:
                    parts.append("No GitHub repositories are authorized yet. You can connect them in Settings.")

            # 7. GitHub List Branches
            elif tname == "github_list_branches":
                branches = (res or {}).get("branches") or []
                repo = (res or {}).get("repository", "repository")
                if branches:
                    b_strs = [
                        f"{b.get('name', str(b))} ({b.get('commit_sha', '')[:7]})" if isinstance(b, dict) else str(b)
                        for b in branches
                    ]
                    parts.append(f"Branches in {repo}: {', '.join(b_strs)}.")
                else:
                    parts.append(f"No branches found in {repo}.")

            # 8. GitHub Create Branch
            elif tname == "github_create_branch":
                b_name = (res or {}).get("branch", "")
                repo = (res or {}).get("repository", "")
                commit = (res or {}).get("commit_sha", "HEAD")[:7]
                url = (res or {}).get("html_url", "")
                parts.append(f"Branch '{b_name}' created successfully in {repo} at commit {commit}.")

            # 9. GitHub List Issues
            elif tname == "github_list_issues":
                issues = (res or {}).get("issues") or []
                repo = (res or {}).get("repository", "repository")
                if issues:
                    i_strs = [
                        f"#{i.get('number', '')} {i.get('title', '')}" if isinstance(i, dict) else str(i)
                        for i in issues
                    ]
                    parts.append(f"Issues in {repo}: {', '.join(i_strs)}.")
                else:
                    parts.append(f"No open issues found in {repo}.")
                if issues:
                    parts.append(f"Found {len(issues)} open issues in {repo}.")
                else:
                    parts.append(f"No open issues found in {repo}.")

            # 10. GitHub Create Issue
            elif tname == "github_create_issue":
                num = (res or {}).get("number", 1)
                title = (res or {}).get("title", "")
                parts.append(f"Issue #{num} '{title}' created successfully.")

            # 11. Live Web Search (Google News RSS / DuckDuckGo)
            elif tname == "live_web_search":
                articles = (res or {}).get("sources") or (res or {}).get("articles") or []
                if articles:
                    answer = LiveWebSearchEngine.synthesize_grounded_answer(
                        query=query,
                        sources=articles,
                        today=today_date,
                        target_language=target_language,
                    )
                    return {"answer": answer, "action": primary_action}

            # 12. RAG Memory Store
            elif tname == "rag_memory_store":
                parts.append(str(res))

            # 13. RAG Memory Search
            elif tname == "rag_memory_search":
                mems = (res or {}).get("memories") or []
                if mems:
                    top_mems = [m.get("content", "") for m in mems[:3] if m.get("content")]
                    parts.append("From your past memory: " + " · ".join(top_mems))
                else:
                    parts.append("I couldn't find any relevant notes in your memory.")

            # 14. Math Evaluation
            elif tname == "code_eval_math":
                calc_val = (res or {}).get("result")
                parts.append(f"The calculation result is {calc_val}.")

        combined_answer = " ".join(parts).strip() if parts else None
        return {"answer": combined_answer, "action": primary_action}
