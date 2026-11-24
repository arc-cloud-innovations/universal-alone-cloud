"""
Zero-API-Key Real-Time Web & News Search Grounding Engine for ALONE Mistral AI.

Provides fresh, dated live web/news context (Google News RSS + DuckDuckGo Instant
Answer + Wikipedia REST) so both keyless local Ollama (ministral-3:3b) and Vercel
Mistral Bridge answer current-year (2026+) news, product releases, and live facts
with accurate dates and source attribution.
"""

from __future__ import annotations

import asyncio
import html
import logging
import re
import urllib.parse
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime
from typing import Any, Dict, List, Optional
import urllib.request
import json

try:
    import httpx
except ImportError:
    httpx = None

logger = logging.getLogger("alone.mistral.live_web")

FRESHNESS_TRIGGERS = (
    "2025", "2026", "2027", "this year", "latest", "newest", "new feature", "new features",
    "recent", "recently", "today", "yesterday", "this week", "this month", "breaking",
    "news", "announced", "announcement", "launch", "launched", "release", "released",
    "update", "updated", "updates", "trending",
    "who won", "score", "price", "stock", "weather", "version", "i/o", "wwdc", "keynote",
)

# Attribute & overview terms that represent evergreen or stable corporate facts, NOT live news
STABLE_ATTRIBUTE_TRIGGERS = (
    "ceo", "chief executive", "founder", "founders", "founded", "co-founder", "co-founders",
    "headquarters", "director", "directors", "board of directors", "capital", "pm",
    "prime minister", "president", "what is", "tell me about", "overview of", "who is",
    "explain", "describe",
)

EXPLICIT_NEWS_OVERRIDE = (
    "news", "breaking", "announced", "announcement", "launch", "launched", "release",
    "released", "roadmap", "event", "yesterday", "today", "this week", "keynote", "i/o", "wwdc",
)

TECH_ENTITY_TRIGGERS = (
    "google", "gemini", "openai", "chatgpt", "anthropic", "claude", "mistral", "apple",
    "microsoft", "copilot", "meta", "llama", "nvidia", "tesla", "android", "iphone",
    "samsung", "amazon", "aws", "github", "vercel", "supabase", "spacex",
)

CANONICAL_ENTITY_ALIASES: Dict[str, List[str]] = {
    "google": ["google", "alphabet", "sundar pichai", "gemini", "deepmind"],
    "alphabet": ["alphabet", "google", "sundar pichai"],
    "microsoft": ["microsoft", "satya nadella", "azure", "copilot", "windows"],
    "apple": ["apple", "tim cook", "iphone", "ipad", "macbook", "ios"],
    "nvidia": ["nvidia", "jensen huang", "geforce", "cuda", "h100", "blackwell"],
    "spotify": ["spotify", "daniel ek", "lorentzon"],
    "reliance": ["reliance", "ril", "mukesh ambani", "dhirubhai ambani", "jio"],
    "amazon": ["amazon", "andy jassy", "jeff bezos", "aws"],
    "meta": ["meta", "mark zuckerberg", "facebook", "instagram", "threads"],
    "openai": ["openai", "sam altman", "chatgpt"],
    "anthropic": ["anthropic", "dario amodei", "claude"],
    "tesla": ["tesla", "elon musk"],
    "mistral": ["mistral", "arthur mensch"],
}

FILLER_PATTERNS = [
    r"\b(?:hi|hello|hey|please|alone)\b",
    r"\b(?:i need|i want|give me|tell me|show me|can you tell me|can u tell me|what is|what are)\b",
    r"\b(?:from this year of|from this year|in this year|of this year)\b",
    r"\b(?:company|features? of|about the|about)\b",
]


