"""
Comprehensive Automated Tests for ALONE Master Router (STONE 1.0 + CONTROL STONE 1.0).
Verifies:
- Router request classification
- Execution delegation
- Hybrid task coordination (Stone researches -> Control Stone executes -> Stone reports)
"""

import pytest
from brain.router.alone_router.router import AloneMasterRouter, UnifiedRoutingCategory


def test_master_router_classifications():
    router = AloneMasterRouter()

    # Stone Chat
    assert router.classify_request("Who invented the telephone?") == UnifiedRoutingCategory.STONE_CHAT

    # Stone Search
    assert router.classify_request("What is the latest Android AI capability?") == UnifiedRoutingCategory.STONE_SEARCH

    # Stone Deep Search
    assert router.classify_request("Compare Android AI capabilities from Google and Samsung.") == UnifiedRoutingCategory.STONE_DEEP_SEARCH

    # Stone Deep Research
    assert router.classify_request("Perform a deep research report on the future of Android personal AI assistants.") == UnifiedRoutingCategory.STONE_DEEP_RESEARCH

    # Control Stone (Pure Android Control)
    assert router.classify_request("Open YouTube.") == UnifiedRoutingCategory.CONTROL_STONE
    assert router.classify_request("Turn on Wi-Fi and tell me whether it worked.") == UnifiedRoutingCategory.CONTROL_STONE

    # Hybrid (Research + Control Action)
    assert router.classify_request("Research the best note-taking apps and open the selected one.") == UnifiedRoutingCategory.HYBRID
    assert router.classify_request("Research battery-saving settings and apply the safe ones.") == UnifiedRoutingCategory.HYBRID


@pytest.mark.asyncio
async def test_master_router_execute_stone():
    router = AloneMasterRouter()
    res = await router.execute_unified("Who invented the telephone?")
    assert res["route"] == "STONE_1_0"
    assert len(res["spoken_text"]) > 10


@pytest.mark.asyncio
async def test_master_router_execute_control_stone():
    router = AloneMasterRouter()
    res = await router.execute_unified("Open YouTube")
    assert res["route"] == "CONTROL_STONE_1_0"
    assert res["action_result"]["status"] == "SUCCESS"


@pytest.mark.asyncio
async def test_master_router_execute_hybrid():
    router = AloneMasterRouter()
    res = await router.execute_unified("Research the best note-taking apps and open the selected one.")
    assert res["route"] == "HYBRID"
    assert "Device Action Executed" in res["spoken_text"]
    assert res["control_result"]["status"] == "SUCCESS"
