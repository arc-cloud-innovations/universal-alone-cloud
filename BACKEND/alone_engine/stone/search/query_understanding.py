"""STONE 1.0 Query Understanding Module.
Extracts structured intent, topic, entities, timeframe, depth, and constraints from questions.
"""

from dataclasses import dataclass, field
from enum import Enum
from typing import List, Optional
import re


class QueryIntent(str, Enum):
    RESEARCH = "research"
    FACTUAL = "factual"
    COMPARATIVE = "comparative"
    NAVIGATIONAL = "navigational"
    EXPLORATORY = "exploratory"


class TimeFrame(str, Enum):
    LATEST = "latest"
    RECENT = "recent"
    HISTORICAL = "historical"
    SPECIFIC = "specific"
    NONE = "none"


@dataclass
class QueryAnalysis:
    original_query: str
    cleaned_query: str
    intent: QueryIntent
    topic: str
    entities: List[str] = field(default_factory=list)
    timeframe: TimeFrame = TimeFrame.NONE
    timeframe_spec: Optional[str] = None
    depth: str = "deep"  # fast, deep, exhaustive
    constraints: List[str] = field(default_factory=list)
    required_evidence: List[str] = field(default_factory=list)


class QueryUnderstander:
    """Analyzes user questions to determine semantic structure and research parameters."""

    TEMPORAL_PATTERNS = {
        TimeFrame.LATEST: [r"\blatest\b", r"\bcurrent\b", r"\brecent\b", r"\btoday\b", r"\bnow\b", r"\b202[4-9]\b"],
        TimeFrame.HISTORICAL: [r"\bhistory\b", r"\borigin\b", r"\bevolution\b", r"\bpast\b", r"\b19\d{2}\b"],
    }

    INTENT_PATTERNS = {
        QueryIntent.COMPARATIVE: [r"\bvs\b", r"\bversus\b", r"\bcompare\b", r"\bdifference between\b"],
        QueryIntent.RESEARCH: [r"\bresearch\b", r"\binvestigate\b", r"\banalyze\b", r"\bdevelopments in\b", r"\bstate of\b"],
        QueryIntent.FACTUAL: [r"\bwhat is\b", r"\bwho is\b", r"\bwhen did\b", r"\bhow many\b", r"\bwhere is\b"],
    }

    def analyze(self, query: str, requested_mode: Optional[str] = None) -> QueryAnalysis:
        cleaned = re.sub(r"\s+", " ", query.strip())
        lower_q = cleaned.lower()

        # Intent detection
        intent = QueryIntent.EXPLORATORY
        for candidate_intent, patterns in self.INTENT_PATTERNS.items():
            if any(re.search(pat, lower_q) for pat in patterns):
                intent = candidate_intent
                break

        # Timeframe detection
        timeframe = TimeFrame.NONE
        timeframe_spec = None
        for tf, patterns in self.TEMPORAL_PATTERNS.items():
            for pat in patterns:
                m = re.search(pat, lower_q)
                if m:
                    timeframe = tf
                    timeframe_spec = m.group(0)
                    break
            if timeframe != TimeFrame.NONE:
                break

        # Check for specific year (e.g. 2026, 2025)
        year_match = re.search(r"\b(20\d{2})\b", lower_q)
        if year_match:
            timeframe = TimeFrame.SPECIFIC
            timeframe_spec = year_match.group(1)

        # Depth determination
        if requested_mode:
            depth = "fast" if "fast" in requested_mode else ("exhaustive" if "deep" in requested_mode else "deep")
        else:
            if intent in (QueryIntent.RESEARCH, QueryIntent.COMPARATIVE) or "deep" in lower_q:
                depth = "deep"
            elif intent == QueryIntent.FACTUAL:
                depth = "fast"
            else:
                depth = "deep"

        # Topic & Entity extraction
        # Strip common interrogative phrases
        topic = re.sub(
            r"^(research|investigate|tell me about|what is the|what are|explain|who is|can you know the|how does)\s+",
            "",
            cleaned,
            flags=re.IGNORECASE,
        ).rstrip("?.").strip()

        # Simple entity detection based on capitalized words or quoted phrases
        quotes = re.findall(r'"([^"]+)"', cleaned)
        capitalized = [w for w in re.findall(r"\b[A-Z][a-zA-Z0-9_-]+\b", cleaned) if w.lower() not in {"what", "who", "where", "how", "why", "when", "can", "is", "the", "a", "an", "research", "tell"}]
        entities = list(dict.fromkeys(quotes + capitalized))

        # Constraints
        constraints = []
        if "without" in lower_q:
            constraints.append("negative constraint detected")
        if "only" in lower_q:
            constraints.append("strict focus constraint detected")

        # Required evidence
        evidence = ["factual sources", "primary citations"]
        if intent == QueryIntent.COMPARATIVE:
            evidence.extend(["comparative metrics", "direct benchmarks"])
        if timeframe in (TimeFrame.LATEST, TimeFrame.SPECIFIC):
            evidence.append(f"time-bound evidence ({timeframe_spec or 'current'})")

        return QueryAnalysis(
            original_query=query,
            cleaned_query=cleaned,
            intent=intent,
            topic=topic or cleaned,
            entities=entities,
            timeframe=timeframe,
            timeframe_spec=timeframe_spec,
            depth=depth,
            constraints=constraints,
            required_evidence=evidence,
        )
