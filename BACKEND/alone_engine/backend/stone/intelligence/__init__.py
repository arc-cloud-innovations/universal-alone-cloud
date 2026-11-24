"""Stone Research Core 1.1 - Research Intelligence Layer.
Provides conversational context understanding, entity/topic tracking,
query reformulation, claim graph management, and adaptive research controls.
"""

from .intent_engine import FollowUpType, AnswerType, FollowUpAnalysis, IntentEngine
from .entity_tracker import EntityNode, EntityResolutionResult, EntityTracker
from .topic_tracker import TopicState, TopicTracker
from .query_reformulator import QueryReformulator
from .source_diversity import SourceDiversityAnalyzer
from .claim_graph import ClaimGraph, ClaimNode11, GraphEdge
from .evidence_reasoner import EvidenceReasoner
from .research_gap_analyzer import AdaptiveGapAnalyzer
from .stopping_controller import StoppingController
from .research_quality import ResearchQualityEngine
from .context_engine import ContextEngine, StoneContext

__all__ = [
    "FollowUpType",
    "AnswerType",
    "FollowUpAnalysis",
    "IntentEngine",
    "EntityNode",
    "EntityResolutionResult",
    "EntityTracker",
    "TopicState",
    "TopicTracker",
    "QueryReformulator",
    "SourceDiversityAnalyzer",
    "ClaimGraph",
    "ClaimNode11",
    "GraphEdge",
    "EvidenceReasoner",
    "AdaptiveGapAnalyzer",
    "StoppingController",
    "ResearchQualityEngine",
    "ContextEngine",
    "StoneContext",
]
