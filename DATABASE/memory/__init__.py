"""Stone Personal Memory & User Understanding (Stone 1.1 + Stone 3.0).

Provides backward-compatible research memory models alongside Stone 3.0
personal memory, semantic, episodic, preference, project, task, and context engines.
"""

# Stone 1.1 legacy exports
from .memory_models import (
    MemoryScope,
    ResearchSessionRecord,
    ResearchObjectiveRecord,
    ConversationTurnRecord,
    ConversationMemorySummary,
    LongTermUserMemoryRecord,
    WebKnowledgeCacheRecord,
)
from .memory_policy import MemoryPolicy
from .research_memory import ResearchSessionMemory
from .conversation_memory import ConversationMemory
from .memory_retriever import MemoryRetriever
from .memory_writer import MemoryWriter

# Stone 3.0 exports
from .models import (
    Memory,
    MemoryType,
    MemoryCategory,
    MemorySource,
    MemoryStatus,
    MemoryVersion,
    CandidateMemory,
    ConversationMessage,
    ConversationSummary,
    UserProfileContext,
)
from .schemas import (
    MemoryCreateRequest,
    MemoryUpdateRequest,
    MemorySearchFilters,
    MemorySearchRequest,
    MemoryListResponse,
    RememberRequest,
    ForgetRequest,
    ForgetResponse,
    MemoryContextBlock,
)
from .repository import MemoryRepository
from .embeddings import EmbeddingProvider, LocalDeterministicEmbeddingProvider, cosine_similarity
from .index import MemoryIndex
from .privacy import MemoryPrivacyGuard
from .permissions import MemoryPermissionGuard, MemoryPermissionError
from .deletion import MemoryDeletionManager
from .classifier import MemoryClassifier
from .importance import MemoryImportanceScorer
from .conflict import MemoryConflictDetector
from .updater import MemoryUpdater
from .decay import MemoryDecayManager
from .extractor import MemoryExtractor
from .ranking import MemoryRanker
from .retrieval import MemoryRetrieverService
from .summarizer import ConversationSummarizer
from .context import MemoryContextBuilder
from .inspection import MemoryInspector
from .service import MemoryService
from .manager import MemoryManager

__all__ = [
    # Legacy 1.1
    "MemoryScope",
    "ResearchSessionRecord",
    "ResearchObjectiveRecord",
    "ConversationTurnRecord",
    "ConversationMemorySummary",
    "LongTermUserMemoryRecord",
    "WebKnowledgeCacheRecord",
    "MemoryPolicy",
    "ResearchSessionMemory",
    "ConversationMemory",
    "MemoryRetriever",
    "MemoryWriter",
    # Stone 3.0
    "Memory",
    "MemoryType",
    "MemoryCategory",
    "MemorySource",
    "MemoryStatus",
    "MemoryVersion",
    "CandidateMemory",
    "ConversationMessage",
    "ConversationSummary",
    "UserProfileContext",
    "MemoryCreateRequest",
    "MemoryUpdateRequest",
    "MemorySearchFilters",
    "MemorySearchRequest",
    "MemoryListResponse",
    "RememberRequest",
    "ForgetRequest",
    "ForgetResponse",
    "MemoryContextBlock",
    "MemoryRepository",
    "EmbeddingProvider",
    "LocalDeterministicEmbeddingProvider",
    "cosine_similarity",
    "MemoryIndex",
    "MemoryPrivacyGuard",
    "MemoryPermissionGuard",
    "MemoryPermissionError",
    "MemoryDeletionManager",
    "MemoryClassifier",
    "MemoryImportanceScorer",
    "MemoryConflictDetector",
    "MemoryUpdater",
    "MemoryDecayManager",
    "MemoryExtractor",
    "MemoryRanker",
    "MemoryRetrieverService",
    "ConversationSummarizer",
    "MemoryContextBuilder",
    "MemoryInspector",
    "MemoryService",
    "MemoryManager",
]
