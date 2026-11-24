"""ALONE ALONE Brain — Intent Classification System.

Provides structured categorization of user requests into extensible intent
categories, combining deterministic heuristics for ultra-low latency with
ModelRouter cognitive parsing for ambiguous, complex queries.
"""
import json
import logging
from dataclasses import dataclass, field
from enum import Enum
from typing import Any, Dict, List, Optional, Set, Tuple

from backend.ai.router.model_router import ModelRouter
from backend.ai.router.routing_policy import TaskType
from backend.ai.prompts import INTENT_CLASSIFICATION_PROMPT

logger = logging.getLogger("alone.ai.intent")


class IntentCategory(str, Enum):
    """Core intent categories for ALONE ALONE Brain."""
    CONVERSATION = "conversation"
    QUESTION = "question"
    DEVICE_CONTROL = "device_control"
    APPLICATION_CONTROL = "application_control"
    SCREEN_ACTION = "screen_action"
    COMMUNICATION = "communication"
    RESEARCH = "research"
    WEB_SEARCH = "web_search"
    CODING = "coding"
    WRITING = "writing"
    FILE_OPERATION = "file_operation"
    MEMORY = "memory"
    AUTOMATION = "automation"
    SYSTEM_INFORMATION = "system_information"
    UNKNOWN = "unknown"


@dataclass
class IntentAnalysis:
    """Structured result of intent classification."""
    category: IntentCategory
    goal: str
    confidence: float = 1.0
    requires_action: bool = False
    requires_tool: bool = False
    suggested_tools: List[str] = field(default_factory=list)
    parameters: Dict[str, Any] = field(default_factory=dict)
    raw_response: Optional[str] = None


