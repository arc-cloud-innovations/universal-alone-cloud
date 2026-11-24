from typing import Dict, Any, List
from app.tools.base import Tool
from app.agents.base_agent import BaseAgent
from app.system.system_context import Capability
from app.utils.helpers import format_bytes


class GetRamTool(Tool):
    @property
    def name(self) -> str:
        return "get_ram"

    @property
    def description(self) -> str:
        return "Returns detailed information about system RAM, including total, used, available, and percentage."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        mem = ctx.memory
        return {
            "success": True,
            "total": format_bytes(mem.total_bytes),
            "used": format_bytes(mem.used_bytes),
            "available": format_bytes(mem.available_bytes),
            "percent": f"{mem.usage_percent:.1f}%",
            "message": f"You are currently using {mem.usage_percent:.1f}% of RAM ({format_bytes(mem.used_bytes)} used of {format_bytes(mem.total_bytes)})."
        }


class GetSystemInfoTool(Tool):
    @property
    def name(self) -> str:
        return "get_system_info"

    @property
    def description(self) -> str:
        return "Returns a comprehensive overview of the host OS, CPU, memory, hostname, and storage."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        return {
            "success": True,
            "os": f"{ctx.os.name} {ctx.os.version} ({ctx.os.architecture})",
            "device": f"{ctx.device.model} ({ctx.device.hostname})",
            "cpu": f"{ctx.cpu.name} ({ctx.cpu.cores} cores)",
            "memory": f"{format_bytes(ctx.memory.used_bytes)} / {format_bytes(ctx.memory.total_bytes)} ({ctx.memory.usage_percent:.1f}%)",
            "storage_free": format_bytes(ctx.storage.free_bytes),
            "network_ip": ctx.network.primary_ip or "Unknown",
            "message": f"Running {ctx.os.name} {ctx.os.version} on {ctx.device.model}. CPU: {ctx.cpu.name}. RAM: {ctx.memory.usage_percent:.1f}% in use."
        }


class GetCpuUsageTool(Tool):
    @property
    def name(self) -> str:
        return "get_cpu_usage"

    @property
    def description(self) -> str:
        return "Returns the current CPU usage percentage and core counts."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        return {
            "success": True,
            "cores": ctx.cpu.cores,
            "usage_percent": f"{ctx.cpu.usage_percent:.1f}%",
            "message": f"CPU usage is {ctx.cpu.usage_percent:.1f}% across {ctx.cpu.cores} cores."
        }


class GetStorageTool(Tool):
    @property
    def name(self) -> str:
        return "get_storage"

    @property
    def description(self) -> str:
        return "Returns information about disk storage, total capacity, used, and free space."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return [Capability.FILESYSTEM.value]

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        storage = ctx.storage
        if not storage.disks:
            return {"success": True, "message": "No disk storage devices inspected."}
        primary = storage.disks[0]
        return {
            "success": True,
            "total": format_bytes(primary.total_bytes),
            "used": format_bytes(primary.used_bytes),
            "free": format_bytes(primary.free_bytes),
            "percent": f"{primary.usage_percent:.1f}%",
            "message": f"Storage is {primary.usage_percent:.1f}% used ({format_bytes(primary.free_bytes)} free of {format_bytes(primary.total_bytes)})."
        }


class GetBatteryStatusTool(Tool):
    @property
    def name(self) -> str:
        return "get_battery_status"

    @property
    def description(self) -> str:
        return "Returns the battery percentage and charging status if available."

    @property
    def parameters(self) -> Dict[str, Any]:
        return {"type": "object", "properties": {}, "required": []}

    @property
    def required_capabilities(self) -> List[str]:
        return []

    def execute(self, agent: BaseAgent, **kwargs: Any) -> Dict[str, Any]:
        ctx = agent.get_system_context()
        bat = ctx.battery
        if not bat.has_battery:
            return {"success": True, "has_battery": False, "message": "No battery detected (Desktop power source)."}
        status = "charging" if bat.is_charging else "on battery"
        return {
            "success": True,
            "has_battery": True,
            "percentage": f"{bat.percentage}%",
            "is_charging": bat.is_charging,
            "message": f"Battery is at {bat.percentage}%, currently {status}."
        }
