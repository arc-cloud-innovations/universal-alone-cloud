"""
ALONE Smart Intent & Response Intelligence (SIRI).
Understands the actual intention behind a user's prompt before generating an answer:
1. Intent: What does the user want? (FIND_PERSON, FIND_FOUNDERS, EXPLANATION, DEVICE_ACTION, etc.)
2. Entity: What are they asking about? (Company, Person, Repository, Technology)
3. Attribute: What specific information is requested? (CEO, Founder, Date, Battery, Description)
4. Response Depth: Level 1 (EXACT), Level 2 (SHORT), Level 3 (DETAILED), Level 4 (DEEP_RESEARCH), Level 5 (TASK_EXECUTION).

Enforces:
- Understand first. Answer exactly. Explain only when requested. Execute only when intended.
- Never confuse a request for a name with a request for a biography.
- Never execute an app action merely because the app was mentioned in a conceptual question.
"""

import enum
import logging
import re
from typing import Any, Dict, List, Optional, Tuple

logger = logging.getLogger("alone.mistral.siri")


class ResponseDepth(str, enum.Enum):
    EXACT = "EXACT"                  # Level 1: Minimal fact, person name only, date, number
    SHORT = "SHORT"                  # Level 2: 1-2 concise sentences
    DETAILED = "DETAILED"            # Level 3: Structured background, career, multi-point explanation
    DEEP_RESEARCH = "DEEP_RESEARCH"  # Level 4: Comprehensive research, comparison, synthesis
    TASK_EXECUTION = "TASK_EXECUTION"# Level 5: Native device hardware or GitHub API action


class SiriIntentType(str, enum.Enum):
    FIND_PERSON = "FIND_PERSON"
    FIND_FOUNDERS = "FIND_FOUNDERS"
    FIND_DIRECTORS = "FIND_DIRECTORS"
    FIND_ATTRIBUTE = "FIND_ATTRIBUTE"
    PERSON_PROFILE = "PERSON_PROFILE"
    COMPANY_EXPLANATION = "COMPANY_EXPLANATION"
    DEVICE_ACTION = "DEVICE_ACTION"
    GITHUB_ACTION = "GITHUB_ACTION"
    MATH_CALCULATION = "MATH_CALCULATION"
    RESEARCH_TOPIC = "RESEARCH_TOPIC"
    CONVERSATIONAL = "CONVERSATIONAL"


class OutputFormat(str, enum.Enum):
    PERSON_NAME_ONLY = "PERSON_NAME_ONLY"
    NAMES_ONLY = "NAMES_ONLY"
    NAMES_WITH_ROLES = "NAMES_WITH_ROLES"
    SHORT_FACT = "SHORT_FACT"
    STRUCTURED_EXPLANATION = "STRUCTURED_EXPLANATION"
    NUMBERED_RESEARCH = "NUMBERED_RESEARCH"
    ACTION_RESULT = "ACTION_RESULT"


