"""ALONE Model 1 — Foundation Tokenizer.
Provides token encoding, decoding, special token insertion, and context truncation.
"""

from typing import List, Dict, Optional
import re


class FoundationTokenizer:
    """Byte-pair and subword tokenizer for ALONE Model 1 Foundation."""

    def __init__(self, vocab_size: int = 32000):
        self.vocab_size = vocab_size
        self.pad_token_id = 0
        self.eos_token_id = 1
        self.bos_token_id = 2
        self.unk_token_id = 3
        
        # Canonical special tokens
        self.special_tokens = {
            "<pad>": 0,
            "<eos>": 1,
            "<bos>": 2,
            "<unk>": 3,
            "<|im_start|>": 4,
            "<|im_end|>": 5,
            "<|system|>": 6,
            "<|user|>": 7,
            "<|assistant|>": 8
        }
        self.id_to_token: Dict[int, str] = {v: k for k, v in self.special_tokens.items()}
        
        # Build initial vocabulary from ASCII characters
        for idx in range(256):
            ch = chr(idx)
            token_id = 10 + idx
            self.special_tokens[ch] = token_id
            self.id_to_token[token_id] = ch

    def encode(self, text: str, add_special_tokens: bool = False) -> List[int]:
        """Encodes text into a list of token IDs."""
        if not text:
            return []
        
        tokens = []
        if add_special_tokens:
            tokens.append(self.bos_token_id)
            
        # Process characters and special tokens
        i = 0
        while i < len(text):
            matched_special = False
            for spec, s_id in self.special_tokens.items():
                if text.startswith(spec, i):
                    tokens.append(s_id)
                    i += len(spec)
                    matched_special = True
                    break
            if not matched_special:
                ch = text[i]
                tokens.append(self.special_tokens.get(ch, self.unk_token_id))
                i += 1
                
        if add_special_tokens:
            tokens.append(self.eos_token_id)
            
        return tokens

    def decode(self, token_ids: List[int], skip_special_tokens: bool = True) -> str:
        """Decodes token IDs back to a string."""
        chars = []
        for tid in token_ids:
            if skip_special_tokens and tid in [self.pad_token_id, self.eos_token_id, self.bos_token_id, 4, 5, 6, 7, 8]:
                continue
            if tid in self.id_to_token:
                chars.append(self.id_to_token[tid])
            elif 10 <= tid < 266:
                chars.append(chr(tid - 10))
            else:
                chars.append("")
        return "".join(chars)

    def count_tokens(self, text: str) -> int:
        """Returns the token length of a given text."""
        return len(self.encode(text))

    def truncate_to_max_tokens(self, text: str, max_tokens: int) -> str:
        """Truncates text so that its token count does not exceed max_tokens."""
        tokens = self.encode(text)
        if len(tokens) <= max_tokens:
            return text
        return self.decode(tokens[:max_tokens])

