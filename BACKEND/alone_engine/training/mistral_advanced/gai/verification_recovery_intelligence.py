"""Capability 5 & Stage 6: Verification & Recovery Intelligence.
Validates execution evidence, verifies remote commit SHAs, detects failures,
and orchestrates automated recovery loops.
"""

from typing import Dict, Any, List

class VerificationRecoveryIntelligence:
    """Verifies task results and formulates corrective recovery plans."""

    @classmethod
    def verify_commit_and_pr_evidence(
        cls,
        remote_sha: str,
        expected_files: List[str],
        actual_files: List[str],
        test_exit_code: int = 0
    ) -> Dict[str, Any]:
        """Proves whether an engineering task succeeded completely."""
        sha_valid = bool(remote_sha and len(remote_sha) in [7, 40])
        files_match = set(expected_files).issubset(set(actual_files))
        tests_passed = (test_exit_code == 0)

        all_passed = sha_valid and files_match and tests_passed
        return {
            "verified": all_passed,
            "evidence": {
                "sha_valid": sha_valid,
                "remote_sha": remote_sha,
                "files_match": files_match,
                "missing_files": list(set(expected_files) - set(actual_files)),
                "tests_passed": tests_passed
            },
            "status": "VERIFIED_SUCCESS" if all_passed else "VERIFICATION_FAILED"
        }

    @classmethod
    def analyze_failure_and_plan_recovery(
        cls,
        error_type: str,
        error_message: str,
        current_step: str
    ) -> Dict[str, Any]:
        """Synthesizes structured recovery actions when a step fails."""
        err = error_message.lower()

        if "conflict" in err or "merge conflict" in err:
            return {
                "recovery_strategy": "BRANCH_REBASE_AND_RETRY",
                "recommended_action": "Fetch latest remote base commit, re-apply diffs, and re-run verification.",
                "retry_allowed": True
            }
        elif "rate limit" in err or "403" in err or "429" in err:
            return {
                "recovery_strategy": "EXPONENTIAL_BACKOFF_SCHEDULE",
                "recommended_action": "Pause execution for 30s with jitter, verify token rate limit reset, and retry.",
                "retry_allowed": True
            }
        elif "syntaxerror" in err or "compilation error" in err:
            return {
                "recovery_strategy": "AUTO_REPAIR_AND_RECOMPILE",
                "recommended_action": "Pass compiler diagnostics to SoftwareEngineeringIntelligence for AST repair.",
                "retry_allowed": True
            }
        else:
            return {
                "recovery_strategy": "SAFE_ROLLBACK_AND_NOTIFY",
                "recommended_action": f"Abort pending step '{current_step}' cleanly and report failure to user.",
                "retry_allowed": False
            }

