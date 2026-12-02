import time
from typing import Dict, Any, Optional
from config.settings import Settings, get_settings
from config.logging import log_action
from app.core.state import AssistantState, StateMachine
from app.core.event_bus import EventBus
from app.core.session_manager import SessionManager, Session
from app.core.command_router import CommandRouter
from app.core.supervisor import Supervisor
from app.agents.base_agent import BaseAgent
from app.agents import get_default_agent
from app.tools.registry import ToolRegistry
from app.tools import get_default_tool_registry
from app.ai.brain import AIProvider, get_ai_provider
from app.ai.planner import Planner
from app.ai.context import AIContext
from app.security.permission_manager import PermissionManager
from app.security.confirmation import ConfirmationManager
from app.security.capability_manager import CapabilityManager
from app.verification.observer import Observer
from app.verification.verifier import Verifier
from app.verification.recovery import RecoveryManager
from app.voice.text_to_speech import TextToSpeech, get_tts_provider
from app.voice.speech_to_text import SpeechToText, get_stt_provider
from app.wake.detector import WakeDetector, get_wake_detector, play_macos_chime
from app.wake.wake_manager import WakeManager
from app.database.database import Database
from app.memory.memory_manager import MemoryManager
from app.self_development.manager import SelfDevelopmentManager
from app.voice.audio_visualizer import get_audio_visualizer
import threading
from app.utils.logger import get_logger

logger = get_logger("core.assistant")


