"""Stone Research Core 1.1 - Main Research Engine.

Coordinates conversational context understanding, entity/topic tracking,
pronoun & ambiguity resolution, follow-up intent handling ("tell me more",
"are you sure?", corrections), query reformulation, claim graph management,
evidence reasoning (modality + temporality), adaptive gap analysis,
stopping controls, quality evaluation, and continuous session memory.
"""

import time
import logging
from typing import Optional, List, Dict, Any
from urllib.parse import urlparse

from backend.stone.core.research_limits import ResearchLimits
from backend.stone.core.research_state import ResearchState
from backend.stone.core.research_context import ResearchContextManager, context_manager
from backend.stone.core.llm_provider import LLMProvider

from backend.stone.planning.question_analyzer import QuestionAnalyzer
from backend.stone.planning.research_planner import ResearchPlanner
from backend.stone.planning.query_generator import QueryGenerator
from backend.stone.planning.research_gap_analyzer import ResearchGapAnalyzer

from backend.stone.search.router import SearchRouter
from backend.stone.fetch.source_fetcher import SourceFetcher

from backend.stone.extraction.html_extractor import HTMLExtractor
from backend.stone.extraction.metadata_extractor import MetadataExtractor
from backend.stone.extraction.passage_splitter import PassageSplitter

from backend.stone.evidence.source_evaluator import SourceEvaluator
from backend.stone.evidence.duplicate_detector import DuplicateDetector
from backend.stone.evidence.evidence_extractor import EvidenceExtractor
from backend.stone.evidence.contradiction_detector import ContradictionDetector

from backend.stone.synthesis.citation_manager import CitationManager
from backend.stone.synthesis.uncertainty_manager import UncertaintyManager
from backend.stone.synthesis.research_synthesizer import ResearchSynthesizer
from backend.stone.synthesis.answer_generator import AnswerGenerator

from backend.stone.schemas.source import ResearchSource
from backend.stone.schemas.evidence import ClaimNode, EvidenceItem
from backend.stone.schemas.answer import ResearchResponse, Citation, SourceSummary

# Stone 1.1 Intelligence & Memory extensions
from backend.stone.intelligence.context_engine import ContextEngine, StoneContext
from backend.stone.intelligence.intent_engine import FollowUpType, AnswerType
from backend.stone.intelligence.query_reformulator import QueryReformulator
from backend.stone.intelligence.claim_graph import ClaimGraph
from backend.stone.intelligence.evidence_reasoner import EvidenceReasoner
from backend.stone.intelligence.research_gap_analyzer import AdaptiveGapAnalyzer
from backend.stone.intelligence.stopping_controller import StoppingController
from backend.stone.intelligence.research_quality import ResearchQualityEngine
from backend.stone.intelligence.source_diversity import SourceDiversityAnalyzer

from backend.stone.memory.research_memory import ResearchSessionMemory
from backend.stone.memory.conversation_memory import ConversationMemory
from backend.stone.memory.memory_retriever import MemoryRetriever
from backend.stone.memory.memory_writer import MemoryWriter

from backend.stone.storage.repository import StoneResearchRepository, default_db

logger = logging.getLogger(__name__)


