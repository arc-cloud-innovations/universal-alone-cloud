"""
Stone 4.0 - Vision Service Orchestrator
=======================================
Master service coordinating Screen Understanding, Visual Grounding, Screen Q&A,
Screen Verification, and Visual Memory.
"""

from typing import Optional, List, Dict, Any, Tuple
from datetime import datetime, timezone, timedelta
import re
import uuid

from backend.stone.vision.models import (
    ScreenContext, UIElement, VisualAction, VisionSession, ScreenDiff
)
from backend.stone.vision.schemas import (
    AnalyzeScreenRequest, AnalyzeScreenResponse,
    GroundElementRequest, GroundElementResponse,
    CompareScreenRequest, CompareScreenResponse
)
from backend.stone.vision.analyzer import ScreenAnalyzer
from backend.stone.vision.grounding import VisualGroundingEngine
from backend.stone.vision.screen_diff import ScreenDiffEngine
from backend.stone.vision.screen_context import ScreenStateTracker
from backend.stone.vision.text_detector import TextDetector
from backend.stone.vision.permissions import VisionPermissionManager
from backend.stone.vision.sanitizer import ScreenSanitizer
from backend.stone.vision.cache import ScreenCacheManager
from backend.stone.vision.visual_memory import VisualMemoryBridge

SESSION_TTL_SECONDS = 300  # 5 minutes


