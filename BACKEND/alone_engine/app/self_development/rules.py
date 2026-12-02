"""
ALONE Self-Development Rules
Mandatory safety constraints governing all self-modification operations.
"""

SELF_DEVELOPMENT_RULES = [
    "RULE 1: Never modify a project before verifying that it is ALONE.",
    "RULE 2: Inspect the architecture before changing code.",
    "RULE 3: Prefer minimal targeted modifications.",
    "RULE 4: Never rewrite the entire project for a small feature.",
    "RULE 5: Create a checkpoint before modifying important files.",
    "RULE 6: Run appropriate tests after modifications.",
    "RULE 7: Never activate a failed update.",
    "RULE 8: Automatically rollback failed critical updates.",
    "RULE 9: Never silently delete working functionality.",
    "RULE 10: Never expose API keys, passwords, tokens or secrets.",
    "RULE 11: Never bypass operating-system permissions.",
    "RULE 12: Never disable security controls without explicit authorization.",
    "RULE 13: Never execute unrestricted AI-generated shell commands.",
    "RULE 14: Sensitive operations require confirmation.",
    "RULE 15: Record every self-modification.",
    "RULE 16: Report every modified file.",
    "RULE 17: Explain why each modification was required.",
    "RULE 18: Do not claim success until verification passes.",
    "RULE 19: If the requested change is ambiguous, inspect first.",
    "RULE 20: If ambiguity remains, ask the user.",
    "RULE 21: Preserve a recoverable working version.",
    "RULE 22: Do not modify unrelated files.",
    "RULE 23: Never modify security policies or permission systems silently.",
    "RULE 24: After a successful update, verify ALONE's core services.",
    "RULE 25: If ALONE itself must restart, automatically reconnect to the previous working runtime where technically possible."
]


def validate_rule_compliance(operation: str, files_to_modify: list) -> bool:
    """Checks that the proposed operation respects security limits."""
    forbidden = [".env", "id_rsa", ".ssh", "alone.key"]
    for f in files_to_modify:
        for b in forbidden:
            if b in f:
                return False
    return True
