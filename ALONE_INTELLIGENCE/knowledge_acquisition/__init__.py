"""
ALONE Autonomous Knowledge Acquisition Intelligence (AKAI) Package.
"""

from .autonomous_research_agent import AutonomousResearchAgent
from .continuous_learning import ContinuousLearningLogger
from .knowledge_acquisition_engine import KnowledgeAcquisitionEngine
from .knowledge_gap_detector import KnowledgeGapDetector
from .knowledge_memory import GeneralKnowledgeStore
from .knowledge_structuring import KnowledgeStructuringEngine
from .models import (
    FactClaim,
    KnowledgeCategory,
    KnowledgeEntity,
    KnowledgeGapAnalysis,
    KnowledgeState,
    SourceCitation,
    SourceReliabilityTier,
    VerificationStatus,
)
from .source_intelligence import SourceIntelligence
from .truth_verification_engine import TruthVerificationEngine

__all__ = [
    "AutonomousResearchAgent",
    "ContinuousLearningLogger",
    "FactClaim",
    "GeneralKnowledgeStore",
    "KnowledgeAcquisitionEngine",
    "KnowledgeCategory",
    "KnowledgeEntity",
    "KnowledgeGapAnalysis",
    "KnowledgeGapDetector",
    "KnowledgeState",
    "KnowledgeStructuringEngine",
    "SourceCitation",
    "SourceIntelligence",
    "SourceReliabilityTier",
    "TruthVerificationEngine",
    "VerificationStatus",
]
