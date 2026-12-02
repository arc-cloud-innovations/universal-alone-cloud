import re
from typing import Dict, Any, Optional
from app.utils.logger import get_logger

logger = get_logger("verification.recovery")


class RecoveryManager:
    """Provides AI-driven diagnostics and recovery solutions via Mistral AI upon failure or error."""

    @classmethod
    def handle_failure(
        cls,
        tool_name: str,
        params: Dict[str, Any],
        reason: str,
        user_command: str = "",
        ai_provider: Optional[Any] = None,
        agent: Optional[Any] = None
    ) -> str:
        logger.warning(f"RecoveryManager evaluating failure for '{tool_name}': {reason}. User command: '{user_command}'")

        # 1. Active Autonomous Self-Healing: Search disguised as open_app
        if tool_name == "open_app":
            raw_app = params.get("app_name", "").strip()
            cmd_lower = (user_command or raw_app).lower()
            
            # Check if this was intended as a browser search
            if "search" in cmd_lower or "google" in cmd_lower or "find" in cmd_lower:
                # Extract query
                query_match = re.search(r'(?:search for|search|find)\s+(.+)', user_command or raw_app, re.IGNORECASE)
                query = query_match.group(1).strip() if query_match else raw_app.replace("chrome", "").replace("search", "").strip()
                
                if query and agent:
                    logger.info(f"Self-healing: converting failed open_app to browser_search for '{query}'")
                    res = agent.execute_tool("browser_search", {"query": query, "browser": "Google Chrome"})
                    if res.get("success", False):
                        browser_used = res.get("browser", "Google Chrome")
                        return f"I opened {browser_used} and searched for '{query}'."

        # 2. Mistral AI Brain Diagnostics & Solution Generation
        if ai_provider and hasattr(ai_provider, "generate"):
            try:
                installed_sample = ""
                if agent and hasattr(agent, "get_system_context"):
                    try:
                        ctx = agent.get_system_context()
                        installed_sample = ", ".join(ctx.applications.installed[:12])
                    except Exception:
                        pass

                diagnostic_prompt = (
                    f"User goal: '{user_command}'.\n"
                    f"Attempted tool: '{tool_name}' with parameters {params}.\n"
                    f"Failure reason/error: '{reason}'.\n"
                    f"Installed apps sample: {installed_sample or 'Google Chrome, Safari, Terminal, VS Code'}.\n\n"
                    "Task: As ALONE's intelligent reasoning brain, diagnose why this action failed or what went wrong, "
                    "provide an actionable solution or direct workaround to solve it, and explain it clearly to the user.\n"
                    "If the user requested explanation in Telugu, Hindi, Spanish, or another language, reply in that language.\n"
                    "Keep the explanation concise, natural, and helpful."
                )

                solution = ai_provider.generate(prompt=diagnostic_prompt, context=user_command)
                app_target = str(params.get("app_name", "")).lower()
                is_relevant = any(k in solution.lower() for k in ["fail", "error", "installed", "permission", "diagnos", "issue", tool_name.lower(), app_target])
                if solution and len(solution.strip()) > 10 and "ALONE: Processing request" not in solution and is_relevant:
                    return solution.strip()
            except Exception as e:
                logger.error(f"Error consulting AI brain for recovery: {e}")

        # 3. Deterministic Heuristic Fallbacks
        if tool_name == "open_app":
            app_name = params.get("app_name", "the application")
            return (
                f"I could not launch '{app_name}'. The application might not be installed or requires OS permissions. "
                "You can verify installed apps with 'list installed apps' or open Google Chrome or Safari directly."
            )
        elif tool_name == "browser_search" or tool_name == "open_url":
            return f"Browser action encountered an issue: {reason}. Attempting to launch system default browser."
        elif tool_name == "run_terminal":
            return f"Terminal command encountered an error: {reason}"

        return f"Action '{tool_name}' could not be completed: {reason}"
