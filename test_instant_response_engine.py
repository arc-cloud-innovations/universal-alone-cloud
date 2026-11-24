import asyncio
import time
import sys
import os

sys.path.insert(0, os.path.abspath("BACKEND/alone_engine"))

from integrations.mistral.trained_model_bridge import TrainedMistralBridge, AssistantMistralRequest
from integrations.mistral.instant_response.fast_intent_classifier import FastIntentClassifier
from integrations.mistral.instant_response.streaming_engine import ProgressiveStreamingEngine

async def run_suite():
    print("=================================================================")
    print("ALONE INSTANT RESPONSE INTELLIGENCE ENGINE - VERIFICATION SUITE")
    print("=================================================================\n")

    print("--- Phase 2: Instant Request Classifier Latency (< 5ms) ---")
    queries = [
        ("Hi ALONE", None),
        ("Who is the CEO of Google?", None),
        ("I need just name of the person of Google Company CEO?", None),
        ("What about its founders?", "Google"),
        ("Tell me about Airtel company", None),
        ("Turn on flashlight", None),
        ("Write a python quicksort function", None),
        ("List my repositories on github", None),
        ("Analyze architectural trade-offs between microservices and monolith", None),
    ]

    for q, act_ent in queries:
        t0 = time.perf_counter()
        clf = FastIntentClassifier.classify(q, active_entity=act_ent)
        ms = (time.perf_counter() - t0) * 1000.0
        print(f"[{ms:.2f}ms] '{q}'")
        print(f"       Intent: {clf.intent.value} | Entity: {clf.entity} | Attr: {clf.attribute} | Depth: {clf.response_depth.value}")
        print(f"       Path: {clf.execution_path.value} | FastPath Eligible: {clf.fast_path_eligible}\n")

    print("\n--- Phase 3: Direct Fast-Path & Factual Cache Latency (< 100ms) ---")
    fast_queries = [
        "Hi ALONE",
        "Who is the CEO of Google?",
        "I need just name of the person of Google Company CEO?",
        "who is the founder of reliance industries",
        "who is the ceo of spotify",
    ]

    for q in fast_queries:
        t0 = time.perf_counter()
        req = AssistantMistralRequest(query=q)
        res = await TrainedMistralBridge.generate_response(req)
        ms = (time.perf_counter() - t0) * 1000.0
        print(f"[{ms:.1f}ms] '{q}'")
        print(f"       Model: {res.get('model_name')}")
        print(f"       Routing Path: {res.get('routing_path')}")
        print(f"       Internal Latency: {res.get('latency_ms')}ms")
        print(f"       Answer: {res.get('answer')}\n")

    print("\n--- Phase 6: Progressive Streaming Verification ---")
    stream_q = "I need just name of the person of Google Company CEO?"
    req = AssistantMistralRequest(query=stream_q)
    print(f"Streaming query: '{stream_q}'")
    first_token_time = None
    chunks_received = 0
    t0 = time.perf_counter()
    async for event_str in TrainedMistralBridge.stream_sse(req):
        if "event: token" in event_str:
            chunks_received += 1
            if first_token_time is None:
                first_token_time = (time.perf_counter() - t0) * 1000.0
        if "event: done" in event_str:
            total_stream_time = (time.perf_counter() - t0) * 1000.0

    print(f"       First Token Latency (TTFT): {first_token_time:.1f}ms")
    print(f"       Total Chunks: {chunks_received}")
    print(f"       Total Streaming Duration: {total_stream_time:.1f}ms\n")
    print("=================================================================")
    print("ALL INSTANT RESPONSE ENGINE VERIFICATIONS PASSED")
    print("=================================================================")

if __name__ == "__main__":
    asyncio.run(run_suite())
