"""Evidence analysis and quality evaluation module for Stone Research Core 1.0."""
from backend.stone.evidence.source_evaluator import SourceEvaluator
from backend.stone.evidence.duplicate_detector import DuplicateDetector
from backend.stone.evidence.evidence_extractor import EvidenceExtractor
from backend.stone.evidence.contradiction_detector import ContradictionDetector
from backend.stone.evidence.evidence_store import EvidenceStore

__all__ = [
    "SourceEvaluator",
    "DuplicateDetector",
    "EvidenceExtractor",
    "ContradictionDetector",
    "EvidenceStore",
]
