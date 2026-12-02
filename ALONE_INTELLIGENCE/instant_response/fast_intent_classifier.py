"""
ALONE Fast Intent Classifier (SIRI Tier-1).
Lightweight heuristic, entity-aware regex classification running in < 5ms (guaranteed <= 300ms).
Extracts intent, entity, attribute, response depth, and selects initial execution path.
"""

import enum
import logging
import re
import time
from typing import Any, Dict, List, Optional, Tuple

logger = logging.getLogger("alone.performance.classifier")


class FastIntentType(str, enum.Enum):
    GREETING = "GREETING"
    SIMPLE_FACTUAL = "SIMPLE_FACTUAL"
    FOLLOW_UP = "FOLLOW_UP"
    COMPANY_EXPLANATION = "COMPANY_EXPLANATION"
    RESEARCH = "RESEARCH"
    CODING = "CODING"
    DEVICE_COMMAND = "DEVICE_COMMAND"
    GITHUB_OPERATION = "GITHUB_OPERATION"
    COMPLEX_REASONING = "COMPLEX_REASONING"
    GENERAL_CONVERSATION = "GENERAL_CONVERSATION"


class ExecutionPathType(str, enum.Enum):
    DIRECT_FAST_PATH = "DIRECT_FAST_PATH"
    FAST_MISTRAL_PATH = "FAST_MISTRAL_PATH"
    GENERAL_CONVERSATION_PATH = "GENERAL_CONVERSATION_PATH"
    RESEARCH_PATH = "RESEARCH_PATH"
    DEEP_REASONING_PATH = "DEEP_REASONING_PATH"
    CODING_PATH = "CODING_PATH"
    AGENT_EXECUTION_PATH = "AGENT_EXECUTION_PATH"


class FastResponseDepth(str, enum.Enum):
    EXACT = "EXACT"                  # Name only, number, short fact
    SHORT = "SHORT"                  # 1-2 sentences
    STANDARD = "STANDARD"            # Overview / description (1-2 paragraphs)
    COMPREHENSIVE = "COMPREHENSIVE"  # Deep research, code, multi-turn plan
    TASK_EXECUTION = "TASK_EXECUTION"# Hardware action or API execution


# Compiled pattern definitions for ultra-fast matching (< 1ms)
RE_GREETING = re.compile(
    r"^\s*(hi|hello|hey|good\s+(morning|afternoon|evening)|namaste|hola|what's\s+up|sup)\b(\s+(alone|there|assistant|buddy))?[.!?]*\s*$",
    re.IGNORECASE,
)

RE_JUST_NAME = re.compile(
    r"\b(just|only)\s+(the\s+)?name\b|\bname\s+(only|just)\b|\bgive\s+me\s+(just\s+)?(the\s+)?name\b",
    re.IGNORECASE,
)

RE_CEO = re.compile(r"\b(ceo|chief\s+executive(\s+officer)?|head\s+of\s+the\s+company|director)\b", re.IGNORECASE)
RE_FOUNDERS = re.compile(r"\b(founder(s)?|co-founder(s)?|who\s+(started|founded|created))\b", re.IGNORECASE)
RE_HEADQUARTERS = re.compile(r"\b(headquarter(s)?|located|hq|based\s+in)\b", re.IGNORECASE)
RE_PM = re.compile(r"\b(prime\s+minister|pm\s+for|pm\s+of|president(\s+of)?)\b", re.IGNORECASE)

RE_COMPANY_EXPLAIN = re.compile(
    r"\b(tell\s+me\s+about|what\s+is|overview\s+of|explain|describe)\s+([a-zA-Z0-9\s]+?)(\s+(company|corporation|inc|technologies|telecom))?[.?!]?\s*$",
    re.IGNORECASE,
)

RE_RESEARCH = re.compile(
    r"\b(latest|current|today|breaking|recent|news|updates|happened\s+in|2026|market\s+price|compare)\b",
    re.IGNORECASE,
)

RE_CODING = re.compile(
    r"\b(code|python|kotlin|javascript|typescript|function|script|bug|syntax|sql|algorithm|regex|class|def|async|await)\b",
    re.IGNORECASE,
)

RE_DEVICE = re.compile(
    r"\b(flashlight|torch|open\s+(youtube|settings|camera|maps|browser)|battery|time\s+is\s+it|volume|wifi|bluetooth)\b",
    re.IGNORECASE,
)

RE_GITHUB = re.compile(
    r"\b(github|repo|repositories|commit|pull\s+request|pr|branch|clone|issue)\b",
    re.IGNORECASE,
)

RE_COMPLEX = re.compile(
    r"\b(trade-off(s)?|architecture|distributed\s+system|derive|proof|mathematical|in-depth\s+analysis)\b",
    re.IGNORECASE,
)

