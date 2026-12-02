"""STONE 1.0 Comprehensive End-to-End Research Pipeline Tests.
Validates Search, Decomposer, Extractor, Verifier, Conflict Detector, Citations, API, and Evaluation.
"""

import pytest
from fastapi.testclient import TestClient

from stone.search.search_provider import MockSearchProvider, SearchResult
from stone.search.query_understanding import QueryUnderstander, QueryIntent, TimeFrame
from stone.search.query_generation import QueryGenerator
from stone.search.search_planner import SearchPlanner
from stone.search.result_parser import ResultParser
from stone.search.result_ranker import ResultRanker

from stone.research.reader import WebDocument, WebReader
from stone.research.decomposer import QuestionDecomposer
from stone.research.extractor import EvidenceExtractor
from stone.research.gap_detector import GapDetector
from stone.research.synthesizer import ResponseSynthesizer
from stone.research.researcher import StoneResearcher

from stone.evidence.source import Source
from stone.evidence.passage import Passage
from stone.evidence.claim import Claim, ClaimStatus
from stone.evidence.evidence import Evidence
from stone.evidence.verifier import ClaimVerifier
from stone.evidence.conflict import ConflictDetector
from stone.evidence.citation import CitationManager

from stone.evaluation.search import SearchEvaluator
from stone.evaluation.factuality import FactualityEvaluator
from stone.evaluation.citations import CitationEvaluator
from stone.evaluation.hallucination import HallucinationEvaluator

from stone.api.app import app


def test_query_understanding():
    qu = QueryUnderstander()
    analysis = qu.analyze("Research the latest AI agent developments in 2026")
    assert analysis.intent == QueryIntent.RESEARCH
    assert analysis.timeframe in (TimeFrame.LATEST, TimeFrame.SPECIFIC)
    assert "2026" in str(analysis.timeframe_spec)
    assert "AI agent" in analysis.topic or "developments" in analysis.topic


def test_question_decomposition():
    qu = QueryUnderstander()
    dec = QuestionDecomposer()
    analysis = qu.analyze("Research the latest autonomous agent architectures")
    subq = dec.decompose(analysis)
    assert len(subq) >= 4
    assert any("principles" in q or "definition" in q for q in subq)
    assert any("developments" in q for q in subq)


def test_search_planning_and_ranking():
    planner = SearchPlanner()
    plan = planner.plan("AI agent benchmarks", mode="fast")
    assert plan.max_search_budget == 2
    assert len(plan.planned_queries) >= 1

    ranker = ResultRanker()
    mock_res = [
        SearchResult(title="AI Agent Benchmarks", url="https://arxiv.org/abs/2601.1234", snippet="Comprehensive evaluation leaderboard.", provider="mock"),
        SearchResult(title="Random Page", url="https://pinterest.com/pin/123", snippet="Visual pins.", provider="mock"),
    ]
    ranked = ranker.rank(mock_res, "AI agent benchmarks")
    assert ranked[0].domain == "arxiv.org"


def test_evidence_verification_and_conflict_detection():
    src1 = Source.create(url="https://sec.gov/meta-q1-2026", title="Meta Q1 2026 Earnings")
    pas1 = Passage.create(source_id=src1.id, text="Instagram generated $81.4 billion in annual advertising revenue.")

    claims = [
        Claim.create(statement="Instagram generated $81.4 billion in revenue", topic="Instagram"),
        Claim.create(statement="Instagram generated $32.5 billion in revenue", topic="Instagram"),
    ]

    verifier = ClaimVerifier()
    sources = {src1.id: src1}
    passages = {pas1.id: pas1}

    verified_claims, evidence = verifier.verify(claims, sources, passages)
    assert verified_claims[0].status == ClaimStatus.SUPPORTED
    assert len(evidence) >= 1

    # Conflict detection
    cd = ConflictDetector()
    conflicts = cd.detect(verified_claims)
    assert len(conflicts) >= 1
    assert conflicts[0].conflict_type == "numerical"


def test_citation_manager_no_fabrication():
    src = Source.create(url="https://example.com/verified-report", title="Official 2026 Report")
    pas = Passage.create(source_id=src.id, text="Verified factual passage text.")
    claim = Claim.create(statement="Verified factual statement.", topic="Test")
    ev = Evidence.create(claim_id=claim.id, source_id=src.id, passage_id=pas.id, quote="Verified factual passage text.")

    cm = CitationManager()
    citations, bib_md = cm.build_citations([claim], [ev], {src.id: src}, {pas.id: pas})

    assert len(citations) == 1
    assert citations[0].url == "https://example.com/verified-report"
    assert "[1]" in citations[0].marker
    assert "https://example.com/verified-report" in bib_md


def test_stone_researcher_end_to_end():
    mock_provider = MockSearchProvider({
        "instagram revenue": [
            {
                "title": "Instagram Financials 2026",
                "url": "https://sec.gov/instagram-2026",
                "snippet": "Instagram reported annual ad revenue reached $81.4 billion in fiscal year 2026.",
                "published_date": "2026-02-15",
            }
        ]
    })

    researcher = StoneResearcher(search_provider=mock_provider)
    res = researcher.fast_search("Instagram revenue")

    assert res["query"] == "Instagram revenue"
    assert "Direct Answer" in res["response"]
    assert "Key Findings" in res["response"]
    assert len(res["sources"]) >= 1
    assert res["metrics"]["claims_extracted"] >= 1


def test_evaluation_suite():
    fact_eval = FactualityEvaluator()
    claims = [
        Claim.create(statement="Supported claim", topic="T", status=ClaimStatus.SUPPORTED),
        Claim.create(statement="Uncertain claim", topic="T", status=ClaimStatus.UNCERTAIN),
    ]
    fact_res = fact_eval.evaluate_claims(claims, [])
    assert fact_res["supported_rate"] == 0.5
    assert fact_res["uncertain_rate"] == 0.5

    halluc_eval = HallucinationEvaluator()
    src = Source.create(url="https://example.com/test", title="Test")
    cit = CitationManager().build_citations(claims, [], {src.id: src}, {})[0]
    halluc_res = halluc_eval.evaluate(claims, cit, {src.id: src})
    assert halluc_res["fabricated_sources_count"] == 0


def test_fastapi_endpoints():
    client = TestClient(app)

    # Health check
    resp = client.get("/v1/health")
    assert resp.status_code == 200
    data = resp.json()
    assert data["system"] == "STONE 1.0"
    assert "No Mistral" in data["dependencies"]

    # Search endpoint
    search_resp = client.post("/v1/search", json={"query": "AI agents", "max_results": 2})
    assert search_resp.status_code == 200
    assert "results" in search_resp.json()

    # Generate without checkpoint should return 503 "Stone model checkpoint unavailable."
    gen_resp = client.post("/v1/generate", json={"prompt": "Hello"})
    assert gen_resp.status_code == 503
    assert "Stone model checkpoint unavailable." in gen_resp.json()["detail"]
