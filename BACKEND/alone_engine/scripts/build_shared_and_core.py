import os, sys

BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def write_f(rel_path, content):
    full_path = os.path.join(BASE_DIR, rel_path)
    os.makedirs(os.path.dirname(full_path), exist_ok=True)
    with open(full_path, "w", encoding="utf-8") as f:
        f.write(content.strip() + "\n")
    print(f"Created: {rel_path}")

# ==============================================================================
# 1. SHARED PROTOCOLS & SCHEMAS
# ==============================================================================

write_f("shared/__init__.py", """\"\"\"ALONE Shared Intelligence Infrastructure.\"\"\"""")

write_f("shared/schemas/__init__.py", """\"\"\"Shared JSON Schemas and Data Models.\"\"\"""")

write_f("shared/schemas/request_schema.json", """{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "AloneRequestSchema",
  "type": "object",
  "properties": {
    "task_id": {"type": "string"},
    "query": {"type": "string"},
    "user_id": {"type": "string"},
    "device_context": {"type": "object"},
    "parameters": {"type": "object"}
  },
  "required": ["query"]
}""")

write_f("shared/schemas/response_schema.json", """{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "AloneResponseSchema",
  "type": "object",
  "properties": {
    "task_id": {"type": "string"},
    "status": {"type": "string", "enum": ["SUCCESS", "FAILED", "BLOCKED"]},
    "answer": {"type": "string"},
    "verified": {"type": "boolean"},
    "pipeline": {"type": "object"}
  },
  "required": ["status", "answer", "verified"]
}""")

write_f("shared/schemas/task_schema.json", """{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "AloneTaskLifecycleSchema",
  "type": "object",
  "properties": {
    "task_id": {"type": "string"},
    "state": {
      "type": "string",
      "enum": ["CREATED", "ANALYZING", "PLANNING", "RESEARCHING", "REVIEWING", "READY", "EXECUTING", "VERIFYING", "SUCCEEDED", "FAILED", "BLOCKED"]
    },
    "created_at": {"type": "number"},
    "updated_at": {"type": "number"},
    "history": {"type": "array"}
  },
  "required": ["task_id", "state"]
}""")

write_f("shared/schemas/model_message_schema.json", """{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "title": "AloneInterModelMessageSchema",
  "type": "object",
  "properties": {
    "task_id": {"type": "string"},
    "source": {"type": "string", "enum": ["orchestrator", "planning", "researching", "execution"]},
    "target": {"type": "string", "enum": ["orchestrator", "planning", "researching", "execution"]},
    "operation": {"type": "string"},
    "payload": {"type": "object"},
    "expected_output": {"type": "string"},
    "status": {"type": "string", "enum": ["pending", "in_progress", "completed", "failed"]}
  },
  "required": ["task_id", "source", "target", "operation", "payload", "status"]
}""")

write_f("shared/protocols/__init__.py", """\"\"\"Standardized Communication Protocols.\"\"\"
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
""")

# ==============================================================================
# 2. SHARED INFERENCE, MEMORY, KNOWLEDGE, TOKENIZATION
# ==============================================================================

write_f("shared/tokenization/__init__.py", """\"\"\"Shared Tokenization Primitives.\"\"\"
import re
from typing import List

class ByteTokenizer:
    \"\"\"Zero-dependency tokenization engine.\"\"\"
    def encode(self, text: str) -> List[int]:
        return list(text.encode("utf-8"))

    def decode(self, tokens: List[int]) -> str:
        return bytes(tokens).decode("utf-8", errors="replace")

    def tokenize_words(self, text: str) -> List[str]:
        return re.findall(r"\\b\\w+\\b", text.lower())
""")

write_f("shared/inference/__init__.py", """\"\"\"Unified Inference Engine & Model Interfaces.\"\"\"
from dataclasses import dataclass
from typing import Optional, Dict, Any

@dataclass
class GenerationConfig:
    temperature: float = 0.3
    max_tokens: int = 1024
    top_p: float = 0.95
    stop_sequences: list = None

class ModelInterface:
    def complete(self, prompt: str, config: Optional[GenerationConfig] = None) -> str:
        raise NotImplementedError
""")

