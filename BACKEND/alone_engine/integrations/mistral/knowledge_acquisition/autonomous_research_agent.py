"""
ALONE Autonomous Research Agent.
Cognitive Core AKAI: Executes parallel multi-source factual discovery across Wikipedia, DuckDuckGo, and Web.
"""

from __future__ import annotations

import asyncio
import json
import logging
import re
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from typing import Any, Dict, List, Optional

try:
    import httpx
except ImportError:
    httpx = None

from .models import SourceCitation, SourceReliabilityTier
from .source_intelligence import SourceIntelligence

logger = logging.getLogger("alone.mistral.research")


class AutonomousResearchAgent:
    """Async multi-source factual research agent with zero required API keys."""

    @classmethod
    async def _http_get(cls, url: str, headers: Optional[Dict[str, str]] = None, timeout: float = 5.0) -> Optional[bytes]:
        req_headers = headers or {"User-Agent": "Mozilla/5.0 (compatible; ALONE-AKAI/2.0; +https://aloneengine.vercel.app)"}
        if httpx is not None:
            try:
                async with httpx.AsyncClient(timeout=timeout, follow_redirects=True) as client:
                    resp = await client.get(url, headers=req_headers)
                    if resp.status_code == 200:
                        return resp.content
            except Exception as e:
                logger.debug(f"httpx GET error for {url}: {e}")
        # Urllib sync fallback run in async thread
        try:
            def _sync_fetch():
                req = urllib.request.Request(url, headers=req_headers)
                with urllib.request.urlopen(req, timeout=timeout) as response:
                    if 200 <= response.status < 300:
                        return response.read()
                return None
            return await asyncio.to_thread(_sync_fetch)
        except Exception as e:
            logger.debug(f"urllib GET error for {url}: {e}")
            return None

    @classmethod
    async def research_wikipedia_summary(cls, entity_name: str) -> Optional[Dict[str, Any]]:
        """Queries Wikipedia REST API for canonical encyclopedic summary."""
        clean = re.sub(r"\b(?:company|corporation|inc|ltd|limited|the|about)\b", "", entity_name, flags=re.IGNORECASE).strip()
        candidates = [clean]
        # Canonical disambiguation mappings
        if clean.lower() in ("airtel", "bharti airtel"):
            candidates = ["Bharti_Airtel", "Airtel_India", "Bharti_Enterprises"]
        elif clean.lower() in ("reliance", "ril"):
            candidates = ["Reliance_Industries"]
        elif clean.lower() in ("meta", "facebook"):
            candidates = ["Meta_Platforms"]

        for cand in candidates:
            encoded = urllib.parse.quote(cand.replace(" ", "_"))
            url = f"https://en.wikipedia.org/api/rest_v1/page/summary/{encoded}"
            data = await cls._http_get(url, timeout=4.5)
            if not data:
                continue
            try:
                js = json.loads(data.decode("utf-8", errors="ignore"))
                extract = (js.get("extract") or "").strip()
                title = (js.get("title") or cand).strip()
                desc = (js.get("description") or "").strip()
                page_url = js.get("content_urls", {}).get("desktop", {}).get("page") or f"https://en.wikipedia.org/wiki/{encoded}"

                if extract and len(extract) > 40:
                    return {
                        "source": "Wikipedia",
                        "title": title,
                        "description": desc,
                        "extract": extract,
                        "url": page_url,
                        "tier": SourceReliabilityTier.TIER_1_PRIMARY,
                        "raw": js,
                    }
            except Exception as e:
                logger.debug(f"Wikipedia parse error: {e}")
        return None

    @classmethod
    async def research_duckduckgo_instant(cls, entity_name: str) -> Optional[Dict[str, Any]]:
        """Queries DuckDuckGo Instant Answer API for disambiguated overview."""
        encoded = urllib.parse.quote(entity_name)
        url = f"https://api.duckduckgo.com/?q={encoded}&format=json&no_html=1&skip_disambig=1"
        data = await cls._http_get(url, headers={"User-Agent": "ALONE-AKAI/2.0"}, timeout=3.5)
        if not data:
            return None
        try:
            js = json.loads(data.decode("utf-8", errors="ignore"))
            abstract = (js.get("AbstractText") or "").strip()
            heading = (js.get("Heading") or entity_name).strip()
            abs_url = js.get("AbstractURL") or ""
            source = js.get("AbstractSource") or "DuckDuckGo"

            if abstract and len(abstract) > 30:
                return {
                    "source": f"DuckDuckGo ({source})",
                    "title": heading,
                    "extract": abstract,
                    "url": abs_url,
                    "tier": SourceReliabilityTier.TIER_2_AUTHORITATIVE,
                    "raw": js,
                }
        except Exception as e:
            logger.debug(f"DuckDuckGo parse error: {e}")
        return None

    @classmethod
    async def research_entity(cls, entity_name: str, category: str = "company") -> Dict[str, Any]:
        """
        Executes parallel multi-source factual discovery for an unknown or partially-known entity.
        Returns a rich research dossier with citations and extracted candidate facts.
        """
        now_iso = datetime.now(timezone.utc).isoformat()
        wiki_task = cls.research_wikipedia_summary(entity_name)
        ddg_task = cls.research_duckduckgo_instant(entity_name)

        wiki_res, ddg_res = await asyncio.gather(wiki_task, ddg_task, return_exceptions=True)

        found_sources: List[Dict[str, Any]] = []
        citations: List[SourceCitation] = []

        if isinstance(wiki_res, dict) and wiki_res:
            found_sources.append(wiki_res)
            citations.append(
                SourceIntelligence.evaluate_source(
                    source_name=wiki_res["source"],
                    url=wiki_res["url"],
                    retrieved_at=now_iso,
                    snippet=wiki_res["extract"],
                )
            )

        if isinstance(ddg_res, dict) and ddg_res:
            found_sources.append(ddg_res)
            citations.append(
                SourceIntelligence.evaluate_source(
                    source_name=ddg_res["source"],
                    url=ddg_res["url"],
                    retrieved_at=now_iso,
                    snippet=ddg_res["extract"],
                )
            )

        # Build combined candidate text
        extracts = [s["extract"] for s in found_sources if s.get("extract")]
        combined_text = "\n\n".join(extracts)

        canonical_name = entity_name.title()
        if found_sources:
            canonical_name = found_sources[0].get("title") or canonical_name

        authority_score = SourceIntelligence.calculate_source_authority_score(citations)

        return {
            "entity_name": canonical_name,
            "queried_entity": entity_name,
            "category": category,
            "has_findings": len(found_sources) > 0,
            "sources_count": len(found_sources),
            "citations": citations,
            "combined_evidence": combined_text,
            "primary_source": found_sources[0] if found_sources else None,
            "authority_score": authority_score,
            "retrieved_at": now_iso,
        }
