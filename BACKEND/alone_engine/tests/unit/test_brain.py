import pytest
from app.ai.brain import get_ai_provider, StoneProvider, LocalFallbackProvider


def test_get_ai_provider_defaults():
    provider = get_ai_provider("stone")
    assert isinstance(provider, StoneProvider)
    assert provider.provider_name == "stone"
    assert provider.model == "stone-1.0"


def test_stone_provider_planning_intent():
    provider = StoneProvider()
    plan = provider.plan("check ram", [{"name": "get_ram", "description": "Get RAM usage"}])
    assert plan["tool"] == "get_ram"
    assert "reasoning" in plan


def test_stone_provider_understand():
    provider = StoneProvider()
    res = provider.understand("take screenshot")
    assert res["tool"] == "take_screenshot"
    assert res["confidence"] >= 0.9


def test_stone_provider_generate():
    provider = StoneProvider()
    res = provider.generate("hello")
    assert len(res) > 0

