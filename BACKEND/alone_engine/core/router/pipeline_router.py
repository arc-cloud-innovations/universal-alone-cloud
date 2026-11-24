"""
ALONE — Core Pipeline Router.
Selects and dispatches requests across the three independent AI pipelines:
1. Pipeline A: Mistral AI (conversational intelligence, dialogue, reasoning, screen context)
2. Pipeline B: SparkX (multilingual nuances, mathematical logic, fast chat)
3. Pipeline C: ALONE Automation Agent (Antigravity-powered autonomous software engineering)
"""

from enum import Enum
import re
from typing import Any, Dict, List, Optional


class PipelineDestination(str, Enum):
    MISTRAL = "MISTRAL"
    SPARKX = "SPARKX"
    AUTOMATION = "AUTOMATION"
    LOCAL_OFFLINE = "LOCAL_OFFLINE"


class PipelineRoutingDecision:
    def __init__(
        self,
        destination: PipelineDestination,
        confidence: float,
        reason: str,
        target_project: Optional[str] = None,
        target_action: Optional[str] = None,
        is_development_task: bool = False,
        requires_approval: bool = False,
    ):
        self.destination = destination
        self.confidence = confidence
        self.reason = reason
        self.target_project = target_project
        self.target_action = target_action
        self.is_development_task = is_development_task
        self.requires_approval = requires_approval

    def to_dict(self) -> Dict[str, Any]:
        return {
            "destination": self.destination.value,
            "confidence": self.confidence,
            "reason": self.reason,
            "target_project": self.target_project,
            "target_action": self.target_action,
            "is_development_task": self.is_development_task,
            "requires_approval": self.requires_approval,
        }


class PipelineRouter:
    """Classifies user requests and determines the target execution pipeline."""

    # Concrete Software Development Execution Patterns (Routes to Automation Agent)
    DEVELOPMENT_EXEC_PATTERNS = [
        r"\b(fix|resolve|debug|patch)\s+(?:the\s+)?([a-zA-Z0-9_-]+\.(kt|java|py|js|ts|dart|swift|cpp|h|json|xml|gradle))",
        r"\b(fix|resolve)\s+(?:the\s+)?(bug|error|crash|exception|nullpointerexception|build\s+failure)\s+in\s+([a-zA-Z0-9_\s/-]+)",
        r"\b(run|execute)\s+(?:the\s+)?(project\s+)?(tests?|build|gradlew|pytest|unit\s+tests?)",
        r"\b(create|open|prepare)\s+(?:a\s+)?(pull\s+request|pr|git\s+branch|commit)\s+(?:for|on)?",
        r"\b(implement|code|develop|build|add)\s+(?:a\s+|the\s+)?(new\s+feature|endpoint|screen|service|component)\s+in\s+([a-zA-Z0-9_\s/-]+)",
        r"\b(refactor|clean\s+up|optimize\s+code)\s+(?:in|for)\s+([a-zA-Z0-9_\s/-]+)",
        r"\b(install|add|update)\s+dependency\s+([a-zA-Z0-9_.-]+)",
        r"\b(inspect|analyze)\s+(?:my\s+|the\s+)?(project|codebase|repository|repo)\s+architecture",
        r"\b(open\s+my\s+alone\s+android\s+project|open\s+alone\s+project)\b",
    ]

    # Conversational / Educational Code Discussion Patterns (Routes to Mistral or SparkX)
    CODE_DISCUSSION_PATTERNS = [
        r"\b(what\s+is|explain|how\s+does|teach\s+me|compare|difference\s+between)\b.*(coroutine|interface|class|closure|async|promise|algorithm|pattern)",
        r"\bhow\s+to\s+write\s+(?:a\s+)?(loop|function|query|regex)\b",
        r"\bshow\s+(?:me\s+)?(?:an\s+)?example\s+of\b",
    ]

    @classmethod
    def classify(
        cls,
        query: str,
        preferred_model: Optional[str] = "auto",
        active_project: Optional[str] = None,
        has_screen_context: bool = False,
    ) -> PipelineRoutingDecision:
        q = (query or "").strip()
        ql = q.lower()
        pref = (preferred_model or "auto").lower().strip()

        # 1. Explicit model provider requested by user
        if pref.startswith("spark"):
            return PipelineRoutingDecision(
                destination=PipelineDestination.SPARKX,
                confidence=1.0,
                reason=f"User explicitly selected SparkX model: {preferred_model}",
            )

        if (
            pref.startswith("ministral")
            or pref.startswith("codestral")
            or pref.startswith("pixtral")
            or pref.startswith("mistral")
        ):
            return PipelineRoutingDecision(
                destination=PipelineDestination.MISTRAL,
                confidence=1.0,
                reason=f"User explicitly selected Mistral model: {preferred_model}",
            )

        # 2. Check for Software Development Execution (ALONE Automation Agent)
        is_dev_exec = False
        target_action = None
        matched_reason = ""

        # Check if query matches concrete code execution
        for pat in cls.DEVELOPMENT_EXEC_PATTERNS:
            m = re.search(pat, ql)
            if m:
                is_dev_exec = True
                matched_reason = f"Matches software development execution pattern: '{m.group(0)}'"
                target_action = m.group(1) if m.groups() else "execute"
                break

        # Explicit automation keywords
        if any(
            phrase in ql
            for phrase in [
                "automation agent",
                "antigravity",
                "run project tests",
                "fix the error and run tests",
                "prepare a pull request",
                "build the project",
                "create branch",
            ]
        ):
            is_dev_exec = True
            matched_reason = "Explicit request for ALONE Automation Agent / Antigravity development runtime"

        if is_dev_exec:
            # Check if this requires approval (e.g., git push, delete, destructive commands)
            requires_approval = any(
                w in ql for w in ["delete", "drop", "purge", "push", "pull request", "pr", "deploy"]
            )
            return PipelineRoutingDecision(
                destination=PipelineDestination.AUTOMATION,
                confidence=0.98,
                reason=matched_reason,
                target_project=active_project or "ALONE",
                target_action=target_action,
                is_development_task=True,
                requires_approval=requires_approval,
            )

        # 3. Check for Conversational Code Discussion (Mistral / Codestral)
        for pat in cls.CODE_DISCUSSION_PATTERNS:
            if re.search(pat, ql):
                return PipelineRoutingDecision(
                    destination=PipelineDestination.MISTRAL,
                    confidence=0.95,
                    reason="Educational / conceptual code discussion routed to conversational Mistral AI",
                )

        # 4. Check for SparkX Strengths (Math, Multilingual non-ASCII scripts or translation)
        if any(w in ql for w in ["calculate", "math", "derivative", "integral", "chinese"]) or (
            any(w in ql for w in ["telugu", "hindi", "tamil", "translate"]) and any(ord(ch) > 127 for ch in q)
        ):
            return PipelineRoutingDecision(
                destination=PipelineDestination.SPARKX,
                confidence=0.90,
                reason="Multilingual / mathematical logic routed to SparkX pipeline",
            )

        # 5. Default: Mistral AI Pipeline (General Conversation & Assistant Dialogue)
        return PipelineRoutingDecision(
            destination=PipelineDestination.MISTRAL,
            confidence=0.92,
            reason="General AI assistant conversation routed to primary Mistral AI pipeline",
        )
