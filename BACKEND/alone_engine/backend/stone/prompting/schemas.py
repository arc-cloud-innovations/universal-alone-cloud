"""
Stone Prompting & Knowledge Intelligence - Schemas and Models
=============================================================
Defines the canonical StonePrompt model and supporting enums for intent,
knowledge requirements, freshness, depth, and response specification (Sections 3, 6, 9-13, 17-19, 22).
"""

from enum import Enum
from typing import List, Dict, Any, Optional
from datetime import datetime, timezone
from pydantic import BaseModel, Field
import uuid


class StoneIntent(str, Enum):
    CHAT = "CHAT"
    QUESTION = "QUESTION"
    FOLLOW_UP = "FOLLOW_UP"
    EXPLANATION = "EXPLANATION"
    SUMMARY = "SUMMARY"
    DEEP_RESEARCH = "DEEP_RESEARCH"
    FACT_CHECK = "FACT_CHECK"
    COMPARISON = "COMPARISON"
    ANALYSIS = "ANALYSIS"
    BRAINSTORM = "BRAINSTORM"
    CODING = "CODING"
    DEBUGGING = "DEBUGGING"
    CODE_REVIEW = "CODE_REVIEW"
    WRITING = "WRITING"
    REWRITING = "REWRITING"
    TRANSLATION = "TRANSLATION"
    PLANNING = "PLANNING"
    CALCULATION = "CALCULATION"
    SEARCH = "SEARCH"
    CURRENT_INFORMATION = "CURRENT_INFORMATION"
    MEMORY_SAVE = "MEMORY_SAVE"
    MEMORY_RECALL = "MEMORY_RECALL"
    MEMORY_FORGET = "MEMORY_FORGET"
    VISION = "VISION"
    SCREEN_UNDERSTANDING = "SCREEN_UNDERSTANDING"
    TOOL_EXECUTION = "TOOL_EXECUTION"
    AGENT_TASK = "AGENT_TASK"
    VOICE_COMMAND = "VOICE_COMMAND"
    CREATIVE = "CREATIVE"
    UNKNOWN = "UNKNOWN"


class KnowledgeRequirement(str, Enum):
    KNOWN = "KNOWN"
    MEMORY_REQUIRED = "MEMORY_REQUIRED"
    CURRENT_KNOWLEDGE_REQUIRED = "CURRENT_KNOWLEDGE_REQUIRED"
    WEB_SEARCH_REQUIRED = "WEB_SEARCH_REQUIRED"
    DEEP_RESEARCH_REQUIRED = "DEEP_RESEARCH_REQUIRED"
    USER_DATA_REQUIRED = "USER_DATA_REQUIRED"
    SCREEN_DATA_REQUIRED = "SCREEN_DATA_REQUIRED"
    TOOL_DATA_REQUIRED = "TOOL_DATA_REQUIRED"
    CALCULATION_REQUIRED = "CALCULATION_REQUIRED"
    UNKNOWN = "UNKNOWN"


class KnowledgeDepth(str, Enum):
    MINIMAL = "MINIMAL"
    NORMAL = "NORMAL"
    DETAILED = "DETAILED"
    DEEP = "DEEP"
    EXPERT = "EXPERT"
    RESEARCH = "RESEARCH"


class FreshnessRequirement(str, Enum):
    ANY = "ANY"
    STABLE = "STABLE"
    RECENT = "RECENT"
    CURRENT = "CURRENT"
    REAL_TIME = "REAL_TIME"
    HISTORICAL = "HISTORICAL"


class SourceRequirement(str, Enum):
    GENERAL_WEB = "GENERAL_WEB"
    OFFICIAL_SOURCE = "OFFICIAL_SOURCE"
    ACADEMIC = "ACADEMIC"
    DOCUMENTATION = "DOCUMENTATION"
    NEWS = "NEWS"
    GOVERNMENT = "GOVERNMENT"
    COMPANY_SOURCE = "COMPANY_SOURCE"
    USER_FILES = "USER_FILES"
    DATABASE = "DATABASE"
    SCREEN = "SCREEN"
    MEMORY = "MEMORY"


class KnowledgeConfidence(str, Enum):
    FACT = "FACT"
    INFERENCE = "INFERENCE"
    ESTIMATE = "ESTIMATE"
    OPINION = "OPINION"
    UNCERTAIN = "UNCERTAIN"
    CONFLICTING = "CONFLICTING"


class ReasoningStrategy(str, Enum):
    DIRECT = "DIRECT"
    CONTEXTUAL = "CONTEXTUAL"
    MULTI_STEP = "MULTI_STEP"
    RESEARCH = "RESEARCH"
    COMPARATIVE = "COMPARATIVE"
    ANALYTICAL = "ANALYTICAL"
    CODING = "CODING"
    DEBUGGING = "DEBUGGING"
    PLANNING = "PLANNING"
    VISION = "VISION"
    AGENT = "AGENT"
    MEMORY = "MEMORY"
    VERIFICATION = "VERIFICATION"


