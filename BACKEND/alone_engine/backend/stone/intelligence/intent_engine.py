"""Intent Engine and Follow-up Classification for Stone Research Core 1.1 (Sections 5 & 24)."""
from enum import Enum
from typing import Optional, List, Dict, Any
from pydantic import BaseModel, Field
import re


class FollowUpType(str, Enum):
    NEW_QUESTION = "new_question"
    CONTINUATION = "continuation"
    ELABORATION = "elaboration"
    CLARIFICATION = "clarification"
    COMPARISON = "comparison"
    CORRECTION = "correction"
    CHALLENGE = "challenge"
    MORE_DETAILS = "more_details"
    DEEP_DIVE = "deep_dive"
    SUMMARIZATION = "summarization"


class AnswerType(str, Enum):
    SHORT_ANSWER = "short_answer"
    NORMAL_ANSWER = "normal_answer"
    DETAILED_ANSWER = "detailed_answer"
    RESEARCH_REPORT = "research_report"
    COMPARISON = "comparison"
    TIMELINE = "timeline"
    LIST = "list"
    EXPLANATION = "explanation"
    SUMMARY = "summary"
    DEEP_DIVE = "deep_dive"


class FollowUpAnalysis(BaseModel):
    follow_up_type: FollowUpType = FollowUpType.NEW_QUESTION
    expected_answer_type: AnswerType = AnswerType.NORMAL_ANSWER
    target_entity: Optional[str] = None
    target_topic: Optional[str] = None
    disputed_claim: Optional[str] = None
    is_follow_up: bool = False
    confidence: float = 0.9


class IntentEngine:
    """Classifies user queries into granular follow-up types and answer formats."""

    CHALLENGE_PATTERNS = [
        r"\bare you sure\b",
        r"\bis that (?:really )?true\b",
        r"\bcan you verify that\b",
        r"\bdouble check\b",
        r"\bcheck your facts\b",
        r"\bhow do you know\b",
    ]

    CORRECTION_PATTERNS = [
        r"\bi think (?:that's|that is|you're) wrong\b",
        r"\bthat is incorrect\b",
        r"\bthat's not true\b",
        r"\bactually,?\s+(?:he|she|it|they|that)\b",
        r"\bno,?\s+(?:it's|it is|that's)\b",
    ]

    MORE_DETAILS_PATTERNS = [
        r"\btell me more\b",
        r"\bgive me more\b",
        r"\bmore details\b",
        r"\bexpand on that\b",
        r"\bwhat else\b",
        r"\bcontinue\b",
        r"\bkeep going\b",
    ]

    DEEP_DIVE_PATTERNS = [
        r"\bdeep dive\b",
        r"\bthorough (?:investigation|analysis)\b",
        r"\bcomprehensive report\b",
        r"\bexamine closely\b",
        r"\bgive me (?:all|more) information about (?:his|her|its) career\b",
    ]

    COMPARISON_PATTERNS = [
        r"\bcompare\b",
        r"\bvs\b",
        r"\bversus\b",
        r"\bdifference between\b",
        r"\bhow does .* compare\b",
        r"\bwhat about (?:microsoft|apple|meta|amazon)\b",
    ]

    ELABORATION_PATTERNS = [
        r"\bexplain that\b",
        r"\belaborate\b",
        r"\bwhy is that\b",
        r"\bhow does that work\b",
        r"\bwhat does that mean\b",
    ]

    @classmethod
    def classify_follow_up(
        cls,
        message: str,
        has_prior_context: bool = False,
        last_answer: Optional[str] = None
    ) -> FollowUpAnalysis:
        text = message.strip()
        text_lower = text.lower()

        # 1. Challenge ("Are you sure?")
        if any(re.search(pat, text_lower) for pat in cls.CHALLENGE_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.CHALLENGE,
                expected_answer_type=AnswerType.EXPLANATION,
                is_follow_up=True,
            )

        # 2. Correction ("I think that's wrong")
        if any(re.search(pat, text_lower) for pat in cls.CORRECTION_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.CORRECTION,
                expected_answer_type=AnswerType.DETAILED_ANSWER,
                is_follow_up=True,
            )

        # 3. More Details ("Tell me more")
        if any(re.search(pat, text_lower) for pat in cls.MORE_DETAILS_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.MORE_DETAILS,
                expected_answer_type=AnswerType.DETAILED_ANSWER,
                is_follow_up=True,
            )

        # 4. Deep Dive
        if any(re.search(pat, text_lower) for pat in cls.DEEP_DIVE_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.DEEP_DIVE,
                expected_answer_type=AnswerType.DEEP_DIVE,
                is_follow_up=True,
            )

        # 5. Comparison
        if any(re.search(pat, text_lower) for pat in cls.COMPARISON_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.COMPARISON,
                expected_answer_type=AnswerType.COMPARISON,
                is_follow_up=has_prior_context,
            )

        # 6. Elaboration
        if any(re.search(pat, text_lower) for pat in cls.ELABORATION_PATTERNS):
            return FollowUpAnalysis(
                follow_up_type=FollowUpType.ELABORATION,
                expected_answer_type=AnswerType.EXPLANATION,
                is_follow_up=True,
            )

        # 7. Continuation heuristics (starts with pronouns or "what about", "and")
        if has_prior_context:
            if re.search(r"^(what about|how about|and|what has (?:he|she|it|they)|where did (?:he|she|it)|tell me about (?:him|her|it))", text_lower):
                return FollowUpAnalysis(
                    follow_up_type=FollowUpType.CONTINUATION,
                    expected_answer_type=AnswerType.NORMAL_ANSWER,
                    is_follow_up=True,
                )
            if re.search(r"\b(he|him|his|she|her|it|its|they|their|those|that)\b", text_lower):
                return FollowUpAnalysis(
                    follow_up_type=FollowUpType.CONTINUATION,
                    expected_answer_type=AnswerType.NORMAL_ANSWER,
                    is_follow_up=True,
                )

        # 8. New Question
        expected_type = AnswerType.NORMAL_ANSWER
        if "compare" in text_lower or " vs " in text_lower:
            expected_type = AnswerType.COMPARISON
        elif "explain" in text_lower:
            expected_type = AnswerType.EXPLANATION
        elif "research report" in text_lower or "deep research" in text_lower:
            expected_type = AnswerType.RESEARCH_REPORT
        elif len(text.split()) <= 5:
            expected_type = AnswerType.SHORT_ANSWER

        return FollowUpAnalysis(
            follow_up_type=FollowUpType.NEW_QUESTION,
            expected_answer_type=expected_type,
            is_follow_up=False,
        )