# Authoritative corporate & executive facts for instant, exact resolution without search overhead
AUTHORITATIVE_EXECUTIVE_FACTS: Dict[str, Dict[str, Any]] = {
    "google": {
        "ceo": "Sundar Pichai",
        "founders": "Larry Page and Sergey Brin",
        "parent": "Alphabet Inc.",
        "founded_year": "1998",
        "directors": "Sundar Pichai, Ruth Porat, John Hennessy, Sergey Brin, Larry Page",
        "description": "Google is an American multinational technology company specializing in online search, cloud computing, artificial intelligence, and computer hardware.",
        "cloud": "Google Cloud Platform (GCP) provides modular cloud services including computing, data storage, data analytics, and machine learning alongside the Vertex AI suite.",
        "ceo_profile": "Sundar Pichai is the CEO of Alphabet and Google. Born in Madurai, India, he studied at IIT Kharagpur, Stanford, and Wharton, joined Google in 2004, led the development of Chrome and Android, and was appointed Google CEO in 2015 and Alphabet CEO in 2019.",
    },
    "alphabet": {
        "ceo": "Sundar Pichai",
        "founders": "Larry Page and Sergey Brin",
        "founded_year": "2015",
        "directors": "Sundar Pichai, Ruth Porat, John Hennessy, Sergey Brin, Larry Page",
        "description": "Alphabet Inc. is the parent conglomerate of Google and former Google subsidiaries.",
    },
    "apple": {
        "ceo": "Tim Cook",
        "founders": "Steve Jobs, Steve Wozniak, and Ronald Wayne",
        "founded_year": "1976",
        "description": "Apple is an American multinational technology company known for the iPhone, Mac, iPad, iOS, and services.",
        "ceo_profile": "Tim Cook is the CEO of Apple Inc., having served previously as the company's chief operating officer under Steve Jobs before taking leadership in 2011.",
    },
    "microsoft": {
        "ceo": "Satya Nadella",
        "founders": "Bill Gates and Paul Allen",
        "founded_year": "1975",
        "description": "Microsoft is an American multinational technology corporation producing computer software, consumer electronics, and cloud services.",
        "cloud": "Microsoft Azure is Microsoft's enterprise cloud computing platform providing over 200 services across computing, networking, analytics, storage, and AI infrastructure.",
        "ceo_profile": "Satya Nadella is the Chairman and CEO of Microsoft, succeeding Steve Ballmer in 2014 and transforming the company around cloud computing and AI.",
    },
    "openai": {
        "ceo": "Sam Altman",
        "founders": "Sam Altman, Greg Brockman, Elon Musk, Ilya Sutskever, Wojciech Zaremba",
        "founded_year": "2015",
        "description": "OpenAI is an AI research organization dedicated to creating safe and beneficial artificial general intelligence.",
    },
    "anthropic": {
        "ceo": "Dario Amodei",
        "founders": "Dario Amodei, Daniela Amodei, Jack Clark, Sam McCandlish",
        "founded_year": "2021",
        "description": "Anthropic is an AI safety and research company that builds reliable, steerable AI systems such as Claude.",
    },
    "meta": {
        "ceo": "Mark Zuckerberg",
        "founders": "Mark Zuckerberg, Eduardo Saverin, Andrew McCollum, Dustin Moskovitz, Chris Hughes",
        "founded_year": "2004",
        "description": "Meta Platforms is an American technology conglomerate that owns Facebook, Instagram, Threads, and WhatsApp.",
    },
    "tesla": {
        "ceo": "Elon Musk",
        "founders": "Martin Eberhard and Marc Tarpenning",
        "founded_year": "2003",
        "description": "Tesla is an American multinational automotive and clean energy company specializing in electric vehicles and battery energy storage.",
    },
    "amazon": {
        "ceo": "Andy Jassy",
        "founders": "Jeff Bezos",
        "founded_year": "1994",
        "description": "Amazon is an American multinational technology company focusing on e-commerce, cloud computing, online advertising, and digital streaming.",
    },
    "nvidia": {
        "ceo": "Jensen Huang",
        "founders": "Jensen Huang, Chris Malachowsky, Curtis Priem",
        "founded_year": "1993",
        "description": "NVIDIA is an American technology company that designs graphics processing units (GPUs) and systems-on-a-chip for high-performance AI computing.",
    },
    "youtube": {
        "description": "YouTube is a global online video-sharing and social media platform owned by Google, allowing users to watch, upload, stream, and discover video content.",
    },
    "spotify": {
        "ceo": "Daniel Ek",
        "founders": "Daniel Ek and Martin Lorentzon",
        "co_founders": "Daniel Ek and Martin Lorentzon",
        "founded_year": "2006",
        "directors": "Daniel Ek (Chairman & CEO), Martin Lorentzon (Vice Chairman), Christopher Marshall, Barry McCarthy, Shishir Mehrotra, Heidi O'Neill, Ted Sarandos",
        "director_overview": "At Spotify, co-founder Daniel Ek serves as Chief Executive Officer and Chairman of the Board of Directors, while co-founder Martin Lorentzon serves as Vice Chairman of the Board.",
        "description": "Spotify is a global audio streaming and media services provider founded in 2006 by Daniel Ek and Martin Lorentzon.",
    },
    "reliance": {
        "ceo": "Mukesh Ambani",
        "founders": "Dhirubhai Ambani",
        "founded_year": "1958",
        "directors": "Mukesh Ambani (Chairman & MD), Nita Ambani, Isha Ambani, Akash Ambani, Anant Ambani",
        "director_overview": "Mukesh Ambani serves as Chairman and Managing Director of Reliance Industries, which was established by founder Dhirubhai Ambani in 1958.",
        "description": "Reliance Industries Limited is an Indian multinational conglomerate founded by Dhirubhai Ambani in 1958, spanning energy, petrochemicals, telecommunications (Jio), retail, and media.",
    },
    "mistral": {
        "ceo": "Arthur Mensch",
        "founders": "Arthur Mensch, Guillaume Lample, and Timothée Lacroix",
        "founded_year": "2023",
        "description": "Mistral AI is a leading European artificial intelligence company developing frontier open-weights and enterprise models including Mistral Large, Codestral, and Ministral.",
    },
    "github": {
        "description": "GitHub is a leading developer cloud platform for version control, collaboration, and software project hosting using Git.",
    },
}


