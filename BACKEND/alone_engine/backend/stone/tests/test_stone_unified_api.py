"""
Tests for Stone Unified Digital Assistant API (Sections 4, 5, 8, 44, 45, 52)
"""

import pytest
from fastapi.testclient import TestClient
from server import app

client = TestClient(app)


def test_process_open_app():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "Open YouTube",
            "source": "VOICE"
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "ACTION"
    assert len(data["actions"]) > 0
    assert data["actions"][0]["type"] == "OPEN_APP"
    assert data["actions"][0]["target"] == "YouTube"


def test_process_multi_step_search():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "Open YouTube and search for Telugu movies",
            "source": "CHAT"
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "TASK"
    assert len(data["actions"]) >= 2
    types = [a["type"] for a in data["actions"]]
    assert "OPEN_APP" in types
    assert "CLICK" in types or "TYPE" in types


def test_process_memory_save():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "Remember that I prefer Kotlin for Android",
            "source": "CHAT",
            "user_id": "test_user_unified"
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "TEXT"
    assert "remember" in data["text"].lower()


def test_process_vision_screen():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "What is on my screen?",
            "source": "VOICE",
            "screen_context": {"app_name": "Settings", "package_name": "com.android.settings"}
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "VISION"
    assert any(a["type"] == "READ_SCREEN" for a in data["actions"])


def test_process_system_navigation():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "Go home",
            "source": "VOICE"
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "ACTION"
    assert any(a["type"] == "HOME" for a in data["actions"])


def test_process_research_request():
    response = client.post(
        "/api/stone/process",
        json={
            "input": "Research Google AI strategy deeply",
            "source": "CHAT"
        }
    )
    assert response.status_code == 200
    data = response.json()
    assert data["type"] == "RESEARCH"
