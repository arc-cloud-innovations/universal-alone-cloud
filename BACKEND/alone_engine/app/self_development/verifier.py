import re
from typing import Dict, Any
from app.utils.logger import get_logger

logger = get_logger("self_development.verifier")


class UpdateVerifier:
    """Parses test execution results and evaluates safety criteria."""

    @staticmethod
    def verify(test_result: Dict[str, Any]) -> Dict[str, Any]:
        success = test_result.get("success", False)
        stdout = test_result.get("stdout", "")
        stderr = test_result.get("stderr", "")

        # Extract test counts from pytest summary line (e.g., '12 passed in 5.54s')
        passed_count = 0
        failed_count = 0

        pass_match = re.search(r"(\d+)\s+passed", stdout)
        if pass_match:
            passed_count = int(pass_match.group(1))

        fail_match = re.search(r"(\d+)\s+failed", stdout)
        if fail_match:
            failed_count = int(fail_match.group(1))

        if not success:
            logger.warning(f"Verification FAILED: {failed_count} failures detected.")
            return {
                "verified": False,
                "passed_count": passed_count,
                "failed_count": failed_count or 1,
                "summary": f"Verification failed with {failed_count or 1} errors.",
                "details": stderr or stdout[-500:]
            }

        logger.info(f"Verification PASSED: {passed_count} tests green.")
        return {
            "verified": True,
            "passed_count": passed_count,
            "failed_count": 0,
            "summary": f"Verification passed cleanly ({passed_count} tests passed).",
            "details": stdout
        }
