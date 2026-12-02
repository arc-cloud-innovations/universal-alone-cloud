"""
ALONE Subsystem Health Monitoring
=================================
Continuous supervision and automatic recovery of all 13 core assistant subsystems.
"""

from app.health.health_monitor import health_monitor

__all__ = ["health_monitor"]
