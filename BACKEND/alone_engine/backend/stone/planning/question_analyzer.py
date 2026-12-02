"""Question Analyzer for Stone Research Core 1.0 (Section 7).

Evaluates user questions for research intent, freshness requirements,
entities, depth, and conversational reference resolution.
"""
from typing import Optional, List, Dict, Any
import re
from backend.stone.schemas.question import QuestionAnalysis
from backend.stone.core.llm_provider import LLMProvider, MockLLMProvider
from backend.stone.core.research_context import PriorResearchContext


class QuestionAnalyzer:
    """Analyzes question intent, entity resolution, and temporal freshness needs."""

    CURRENT_TRIGGERS = [
        r"\b(current|currently|latest|today|now|recent|recently|this year|2026)\b",
        r"\bwho is the (?:current )?ceo\b",
        r"\bwhat happened today\b",
        r"\bstock price\b",
        r"\bmarket price\b"
    ]

    STATIC_TRIGGERS = [
        r"\bwho founded\b",
        r"\bwhat is photosynthesis\b",
        r"\bhistory of\b",
        r"\bwhen was .+ born\b",
        r"\bwho wrote\b"
    ]

    RESEARCH_INTENTS = [
        r"\b(research|deep dive|investigate|thorough analysis|comprehensive study)\b"
    ]

    PRONOUNS = [r"\bhe\b", r"\bhim\b", r"\bhis\b", r"\bshe\b", r"\bher\b", r"\bit\b", r"\bits\b", r"\bthat\b", r"\bthis\b"]

    def __init__(self, llm_provider: Optional[LLMProvider] = None):
        self.llm = llm_provider or MockLLMProvider()

    async def analyze(
        self,
        message: str,
        prior_context: Optional[PriorResearchContext] = None,
        requested_depth: Optional[str] = None
    ) -> QuestionAnalysis:
        text = message.strip()
        text_lower = text.lower()

        # 1. Resolve anaphora / pronouns using prior context
        resolved_text = text
        if prior_context and prior_context.last_topic:
            for p in self.PRONOUNS:
                if re.search(p, text_lower):
                    resolved_text = re.sub(p, prior_context.last_topic, text, count=1, flags=re.IGNORECASE)
                    break

        # 2. Detect freshness and intent
        is_comparison = any(re.search(pat, text_lower) for pat in [r"\bcompare\b", r"\bvs\b", r"\bversus\b", r"\bdifference between\b"])
        is_current = any(re.search(pat, text_lower) for pat in self.CURRENT_TRIGGERS)
        is_static = any(re.search(pat, text_lower) for pat in self.STATIC_TRIGGERS)

        if is_current:
            freshness = "current"
            requires_web = True
        elif is_static and not is_comparison:
            freshness = "static"
            requires_web = False
        else:
            # Questions with entities or specific current companies typically require search
            requires_web = bool(re.search(r"\b(google|microsoft|apple|nvidia|amazon|tesla|ai|openai|android|ios)\b", text_lower)) or is_comparison
            freshness = "recent" if requires_web else "static"

        # 3. Detect Depth
        if requested_depth in ["quick", "standard", "deep"]:
            depth = requested_depth
        elif any(re.search(pat, text_lower) for pat in self.RESEARCH_INTENTS) or "deep research" in text_lower:
            depth = "deep"
        elif len(text.split()) <= 6 and not requires_web:
            depth = "quick"
        else:
            depth = "standard"

        # 4. Extract entities and topic
        entities: List[str] = []
        known_companies = ["Google", "Microsoft", "Apple", "Nvidia", "Amazon", "Tesla", "Android", "iOS"]
        for c in known_companies:
            if re.search(rf"\b{c}\b", text, re.IGNORECASE):
                entities.append(c)

        if not entities and prior_context and prior_context.last_entities:
            entities = list(prior_context.last_entities)

        # Topic
        if "ceo" in text_lower and entities:
            topic = f"{entities[0]} CEO"
        elif entities:
            topic = " vs ".join(entities[:2]) if is_comparison and len(entities) >= 2 else entities[0]
        elif prior_context and prior_context.last_topic:
            topic = prior_context.last_topic
        else:
            topic = text[:40]

        # 5. Language detection (English, Telugu support as per Section 59)
        language = "te" if any('\u0c00' <= ch <= '\u0c7f' for ch in text) else "en"

        if is_comparison:
            intent = "comparison"
        elif depth == "deep":
            intent = "deep_research"
        elif is_current:
            intent = "current_information"
        else:
            intent = "general_knowledge"

        return QuestionAnalysis(
            intent=intent,
            topic=topic,
            requires_web=requires_web,
            freshness=freshness,
            depth=depth,
            language=language,
            entities=entities,
            normalized_question=resolved_text,
        )
