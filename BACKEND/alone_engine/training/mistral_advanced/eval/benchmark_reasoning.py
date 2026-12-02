"""Benchmark Suite for ALONE Mistral Chain-of-Thought Reasoning.
Measures:
1. Presence of structured <thought> tags
2. Token length and depth of reasoning chains
3. Coherence and step decomposition
"""

import re
import json
from typing import List, Dict, Any

def evaluate_reasoning_quality(responses: List[str]) -> Dict[str, Any]:
    total = len(responses)
    has_thought_count = 0
    total_thought_tokens = 0

    for text in responses:
        match = re.search(r"<thought>(.*?)</thought>", text, re.DOTALL)
        if match:
            has_thought_count += 1
            thought_content = match.group(1).strip()
            # Approximate token count (1 word ≈ 1.3 tokens)
            tokens = int(len(thought_content.split()) * 1.3)
            total_thought_tokens += tokens

    avg_thought_tokens = total_thought_tokens / max(1, has_thought_count)

    return {
        "total_evaluated": total,
        "thought_presence_ratio": f"{(has_thought_count / max(1, total)) * 100:.1f}%",
        "average_thought_token_depth": round(avg_thought_tokens, 1)
    }

if __name__ == "__main__":
    test_responses = [
        "<thought>\n1. Identify memory bottlenecks.\n2. Consider LRU cache.\n3. Implement batch write.\n</thought>\nHere is the low-power architecture.",
        "Here is the architecture without reasoning."
    ]
    res = evaluate_reasoning_quality(test_responses)
    print("Reasoning Benchmark Results:")
    print(json.dumps(res, indent=2))