RE_PRONOUN_FOLLOWUP = re.compile(
    r"\b(it|its|they|their|this\s+company|the\s+company|his|her)\b",
    re.IGNORECASE,
)

KNOWN_ENTITIES = {
    "google": "Google",
    "alphabet": "Google",
    "spotify": "Spotify",
    "airtel": "Bharti Airtel",
    "bharti airtel": "Bharti Airtel",
    "reliance": "Reliance Industries",
    "reliance industries": "Reliance Industries",
    "apple": "Apple",
    "microsoft": "Microsoft",
    "amazon": "Amazon",
    "meta": "Meta",
    "facebook": "Meta",
    "tesla": "Tesla",
    "nvidia": "Nvidia",
    "netflix": "Netflix",
    "openai": "OpenAI",
    "united states": "United States",
    "us": "United States",
    "usa": "United States",
    "india": "India",
}


class FastClassificationResult:
    """Encapsulates the lightweight classification decision."""

    def __init__(
        self,
        intent: FastIntentType,
        entity: Optional[str] = None,
        attribute: Optional[str] = None,
        response_depth: FastResponseDepth = FastResponseDepth.SHORT,
        requires_research: bool = False,
        requires_tools: bool = False,
        requires_memory: bool = False,
        execution_path: ExecutionPathType = ExecutionPathType.GENERAL_CONVERSATION_PATH,
        priority: str = "STANDARD",
        fast_path_eligible: bool = False,
        confidence: float = 0.95,
        classification_ms: float = 0.0,
        resolved_query: Optional[str] = None,
    ):
        self.intent = intent
        self.entity = entity
        self.attribute = attribute
        self.response_depth = response_depth
        self.requires_research = requires_research
        self.requires_tools = requires_tools
        self.requires_memory = requires_memory
        self.execution_path = execution_path
        self.priority = priority
        self.fast_path_eligible = fast_path_eligible
        self.confidence = confidence
        self.classification_ms = classification_ms
        self.resolved_query = resolved_query

    def to_dict(self) -> Dict[str, Any]:
        return {
            "intent": self.intent.value,
            "entity": self.entity,
            "attribute": self.attribute,
            "response_depth": self.response_depth.value,
            "requires_research": self.requires_research,
            "requires_tools": self.requires_tools,
            "requires_memory": self.requires_memory,
            "execution_path": self.execution_path.value,
            "priority": self.priority,
            "fast_path_eligible": self.fast_path_eligible,
            "confidence": self.confidence,
            "classification_ms": self.classification_ms,
            "resolved_query": self.resolved_query,
        }


