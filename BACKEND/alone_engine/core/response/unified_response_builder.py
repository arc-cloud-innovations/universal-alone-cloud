class UnifiedResponseBuilder:
    @staticmethod
    def build(final_msg: str, verified: bool) -> dict:
        return {"answer": final_msg, "verified": verified}
