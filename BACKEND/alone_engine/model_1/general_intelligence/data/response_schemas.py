"""ALONE Model 1 — General Intelligence Response Schemas.
Standardized output contracts, capability routing types, and validation results.
"""

from enum import Enum
from typing import List, Optional, Dict, Any
from pydantic import BaseModel, Field
import time
import uuid


class CapabilityType(str, Enum):
    CONVERSATION = "CONVERSATION"
    REASONING = "REASONING"
    COMBINED = "COMBINED"


class ValidationResult(BaseModel):
    is_valid: bool = True
    mathematical_accuracy: Optional[bool] = None
    logical_consistency: bool = True
    completeness: bool = True
    warnings: List[str] = Field(default_factory=list)
    details: Dict[str, Any] = Field(default_factory=dict)


class ReasoningTrace(BaseModel):
    problem_type: Optional[str] = None
    premises: List[str] = Field(default_factory=list)
    calculations: List[Dict[str, Any]] = Field(default_factory=list)
    intermediate_steps: List[str] = Field(default_factory=list)
    conclusions: List[str] = Field(default_factory=list)
    confidence: float = 1.0


class Model1Response(BaseModel):
    response_id: str = Field(default_factory=lambda: f"resp_{uuid.uuid4().hex[:8]}")
    conversation_id: str
    model_id: str = "alone-model-1-foundation"
    model_version: str = "1.0.0-basic"
    capability: CapabilityType
    content: str
    reasoning_trace: Optional[ReasoningTrace] = None
    validation: ValidationResult = Field(default_factory=ValidationResult)
    status: str = "SUCCESS"
    latency_ms: float = 0.0
    timestamp: float = Field(default_factory=time.time)
    error: Optional[str] = None

