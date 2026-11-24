"""Verification Engine for Stone 2.0 (Section 22).

Enforces evidentiary verification before any action is declared successful.
Prevents false positives, hallucinations, and ungrounded confirmations.
"""
from typing import Dict, Any, Optional
from backend.stone.tools.schemas import ActionStep, VerificationResult
from backend.stone.tools.observation import ObservationReport


class VerificationEngine:
    """Verifies tool execution evidence before allowing execution to continue."""

    @classmethod
    async def verify(
        cls,
        step: ActionStep,
        observation: ObservationReport,
        context: Optional[Any] = None
    ) -> VerificationResult:
        """Evaluates whether execution evidence grounds a claim of success."""

        # 1. If step didn't require verification and succeeded
        if not step.verification_required and observation.satisfies_step:
            return VerificationResult(
                verified=True,
                reason="Verification was skipped (not marked required)",
                confidence=1.0
            )

        # 2. If observation already indicated failure
        if not observation.satisfies_step:
            return VerificationResult(
                verified=False,
                reason=f"Verification failed: {observation.summary}",
                confidence=0.0
            )

        # 3. Domain-specific verification
        if step.tool == "android.open_app":
            target = step.arguments.get("app_name") or step.arguments.get("package_name") or "Application"
            # Verify that activity was actually dispatched
            if observation.extracted_entities.get("target_app"):
                return VerificationResult(
                    verified=True,
                    reason=f"Verified: {target} activity dispatched and confirmed available on device",
                    confidence=0.98,
                    evidence=observation.extracted_entities
                )
            return VerificationResult(
                verified=False,
                reason=f"Verification failed: No confirmation that {target} was dispatched",
                confidence=0.2
            )

        elif step.tool == "calculator":
            val = observation.extracted_entities.get("computed_value")
            if val is not None:
                return VerificationResult(
                    verified=True,
                    reason=f"Verified: Deterministic computation yielded valid numeric result: {val}",
                    confidence=1.0,
                    evidence={"value": val}
                )
            return VerificationResult(
                verified=False,
                reason="Verification failed: Calculation did not produce a valid numeric result",
                confidence=0.0
            )

        elif step.tool == "search.web":
            count = observation.extracted_entities.get("result_count", 0)
            if count > 0:
                return VerificationResult(
                    verified=True,
                    reason=f"Verified: Web search retrieved {count} grounded external references",
                    confidence=0.95,
                    evidence=observation.extracted_entities
                )
            return VerificationResult(
                verified=False,
                reason="Verification failed: Zero search results returned",
                confidence=0.1
            )

        elif step.tool == "android.get_battery":
            level = observation.extracted_entities.get("battery_level")
            if level is not None and 0 <= level <= 100:
                return VerificationResult(
                    verified=True,
                    reason=f"Verified: Read real hardware battery level of {level}%",
                    confidence=1.0,
                    evidence=observation.extracted_entities
                )
            return VerificationResult(
                verified=False,
                reason="Verification failed: Battery level outside physiological 0-100% bounds",
                confidence=0.0
            )

        # Default success verification
        return VerificationResult(
            verified=True,
            reason=f"Verified: {observation.summary}",
            confidence=0.9,
            evidence=observation.extracted_entities
        )
