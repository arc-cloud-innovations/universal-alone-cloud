from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability


class RunTerminalTool(Tool):
    @property
    def name(self) -> str:
        return "run_terminal"

    @property
    def description(self) -> str:
        return "Executes an authorized shell command or project script in the terminal."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {
            "type": "object",
            "properties": {
                "command": {"type": "string", "description": "The command string to execute."},
                "cwd": {"type": "string", "description": "Working directory for execution."},
                "timeout_seconds": {"type": "integer", "description": "Maximum execution time in seconds."}
            },
            "required": ["command"]
        }

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.TERMINAL.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        cmd = kwargs.get("command", "")
        cwd = kwargs.get("cwd", ".")
        timeout = kwargs.get("timeout_seconds", 15)
        if not cmd:
            return {"success": False, "message": "Command cannot be empty."}

        res = agent.execute_tool("run_terminal", {"command": cmd, "cwd": cwd, "timeout_seconds": timeout})
        if res.get("success"):
            out = res.get("stdout", "").strip()
            preview = (out[:300] + "...") if len(out) > 300 else out
            return {
                "success": True,
                "exit_code": res.get("exit_code", 0),
                "stdout": out,
                "message": f"Command succeeded:\n{preview}" if preview else "Command executed successfully with no output."
            }
        else:
            err = res.get("stderr", "").strip() or res.get("stdout", "").strip()
            return {
                "success": False,
                "exit_code": res.get("exit_code", -1),
                "stderr": err,
                "message": f"Command failed: {err}"
            }