class SiriAnalysis:
    """Structured understanding of user intent and response boundaries."""

    def __init__(
        self,
        query: str,
        intent: SiriIntentType,
        entity: Optional[str] = None,
        attribute: Optional[str] = None,
        response_depth: ResponseDepth = ResponseDepth.SHORT,
        output_format: OutputFormat = OutputFormat.SHORT_FACT,
        exact_fact_match: Optional[str] = None,
        requires_current_data: bool = False,
    ):
        self.query = query
        self.intent = intent
        self.entity = entity
        self.attribute = attribute
        self.response_depth = response_depth
        self.output_format = output_format
        self.exact_fact_match = exact_fact_match
        self.requires_current_data = requires_current_data

    def to_dict(self) -> Dict[str, Any]:
        return {
            "query": self.query,
            "intent": self.intent.value,
            "entity": self.entity,
            "attribute": self.attribute,
            "response_depth": self.response_depth.value,
            "output_format": self.output_format.value,
            "exact_fact_match": self.exact_fact_match,
            "requires_current_data": self.requires_current_data,
        }


class SmartIntentIntelligence:
    """
    ALONE Smart Intent & Response Intelligence (SIRI).
    Classifies user intent, subject entity, requested attribute, and strictly determines
    response depth (Level 1 Exact to Level 5 Execution).
    """

    @classmethod
    def analyze(cls, query: str) -> SiriAnalysis:
        raw = query.strip()
        ql = raw.lower()

        # -------------------------------------------------------------
        # 1. Instruction Following: Detect explicit 'Name Only' / 'Just Name'
        # -------------------------------------------------------------
        explicit_name_only = bool(re.search(
            r"\b(?:just (?:the )?name|name only|only (?:the )?name|names only|only names|who is the person|name of the person)\b",
            ql
        ))

        # -------------------------------------------------------------
        # 2. Distinguish Conceptual Questions vs. Device Commands
        # e.g. "What is YouTube?" vs "Open YouTube"
        # -------------------------------------------------------------
        is_definitional_what_is = re.search(
            r"^(?:what is|what's|define|who is|explain|tell me about)\s+(?:a|an|the\s+)?([a-zA-Z0-9 ._-]{2,30})\??$",
            ql
        )
        is_action_open = bool(re.search(
            r"^(?:open|launch|start|run|play)\s+(?:the\s+)?([a-zA-Z0-9 ._-]{2,30})(?:\s+app)?$",
            ql
        )) and not bool(is_definitional_what_is)

        # -------------------------------------------------------------
        # 3. Detect Entities (Companies, Platforms, Technologies)
        # -------------------------------------------------------------
        detected_entity: Optional[str] = None
        for key in AUTHORITATIVE_EXECUTIVE_FACTS:
            if key in ql:
                detected_entity = key
                break
        if not detected_entity:
            for tech in ("youtube", "spotify", "chrome", "github", "whatsapp", "arc-cloud-cli", "alone"):
                if tech in ql:
                    detected_entity = tech
                    break

        # -------------------------------------------------------------
        # 4. Attribute Detection (CEO, Founder, Directors, Career, Date)
        # -------------------------------------------------------------
        detected_attribute: Optional[str] = None
        if any(w in ql for w in ["ceo", "chief executive"]):
            detected_attribute = "ceo"
        elif any(w in ql for w in ["founder", "founders", "founded", "who started"]):
            detected_attribute = "founders"
        elif any(w in ql for w in ["director", "directors", "board"]):
            detected_attribute = "directors"
        elif any(w in ql for w in ["cloud", "cloud platform", "gcp", "azure", "aws"]):
            detected_attribute = "cloud"
        elif any(w in ql for w in ["career", "background", "biography", "profile"]):
            detected_attribute = "career"
        elif any(w in ql for w in ["achievement", "achievements", "failure", "failures", "strategy"]):
            detected_attribute = "strategy"

        # -------------------------------------------------------------
        # 5. Depth & Intent Classification
        # -------------------------------------------------------------

        # CASE A: Explicit Person / Name / Corporate Attribute Query (Level 1 — EXACT or Level 2 — SHORT)
        if detected_entity in AUTHORITATIVE_EXECUTIVE_FACTS and detected_attribute in ("ceo", "founders", "directors", "cloud"):
            facts = AUTHORITATIVE_EXECUTIVE_FACTS[detected_entity]
            company_title = detected_entity.title()

            # Cloud platform handling
            if detected_attribute == "cloud":
                cloud_val = facts.get("cloud")
                if cloud_val:
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.COMPANY_EXPLANATION,
                        entity=company_title,
                        attribute="CLOUD",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=cloud_val,
                    )

            # If user explicitly asked for career / details / explain -> Level 3 DETAILED
            if any(w in ql for w in ["explain", "career", "biography", "details", "tell me about"]):
                profile_text = facts.get("ceo_profile") or facts.get("description", "")
                return SiriAnalysis(
                    query=raw,
                    intent=SiriIntentType.PERSON_PROFILE,
                    entity=company_title,
                    attribute=detected_attribute.upper(),
                    response_depth=ResponseDepth.DETAILED,
                    output_format=OutputFormat.STRUCTURED_EXPLANATION,
                    exact_fact_match=profile_text,
                )

            # Directors / Board of Directors handling (Director can mean CEO or Board Director)
            if detected_attribute == "directors":
                if explicit_name_only:
                    directors_val = facts.get("directors") or facts.get("ceo")
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.FIND_DIRECTORS,
                        entity=company_title,
                        attribute="DIRECTORS",
                        response_depth=ResponseDepth.EXACT,
                        output_format=OutputFormat.NAMES_ONLY,
                        exact_fact_match=directors_val,
                    )
                overview_text = facts.get("director_overview") or (
                    f"At {company_title}, the leadership and board of directors is led by {facts.get('ceo')} as CEO." if facts.get("ceo") else None
                )
                if overview_text:
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.FIND_DIRECTORS,
                        entity=company_title,
                        attribute="DIRECTORS",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=overview_text,
                    )

            # Founders handling
            if detected_attribute == "founders":
                founders_val = facts.get("founders")
                if founders_val:
                    if explicit_name_only:
                        return SiriAnalysis(
                            query=raw,
                            intent=SiriIntentType.FIND_FOUNDERS,
                            entity=company_title,
                            attribute="FOUNDERS",
                            response_depth=ResponseDepth.EXACT,
                            output_format=OutputFormat.PERSON_NAME_ONLY,
                            exact_fact_match=founders_val,
                        )
                    year_str = f" in {facts['founded_year']}" if facts.get("founded_year") else ""
                    verb = "was founded by" if ("reliance" in detected_entity or "amazon" in detected_entity) else "was co-founded by"
                    disp_name = "Reliance Industries" if detected_entity == "reliance" else company_title
                    short_text = f"{disp_name} {verb} {founders_val}{year_str}."
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.FIND_FOUNDERS,
                        entity=company_title,
                        attribute="FOUNDERS",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=short_text,
                    )

            # CEO handling
            if detected_attribute == "ceo":
                ceo_val = facts.get("ceo")
                if ceo_val:
                    if explicit_name_only or not re.search(r"^(?:who is|who's)\s+", ql):
                        return SiriAnalysis(
                            query=raw,
                            intent=SiriIntentType.FIND_PERSON,
                            entity=company_title,
                            attribute="CEO",
                            response_depth=ResponseDepth.EXACT,
                            output_format=OutputFormat.PERSON_NAME_ONLY,
                            exact_fact_match=ceo_val,
                            requires_current_data=True,
                        )
                    short_text = f"{ceo_val} is the Chief Executive Officer of {company_title}."
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.FIND_PERSON,
                        entity=company_title,
                        attribute="CEO",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=short_text,
                        requires_current_data=True,
                    )

        # CASE B: Multiple Requested Roles / People (e.g. "names of Google's founders and CEO")
        if detected_entity in AUTHORITATIVE_EXECUTIVE_FACTS and "founder" in ql and "ceo" in ql:
            facts = AUTHORITATIVE_EXECUTIVE_FACTS[detected_entity]
            combined = f"• Founders: {facts['founders']}\n• CEO: {facts['ceo']}"
            return SiriAnalysis(
                query=raw,
                intent=SiriIntentType.FIND_PERSON,
                entity=detected_entity.title(),
                attribute="FOUNDERS_AND_CEO",
                response_depth=ResponseDepth.SHORT,
                output_format=OutputFormat.NAMES_WITH_ROLES,
                exact_fact_match=combined,
            )

        # Check Civic / Government Office Facts (e.g. US PM, India PM, Japan Capital)
        try:
            from .cognitive_core.knowledge_retriever import FactualKnowledgeRetriever
            civic_res = FactualKnowledgeRetriever.lookup_civic_fact(ql, detected_attribute or "pm")
            if civic_res:
                ans_text, ans_type = civic_res
                return SiriAnalysis(
                    query=raw,
                    intent=SiriIntentType.FIND_PERSON if "CIVIC" in ans_type else SiriIntentType.COMPANY_EXPLANATION,
                    entity="Civic Government Fact",
                    attribute=ans_type,
                    response_depth=ResponseDepth.SHORT,
                    output_format=OutputFormat.SHORT_FACT,
                    exact_fact_match=ans_text,
                )
        except Exception:
            pass

        # CASE C: Conceptual Explanation / Company Overview vs. Device Command
        has_news_or_freshness = any(w in ql for w in ["news", "latest", "breaking", "update", "updates", "feature", "features", "2025", "2026", "2027", "yesterday", "today"])
        is_overview_request = (
            (
                bool(is_definitional_what_is)
                or any(w in ql for w in ["tell me about", "overview of", "what is", "explain", "describe", "give me an overview", "company overview", "about"])
            )
            and not has_news_or_freshness
        )
        if is_overview_request and not detected_attribute:
            if detected_entity and detected_entity in AUTHORITATIVE_EXECUTIVE_FACTS:
                facts = AUTHORITATIVE_EXECUTIVE_FACTS[detected_entity]
                if "description" in facts:
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.COMPANY_EXPLANATION,
                        entity=detected_entity.title(),
                        attribute="DESCRIPTION",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=facts["description"],
                    )
            elif is_definitional_what_is:
                matched_subj = is_definitional_what_is.group(1).strip().lower()
                clean_subj = re.sub(r"\b(?:company|corporation|inc|ltd|limited|app|platform)\b", "", matched_subj).strip()
                facts = AUTHORITATIVE_EXECUTIVE_FACTS.get(clean_subj or matched_subj or "")
                if facts and "description" in facts:
                    return SiriAnalysis(
                        query=raw,
                        intent=SiriIntentType.COMPANY_EXPLANATION,
                        entity=(clean_subj or matched_subj).title(),
                        attribute="DESCRIPTION",
                        response_depth=ResponseDepth.SHORT,
                        output_format=OutputFormat.SHORT_FACT,
                        exact_fact_match=facts["description"],
                    )

        # CASE D: Command Request (Level 5 — TASK_EXECUTION)
        is_task = (
            is_action_open
            or any(w in ql for w in ["turn on", "turn off", "check battery", "check my battery"])
            or bool(re.search(r"\b(?:create|make|add|checkout)\s+(?:a\s+)?(?:new\s+)?(?:branch|issue|repo|repository)\b", ql))
        )
        if is_task:
            return SiriAnalysis(
                query=raw,
                intent=SiriIntentType.DEVICE_ACTION if not any(w in ql for w in ["branch", "issue", "github", "repo"]) else SiriIntentType.GITHUB_ACTION,
                entity=detected_entity,
                response_depth=ResponseDepth.TASK_EXECUTION,
                output_format=OutputFormat.ACTION_RESULT,
            )

        # CASE E: Deep Research (Level 4 — DEEP_RESEARCH)
        is_research = (
            any(w in ql for w in ["analyze", "achievements and failures", "business strategy", "comprehensive research"])
            or "news" in ql
            or ("latest" in ql and any(w in ql for w in ["ai", "feature", "features", "update", "updates", "announcement", "developments"]))
            or ("2026" in ql and any(w in ql for w in ["feature", "features", "news", "updates", "developments"]))
        )
        if is_research:
            return SiriAnalysis(
                query=raw,
                intent=SiriIntentType.RESEARCH_TOPIC,
                entity=detected_entity,
                response_depth=ResponseDepth.DEEP_RESEARCH,
                output_format=OutputFormat.NUMBERED_RESEARCH,
                requires_current_data=True,
            )

        # CASE F: Fallback / General Conversational
        depth = ResponseDepth.EXACT if explicit_name_only else ResponseDepth.SHORT
        return SiriAnalysis(
            query=raw,
            intent=SiriIntentType.CONVERSATIONAL,
            entity=detected_entity,
            attribute=detected_attribute,
            response_depth=depth,
            output_format=OutputFormat.SHORT_FACT,
        )


