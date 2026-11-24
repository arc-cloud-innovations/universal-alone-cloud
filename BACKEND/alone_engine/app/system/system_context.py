from enum import Enum
from typing import List, Dict, Optional, Any
from pydantic import BaseModel, Field


class PermissionStatus(str, Enum):
    GRANTED = "GRANTED"
    DENIED = "DENIED"
    UNKNOWN = "UNKNOWN"
    REQUIRES_USER_ACTION = "REQUIRES_USER_ACTION"


class OSContext(BaseModel):
    name: str = "Unknown"
    version: str = "Unknown"
    architecture: str = "Unknown"
    build: str = "Unknown"


class DeviceContext(BaseModel):
    manufacturer: str = "Unknown"
    model: str = "Unknown"
    hostname: str = "localhost"


class CPUContext(BaseModel):
    name: str = "Unknown CPU"
    cores: int = 1
    usage_percent: float = 0.0


class GPUContext(BaseModel):
    name: str = "Integrated / Unknown"
    usage_percent: Optional[float] = None


class MemoryContext(BaseModel):
    total_bytes: int = 0
    used_bytes: int = 0
    available_bytes: int = 0
    usage_percent: float = 0.0


class DiskInfo(BaseModel):
    device: str
    mountpoint: str
    filesystem: str
    total_bytes: int
    used_bytes: int
    free_bytes: int
    usage_percent: float


class StorageContext(BaseModel):
    disks: List[DiskInfo] = Field(default_factory=list)
    total_bytes: int = 0
    used_bytes: int = 0
    free_bytes: int = 0


class NetworkInterfaceInfo(BaseModel):
    name: str
    ip_address: Optional[str] = None
    is_up: bool = False


class NetworkContext(BaseModel):
    interfaces: List[NetworkInterfaceInfo] = Field(default_factory=list)
    primary_ip: Optional[str] = None
    connection_status: str = "disconnected"


class BatteryContext(BaseModel):
    has_battery: bool = False
    percentage: Optional[float] = None
    is_charging: Optional[bool] = None


class ApplicationInfo(BaseModel):
    name: str
    bundle_id_or_path: Optional[str] = None
    is_running: bool = False


class ApplicationsContext(BaseModel):
    installed: List[str] = Field(default_factory=list)
    running: List[str] = Field(default_factory=list)
    launchable: List[str] = Field(default_factory=list)


class ProcessInfo(BaseModel):
    pid: int
    name: str
    cpu_percent: float = 0.0
    memory_percent: float = 0.0


class Capability(str, Enum):
    MICROPHONE = "microphone"
    FILESYSTEM = "filesystem"
    TERMINAL = "terminal"
    APPLICATION_CONTROL = "application_control"
    SCREEN_CONTROL = "screen_control"
    KEYBOARD = "keyboard"
    MOUSE = "mouse"
    NOTIFICATIONS = "notifications"
    CAMERA = "camera"


class SystemContext(BaseModel):
    os: OSContext = Field(default_factory=OSContext)
    device: DeviceContext = Field(default_factory=DeviceContext)
    cpu: CPUContext = Field(default_factory=CPUContext)
    gpu: GPUContext = Field(default_factory=GPUContext)
    memory: MemoryContext = Field(default_factory=MemoryContext)
    storage: StorageContext = Field(default_factory=StorageContext)
    network: NetworkContext = Field(default_factory=NetworkContext)
    battery: BatteryContext = Field(default_factory=BatteryContext)
    applications: ApplicationsContext = Field(default_factory=ApplicationsContext)
    processes: List[ProcessInfo] = Field(default_factory=list)
    capabilities: Dict[str, bool] = Field(default_factory=dict)
    permissions: Dict[str, PermissionStatus] = Field(default_factory=dict)
