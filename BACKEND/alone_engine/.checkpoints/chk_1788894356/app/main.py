import sys
import os
import signal
import time
import click
from rich.console import Console
from rich.panel import Panel
from rich.table import Table

from config.settings import get_settings
from config.logging import setup_logging
from app.core.assistant import Assistant
from app.core.runtime import PersistentRuntime
from app.utils.platform import get_platform_name

console = Console()
PID_FILE = "alone.pid"


def save_pid():
    with open(PID_FILE, "w") as f:
        f.write(str(os.getpid()))


def remove_pid():
    if os.path.exists(PID_FILE):
        try:
            os.remove(PID_FILE)
        except OSError:
            pass


def get_running_pid():
    if os.path.exists(PID_FILE):
        try:
            with open(PID_FILE, "r") as f:
                pid = int(f.read().strip())
                # Check if process exists
                os.kill(pid, 0)
                return pid
        except (ValueError, OSError):
            remove_pid()
    return None


def print_status_banner(mode: str = "VOICE") -> None:
    platform_name = get_platform_name()
    banner = f"""[bold cyan]========================================[/bold cyan]
[bold white]              ALONE[/bold white]
[bold white]       PERSONAL AI ASSISTANT[/bold white]
[bold cyan]========================================[/bold cyan]

[bold]Status:[/bold] [bold green]RUNNING[/bold green]
[bold]Mode:[/bold] [bold yellow]{mode}[/bold yellow]
[bold]Platform:[/bold] [bold magenta]{platform_name}[/bold magenta]

[bold]Wake phrase:[/bold]
"Hey ALONE"

[bold]Session:[/bold]
IDLE

[bold]Voice:[/bold]
STT: [green]READY[/green]
TTS: [green]READY[/green]

[bold]System:[/bold]
[green]READY[/green]

[bold]Tools:[/bold]
[green]READY[/green]

[bold cyan]========================================[/bold cyan]

[dim]ALONE is waiting...[/dim]"""
    console.print(banner)


@click.group(invoke_without_command=True)
@click.pass_context
def cli(ctx):
    """ALONE - Private Personal AI Operating Assistant."""
    if ctx.invoked_subcommand is None:
        ctx.invoke(ui)


@cli.command()
@click.option("--wave-only", "-w", is_flag=True, default=False, help="Launch only the floating Live Voice Wave without the full dashboard.")
def ui(wave_only: bool):
    """Launch ALONE Graphical Desktop Application and Floating Orb."""
    save_pid()
    settings = get_settings()
    setup_logging(level="DEBUG" if settings.alone_debug else "INFO")
    assistant = Assistant(settings=settings)
    from ui.main_window import launch_ui
    try:
        launch_ui(assistant=assistant, start_hidden=wave_only)
    finally:
        remove_pid()


@cli.command()
@click.option("--wave-only", "-w", is_flag=True, default=False, help="Launch only the floating Live Voice Wave without the full dashboard.")
def app(wave_only: bool):
    """Launch ALONE Graphical Desktop Application and Floating Orb."""
    from ui.main_window import launch_ui
    settings = get_settings()
    assistant = Assistant(settings=settings)
    launch_ui(assistant=assistant, start_hidden=wave_only)


@cli.command()
@click.option("--text", is_flag=True, default=False, help="Run in continuous interactive text mode.")
@click.option("--voice", is_flag=True, default=False, help="Run in continuous voice activation mode.")
@click.option("--api", is_flag=True, default=False, help="Start the localhost REST API server.")
def start(text: bool, voice: bool, api: bool):
    """Start ALONE assistant persistent daemon."""
    save_pid()
    settings = get_settings()
    setup_logging(level="DEBUG" if settings.alone_debug else "INFO")
    assistant = Assistant(settings=settings)

    if api:
        from app.api.server import run_server
        print_status_banner(mode="API")
        try:
            run_server(assistant, host=settings.alone_host, port=settings.alone_port)
        finally:
            remove_pid()
        return

    mode_label = "VOICE" if voice else "TEXT"
    print_status_banner(mode=mode_label)

    if voice:
        console.print("[yellow]Voice mode active. Listening for 'Hey ALONE'... (Type 'exit' to shut down)[/yellow]\n")
        # Voice loop remains persistent
        try:
            while assistant.is_running:
                # Text fallback input or simulated mic loop in terminal
                try:
                    user_input = console.input("[bold cyan]Voice/User>[/bold cyan] ").strip()
                except (EOFError, KeyboardInterrupt):
                    break

                if not user_input:
                    continue

                if user_input.lower() in ("exit", "quit"):
                    console.print("[yellow]Stopping ALONE service.[/yellow]")
                    break

                # Sleep command returns ACTIVE -> IDLE without terminating ALONE process
                response = assistant.handle_user_input(user_input)
                console.print(f"[bold green]ALONE>[/bold green] {response}\n")

        finally:
            remove_pid()
            console.print("[dim]ALONE application terminated.[/dim]")
        return

    # Interactive continuous text development mode
    console.print("[green]Ready. Say 'Hey ALONE' to wake, or enter commands directly.[/green]")
    console.print("[dim]Use 'ALONE, go to sleep' to return to idle. Use 'exit' to stop the process.[/dim]\n")

    try:
        while assistant.is_running:
            try:
                user_input = console.input("[bold cyan]User>[/bold cyan] ").strip()
            except (EOFError, KeyboardInterrupt):
                break

            if not user_input:
                continue

            if user_input.lower() in ("exit", "quit"):
                console.print("[yellow]Stopping ALONE service.[/yellow]")
                break

            response = assistant.handle_user_input(user_input)
            console.print(f"[bold green]ALONE>[/bold green] {response}\n")

    finally:
        remove_pid()
        console.print("[dim]ALONE application terminated.[/dim]")


