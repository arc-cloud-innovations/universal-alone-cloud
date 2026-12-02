"""ALONE AI — Neural Chain Data Models & Schema Contracts.

Defines Pydantic models for Neural Chains, Node Graphs, Execution Trees,
and Telemetry Payloads bound strictly to authenticated User UIDs.
"""

from __future__ import annotations
import uuid
from datetime import datetime, timezone
from enum import Enum
from typing import Any, Dict, List, Optional
from pydantic import BaseModel, Field


class NeuralChainStatus(str, Enum):
    INITIALIZING = "INITIALIZING"
    PERCEIVING = "PERCEIVING"
    REASONING = "REASONING"
    PLANNING = "PLANNING"
    EXECUTING = "EXECUTING"
    WAITING_APPROVAL = "WAITING_APPROVAL"
    VERIFYING = "VERIFYING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"
    HALTED = "HALTED"


class NeuralNodeType(str, Enum):
    PERCEPTION = "PERCEPTION"
    MEMORY_RECALL = "MEMORY_RECALL"
    INTENT_DECOMPOSITION = "INTENT_DECOMPOSITION"
    STRATEGY_SELECTION = "STRATEGY_SELECTION"
    REASONING_CHAIN = "REASONING_CHAIN"
    ACTION_EXECUTION = "ACTION_EXECUTION"
    DEVICE_NEXUS = "DEVICE_NEXUS"
    CLOUD_TASK = "CLOUD_TASK"
    OUTPUT_SYNTHESIS = "OUTPUT_SYNTHESIS"
    VERIFICATION = "VERIFICATION"


class NeuralNodeStatus(str, Enum):
    PENDING = "PENDING"
    RUNNING = "RUNNING"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"
    SKIPPED = "SKIPPED"


class NeuralNodeCreate(BaseModel):
    chain_id: str
    user_id: str
    node_type: NeuralNodeType
    title: str
    thought_chain: Optional[str] = None
    parent_node_id: Optional[str] = None
    input_payload: Dict[str, Any] = Field(default_factory=dict)
    action_plan: Dict[str, Any] = Field(default_factory=dict)


class NeuralNodeRecord(BaseModel):
    id: str
    chain_id: str
    user_id: str
    node_index: int
    parent_node_id: Optional[str] = None
    node_type: NeuralNodeType
    title: str
    thought_chain: Optional[str] = None
    input_payload: Dict[str, Any] = Field(default_factory=dict)
    action_plan: Dict[str, Any] = Field(default_factory=dict)
    execution_result: Dict[str, Any] = Field(default_factory=dict)
    status: NeuralNodeStatus = NeuralNodeStatus.PENDING
    confidence: float = 1.0
    latency_ms: int = 0
    error_message: Optional[str] = None
    created_at: Optional[datetime] = None
    updated_at: Optional[datetime] = None


class NeuralChainCreate(BaseModel):
    user_id: str
    title: str
    goal: str
    root_prompt: Optional[str] = None
    session_id: Optional[str] = None
    model_id: str = "stone-neural-1"
    context_state: Dict[str, Any] = Field(default_factory=dict)


class NeuralChainRecord(BaseModel):
    id: str
    user_id: str
    session_id: Optional[str] = None
    title: str
    goal: str
    root_prompt: Optional[str] = None
    model_id: str = "stone-neural-1"
    status: NeuralChainStatus = NeuralChainStatus.INITIALIZING
    current_step: int = 0
    total_steps: int = 0
    progress_percent: int = 0
    confidence_score: float = 1.0
    context_state: Dict[str, Any] = Field(default_factory=dict)
    result_summary: Dict[str, Any] = Field(default_factory=dict)
    error_message: Optional[str] = None
    metrics: Dict[str, Any] = Field(default_factory=dict)
    created_at: Optional[datetime] = None
    updated_at: Optional[datetime] = None
    completed_at: Optional[datetime] = None


class NeuralChainTree(BaseModel):
    chain: NeuralChainRecord
    nodes: List[NeuralNodeRecord] = Field(default_factory=list)


class NeuralExecuteRequest(BaseModel):
    goal: str = Field(..., description="The objective or request for the neural chain to solve")
    root_prompt: Optional[str] = Field(None, description="Raw original prompt or voice input")
    session_id: Optional[str] = Field(None, description="Associated conversation or chat session ID")
    model_id: str = Field("stone-neural-1", description="Reasoning model / neural backbone ID")
    context: Dict[str, Any] = Field(default_factory=dict, description="Active environment and device context")
    deep_reasoning: bool = Field(True, description="Whether to invoke multi-step recursive reasoning")
    enable_cloud_actions: bool = Field(True, description="Whether actions can dispatch to GitHub/cloud tasks")
    enable_memory_recall: bool = Field(True, description="Whether to query user memories by UID")


class NeuralStreamEvent(BaseModel):
    event: str  # chain_started, thought, node_started, node_completed, chain_completed, error
    data: Dict[str, Any]
