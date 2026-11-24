"""Passage Splitter for Stone Research Core 1.0 (Section 7 & 17).

Splits long document text into context-preserving passages with boundary awareness
and overlap to prepare for evidence extraction.
"""
import re
from typing import List, Optional
from backend.stone.schemas.source import SourcePassage


class PassageSplitter:
    """Chunks documents into coherent passages."""

    def __init__(
        self,
        target_words: int = 250,
        overlap_words: int = 30
    ):
        self.target_words = target_words
        self.overlap_words = overlap_words

    def split_passages(
        self,
        clean_text: str,
        source_id: str,
        heading: Optional[str] = None
    ) -> List[SourcePassage]:
        """Splits document text into SourcePassage objects."""
        if not clean_text or not clean_text.strip():
            return []

        # Split into paragraphs first
        paragraphs = [p.strip() for p in clean_text.split("\n\n") if p.strip()]
        if not paragraphs:
            paragraphs = [clean_text.strip()]

        passages: List[SourcePassage] = []
        current_chunk_words: List[str] = []
        position = 0

        for para in paragraphs:
            words = para.split()
            if not words:
                continue

            # If adding this paragraph keeps us within target or slightly over
            if len(current_chunk_words) + len(words) <= self.target_words:
                current_chunk_words.extend(words)
            else:
                # If current chunk already has words, flush it
                if current_chunk_words:
                    passage_text = " ".join(current_chunk_words)
                    passages.append(
                        SourcePassage(
                            source_id=source_id,
                            text=passage_text,
                            heading=heading,
                            position=position,
                            token_count=int(len(current_chunk_words) * 1.3),
                        )
                    )
                    position += 1

                    # Retain overlap words
                    if self.overlap_words > 0 and len(current_chunk_words) > self.overlap_words:
                        current_chunk_words = current_chunk_words[-self.overlap_words:]
                    else:
                        current_chunk_words = []

                # If paragraph itself is larger than target_words, chunk it by sentences
                if len(words) > self.target_words:
                    sentences = re.split(r"(?<=[.!?])\s+", para)
                    for sent in sentences:
                        sent_words = sent.split()
                        if len(current_chunk_words) + len(sent_words) <= self.target_words:
                            current_chunk_words.extend(sent_words)
                        else:
                            if current_chunk_words:
                                p_text = " ".join(current_chunk_words)
                                passages.append(
                                    SourcePassage(
                                        source_id=source_id,
                                        text=p_text,
                                        heading=heading,
                                        position=position,
                                        token_count=int(len(current_chunk_words) * 1.3),
                                    )
                                )
                                position += 1
                                current_chunk_words = current_chunk_words[-self.overlap_words:] if len(current_chunk_words) > self.overlap_words else []
                            current_chunk_words.extend(sent_words)
                else:
                    current_chunk_words.extend(words)

        # Flush remaining words
        if current_chunk_words:
            passage_text = " ".join(current_chunk_words)
            passages.append(
                SourcePassage(
                    source_id=source_id,
                    text=passage_text,
                    heading=heading,
                    position=position,
                    token_count=int(len(current_chunk_words) * 1.3),
                )
            )

        return passages