class LiveWebSearchEngine:
    """Async multi-source real-time web and news retriever with zero API key required."""

    @classmethod
    def today_str(cls) -> str:
        return datetime.now(timezone.utc).strftime("%B %d, %Y")

    @classmethod
    def current_year(cls) -> int:
        return datetime.now(timezone.utc).year

    @classmethod
    async def _http_get(cls, url: str, headers: Optional[Dict[str, str]] = None, timeout: float = 6.0) -> Optional[bytes]:
        req_headers = headers or {"User-Agent": "Mozilla/5.0 (compatible; ALONE-AI-Assistant/2.0)"}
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
    def needs_live_web_search(cls, query: str) -> bool:
        ql = (query or "").lower().strip()
        if not ql or len(ql) < 4:
            return False

        has_explicit_news = any(re.search(rf"\b{re.escape(nw)}\b", ql) for nw in EXPLICIT_NEWS_OVERRIDE)
        is_stable_attribute = any(re.search(rf"\b{re.escape(att)}\b", ql) for att in STABLE_ATTRIBUTE_TRIGGERS)

        # 1. Stable corporate attributes (CEO, founders, directors, headquarters, capital, PM)
        # and general company overviews ("tell me about Google") MUST NOT trigger live news search
        # unless explicit breaking/news keywords are present.
        if is_stable_attribute and not has_explicit_news:
            return False

        # 2. Pure conceptual, coding, or definitional questions should NOT trigger news search
        is_conceptual = bool(re.search(r"^(?:what is (?:a|an|the)|how (?:does|to|do|can)|explain|define|difference between|why (?:is|are|do)|write|code)\b", ql))
        has_freshness = any(t in ql for t in FRESHNESS_TRIGGERS)

        if is_conceptual and not has_freshness and not has_explicit_news:
            return False

        if has_explicit_news:
            return True

        if has_freshness and not is_stable_attribute:
            return True

        if any(ent in ql for ent in TECH_ENTITY_TRIGGERS) and any(
            w in ql for w in ("new feature", "latest news", "recent news", "announced", "launch", "roadmap", "event", "release")
        ):
            return True

        if re.search(r"\b(latest news on|news about|what happened to|stock price of|current weather in|who is winning)\b", ql):
            return True

        return False

    @classmethod
    def refine_search_query(cls, raw_query: str) -> str:
        """Converts casual conversational prompts into clean, high-recall search queries."""
        q = re.sub(r"[?!.,;:]+", " ", (raw_query or "").strip())
        ql = q.lower()
        for pat in FILLER_PATTERNS:
            ql = re.sub(pat, " ", ql, flags=re.IGNORECASE)
        ql = re.sub(r"\s+", " ", ql).strip()
        if len(ql) < 3:
            ql = q.strip()

        # If user asked about "new feature" / "this year" without explicit year, append current year
        year_str = str(cls.current_year())
        if ("this year" in raw_query.lower() or "latest news" in raw_query.lower() or "new feature" in raw_query.lower()) and year_str not in ql:
            ql = f"{ql} {year_str}"
        return ql[:140]

    @classmethod
    def _clean_html(cls, text: str) -> str:
        if not text:
            return ""
        unescaped = html.unescape(text)
        no_tags = re.sub(r"<[^>]+>", " ", unescaped)
        return re.sub(r"\s+", " ", no_tags).strip()

    @classmethod
    def _format_pub_date(cls, raw_date: str) -> str:
        if not raw_date:
            return ""
        try:
            dt = parsedate_to_datetime(raw_date)
            return dt.strftime("%B %d, %Y")
        except Exception:
            return raw_date[:16]

    @classmethod
    async def _fetch_google_news_rss(cls, search_query: str, max_items: int = 8) -> List[Dict[str, Any]]:
        encoded = urllib.parse.quote(search_query)
        url = f"https://news.google.com/rss/search?q={encoded}&hl=en-US&gl=US&ceid=US:en"
        headers = {"User-Agent": "Mozilla/5.0 (compatible; ALONE-AI-Assistant/2.0)"}

        results: List[Dict[str, Any]] = []
        try:
            content = await cls._http_get(url, headers=headers, timeout=6.0)
            if not content:
                return []
            root = ET.fromstring(content)
            seen_titles = set()
            for item in root.findall(".//item"):
                raw_title = (item.findtext("title") or "").strip()
                link = (item.findtext("link") or "").strip()
                pub_raw = (item.findtext("pubDate") or "").strip()
                source_el = item.find("source")
                publisher = (source_el.text or "").strip() if source_el is not None else ""

                # Google News titles often end with " - Publisher"
                title = raw_title
                if " - " in raw_title:
                    parts = raw_title.rsplit(" - ", 1)
                    title = parts[0].strip()
                    if not publisher:
                        publisher = parts[1].strip()

                norm_key = re.sub(r"[^a-z0-9]+", "", title.lower())[:55]
                if not title or norm_key in seen_titles:
                    continue
                seen_titles.add(norm_key)

                desc = cls._clean_html(item.findtext("description") or "")
                # Remove redundant title prefix inside RSS description
                if desc.lower().startswith(title.lower()):
                    desc = desc[len(title):].strip(" -|:")

                results.append({
                    "title": title,
                    "publisher": publisher or "Web News",
                    "date": cls._format_pub_date(pub_raw),
                    "summary": desc[:260] if desc and len(desc) > 25 else title,
                    "url": link,
                    "source_type": "news",
                })
                if len(results) >= max_items:
                    break
        except Exception as e:
            logger.warning(f"Google News RSS fetch warning: {e}")
        return results

    @classmethod
    async def _fetch_duckduckgo_instant(cls, search_query: str) -> Optional[Dict[str, Any]]:
        encoded = urllib.parse.quote(search_query)
        url = f"https://api.duckduckgo.com/?q={encoded}&format=json&no_html=1&skip_disambig=1"
        try:
            content = await cls._http_get(url, headers={"User-Agent": "ALONE-AI/2.0"}, timeout=4.0)
            if not content:
                return None
            data = json.loads(content.decode("utf-8", errors="ignore"))
            abstract = (data.get("AbstractText") or "").strip()
            heading = (data.get("Heading") or "").strip()
            if abstract:
                return {
                    "title": heading or search_query,
                    "publisher": data.get("AbstractSource") or "DuckDuckGo",
                    "date": cls.today_str(),
                    "summary": abstract[:320],
                    "url": data.get("AbstractURL") or "",
                    "source_type": "instant",
                }
        except Exception as e:
            logger.debug(f"DuckDuckGo instant warning: {e}")
        return None

    @classmethod
    async def search(cls, raw_query: str, max_results: int = 6, required_entity: Optional[str] = None) -> Dict[str, Any]:
        """
        Executes parallel live search and returns structured dated web/news results.
        Enforces Phase 4 Evidence Relevance Gate: If `required_entity` is provided,
        rejects candidate sources belonging to unrelated entities (e.g. discarding Nvidia news
        when active entity is Google).
        """
        refined = cls.refine_search_query(raw_query)
        news_task = cls._fetch_google_news_rss(refined, max_items=max_results * 2)
        ddg_task = cls._fetch_duckduckgo_instant(refined)

        news_items, ddg_item = await asyncio.gather(news_task, ddg_task, return_exceptions=True)

        combined: List[Dict[str, Any]] = []
        if isinstance(news_items, list):
            combined.extend(news_items)
        if isinstance(ddg_item, dict) and ddg_item:
            combined.append(ddg_item)

        # Secondary broader fallback if the first refined query returned fewer than 2 items
        if len(combined) < 2 and refined != raw_query.strip():
            fallback_items = await cls._fetch_google_news_rss(raw_query.strip(), max_items=max_results)
            if fallback_items:
                combined.extend(fallback_items)

        # Evidence Relevance Gate (Anti-Contamination filter)
        filtered: List[Dict[str, Any]] = []
        rejected_count = 0
        req_aliases: List[str] = []
        if required_entity:
            ent_key = required_entity.lower().strip()
            req_aliases = CANONICAL_ENTITY_ALIASES.get(ent_key, [ent_key])

        for item in combined:
            title_text = item.get("title", "")
            summary_text = item.get("summary", "")
            combined_text = f"{title_text} {summary_text}".lower()

            if req_aliases:
                matches_required = any(
                    re.search(rf"\b{re.escape(alias)}\b", combined_text) for alias in req_aliases
                )
                if not matches_required:
                    logger.info(
                        f"Evidence Relevance Gate REJECTED '{title_text}' (did not match required entity '{required_entity}')"
                    )
                    rejected_count += 1
                    continue

            filtered.append(item)

        top = filtered[:max_results]
        today = cls.today_str()

        lines: List[str] = [f"Live Web Search Results (Retrieved {today} for '{refined}'):"]
        for idx, item in enumerate(top, start=1):
            date_part = f" ({item['date']})" if item.get("date") else ""
            lines.append(
                f"{idx}. {item['title']} — {item['publisher']}{date_part}. {item['summary']}"
            )

        return {
            "today": today,
            "refined_query": refined,
            "count": len(top),
            "sources": top,
            "grounding_text": "\n".join(lines) if top else "",
            "required_entity": required_entity,
            "rejected_count": rejected_count,
        }

    @classmethod
    def synthesize_grounded_answer(
        cls,
        query: str,
        sources: List[Dict[str, Any]],
        today: str,
        user_rag_hint: str = "",
        target_language: str = "english",
    ) -> str:
        """
        Produces a crisp, dated, well-structured editorial response directly from verified
        live web/news articles when no external cloud LLM key is configured.
        """
        if not sources:
            return ""

        header = f"As of {today}, here are the latest verified updates for your question:\n"
        bullets: List[str] = []
        item_counter = 1
        for src in sources:
            title = src.get("title", "").strip()
            # Clean leading numbers if title starts with "1. " or "1) "
            title = re.sub(r"^\d+[\.\)]\s*", "", title)
            if not title or len(title) < 5:
                continue

            pub = src.get("publisher", "").strip()
            date_str = src.get("date", "").strip()
            meta_tag = f"{pub}, {date_str}" if (pub and date_str) else (pub or date_str)
            line = f"{item_counter}. {title}"
            if meta_tag:
                line += f" ({meta_tag})"
            bullets.append(line)
            item_counter += 1
            if len(bullets) >= 6:
                break

        if not bullets:
            return ""

        body = "\n".join(bullets)
        tail = ""
        if user_rag_hint:
            tail = f"\n\nConnected to your ALONE workspace: {user_rag_hint}"
        elif target_language == "telugu":
            tail = "\n\n(మీరు ఏ అంశాన్ని తెలుగులో మరింత వివరంగా తెలుసుకోవాలనుకుంటున్నారో అడగండి.)"
        else:
            tail = "\n\nAsk me to dive deeper into any of these updates or compare how they relate to your ALONE projects."

        return f"{header}\n{body}{tail}"
