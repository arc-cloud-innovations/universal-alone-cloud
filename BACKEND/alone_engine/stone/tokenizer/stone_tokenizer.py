"""
STONE 1.0 — Independent Tokenizer
==================================
Proprietary tokenizer for STONE 1.0 architecture supporting English, Telugu,
code, technical terminology, numbers, and URLs without external LLM dependencies.
"""

import json
import os
import re
from typing import List, Dict, Any, Optional, Tuple, Union
import torch


class StoneTokenizer:
    """
    Independent Byte-Pair / Subword Tokenizer for STONE 1.0.
    """

    BOS_TOKEN = "<bos>"
    EOS_TOKEN = "<eos>"
    PAD_TOKEN = "<pad>"
    UNK_TOKEN = "<unk>"

    def __init__(self, vocab_size: int = 32000):
        self.vocab_size = vocab_size
        self.bos_id = 0
        self.eos_id = 1
        self.pad_id = 2
        self.unk_id = 3

        self.token_to_id: Dict[str, int] = {
            self.BOS_TOKEN: self.bos_id,
            self.EOS_TOKEN: self.eos_id,
            self.PAD_TOKEN: self.pad_id,
            self.UNK_TOKEN: self.unk_id,
        }
        self.id_to_token: Dict[int, str] = {
            self.bos_id: self.BOS_TOKEN,
            self.eos_id: self.EOS_TOKEN,
            self.pad_id: self.PAD_TOKEN,
            self.unk_id: self.UNK_TOKEN,
        }

        # Initialize base ASCII bytes + byte representations
        self._init_base_vocab()

    def _init_base_vocab(self):
        # 256 byte tokens
        for b in range(256):
            ch = chr(b)
            if ch not in self.token_to_id:
                idx = len(self.token_to_id)
                self.token_to_id[ch] = idx
                self.id_to_token[idx] = ch

        # Common subword / punctuation / Telugu & technical tokens
        common_words = [
            "the", "be", "to", "of", "and", "a", "in", "that", "have", "I",
            "it", "for", "not", "on", "with", "he", "as", "you", "do", "at",
            "this", "but", "his", "by", "from", "they", "we", "say", "her", "she",
            "or", "an", "will", "my", "one", "all", "would", "there", "their", "what",
            "so", "up", "out", "if", "about", "who", "get", "which", "go", "me",
            "search", "research", "evidence", "claim", "source", "citation", "verify",
            "stone", "ai", "model", "query", "url", "https", "http", "www", "com",
            "code", "python", "def", "class", "return", "import", "true", "false",
            "number", "employees", "company", "revenue", "annual", "latest", "report",
            "నమస్కారం", "ఎలా", "ఉన్నారు", "తెలుగు", "సమాచారం", "శోధన", "పరిశోధన"
        ]
        for w in common_words:
            if w not in self.token_to_id and len(self.token_to_id) < self.vocab_size:
                idx = len(self.token_to_id)
                self.token_to_id[w] = idx
                self.id_to_token[idx] = w

    def encode(self, text: str, add_special_tokens: bool = True) -> List[int]:
        """Encodes text to a sequence of token IDs."""
        if not text:
            return [self.bos_id, self.eos_id] if add_special_tokens else []

        tokens: List[int] = []
        if add_special_tokens:
            tokens.append(self.bos_id)

        # Regex tokenization pattern supporting Telugu, words, URLs, numbers, whitespace
        pattern = re.compile(r'https?://\S+|[\u0C00-\u0C7F]+|[A-Za-z]+|[0-9]+|\s+|[^\s\w]', re.UNICODE)
        words = pattern.findall(text)

        for word in words:
            if word in self.token_to_id:
                tokens.append(self.token_to_id[word])
            else:
                # Sub-byte fallback
                for char in word:
                    if char in self.token_to_id:
                        tokens.append(self.token_to_id[char])
                    else:
                        # Encode utf-8 bytes
                        for b in char.encode('utf-8'):
                            ch = chr(b)
                            tokens.append(self.token_to_id.get(ch, self.unk_id))

        if add_special_tokens:
            tokens.append(self.eos_id)

        return tokens

    def decode(self, token_ids: List[int], skip_special_tokens: bool = True) -> str:
        """Decodes token IDs back to a string."""
        chars: List[str] = []
        for tid in token_ids:
            if skip_special_tokens and tid in (self.bos_id, self.eos_id, self.pad_id):
                continue
            token = self.id_to_token.get(tid, "")
            chars.append(token)

        # Reconstruct string handling byte values
        raw_str = "".join(chars)
        # Attempt to decode any raw byte surrogates gracefully
        try:
            return raw_str.encode('latin1').decode('utf-8')
        except Exception:
            return raw_str

    def batch_encode(
        self,
        texts: List[str],
        max_length: Optional[int] = None,
        padding: bool = True,
        truncation: bool = True,
        add_special_tokens: bool = True
    ) -> Dict[str, torch.Tensor]:
        """Batch encodes multiple texts into padded PyTorch tensors."""
        all_ids = [self.encode(t, add_special_tokens=add_special_tokens) for t in texts]

        if max_length is None:
            max_len = max(len(ids) for ids in all_ids) if all_ids else 0
        else:
            max_len = max_length

        batch_input_ids = []
        batch_attention_mask = []

        for ids in all_ids:
            if truncation and len(ids) > max_len:
                ids = ids[:max_len]
            seq_len = len(ids)
            mask = [1] * seq_len

            if padding and seq_len < max_len:
                pad_len = max_len - seq_len
                ids = ids + [self.pad_id] * pad_len
                mask = mask + [0] * pad_len

            batch_input_ids.append(ids)
            batch_attention_mask.append(mask)

        return {
            "input_ids": torch.tensor(batch_input_ids, dtype=torch.long),
            "attention_mask": torch.tensor(batch_attention_mask, dtype=torch.long),
        }

    def train(self, corpus: Union[str, List[str]], max_vocab_size: Optional[int] = None):
        """Builds vocabulary frequencies from a training corpus."""
        target_vocab_size = max_vocab_size or self.vocab_size
        if isinstance(corpus, str):
            corpus = [corpus]

        freqs: Dict[str, int] = {}
        pattern = re.compile(r'https?://\S+|[\u0C00-\u0C7F]+|[A-Za-z]+|[0-9]+|\s+|[^\s\w]', re.UNICODE)
        for doc in corpus:
            tokens = pattern.findall(doc)
            for t in tokens:
                freqs[t] = freqs.get(t, 0) + 1

        sorted_tokens = sorted(freqs.items(), key=lambda x: x[1], reverse=True)
        for token, _ in sorted_tokens:
            if len(self.token_to_id) >= target_vocab_size:
                break
            if token not in self.token_to_id:
                idx = len(self.token_to_id)
                self.token_to_id[token] = idx
                self.id_to_token[idx] = token

    def save(self, path: str):
        """Saves tokenizer state to JSON file."""
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        data = {
            "vocab_size": self.vocab_size,
            "bos_id": self.bos_id,
            "eos_id": self.eos_id,
            "pad_id": self.pad_id,
            "unk_id": self.unk_id,
            "token_to_id": self.token_to_id,
        }
        with open(path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)

    @classmethod
    def load(cls, path: str) -> "StoneTokenizer":
        """Loads tokenizer from a JSON file."""
        with open(path, "r", encoding="utf-8") as f:
            data = json.load(f)

        tokenizer = cls(vocab_size=data.get("vocab_size", 32000))
        tokenizer.bos_id = data.get("bos_id", 0)
        tokenizer.eos_id = data.get("eos_id", 1)
        tokenizer.pad_id = data.get("pad_id", 2)
        tokenizer.unk_id = data.get("unk_id", 3)
        tokenizer.token_to_id = data["token_to_id"]
        tokenizer.id_to_token = {int(v): k for k, v in tokenizer.token_to_id.items()}
        return tokenizer
