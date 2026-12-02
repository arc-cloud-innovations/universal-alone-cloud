"""Mock Search Provider for Stone Research Core 1.0 (Section 5 & 46).

Returns deterministic, verified test search results for end-to-end and unit testing.
"""
from typing import List, Optional
from backend.stone.search.base import SearchProvider
from backend.stone.schemas.search import SearchResult


class MockSearchProvider(SearchProvider):
    """Deterministic offline search provider."""

    @property
    def provider_name(self) -> str:
        return "mock"

    async def search(
        self,
        query: str,
        *,
        max_results: int = 10,
        freshness: Optional[str] = None
    ) -> List[SearchResult]:
        q_lower = query.lower()

        # Test case 1 & 5: Google CEO
        if "google" in q_lower and "ceo" in q_lower:
            return [
                SearchResult(
                    title="Sundar Pichai - CEO of Alphabet and Google",
                    url="https://blog.google/inside-google/alphabet-leadership/sundar-pichai/",
                    snippet="Sundar Pichai is the CEO of Google and Alphabet and serves on Alphabet's Board of Directors.",
                    domain="blog.google",
                    published_at="2026-01-15T00:00:00Z",
                    source_provider="mock",
                    rank=1
                ),
                SearchResult(
                    title="Alphabet Inc. Leadership Profile",
                    url="https://abc.xyz/investor/corporate-governance/",
                    snippet="Sundar Pichai has served as Chief Executive Officer of Alphabet Inc. since December 2019.",
                    domain="abc.xyz",
                    published_at="2026-02-01T00:00:00Z",
                    source_provider="mock",
                    rank=2
                )
            ]

        # Test case 3: Latest news
        if "news" in q_lower or "announcements" in q_lower:
            return [
                SearchResult(
                    title="Latest Google AI and Quantum Breakthroughs",
                    url="https://blog.google/technology/ai/latest-announcements-2026/",
                    snippet="Google announced major multimodal expansions and advances in search grounding for 2026.",
                    domain="blog.google",
                    published_at="2026-03-10T12:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        # Test case 4: Compare Android and iOS
        if "android" in q_lower and "ios" in q_lower:
            return [
                SearchResult(
                    title="Android vs iOS: Architecture and Ecosystem Overview",
                    url="https://tech-review.example.com/mobile-os-comparison/",
                    snippet="Android provides open customization across diverse hardware, whereas Apple iOS emphasizes tight hardware-software vertical integration.",
                    domain="tech-review.example.com",
                    published_at="2026-01-20T00:00:00Z",
                    source_provider="mock",
                    rank=1
                ),
                SearchResult(
                    title="Security and Market Share Analysis: Android and iOS",
                    url="https://mobile-metrics.example.com/os-share-security/",
                    snippet="Android holds global volume leadership, while iOS dominates premium enterprise device adoption.",
                    domain="mobile-metrics.example.com",
                    published_at="2026-02-15T00:00:00Z",
                    source_provider="mock",
                    rank=2
                )
            ]

        # Test case 6: Conflict / Contradiction scenario
        if "conflict" in q_lower or "contradict" in q_lower:
            return [
                SearchResult(
                    title="Acme Corp Appoints Alice as CEO",
                    url="https://news-source-a.example.com/acme-ceo/",
                    snippet="Acme Corp officially announced Alice as the new Chief Executive Officer.",
                    domain="news-source-a.example.com",
                    published_at="2026-01-01T00:00:00Z",
                    source_provider="mock",
                    rank=1
                ),
                SearchResult(
                    title="Acme Corp Elects Bob as CEO",
                    url="https://news-source-b.example.com/acme-ceo/",
                    snippet="According to internal board minutes, Bob took over as the Chief Executive Officer of Acme Corp.",
                    domain="news-source-b.example.com",
                    published_at="2026-01-02T00:00:00Z",
                    source_provider="mock",
                    rank=2
                )
            ]

        # Stone 1.1 Multi-turn Sequence Queries
        if "pichai" in q_lower and ("career" in q_lower or "background" in q_lower or "detail" in q_lower or "more" in q_lower):
            return [
                SearchResult(
                    title="Sundar Pichai Career Milestones and Leadership",
                    url="https://blog.google/inside-google/alphabet-leadership/career-details/",
                    snippet="Sundar Pichai joined Google in 2004, leading product management for Google Chrome and the Chrome OS before becoming CEO in 2015 and Alphabet CEO in 2019.",
                    domain="blog.google",
                    published_at="2026-02-10T00:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        if "recent" in q_lower and ("pichai" in q_lower or "he" in q_lower or "ceo" in q_lower):
            return [
                SearchResult(
                    title="Sundar Pichai Recent Initiatives 2025-2026",
                    url="https://blog.google/technology/ai/sundar-pichai-keynote-2026/",
                    snippet="Recently, Sundar Pichai spearheaded the deployment of the Gemini 2 model family and restructured Alphabet's AI research under Google DeepMind.",
                    domain="blog.google",
                    published_at="2026-03-01T00:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        if "ai strategy" in q_lower or "ai" in q_lower and "strategy" in q_lower:
            return [
                SearchResult(
                    title="Google AI Strategy: Full-Stack Integration",
                    url="https://blog.google/technology/ai/google-ai-strategy-2026/",
                    snippet="Google's AI strategy centers on full-stack vertical integration spanning custom TPUs, proprietary foundation models, and search product transformations.",
                    domain="blog.google",
                    published_at="2026-02-28T00:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        if "investment" in q_lower or "capital" in q_lower or "expenditure" in q_lower:
            return [
                SearchResult(
                    title="Alphabet AI Capital Expenditures and Cloud Infrastructure",
                    url="https://abc.xyz/investor/earnings/ai-investments-2026/",
                    snippet="Alphabet committed over $45 billion in annual capital expenditure directed primarily toward TPU clusters, data centers, and advanced AI energy solutions.",
                    domain="abc.xyz",
                    published_at="2026-03-05T00:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        if "microsoft" in q_lower:
            return [
                SearchResult(
                    title="Comparative Analysis: Google vs Microsoft AI Investments",
                    url="https://tech-review.example.com/google-microsoft-ai-capex/",
                    snippet="While Alphabet directs AI investment toward proprietary internal silicon (TPUs) and first-party models, Microsoft has invested over $50B in Azure OpenAI infrastructure and Copilot ecosystem expansion.",
                    domain="tech-review.example.com",
                    published_at="2026-03-12T00:00:00Z",
                    source_provider="mock",
                    rank=1
                )
            ]

        # Generic fallback
        return [
            SearchResult(
                title=f"Overview of {query}",
                url=f"https://encyclopedia.example.com/{query.replace(' ', '_')}",
                snippet=f"Comprehensive verified reference information regarding {query}.",
                domain="encyclopedia.example.com",
                published_at="2025-12-01T00:00:00Z",
                source_provider="mock",
                rank=1
            )
        ]

    async def health(self) -> bool:
        return True
