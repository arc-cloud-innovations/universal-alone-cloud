"""Shared Observability (Metrics, Tracing, Logging)."""
import time
import logging

logger = logging.getLogger("alone_intelligence")

class MetricTracker:
    def __init__(self):
        self.latencies = []

    def record_latency(self, duration_ms: float):
        self.latencies.append(duration_ms)
