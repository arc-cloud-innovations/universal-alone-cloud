from abc import ABC, abstractmethod
from typing import Dict, Any, List
from app.agents.base_agent import BaseAgent


class Tool(ABC):
    """Common conceptual interface for all ALONE tools."""

    @property
    @abstractmethod
    def name(self) -> str:
        """Unique identifier of the tool."""
        pass

    @property
    @abstractmethod
    def description(self) -> str:
        """Natural language description for AI planners and routers."""
        pass

    @property
    @abstractmethod
    def parameters(self) -> Dict[str, Any]:
        """JSON Schema or dictionary specifying expected parameters."""
        pass

    @property
    @abstractmethod
    def required_capabilities(self) -> List[str]:
        """List of device capabilities required for this tool (e.g. ['application_control'])."""
        pass

    @abstractmethod
    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        """Executes the tool through the provided platform device agent."""
        pass

    def verify(self, agent: BaseAgent, pre_state: Any, post_state: Any, result: Dict[str, Any]) -> bool:
        """Optional custom verification check. Defaults to checking result['success']."""
        return result.get("success", False)