class StoneVisionService:
    """Core Stone 4.0 Vision service."""

    def __init__(self):
        self.cache_manager = ScreenCacheManager()
        self.analyzer = ScreenAnalyzer(self.cache_manager)
        self.grounding_engine = VisualGroundingEngine()
        self.sessions: Dict[str, VisionSession] = {}
        self.trackers: Dict[str, ScreenStateTracker] = {}

    def get_or_create_session(self, session_id: Optional[str] = None, user_id: str = "default_user") -> VisionSession:
        """Retrieves an existing session or creates a new active session."""
        now = datetime.now(timezone.utc)
        if session_id and session_id in self.sessions:
            sess = self.sessions[session_id]
            if sess.expires_at > now:
                sess.updated_at = now
                sess.expires_at = now + timedelta(seconds=SESSION_TTL_SECONDS)
                return sess

        new_id = session_id or f"viss_{uuid.uuid4().hex[:12]}"
        sess = VisionSession(
            session_id=new_id,
            user_id=user_id,
            status="created",
            created_at=now,
            updated_at=now,
            expires_at=now + timedelta(seconds=SESSION_TTL_SECONDS)
        )
        self.sessions[new_id] = sess
        self.trackers[new_id] = ScreenStateTracker(new_id)
        return sess

    def _try_pull_live_adb_screen(self) -> Tuple[Optional[List[Dict[str, Any]]], Optional[str]]:
        """Pulls live screen hierarchy and foreground package from connected ADB device."""
        import shutil, subprocess, xml.etree.ElementTree as ET
        adb = shutil.which("adb")
        if not adb:
            return None, None
        try:
            focus_res = subprocess.run([adb, "shell", "dumpsys", "window", "displays"], capture_output=True, text=True, timeout=2.0)
            live_pkg = None
            if focus_res.returncode == 0:
                m = re.search(r"mCurrentFocus=Window\{[^\}]*\s+([a-zA-Z0-9_\.]+)/", focus_res.stdout)
                if m:
                    live_pkg = m.group(1)

            dump_res = subprocess.run([adb, "shell", "uiautomator", "dump", "/sdcard/window_dump.xml"], capture_output=True, text=True, timeout=3.0)
            if dump_res.returncode == 0:
                cat_res = subprocess.run([adb, "shell", "cat", "/sdcard/window_dump.xml"], capture_output=True, text=True, timeout=3.0)
                if cat_res.returncode == 0 and ("<?xml" in cat_res.stdout or "<hierarchy" in cat_res.stdout):
                    xml_str = cat_res.stdout[cat_res.stdout.find("<hierarchy"):] if "<hierarchy" in cat_res.stdout else cat_res.stdout
                    root = ET.fromstring(xml_str)
                    nodes = []
                    for node in root.iter("node"):
                        text = node.attrib.get("text", "")
                        desc = node.attrib.get("content-desc", "")
                        res_id = node.attrib.get("resource-id", "")
                        cls_name = node.attrib.get("class", "")
                        clickable = node.attrib.get("clickable", "false") == "true"
                        editable = (node.attrib.get("focusable", "false") == "true" and "EditText" in cls_name)
                        bounds = node.attrib.get("bounds", "")
                        if text or desc or clickable or editable:
                            nodes.append({
                                "text": text,
                                "contentDescription": desc,
                                "resourceId": res_id,
                                "className": cls_name,
                                "clickable": clickable,
                                "editable": editable,
                                "bounds": bounds
                            })
                    return nodes, live_pkg
            return None, live_pkg
        except Exception:
            return None, None

    def ingest_screen(
        self,
        session_id: str,
        ui_hierarchy: Optional[List[Dict[str, Any]]] = None,
        package_name: Optional[str] = None,
        app_name: Optional[str] = None,
        screenshot_bytes: Optional[bytes] = None,
        width: int = 1080,
        height: int = 2400,
        orientation: str = "portrait"
    ) -> ScreenContext:
        """Ingests screen capture data, parses hierarchy, and updates session context."""
        sess = self.get_or_create_session(session_id)
        tracker = self.trackers.setdefault(sess.session_id, ScreenStateTracker(sess.session_id))

        # Auto-pull from live ADB device if no hierarchy was supplied
        if not ui_hierarchy:
            live_nodes, live_pkg = self._try_pull_live_adb_screen()
            if live_nodes:
                ui_hierarchy = live_nodes
            if not package_name and live_pkg:
                package_name = live_pkg

        context = self.analyzer.process_screen(
            ui_hierarchy=ui_hierarchy,
            package_name=package_name,
            app_name=app_name,
            screenshot_bytes=screenshot_bytes,
            width=width,
            height=height,
            orientation=orientation
        )

        sess.previous_context = sess.current_context
        sess.current_context = context
        sess.screen_id = context.screen_id
        sess.status = "analyzed"
        tracker.record_transition(context)

        return context

    def answer_question(self, question: str, context: ScreenContext) -> Tuple[str, float]:
        """
        Answers natural language queries grounded in the current screen state (Sections 18, 19, 20).
        """
        q = (question or "").lower().strip()
        app_label = context.app_name or context.package_name or "this application"

        # 1. "What app am I using?" / "What app is this?"
        if any(kw in q for kw in ["what app", "which app", "name of app", "app name"]):
            return f"You are currently using {app_label} (package: {context.package_name or 'unknown'}).", 0.98

        # 2. "Read the screen" / "What does this page say?"
        if any(kw in q for kw in ["read the screen", "read screen", "read this page", "what does this page say"]):
            reading = TextDetector.extract_structured_reading(context)
            return reading, 0.95

        # 3. "Where is the search button?" / "Where is X?"
        if "where is" in q or "find the" in q:
            ground_res = self.grounding_engine.ground(question, context)
            if ground_res.selected_element:
                el = ground_res.selected_element
                desc = el.text or el.content_description or el.type
                coords = ground_res.target_coordinates
                coord_str = f"at screen coordinates ({coords[0]}, {coords[1]})" if coords else ""
                pos_hint = "near the top" if el.top < context.height * 0.3 else ("near the bottom" if el.top > context.height * 0.7 else "in the middle of the screen")
                return f"The {desc} is located {pos_hint} {coord_str}.", ground_res.confidence
            else:
                return "I could not locate that element on the current screen.", 0.65

        # 4. "How many items are visible?"
        if "how many" in q and any(kw in q for kw in ["items", "elements", "results", "buttons"]):
            interactive = [el for el in context.elements if el.clickable or el.type in ["button", "card"]]
            return f"There are {len(interactive)} interactive items and {len(context.elements)} total elements visible on this screen.", 0.92

        # 5. "What changed?" / "Did the search work?"
        if "what changed" in q:
            return "Please use screen comparison to inspect recent transitions.", 0.80

        # 6. Default: Screen Summarization (Section 20)
        buttons = [el.text or el.content_description for el in context.elements if (el.clickable or el.type == "button") and (el.text or el.content_description)]
        summary_lines = [
            f"Application: {app_label}",
            f"Current State: {context.screen_state}",
        ]
        if context.visible_text:
            content_preview = ", ".join(context.visible_text[:6])
            summary_lines.append(f"Visible Content: {content_preview}")
        if buttons:
            summary_lines.append(f"Interactive Options: {', '.join(buttons[:6])}")

        return "\n".join(summary_lines), 0.94

    def analyze(self, request: AnalyzeScreenRequest) -> AnalyzeScreenResponse:
        """Full screen analysis and Q&A endpoint handler."""
        sess = self.get_or_create_session(request.session_id, request.user_id)

        if request.screen_context:
            context = request.screen_context
            sess.current_context = context
        elif request.ui_hierarchy or request.package_name:
            context = self.ingest_screen(
                session_id=sess.session_id,
                ui_hierarchy=request.ui_hierarchy,
                package_name=request.package_name,
                app_name=request.app_name,
                width=request.width,
                height=request.height,
                orientation=request.orientation
            )
        elif sess.current_context and sess.current_context.package_name:
            context = sess.current_context
        else:
            context = self.ingest_screen(
                session_id=sess.session_id,
                ui_hierarchy=request.ui_hierarchy,
                package_name=request.package_name,
                app_name=request.app_name,
                width=request.width,
                height=request.height,
                orientation=request.orientation
            )

        q = request.question or "What is on my screen?"
        answer, confidence = self.answer_question(q, context)

        return AnalyzeScreenResponse(
            session_id=sess.session_id,
            screen_id=context.screen_id,
            answer=answer,
            screen_state=context.screen_state,
            confidence=confidence,
            elements=context.elements,
            visible_text=context.visible_text,
            app_name=context.app_name,
            package_name=context.package_name,
            is_sensitive=context.is_sensitive,
            redacted_fields=context.redacted_fields
        )

    def ground(self, request: GroundElementRequest) -> GroundElementResponse:
        """Grounds a natural language query into a target UIElement and validates action safety."""
        sess = self.get_or_create_session(request.session_id, request.user_id)
        context = request.screen_context or sess.current_context

        if not context:
            return GroundElementResponse(
                session_id=sess.session_id,
                query=request.query,
                confidence=0.0,
                clarification_needed=False,
                clarification_prompt="No active screen context found to ground against."
            )

        ground_res = self.grounding_engine.ground(request.query, context, request.action_type)

        # Validate action safety and permissions (Section 30 & 31)
        if ground_res.action:
            allowed, reason = VisionPermissionManager.validate_action(
                ground_res.action, ground_res.selected_element
            )
            if not allowed:
                # Block automatic execution if confidence is low or action is risky without confirmation
                if "blocked" in reason.lower():
                    ground_res.action = None
                    ground_res.clarification_needed = True
                    ground_res.clarification_prompt = reason

        return ground_res

    def compare(self, request: CompareScreenRequest) -> CompareScreenResponse:
        """Compares previous and current screen snapshots to report changes."""
        sess = self.get_or_create_session(request.session_id, request.user_id)
        prev = request.previous_context or sess.previous_context
        curr = request.current_context or sess.current_context

        if not curr:
            return CompareScreenResponse(
                session_id=sess.session_id,
                changed=False,
                summary="Current screen context unavailable for comparison.",
                confidence=0.0
            )

        diff = ScreenDiffEngine.compare(prev, curr)
        return CompareScreenResponse(
            session_id=sess.session_id,
            changed=diff.changed,
            summary=diff.summary,
            state_transition=diff.state_transition,
            added_element_count=len(diff.added_elements),
            removed_element_count=len(diff.removed_elements),
            confidence=diff.confidence
        )

    def verify_action_result(
        self,
        action: VisualAction,
        previous_context: Optional[ScreenContext],
        current_context: ScreenContext,
        expected_state: Optional[str] = None
    ) -> Tuple[bool, str]:
        """
        Verifies if an action on screen succeeded (Section 22).
        Checks whether screen changed and expected state appeared.
        """
        if not previous_context:
            return True, "Initial screen state observed."

        diff = ScreenDiffEngine.compare(previous_context, current_context)
        if not diff.changed:
            return False, "Screen did not change after action execution."

        if expected_state and current_context.screen_state != expected_state:
            return False, f"Expected state '{expected_state}' but reached '{current_context.screen_state}'."

        return True, f"Action verified successfully: {diff.summary}"


# Singleton instance
stone_vision_service = StoneVisionService()
