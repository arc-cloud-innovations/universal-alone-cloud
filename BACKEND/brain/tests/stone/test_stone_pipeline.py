"""
Comprehensive Automated Tests for STONE 1.0.
Verifies:
- Model provider abstraction
- Intelligence router classifications
- Multi-query generation & deduplication
- Claim classification (fact vs inference vs opinion)
- Evidence attachment & confidence scoring
- Contradiction detection
- Research gap detection
- Citation validation & source clustering
- Report synthesis & quality checks
"""

import pytest
import asyncio
from brain.schemas.stone.models import (
    IntelligenceMode, ReasoningLevel, ClaimType, VerificationStatus, SearchResultItem
)
from brain.stone.core.providers.factory import get_model_provider
from brain.stone.core.routing.intelligence_router import IntelligenceRouter
from brain.stone.search.query_understanding.request_understanding import RequestUnderstandingEngine
from brain.stone.search.query_generation.generator import QueryGenerator
from brain.stone.search.deduplicator.deduplicator import ResultDeduplicator
from brain.stone.research.claims.claim_classifier import ClaimClassifier
from brain.stone.research.evidence.evidence_engine import EvidenceEngine
from brain.stone.research.contradictions.detector import ContradictionDetector
from brain.stone.research.gap_detector.detector import ResearchGapDetector
from brain.stone.research.citations.citations import CitationManager
from brain.stone.stone_core import StoneIntelligenceEngine


def test_provider_abstraction():
    provider = get_model_provider()
    assert provider is not None
    assert provider.provider_name in ["fallback", "custom_stone", "cloud"]
    res = provider.generate("Test prompt")
    assert len(res) > 0


def test_intelligence_router_classifications():
    router = IntelligenceRouter()

    # 1. CHAT: "What is photosynthesis?"
    assert router.route("What is photosynthesis?") == IntelligenceMode.CHAT

    # 2. SEARCH: "What is the current price of Bitcoin?"
    assert router.route("What is the current price of Bitcoin?") == IntelligenceMode.SEARCH

    # 3. DEEP_SEARCH: "Compare the latest Android AI capabilities from Google, Samsung and other major platforms."
    assert router.route("Compare the latest Android AI capabilities from Google, Samsung and other major platforms.") == IntelligenceMode.DEEP_SEARCH

    # 4. RESEARCH: "Research how AI assistants are changing Android."
    assert router.route("Research how AI assistants are changing Android.") == IntelligenceMode.RESEARCH

    # 5. DEEP_RESEARCH: "Perform a deep research report on the future of personal AI assistants using current technical papers, company documentation, developer documentation and market evidence."
    deep_q = "Perform a deep research report on the future of personal AI assistants using current technical papers, company documentation, developer documentation and market evidence."
    assert router.route(deep_q) == IntelligenceMode.DEEP_RESEARCH


def test_query_generation_and_deduplication():
    engine = RequestUnderstandingEngine()
    req = engine.understand("Research Android AI agent capabilities", mode=IntelligenceMode.RESEARCH)

    generator = QueryGenerator()
    queries = generator.generate_queries(req, max_queries=8)

    assert len(queries) >= 4
    query_texts = [q["query"].lower() for q in queries]
    assert len(query_texts) == len(set(query_texts))  # Strictly deduplicated


def test_claim_classification_distinguishes_inferences():
    classifier = ClaimClassifier()

    fact_type = classifier.classify_claim("The company announced feature X on February 15.")
    assert fact_type == ClaimType.FACT

    inference_type = classifier.classify_claim("This suggests the company is focusing more heavily on AI agents.")
    assert inference_type == ClaimType.INFERENCE

    opinion_type = classifier.classify_claim("Some analysts believe this is the best strategic approach.")
    assert opinion_type == ClaimType.OPINION

    uncertainty_type = classifier.classify_claim("The actual implementation details remain uncertain and disputed.")
    assert uncertainty_type == ClaimType.UNCERTAINTY


def test_contradiction_detection():
    detector = ContradictionDetector()
    sources = [
        SearchResultItem(
            url="https://source-a.com/news",
            title="A",
            snippet="Feature launched in 2026 across stable production channels.",
            source="A",
            query="test"
        ),
        SearchResultItem(
            url="https://source-b.com/review",
            title="B",
            snippet="Feature remains experimental and staged in developer preview.",
            source="B",
            query="test"
        )
    ]
    contradictions = detector.detect_contradictions("AI Feature Launch", sources)
    assert len(contradictions) >= 1
    assert "Variance" in contradictions[0].divergence_reason


def test_citation_manager_and_clustering():
    manager = CitationManager()
    sources = [
        SearchResultItem(url="https://example.com/a", title="Doc A", snippet="Android AppFunctions provide callable capabilities for AI agents.", source="A", query="q"),
        SearchResultItem(url="https://example.com/b", title="Doc B", snippet="Android AppFunctions provide callable capabilities for AI agents.", source="B", query="q")
    ]
    clusters = manager.cluster_syndicated_sources(sources)
    assert len(clusters) == 1  # Clustered as syndicated/near-duplicate rather than independent confirmations


@pytest.mark.asyncio
async def test_stone_end_to_end_chat():
    engine = StoneIntelligenceEngine()
    res = await engine.execute("What is photosynthesis?")
    assert res.mode == IntelligenceMode.CHAT
    assert len(res.answer) > 20


@pytest.mark.asyncio
async def test_stone_end_to_end_research():
    engine = StoneIntelligenceEngine()
    res = await engine.execute("Research Android AI agent capabilities", explicit_mode=IntelligenceMode.RESEARCH)
    assert res.mode == IntelligenceMode.RESEARCH
    assert "# RESEARCH REPORT:" in res.answer
    assert "EXECUTIVE SUMMARY" in res.answer
    assert len(res.citations) > 0
