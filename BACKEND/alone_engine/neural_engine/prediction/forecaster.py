"""Prediction submodule: RAG-grounded future decision & risk forecasting."""

from typing import Any, Dict, List, Optional
from integrations.github.intelligence.rag_memory import SupabaseRAGMemoryEngine


class FutureDecisionForecaster:
    """Produces future task recommendations grounded in retrieved RAG history."""

    @staticmethod
    def predict(
        user_id: str,
        goal: str,
        repository_full_name: Optional[str] = None,
        top_k: int = 5,
    ) -> Dict[str, Any]:
        memories = SupabaseRAGMemoryEngine.retrieve_relevant_history(
            user_id=user_id,
            query=goal,
            repository_full_name=repository_full_name,
            top_k=top_k,
        )
        analysis = SupabaseRAGMemoryEngine.analyze_past_and_present(
            user_id=user_id,
            query=goal,
            repository_full_name=repository_full_name,
        )

        if not memories:
            confidence = 0.5
            recommendation = (
                f"No prior historical movements matched '{goal}'. "
                "Proceed with standard UGCE repository scan before making changes."
            )
            risk_signal = "UNKNOWN_BASELINE"
        else:
            avg_score = sum(float(m.get("success_score", 0.0)) for m in memories) / len(memories)
            avg_sim = sum(float(m.get("similarity", 0.0)) for m in memories) / len(memories)
            confidence = round(min(0.99, max(0.15, 0.5 * avg_score + 0.5 * avg_sim)), 2)

            failures = [m for m in memories if float(m.get("success_score", 1.0)) < 0.5]
            if failures:
                risk_signal = "CAUTION_PAST_FAILURES"
                recommendation = (
                    f"Found {len(failures)} prior low-score/failed movement(s) related to '{goal}'. "
                    f"Review past failure context ({failures[0].get('action_name')}) and validate dependencies before execution."
                )
            else:
                risk_signal = "HIGH_SUCCESS_PRECEDENT"
                recommendation = (
                    f"Strong precedent across {len(memories)} similar movement(s) (avg score {avg_score:.2f}). "
                    "Safe to proceed with automated UGCE planning and verification."
                )

        return {
            "success": True,
            "goal": goal,
            "repository_full_name": repository_full_name,
            "confidence": confidence,
            "risk_signal": risk_signal,
            "recommendation": recommendation,
            "evidence_count": len(memories),
            "present_avg_score": analysis.get("present_avg_score", 0.0),
            "past_avg_score": analysis.get("past_avg_score", 0.0),
            "supporting_memories": memories,
        }