class Assistant:
    """Central orchestrator for the ALONE AI Assistant."""

    def __init__(
        self,
        settings: Optional[Settings] = None,
        agent: Optional[BaseAgent] = None,
        tool_registry: Optional[ToolRegistry] = None,
        ai_provider: Optional[AIProvider] = None,
        tts: Optional[TextToSpeech] = None,
        stt: Optional[SpeechToText] = None,
        wake_detector: Optional[WakeDetector] = None,
        database: Optional[Database] = None,
    ):
        self.settings = settings or get_settings()
        self.event_bus = EventBus()
        self.state_machine = StateMachine(initial_state=AssistantState.IDLE)
        self.session_manager = SessionManager(
            state_machine=self.state_machine,
            timeout_seconds=self.settings.alone_session_timeout_seconds
        )

        # Device Agent & Tools
        self.agent = agent or get_default_agent()
        self.tool_registry = tool_registry or get_default_tool_registry()

        # Security & Verification
        self.permission_manager = PermissionManager(self.agent.get_permissions())
        self.confirmation_manager = ConfirmationManager()
        self.capability_manager = CapabilityManager(
            permission_manager=self.permission_manager,
            confirmation_manager=self.confirmation_manager
        )
        self.observer = Observer(self.agent)
        self.verifier = Verifier(self.agent, self.observer)

        # AI & Reasoning
        self.ai_provider = ai_provider or get_ai_provider(
            provider_type=self.settings.ai_provider,
            api_key=self.settings.ai_api_key,
            model=self.settings.ai_model_name
        )
        self.planner = Planner(self.ai_provider, self.tool_registry)
        self.command_router = CommandRouter(self.planner, self.tool_registry)

        # Voice & Wake word
        self.tts = tts or get_tts_provider(
            provider_type=self.settings.tts_provider,
            api_key=self.settings.tts_api_key
        )
        self.stt = stt or get_stt_provider(
            provider_type=self.settings.stt_provider,
            api_key=self.settings.stt_api_key
        )
        self.wake_detector = wake_detector or get_wake_detector(
            provider=self.settings.wake_provider,
            access_key=self.settings.wake_access_key,
            wake_phrase=self.settings.alone_wake_phrase
        )
        self.wake_manager = WakeManager(
            detector=self.wake_detector,
            on_wake_callback=self._on_wake_detected
        )

        # Database & Memory
        self.database = database or Database(db_path=self.settings.alone_db_path)
        self.memory_manager = MemoryManager(db=self.database)

        # Supervisor for fault tolerance and component recovery
        self.supervisor = Supervisor(self)
        self.is_running = True

        # Self-Development Subsystem
        try:
            self.self_development = SelfDevelopmentManager()
        except Exception as e:
            logger.warning(f"Self-development initialization notice: {e}")
            self.self_development = None

    def _on_wake_detected(self) -> None:
        """Handler invoked when wake phrase is recognized."""
        logger.info("Wake phrase recognized. Awakening ALONE.")
        self.session_manager.start_session()
        play_macos_chime("Tink")
        self.speak_and_record("Yes, I'm here, I'm listening.")

    def handle_user_input(self, text: str, speak_audio: bool = True) -> str:
        """Processes user natural language input through the complete ALONE execution pipeline."""
        self._current_turn_speak_audio = speak_audio
        raw_text = text.strip()
        if not raw_text:
            return ""

        # Check sleep command: Transitions session to IDLE; ALONE APPLICATION REMAINS RUNNING
        if raw_text.lower() == self.settings.alone_sleep_phrase.lower() or "go to sleep" in raw_text.lower():
            logger.info("Session sleep commanded. Transitioning ACTIVE -> SLEEPING -> IDLE.")
            sleep_response = self.session_manager.trigger_sleep()
            self.speak_and_record(sleep_response)
            return sleep_response

        # Check Siri / ALONE wake phrase activation
        is_wake, extracted_cmd, matched_phrase = self.wake_detector.extract_wake_command(raw_text)
        if is_wake:
            logger.info(f"Wake phrase '{matched_phrase}' detected! Awakening ALONE.")
            self.session_manager.start_session()
            play_macos_chime("Tink")
            try:
                threading.Thread(
                    target=lambda: get_audio_visualizer().simulate_speech_burst(duration=0.8, intensity=0.85),
                    daemon=True
                ).start()
            except Exception:
                pass

            if not extracted_cmd:
                # Standalone wake phrase spoken: e.g. "Hey Siri" or "Hey ALONE"
                response = "Yes, I'm here, I'm listening."
                self.speak_and_record(response)
                return response
            else:
                # Compound command spoken: e.g. "Hey Siri, open App Store" -> execute extracted command!
                raw_text = extracted_cmd
        elif not self.session_manager.is_session_active():
            # In development mode or direct CLI/Web input, auto-initiate continuous session
            session = self.session_manager.start_session()
            logger.info(f"Auto-activated continuous session for input: {session.session_id}")

        # Active Continuous Session Flow
        session = self.session_manager.get_current_session()
        session_id = session.session_id if session else "default"
        
        # State: LISTENING -> THINKING
        self.state_machine.transition_to(AssistantState.LISTENING)
        self.memory_manager.record_interaction(role="user", content=raw_text)
        self.database.log_message(session_id=session_id, role="user", content=raw_text)

        # Trigger audio-reactive wave burst on user voice command
        try:
            threading.Thread(
                target=lambda: get_audio_visualizer().simulate_speech_burst(duration=0.8, intensity=0.75),
                daemon=True
            ).start()
        except Exception:
            pass

        self.state_machine.transition_to(AssistantState.THINKING)
        lower_cmd = raw_text.lower()

        # 1. Health Audit Command Intercept
        if "check your health" in lower_cmd or "alone health" in lower_cmd:
            health_report = self.supervisor.format_health_report()
            self._finish_turn(health_report, session_id=session_id, tool_used="health_check")
            return health_report

        # Task Cancellation & Flow Control
        if lower_cmd in ["stop", "cancel", "alone stop", "alone cancel", "alone cancel this task", "abort"]:
            try:
                from app.tools.ui_control_tool import DynamicUIControlTool
                DynamicUIControlTool.get_engine().cancel()
            except Exception as e:
                logger.debug(f"Task cancellation note: {e}")
            msg = "Active task stopped."
            self._finish_turn(msg, session_id=session_id, tool_used="task_cancel")
            return msg

        # Speech Flow Control: Wait / Pause and Continue / Resume (Speech-specific)
        if lower_cmd in ["wait", "wait wait", "hold on", "stop speaking", "stop explaining", "pause speaking", "pause explanation"]:
            msg = "[EXPLANATION PAUSED] Explanation speaking stopped. Say 'continue speaking' whenever you are ready."
            self._finish_turn(msg, session_id=session_id, tool_used="speech_pause")
            return msg

        if lower_cmd in ["continue speaking", "continue explanation", "resume speaking", "resume explanation"]:
            msg = "[RESUMING EXPLANATION] Continuing explanation."
            self._finish_turn(msg, session_id=session_id, tool_used="speech_resume")
            return msg

        # Status & Capabilities Intercepts
        if lower_cmd in ["alone status", "status", "alone system status"]:
            status_msg = (
                f"ALONE Status: RUNNING\n"
                f"Session: {'ACTIVE' if self.session_manager.is_session_active() else 'IDLE'}\n"
                f"Platform: {self.agent.platform}\n"
                f"Core: Operational\n"
                f"PID: {os.getpid()}"
            )
            self._finish_turn(status_msg, session_id=session_id, tool_used="status")
            return status_msg

        if lower_cmd in ["alone capabilities", "capabilities", "check permissions", "permissions"]:
            caps = self.capability_manager.list_capabilities()
            cap_lines = ["ALONE Capabilities:"]
            for c, granted in caps.items():
                icon = "✓" if granted else "⚠"
                cap_lines.append(f"  {icon} {c:<20} {'GRANTED' if granted else 'REQUIRED'}")
            res = "\n".join(cap_lines)
            self._finish_turn(res, session_id=session_id, tool_used="capabilities")
            return res

        # 2. Self-Development: Code Inspection Intercept
        if "inspect your code" in lower_cmd or "inspect your command system" in lower_cmd or "inspect your system" in lower_cmd:
            if self.self_development:
                inspection = self.self_development.inspect_codebase(query=raw_text)
            else:
                inspection = "Self-development manager is not active in this environment."
            self._finish_turn(inspection, session_id=session_id, tool_used="inspect_code")
            return inspection

        # 3. Self-Development: Add/Update Command Feature Intercept
        if "add a test command" in lower_cmd or "update your command feature" in lower_cmd or "update your command system" in lower_cmd:
            if self.self_development:
                update_res = self.self_development.execute_self_update(
                    request=raw_text,
                    files_to_modify=None,  # safe dry-run verification of pipeline
                    simulate_failure=False
                )
                report = update_res.get("report", "Update completed.")
            else:
                report = "Self-development manager is offline."
            self._finish_turn(report, session_id=session_id, tool_used="self_update")
            return report

        # 4. Self-Development: Rollback Intercept
        if "rollback your last update" in lower_cmd or "rollback update" in lower_cmd:
            if self.self_development:
                rollback_res = self.self_development.rollback_latest()
            else:
                rollback_res = "Self-development manager is offline."
            self._finish_turn(rollback_res, session_id=session_id, tool_used="rollback")
            return rollback_res

        # Standard Command Routing under supervisor protection
        try:
            sys_ctx = self.agent.get_system_context()
            plan = self.command_router.route(
                user_command=raw_text,
                system_context=sys_ctx,
                context_summary=AIContext.build_context(
                    system_context=sys_ctx,
                    conversation_history=self.memory_manager.get_conversation_history(),
                    tools_summary=", ".join([t.name for t in self.tool_registry.list_tools()])
                )
            )
        except Exception as e:
            logger.error(f"Planning error: {e}", exc_info=True)
            self.supervisor.recover_component("ai")
            resp = "I encountered an issue processing your request."
            self._finish_turn(resp, session_id=session_id, tool_used=None)
            return resp

        self.database.log_command(
            session_id=session_id,
            raw_command=raw_text,
            intent=plan.tool_name or "chat",
            planned_tool=plan.tool_name
        )

        # If no tool planned, generate general conversational response
        if not plan.has_action():
            response_text = self.ai_provider.generate(raw_text)
            self._finish_turn(response_text, session_id=session_id, tool_used=None)
            return response_text

        # Capability and Security Validation
        tool = self.tool_registry.get_tool(plan.tool_name)
        allowed, reason = self.capability_manager.validate_action(
            tool_name=plan.tool_name,
            required_capabilities=tool.required_capabilities,
            params=plan.parameters
        )
        if not allowed:
            diag_response = RecoveryManager.handle_failure(
                tool_name=plan.tool_name,
                params=plan.parameters,
                reason=reason,
                user_command=raw_text,
                ai_provider=self.ai_provider,
                agent=self.agent
            )
            self._finish_turn(diag_response, session_id=session_id, tool_used=plan.tool_name)
            log_action(
                command=raw_text,
                tool=plan.tool_name,
                status="denied",
                verification="skipped",
                session_id=session_id,
                device=self.agent.platform_name,
                error=reason
            )
            return diag_response

        # State: EXECUTING
        self.state_machine.transition_to(AssistantState.EXECUTING)
        pre_snapshot = self.observer.capture_snapshot()
        
        try:
            result = tool.execute(self.agent, **plan.parameters)
        except Exception as e:
            logger.error(f"Error executing tool {plan.tool_name}: {e}", exc_info=True)
            self.supervisor.recover_component("agent")
            result = {"success": False, "message": f"Execution error: {str(e)}"}

        # State: VERIFYING
        self.state_machine.transition_to(AssistantState.VERIFYING)
        passed, verify_msg = self.verifier.verify_action(
            tool_name=plan.tool_name,
            params=plan.parameters,
            pre_snapshot=pre_snapshot,
            result=result
        )

        action_id = self.database.log_action(
            session_id=session_id,
            tool_name=plan.tool_name,
            parameters=str(plan.parameters),
            result=str(result),
            status="success" if passed else "failed"
        )
        self.database.log_verification(
            action_id=action_id,
            tool_name=plan.tool_name,
            passed=passed,
            message=verify_msg
        )

        log_action(
            command=raw_text,
            tool=plan.tool_name,
            status="success" if passed else "failed",
            verification="passed" if passed else "failed",
            session_id=session_id,
            device=self.agent.platform_name,
            error="" if passed else verify_msg
        )

        # Format final response
        if not passed:
            final_response = RecoveryManager.handle_failure(
                tool_name=plan.tool_name,
                params=plan.parameters,
                reason=verify_msg,
                user_command=raw_text,
                ai_provider=self.ai_provider,
                agent=self.agent
            )
        else:
            final_response = verify_msg

        # Language adaptation if non-English natural language explicitly requested for response
        lower_raw = raw_text.lower()
        LANGS = ["telugu", "hindi", "tamil", "kannada", "malayalam", "bengali", "marathi", "gujarati", "spanish", "french", "german", "japanese", "chinese", "english"]
        has_explicit_lang_request = any(
            f"in {lang}" in lower_raw or f"speak in {lang}" in lower_raw or f"say in {lang}" in lower_raw or f"translate to {lang}" in lower_raw or f"respond in {lang}" in lower_raw
            for lang in LANGS
        )
        if has_explicit_lang_request:
            try:
                adapted = self.ai_provider.generate(
                    prompt=f"The system tool output is: '{final_response}'. Please provide this result concisely to the user in the language requested in: '{raw_text}'.",
                    context=raw_text
                )
                if adapted and len(adapted.strip()) > 2 and "ALONE: Processing request" not in adapted:
                    final_response = adapted.strip()
            except Exception as e:
                logger.warning(f"Natural language adaptation notice: {e}")

        self._finish_turn(final_response, session_id=session_id, tool_used=plan.tool_name)
        return final_response

    def _finish_turn(self, response_text: str, session_id: str, tool_used: Optional[str]) -> None:
        """Transitions to RESPONDING, speaks output, and resumes continuous LISTENING or IDLE."""
        self.state_machine.transition_to(AssistantState.RESPONDING)
        self.memory_manager.record_interaction(role="assistant", content=response_text, tool_used=tool_used)
        self.database.log_message(session_id=session_id, role="assistant", content=response_text, tool_used=tool_used)
        
        # Audio feedback / speech output
        should_speak = getattr(self, "_current_turn_speak_audio", True)
        if should_speak:
            try:
                speech_len = min(4.0, max(1.2, len(response_text) * 0.05))
                threading.Thread(
                    target=lambda: get_audio_visualizer().simulate_speech_burst(duration=speech_len, intensity=0.85),
                    daemon=True
                ).start()
            except Exception:
                pass

            try:
                self.tts.speak(response_text)
            except Exception as e:
                logger.warning(f"TTS output warning: {e}")
                self.supervisor.recover_component("voice")

        # Return to LISTENING if continuous session is active, else IDLE
        if self.session_manager.is_session_active():
            self.state_machine.transition_to(AssistantState.LISTENING)
        else:
            self.state_machine.transition_to(AssistantState.IDLE)

    def speak_and_record(self, text: str) -> None:
        """Helper to speak and log an assistant announcement."""
        session = self.session_manager.get_current_session()
        session_id = session.session_id if session else "default"
        should_speak = getattr(self, "_current_turn_speak_audio", True)
        if should_speak:
            try:
                speech_len = min(3.0, max(1.0, len(text) * 0.05))
                threading.Thread(
                    target=lambda: get_audio_visualizer().simulate_speech_burst(duration=speech_len, intensity=0.85),
                    daemon=True
                ).start()
            except Exception:
                pass
            try:
                self.tts.speak(text)
            except Exception as e:
                logger.warning(f"TTS output warning: {e}")
        self.memory_manager.record_interaction(role="assistant", content=text)
        self.database.log_message(session_id=session_id, role="assistant", content=text)
