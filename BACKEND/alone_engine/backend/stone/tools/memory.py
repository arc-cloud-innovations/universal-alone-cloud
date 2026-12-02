"""Task Memory for Stone 2.0 (Sections 25, 27, 57).

Strictly isolates ephemeral task execution data from:
- Long-term user memory
- Conversational chat memory
- Deep research memory

Enables dynamic data chaining between steps:
e.g. search/research results -> task context -> Android app search/open
"""
import re
from typing import Dict, Any, Optional, List


class TaskMemory:
    """Ephemeral, task-scoped execution state and data-piping engine."""

    def __init__(self, task_id: str):
        self.task_id = task_id
        # Step outputs keyed by step_id
        self._step_results: Dict[str, Any] = {}
        # Extracted domain entities (e.g. movies, URLs, app names, persons)
        self._variables: Dict[str, Any] = {}
        # History of observed states
        self._observations: List[Dict[str, Any]] = []

    def set_step_result(self, step_id: str, result_data: Any) -> None:
        """Stores the result of a completed step."""
        self._step_results[step_id] = result_data
        # Automatically extract and promote common queryable attributes
        if isinstance(result_data, dict):
            # If search results returned
            if "results" in result_data and isinstance(result_data["results"], list):
                self._variables["search_results"] = result_data["results"]
                if result_data["results"]:
                    first_item = result_data["results"][0]
                    self._variables["first_result"] = first_item
                    self._variables["first_title"] = first_item.get("title", "")
                    self._variables["first_url"] = first_item.get("url", "")
            # If research answer
            if "answer" in result_data:
                self._variables["research_answer"] = result_data["answer"]

    def get_step_result(self, step_id: str) -> Optional[Any]:
        return self._step_results.get(step_id)

    def set_variable(self, name: str, value: Any) -> None:
        self._variables[name] = value

    def get_variable(self, name: str, default: Any = None) -> Any:
        return self._variables.get(name, default)

    def add_observation(self, observation: Dict[str, Any]) -> None:
        self._observations.append(observation)

    def resolve_placeholders(self, text_or_dict: Any) -> Any:
        """Resolves template variables like '{{step.1.first_title}}' or '{{first_result.title}}'."""
        if isinstance(text_or_dict, str):
            return self._interpolate_string(text_or_dict)
        elif isinstance(text_or_dict, dict):
            return {k: self.resolve_placeholders(v) for k, v in text_or_dict.items()}
        elif isinstance(text_or_dict, list):
            return [self.resolve_placeholders(item) for item in text_or_dict]
        return text_or_dict

    def _interpolate_string(self, text: str) -> str:
        pattern = re.compile(r"\{\{([\w\.\_\[\]]+)\}\}")

        def replace_match(m):
            expr = m.group(1).strip()
            parts = expr.split(".")

            # Check direct variable first
            if expr in self._variables:
                return str(self._variables[expr])

            # Check step.X.result.Y or step.X.first_title
            if len(parts) >= 2 and parts[0] == "step":
                step_id = parts[1]
                val = self._step_results.get(step_id)
                for p in parts[2:]:
                    if p == "result":
                        continue
                    if isinstance(val, dict):
                        if p in val:
                            val = val.get(p)
                        elif p == "first_url" and "results" in val and val["results"]:
                            val = val["results"][0].get("url")
                        elif p == "first_title" and "results" in val and val["results"]:
                            val = val["results"][0].get("title")
                        elif p == "first_result" and "results" in val and val["results"]:
                            val = val["results"][0]
                        else:
                            val = None
                    elif isinstance(val, list) and p.isdigit():
                        idx = int(p)
                        val = val[idx] if idx < len(val) else None
                return str(val) if val is not None else ""

            # Check top level variable navigation
            top = parts[0]
            if top in self._variables:
                val = self._variables[top]
                for p in parts[1:]:
                    if isinstance(val, dict):
                        val = val.get(p)
                    elif isinstance(val, list) and p.isdigit():
                        idx = int(p)
                        val = val[idx] if idx < len(val) else None
                return str(val) if val is not None else ""

            return m.group(0)

        return pattern.sub(replace_match, text)
