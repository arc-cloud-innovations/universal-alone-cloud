import os
from typing import Dict, Any
from app.agents.base_agent import BaseAgent
from app.agents.macos.system import MacOSSystemScanner
from app.agents.macos.applications import MacOSApplicationController
from app.agents.macos.files import MacOSFileController
from app.agents.macos.terminal import MacOSTerminalController
from app.agents.macos.browser import MacOSBrowserController
from app.system.application_manager import ApplicationManager
from app.system.network_manager import NetworkManager
from app.system.process_manager import ProcessManager
from app.system.system_context import SystemContext, ApplicationsContext, Capability, PermissionStatus
from app.utils.logger import get_logger

logger = get_logger("agent.macos")


class MacOSAgent(BaseAgent):
    """Concrete Device Agent for macOS (Darwin)."""

    @property
    def platform_name(self) -> str:
        return "macOS"

    def get_system_context(self) -> SystemContext:
        """Assembles the complete system context snapshot for macOS."""
        os_ctx = MacOSSystemScanner.get_os_context()
        device_ctx = MacOSSystemScanner.get_device_context()
        cpu_ctx = MacOSSystemScanner.get_cpu_context()
        gpu_ctx = MacOSSystemScanner.get_gpu_context()
        mem_ctx = MacOSSystemScanner.get_memory_context()
        storage_ctx = MacOSSystemScanner.get_storage_context()
        net_ctx = NetworkManager.get_network_context()
        battery_ctx = MacOSSystemScanner.get_battery_context()

        installed_apps = ApplicationManager.get_installed_applications()
        running_apps = ApplicationManager.get_running_applications()
        apps_ctx = ApplicationsContext(
            installed=installed_apps,
            running=running_apps,
            launchable=installed_apps
        )

        processes = ProcessManager.get_running_processes(limit=30)
        capabilities = self.get_capabilities()
        permissions = self.get_permissions()

        return SystemContext(
            os=os_ctx,
            device=device_ctx,
            cpu=cpu_ctx,
            gpu=gpu_ctx,
            memory=mem_ctx,
            storage=storage_ctx,
            network=net_ctx,
            battery=battery_ctx,
            applications=apps_ctx,
            processes=processes,
            capabilities=capabilities,
            permissions=permissions
        )

    def execute_tool(self, tool_name: str, params: Dict[str, Any]) -> Dict[str, Any]:
        """Routes execution to macOS subsystem controllers."""
        logger.info(f"MacOSAgent executing '{tool_name}' with params: {params}")

        if tool_name == "open_app":
            return MacOSApplicationController.open_application(params.get("app_name", ""))
        elif tool_name == "close_app":
            return MacOSApplicationController.close_application(params.get("app_name", ""))
        elif tool_name == "browser_search":
            return MacOSBrowserController.search(
                query=params.get("query", ""),
                browser=params.get("browser", "Google Chrome"),
                engine=params.get("engine", "google")
            )
        elif tool_name == "open_url":
            return MacOSBrowserController.open_url(
                url=params.get("url", ""),
                browser=params.get("browser", "Google Chrome")
            )
        elif tool_name == "browser_control":
            return MacOSBrowserController.control(
                action=params.get("action", "new_tab"),
                browser=params.get("browser", "Google Chrome")
            )
        elif tool_name == "screen_scroll":
            return MacOSBrowserController.scroll(
                direction=params.get("direction", "down"),
                amount=params.get("amount", "normal"),
                browser=params.get("browser", "Google Chrome")
            )
        elif tool_name == "screen_click":
            return MacOSBrowserController.click_element(
                target=params.get("target", "first_video"),
                index=int(params.get("index", 1)),
                browser=params.get("browser", "Google Chrome")
            )
        elif tool_name == "media_control":
            return MacOSBrowserController.media_action(
                action=params.get("action", "toggle"),
                browser=params.get("browser", "Google Chrome")
            )
        elif tool_name == "window_control":
            return MacOSApplicationController.control_window(
                action=params.get("action", "focus"),
                app_name=params.get("app_name", "")
            )
        elif tool_name == "active_window_task":
            action = params.get("action", "search")
            if action in ["float_hud", "bottom_wave", "voice_bar"]:
                import subprocess, sys, os
                hud_path = os.path.join(os.path.dirname(os.path.dirname(os.path.dirname(__file__))), "system", "floating_hud.py")
                subprocess.Popen([sys.executable, hud_path])
                return {"success": True, "message": "Launched always-on-top JARVIS Voice Wave Dock at the bottom of the screen."}
            elif action == "search":
                return MacOSApplicationController.search_in_active_window(
                    query=params.get("query", ""),
                    app_name=params.get("app_name", "")
                )
            else:
                return MacOSApplicationController.execute_screen_action(
                    action=action,
                    text=params.get("query", ""),
                    app_name=params.get("app_name", "")
                )
        elif tool_name == "search_files":
            return MacOSFileController.search_files(
                query=params.get("query", ""),
                root_dir=params.get("root_dir", "~"),
                max_results=params.get("max_results", 15)
            )
        elif tool_name == "run_terminal":
            return MacOSTerminalController.run_command(
                command=params.get("command", ""),
                cwd=params.get("cwd", "."),
                timeout_seconds=params.get("timeout_seconds", 15)
            )
        elif tool_name == "wifi_control":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.wifi_control(
                action=params.get("action", "status"),
                state=params.get("state")
            )
        elif tool_name == "bluetooth_control":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.bluetooth_control(
                action=params.get("action", "status"),
                state=params.get("state")
            )
        elif tool_name == "volume_control":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.volume_control(
                action=params.get("action", "get"),
                level=params.get("level")
            )
        elif tool_name == "brightness_control":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.brightness_control(
                action=params.get("action", "get"),
                level=params.get("level")
            )
        elif tool_name == "dark_mode_control":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.dark_mode_control(
                action=params.get("action", "toggle")
            )
        elif tool_name == "device_power":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.power_control(
                action=params.get("action", "lock")
            )
        elif tool_name == "device_overview":
            from app.agents.macos.device_control import MacOSDeviceController
            return MacOSDeviceController.get_device_overview()
        elif tool_name == "marked_frame_control":
            from app.ui_control.marked_frames import MarkedFrameEngine
            return MarkedFrameEngine.click_or_open_frame(
                target_query=params.get("target", ""),
                user_command=params.get("command", "") or params.get("action", "click"),
                app_name=params.get("app_name", "")
            )
        elif tool_name == "mark_screen_tools":
            from app.ui_control.marked_frames import MarkedFrameEngine
            frames = MarkedFrameEngine.capture_and_mark_screen(
                app_name=params.get("app_name", "")
            )
            titles = [f"#{f.index}: {f.title} ({f.role})" for f in frames[:10]]
            more = f" and {len(frames) - 10} more" if len(frames) > 10 else ""
            return {
                "success": True,
                "count": len(frames),
                "frames": [f.model_dump() for f in frames],
                "message": f"Scanned and marked {len(frames)} tools/cards on screen: {', '.join(titles)}{more}."
            }
        elif tool_name == "notes_control":
            from app.agents.macos.notes import MacOSNotesController
            action = params.get("action", "create").lower()
            title = params.get("title", "") or params.get("name", "")
            content = params.get("content", "") or params.get("text", "") or params.get("body", "")
            query = params.get("query", "") or content or title
            checklist = params.get("checklist") or []
            folder = params.get("folder", "Notes")

            if action in ["create", "new_note", "new"]:
                return MacOSNotesController.create_note(title=title or "New Note", content=content, checklist=checklist, folder=folder)
            elif action in ["append", "write", "type"]:
                return MacOSNotesController.append_to_note(text=content or query, note_title=title if title else None)
            elif action in ["checklist", "todo"]:
                items = checklist or ([i.strip() for i in content.split(",") if i.strip()] if content else [])
                return MacOSNotesController.create_note(title=title or "To-Do Checklist", content="", checklist=items, folder=folder)
            elif action in ["search", "find"]:
                return MacOSNotesController.search_notes(query=query)
            elif action in ["read", "read_latest", "speak"]:
                return MacOSNotesController.read_latest_note()
            elif action in ["list", "all"]:
                return MacOSNotesController.list_notes()
            elif action in ["discover_tools", "tools", "screen_tools"]:
                return MacOSNotesController.discover_notes_screen_tools()
            else:
                return MacOSNotesController.create_note(title=title or query, content=content, folder=folder)
        else:
            return {
                "success": False,
                "message": f"Tool '{tool_name}' is not handled by MacOSAgent."
            }

    def get_capabilities(self) -> Dict[str, bool]:
        return {
            Capability.MICROPHONE.value: True,
            Capability.FILESYSTEM.value: True,
            Capability.TERMINAL.value: True,
            Capability.APPLICATION_CONTROL.value: True,
            Capability.SCREEN_CONTROL.value: True,
            Capability.KEYBOARD.value: True,
            Capability.MOUSE.value: True,
            Capability.NOTIFICATIONS.value: True,
            Capability.CAMERA.value: False
        }

    def get_permissions(self) -> Dict[str, PermissionStatus]:
        return {
            Capability.MICROPHONE.value: PermissionStatus.GRANTED,
            Capability.FILESYSTEM.value: PermissionStatus.GRANTED,
            Capability.TERMINAL.value: PermissionStatus.GRANTED,
            Capability.APPLICATION_CONTROL.value: PermissionStatus.GRANTED,
            Capability.SCREEN_CONTROL.value: PermissionStatus.GRANTED,
            Capability.KEYBOARD.value: PermissionStatus.GRANTED,
            Capability.MOUSE.value: PermissionStatus.GRANTED,
            Capability.NOTIFICATIONS.value: PermissionStatus.GRANTED,
            Capability.CAMERA.value: PermissionStatus.DENIED
        }

    def health_check(self) -> Dict[str, Any]:
        return {
            "status": "healthy",
            "platform": "macOS",
            "capabilities_count": len(self.get_capabilities()),
            "os": MacOSSystemScanner.get_os_context().model_dump()
        }
