"""Repository for Stone Research sessions (Section 28)."""
import json
import logging
from typing import List, Optional, Any, Dict
from backend.stone.storage.database import StoneResearchDatabase, db as default_db
from backend.stone.schemas.answer import ResearchResponse, Citation, SourceSummary

logger = logging.getLogger(__name__)


class StoneResearchRepository:
    """Provides atomic persistence and query interfaces for research sessions."""

    def __init__(self, database: Optional[StoneResearchDatabase] = None):
        self.db = database or default_db

    def save_session(self, res: ResearchResponse) -> None:
        """Persists a complete research response to the database."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT OR REPLACE INTO research_sessions (
                    research_id,
                    question,
                    status,
                    answer,
                    confidence,
                    iterations,
                    research_summary_json,
                    claims_json,
                    citations_json,
                    sources_json,
                    uncertainties_json,
                    follow_ups_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    res.research_id,
                    res.question,
                    res.status,
                    res.answer,
                    res.confidence,
                    res.iterations,
                    json.dumps(res.research_summary),
                    json.dumps(res.claims),
                    json.dumps([c.model_dump() for c in res.citations]),
                    json.dumps([s.model_dump() for s in res.sources]),
                    json.dumps(res.uncertainties),
                    json.dumps(res.follow_up_questions),
                ),
            )
            conn.commit()

    def get_session(self, research_id: str) -> Optional[ResearchResponse]:
        """Retrieves a research session by research_id."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute("SELECT * FROM research_sessions WHERE research_id = ?", (research_id,))
            row = cursor.fetchone()
            if not row:
                return None

            citations = [Citation(**c) for c in json.loads(row["citations_json"] or "[]")]
            sources = [SourceSummary(**s) for s in json.loads(row["sources_json"] or "[]")]

            return ResearchResponse(
                research_id=row["research_id"],
                status=row["status"],
                question=row["question"],
                answer=row["answer"],
                research_summary=json.loads(row["research_summary_json"] or "{}"),
                claims=json.loads(row["claims_json"] or "[]"),
                citations=citations,
                sources=sources,
                uncertainties=json.loads(row["uncertainties_json"] or "[]"),
                follow_up_questions=json.loads(row["follow_ups_json"] or "[]"),
                confidence=row["confidence"],
                iterations=row["iterations"],
            )

    def list_recent_sessions(self, limit: int = 20) -> List[dict]:
        """Returns metadata list of recent research sessions."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                "SELECT research_id, question, status, confidence, iterations, created_at FROM research_sessions ORDER BY created_at DESC LIMIT ?",
                (limit,)
            )
            rows = cursor.fetchall()
            return [dict(r) for r in rows]

    # --- Stone Research Core 1.1 Additions ---

    def save_entity(
        self,
        entity_id: str,
        name: str,
        entity_type: str,
        aliases: List[str],
        conversation_id: Optional[str] = None,
        research_ids: Optional[List[str]] = None,
    ) -> None:
        """Persists or updates an entity record."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT OR REPLACE INTO stone_entities (
                    entity_id, name, type, aliases_json, first_seen, last_seen, conversation_id, research_ids_json
                ) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?, ?)
                """,
                (entity_id, name, entity_type, json.dumps(aliases), conversation_id, json.dumps(research_ids or [])),
            )
            conn.commit()

    def get_entities_by_conversation(self, conversation_id: str) -> List[dict]:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute("SELECT * FROM stone_entities WHERE conversation_id = ?", (conversation_id,))
            rows = cursor.fetchall()
            return [dict(r) for r in rows]

    def save_topic_state(
        self,
        conversation_id: str,
        primary_topic: Optional[str],
        secondary_topics: List[str],
        current_focus: Optional[str],
        previous_focus: Optional[str],
    ) -> None:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT INTO stone_topics (
                    conversation_id, primary_topic, secondary_topics_json, current_focus, previous_focus
                ) VALUES (?, ?, ?, ?, ?)
                """,
                (conversation_id, primary_topic, json.dumps(secondary_topics), current_focus, previous_focus),
            )
            conn.commit()

    def get_latest_topic_state(self, conversation_id: str) -> Optional[dict]:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                "SELECT * FROM stone_topics WHERE conversation_id = ? ORDER BY id DESC LIMIT 1",
                (conversation_id,)
            )
            row = cursor.fetchone()
            return dict(row) if row else None

    def save_research_quality(self, research_id: str, quality_data: dict) -> None:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT OR REPLACE INTO stone_research_quality (
                    research_id, coverage, evidence, freshness, source_diversity, contradictions, citation_completeness, overall_score
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    research_id,
                    quality_data.get("coverage", "medium"),
                    quality_data.get("evidence", "moderate"),
                    quality_data.get("freshness", "medium"),
                    quality_data.get("source_diversity", "adequate"),
                    quality_data.get("contradictions", "none"),
                    quality_data.get("citation_completeness", "high"),
                    float(quality_data.get("overall_score", 0.8)),
                ),
            )
            conn.commit()

    def get_research_quality(self, research_id: str) -> Optional[dict]:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute("SELECT * FROM stone_research_quality WHERE research_id = ?", (research_id,))
            row = cursor.fetchone()
            return dict(row) if row else None

    # --- Stone 2.0 Task & Tool Persistence (Section 48) ---

    def save_task(self, task_state: Any) -> None:
        """Persists a Stone 2.0 TaskState to the database."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            plan_json = json.dumps(task_state.plan.model_dump()) if getattr(task_state, "plan", None) else None
            cursor.execute(
                """
                INSERT OR REPLACE INTO stone_tasks (
                    task_id, conversation_id, goal, status, plan_json, final_answer, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                """,
                (
                    task_state.task_id,
                    getattr(task_state, "conversation_id", "default"),
                    getattr(task_state, "goal", ""),
                    task_state.status.value if hasattr(task_state.status, "value") else str(task_state.status),
                    plan_json,
                    getattr(task_state, "final_answer", None),
                )
            )
            conn.commit()

    def get_task(self, task_id: str) -> Optional[dict]:
        """Retrieves a persisted task by ID."""
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute("SELECT * FROM stone_tasks WHERE task_id = ?", (task_id,))
            row = cursor.fetchone()
            if not row:
                return None
            data = dict(row)
            if data.get("plan_json"):
                try:
                    data["plan"] = json.loads(data["plan_json"])
                except Exception:
                    data["plan"] = None
            return data

    def update_task_status(self, task_id: str, status: str, final_answer: Optional[str] = None) -> None:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                UPDATE stone_tasks
                SET status = ?, final_answer = COALESCE(?, final_answer), updated_at = CURRENT_TIMESTAMP
                WHERE task_id = ?
                """,
                (status, final_answer, task_id)
            )
            conn.commit()

    def save_tool_result(self, task_id: str, step_id: str, tool_result: Any) -> None:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT INTO stone_tool_results (
                    task_id, step_id, tool_name, status, result_json, error_json, duration_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    task_id,
                    step_id,
                    tool_result.tool,
                    tool_result.status,
                    json.dumps(tool_result.result) if tool_result.result is not None else None,
                    json.dumps(tool_result.error.model_dump()) if tool_result.error else None,
                    tool_result.metadata.get("duration_ms", 0) if hasattr(tool_result, "metadata") else 0
                )
            )
            conn.commit()

    def save_verification(self, task_id: str, step_id: str, verification: Any) -> None:
        with self.db.get_connection() as conn:
            cursor = conn.cursor()
            cursor.execute(
                """
                INSERT INTO stone_verifications (
                    task_id, step_id, verified, reason, confidence, evidence_json
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    task_id,
                    step_id,
                    1 if verification.verified else 0,
                    verification.reason,
                    verification.confidence,
                    json.dumps(verification.evidence) if getattr(verification, "evidence", None) else None
                )
            )
            conn.commit()

