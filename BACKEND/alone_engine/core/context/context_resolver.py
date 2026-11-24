class ContextResolver:
    @staticmethod
    def resolve(device_ctx: dict) -> dict: return device_ctx or {}
