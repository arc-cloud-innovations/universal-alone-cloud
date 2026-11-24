"""Data models and schemas for ALONE Multi-Stage Neural Network Pipeline."""

from __future__ import annotations
from enum import Enum
from typing import Dict, Any, List, Optional
from pydantic import BaseModel, Field

class NeuralStage(str, Enum):
    INTENT_EMBEDDING = "INTENT_EMBEDDING"
    MEMORY_ATTENTION = "MEMORY_ATTENTION"
    REACT_REASONING = "REACT_REASONING"
    TOOL_SYNTHESIS = "TOOL_SYNTHESIS"
    VERIFICATION_DISCRIMINATOR = "VERIFICATION_DISCRIMINATOR"
    STREAMING = "STREAMING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"

class NeuralDomain(str, Enum):
    GENERAL_INTELLIGENCE = "GENERAL_INTELLIGENCE"
    GITHUB_CONTROL = "GITHUB_CONTROL"
    OS_AUTOMATION = "OS_AUTOMATION"
    DEEP_RESEARCH = "DEEP_RESEARCH"

class NeuralIntentResult(BaseModel):
    domain: NeuralDomain
    complexity_score: float = Field(default=0.5, ge=0.0, le=1.0)
    requires_tools: bool = False
    target_tool: Optional[str] = None
    embedding_dim: int = 128
    confidence: float = Field(default=0.95, ge=0.0, le=1.0)

class NeuralMemoryItem(BaseModel):
    category: str
    fact: str
    attention_weight: float = Field(default=0.9, ge=0.0, le=1.0)

class NeuralMemoryContext(BaseModel):
    user_id: str
    recalled_facts: List[NeuralMemoryItem] = []
    cross_attention_score: float = 0.96

class NeuralReActStep(BaseModel):
    step_number: int
    stage_name: str
    thought: str
    subgoal: str
    action_hypothesis: Optional[str] = None

class NeuralCriticResult(BaseModel):
    grounding_score: float = Field(default=0.98, ge=0.0, le=1.0)
    syntax_validity_score: float = Field(default=1.0, ge=0.0, le=1.0)
    safety_margin: float = Field(default=0.99, ge=0.0, le=1.0)
    overall_confidence: float = Field(default=0.98, ge=0.0, le=1.0)
    requires_reflection: bool = False
    reflection_notes: Optional[str] = None

class NeuralPipelineRequest(BaseModel):
    query: str
    user_id: Optional[str] = "default_user"
    active_mode: Optional[str] = "GENERAL"  # "GENERAL" or "GITHUB"
    model_id: Optional[str] = "stone-1.0"
    device_context: Optional[Dict[str, Any]] = None
    context: Optional[str] = None
    messages: Optional[List[Dict[str, Any]]] = None
    stream: bool = True

class NeuralPipelineEvent(BaseModel):
    event: str
    stage: NeuralStage
    confidence: float
    data: Dict[str, Any]
    timestamp: float

class NeuralPipelineResponse(BaseModel):
    query: str
    domain: NeuralDomain
    model: str
    thought_chain: str
    answer: str
    executed_tools: List[Dict[str, Any]] = []
    critic_metrics: NeuralCriticResult
    overall_confidence: float
    latency_ms: int
    stages_executed: List[str]

