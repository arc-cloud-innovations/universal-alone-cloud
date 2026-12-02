"""
ALONE Device Control Engine - macOS Platform Implementation
Controls hardware and OS settings: Wi-Fi, Bluetooth, Audio Volume, Display Brightness,
Dark Mode, and Power operations (lock, sleep, restart, shutdown).
"""

import subprocess
import ctypes
import re
from typing import Dict, Any, Optional
from app.utils.logger import get_logger

logger = get_logger("agents.macos.device_control")


class MacOSDeviceController:
    """Manages low-level macOS hardware, networking, audio, display, and power controls."""

    _cached_wifi_port: Optional[str] = None

    @classmethod
    def get_wifi_interface(cls) -> str:
        """Discovers the hardware network port for Wi-Fi (typically 'en0')."""
        if cls._cached_wifi_port:
            return cls._cached_wifi_port
        try:
            cmd = "networksetup -listallhardwareports | awk '/Wi-Fi|AirPort/{getline; print $2}'"
            res = subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=3)
            port = res.stdout.strip()
            if port:
                cls._cached_wifi_port = port
                return port
        except Exception as e:
            logger.warning(f"Error detecting Wi-Fi interface port: {e}")
        cls._cached_wifi_port = "en0"
        return "en0"

    # =========================================================================
    # 1. Wi-Fi Control
    # =========================================================================

    @classmethod
    def wifi_control(cls, action: str = "status", state: Optional[str] = None) -> Dict[str, Any]:
        """Manages Wi-Fi power state and status on macOS."""
        port = cls.get_wifi_interface()
        clean_action = (state or action).strip().lower()

        try:
            if clean_action in ["on", "enable", "turn_on"]:
                res = subprocess.run(["networksetup", "-setairportpower", port, "on"], capture_output=True, text=True, timeout=5)
                if res.returncode == 0:
                    return {"success": True, "state": "on", "interface": port, "message": "Wi-Fi is now turned on."}
                return {"success": False, "message": f"Failed to turn on Wi-Fi: {res.stderr.strip()}"}

            elif clean_action in ["off", "disable", "turn_off"]:
                res = subprocess.run(["networksetup", "-setairportpower", port, "off"], capture_output=True, text=True, timeout=5)
                if res.returncode == 0:
                    return {"success": True, "state": "off", "interface": port, "message": "Wi-Fi is now turned off."}
                return {"success": False, "message": f"Failed to turn off Wi-Fi: {res.stderr.strip()}"}

            elif clean_action in ["toggle"]:
                current = cls.wifi_control(action="status")
                target = "off" if current.get("state") == "on" else "on"
                return cls.wifi_control(action=target)

            else:
                # Status query
                res = subprocess.run(["networksetup", "-getairportpower", port], capture_output=True, text=True, timeout=4)
                output = res.stdout.strip()
                is_on = "On" in output
                
                # Check connected SSID if on
                network_name = ""
                if is_on:
                    try:
                        net_res = subprocess.run(["networksetup", "-getairportnetwork", port], capture_output=True, text=True, timeout=3)
                        net_out = net_res.stdout.strip()
                        if "Current Wi-Fi Network:" in net_out:
                            network_name = net_out.split(":", 1)[1].strip()
                    except Exception:
                        pass

                net_info = f" connected to '{network_name}'" if network_name else ""
                return {
                    "success": True,
                    "state": "on" if is_on else "off",
                    "interface": port,
                    "network": network_name,
                    "message": f"Wi-Fi is currently {'ON' + net_info if is_on else 'OFF'}."
                }
        except Exception as e:
            return {"success": False, "message": f"Wi-Fi control error: {str(e)}"}

    # =========================================================================
    # 2. Bluetooth Control
    # =========================================================================

    @classmethod
    def bluetooth_control(cls, action: str = "status", state: Optional[str] = None) -> Dict[str, Any]:
        """Manages Bluetooth power state via native IOBluetooth framework."""
        clean_action = (state or action).strip().lower()

        try:
            iobt = ctypes.cdll.LoadLibrary('/System/Library/Frameworks/IOBluetooth.framework/IOBluetooth')
            iobt.IOBluetoothPreferenceGetControllerPowerState.restype = ctypes.c_int
            iobt.IOBluetoothPreferenceSetControllerPowerState.argtypes = [ctypes.c_int]

            current_power = iobt.IOBluetoothPreferenceGetControllerPowerState()
            is_on = (current_power == 1)

            if clean_action in ["on", "enable", "turn_on"]:
                iobt.IOBluetoothPreferenceSetControllerPowerState(1)
                return {"success": True, "state": "on", "message": "Bluetooth is now turned on."}

            elif clean_action in ["off", "disable", "turn_off"]:
                iobt.IOBluetoothPreferenceSetControllerPowerState(0)
                return {"success": True, "state": "off", "message": "Bluetooth is now turned off."}

            elif clean_action in ["toggle"]:
                target_state = 0 if is_on else 1
                iobt.IOBluetoothPreferenceSetControllerPowerState(target_state)
                new_state = "off" if target_state == 0 else "on"
                return {"success": True, "state": new_state, "message": f"Bluetooth has been toggled {new_state}."}

            else:
                return {
                    "success": True,
                    "state": "on" if is_on else "off",
                    "message": f"Bluetooth is currently {'ON' if is_on else 'OFF'}."
                }
        except Exception as e:
            return {"success": False, "message": f"Bluetooth control error: {str(e)}"}

    # =========================================================================
    # 3. Audio & Volume Control
    # =========================================================================

    @classmethod
    def volume_control(cls, action: str = "get", level: Optional[int] = None) -> Dict[str, Any]:
        """Controls system speaker volume, mute, unmute, and levels on macOS."""
        clean_action = action.strip().lower()

        try:
            if clean_action in ["set", "change"] and level is not None:
                val = max(0, min(100, int(level)))
                script = f'set volume output volume {val}'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "level": val, "muted": False, "message": f"Volume set to {val}%."}

            elif clean_action in ["up", "increase", "raise"]:
                current = cls.volume_control(action="get")
                curr_level = current.get("level", 50)
                new_level = min(100, curr_level + (int(level) if level else 10))
                script = f'set volume output volume {new_level}'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "level": new_level, "muted": False, "message": f"Volume increased to {new_level}%."}

            elif clean_action in ["down", "decrease", "lower"]:
                current = cls.volume_control(action="get")
                curr_level = current.get("level", 50)
                new_level = max(0, curr_level - (int(level) if level else 10))
                script = f'set volume output volume {new_level}'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "level": new_level, "muted": False, "message": f"Volume decreased to {new_level}%."}

            elif clean_action in ["mute"]:
                script = 'set volume output muted true'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "muted": True, "message": "Volume muted."}

            elif clean_action in ["unmute"]:
                script = 'set volume output muted false'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                current = cls.volume_control(action="get")
                return {"success": True, "muted": False, "level": current.get("level"), "message": f"Volume unmuted (currently {current.get('level')}%)."}

            elif clean_action in ["toggle_mute"]:
                current = cls.volume_control(action="get")
                target_mute = "false" if current.get("muted") else "true"
                script = f'set volume output muted {target_mute}'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                is_muted = (target_mute == "true")
                return {"success": True, "muted": is_muted, "message": f"Volume is now {'muted' if is_muted else 'unmuted'}."}

            else:
                # Get volume settings
                res = subprocess.run(["osascript", "-e", "get volume settings"], capture_output=True, text=True, timeout=3)
                output = res.stdout.strip()
                vol_match = re.search(r"output volume:(\d+)", output)
                mute_match = re.search(r"output muted:(true|false)", output)
                vol = int(vol_match.group(1)) if vol_match else 50
                is_muted = (mute_match.group(1) == "true") if mute_match else False
                status_str = "Muted" if is_muted else f"{vol}%"
                return {
                    "success": True,
                    "level": vol,
                    "muted": is_muted,
                    "message": f"Current system volume: {status_str}."
                }
        except Exception as e:
            return {"success": False, "message": f"Volume control error: {str(e)}"}

    # =========================================================================
    # 4. Display Brightness Control
    # =========================================================================

    @classmethod
    def brightness_control(cls, action: str = "get", level: Optional[int] = None) -> Dict[str, Any]:
        """Controls macOS display backlight brightness natively via CoreDisplay."""
        clean_action = action.strip().lower()

        try:
            cd = ctypes.cdll.LoadLibrary('/System/Library/Frameworks/CoreDisplay.framework/CoreDisplay')
            cd.CoreDisplay_Display_GetUserBrightness.restype = ctypes.c_double
            cd.CoreDisplay_Display_GetUserBrightness.argtypes = [ctypes.c_uint32]
            cd.CoreDisplay_Display_SetUserBrightness.argtypes = [ctypes.c_uint32, ctypes.c_double]

            curr_float = cd.CoreDisplay_Display_GetUserBrightness(1)
            curr_pct = int(round(curr_float * 100))

            if clean_action in ["set", "change"] and level is not None:
                val_pct = max(5, min(100, int(level)))
                cd.CoreDisplay_Display_SetUserBrightness(1, val_pct / 100.0)
                return {"success": True, "brightness": val_pct, "message": f"Display brightness set to {val_pct}%."}

            elif clean_action in ["up", "increase", "raise"]:
                delta = int(level) if level else 15
                new_pct = min(100, curr_pct + delta)
                cd.CoreDisplay_Display_SetUserBrightness(1, new_pct / 100.0)
                return {"success": True, "brightness": new_pct, "message": f"Brightness increased to {new_pct}%."}

            elif clean_action in ["down", "decrease", "lower"]:
                delta = int(level) if level else 15
                new_pct = max(10, curr_pct - delta)
                cd.CoreDisplay_Display_SetUserBrightness(1, new_pct / 100.0)
                return {"success": True, "brightness": new_pct, "message": f"Brightness decreased to {new_pct}%."}

            elif clean_action in ["max", "maximum", "full"]:
                cd.CoreDisplay_Display_SetUserBrightness(1, 1.0)
                return {"success": True, "brightness": 100, "message": "Display brightness set to maximum (100%)."}

            elif clean_action in ["min", "minimum"]:
                cd.CoreDisplay_Display_SetUserBrightness(1, 0.1)
                return {"success": True, "brightness": 10, "message": "Display brightness set to minimum (10%)."}

            else:
                return {
                    "success": True,
                    "brightness": curr_pct,
                    "message": f"Display brightness is at {curr_pct}%."
                }
        except Exception as e:
            return {"success": False, "message": f"Brightness control error: {str(e)}"}

    # =========================================================================
    # 5. Appearance & Dark Mode Control
    # =========================================================================

    @classmethod
    def dark_mode_control(cls, action: str = "toggle") -> Dict[str, Any]:
        """Toggles or sets Dark Mode / Light Mode appearance on macOS."""
        clean_action = action.strip().lower()

        try:
            if clean_action in ["on", "enable", "dark"]:
                script = 'tell application "System Events" to tell appearance preferences to set dark mode to true'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "dark_mode": True, "message": "Dark Mode enabled."}

            elif clean_action in ["off", "disable", "light"]:
                script = 'tell application "System Events" to tell appearance preferences to set dark mode to false'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                return {"success": True, "dark_mode": False, "message": "Light Mode enabled (Dark Mode off)."}

            elif clean_action in ["status", "get"]:
                res = subprocess.run(["osascript", "-e", 'tell application "System Events" to tell appearance preferences to return dark mode'], capture_output=True, text=True, timeout=3)
                is_dark = "true" in res.stdout.lower()
                return {"success": True, "dark_mode": is_dark, "message": f"System appearance is {'Dark Mode' if is_dark else 'Light Mode'}."}

            else:
                # Toggle
                script = 'tell application "System Events" to tell appearance preferences to set dark mode to not dark mode'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=3)
                res = subprocess.run(["osascript", "-e", 'tell application "System Events" to tell appearance preferences to return dark mode'], capture_output=True, text=True, timeout=3)
                is_dark = "true" in res.stdout.lower()
                return {"success": True, "dark_mode": is_dark, "message": f"Appearance toggled to {'Dark Mode' if is_dark else 'Light Mode'}."}
        except Exception as e:
            return {"success": False, "message": f"Dark mode control error: {str(e)}"}

    # =========================================================================
    # 6. Device Power & Session Controls (Lock, Sleep, Restart, Shutdown)
    # =========================================================================

    @classmethod
    def power_control(cls, action: str = "lock", force: bool = False) -> Dict[str, Any]:
        """Controls device power states: lock screen, sleep, display sleep, restart, shutdown."""
        clean_action = action.strip().lower()

        try:
            if clean_action in ["lock", "lock_screen", "lock_device"]:
                # macOS native lock screen: Command+Control+Q or CGSession suspend
                script = 'tell application "System Events" to key code 12 using {control down, command down}'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
                return {"success": True, "action": "lock", "message": "Device screen locked successfully."}

            elif clean_action in ["sleep", "sleep_device"]:
                # Puts Mac into sleep mode
                script = 'tell application "System Events" to sleep'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
                return {"success": True, "action": "sleep", "message": "Putting device to sleep."}

            elif clean_action in ["display_sleep", "screen_off", "turn_off_screen"]:
                subprocess.run(["pmset", "displaysleepnow"], capture_output=True, text=True, timeout=3)
                return {"success": True, "action": "display_sleep", "message": "Display turned off (display sleep)."}

            elif clean_action in ["restart", "reboot"]:
                script = 'tell application "System Events" to restart'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
                return {"success": True, "action": "restart", "message": "Initiating device restart."}

            elif clean_action in ["shutdown", "power_off", "turn_off"]:
                script = 'tell application "System Events" to shut down'
                subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=4)
                return {"success": True, "action": "shutdown", "message": "Initiating device shutdown / power off."}

            else:
                return {"success": False, "message": f"Unknown power action '{clean_action}'. Use lock, sleep, display_sleep, restart, or shutdown."}
        except Exception as e:
            return {"success": False, "message": f"Power control error: {str(e)}"}

    # =========================================================================
    # 7. Comprehensive Device Overview
    # =========================================================================

    @classmethod
    def get_device_overview(cls) -> Dict[str, Any]:
        """Aggregates a complete top-to-bottom telemetry report of all hardware settings."""
        wifi = cls.wifi_control("status")
        bt = cls.bluetooth_control("status")
        vol = cls.volume_control("get")
        bright = cls.brightness_control("get")
        dark = cls.dark_mode_control("status")

        # Battery status
        batt_pct = "AC Power"
        is_charging = False
        try:
            res_batt = subprocess.run(["pmset", "-g", "batt"], capture_output=True, text=True, timeout=3)
            m = re.search(r"(\d+)%", res_batt.stdout)
            if m:
                batt_pct = f"{m.group(1)}%"
            is_charging = "charging" in res_batt.stdout.lower() or "charged" in res_batt.stdout.lower()
        except Exception:
            pass

        return {
            "success": True,
            "wifi": {
                "state": wifi.get("state"),
                "network": wifi.get("network", "")
            },
            "bluetooth": {
                "state": bt.get("state")
            },
            "volume": {
                "level": vol.get("level"),
                "muted": vol.get("muted")
            },
            "brightness": {
                "level": bright.get("brightness")
            },
            "appearance": {
                "dark_mode": dark.get("dark_mode")
            },
            "battery": {
                "percentage": batt_pct,
                "is_charging": is_charging
            },
            "message": (
                f"Device Status: Wi-Fi: {wifi.get('state').upper()} ({wifi.get('network') or 'Not connected'}), "
                f"Bluetooth: {bt.get('state').upper()}, Volume: {vol.get('level')}%, "
                f"Brightness: {bright.get('brightness')}%, Appearance: {'Dark' if dark.get('dark_mode') else 'Light'} Mode, "
                f"Battery: {batt_pct}."
            )
        }
