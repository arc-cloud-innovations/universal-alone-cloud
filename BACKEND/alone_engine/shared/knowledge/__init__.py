"""Shared Knowledge Base & Document Processor."""
from typing import Dict, Any, List, Optional

class KnowledgeBase:
    """Unified knowledge store."""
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
