"""STONE 1.0 High-Performance REST API.
Exposes Search, Research, Deep Research, Evidence Verification, and Generation endpoints.
Zero external LLM dependencies. Strictly returns system error if Stone checkpoint is unavailable.
"""

from fastapi import FastAPI, HTTPException, BackgroundTasks
from pydantic import BaseModel, Field
from typing import List, Dict, Any, Optional
import uuid
import time
import os

from stone.research.researcher import StoneResearcher
from stone.model.stone_model import StoneModel
from stone.model.config import StoneConfig
from stone.model.generation import StoneGenerator
from stone.tokenizer.stone_tokenizer import StoneTokenizer

app = FastAPI(
    title="STONE 1.0 API",
    description="Independent Search & Research Intelligence Model API",
    version="1.0.0",
)

# Global in-memory storage for research sessions
_research_sessions: Dict[str, Dict[str, Any]] = {}

# Master Researcher Instance
_researcher = StoneResearcher()

# Model and Tokenizer singletons
_stone_model: Optional[StoneModel] = None
_stone_tokenizer: Optional[StoneTokenizer] = None


def get_stone_model() -> StoneModel:
    global _stone_model
    if _stone_model is None:
        checkpoint_path = os.environ.get("STONE_CHECKPOINT_PATH", "checkpoints/stone_final.pt")
        if os.path.exists(checkpoint_path):
            import torch
            ckpt = torch.load(checkpoint_path, map_location="cpu")
            cfg = StoneConfig(**ckpt.get("config", {}))
            _stone_model = StoneModel(cfg)
            _stone_model.load_state_dict(ckpt["model_state_dict"])
            _stone_model.eval()
        else:
            raise HTTPException(
                status_code=503,
                detail="Stone model checkpoint unavailable.",
            )
    return _stone_model


def get_stone_tokenizer() -> StoneTokenizer:
    global _stone_tokenizer
    if _stone_tokenizer is None:
        tok_path = os.environ.get("STONE_TOKENIZER_PATH", "stone_tokenizer.json")
        if os.path.exists(tok_path):
            _stone_tokenizer = StoneTokenizer.load(tok_path)
        else:
            _stone_tokenizer = StoneTokenizer()
    return _stone_tokenizer


# Request/Response schemas
class SearchRequest(BaseModel):
    query: str
    max_results: int = 5


class ResearchRequest(BaseModel):
    query: str
    mode: str = "deep"
    citations: bool = True


class GenerateRequest(BaseModel):
    prompt: str
    max_new_tokens: int = 128
    temperature: float = 0.7
    top_p: float = 0.9


@app.get("/v1/health")
def health_check():
    return {
        "status": "healthy",
        "system": "STONE 1.0",
        "identity": "Independent Search + Research Intelligence Engine",
        "dependencies": "No Mistral, No Ollama, No OpenAI, No external LLMs",
        "timestamp": time.time(),
    }


@app.post("/v1/search")
def search_endpoint(req: SearchRequest):
    results = _researcher.search_provider.search(req.query, max_results=req.max_results)
    return {
        "query": req.query,
        "count": len(results),
        "results": [
            {
                "title": r.title,
                "url": r.url,
                "snippet": r.snippet,
                "domain": r.domain,
                "rank": r.rank,
                "published_date": r.published_date,
            }
            for r in results
        ],
    }


@app.post("/v1/research")
def research_endpoint(req: ResearchRequest):
    research_id = str(uuid.uuid4())
    result = _researcher.execute_research(req.query, mode="deep")
    result["research_id"] = research_id
    _research_sessions[research_id] = result
    return result


@app.post("/v1/research/deep")
def deep_research_endpoint(req: ResearchRequest):
    research_id = str(uuid.uuid4())
    result = _researcher.execute_research(req.query, mode="exhaustive")
    result["research_id"] = research_id
    _research_sessions[research_id] = result
    return result


@app.post("/v1/generate")
def generate_endpoint(req: GenerateRequest):
    """Generates autoregressive text using the Stone Foundation Model.
    Strictly fails if checkpoint is unavailable without substituting another LLM.
    """
    model = get_stone_model()
    tokenizer = get_stone_tokenizer()
    generator = StoneGenerator(model, tokenizer)

    generated_text = generator.generate(
        prompt=req.prompt,
        max_new_tokens=req.max_new_tokens,
        temperature=req.temperature,
        top_p=req.top_p,
    )

    return {
        "model": "Stone 1.0",
        "prompt": req.prompt,
        "completion": generated_text,
    }


@app.get("/v1/research/{research_id}")
def get_research_status(research_id: str):
    if research_id not in _research_sessions:
        raise HTTPException(status_code=404, detail="Research session not found")
    return _research_sessions[research_id]


@app.get("/v1/research/{research_id}/sources")
def get_research_sources(research_id: str):
    if research_id not in _research_sessions:
        raise HTTPException(status_code=404, detail="Research session not found")
    return {"research_id": research_id, "sources": _research_sessions[research_id].get("sources", [])}


@app.get("/v1/research/{research_id}/claims")
def get_research_claims(research_id: str):
    if research_id not in _research_sessions:
        raise HTTPException(status_code=404, detail="Research session not found")
    return {"research_id": research_id, "claims": _research_sessions[research_id].get("claims", [])}
