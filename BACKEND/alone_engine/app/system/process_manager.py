import psutil
from typing import List
from app.system.system_context import ProcessInfo
from app.utils.logger import get_logger

logger = get_logger("process_manager")


class ProcessManager:
    """Manages process inspection and metrics gathering."""

    @staticmethod
    def get_running_processes(limit: int = 50) -> List[ProcessInfo]:
        processes: List[ProcessInfo] = []
        for proc in psutil.process_iter(['pid', 'name', 'cpu_percent', 'memory_percent']):
            try:
                info = proc.info
                processes.append(
                    ProcessInfo(
                        pid=info.get('pid') or 0,
                        name=info.get('name') or "Unknown",
                        cpu_percent=info.get('cpu_percent') or 0.0,
                        memory_percent=info.get('memory_percent') or 0.0
                    )
                )
            except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                continue
        # Sort by CPU usage descending
        processes.sort(key=lambda p: p.cpu_percent, reverse=True)
        return processes[:limit]

    @staticmethod
    def is_process_running(name: str) -> bool:
        lower_name = name.lower()
        for proc in psutil.process_iter(['name']):
            try:
                p_name = proc.info.get('name')
                if p_name and (lower_name in p_name.lower() or p_name.lower() in lower_name):
                    return True
            except (psutil.NoSuchProcess, psutil.AccessDenied, psutil.ZombieProcess):
                continue
        return False