class IntentDetector:
    """Classifies user natural language into structured intent representations."""

    _custom_categories: Set[str] = set()

    def __init__(self, router: Optional[ModelRouter] = None):
        self.router = router

    @classmethod
    def register_category(cls, category_name: str) -> None:
        """Allow registration of future custom intent categories."""
        cls._custom_categories.add(category_name.lower())

    def match_heuristic(self, user_input: str) -> Optional[IntentAnalysis]:
        """Fast heuristic matching for common voice and system directives."""
        clean = user_input.strip()
        lower = clean.lower()

        # Casual Conversation
        if lower in ("hey alone", "hello alone", "hi", "hello", "hey", "how are you", "who are you"):
            return IntentAnalysis(
                category=IntentCategory.CONVERSATION,
                goal="Casual greeting and conversation",
                confidence=0.98,
                requires_action=False,
                requires_tool=False,
            )

        # Application Control
        if lower.startswith("open ") or lower.startswith("launch "):
            app_raw = clean.split(" ", 1)[1].strip()
            # Special case: multi-step "open youtube and search..."
            if " and search" in app_raw.lower():
                idx = app_raw.lower().find(" and search")
                app_target = app_raw[:idx].strip()
                after_search = app_raw[idx + len(" and search"):].strip()
                if after_search.lower().startswith("for "):
                    query = after_search[4:].strip()
                else:
                    query = after_search.strip()

                return IntentAnalysis(
                    category=IntentCategory.APPLICATION_CONTROL,
                    goal=f"Open {app_target} and search for {query}",
                    confidence=0.95,
                    requires_action=True,
                    requires_tool=True,
                    suggested_tools=["open_application", "search_application"],
                    parameters={"application": app_target, "query": query},
                )
            return IntentAnalysis(
                category=IntentCategory.APPLICATION_CONTROL,
                goal=f"Open application {app_raw}",
                confidence=0.99,
                requires_action=True,
                requires_tool=True,
                suggested_tools=["open_application"],
                parameters={"application": app_raw},
            )

        # Device Control
        normalized = lower.replace("wi-fi", "wifi")
        if any(kw in normalized for kw in ("turn on wifi", "turn off wifi", "turn on bluetooth", "turn off bluetooth", "turn on flashlight", "turn off flashlight")):
            toggle = "on" if "turn on" in normalized else "off"
            device_feature = "wifi" if "wifi" in normalized else ("bluetooth" if "bluetooth" in normalized else "flashlight")
            return IntentAnalysis(
                category=IntentCategory.DEVICE_CONTROL,
                goal=f"Toggle {device_feature} {toggle}",
                confidence=0.99,
                requires_action=True,
                requires_tool=True,
                suggested_tools=[f"set_{device_feature}"],
                parameters={"feature": device_feature, "state": toggle},
            )

        # Screen Action
        if lower.startswith("click ") or lower.startswith("tap ") or lower.startswith("scroll "):
            action_type = "click" if lower.startswith("click") or lower.startswith("tap") else "scroll"
            target = clean.split(" ", 1)[1].strip()
            return IntentAnalysis(
                category=IntentCategory.SCREEN_ACTION,
                goal=f"Perform {action_type} on screen element {target}",
                confidence=0.95,
                requires_action=True,
                requires_tool=True,
                suggested_tools=["click_element" if action_type == "click" else "scroll_screen"],
                parameters={"target": target, "action": action_type},
            )

        # Coding
        if "write python code" in lower or "write code" in lower or "debug python" in lower:
            topic = clean.replace("write python code for", "").replace("write code for", "").strip()
            return IntentAnalysis(
                category=IntentCategory.CODING,
                goal=f"Write code for {topic}",
                confidence=0.96,
                requires_action=False,
                requires_tool=False,
                parameters={"language": "python", "task": topic},
            )

        # Memory
        if lower.startswith("remember ") or "remember this" in lower or "what did i ask you before" in lower:
            return IntentAnalysis(
                category=IntentCategory.MEMORY,
                goal="Store or recall memory item",
                confidence=0.92,
                requires_action=True,
                requires_tool=True,
                suggested_tools=["store_memory" if "remember" in lower else "recall_memory"],
                parameters={"content": clean},
            )

        # Research & Web Search
        if lower.startswith("search for ") or lower.startswith("search "):
            query = clean.replace("search for", "").replace("search", "").strip()
            return IntentAnalysis(
                category=IntentCategory.WEB_SEARCH,
                goal=f"Search for {query}",
                confidence=0.94,
                requires_action=True,
                requires_tool=True,
                suggested_tools=["search_web"],
                parameters={"query": query},
            )
        if "find information about" in lower or "research" in lower:
            topic = clean.replace("find information about", "").replace("research", "").strip()
            return IntentAnalysis(
                category=IntentCategory.RESEARCH,
                goal=f"Research {topic}",
                confidence=0.92,
                requires_action=False,
                requires_tool=False,
                parameters={"topic": topic},
            )

        # System Information
        if any(kw in lower for kw in ("battery", "what is the battery", "time", "what time is it", "storage space", "ram usage")):
            return IntentAnalysis(
                category=IntentCategory.SYSTEM_INFORMATION,
                goal="Query device system information",
                confidence=0.95,
                requires_action=True,
                requires_tool=True,
                suggested_tools=["get_system_info"],
                parameters={"query": clean},
            )

        # Factual Question
        if lower.startswith("what's ") or lower.startswith("what is ") or lower.startswith("how does ") or lower.startswith("why is "):
            return IntentAnalysis(
                category=IntentCategory.QUESTION,
                goal=f"Explain or answer: {clean}",
                confidence=0.90,
                requires_action=False,
                requires_tool=False,
                parameters={"question": clean},
            )

        return None

    async def detect(
        self,
        user_input: str,
        conversation_context: str = "",
        device_context: str = "",
    ) -> IntentAnalysis:
        """Detect intent with heuristic shortcut or model fallback."""
        heuristic = self.match_heuristic(user_input)
        if heuristic and heuristic.confidence >= 0.90:
            return heuristic

        # If router is available, engage cognitive classification
        if self.router:
            try:
                prompt = INTENT_CLASSIFICATION_PROMPT.format(
                    user_input=user_input,
                    conversation_context=conversation_context or "None",
                    device_context=device_context or "None",
                )
                response = await self.router.generate(
                    prompt=prompt,
                    task_type=TaskType.CHAT,
                    temperature=0.1,
                )
                data = json.loads(response.content)
                cat_str = data.get("intent", "unknown").lower()
                try:
                    category = IntentCategory(cat_str)
                except ValueError:
                    category = IntentCategory.UNKNOWN

                return IntentAnalysis(
                    category=category,
                    goal=data.get("goal", user_input),
                    confidence=float(data.get("confidence", 0.8)),
                    requires_action=bool(data.get("requires_action", False)),
                    requires_tool=bool(data.get("requires_tool", False)),
                    suggested_tools=data.get("suggested_tools", []),
                    parameters=data.get("parameters", {}),
                    raw_response=response.content,
                )
            except Exception as e:
                logger.warning("Cognitive intent classification fallback: %s", e)

        # Default fallback
        return heuristic or IntentAnalysis(
            category=IntentCategory.UNKNOWN,
            goal=user_input,
            confidence=0.5,
            requires_action=False,
            requires_tool=False,
        )
