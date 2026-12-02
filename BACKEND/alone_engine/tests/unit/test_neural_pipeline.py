"""Unit test for ALONE Multi-Stage Neural Network Pipeline."""

import asyncio
import pytest
from core.neural_pipeline import (
    NeuralPipelineEngine,
    NeuralPipelineRequest,
    NeuralDomain,
    NeuralStage
)

@pytest.mark.asyncio
async def test_neural_pipeline_sync_execution():
    engine = NeuralPipelineEngine()
    
    # 1. Test GitHub Query
    req_github = NeuralPipelineRequest(
        query="List all my repositories in arc-cloud-innovations",
        user_id="usr_test_123",
        active_mode="GITHUB",
        model_id="codestral-22b"
    )
    res_github = await engine.execute(req_github)
    assert res_github.domain == NeuralDomain.GITHUB_CONTROL
    assert res_github.critic_metrics.overall_confidence >= 0.85
    assert len(res_github.stages_executed) >= 4
    assert "<thought>" in res_github.thought_chain
    assert "arc-cloud-innovations" in res_github.answer

    # 2. Test Device Status Query
    req_os = NeuralPipelineRequest(
        query="Check battery status and screen",
        user_id="usr_test_123",
        active_mode="GENERAL",
        model_id="ministral-8b"
    )
    res_os = await engine.execute(req_os)
    assert res_os.domain == NeuralDomain.OS_AUTOMATION
    assert "Battery" in res_os.answer

    print("\n✓ Neural Pipeline Synchronous Execution Passed!")

@pytest.mark.asyncio
async def test_neural_pipeline_streaming():
    engine = NeuralPipelineEngine()
    req = NeuralPipelineRequest(
        query="Inspect branches in arc-cloud",
        user_id="usr_test_stream",
        active_mode="GITHUB",
        model_id="codestral-22b",
        stream=True
    )

    events = []
    async for chunk in engine.stream_pipeline(req):
        events.append(chunk)

    assert len(events) > 5
    assert any("neural_stage_started" in e for e in events)
    assert any("thought_generated" in e for e in events)
    assert any("verification_completed" in e for e in events)
    assert "[DONE]" in events[-1]

    print(f"✓ Neural Pipeline Streaming Passed! Streamed {len(events)} events.")

if __name__ == "__main__":
    asyncio.run(test_neural_pipeline_sync_execution())
    asyncio.run(test_neural_pipeline_streaming())

