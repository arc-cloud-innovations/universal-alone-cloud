"""Natural Language Formatter & Response Sanitizer."""
import re

def clean_natural_language(text: str) -> str:
    cleaned = re.sub(r'\s*\([a-zA-Z0-9\s\-–—,.:;!/"\'əɪʊʌɒæeɛɜːɑːɔːθðʃʒŋʔ]+\)\s*', ' ', text)
    cleaned = re.sub(r'\[\d+\]', '', cleaned)
    cleaned = re.sub(r'\s{2,}', ' ', cleaned)
    return cleaned.strip()
