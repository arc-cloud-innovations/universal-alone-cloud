"""Synthesis and answer generation module for Stone Research Core 1.0."""
from backend.stone.synthesis.citation_manager import CitationManager
from backend.stone.synthesis.uncertainty_manager import UncertaintyManager
from backend.stone.synthesis.research_synthesizer import ResearchSynthesizer
from backend.stone.synthesis.answer_generator import AnswerGenerator

__all__ = [
    "CitationManager",
    "UncertaintyManager",
    "ResearchSynthesizer",
    "AnswerGenerator",
]
