"""URL Security and SSRF Prevention for Stone Research Core 1.0 (Section 6 & 31).

Ensures all outbound HTTP requests made during research are validated against
SSRF attacks, loopback, private RFC 1918 addresses, cloud metadata endpoints,
and unsupported URI schemes.
"""
import ipaddress
import socket
import logging
from urllib.parse import urlparse
from typing import Tuple

logger = logging.getLogger(__name__)

# Disallowed IP ranges (private, loopback, link-local, cloud metadata)
PRIVATE_NETWORKS = [
    ipaddress.ip_network("127.0.0.0/8"),
    ipaddress.ip_network("10.0.0.0/8"),
    ipaddress.ip_network("172.16.0.0/12"),
    ipaddress.ip_network("192.168.0.0/16"),
    ipaddress.ip_network("169.254.0.0/16"),  # Link-local / AWS / GCP / Azure metadata
    ipaddress.ip_network("0.0.0.0/8"),
    ipaddress.ip_network("::1/128"),
    ipaddress.ip_network("fc00::/7"),
    ipaddress.ip_network("fe80::/10"),
]

DISALLOWED_HOSTS = {
    "localhost",
    "metadata.google.internal",
    "instance-data",
}

ALLOWED_SCHEMES = {"http", "https"}


class URLSecurity:
    """Validates URLs to defend against SSRF and unauthorized network traversal."""

    @staticmethod
    def is_safe_url(url: str) -> Tuple[bool, str]:
        """Checks if a URL is safe to fetch.
        Returns: (is_safe: bool, reason: str)
        """
        if not url or not isinstance(url, str):
            return False, "Empty or invalid URL"

        try:
            parsed = urlparse(url.strip())
        except Exception as e:
            return False, f"Malformed URL: {e}"

        # 1. Scheme check
        if parsed.scheme.lower() not in ALLOWED_SCHEMES:
            return False, f"Disallowed scheme: {parsed.scheme} (must be http or https)"

        hostname = parsed.hostname
        if not hostname:
            return False, "Missing hostname in URL"

        hostname_lower = hostname.lower()

        # 2. Hostname blacklists
        if hostname_lower in DISALLOWED_HOSTS:
            return False, f"Disallowed host: {hostname_lower}"

        # 3. IP address check
        try:
            ip = ipaddress.ip_address(hostname_lower)
            for net in PRIVATE_NETWORKS:
                if ip in net:
                    return False, f"SSRF blocked: IP {ip} is within restricted network {net}"
        except ValueError:
            # Not a raw IP literal; resolve DNS
            try:
                # Resolve host IPs
                resolved_ips = socket.getaddrinfo(hostname, None)
                for item in resolved_ips:
                    sockaddr = item[4]
                    ip_str = sockaddr[0]
                    ip_obj = ipaddress.ip_address(ip_str)
                    for net in PRIVATE_NETWORKS:
                        if ip_obj in net:
                            return False, f"SSRF blocked: DNS resolution of {hostname} yielded private IP {ip_str}"
            except socket.gaierror as e:
                # If DNS fails, we allow the fetcher to fail normally or reject here
                return False, f"DNS resolution failed: {e}"
            except Exception as e:
                return False, f"Host validation error: {e}"

        # 4. Port check (allow standard web ports 80, 443, 8080, 8443)
        port = parsed.port
        if port is not None and port not in (80, 443, 8080, 8443):
            return False, f"Disallowed port: {port}"

        return True, "Safe"
