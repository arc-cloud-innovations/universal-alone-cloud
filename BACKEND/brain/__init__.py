"""
ALONE Brain Package — STONE 1.0 + CONTROL STONE 1.0.
"""

# Backward compatibility bridge for alone_engine imports
try:
    from backend.alone_engine.brain import LLMBrain, brain
except Exception:
    try:
        import sys
        import os
        engine_path = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "backend", "alone_engine"))
        if engine_path not in sys.path:
            sys.path.append(engine_path)
        from brain import LLMBrain, brain
    except Exception:
        LLMBrain = None
        brain = None
