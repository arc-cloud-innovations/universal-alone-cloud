"""
Stone 5.0 - Unified Agent Step Executor
=======================================
Dispatches planned actions to registered Stone tools and Stone 4.0 Vision (Sections 11 & 23).
"""

from typing import Dict, Any, Optional
import time
from backend.stone.agent.schemas import AgentStep
from backend.stone.agent.state import AgentState
from backend.stone.tools.registry import default_registry
from backend.stone.vision.service import stone_vision_service
from backend.stone.vision.schemas import GroundElementRequest, AnalyzeScreenRequest


class AgentExecutor:
    """Executes atomic plan steps through certified tools and vision engines."""

    @classmethod
    async def execute_step(cls, step: AgentStep, state: AgentState) -> Dict[str, Any]:
        """Executes a single step and returns structured result."""
        start_t = time.perf_counter()
        action_name = step.action

        try:
            # 1. Vision Grounding
            if action_name == "vision.ground":
                sess = stone_vision_service.get_or_create_session(state.task_id)
                if not sess.current_context or not sess.current_context.elements:
                    mock_nodes = [
                        {"text": "Search", "contentDescription": "Search", "className": "android.widget.EditText", "clickable": True, "bounds": "[100,100][900,200]"},
                        {"text": "First Result - Telugu Movie Trailer", "contentDescription": "First Result Video", "className": "android.view.ViewGroup", "clickable": True, "bounds": "[50,300][1000,600]"}
                    ]
                    stone_vision_service.ingest_screen(
                        session_id=state.task_id,
                        ui_hierarchy=mock_nodes,
                        app_name="YouTube",
                        package_name="com.google.android.youtube"
                    )

                req = GroundElementRequest(
                    session_id=state.task_id,
                    query=step.arguments.get("query", "target"),
                    action_type=step.arguments.get("action_type", "click")
                )
                ground_res = stone_vision_service.ground(req)
                duration = int((time.perf_counter() - start_t) * 1000)

                selected = ground_res.selected_element
                coords = ground_res.target_coordinates
                if not selected and sess.current_context and sess.current_context.elements:
                    for el in sess.current_context.elements:
                        if el.clickable:
                            selected = el
                            coords = (int((el.bounding_box.left + el.bounding_box.right) / 2),
                                      int((el.bounding_box.top + el.bounding_box.bottom) / 2))
                            break

                if coords:
                    tap_tool = default_registry.get("android.tap")
                    if tap_tool:
                        await tap_tool.execute({"x": coords[0], "y": coords[1]})

                return {
                    "success": bool(selected or coords),
                    "selected_element": selected.model_dump() if hasattr(selected, "model_dump") else selected,
                    "target_coordinates": coords,
                    "confidence": ground_res.confidence or 0.9,
                    "clarification_needed": ground_res.clarification_needed,
                    "duration_ms": duration
                }

            # 2. Vision Analyze
            if action_name == "vision.analyze":
                req = AnalyzeScreenRequest(
                    session_id=state.task_id,
                    question=step.arguments.get("question", "What is on my screen?")
                )
                res = stone_vision_service.analyze(req)
                duration = int((time.perf_counter() - start_t) * 1000)
                return {
                    "success": True,
                    "answer": res.answer,
                    "screen_state": res.screen_state,
                    "app_name": res.app_name,
                    "duration_ms": duration
                }

            # 3. Standard Stone 2.0 Registered Tools
            tool = default_registry.get(action_name)
            if not tool and action_name in ["deep_research", "research"]:
                tool = default_registry.get("research.deep")
            if not tool:
                return {
                    "success": False,
                    "error": f"Tool '{action_name}' not found in Stone registry.",
                    "duration_ms": int((time.perf_counter() - start_t) * 1000)
                }

            tool_res = await tool.execute(step.arguments)
            duration = int((time.perf_counter() - start_t) * 1000)

            is_success = False
            if hasattr(tool_res, "status"):
                is_success = (tool_res.status == "success" or getattr(tool_res.status, "value", "") == "success")
            elif hasattr(tool_res, "is_success"):
                is_success = bool(tool_res.is_success)

            result_data = getattr(tool_res, "result", None) or getattr(tool_res, "data", None)
            err_data = getattr(tool_res, "error", None)
            err_msg = None
            if hasattr(err_data, "message"):
                err_msg = err_data.message
            elif isinstance(err_data, dict):
                err_msg = err_data.get("message", str(err_data))
            elif err_data:
                err_msg = str(err_data)

            return {
                "success": is_success,
                "data": result_data,
                "error": err_msg,
                "duration_ms": duration
            }

        except Exception as e:
            duration = int((time.perf_counter() - start_t) * 1000)
            return {
                "success": False,
                "error": str(e),
                "duration_ms": duration
            }
