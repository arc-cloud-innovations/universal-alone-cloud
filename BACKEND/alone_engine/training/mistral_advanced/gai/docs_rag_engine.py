"""Stage 1: GitHub Knowledge & Live Documentation RAG Engine.
Provides grounded reference schemas and live documentation retrieval for
GitHub REST, GraphQL, Git Database, and GitHub Apps.
"""

import re
from typing import List, Dict, Any, Optional

GROUNDED_GITHUB_KNOWLEDGE = [
    {
        "topic": "git_database_trees_blobs",
        "category": "Git Database",
        "title": "Atomic Multi-File Commits via Git Data API",
        "content": (
            "To commit multiple files atomically without working tree cloning:\n"
            "1. POST /repos/{owner}/{repo}/git/blobs with content and encoding='utf-8' -> returns blob_sha.\n"
            "2. POST /repos/{owner}/{repo}/git/trees with base_tree={latest_commit_tree_sha} and tree=[{'path': p, 'mode': '100644', 'type': 'blob', 'sha': blob_sha}].\n"
            "3. POST /repos/{owner}/{repo}/git/commits with tree={new_tree_sha}, parents=[{parent_commit_sha}], and message.\n"
            "4. PATCH /repos/{owner}/{repo}/git/refs/heads/{branch} with sha={new_commit_sha}."
        ),
        "official_url": "https://docs.github.com/en/rest/git/trees"
    },
    {
        "topic": "github_app_installation_tokens",
        "category": "GitHub App",
        "title": "Authentication & Ephemeral Installation Access Tokens",
        "content": (
            "GitHub Apps authenticate as the app using an RS256 signed JWT (valid 10 minutes):\n"
            "Header: {'alg': 'RS256', 'typ': 'JWT'}\n"
            "Payload: {'iat': now - 60, 'exp': now + 600, 'iss': app_id}\n"
            "Exchange JWT for scoped installation token via POST /app/installations/{installation_id}/access_tokens.\n"
            "Use installation token with 'Authorization: Bearer {token}' and 'Accept: application/vnd.github+json'."
        ),
        "official_url": "https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app"
    },
    {
        "topic": "pull_request_creation_and_merge",
        "category": "Pull Requests",
        "title": "Creating and Verifying Pull Requests",
        "content": (
            "POST /repos/{owner}/{repo}/pulls with {'title': title, 'head': head_branch, 'base': base_branch, 'body': markdown_summary}.\n"
            "To check mergeability: Inspect response fields 'mergeable' (boolean) and 'mergeable_state' ('clean', 'dirty', 'unstable').\n"
            "To auto-merge: PUT /repos/{owner}/{repo}/pulls/{pull_number}/merge with {'commit_title': title, 'merge_method': 'squash'|'merge'|'rebase'}."
        ),
        "official_url": "https://docs.github.com/en/rest/pulls/pulls"
    },
    {
        "topic": "rate_limits_and_abuse_mitigation",
        "category": "Rate Limits",
        "title": "GitHub API Rate Limits and Secondary Quotas",
        "content": (
            "Installation tokens have 5,000 requests/hour standard quota.\n"
            "Headers returned: x-ratelimit-limit, x-ratelimit-remaining, x-ratelimit-reset (Unix timestamp).\n"
            "When encountering 403 or 429 with 'Retry-After' header: Back off exponentially with jitter. Never burst requests simultaneously."
        ),
        "official_url": "https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api"
    },
    {
        "topic": "workflow_dispatch_cicd",
        "category": "GitHub Actions",
        "title": "Triggering and Monitoring CI/CD Workflows",
        "content": (
            "POST /repos/{owner}/{repo}/actions/workflows/{workflow_id}/dispatches with {'ref': branch, 'inputs': {...}}.\n"
            "Check status via GET /repos/{owner}/{repo}/actions/runs with event='workflow_dispatch'.\n"
            "Valid conclusions: 'success', 'failure', 'neutral', 'cancelled', 'timed_out', 'action_required'."
        ),
        "official_url": "https://docs.github.com/en/rest/actions/workflows"
    }
]

class GitHubDocsRAGEngine:
    """Retrieval-Augmented Generation engine for live and grounded GitHub docs."""

    @classmethod
    def retrieve(cls, query: str, top_k: int = 2) -> List[Dict[str, Any]]:
        tokens = set(re.findall(r"\w+", query.lower()))
        scored = []
        for doc in GROUNDED_GITHUB_KNOWLEDGE:
            doc_tokens = set(re.findall(r"\w+", (doc["topic"] + " " + doc["title"] + " " + doc["content"]).lower()))
            overlap = len(tokens.intersection(doc_tokens))
            if overlap > 0:
                scored.append((overlap, doc))
        
        scored.sort(key=lambda x: x[0], reverse=True)
        if not scored:
            return GROUNDED_GITHUB_KNOWLEDGE[:top_k]
        return [item[1] for item in scored[:top_k]]

    @classmethod
    def format_grounding_context(cls, query: str) -> str:
        docs = cls.retrieve(query, top_k=2)
        if not docs:
            return ""
        formatted = "### Grounded GitHub API & Technical Knowledge\n"
        for d in docs:
            formatted += f"**{d['title']}** ({d['category']}):\n{d['content']}\nReference: {d['official_url']}\n\n"
        return formatted.strip()

