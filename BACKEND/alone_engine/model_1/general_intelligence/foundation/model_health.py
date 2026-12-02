"""ALONE Model 1 — Foundation Model Health Tracker.
Monitors operational availability, latency metrics, token throughput, and memory consumption.
"""

import time
import psutil
import os
from typing import Dict, Any


class ModelHealthTracker:
    """Tracks runtime operational metrics for the single shared foundation model."""

    def __init__(self, model_id: str = "alone-model-1-foundation", version: str = "1.0.0-basic"):
        self.model_id = model_id
        self.version = version
        self.start_time = time.time()
        self.total_requests = 0
        self.successful_requests = 0
        self.failed_requests = 0
        self.total_tokens_generated = 0
        self.total_latency_ms = 0.0
        self.is_loaded = False
        self.last_error: str = ""

    def record_load_success(self):
        self.is_loaded = True

    def record_inference(self, tokens_generated: int, latency_ms: float, success: bool = True, error: str = ""):
        self.total_requests += 1
        if success:
            self.successful_requests += 1
            self.total_tokens_generated += tokens_generated
            self.total_latency_ms += latency_ms
        else:
            self.failed_requests += 1
            self.last_error = error

    def get_status(self) -> str:
        if not self.is_loaded:
            return "OFFLINE"
        if self.failed_requests > 0 and (self.failed_requests / max(1, self.total_requests)) > 0.2:
            return "DEGRADED"
        return "HEALTHY"

    def get_health_report(self) -> Dict[str, Any]:
        avg_latency = (self.total_latency_ms / max(1, self.successful_requests)) if self.successful_requests > 0 else 0.0
        uptime_seconds = time.time() - self.start_time
        
        # Memory tracking
        process = psutil.Process(os.getpid())
        mem_info = process.memory_info()
        rss_mb = mem_info.rss / (1024 * 1024)

        return {
            "model_id": self.model_id,
            "version": self.version,
            "status": self.get_status(),
            "is_loaded": self.is_loaded,
            "uptime_seconds": round(uptime_seconds, 2),
            "total_requests": self.total_requests,
            "successful_requests": self.successful_requests,
            "failed_requests": self.failed_requests,
            "total_tokens_generated": self.total_tokens_generated,
            "avg_latency_ms": round(avg_latency, 2),
            "memory_usage_mb": round(rss_mb, 2),
            "last_error": self.last_error if self.last_error else None
        }

