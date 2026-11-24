import pytest
from app.system.system_context import Capability, PermissionStatus
from app.security.permission_manager import PermissionManager
from app.security.confirmation import ConfirmationManager
from app.security.capability_manager import CapabilityManager


def test_capability_manager_denial():
    perms = {
        Capability.CAMERA.value: PermissionStatus.DENIED,
        Capability.FILESYSTEM.value: PermissionStatus.GRANTED
    }
    perm_mgr = PermissionManager(perms)
    conf_mgr = ConfirmationManager(interactive_handler=lambda _: False)
    cap_mgr = CapabilityManager(perm_mgr, conf_mgr)

    # Denied capability test
    allowed, reason = cap_mgr.validate_action(
        tool_name="access_camera",
        required_capabilities=[Capability.CAMERA.value],
        params={}
    )
    assert allowed is False
    assert "DENIED" in reason

    # Granted capability test
    allowed, reason = cap_mgr.validate_action(
        tool_name="get_ram",
        required_capabilities=[Capability.FILESYSTEM.value],
        params={}
    )
    assert allowed is True