class KnowledgeItem(BaseModel):
    """Retrieved atomic knowledge item with epistemic confidence and source (Section 13)."""
    content: str
    source: Optional[str] = None
    source_type: str = SourceRequirement.GENERAL_WEB.value
    relevance: float = 1.0
    confidence: float = 0.95
    epistemic_type: str = KnowledgeConfidence.FACT.value
    freshness: str = FreshnessRequirement.STABLE.value
    timestamp: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


class ProjectContext(BaseModel):
    """Contextual metadata for project-aware prompting (Section 22)."""
    project_id: str = "default_project"
    name: str = "ALONE"
    description: Optional[str] = "Autonomous AI Assistant"
    technology_stack: List[str] = Field(default_factory=lambda: ["Android", "Kotlin", "Python", "FastAPI"])
    architecture: Optional[str] = "Stone Intelligence Core"
    active_files: List[str] = Field(default_factory=list)
    active_tasks: List[str] = Field(default_factory=list)
    decisions: List[str] = Field(default_factory=list)
    constraints: Dict[str, Any] = Field(default_factory=dict)


class ResponseSpecification(BaseModel):
    """Detailed output and style contract for the generated response (Section 19)."""
    language: str = "English"
    tone: str = "direct"
    verbosity: str = "normal"
    format: str = "text"
    structure: str = "concise"
    include_examples: bool = False
    include_sources: bool = False
    include_citations: bool = False
    include_code: bool = False
    include_steps: bool = False
    include_summary: bool = False
    technical_level: str = "general"
    audience: str = "user"


class StonePrompt(BaseModel):
    """
    Canonical Internal Prompt Model (Section 3).
    Encapsulates the complete understanding, context, knowledge, and execution plan.
    """
    prompt_id: str = Field(default_factory=lambda: f"prompt_{uuid.uuid4().hex[:10]}")
    user_id: str = "default_user"
    conversation_id: str = "default_conv"

    raw_input: str
    normalized_input: str = ""

    intent: str = StoneIntent.QUESTION.value
    intent_confidence: float = 0.9

    task_type: str = "informational"

    entities: List[str] = Field(default_factory=list)
    topics: List[str] = Field(default_factory=list)

    context: Dict[str, Any] = Field(default_factory=dict)
    memory_context: List[Dict[str, Any]] = Field(default_factory=list)
    project_context: Optional[ProjectContext] = None

    knowledge_requirements: List[str] = Field(default_factory=list)
    knowledge_depth: str = KnowledgeDepth.NORMAL.value
    information_freshness: str = FreshnessRequirement.STABLE.value

    required_sources: List[str] = Field(default_factory=list)
    retrieved_knowledge: List[KnowledgeItem] = Field(default_factory=list)

    constraints: Dict[str, Any] = Field(default_factory=dict)
    output_preferences: Dict[str, Any] = Field(default_factory=dict)
    response_spec: ResponseSpecification = Field(default_factory=ResponseSpecification)

    reasoning_strategy: str = ReasoningStrategy.DIRECT.value

    tool_requirements: List[str] = Field(default_factory=list)

    research_required: bool = False
    vision_required: bool = False
    memory_required: bool = False
    agent_required: bool = False

    ambiguity: Dict[str, Any] = Field(default_factory=lambda: {"is_ambiguous": False, "targets": []})

    safety_level: str = "safe"
    prompt_injection_detected: bool = False

    generated_prompt: str = ""
    prompt_version: str = "stone-prompt-v1.0"
    created_at: datetime = Field(default_factory=lambda: datetime.now(timezone.utc))


# API Schemas (Section 42)
class PromptAnalyzeRequest(BaseModel):
    user_id: str = "default_user"
    conversation_id: str = "default_conv"
    input: str
    context: Optional[Dict[str, Any]] = None
    project_context: Optional[Dict[str, Any]] = None
    screen_context: Optional[Dict[str, Any]] = None


class PromptAnalyzeResponse(BaseModel):
    prompt_id: str
    raw_input: str
    normalized_input: str
    intent: str
    intent_confidence: float
    topics: List[str]
    entities: List[str]
    knowledge_depth: str
    freshness: str
    knowledge_required: bool
    context_required: bool
    research_required: bool
    vision_required: bool
    agent_required: bool
    memory_required: bool
    reasoning_strategy: str
    response_spec: ResponseSpecification
    ambiguity: Dict[str, Any]


class PromptBuildRequest(BaseModel):
    prompt_id: Optional[str] = None
    user_id: str = "default_user"
    conversation_id: str = "default_conv"
    input: str
    context: Optional[Dict[str, Any]] = None
    knowledge_items: Optional[List[Dict[str, Any]]] = None
    constraints: Optional[Dict[str, Any]] = None


class PromptBuildResponse(BaseModel):
    prompt_id: str
    generated_prompt: str
    sections: Dict[str, str]
    prompt_version: str
    token_estimate: int


class PromptValidateRequest(BaseModel):
    prompt_id: Optional[str] = None
    user_request: str
    generated_response: str
    context: Optional[Dict[str, Any]] = None
    knowledge_items: Optional[List[Dict[str, Any]]] = None


class PromptValidateResponse(BaseModel):
    valid: bool
    score: float
    relevance: float
    correctness: float
    repetition_detected: bool
    overlap_ratio: float
    safety_violations: List[str]
    recommendation: str