class FastIntentClassifier:
    """Ultra-fast Intent Classifier with zero heavy dependencies."""

    @classmethod
    def classify(
        cls,
        query: str,
        active_entity: Optional[str] = None,
        conversation_history: Optional[List[Dict[str, str]]] = None,
    ) -> FastClassificationResult:
        t0 = time.perf_counter()
        q = (query or "").strip()
        ql = q.lower()

        # 1. Greeting Check (< 0.1ms)
        if RE_GREETING.match(ql):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.GREETING,
                entity="ALONE",
                attribute="GREETING",
                response_depth=FastResponseDepth.SHORT,
                requires_research=False,
                requires_tools=False,
                requires_memory=False,
                execution_path=ExecutionPathType.DIRECT_FAST_PATH,
                priority="FAST",
                fast_path_eligible=True,
                confidence=0.99,
                classification_ms=round(elapsed, 2),
                resolved_query=q,
            )

        # 2. Extract Entity & Attribute
        detected_entity: Optional[str] = None
        for k, v in KNOWN_ENTITIES.items():
            if re.search(rf"\b{re.escape(k)}\b", ql):
                detected_entity = v
                break

        # Check follow-up pronoun if entity wasn't in the current turn
        is_followup = False
        resolved_q = q
        if not detected_entity and active_entity and RE_PRONOUN_FOLLOWUP.search(ql):
            detected_entity = active_entity
            is_followup = True
            resolved_q = RE_PRONOUN_FOLLOWUP.sub(active_entity, q)

        detected_attr: Optional[str] = None
        if RE_CEO.search(ql):
            detected_attr = "CEO"
        elif RE_FOUNDERS.search(ql):
            detected_attr = "FOUNDERS"
        elif RE_HEADQUARTERS.search(ql):
            detected_attr = "HEADQUARTERS"
        elif RE_PM.search(ql):
            detected_attr = "PRIME_MINISTER"

        # Determine Depth: exact name requested?
        depth = FastResponseDepth.SHORT
        if RE_JUST_NAME.search(ql) or (detected_attr in ("CEO", "FOUNDERS") and any(w in ql for w in ["name of", "who is", "who founded"])):
            depth = FastResponseDepth.EXACT

        # 3. Device Command Check
        if RE_DEVICE.search(ql) and not any(w in ql for w in ["what is", "how does", "tell me about", "who made"]):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.DEVICE_COMMAND,
                entity=detected_entity,
                attribute=detected_attr,
                response_depth=FastResponseDepth.TASK_EXECUTION,
                requires_research=False,
                requires_tools=True,
                requires_memory=False,
                execution_path=ExecutionPathType.DIRECT_FAST_PATH,
                priority="FAST",
                fast_path_eligible=True,
                confidence=0.95,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 4. GitHub Operation
        if RE_GITHUB.search(ql) and any(w in ql for w in ["my repo", "list", "sync", "pr", "pull request", "branch", "commit"]):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.GITHUB_OPERATION,
                entity=detected_entity or "GitHub",
                attribute="REPOSITORIES",
                response_depth=FastResponseDepth.TASK_EXECUTION,
                requires_research=False,
                requires_tools=True,
                requires_memory=True,
                execution_path=ExecutionPathType.AGENT_EXECUTION_PATH,
                priority="STANDARD",
                fast_path_eligible=False,
                confidence=0.95,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 5. Simple Factual Question (CEO, Founders, PM, Capital)
        if detected_attr and (detected_entity or is_followup):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.FOLLOW_UP if is_followup else FastIntentType.SIMPLE_FACTUAL,
                entity=detected_entity,
                attribute=detected_attr,
                response_depth=depth,
                requires_research=False,
                requires_tools=False,
                requires_memory=False,  # Crucial: NEVER contaminate exact corporate facts with past RAG memories!
                execution_path=ExecutionPathType.DIRECT_FAST_PATH,  # Will try cache first, then FAST_MISTRAL
                priority="FAST",
                fast_path_eligible=True,
                confidence=0.98,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 6. Coding Request
        if RE_CODING.search(ql) and any(w in ql for w in ["write", "create", "fix", "debug", "script", "code", "explain this", "how to"]):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.CODING,
                entity=detected_entity,
                attribute=None,
                response_depth=FastResponseDepth.COMPREHENSIVE,
                requires_research=False,
                requires_tools=False,
                requires_memory=False,
                execution_path=ExecutionPathType.CODING_PATH,
                priority="STANDARD",
                fast_path_eligible=False,
                confidence=0.94,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 7. Live Research Request (2026 news, breaking updates)
        if RE_RESEARCH.search(ql):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.RESEARCH,
                entity=detected_entity,
                attribute="LIVE_RESEARCH",
                response_depth=FastResponseDepth.STANDARD,
                requires_research=True,
                requires_tools=True,
                requires_memory=False,
                execution_path=ExecutionPathType.RESEARCH_PATH,
                priority="STANDARD",
                fast_path_eligible=False,
                confidence=0.92,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 8. Company Explanation ("Tell me about Airtel company", "What is Spotify")
        if detected_entity and any(w in ql for w in ["tell me about", "what is", "about", "overview", "explain", "who is"]):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.COMPANY_EXPLANATION,
                entity=detected_entity,
                attribute="OVERVIEW",
                response_depth=FastResponseDepth.STANDARD,
                requires_research=False,
                requires_tools=False,
                requires_memory=False,
                execution_path=ExecutionPathType.FAST_MISTRAL_PATH,
                priority="STANDARD",
                fast_path_eligible=False,
                confidence=0.96,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 9. Complex Reasoning
        if RE_COMPLEX.search(ql):
            elapsed = (time.perf_counter() - t0) * 1000.0
            return FastClassificationResult(
                intent=FastIntentType.COMPLEX_REASONING,
                entity=detected_entity,
                attribute=None,
                response_depth=FastResponseDepth.COMPREHENSIVE,
                requires_research=False,
                requires_tools=False,
                requires_memory=False,
                execution_path=ExecutionPathType.DEEP_REASONING_PATH,
                priority="DEEP",
                fast_path_eligible=False,
                confidence=0.90,
                classification_ms=round(elapsed, 2),
                resolved_query=resolved_q,
            )

        # 10. General Conversation fallback
        elapsed = (time.perf_counter() - t0) * 1000.0
        return FastClassificationResult(
            intent=FastIntentType.GENERAL_CONVERSATION,
            entity=detected_entity or active_entity,
            attribute=None,
            response_depth=FastResponseDepth.SHORT,
            requires_research=False,
            requires_tools=False,
            requires_memory=False,
            execution_path=ExecutionPathType.GENERAL_CONVERSATION_PATH,
            priority="STANDARD",
            fast_path_eligible=False,
            confidence=0.85,
            classification_ms=round(elapsed, 2),
            resolved_query=resolved_q,
        )