class ResponseLengthController:
    """
    Guarantees that the final generated or synthesized output strictly complies
    with the requested ResponseDepth and OutputFormat.
    """

    @classmethod
    def filter(cls, raw_text: str, siri: SiriAnalysis) -> str:
        """Post-processes and cleans output according to depth constraints."""
        if not raw_text:
            return ""

        text = raw_text.strip()

        # If Level 1 EXACT (Name Only)
        if siri.response_depth == ResponseDepth.EXACT:
            # If we have an exact authoritative match, prefer that unconditionally
            if siri.exact_fact_match:
                return siri.exact_fact_match.strip()

            # Otherwise, strip introductory phrases like "The CEO of Google is Sundar Pichai."
            cleaned = text
            cleaned = re.sub(r"^(?:The CEO of [a-zA-Z0-9 ]+ is|The founder of [a-zA-Z0-9 ]+ is|The person is|It is|He is|She is)\s+", "", cleaned, flags=re.IGNORECASE)
            cleaned = re.sub(r"^(?:Sure,|Certainly,|Here is the name:|The name is)\s*", "", cleaned, flags=re.IGNORECASE)
            # Remove any trailing biographical sentences
            period_idx = cleaned.find(".")
            if period_idx > 0 and len(cleaned[:period_idx]) < 50:
                cleaned = cleaned[:period_idx].strip()
            return cleaned.strip()

        # If Level 2 SHORT
        if siri.response_depth == ResponseDepth.SHORT:
            if siri.exact_fact_match:
                return siri.exact_fact_match.strip()
            # Truncate to maximum 2 sentences if excessive length
            sentences = re.split(r"(?<=[.!?])\s+", text)
            if len(sentences) > 2:
                return " ".join(sentences[:2]).strip()
            return text

        # If Level 3 DETAILED
        if siri.response_depth == ResponseDepth.DETAILED and siri.exact_fact_match:
            return siri.exact_fact_match.strip()

        return text
