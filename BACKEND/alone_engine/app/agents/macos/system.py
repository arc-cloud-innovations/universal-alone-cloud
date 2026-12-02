import os
import platform
import subprocess
import psutil
from typing import Dict, Any, List
from app.system.system_context import (
    OSContext, DeviceContext, CPUContext, GPUContext, MemoryContext,
    StorageContext, DiskInfo, BatteryContext
)
from app.utils.logger import get_logger

logger = get_logger("agent.macos.system")


class MacOSSystemScanner:
    """Collects hardware and OS metrics on macOS (Darwin)."""

    @staticmethod
    def get_os_context() -> OSContext:
        ver, _, arch = platform.mac_ver()
        build = "Unknown"
        try:
            res = subprocess.run(["sw_vers", "-buildVersion"], capture_output=True, text=True, timeout=2)
            if res.returncode == 0:
                build = res.stdout.strip()
        except Exception:
            pass
        return OSContext(
            name="macOS",
            version=ver or platform.release(),
            architecture=platform.machine(),
            build=build
        )

    @staticmethod
    def get_device_context() -> DeviceContext:
        model = "Apple Silicon / Mac"
        try:
            res = subprocess.run(["sysctl", "-n", "hw.model"], capture_output=True, text=True, timeout=2)
            if res.returncode == 0:
                model = res.stdout.strip()
        except Exception:
            pass
        return DeviceContext(
            manufacturer="Apple Inc.",
            model=model,
            hostname=platform.node()
        )

    @staticmethod
    def get_cpu_context() -> CPUContext:
        name = platform.processor() or "Apple Silicon"
        try:
            res = subprocess.run(["sysctl", "-n", "machdep.cpu.brand_string"], capture_output=True, text=True, timeout=2)
            if res.returncode == 0 and res.stdout.strip():
                name = res.stdout.strip()
        except Exception:
            pass
        cores = psutil.cpu_count(logical=True) or 1
        usage = psutil.cpu_percent(interval=0.1)
        return CPUContext(name=name, cores=cores, usage_percent=usage)

    @staticmethod
    def get_gpu_context() -> GPUContext:
        name = "Apple Integrated GPU"
        try:
            res = subprocess.run(
                ["system_profiler", "SPDisplaysDataType"],
                capture_output=True, text=True, timeout=3
            )
            for line in res.stdout.splitlines():
                if "Chipset Model:" in line:
                    name = line.split("Chipset Model:", 1)[1].strip()
                    break
        except Exception:
            pass
        return GPUContext(name=name, usage_percent=None)

    @staticmethod
    def get_memory_context() -> MemoryContext:
        vm = psutil.virtual_memory()
        return MemoryContext(
            total_bytes=vm.total,
            used_bytes=vm.used,
            available_bytes=vm.available,
            usage_percent=vm.percent
        )

    @staticmethod
    def get_storage_context() -> StorageContext:
        disks: List[DiskInfo] = []
        total = used = free = 0
        for part in psutil.disk_partitions(all=False):
            try:
                usage = psutil.disk_usage(part.mountpoint)
                total += usage.total
                used += usage.used
                free += usage.free
                disks.append(
                    DiskInfo(
                        device=part.device,
                        mountpoint=part.mountpoint,
                        filesystem=part.fstype,
                        total_bytes=usage.total,
                        used_bytes=usage.used,
                        free_bytes=usage.free,
                        usage_percent=usage.percent
                    )
                )
            except (PermissionError, OSError):
                continue
        return StorageContext(disks=disks, total_bytes=total, used_bytes=used, free_bytes=free)

    @staticmethod
    def get_battery_context() -> BatteryContext:
        try:
            sensors = psutil.sensors_battery()
            if sensors is not None:
                return BatteryContext(
                    has_battery=True,
                    percentage=sensors.percent,
                    is_charging=sensors.power_plugged
                )
        except Exception:
            pass
        return BatteryContext(has_battery=False, percentage=None, is_charging=None)
