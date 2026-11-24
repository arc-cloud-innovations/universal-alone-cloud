"""
End-to-End FastAPI Endpoint Verification for:
- STONE 1.0 (/stone/route, /stone/chat, /stone/search, /stone/deep-search, /stone/research, /stone/deep-research)
- CONTROL STONE 1.0 (/control/interpret, /control/plan, /control/execute, /control/verify, /control/cancel)
- ALONE MASTER ROUTER (/alone/route, /alone/execute)
"""

import pytest
from fastapi.testclient import TestClient
from server import app

client = TestClient(app)


def test_stone_route_endpoint():
    resp = client.post("/stone/route", json={"query": "What is photosynthesis?"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["mode"] == "CHAT"
    assert data["model"] == "Stone 1.0"


def test_stone_chat_endpoint():
    resp = client.post("/stone/chat", json={"query": "What is photosynthesis?"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["mode"] == "CHAT"
    assert len(data["answer"]) > 10


def test_stone_search_endpoint():
    resp = client.post("/stone/search", json={"query": "What is the current price of Bitcoin?"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["mode"] == "SEARCH"
    assert len(data["citations"]) > 0


def test_stone_deep_search_endpoint():
    resp = client.post("/stone/deep-search", json={"query": "Compare Android AI capabilities from Google and Samsung."})
    assert resp.status_code == 200
    data = resp.json()
    assert data["mode"] == "DEEP_SEARCH"
    assert len(data["sources"]) > 0


def test_stone_research_endpoint():
    resp = client.post("/stone/research", json={"query": "Research Android AI agent capabilities"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["mode"] == "RESEARCH"
    assert "EXECUTIVE SUMMARY" in data["answer"]


def test_control_interpret_endpoint():
    resp = client.post("/control/interpret", json={"command": "Open YouTube and search for Telugu movies"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["target_app"] == "youtube"
    assert len(data["actions"]) >= 4


def test_control_plan_endpoint():
    resp = client.post("/control/plan", json={"command": "Open YouTube"})
    assert resp.status_code == 200
    data = resp.json()
    assert len(data["steps"]) >= 2


def test_control_execute_endpoint():
    resp = client.post("/control/execute", json={"command": "Open YouTube"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["status"] == "SUCCESS"
    assert data["verification"] is True


def test_alone_master_route_endpoint():
    # Android control
    resp_ctrl = client.post("/alone/route", json={"query": "Open YouTube"})
    assert resp_ctrl.status_code == 200
    assert resp_ctrl.json()["handler"] == "CONTROL_STONE_1_0"

    # Hybrid
    resp_hyb = client.post("/alone/route", json={"query": "Research the best note-taking apps and open the selected one"})
    assert resp_hyb.status_code == 200
    assert resp_hyb.json()["handler"] == "HYBRID"

    # Stone
    resp_stn = client.post("/alone/route", json={"query": "What is photosynthesis?"})
    assert resp_stn.status_code == 200
    assert resp_stn.json()["handler"] == "STONE_1_0"


def test_alone_master_execute_endpoint():
    resp = client.post("/alone/execute", json={"query": "Open YouTube"})
    assert resp.status_code == 200
    data = resp.json()
    assert data["route"] == "CONTROL_STONE_1_0"
    assert data["action_result"]["status"] == "SUCCESS"
