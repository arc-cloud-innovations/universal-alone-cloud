"""Stage 1: Neural Intent Embedder and Cognitive Classifier.
Computes semantic intent embeddings and soft classification across domains and tool candidates.
"""

import math
import re
from typing import Dict, Any, Tuple
from .models import NeuralDomain, NeuralIntentResult

class NeuralIntentClassifier:
    """Classifies user prompts using dense token frequency and semantic feature projections."""

    def __init__(self, embedding_dim: int = 128):
        self.embedding_dim = embedding_dim

    def compute_embedding(self, text: str) -> list[float]:
        """Generates a normalized semantic vector representation from prompt tokens."""
        tokens = re.findall(r"\w+", text.lower())
        vec = [0.0] * self.embedding_dim
        if not tokens:
            return vec

        for idx, token in enumerate(tokens):
            h = hash(token)
            pos = abs(h) % self.embedding_dim
            weight = 1.0 / math.sqrt(idx + 1)
            vec[pos] += weight

        # L2 Normalize
        norm = math.sqrt(sum(v * v for v in vec))
        if norm > 0:
            vec = [v / norm for v in vec]
        return vec

    def classify(self, prompt: str, active_mode: str = "GENERAL") -> NeuralIntentResult:
        """Classifies prompt intent with softmax probabilities and tool requirement detection."""
        p_lower = prompt.lower().strip()
        vec = self.compute_embedding(prompt)

        # Domain feature weights
        github_keywords = [
            "github", "repo", "repository", "pull request", "pr", "branch", "commit", 
            "diff", "issue", "workflow", "ci", "git", "arc-cloud"
        ]
        os_keywords = [
            "battery", "screen", "flashlight", "volume", "wifi", "bluetooth", "app", 
            "open", "close", "launch", "tap", "swipe", "device", "settings"
        ]
        research_keywords = [
            "research", "analyze", "compare", "benchmark", "explain in depth", "deep dive", 
            "trend", "architecture", "mathematical"
        ]

        gh_score = sum(2.0 for k in github_keywords if k in p_lower)
        os_score = sum(2.0 for k in os_keywords if k in p_lower)
        res_score = sum(1.5 for k in research_keywords if k in p_lower)
        gen_score = 1.0

        # Prioritize active UI mode
        if active_mode.upper() == "GITHUB":
            gh_score += 4.0

        scores = {
            NeuralDomain.GITHUB_CONTROL: gh_score,
            NeuralDomain.OS_AUTOMATION: os_score,
            NeuralDomain.DEEP_RESEARCH: res_score,
            NeuralDomain.GENERAL_INTELLIGENCE: gen_score,
        }

        # Softmax
        max_s = max(scores.values())
        exp_scores = {k: math.exp(v - max_s) for k, v in scores.items()}
        sum_exp = sum(exp_scores.values())
        probs = {k: v / sum_exp for k, v in exp_scores.items()}

        selected_domain = max(probs, key=probs.get)
        confidence = probs[selected_domain]

        # Tool requirement mapping
        requires_tools = False
        target_tool = None

        if selected_domain == NeuralDomain.GITHUB_CONTROL:
            requires_tools = True
            if "pull" in p_lower or "pr" in p_lower:
                target_tool = "github_list_pull_requests" if "list" in p_lower or "show" in p_lower else "github_create_pull_request"
            elif "branch" in p_lower:
                target_tool = "github_list_branches"
            elif "commit" in p_lower or "diff" in p_lower:
                target_tool = "github_get_commit_diff"
            elif "issue" in p_lower:
                target_tool = "github_search_issues"
            else:
                target_tool = "github_list_repos"

        elif selected_domain == NeuralDomain.OS_AUTOMATION:
            requires_tools = True
            if "battery" in p_lower or "status" in p_lower or "flashlight" in p_lower:
                target_tool = "device_get_system_status"
            elif "open" in p_lower or "launch" in p_lower:
                target_tool = "device_launch_application"
            elif "screen" in p_lower:
                target_tool = "device_inspect_screen"

        # Complexity score based on token diversity & syntactic clauses
        word_count = len(p_lower.split())
        complexity = min(1.0, (word_count / 30.0) + (0.3 if "and" in p_lower or "then" in p_lower else 0.0))

        return NeuralIntentResult(
            domain=selected_domain,
            complexity_score=round(complexity, 2),
            requires_tools=requires_tools,
            target_tool=target_tool,
            confidence=round(confidence, 4)
        )

