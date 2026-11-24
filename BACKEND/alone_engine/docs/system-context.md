# System Context Specification

The `SystemContext` model provides a standardized, real-time snapshot of the host machine.

## Structure
- **OS**: Name, version, architecture, build version.
- **Device**: Manufacturer, model identifier, network hostname.
- **CPU**: Brand string, physical & logical core count, live usage percentage.
- **GPU**: Chipset model and hardware acceleration status.
- **Memory**: Total RAM, used RAM, available RAM, usage percentage.
- **Storage**: Disk partitions, mountpoints, filesystems, total/used/free bytes.
- **Network**: Network interfaces, primary IPv4 address, link state.
- **Battery**: Battery presence, percentage, and charging status.
- **Applications**: Installed applications catalog, running GUI apps.
- **Processes**: Top process list sorted by CPU and memory consumption.
- **Capabilities & Permissions**: Status of device primitives (`GRANTED`, `DENIED`, `UNKNOWN`, `REQUIRES_USER_ACTION`).
