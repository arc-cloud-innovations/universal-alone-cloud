"""Research telemetry and execution metrics for Stone Research Core 1.0 (Section 32)."""
import time
from typing import Dict, Any, List
from pydantic import BaseModel, Field


class ResearchMetricsCollector:
    """Tracks research performance, timing, source counts, and operational health."""

    def __init__(self):
        self.start_time = time.time()
        self.search_count: int = 0
        self.fetch_count: int = 0
        self.failed_fetch_count: int = 0
        self.sources_analyzed: int = 0
        self.evidence_count: int = 0
        self.contradictions_count: int = 0
        self.tokens_used: int = 0
        self.errors: List[str] = []

    def record_search(self, count: int = 1) -> None:
        self.search_count += count

    def record_fetch(self, success: bool = True) -> None:
        self.fetch_count += 1
        if not success:
            self.failed_fetch_count += 1

    def record_evidence(self, count: int = 1) -> None:
        self.evidence_count += count

    def record_error(self, message: str) -> None:
        self.errors.append(message)

    def summary(self) -> Dict[str, Any]:
        return {
            "elapsed_ms": int((time.time() - self.start_time) * 1000),
            "search_count": self.search_count,
            "fetch_count": self.fetch_count,
            "failed_fetch_count": self.failed_fetch_count,
            "sources_analyzed": self.sources_analyzed,
            "evidence_count": self.evidence_count,
            "contradictions_count": self.contradictions_count,
            "error_count": len(self.errors),
        }
