"""STONE 1.0 Research Engine Orchestrator.
Coordinates the complete research lifecycle:
Understand -> Decompose -> Plan -> Search -> Read -> Extract -> Verify -> Conflict Detect -> Gap Detect -> Iterate -> Synthesize.
"""

from typing import Dict, Any, List, Optional
import time
import logging

from stone.search.search_provider import SearchProvider, MultiSearchProvider
from stone.research.reader import WebReader, WebDocument
from stone.research.planner import ResearchPlanner, ResearchPlan
from stone.research.extractor import EvidenceExtractor
from stone.evidence.source import Source
from stone.evidence.verifier import ClaimVerifier
from stone.evidence.conflict import ConflictDetector
from stone.research.gap_detector import GapDetector
from stone.research.iteration import ResearchState, IterationController
from stone.research.synthesizer import ResponseSynthesizer

logger = logging.getLogger(__name__)


class StoneResearcher:
    """Master research engine for Stone 1.0."""

    def __init__(
        self,
        search_provider: Optional[SearchProvider] = None,
        reader: Optional[WebReader] = None,
    ):
        self.search_provider = search_provider or MultiSearchProvider()
        self.reader = reader or WebReader()
        self.planner = ResearchPlanner()
        self.extractor = EvidenceExtractor()
        self.verifier = ClaimVerifier()
        self.conflict_detector = ConflictDetector()
        self.gap_detector = GapDetector()
        self.iteration_controller = IterationController()
        self.synthesizer = ResponseSynthesizer()

    def execute_research(self, query: str, mode: str = "deep") -> Dict[str, Any]:
        start_time = time.time()

        # Step 1 & 2 & 3: Understand, Decompose, Plan
        plan: ResearchPlan = self.planner.plan(query, mode=mode)

        # Initialize State
        state = ResearchState(
            question=query,
            subquestions=plan.subquestions,
            max_iterations=plan.target_iterations,
        )

        all_claims = []

        # Research Iteration Loop
        while self.iteration_controller.should_continue(state):
            state.current_iteration += 1

            # Determine queries for this iteration
            if state.current_iteration == 1:
                queries_to_run = [pq.query for pq in plan.search_plan.planned_queries[:2]] if plan.search_plan else [query]
            else:
                # Queries derived from knowledge gaps
                queries_to_run = [g.suggested_query for g in state.knowledge_gaps[:2]]

            # Execute searches
            for q_str in queries_to_run:
                norm_q = q_str.strip().lower()
                if norm_q in state.executed_queries:
                    continue
                state.executed_queries.add(norm_q)

                search_results = self.search_provider.search(q_str, max_results=3)

                for res in search_results[:2]:
                    source = Source.create(
                        url=res.url,
                        title=res.title,
                        publication_date=res.published_date,
                    )
                    state.add_source(source)

                    # Fetch and Read document
                    doc = self.reader.fetch(res.url)
                    if doc.text and not doc.error:
                        passages, claims = self.extractor.extract(doc, source, plan.analysis.topic)
                    else:
                        # Fallback to search snippet if web page is unreachable/blocked
                        snippet_doc = WebDocument(
                            url=res.url,
                            title=res.title,
                            text=f"{res.title}. {res.snippet}",
                            headings=[res.title],
                            publication_date=res.published_date,
                        )
                        passages, claims = self.extractor.extract(snippet_doc, source, plan.analysis.topic)

                    for p in passages:
                        state.add_passage(p)
                    all_claims.extend(claims)

            # Deduplicate claims by statement
            seen_statements = set()
            unique_claims = []
            for c in all_claims:
                norm_s = c.statement.lower()
                if norm_s not in seen_statements:
                    seen_statements.add(norm_s)
                    unique_claims.append(c)

            # Step 10 & 11: Verification & Conflict Detection
            verified_claims, evidence = self.verifier.verify(
                claims=unique_claims,
                sources=state.sources,
                passages=state.passages,
            )
            state.claims = verified_claims
            state.evidence = evidence
            state.conflicts = self.conflict_detector.detect(verified_claims)

            # Step 12: Knowledge Gap Detection
            state.knowledge_gaps = self.gap_detector.detect_gaps(
                plan=plan,
                claims=verified_claims,
                executed_queries=state.executed_queries,
            )

        state.is_complete = True

        # Step 13 & 14: Synthesize Response with Citations
        synthesized_text = self.synthesizer.synthesize(state)
        elapsed = round(time.time() - start_time, 2)

        return {
            "query": query,
            "mode": mode,
            "elapsed_seconds": elapsed,
            "response": synthesized_text,
            "metrics": {
                "iterations": state.current_iteration,
                "sources_retrieved": len(state.sources),
                "passages_analyzed": len(state.passages),
                "claims_extracted": len(state.claims),
                "claims_verified": sum(1 for c in state.claims if c.status.value == "SUPPORTED"),
                "conflicts_detected": len(state.conflicts),
                "knowledge_gaps_remaining": len(state.knowledge_gaps),
            },
            "sources": [
                {"id": s.id, "title": s.title, "url": s.url, "domain": s.domain, "reliability": s.reliability_score}
                for s in state.sources.values()
            ],
            "claims": [
                {"id": c.id, "statement": c.statement, "status": c.status.value, "confidence": c.confidence}
                for c in state.claims[:10]
            ],
        }

    def fast_search(self, query: str) -> Dict[str, Any]:
        return self.execute_research(query, mode="fast")

    def research(self, query: str) -> Dict[str, Any]:
        return self.execute_research(query, mode="deep")

    def deep_research(self, query: str) -> Dict[str, Any]:
        return self.execute_research(query, mode="exhaustive")
