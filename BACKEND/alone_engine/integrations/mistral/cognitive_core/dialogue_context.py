"""
ALONE Dialogue State & Multi-Turn Context Manager.
Cognitive Core Component: Context Isolation & Relevance Engine (CIRE).

Maintains dialogue history, conversation sessions, active entity references,
and comparison states without polluting new independent requests with stale context.
Enforces the Primary User Authority Rule: The explicit subject in the current query
always overrides any historical subject without cross-topic contamination.
"""

import logging
import re
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Tuple

logger = logging.getLogger("alone.cognitive.context")


@dataclass
class ConversationTurn:
    role: str  # "user" or "assistant"
    content: str
    entities: List[str] = field(default_factory=list)
    action: Optional[str] = None
    intent: Optional[str] = None


DialogueTurn = ConversationTurn


class DialogueState:
    """Tracks continuous conversation context across multiple turns."""

    def __init__(self, session_id: str, user_id: Optional[str] = None):
        self.session_id = session_id
        self.user_id = user_id
        self.turns: List[ConversationTurn] = []
        self.active_entities: List[str] = []
        self.active_subject: Optional[str] = None
        self.active_project: Optional[str] = "arc-cloud-cli"
        self.comparison_candidates: List[str] = []
        self.last_assistant_response: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        """Serializes dialogue state for Supabase Unified Intelligence DB."""
        return {
            "session_id": self.session_id,
            "user_id": self.user_id,
            "active_subject": self.active_subject,
            "active_entities": self.active_entities,
            "active_project": self.active_project,
            "comparison_candidates": self.comparison_candidates,
            "last_assistant_response": self.last_assistant_response,
            "turn_count": len(self.turns),
            "recent_turns": [
                {
                    "role": t.role,
                    "content": t.content,
                    "entities": t.entities,
                    "action": t.action,
                    "intent": t.intent,
                }
                for t in self.turns[-6:]
            ],
        }

    def add_turn(self, role: str, content: str, entities: Optional[List[str]] = None, action: Optional[str] = None, intent: Optional[str] = None):
        turn_entities = entities or []
        self.turns.append(ConversationTurn(
            role=role,
            content=content,
            entities=turn_entities,
            action=action,
            intent=intent
        ))
        if role == "assistant":
            self.last_assistant_response = content
        if turn_entities:
            self.active_subject = turn_entities[0]
            for ent in turn_entities:
                if ent not in self.active_entities:
                    self.active_entities.append(ent)
            self.active_entities = self.active_entities[-8:]

    def hydrate_from_history(self, history: List[Dict[str, str]]):
        """Hydrates dialogue state from incoming request turn history."""
        if not history:
            return
        for turn in history:
            role = turn.get("role", "user")
            content = turn.get("content", "")
            # Only USER turns set the active conversational entity to prevent assistant citations (e.g. April matching RIL) from hijacking the topic!
            explicit = self.detect_explicit_entity(content) if role == "user" else None
            ents = [explicit] if explicit else []
            self.add_turn(role=role, content=content, entities=ents)
            if "mistral" in content.lower() and "gemini" in content.lower():
                self.set_comparison_candidates("Mistral", "Gemini")
            elif "google" in content.lower() and "microsoft" in content.lower():
                self.set_comparison_candidates("Google", "Microsoft")

    def set_comparison_candidates(self, candidate1: str, candidate2: str):
        self.comparison_candidates = [candidate1.strip(), candidate2.strip()]

    @staticmethod
    def detect_explicit_entity(q: str) -> Optional[str]:
        """
        Dynamically extracts named organizations, political entities, or countries from the query.
        Returns the entity string if explicitly present, or None if the query is a subject-less follow-up.
        """
        low = q.lower().strip(" ?.")
        PRONOUNS = {
            "it", "that", "this", "them", "which", "the company", "the founder",
            "the service", "all time", "its headquarters", "its ceo", "the ceo",
            "what", "who", "where", "how", "the person", "the country"
        }

        # 0. Explicit topic switch: "now tell me about [X]", "tell me about [X]", "what about [X]"
        m0 = re.search(r"^(?:now\s+)?(?:tell me about|what about|explain|describe)\s+([a-zA-Z0-9_\-\. ]{2,40})$", low)
        if m0:
            target = m0.group(1).strip()
            if target not in PRONOUNS and not target.startswith("its "):
                return target

        # 1. Preposition: "of [Entity]", "for [Entity]", "in [Entity]", "at [Entity]"
        m1 = re.search(r"\b(?:of|for|in|at)\s+(?:the\s+)?([a-zA-Z0-9_\-\. ]{2,40})$", low)
        if m1:
            tail = m1.group(1).strip()
            if tail not in PRONOUNS and not tail.startswith("its "):
                return tail

        # 2. Possessive: "[Entity]'s"
        m2 = re.search(r"\b([a-zA-Z0-9_\-]{2,30})'s\s+", low)
        if m2:
            prefix = m2.group(1).strip()
            if prefix not in PRONOUNS and prefix not in {"who", "what", "how", "there"}:
                return prefix

        # 3. Transitive verb: "who founded [Entity]", "who started [Entity]", "who runs [Entity]"
        m3 = re.search(r"^(?:who|who's|who is)\s+(?:founded|started|created|leads|runs|chairs)\s+(?:the\s+)?([a-zA-Z0-9_\-\. ]{2,40})$", low)
        if m3:
            cand = m3.group(1).strip()
            if cand not in PRONOUNS and cand not in {"it", "that"}:
                return cand

        # 4. Known organizational/civic keywords lookup (with strict word boundaries)
        try:
            from .knowledge_retriever import CORPORATE_KNOWLEDGE, CIVIC_KNOWLEDGE
            for k, c in CORPORATE_KNOWLEDGE.items():
                if re.search(rf"\b{re.escape(k)}\b", low) or any(re.search(rf"\b{re.escape(a)}\b", low) for a in c.aliases):
                    return c.entity
            for k, cv in CIVIC_KNOWLEDGE.items():
                if re.search(rf"\b{re.escape(k)}\b", low) or any(re.search(rf"\b{re.escape(a)}\b", low) for a in cv.aliases):
                    return cv.country
        except Exception:
            pass

        return None

    def resolve_references(self, query: str) -> Tuple[str, Optional[str]]:
        """
        Resolves pronouns, possessives, and missing subjects across conversation turns.
        Enforces Context Isolation: Explicit new subjects in the user request take immediate
        authority and NEVER inherit prior entities.
        Returns (resolved_query, resolved_entity_note).
        """
        resolved = query.strip()
        low = resolved.lower()
        note = None

        # Check if query introduces an explicit new entity (Primary User Authority Rule)
        explicit_entity = self.detect_explicit_entity(query)
        if explicit_entity:
            clean_entity = re.sub(r"\b(?:company|corporation|inc|ltd|limited|country|nation)\b", "", explicit_entity, flags=re.IGNORECASE).strip()
            self.active_subject = clean_entity.title() if clean_entity else explicit_entity.title()
            if self.active_subject not in self.active_entities:
                self.active_entities.append(self.active_subject)
            return resolved, f"Explicit entity detected / topic switched to {self.active_subject}"

        # If NO explicit entity in current query, resolve follow-ups using active context:
        active_subj = self.active_subject or (self.active_entities[-1] if self.active_entities else None)
        if active_subj:
            # 1. Comparison follow-ups (e.g. "which one is better for coding?", "what about the API cost?")
            if len(self.comparison_candidates) >= 2:
                cand1, cand2 = self.comparison_candidates[0], self.comparison_candidates[1]
                if "coding" in low and ("better" in low or "which" in low):
                    return f"Which is better for coding between {cand1} and {cand2}?", f"Resolved comparison follow-up -> {cand1} vs {cand2} (coding)"
                if any(w in low for w in ["api cost", "cost", "pricing", "cheaper"]):
                    return f"What is the API cost comparison between {cand1} and {cand2}?", f"Resolved comparison follow-up -> {cand1} vs {cand2} (cost)"
                if "second one" in low or "the second" in low:
                    resolved = re.sub(r"\b(the\s+)?second\s+one\b", cand2, resolved, flags=re.IGNORECASE)
                    return resolved, f"Resolved 'second one' -> {cand2}"
                if "first one" in low or "the first" in low:
                    resolved = re.sub(r"\b(the\s+)?first\s+one\b", cand1, resolved, flags=re.IGNORECASE)
                    return resolved, f"Resolved 'first one' -> {cand1}"

            # 2. Possessive & Pronoun resolution ("its founders", "its headquarters", "who founded it?")
            possessive_form = f"{active_subj}'s" if not active_subj.endswith("s") else f"{active_subj}'"
            if re.search(r"\b(its|the company's|their)\b", low):
                resolved = re.sub(r"\b(its|the company's|their)\b", possessive_form, resolved, flags=re.IGNORECASE)
                return resolved, f"Resolved possessive reference -> {possessive_form}"
            elif re.search(r"\b(it|that)\b", low) and not any(w in low for w in ["open it", "close it", "delete it", "run it", "stop it", "make it", "shorten it", "summarize it", "translate it"]):
                resolved = re.sub(r"\b(it|that)\b", active_subj, resolved, flags=re.IGNORECASE)
                return resolved, f"Resolved pronoun -> {active_subj}"

            # 3. Missing Subject in Follow-up (e.g. "founder or co founder", "who is the director", "what about the headquarters")
            is_attr_query = any(w in low for w in ["founder", "founders", "founded", "co-founder", "co founder", "director", "directors", "ceo", "board", "revenue", "headquarters", "created", "started", "owner", "owns", "capital", "pm", "president"])
            if is_attr_query:
                resolved = f"{resolved} of {active_subj}"
                return resolved, f"Inherited active subject -> {active_subj}"

        return resolved, note

    def get_context_summary(self) -> str:
        """Returns concise context string for grounding."""
        if not self.turns:
            return ""
        recent = self.turns[-4:]
        lines = []
        for t in recent:
            prefix = "User" if t.role == "user" else "ALONE"
            snippet = t.content.replace("\n", " ").strip()
            if len(snippet) > 120:
                snippet = snippet[:117] + "..."
            lines.append(f"{prefix}: {snippet}")
        return " | ".join(lines)


# Global in-memory dialogue session registry
_SESSIONS: Dict[str, DialogueState] = {}


def get_dialogue_state(session_id: str = "default_session", user_id: Optional[str] = None) -> DialogueState:
    if session_id not in _SESSIONS:
        _SESSIONS[session_id] = DialogueState(session_id=session_id, user_id=user_id)
    state = _SESSIONS[session_id]
    if user_id and not state.user_id:
        state.user_id = user_id
    return state
