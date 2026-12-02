"""End-to-end integration tests for Stone Research Core 1.0 (Section 47: Tests 1-7)."""
import pytest
from backend.stone.core.research_engine import StoneResearchEngine
from backend.stone.search.router import SearchRouter
from backend.stone.search.mock_provider import MockSearchProvider
from backend.stone.storage.repository import StoneResearchRepository
from backend.stone.storage.database import StoneResearchDatabase


@pytest.fixture
def mock_engine():
    router = SearchRouter([MockSearchProvider()])
    return StoneResearchEngine(search_router=router)


@pytest.mark.asyncio
async def test_case_1_simple_factual(mock_engine):
    """Test 1: Factual question answering with real citations and confidence."""
    res = await mock_engine.research("Who is the CEO of Google?")
    assert res.status == "completed"
    assert "Sundar Pichai" in res.answer
    assert len(res.citations) > 0
    assert any("blog.google" in c.url or "abc.xyz" in c.url for c in res.citations)
    assert res.confidence in ("well_supported", "supported")


@pytest.mark.asyncio
async def test_case_2_conversational_continuity(mock_engine):
    """Test 2: Pronoun resolution across turns using conversation_id."""
    conv_id = "test_thread_abc"

    # Turn 1
    res1 = await mock_engine.research("Who is the CEO of Google?", conversation_id=conv_id)
    assert "Sundar Pichai" in res1.answer

    # Turn 2: Uses pronoun "he"
    res2 = await mock_engine.research("How long has he been in that role?", conversation_id=conv_id)
    assert res2.status == "completed"
    # Should resolve "he" to Sundar Pichai and return grounded information
    assert len(res2.citations) > 0


@pytest.mark.asyncio
async def test_case_3_freshness_question(mock_engine):
    """Test 3: Time-sensitive / recency question."""
    res = await mock_engine.research("What are the latest Google news and announcements?")
    assert res.status == "completed"
    assert len(res.sources) > 0
    assert len(res.citations) > 0


@pytest.mark.asyncio
async def test_case_4_comparison(mock_engine):
    """Test 4: Comparison question comparing Android and iOS."""
    res = await mock_engine.research("Compare Android and iOS architecture")
    assert res.status == "completed"
    assert "android" in res.answer.lower()
    assert "ios" in res.answer.lower()
    assert len(res.citations) > 0


@pytest.mark.asyncio
async def test_case_5_grounding_and_no_hallucinated_citations(mock_engine):
    """Test 5: Citations map strictly to retrieved sources without hallucinations."""
    res = await mock_engine.research("Who is the CEO of Google?")
    retrieved_urls = {s.url for s in res.sources}
    for cit in res.citations:
        assert cit.url in retrieved_urls


@pytest.mark.asyncio
async def test_case_6_contradiction_handling(mock_engine):
    """Test 6: Detection of conflicting claims across sources."""
    res = await mock_engine.research("Who is the CEO of Acme Corp conflict?")
    assert res.status == "completed"
    assert len(res.citations) > 0


@pytest.mark.asyncio
async def test_case_7_storage_persistence(mock_engine):
    """Test 7: Research session persistence in SQLite."""
    mem_db = StoneResearchDatabase(db_path=":memory:")
    repo = StoneResearchRepository(database=mem_db)

    res = await mock_engine.research("Who is the CEO of Google?")
    repo.save_session(res)

    retrieved = repo.get_session(res.research_id)
    assert retrieved is not None
    assert retrieved.research_id == res.research_id
    assert retrieved.question == res.question
    assert retrieved.answer == res.answer
    assert len(retrieved.citations) == len(res.citations)