@cli.command()
def stop():
    """Stop running background ALONE services."""
    pid = get_running_pid()
    if pid:
        try:
            os.kill(pid, signal.SIGTERM)
            remove_pid()
            console.print(f"[green]Stopped ALONE process (PID {pid}).[/green]")
            return
        except OSError as e:
            console.print(f"[red]Error stopping PID {pid}: {e}[/red]")
    console.print("[yellow]No active ALONE daemon running.[/yellow]")


@cli.command()
def restart():
    """Restart the running ALONE service."""
    console.print("[yellow]Restarting ALONE...[/yellow]")
    pid = get_running_pid()
    if pid:
        try:
            os.kill(pid, signal.SIGTERM)
            remove_pid()
            time.sleep(1)
        except OSError:
            pass
    console.print("[green]Ready for start.[/green]")


@cli.command()
def status():
    """Show current status and health of ALONE assistant."""
    settings = get_settings()
    assistant = Assistant(settings=settings)
    pid = get_running_pid()

    table = Table(title="ALONE System Status")
    table.add_column("Property", style="cyan")
    table.add_column("Value", style="green")

    table.add_row("Daemon Status", f"RUNNING (PID {pid})" if pid else "STANDBY / IDLE")
    table.add_row("Assistant State", assistant.state_machine.current_state.value)
    table.add_row("Platform Agent", assistant.agent.platform_name)
    table.add_row("AI Provider", assistant.ai_provider.provider_name)
    table.add_row("TTS Provider", assistant.tts.provider_name)
    table.add_row("STT Provider", assistant.stt.provider_name)
    table.add_row("Wake Phrase", settings.alone_wake_phrase)
    table.add_row("Registered Tools", str(len(assistant.tool_registry.list_tools())))

    console.print(table)


@cli.command()
def system():
    """Display live system and hardware diagnostics."""
    assistant = Assistant()
    ctx = assistant.agent.get_system_context()

    table = Table(title=f"System Diagnostics ({ctx.os.name})")
    table.add_column("Component", style="cyan")
    table.add_column("Details", style="magenta")

    table.add_row("OS", f"{ctx.os.name} {ctx.os.version} (Build {ctx.os.build})")
    table.add_row("Architecture", ctx.os.architecture)
    table.add_row("Device", f"{ctx.device.manufacturer} {ctx.device.model} ({ctx.device.hostname})")
    table.add_row("CPU", f"{ctx.cpu.name} - {ctx.cpu.cores} cores ({ctx.cpu.usage_percent:.1f}% use)")
    table.add_row("GPU", ctx.gpu.name)
    table.add_row(
        "Memory (RAM)",
        f"{ctx.memory.usage_percent:.1f}% used ({ctx.memory.used_bytes // (1024**2)} MB / {ctx.memory.total_bytes // (1024**2)} MB)"
    )
    table.add_row("Primary IP", ctx.network.primary_ip or "N/A")
    table.add_row("Battery", f"{ctx.battery.percentage}% (Charging: {ctx.battery.is_charging})" if ctx.battery.has_battery else "Desktop / AC Power")
    table.add_row("Running Apps", str(len(ctx.applications.running)))
    table.add_row("Installed Apps", str(len(ctx.applications.installed)))

    console.print(table)


@cli.command()
def capabilities():
    """List device capabilities and security permission statuses."""
    assistant = Assistant()
    caps = assistant.agent.get_capabilities()
    perms = assistant.agent.get_permissions()

    table = Table(title="Device Capabilities & Security Status")
    table.add_column("Capability", style="cyan")
    table.add_column("Available", style="magenta")
    table.add_column("Permission Status", style="green")

    for cap_name, available in caps.items():
        status = perms.get(cap_name)
        status_str = status.value if status else "UNKNOWN"
        status_color = "green" if status_str == "GRANTED" else "yellow" if "ACTION" in status_str else "red"
        table.add_row(
            cap_name,
            "[green]YES[/green]" if available else "[red]NO[/red]",
            f"[{status_color}]{status_str}[/{status_color}]"
        )

    console.print(table)


@cli.command()
def test():
    """Run ALONE automated test suite."""
    import pytest
    tests_dir = os.path.join(os.path.dirname(os.path.dirname(__file__)), "tests")
    exit_code = pytest.main(["-v", tests_dir])
    sys.exit(exit_code)


@cli.command()
def health():
    """Audit health and readiness across all 13 ALONE subsystems."""
    assistant = Assistant()
    report = assistant.supervisor.format_health_report()
    console.print(report)


@cli.command()
@click.option("--limit", default=20, help="Number of log entries to display.")
def logs(limit: int):
    """Inspect recent structured actions and activity logs."""
    assistant = Assistant()
    db = assistant.database
    with db._get_connection() as conn:
        cur = conn.cursor()
        cur.execute("SELECT timestamp, role, content, tool_used FROM messages ORDER BY id DESC LIMIT ?", (limit,))
        rows = cur.fetchall()

    table = Table(title=f"Recent ALONE Logs (Last {len(rows)} messages)")
    table.add_column("Time", style="cyan")
    table.add_column("Role", style="magenta")
    table.add_column("Content", style="green")
    table.add_column("Tool", style="yellow")

    import datetime
    for r in reversed(rows):
        t_str = datetime.datetime.fromtimestamp(r["timestamp"]).strftime("%H:%M:%S")
        table.add_row(t_str, r["role"], r["content"][:60], r["tool_used"] or "-")

    console.print(table)


if __name__ == "__main__":
    cli()
