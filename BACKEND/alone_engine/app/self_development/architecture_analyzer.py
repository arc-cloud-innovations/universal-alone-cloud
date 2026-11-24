from typing import Dict, List, Any
from app.utils.logger import get_logger

logger = get_logger("self_development.analyzer")


class ArchitectureAnalyzer:
    """Analyzes user self-development requests and determines affected subsystems and target files."""

    FEATURE_MAPPINGS = {
        "command": [
            "app/tools/registry.py",
            "app/core/command_router.py",
            "app/main.py",
            "tests/unit/test_router.py"
        ],
        "health": [
            "app/core/supervisor.py",
            "app/core/assistant.py",
            "app/main.py",
            "scripts/system_check.py"
        ],
        "wake": [
            "app/wake/detector.py",
            "app/wake/wake_manager.py",
            "app/wake/wake_state.py",
            "tests/unit/test_wake.py"
        ],
        "voice": [
            "app/voice/speech_to_text.py",
            "app/voice/text_to_speech.py",
            "app/voice/voice_session.py",
            "tests/integration/test_voice_pipeline.py"
        ],
        "security": [
            "app/security/capability_manager.py",
            "app/security/security_policy.py",
            "tests/unit/test_security.py"
        ],
        "agent": [
            "app/agents/base_agent.py",
            "app/agents/macos/agent.py",
            "tests/integration/test_agent.py"
        ]
    }

    @classmethod
    def analyze_intent(cls, request_text: str) -> Dict[str, Any]:
        """Identifies target subsystem and relevant files for the request."""
        clean = request_text.lower()
        matched_category = "command"  # default targeted category
        for key in cls.FEATURE_MAPPINGS:
            if key in clean:
                matched_category = key
                break

        relevant_files = cls.FEATURE_MAPPINGS.get(matched_category, [])
        logger.info(f"Analyzed request '{request_text}' -> Subsystem: {matched_category}, Files: {relevant_files}")
        return {
            "subsystem": matched_category,
            "relevant_files": relevant_files,
            "preferred_action": "targeted_patch",
            "rationale": f"Feature changes belong to {matched_category} layer per architecture guidelines."
        }
