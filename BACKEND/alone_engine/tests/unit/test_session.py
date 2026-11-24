import pytest
from app.core.state import AssistantState, StateMachine
from app.core.session_manager import SessionManager


def test_state_machine_transitions():
    sm = StateMachine(AssistantState.IDLE)
    assert sm.current_state == AssistantState.IDLE

    # Transition IDLE -> ACTIVE
    assert sm.transition_to(AssistantState.ACTIVE) is True
    assert sm.current_state == AssistantState.ACTIVE

    # Transition ACTIVE -> LISTENING
    assert sm.transition_to(AssistantState.LISTENING) is True
    assert sm.current_state == AssistantState.LISTENING

    # Transition LISTENING -> THINKING
    assert sm.transition_to(AssistantState.THINKING) is True
    assert sm.current_state == AssistantState.THINKING


def test_session_manager_lifecycle():
    sm = StateMachine(AssistantState.IDLE)
    session_mgr = SessionManager(state_machine=sm, timeout_seconds=2)

    assert session_mgr.is_session_active() is False

    session = session_mgr.start_session()
    assert session is not None
    assert session_mgr.is_session_active() is True
    assert sm.current_state == AssistantState.ACTIVE

    # Trigger sleep
    response = session_mgr.trigger_sleep()
    assert "sleep" in response.lower()
    assert session_mgr.is_session_active() is False
    assert sm.current_state == AssistantState.IDLE
