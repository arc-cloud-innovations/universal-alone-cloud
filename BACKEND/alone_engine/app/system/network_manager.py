import socket
import psutil
from typing import List, Optional
from app.system.system_context import NetworkContext, NetworkInterfaceInfo
from app.utils.logger import get_logger

logger = get_logger("network_manager")


class NetworkManager:
    """Manages network telemetry and connectivity checks."""

    @staticmethod
    def get_network_context() -> NetworkContext:
        interfaces: List[NetworkInterfaceInfo] = []
        net_if_addrs = psutil.net_if_addrs()
        net_if_stats = psutil.net_if_stats()

        primary_ip: Optional[str] = None

        for if_name, addrs in net_if_addrs.items():
            ip_addr: Optional[str] = None
            for addr in addrs:
                if addr.family == socket.AF_INET:
                    ip_addr = addr.address
                    if not primary_ip and not addr.address.startswith("127."):
                        primary_ip = addr.address

            stats = net_if_stats.get(if_name)
            is_up = stats.isup if stats else False

            interfaces.append(
                NetworkInterfaceInfo(
                    name=if_name,
                    ip_address=ip_addr,
                    is_up=is_up
                )
            )

        # Fallback primary IP resolution via UDP socket test
        if not primary_ip:
            try:
                s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
                s.settimeout(0.5)
                s.connect(("8.8.8.8", 80))
                primary_ip = s.getsockname()[0]
                s.close()
            except Exception:
                primary_ip = "127.0.0.1"

        status = "connected" if primary_ip and not primary_ip.startswith("127.") else "disconnected"

        return NetworkContext(
            interfaces=interfaces,
            primary_ip=primary_ip,
            connection_status=status
        )
