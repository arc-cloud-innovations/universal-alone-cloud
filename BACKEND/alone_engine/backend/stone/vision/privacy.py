"""
Stone 4.0 - Privacy Protection Engine
====================================
Detects and redacts sensitive information (passwords, PINs, OTPs, card numbers,
API keys, tokens) from screen nodes and OCR text. Ensures sensitive fields are
never exposed to logs, external models, or persistent storage.
"""

import re
from typing import List, Dict, Any, Tuple, Optional
from backend.stone.vision.models import UIElement, ScreenContext

# Regex patterns for sensitive data
OTP_PATTERN = re.compile(r"\b\d{4,8}\b")
CREDIT_CARD_PATTERN = re.compile(r"\b(?:\d{4}[ -]?){3}\d{4}\b")
CVV_PATTERN = re.compile(r"\bcvv:?\s*\d{3,4}\b", re.IGNORECASE)
API_KEY_PATTERN = re.compile(r"\b(?:api[_-]?key|secret|token|bearer)\s*[:=]\s*['\"]?[\w\-\.]{12,}['\"]?", re.IGNORECASE)

SENSITIVE_RESOURCE_KEYWORDS = [
    "password", "pwd", "pin", "otp", "secret", "token", "auth",
    "credit_card", "card_number", "cvv", "ssn", "passcode"
]

SENSITIVE_PACKAGE_KEYWORDS = [
    "bank", "banking", "wallet", "pay", "authenticator", "password", "crypto"
]


class ScreenPrivacyManager:
    """Detects, redacts, and protects private data from screen captures."""

    @classmethod
    def is_sensitive_node(cls, node: Dict[str, Any]) -> bool:
        """Determines if a raw accessibility node represents a sensitive/secret field."""
        if node.get("isPassword") is True:
            return True
        
        class_name = str(node.get("className", "")).lower()
        if "password" in class_name:
            return True

        res_id = str(node.get("resourceId", "")).lower()
        if any(kw in res_id for kw in SENSITIVE_RESOURCE_KEYWORDS):
            return True

        desc = str(node.get("contentDescription", "")).lower()
        if any(kw in desc for kw in SENSITIVE_RESOURCE_KEYWORDS):
            return True

        return False

    @classmethod
    def redact_element(cls, elem: UIElement) -> Tuple[UIElement, bool]:
        """Redacts text/contentDescription of a UIElement if it contains sensitive information."""
        redacted = False
        res_id = (elem.resource_id or "").lower()
        elem_text = elem.text or ""
        elem_desc = elem.content_description or ""

        # Check resource_id or descriptions
        if any(kw in res_id for kw in SENSITIVE_RESOURCE_KEYWORDS):
            elem.text = "[REDACTED]"
            elem.content_description = "[REDACTED]"
            return elem, True

        # Check if text contains credit card numbers
        if elem_text and CREDIT_CARD_PATTERN.search(elem_text):
            elem.text = "[REDACTED]"
            redacted = True

        # Check if text contains API key or secret token
        if elem_text and API_KEY_PATTERN.search(elem_text):
            elem.text = "[REDACTED]"
            redacted = True

        # If it's an input field and mentions password / pin / otp
        if elem.editable and any(kw in (elem_desc.lower() + res_id) for kw in ["password", "pin", "otp", "code", "secret"]):
            elem.text = "[REDACTED]"
            redacted = True

        return elem, redacted

    @classmethod
    def redact_screen_context(cls, context: ScreenContext) -> ScreenContext:
        """Scans the entire ScreenContext and redacts sensitive data in elements and visible text."""
        redacted_fields = []
        is_sensitive = False

        # Check package name for banking / financial / authenticator apps
        pkg = (context.package_name or "").lower()
        if any(kw in pkg for kw in SENSITIVE_PACKAGE_KEYWORDS):
            is_sensitive = True

        # Process UI elements
        for elem in context.elements:
            elem, elem_redacted = cls.redact_element(elem)
            if elem_redacted:
                is_sensitive = True
                redacted_fields.append(elem.resource_id or elem.id)

        # Redact visible text list
        sanitized_texts = []
        for text in context.visible_text:
            if CREDIT_CARD_PATTERN.search(text):
                sanitized_texts.append("[REDACTED CREDIT CARD]")
                is_sensitive = True
            elif API_KEY_PATTERN.search(text):
                sanitized_texts.append("[REDACTED SECRET]")
                is_sensitive = True
            else:
                sanitized_texts.append(text)

        context.visible_text = sanitized_texts
        context.is_sensitive = is_sensitive
        context.redacted_fields = list(set(redacted_fields))
        return context