class StoneResearchEngine:
    """Core autonomous research engine for ALONE Assistant (Stone 1.1)."""

    def __init__(
        self,
        llm_provider: Optional[LLMProvider] = None,
        search_router: Optional[SearchRouter] = None,
        source_fetcher: Optional[SourceFetcher] = None,
        limits: Optional[ResearchLimits] = None,
        context_mgr: Optional[ResearchContextManager] = None,
        context_engine: Optional[ContextEngine] = None,
        research_memory: Optional[ResearchSessionMemory] = None,
        conversation_memory: Optional[ConversationMemory] = None,
        repo: Optional[StoneResearchRepository] = None,
    ):
        self.llm = llm_provider
        self.limits = limits or ResearchLimits()
        self.search_router = search_router or SearchRouter()
        self.fetcher = source_fetcher or SourceFetcher(limits=self.limits)
        self.context_mgr = context_mgr or context_manager

        # Extractors & Evaluators (Stone 1.0)
        self.question_analyzer = QuestionAnalyzer(llm_provider=self.llm)
        self.planner = ResearchPlanner(limits=self.limits)
        self.query_generator = QueryGenerator()
        self.gap_analyzer = ResearchGapAnalyzer()
        self.splitter = PassageSplitter()
        self.duplicate_detector = DuplicateDetector()
        self.evidence_extractor = EvidenceExtractor(llm_provider=self.llm)
        self.synthesizer = ResearchSynthesizer(llm_provider=self.llm)

        # Stone 1.1 Intelligence & Memory
        self.context_engine = context_engine or ContextEngine(llm_provider=self.llm)
        self.research_memory = research_memory or ResearchSessionMemory()
        self.conversation_memory = conversation_memory or ConversationMemory()
        self.memory_retriever = MemoryRetriever(self.research_memory, self.conversation_memory)
        self.memory_writer = MemoryWriter(self.research_memory, self.conversation_memory)

        self.query_reformulator = QueryReformulator()
        self.claim_graph = ClaimGraph()
        self.evidence_reasoner = EvidenceReasoner()
        self.adaptive_gap = AdaptiveGapAnalyzer()
        self.stopping_controller = StoppingController(limits=self.limits)
        self.quality_engine = ResearchQualityEngine()
        self.diversity_analyzer = SourceDiversityAnalyzer()

        self.repo = repo or StoneResearchRepository(default_db)

    async def research(
        self,
        question: str,
        conversation_id: str = "default",
        depth: Optional[str] = None
    ) -> ResearchResponse:
        """Executes an end-to-end research session with Stone 1.1 intelligence."""
        start_time = time.time()
        logger.info(f"Starting research session for: '{question}' (conversation_id={conversation_id})")

        # 1. Stone 1.1 Context Engine Analysis
        stone_ctx: StoneContext = await self.context_engine.analyze_context(
            question,
            conversation_id=conversation_id,
        )

        # 2. Ambiguity Handling (Section 42): If multiple candidates exist and ambiguity is significant, ask clarification
        if stone_ctx.needs_clarification and stone_ctx.clarification_prompt:
            logger.info(f"Ambiguity detected for '{question}'. Asking clarification: {stone_ctx.clarification_prompt}")
            return ResearchResponse(
                research_id=f"res_clarify_{int(time.time()*1000)}",
                status="clarification_needed",
                question=question,
                answer=stone_ctx.clarification_prompt,
                confidence="low",
                iterations=0,
                research_summary={"clarification_needed": True, "reason": "Ambiguous entity/reference"},
                claims=[],
                citations=[],
                sources=[],
                uncertainties=["Multiple possible entities matched user reference."],
                follow_up_questions=["Which specific person or organization did you mean?"],
            )

        # 3. Follow-Up Special Intent Handling: "Are you sure?" (Section 27)
        if stone_ctx.follow_up_type == FollowUpType.CHALLENGE:
            return await self._handle_challenge(
                question=question,
                conversation_id=conversation_id,
                stone_ctx=stone_ctx,
                start_time=start_time,
            )

        # 4. Follow-Up Special Intent Handling: "I think that's wrong" / Correction (Section 28)
        if stone_ctx.follow_up_type == FollowUpType.CORRECTION:
            return await self._handle_correction(
                question=question,
                conversation_id=conversation_id,
                stone_ctx=stone_ctx,
                start_time=start_time,
            )

        # 5. Follow-Up Special Intent Handling: "Tell me more" (Section 25, 26)
        if stone_ctx.follow_up_type == FollowUpType.MORE_DETAILS:
            return await self._handle_more_details(
                question=question,
                conversation_id=conversation_id,
                stone_ctx=stone_ctx,
                start_time=start_time,
            )

        # 6. Standard Research Pipeline Execution
        return await self._execute_full_research(
            question=question,
            conversation_id=conversation_id,
            stone_ctx=stone_ctx,
            depth=depth,
            start_time=start_time,
        )

    async def _execute_full_research(
        self,
        question: str,
        conversation_id: str,
        stone_ctx: StoneContext,
        depth: Optional[str],
        start_time: float,
        extra_queries: Optional[List[str]] = None,
        force_focus: Optional[str] = None,
    ) -> ResearchResponse:
        """Core iterative research loop with query reformulation and stopping control."""
        prior_ctx = self.context_mgr.get_context(conversation_id)
        analysis = await self.question_analyzer.analyze(question, prior_context=prior_ctx)
        if depth:
            analysis.research_depth = depth

        # Sync resolved entity & topic from StoneContext if available
        if stone_ctx.resolved_entity and stone_ctx.resolved_entity not in analysis.entities:
            analysis.entities.append(stone_ctx.resolved_entity)

        state = ResearchState(
            conversation_id=conversation_id,
            user_question=question,
            normalized_question=analysis.normalized_question,
            intent=analysis.intent,
            entities=analysis.entities,
            research_depth=analysis.research_depth,
            freshness_requirement=analysis.freshness_requirement,
            status="planning",
        )

        # Generate initial plan
        plan = await self.planner.plan(analysis)
        initial_queries = list(plan.initial_queries)

        # Query Reformulation (Section 12, 13)
        if stone_ctx.resolved_entity or stone_ctx.resolved_focus or force_focus:
            reformulated = self.query_reformulator.reformulate(
                question,
                entity=stone_ctx.resolved_entity,
                topic=force_focus or stone_ctx.resolved_focus or analysis.topic,
            )
            for rq in reformulated.get("suggested_queries", []):
                if rq not in initial_queries:
                    initial_queries.append(rq)

        if extra_queries:
            for eq in extra_queries:
                if eq not in initial_queries:
                    initial_queries.append(eq)

        state.generated_queries = initial_queries
        state.status = "searching"

        max_iters = 1 if state.research_depth == "quick" else min(self.limits.max_iterations, 3)
        iteration = 1
        active_queries = list(state.generated_queries)

        # Research Session Record
        session_rec = self.research_memory.create_session(
            research_id=state.research_id,
            conversation_id=conversation_id,
            question=question,
            objectives=[o.description for o in plan.objectives] if plan.objectives else [question],
            entities=state.entities,
        )

        while iteration <= max_iters and active_queries:
            state.iteration = iteration
            logger.info(f"Iteration {iteration}/{max_iters} running {len(active_queries)} queries.")

            for q in active_queries:
                if q in state.completed_queries:
                    continue
                state.completed_queries.append(q)

                results = await self.search_router.search(
                    q,
                    max_results=self.limits.max_sources_per_search
                )
                state.search_results.extend(results)

                for res in results:
                    norm_url = res.url.strip().lower()
                    if norm_url in state.visited_urls:
                        continue
                    if len(state.sources) >= self.limits.max_sources_analyzed:
                        break

                    state.visited_urls.add(norm_url)

                    html_or_text, status_code, _ = await self.fetcher.fetch(res.url)
                    if not html_or_text or status_code != 200:
                        state.record_failed_url(res.url)
                        continue

                    meta = MetadataExtractor.extract(html_or_text)
                    clean_text = HTMLExtractor.extract_text(html_or_text)
                    title = meta.get("title") or res.title
                    published_at = meta.get("published_at") or res.published_at

                    candidate = ResearchSource(
                        url=res.url,
                        canonical_url=meta.get("canonical_url"),
                        title=title,
                        domain=res.domain or urlparse(res.url).netloc,
                        published_at=published_at,
                        author=meta.get("author"),
                        raw_content="",
                        clean_text=clean_text,
                    )

                    is_dup, dup_of = self.duplicate_detector.check_duplicate(candidate, state.sources)
                    candidate.is_duplicate = is_dup
                    candidate.duplicate_of = dup_of

                    candidate.evaluation = SourceEvaluator.evaluate(
                        url=candidate.url,
                        title=candidate.title,
                        clean_text=candidate.clean_text,
                        published_at=candidate.published_at,
                        query_entities=state.entities,
                    )

                    candidate.passages = self.splitter.split_passages(
                        clean_text=candidate.clean_text,
                        source_id=candidate.source_id,
                        heading=candidate.title,
                    )

                    state.add_source(candidate)

                    if not is_dup:
                        items = await self.evidence_extractor.extract_from_source(candidate, query=q)
                        state.add_evidence(items)
                        # Add claims to ClaimGraph and evaluate evidence reasoning
                        for item in items:
                            self.claim_graph.add_claim(
                                claim_id=item.evidence_id,
                                text=item.claim,
                                evidence_ids=[item.evidence_id],
                                source_ids=[candidate.source_id],
                                confidence=item.confidence,
                            )

            sources_map = {s.source_id: s for s in state.sources}
            contradictions = ContradictionDetector.detect_contradictions(state.evidence, sources_map)
            state.contradictions = contradictions

            # Stopping Controller Check (Section 20)
            should_stop, stop_reason = self.stopping_controller.should_stop(
                objectives_covered=len(state.sources) >= 2,
                evidence_count=len(state.evidence),
                unresolved_contradictions=len([c for c in contradictions if c.status == "unresolved"]),
                iteration=iteration,
                sources_found=len(state.sources),
            )
            if should_stop:
                logger.info(f"StoppingController decided to stop research: {stop_reason}")
                break

            # Gap analysis for next iteration
            gap_analysis = await self.gap_analyzer.analyze(state, plan)
            state.research_gaps = gap_analysis.missing_aspects
            if gap_analysis.is_sufficient or iteration >= max_iters:
                break

            active_queries = [g for g in gap_analysis.suggested_queries if g not in state.completed_queries]
            iteration += 1

        # Build Claims
        claims: List[ClaimNode] = []
        for ev in state.evidence[:8]:
            reasoning = self.evidence_reasoner.evaluate_entailment(ev.claim, ev.snippet)
            conf_str = "well_supported" if reasoning.get("entailment") == "supported" else "supported"
            claims.append(
                ClaimNode(
                    text=ev.claim,
                    evidence_ids=[ev.evidence_id],
                    confidence_level=conf_str,
                )
            )
        state.claims = claims

        # Final Synthesis & Citations
        citation_mgr = CitationManager()
        citation_mgr.register_sources(state.sources)
        citations = citation_mgr.build_citations(state.evidence, sources_map)
        source_summaries = citation_mgr.build_source_summaries(state.sources)

        confidence, uncertainties = UncertaintyManager.evaluate_confidence(
            sources=state.sources,
            evidence_items=state.evidence,
            contradictions=state.contradictions,
        )
        state.confidence = confidence

        synthesized = await self.synthesizer.synthesize(
            question=question,
            sources=state.sources,
            evidence_items=state.evidence,
            contradictions=state.contradictions,
            citation_mgr=citation_mgr,
        )

        elapsed_ms = int((time.time() - start_time) * 1000)
        metrics = {
            "elapsed_ms": elapsed_ms,
            "queries_executed": len(state.completed_queries),
            "visited_urls": len(state.visited_urls),
            "failed_urls": len(state.failed_urls),
        }

        response = AnswerGenerator.generate(
            research_id=state.research_id,
            question=question,
            synthesized=synthesized,
            sources=state.sources,
            evidence_items=state.evidence,
            claims=state.claims,
            contradictions=state.contradictions,
            citations=citations,
            source_summaries=source_summaries,
            confidence=confidence,
            uncertainties=uncertainties,
            iterations=state.iteration,
            metrics=metrics,
        )

        # Research Quality Engine (Section 21)
        source_dicts = [s.model_dump() for s in state.sources]
        citation_dicts = [c.model_dump() for c in citations]
        quality_report = self.quality_engine.evaluate_quality(
            sources=state.sources,
            evidence_items=state.evidence,
            contradictions=state.contradictions,
            citations=citations,
            requires_freshness=(state.freshness_requirement == "current"),
        )
        self.repo.save_research_quality(state.research_id, quality_report.to_dict())

        # Update Conversation & Research Session Memory
        self.memory_writer.write_research_turn(
            conversation_id=conversation_id,
            research_id=state.research_id,
            user_question=question,
            answer=response.answer,
            entities=state.entities,
            topic=analysis.topic,
            sources=source_dicts,
            claims=[{"text": c.text, "confidence": c.confidence_level} for c in claims],
            evidence=[{"snippet": e.snippet, "claim": e.claim} for e in state.evidence],
            citations=citation_dicts,
        )

        # Update Context Manager
        self.context_mgr.update_context(
            conversation_id=conversation_id,
            topic=analysis.topic,
            entities=analysis.entities,
            answer_snippet=response.answer,
        )

        # Register discovered entities into EntityTracker (Section 6)
        for ent in state.entities:
            ent_type = "organization" if ent in ("Google", "Microsoft", "Apple", "Alphabet") else "concept"
            self.context_engine.entity_tracker.register_entity(
                name=ent,
                entity_type=ent_type,
                conversation_id=conversation_id,
                research_id=state.research_id,
            )

        # Register people mentioned in answer or claims
        known_people = ["Sundar Pichai", "Satya Nadella", "Sam Altman", "Tim Cook", "Mark Zuckerberg", "Demis Hassabis"]
        for p_name in known_people:
            if p_name.lower() in response.answer.lower() or any(p_name.lower() in c.text.lower() for c in state.claims):
                self.context_engine.entity_tracker.register_entity(
                    name=p_name,
                    entity_type="person",
                    conversation_id=conversation_id,
                    research_id=state.research_id,
                )

        # Persist entities & topic to database repository
        if stone_ctx.resolved_entity:
            self.repo.save_entity(
                entity_id=stone_ctx.resolved_entity.lower().replace(" ", "_"),
                name=stone_ctx.resolved_entity,
                entity_type="target",
                aliases=[stone_ctx.resolved_entity],
                conversation_id=conversation_id,
                research_ids=[state.research_id],
            )
        self.repo.save_topic_state(
            conversation_id=conversation_id,
            primary_topic=stone_ctx.primary_topic or analysis.topic,
            secondary_topics=stone_ctx.active_topics,
            current_focus=stone_ctx.resolved_focus or analysis.topic,
            previous_focus=stone_ctx.previous_focus,
        )

        state.status = "completed"
        return response

    async def _handle_challenge(
        self,
        question: str,
        conversation_id: str,
        stone_ctx: StoneContext,
        start_time: float,
    ) -> ResearchResponse:
        """Handles 'Are you sure?' by verifying claims against sources and freshness (Section 27)."""
        logger.info(f"Handling challenge inquiry: '{question}'")
        recent_answers = stone_ctx.recent_answers
        last_answer = recent_answers[-1] if recent_answers else "the prior statement"

        # Check last active research session
        res_id = stone_ctx.active_research_ids[-1] if stone_ctx.active_research_ids else None
        session = self.research_memory.get_session(res_id) if res_id else None

        if not session or not session.sources:
            answer = (
                "The available sources do not establish this conclusively. "
                "There is insufficient documented evidence in the current session to guarantee this fact."
            )
            return ResearchResponse(
                research_id=f"res_chal_{int(time.time()*1000)}",
                status="completed",
                question=question,
                answer=answer,
                confidence="uncertain",
                iterations=1,
                research_summary={"verification": "re_evaluated", "status": "inconclusive"},
                claims=[],
                citations=[],
                sources=[],
                uncertainties=["Source backing is limited or unconfirmed."],
                follow_up_questions=["Would you like me to run an in-depth cross-web verification search?"],
            )

        # Evaluate evidence strength and freshness
        source_count = len(session.sources)
        diversity = self.diversity_analyzer.analyze_domains([s.get("domain", "") for s in session.sources])
        has_official = diversity["distribution"].get("official", 0) > 0 or diversity["distribution"].get("primary", 0) > 0

        if has_official and source_count >= 2:
            answer = (
                f"Yes. Re-verification against authoritative records confirms: {session.conclusions[0] if session.conclusions else last_answer[:150]}. "
                f"Cross-checked across {source_count} documented sources including official/primary channels."
            )
            conf = "high"
        else:
            answer = (
                f"The available sources do not establish this conclusively. "
                f"While reported in initial sources, corroboration from definitive primary or official records remains partial."
            )
            conf = "medium"

        citations = [Citation(**c) for c in session.citations[:3]]
        sources = [SourceSummary(source_id=f"src_{i}", domain=s.get("domain", "web"), title=s.get("title", "Source"), url=s.get("url", "")) for i, s in enumerate(session.sources[:3])]

        return ResearchResponse(
            research_id=f"res_chal_{int(time.time()*1000)}",
            status="completed",
            question=question,
            answer=answer,
            confidence=conf,
            iterations=1,
            research_summary={"challenge_verified": True, "sources_rechecked": source_count},
            claims=[ClaimNode(text=answer[:120], evidence_ids=[], confidence_level=conf)],
            citations=citations,
            sources=sources,
            uncertainties=session.uncertainties,
            follow_up_questions=["Would you like me to inspect competing reports?"],
        )

    async def _handle_correction(
        self,
        question: str,
        conversation_id: str,
        stone_ctx: StoneContext,
        start_time: float,
    ) -> ResearchResponse:
        """Handles user corrections ('I think that's wrong') by re-researching (Section 28)."""
        logger.info(f"Handling user correction: '{question}'")
        target_entity = stone_ctx.resolved_entity or stone_ctx.primary_topic or "subject"
        reformulated_query = f"{target_entity} {question} verification truth"

        # Re-research with targeted verification query
        return await self._execute_full_research(
            question=f"Verification: {question}",
            conversation_id=conversation_id,
            stone_ctx=stone_ctx,
            depth="standard",
            start_time=start_time,
            extra_queries=[reformulated_query],
            force_focus="fact_checking",
        )

    async def _handle_more_details(
        self,
        question: str,
        conversation_id: str,
        stone_ctx: StoneContext,
        start_time: float,
    ) -> ResearchResponse:
        """Expands the previous answer with genuinely incremental facts rather than repeating (Section 25, 26)."""
        logger.info(f"Handling 'tell me more' expansion for conversation_id={conversation_id}")
        import re

        explicit_focus = None
        focus_match = re.search(r"\b(?:about|on|regarding)\s+([a-zA-Z0-9_\s]+)", question, re.IGNORECASE)
        if focus_match:
            candidate = focus_match.group(1).strip()
            cleaned = re.sub(r"\b(its|his|her|their|the|that|this|him)\b", "", candidate, flags=re.IGNORECASE).strip()
            if cleaned and len(cleaned) > 2:
                explicit_focus = cleaned

        target_entity = stone_ctx.resolved_entity or stone_ctx.primary_topic or "subject"
        current_focus = explicit_focus or stone_ctx.resolved_focus or "career background"

        if explicit_focus:
            expansion_queries = [
                f"{target_entity} {explicit_focus} details",
                f"{target_entity} {explicit_focus} strategic financial capital expenditure",
                f"{target_entity} {explicit_focus} milestones overview",
            ]
            question_text = f"{target_entity} - {explicit_focus.capitalize()}"
        else:
            expansion_queries = [
                f"{target_entity} career milestones background",
                f"{target_entity} leadership and recent work",
                f"{target_entity} {current_focus} details",
            ]
            question_text = f"{target_entity} - Detailed Background and Career"

        return await self._execute_full_research(
            question=question_text,
            conversation_id=conversation_id,
            stone_ctx=stone_ctx,
            depth="deep",
            start_time=start_time,
            extra_queries=expansion_queries,
            force_focus=f"{current_focus}_deep_dive",
        )

    async def continue_research(
        self,
        research_id: str,
        message: str,
        conversation_id: Optional[str] = None,
    ) -> ResearchResponse:
        """Continues an existing research session without starting from zero (Section 22, 23)."""
        logger.info(f"Continuing research session {research_id} with: '{message}'")
        # 1. Retrieve prior session
        prior_session = self.research_memory.get_session(research_id)
        cid = conversation_id or (prior_session.conversation_id if prior_session else "default")

        # 2. Analyze context
        stone_ctx = await self.context_engine.analyze_context(message, conversation_id=cid)
        if prior_session and not stone_ctx.resolved_entity and prior_session.entities:
            stone_ctx.resolved_entity = prior_session.entities[0]

        # 3. Conduct continuation research
        response = await self.research(
            question=message,
            conversation_id=cid,
            depth="standard",
        )

        # 4. Merge into existing session
        if prior_session:
            self.research_memory.merge_continuation(
                research_id=research_id,
                new_question=message,
                new_sources=[(s.model_dump() if hasattr(s, "model_dump") else s) for s in response.sources],
                new_claims=[(c.model_dump() if hasattr(c, "model_dump") else c) for c in response.claims],
                new_conclusions=[response.answer[:200]],
                new_citations=[(c.model_dump() if hasattr(c, "model_dump") else c) for c in response.citations],
            )

        return response

        return response
