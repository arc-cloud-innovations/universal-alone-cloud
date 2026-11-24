"""Capability 2 & Stage 2: GitHub Operation Intelligence.
Manages tool calling selection, parameter resolution, permission checks,
and dependency ordering across the 12-tool registry.
"""

from typing import Dict, Any, List, Optional
from .config import GAI_TOOL_REGISTRY, GAIToolName

class OperationIntelligenceEngine:
    """Selects, validates, and sequences authorized GitHub operations."""

    @classmethod
    def get_tool_definition(cls, tool_name: str) -> Optional[Dict[str, Any]]:
        return GAI_TOOL_REGISTRY.get(tool_name)

    @classmethod
    def validate_tool_call(cls, tool_name: str, arguments: Dict[str, Any]) -> Dict[str, Any]:
        defn = cls.get_tool_definition(tool_name)
        if not defn:
            return {
                "valid": False,
                "error": f"Unknown tool '{tool_name}'. Allowed tools: {list(GAI_TOOL_REGISTRY.keys())}"
            }

        required_params = defn.get("parameters", {})
        missing = [p for p in required_params.keys() if p not in arguments or arguments[p] is None]
        if missing:
            return {
                "valid": False,
                "error": f"Missing required parameters for tool '{tool_name}': {missing}"
            }

        return {
            "valid": True,
            "tool_name": tool_name,
            "required_permission": defn.get("required_permission"),
            "requires_approval": defn.get("requires_approval", False)
        }

    @classmethod
    def sequence_operations(cls, requested_actions: List[str]) -> List[str]:
        """Ensures dependency-aware sequencing (e.g. read before modify, branch before commit, commit before PR)."""
        ORDER_PRIORITY = {
            GAIToolName.GET_REPOSITORY.value: 10,
            GAIToolName.LIST_REPOSITORY_FILES.value: 20,
            GAIToolName.READ_FILE.value: 30,
            GAIToolName.CREATE_BRANCH.value: 40,
            GAIToolName.CREATE_FILE.value: 50,
            GAIToolName.UPDATE_FILE.value: 50,
            GAIToolName.CREATE_COMMIT.value: 60,
            GAIToolName.CREATE_PULL_REQUEST.value: 70,
            GAIToolName.RUN_WORKFLOW.value: 80,
            GAIToolName.GET_WORKFLOW_STATUS.value: 90
        }
        return sorted(requested_actions, key=lambda a: ORDER_PRIORITY.get(a, 100))

    @classmethod
    def infer_required_tools_from_goal(cls, goal: str) -> List[str]:
        """Deterministic keyword-based intent to tool mapping."""
        g = goal.lower()
        tools = []
        if any(k in g for k in ["scan", "inspect", "explore", "structure", "overview"]):
            tools.extend([GAIToolName.GET_REPOSITORY.value, GAIToolName.LIST_REPOSITORY_FILES.value])
        if any(k in g for k in ["read", "check file", "cat", "view"]):
            tools.append(GAIToolName.READ_FILE.value)
        if any(k in g for k in ["fix", "implement", "update", "add", "modify", "refactor"]):
            tools.extend([
                GAIToolName.CREATE_BRANCH.value,
                GAIToolName.UPDATE_FILE.value,
                GAIToolName.CREATE_COMMIT.value,
                GAIToolName.CREATE_PULL_REQUEST.value
            ])
        if any(k in g for k in ["workflow", "ci", "action", "test"]):
            tools.extend([GAIToolName.RUN_WORKFLOW.value, GAIToolName.GET_WORKFLOW_STATUS.value])
        
        return list(dict.fromkeys(cls.sequence_operations(tools)))

