"""
ALONE — Recovery Manager
Orchestrates diagnosis, retry limits, rollbacks, and alternative plan generation for failed actions.
"""

from typing import Dict, Any, List, Optional
from app.recovery.error_analyzer import ErrorAnalyzer, ErrorDiagnosis
from app.recovery.retry_policy import RetryPolicy
from app.recovery.rollback import RollbackManager
from app.ai.recovery_planner import RecoveryPlanner
from app.ai.schemas import PrimitiveAction, ExecutionResult
from app.utils.logger import get_logger

logger = get_logger("recovery.manager")


class RecoveryManager:
    """Master error recovery coordinator for ALONE Brain."""

    _instance: Optional["RecoveryManager"] = None

    def __init__(self):
        self.analyzer = ErrorAnalyzer()
        self.retry_policy = RetryPolicy(max_retries=2)
        self.rollback = RollbackManager()
        self.planner = RecoveryPlanner()

    @classmethod
    def get_instance(cls) -> "RecoveryManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def handle_failure(
        self,
        task_id: str,
        action: PrimitiveAction,
        result: ExecutionResult,
        context: Dict[str, Any]
    ) -> Optional[List[PrimitiveAction]]:
        """Diagnoses failure, manages retries, and yields recovery actions."""
        diagnosis = self.analyzer.analyze(action.type.value, result.error or "", context)
        logger.warning(f"RecoveryManager diagnosed failure: {diagnosis.category.value} ({diagnosis.root_cause})")

        sig = f"{action.type.value}:{action.target}"

        if not diagnosis.recoverable:
            logger.warning(f"Unrecoverable error in {sig}. Triggering rollback.")
            self.rollback.rollback_all()
            return None

        if not self.retry_policy.should_retry(sig):
            logger.warning(f"Retry limit reached for {sig}. Rolling back task modifications.")
            self.rollback.rollback_all()
            return None

        self.retry_policy.record_attempt(sig)
        return self.planner.plan_recovery(task_id, action, result, context)

    def on_task_success(self):
        self.rollback.commit()
        self.retry_policy.reset()
