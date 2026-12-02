import pytest
from app.ai.intent import RuleBasedIntentDetector
from app.agents.macos.device_control import MacOSDeviceController
from app.tools.device_tools import (
    WifiControlTool, BluetoothControlTool, VolumeControlTool,
    BrightnessControlTool, DarkModeControlTool, DevicePowerTool, DeviceOverviewTool
)


def test_device_control_intent_detection():
    # Wi-Fi (including user's phonetic 'wife' typo!)
    res_wifi1 = RuleBasedIntentDetector.detect("turn on wifi")
    assert res_wifi1 is not None
    assert res_wifi1.tool_name == "wifi_control"
    assert res_wifi1.parameters.get("action") == "on"

    res_wifi2 = RuleBasedIntentDetector.detect("wife off")
    assert res_wifi2 is not None
    assert res_wifi2.tool_name == "wifi_control"
    assert res_wifi2.parameters.get("action") == "off"

    res_wifi3 = RuleBasedIntentDetector.detect("check wifi status")
    assert res_wifi3 is not None
    assert res_wifi3.tool_name == "wifi_control"

    res_wifi4 = RuleBasedIntentDetector.detect("wife of on")
    assert res_wifi4 is not None
    assert res_wifi4.tool_name == "wifi_control"

    res_wifi5 = RuleBasedIntentDetector.detect("wife status")
    assert res_wifi5 is not None
    assert res_wifi5.tool_name == "wifi_control"

    # Bluetooth
    res_bt1 = RuleBasedIntentDetector.detect("turn on bluetooth")
    assert res_bt1 is not None
    assert res_bt1.tool_name == "bluetooth_control"
    assert res_bt1.parameters.get("action") == "on"

    res_bt2 = RuleBasedIntentDetector.detect("bluetooth off")
    assert res_bt2 is not None
    assert res_bt2.tool_name == "bluetooth_control"
    assert res_bt2.parameters.get("action") == "off"

    # Volume
    res_vol1 = RuleBasedIntentDetector.detect("set volume to 75")
    assert res_vol1 is not None
    assert res_vol1.tool_name == "volume_control"
    assert res_vol1.parameters.get("level") == "75"

    res_vol2 = RuleBasedIntentDetector.detect("volume up")
    assert res_vol2 is not None
    assert res_vol2.tool_name == "volume_control"
    assert res_vol2.parameters.get("action") == "up"

    res_vol3 = RuleBasedIntentDetector.detect("mute volume")
    assert res_vol3 is not None
    assert res_vol3.tool_name == "volume_control"
    assert res_vol3.parameters.get("action") == "mute"

    # Brightness
    res_bright1 = RuleBasedIntentDetector.detect("set brightness to 80")
    assert res_bright1 is not None
    assert res_bright1.tool_name == "brightness_control"
    assert res_bright1.parameters.get("level") == "80"

    res_bright2 = RuleBasedIntentDetector.detect("brightness up")
    assert res_bright2 is not None
    assert res_bright2.tool_name == "brightness_control"
    assert res_bright2.parameters.get("action") == "up"

    # Dark Mode
    res_dm1 = RuleBasedIntentDetector.detect("turn on dark mode")
    assert res_dm1 is not None
    assert res_dm1.tool_name == "dark_mode_control"
    assert res_dm1.parameters.get("action") == "on"

    res_dm2 = RuleBasedIntentDetector.detect("toggle dark mode")
    assert res_dm2 is not None
    assert res_dm2.tool_name == "dark_mode_control"
    assert res_dm2.parameters.get("action") == "toggle"

    # Power Controls
    res_pow1 = RuleBasedIntentDetector.detect("lock screen")
    assert res_pow1 is not None
    assert res_pow1.tool_name == "device_power"
    assert res_pow1.parameters.get("action") == "lock"

    res_pow2 = RuleBasedIntentDetector.detect("put device to sleep")
    assert res_pow2 is not None
    assert res_pow2.tool_name == "device_power"
    assert res_pow2.parameters.get("action") == "sleep"

    res_pow3 = RuleBasedIntentDetector.detect("turn off screen")
    assert res_pow3 is not None
    assert res_pow3.tool_name == "device_power"
    assert res_pow3.parameters.get("action") == "display_sleep"

    # Device Overview
    res_ov = RuleBasedIntentDetector.detect("device status")
    assert res_ov is not None
    assert res_ov.tool_name == "device_overview"


def test_device_controller_queries():
    # Wi-Fi status query
    wifi = MacOSDeviceController.wifi_control("status")
    assert wifi["success"] is True
    assert "state" in wifi
    assert "interface" in wifi

    # Bluetooth status query
    bt = MacOSDeviceController.bluetooth_control("status")
    assert bt["success"] is True
    assert "state" in bt

    # Volume query
    vol = MacOSDeviceController.volume_control("get")
    assert vol["success"] is True
    assert "level" in vol
    assert "muted" in vol

    # Brightness query
    bright = MacOSDeviceController.brightness_control("get")
    assert bright["success"] is True
    assert "brightness" in bright

    # Dark mode status query
    dark = MacOSDeviceController.dark_mode_control("status")
    assert dark["success"] is True
    assert "dark_mode" in dark

    # Full device overview
    overview = MacOSDeviceController.get_device_overview()
    assert overview["success"] is True
    assert "wifi" in overview
    assert "bluetooth" in overview
    assert "volume" in overview
    assert "brightness" in overview
    assert "battery" in overview
