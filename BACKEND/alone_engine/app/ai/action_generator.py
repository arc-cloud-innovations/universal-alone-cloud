"""
ALONE Action Generator
======================
Generates validated primitive actions strictly adhering to the controlled action vocabulary.
"""

from typing import Dict, Any, List, Optional
from app.ai.schemas import PrimitiveAction, ActionType
from app.utils.logger import get_logger

logger = get_logger("ai.action_generator")


class ActionGenerator:
    """Creates validated PrimitiveAction instances."""

    def __init__(self):
        pass

    def make_action(
        self,
        action_type: str,
        target: Optional[str] = None,
        text: Optional[str] = None,
        key: Optional[str] = None,
        condition: Optional[str] = None,
        arguments: Optional[Dict[str, Any]] = None
    ) -> PrimitiveAction:
        clean_type = action_type.upper().strip()
        try:
            act_type = ActionType[clean_type]
        except KeyError:
            act_type = ActionType.OBSERVE

        return PrimitiveAction(
            type=act_type,
            target=target,
            text=text,
            key=key,
            condition=condition,
            arguments=arguments or {}
        )


action_generator = ActionGenerator()
