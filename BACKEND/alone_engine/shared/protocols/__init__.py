"""Standardized Communication Protocols."""
from dataclasses import dataclass, field
from typing import Dict, Any, Optional
import time

@dataclass
class InterModelMessage:
    task_id: str
    source: str
    target: str
    operation: str
    payload: Dict[str, Any]
    expected_output: str
    status: str = "pending"
    timestamp: float = field(default_factory=time.time)

    def to_dict(self) -> Dict[str, Any]:
        return {
            "task_id": self.task_id,
            "source": self.source,
            "target": self.target,
            "operation": self.operation,
            "payload": self.payload,
            "expected_output": self.expected_output,
            "status": self.status,
            "timestamp": self.timestamp
        }
