#!/usr/bin/env python3
"""ALONE Model 1.0 — Interactive & Automated CLI Test Runner.

Usage:
  # 1. Run full automated smoke test suite:
  python3 scripts/test_model.py

  # 2. Test a single custom prompt:
  python3 scripts/test_model.py "Open YouTube and search for Telugu movies"

  # 3. Interactive conversational REPL:
  python3 scripts/test_model.py --interactive
"""
import sys
import os
import asyncio
import json

# Ensure backend/alone_engine is on Python path
script_dir = os.path.dirname(os.path.abspath(__file__))
project_root = os.path.abspath(os.path.join(script_dir, ".."))
engine_path = os.path.join(project_root, "backend", "alone_engine")
if engine_path not in sys.path:
    sys.path.insert(0, engine_path)

from backend.ai.model import ALONEModel10
from backend.ai.context import DeviceContext
from backend.ai.schemas import Model10Output


def print_banner():
    print("=" * 68)
    print("       🤖 ALONE MODEL 1.0 — COGNITIVE AI BRAIN TEST RUNNER       ")
    print(f"       Engine Version: {ALONEModel10.MODEL_VERSION}  |  Architecture: Provider-Neutral    ")
    print("=" * 68)


def print_result(output: Model10Output):
    print("\n" + "─" * 68)
    print(f"🧠 INTENT:            {output.intent}")
    print(f"🎯 GOAL:              {output.goal}")
    print(f"⚡ CONFIDENCE:        {output.confidence:.2f}")
    print(f"🔧 REQUIRES TOOL:     {output.requires_tool} ({', '.join(output.tools) if output.tools else 'None'})")
    if output.parameters:
        print(f"📦 PARAMETERS:        {json.dumps(output.parameters)}")

    if output.steps:
        print("\n📋 MULTI-STEP ACTION PLAN:")
        for step in output.steps:
            print(f"   {step}")

    print(f"\n💬 JARVIS RESPONSE:   \"{output.response}\"")
    if output.reasoning_summary:
        print(f"🔍 REASONING SUMMARY: {output.reasoning_summary}")
    print(f"⏱️  LATENCY:           {output.latency_ms:.2f} ms")
    print("─" * 68 + "\n")


async def run_smoke_tests(model: ALONEModel10):
    test_cases = [
        {
            "title": "1. Casual Conversation",
            "prompt": "Hey ALONE",
            "context": None,
        },
        {
            "title": "2. General Knowledge (No Tools)",
            "prompt": "What is Python?",
            "context": None,
        },
        {
            "title": "3. Single Application Directive",
            "prompt": "Open YouTube",
            "context": None,
        },
        {
            "title": "4. Multi-Step Compound Directive (OBSERVE -> PLAN -> ACTION -> VERIFY)",
            "prompt": "Open YouTube and search for Telugu movies",
            "context": None,
        },
        {
            "title": "5. Hardware Device Control",
            "prompt": "Turn on Wi-Fi",
            "context": None,
        },
        {
            "title": "6. Device State Guard (Missing Battery Telemetry)",
            "prompt": "What is my battery level?",
            "context": DeviceContext(battery_level=None),
        },
        {
            "title": "7. Device State Guard (Known Battery Telemetry)",
            "prompt": "What is my battery level?",
            "context": DeviceContext(battery_level=82, battery_charging=True),
        },
        {
            "title": "8. Coding Request",
            "prompt": "Write Python code for quicksort",
            "context": None,
        },
        {
            "title": "9. Memory Storage",
            "prompt": "Remember this: Meeting tomorrow at 10 AM",
            "context": None,
        },
    ]

    print("\n▶ Running 9 Automated Model 1.0 Test Cases...\n")
    for tc in test_cases:
        print(f"▶ {tc['title']}: \"{tc['prompt']}\"")
        output = await model.process(tc["prompt"], device_context=tc["context"])
        print_result(output)


async def run_interactive(model: ALONEModel10):
    print("\n💬 Entering ALONE Model 1.0 Interactive REPL.")
    print("Type your message below (or 'exit' / 'quit' to stop).\n")

    # Simulated device telemetry for interactive session
    simulated_device = DeviceContext(
        battery_level=75,
        battery_charging=False,
        network_state="WIFI",
        installed_applications=["YouTube", "WhatsApp", "Chrome", "Camera", "Settings"],
        current_application="Desktop",
    )

    while True:
        try:
            user_text = input("You > ").strip()
            if not user_text:
                continue
            if user_text.lower() in ("exit", "quit", "q"):
                print("Exiting ALONE Model 1.0 REPL. Goodbye!")
                break

            output = await model.process(user_text, device_context=simulated_device)
            print_result(output)
        except (KeyboardInterrupt, EOFError):
            print("\nExiting. Goodbye!")
            break


async def main():
    print_banner()
    model = ALONEModel10.get_instance()
    health = await model.health_check()
    print(f"Health Status: {'✅ ONLINE' if health['healthy'] else '⚠️ OFFLINE/LOCAL-FALLBACK'}")
    print(f"Providers: {health['providers']}\n")

    if len(sys.argv) > 1:
        arg = sys.argv[1].strip()
        if arg in ("--interactive", "-i"):
            await run_interactive(model)
        else:
            prompt = " ".join(sys.argv[1:])
            print(f"▶ Processing Single Directive: \"{prompt}\"")
            output = await model.process(prompt)
            print_result(output)
    else:
        await run_smoke_tests(model)
        print("💡 TIP: You can test custom prompts anytime with:")
        print("   python3 scripts/test_model.py \"Your custom prompt here\"")
        print("   python3 scripts/test_model.py --interactive\n")


if __name__ == "__main__":
    asyncio.run(main())