write_f("shared/memory/__init__.py", """\"\"\"Shared Memory Layer (Short-term, Long-term, Task, Conversation).\"\"\"
from typing import Dict, Any, List, Optional
import time

class ShortTermMemory:
    def __init__(self, max_items: int = 20):
        self.max_items = max_items
        self.buffer: List[Dict[str, Any]] = []

    def push(self, item: Dict[str, Any]):
        self.buffer.append({**item, "timestamp": time.time()})
        if len(self.buffer) > self.max_items:
            self.buffer.pop(0)

    def get_recent(self) -> List[Dict[str, Any]]:
        return list(self.buffer)

class ConversationMemory:
    def __init__(self):
        self.turns: List[Dict[str, str]] = []

    def record_turn(self, user: str, assistant: str, metadata: Optional[Dict[str, Any]] = None):
        self.turns.append({
            "user": user,
            "assistant": assistant,
            "timestamp": time.time(),
            "metadata": metadata or {}
        })

    def get_history(self, limit: int = 5) -> List[Dict[str, str]]:
        return self.turns[-limit:]

class TaskMemory:
    def __init__(self):
        self.tasks: Dict[str, Dict[str, Any]] = {}

    def save_task(self, task_id: str, data: Dict[str, Any]):
        self.tasks[task_id] = {**data, "updated_at": time.time()}

    def get_task(self, task_id: str) -> Optional[Dict[str, Any]]:
        return self.tasks.get(task_id)

class MemoryManager:
    def __init__(self):
        self.short_term = ShortTermMemory()
        self.conversation = ConversationMemory()
        self.task = TaskMemory()
""")

write_f("shared/knowledge/__init__.py", """\"\"\"Shared Knowledge Base & Document Processor.\"\"\"
from typing import Dict, Any, List, Optional

class KnowledgeBase:
    \"\"\"Unified knowledge store.\"\"\"
    def __init__(self):
        self.records: Dict[str, Dict[str, Any]] = {}

    def store(self, key: str, record: Dict[str, Any]):
        self.records[key.lower().strip()] = record

    def retrieve(self, query: str) -> Optional[Dict[str, Any]]:
        q = query.lower().strip()
        for k, v in self.records.items():
            if k in q or q in k:
                return v
        return None
""")

write_f("shared/retrieval/__init__.py", """\"\"\"Shared Retrieval Infrastructure.\"\"\"
from typing import List, Dict, Any

class SearchManager:
    def search(self, query: str, limit: int = 5) -> List[Dict[str, Any]]:
        return []
""")

write_f("shared/safety/__init__.py", """\"\"\"Shared Zero-Trust Safety and Permissions Engine.\"\"\"
import re
from typing import Dict, Any

class SafetyPolicy:
    @staticmethod
    def assess_risk(task: str) -> str:
        t = task.lower()
        if any(w in t for w in ["rm -rf", "delete all", "drop database", "format disk"]):
            return "DANGEROUS"
        if any(w in t for w in ["open", "launch", "start", "run"]):
            return "DEVICE_ACTION"
        return "SAFE_READ_ONLY"

    @staticmethod
    def is_permission_required(risk: str) -> bool:
        return risk in ["DANGEROUS", "RESTRICTED"]
""")

write_f("shared/verification/__init__.py", """\"\"\"Shared Verification Primitives.\"\"\"
from typing import Dict, Any

class VerificationGate:
    @staticmethod
    def verify_criteria(observed: Dict[str, Any], criteria: str) -> bool:
        return bool(observed.get("verified", True))
""")

write_f("shared/observability/__init__.py", """\"\"\"Shared Observability (Metrics, Tracing, Logging).\"\"\"
import time
import logging

logger = logging.getLogger("alone_intelligence")

class MetricTracker:
    def __init__(self):
        self.latencies = []

    def record_latency(self, duration_ms: float):
        self.latencies.append(duration_ms)
""")

write_f("shared/intelligence/__init__.py", """\"\"\"Shared Intelligence Primitives.\"\"\"""")
write_f("shared/intelligence/response_engine/__init__.py", """\"\"\"Natural Language Formatter & Response Sanitizer.\"\"\"
import re

def clean_natural_language(text: str) -> str:
    cleaned = re.sub(r'\\s*\\([a-zA-Z0-9\\s\\-–—,.:;!/\"\\'əɪʊʌɒæeɛɜːɑːɔːθðʃʒŋʔ]+\\)\\s*', ' ', text)
    cleaned = re.sub(r'\\[\\d+\\]', '', cleaned)
    cleaned = re.sub(r'\\s{2,}', ' ', cleaned)
    return cleaned.strip()
""")

print("Shared infrastructure generated successfully.")
