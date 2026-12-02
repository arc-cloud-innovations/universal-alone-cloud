import platform
import psutil
from typing import Dict, Any, List
from app.system.system_context import (
    OSContext, DeviceContext, CPUContext, GPUContext, MemoryContext,
    StorageContext, DiskInfo, BatteryContext
)


class WindowsSystemScanner:
    """Collects system context metrics on Windows."""

    @staticmethod
    def get_os_context() -> OSContext:
        return OSContext(
            name="Windows",
            version=platform.version(),
            architecture=platform.machine(),
            build=platform.release()
        )

    @staticmethod
    def get_device_context() -> DeviceContext:
        return DeviceContext(
            manufacturer="PC Manufacturer",
            model="Windows PC",
            hostname=platform.node()
        )

    @staticmethod
    def get_cpu_context() -> CPUContext:
        cores = psutil.cpu_count(logical=True) or 1
        usage = psutil.cpu_percent(interval=0.1)
        return CPUContext(name=platform.processor() or "x86_64 CPU", cores=cores, usage_percent=usage)

    @staticmethod
    def get_gpu_context() -> GPUContext:
        return GPUContext(name="Dedicated / Integrated GPU", usage_percent=None)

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
            except Exception:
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
