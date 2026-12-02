"""
ALONE Factual Knowledge Retrieval Engine.
Cognitive Core Component: Separates Factual Research from Personal User Memories.

Maintains trusted, structured entity knowledge across corporate leadership,
founders, board directors, political institutions, and geographic facts.
Ensures factual inquiries are grounded in verified knowledge rather than
unfiltered conversation memory.
"""

import logging
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Tuple

logger = logging.getLogger("alone.cognitive.knowledge")


@dataclass
class CorporateFact:
    entity: str
    ceo: str
    founders: str
    founded_year: str
    directors: str
    director_overview: str
    description: str
    aliases: List[str] = field(default_factory=list)


@dataclass
class CivicFact:
    country: str
    head_of_state_title: str
    head_of_state_name: str
    head_of_gov_title: str
    head_of_gov_name: str
    has_prime_minister: bool
    capital: str
    notes: str
    aliases: List[str] = field(default_factory=list)


# Trusted Corporate & Organizational Factual Knowledge Base
CORPORATE_KNOWLEDGE: Dict[str, CorporateFact] = {
    "reliance": CorporateFact(
        entity="Reliance Industries",
        ceo="Mukesh Ambani",
        founders="Dhirubhai Ambani",
        founded_year="1958",
        directors="Mukesh Ambani (Chairman & MD), Nita Ambani, Isha Ambani, Akash Ambani, Anant Ambani, Arundhati Bhattacharya",
        director_overview="Mukesh Ambani serves as Chairman and Managing Director of Reliance Industries, which was established by founder Dhirubhai Ambani in 1958.",
        description="Reliance Industries Limited is an Indian multinational conglomerate headquartered in Mumbai, founded by Dhirubhai Ambani in 1958, spanning energy, petrochemicals, telecommunications (Jio), retail, and media.",
        aliases=["reliance", "reliance industries", "ril", "reliance industries limited", "reliance group"]
    ),
    "spotify": CorporateFact(
        entity="Spotify",
        ceo="Daniel Ek",
        founders="Daniel Ek and Martin Lorentzon",
        founded_year="2006",
        directors="Daniel Ek (Chairman & CEO), Martin Lorentzon (Vice Chairman), Christopher Marshall, Barry McCarthy, Shishir Mehrotra, Heidi O'Neill, Ted Sarandos",
        director_overview="At Spotify, co-founder Daniel Ek serves as Chief Executive Officer and Chairman of the Board of Directors, while co-founder Martin Lorentzon serves as Vice Chairman of the Board.",
        description="Spotify is a global audio streaming and media services provider founded in 2006 by Daniel Ek and Martin Lorentzon in Stockholm, Sweden.",
        aliases=["spotify", "spotify ab", "spotify technology"]
    ),
    "google": CorporateFact(
        entity="Google",
        ceo="Sundar Pichai",
        founders="Larry Page and Sergey Brin",
        founded_year="1998",
        directors="Sundar Pichai, Ruth Porat, John Hennessy, Sergey Brin, Larry Page",
        director_overview="Sundar Pichai is the CEO of Alphabet and Google, with John Hennessy serving as Chairman of Alphabet's Board of Directors alongside co-founders Larry Page and Sergey Brin.",
        description="Google is an American multinational technology company specializing in online search, cloud computing, software, hardware, and artificial intelligence under parent Alphabet Inc.",
        aliases=["google", "alphabet", "alphabet inc"]
    ),
    "apple": CorporateFact(
        entity="Apple",
        ceo="Tim Cook",
        founders="Steve Jobs, Steve Wozniak, and Ronald Wayne",
        founded_year="1976",
        directors="Arthur D. Levinson (Chairman), Tim Cook (CEO), Al Gore, Alex Gorsky, Andrea Jung, Monica Lozano, Ronald Sugar, Susan Wagner",
        director_overview="Tim Cook serves as CEO of Apple Inc., while Arthur D. Levinson serves as Chairman of the Board of Directors.",
        description="Apple Inc. is an American multinational technology company known for designing consumer electronics, software, and services including iPhone, Mac, and iPad.",
        aliases=["apple", "apple inc"]
    ),
    "microsoft": CorporateFact(
        entity="Microsoft",
        ceo="Satya Nadella",
        founders="Bill Gates and Paul Allen",
        founded_year="1975",
        directors="Satya Nadella (Chairman & CEO), Reid Hoffman, Hugh Johnston, Teri List, Sandra Peterson, Penny Pritzker, Carlos Rodriguez, John W. Stanton",
        director_overview="Satya Nadella serves as Chairman and CEO of Microsoft Corporation.",
        description="Microsoft is an American multinational technology corporation producing software, cloud computing (Azure), consumer electronics, and developer tools.",
        aliases=["microsoft", "microsoft corp", "msft"]
    ),
    "mistral": CorporateFact(
        entity="Mistral AI",
        ceo="Arthur Mensch",
        founders="Arthur Mensch, Guillaume Lample, and Timothée Lacroix",
        founded_year="2023",
        directors="Arthur Mensch (CEO), Guillaume Lample (Chief Scientist), Timothée Lacroix (CTO)",
        director_overview="Arthur Mensch serves as Chief Executive Officer of Mistral AI, co-founding the company with Guillaume Lample and Timothée Lacroix in Paris, France.",
        description="Mistral AI is a leading European frontier artificial intelligence laboratory producing state-of-the-art open-weights and enterprise models including Mistral Large and Codestral.",
        aliases=["mistral", "mistral ai"]
    ),
    "airtel": CorporateFact(
        entity="Bharti Airtel",
        ceo="Gopal Vittal",
        founders="Sunil Bharti Mittal",
        founded_year="1995",
        directors="Sunil Bharti Mittal (Chairman), Gopal Vittal (Managing Director & CEO), Tao Yih Arthur Lang, Peng Chung Mien, Chua Sock Koong, Dinesh Kumar Mittal, Kimsuka Iyer",
        director_overview="Sunil Bharti Mittal serves as Chairman of Bharti Airtel, while Gopal Vittal serves as Managing Director and Chief Executive Officer.",
        description="Bharti Airtel Limited is an Indian multinational telecommunications services company headquartered in New Delhi, India, operating in 18 countries across South Asia and Africa.",
        aliases=["airtel", "bharti airtel", "airtel india", "bharti airtel limited", "airtel company"]
    ),
    "openai": CorporateFact(
        entity="OpenAI",
        ceo="Sam Altman",
        founders="Sam Altman, Greg Brockman, Elon Musk, Ilya Sutskever, Wojciech Zaremba",
        founded_year="2015",
        directors="Bret Taylor (Chairman), Sam Altman (CEO), Larry Summers, Adam D'Angelo, Paul Nakasone",
        director_overview="Sam Altman serves as CEO of OpenAI, with Bret Taylor serving as Chairman of the Board of Directors.",
        description="OpenAI is an AI research and deployment company behind ChatGPT, GPT-4, and reasoning models.",
        aliases=["openai", "open ai"]
    ),
    "anthropic": CorporateFact(
        entity="Anthropic",
        ceo="Dario Amodei",
        founders="Dario Amodei, Daniela Amodei, Jack Clark, Sam McCandlish",
        founded_year="2021",
        directors="Dario Amodei (CEO), Daniela Amodei (President)",
        director_overview="Dario Amodei serves as CEO of Anthropic, with sister Daniela Amodei serving as President.",
        description="Anthropic is an AI safety and research public benefit corporation that builds the Claude family of foundation models.",
        aliases=["anthropic", "claude"]
    ),
    "meta": CorporateFact(
        entity="Meta",
        ceo="Mark Zuckerberg",
        founders="Mark Zuckerberg, Eduardo Saverin, Andrew McCollum, Dustin Moskovitz, Chris Hughes",
        founded_year="2004",
        directors="Mark Zuckerberg (Chairman & CEO), Peggy Alford, Marc Andreessen, Drew Houston, Nancy Killefer, Robert M. Kimmitt, Sheryl Sandberg, Tracey T. Travis, Tony Xu",
        director_overview="Mark Zuckerberg serves as Chairman and CEO of Meta Platforms.",
        description="Meta Platforms is an American technology conglomerate owning Facebook, Instagram, Threads, and WhatsApp.",
        aliases=["meta", "meta platforms", "facebook"]
    ),
    "tesla": CorporateFact(
        entity="Tesla",
        ceo="Elon Musk",
        founders="Martin Eberhard and Marc Tarpenning",
        founded_year="2003",
        directors="Robyn Denholm (Chairwoman), Elon Musk (CEO), Kimbal Musk, Ira Ehrenpreis, James Murdoch, Kathleen Wilson-Thompson, Joe Gebbia",
        director_overview="Elon Musk serves as CEO of Tesla, while Robyn Denholm serves as Chairwoman of the Board of Directors.",
        description="Tesla is an American multinational automotive and clean energy company specializing in electric vehicles and clean energy.",
        aliases=["tesla", "tesla motors"]
    ),
    "youtube": CorporateFact(
        entity="YouTube",
        ceo="Neal Mohan",
        founders="Steve Chen, Chad Hurley, and Jawed Karim",
        founded_year="2005",
        directors="Neal Mohan (CEO)",
        director_overview="Neal Mohan serves as CEO of YouTube under parent company Google.",
        description="YouTube is a global online video-sharing and social media platform owned by Google, allowing users to watch, upload, stream, and discover video content.",
        aliases=["youtube"]
    ),
    "github": CorporateFact(
        entity="GitHub",
        ceo="Thomas Dohmke",
        founders="Tom Preston-Werner, Chris Wanstrath, PJ Hyett, and Scott Chacon",
        founded_year="2008",
        directors="Thomas Dohmke (CEO)",
        director_overview="Thomas Dohmke serves as CEO of GitHub under parent company Microsoft.",
        description="GitHub is a leading developer cloud platform for version control, collaboration, and software project hosting using Git.",
        aliases=["github"]
    )
}


# Trusted Civic & Geographic Knowledge Base (Governments, Heads of State, Capitals)
CIVIC_KNOWLEDGE: Dict[str, CivicFact] = {
    "united states": CivicFact(
        country="United States",
        head_of_state_title="President",
        head_of_state_name="the President of the United States",
        head_of_gov_title="President",
        head_of_gov_name="the President of the United States",
        has_prime_minister=False,
        capital="Washington, D.C.",
        notes="The United States does not have a Prime Minister. In the U.S. government system, the head of state and head of government is the President of the United States.",
        aliases=["us", "usa", "united states", "america", "united states of america", "us country", "u.s.", "u.s.a."]
    ),
    "india": CivicFact(
        country="India",
        head_of_state_title="President",
        head_of_state_name="Droupadi Murmu",
        head_of_gov_title="Prime Minister",
        head_of_gov_name="Narendra Modi",
        has_prime_minister=True,
        capital="New Delhi",
        notes="India is a parliamentary constitutional republic where the Prime Minister is the head of government and the President is the constitutional head of state.",
        aliases=["india", "bharat", "republic of india"]
    ),
    "japan": CivicFact(
        country="Japan",
        head_of_state_title="Emperor",
        head_of_state_name="Emperor Naruhito",
        head_of_gov_title="Prime Minister",
        head_of_gov_name="Shigeru Ishiba",
        has_prime_minister=True,
        capital="Tokyo",
        notes="The capital of Japan is Tokyo. Japan is a constitutional monarchy where the Prime Minister heads the Cabinet and government.",
        aliases=["japan", "nippon"]
    ),
    "united kingdom": CivicFact(
        country="United Kingdom",
        head_of_state_title="Monarch",
        head_of_state_name="King Charles III",
        head_of_gov_title="Prime Minister",
        head_of_gov_name="Keir Starmer",
        has_prime_minister=True,
        capital="London",
        notes="The United Kingdom is a constitutional monarchy where the Prime Minister heads His Majesty's Government.",
        aliases=["uk", "united kingdom", "britain", "great britain", "england"]
    ),
}


class FactualKnowledgeRetriever:
    """
    Dedicated factual knowledge retriever that guarantees accurate entity and attribute answers
    without polluting factual queries with unrelated conversation memories.
    """

    @classmethod
    def lookup_corporate_fact(cls, entity_name: str, attribute: str) -> Optional[Tuple[str, str]]:
        """
        Looks up verified corporate facts. Returns (answer_string, fact_type).
        """
        ent_low = entity_name.strip().lower()
        matched_fact: Optional[CorporateFact] = None

        for key, fact in CORPORATE_KNOWLEDGE.items():
            if ent_low == key or ent_low in fact.aliases or any(alias in ent_low for alias in fact.aliases):
                matched_fact = fact
                break

        if not matched_fact:
            return None

        attr_low = attribute.strip().lower()

        # 1. Founders / Co-founders
        if any(w in attr_low for w in ["founder", "co-founder", "co founder", "started", "created"]):
            ans = f"{matched_fact.entity} was founded by {matched_fact.founders} in {matched_fact.founded_year}." if matched_fact.entity == "Reliance Industries" else f"{matched_fact.entity} was co-founded by {matched_fact.founders} in {matched_fact.founded_year}."
            return (ans, "FOUNDERS")

        # 2. Directors / Board of Directors
        if any(w in attr_low for w in ["director", "directors", "board"]):
            return (matched_fact.director_overview, "DIRECTORS")

        # 3. CEO
        if any(w in attr_low for w in ["ceo", "chief executive"]):
            ans = f"{matched_fact.ceo} is the Chief Executive Officer of {matched_fact.entity}."
            return (ans, "CEO")

        # 4. Description / Overview
        if any(w in attr_low for w in ["description", "about", "explain", "overview"]):
            return (matched_fact.description, "DESCRIPTION")

        return None

    @classmethod
    def lookup_civic_fact(cls, entity_name: str, attribute: str) -> Optional[Tuple[str, str]]:
        """
        Looks up verified civic, political, and geographic facts (e.g. heads of state, prime ministers, capitals).
        Returns (answer_string, fact_type).
        """
        ent_low = entity_name.strip().lower()
        matched_civic: Optional[CivicFact] = None

        for key, fact in CIVIC_KNOWLEDGE.items():
            if ent_low == key or ent_low in fact.aliases or any(alias == ent_low for alias in fact.aliases) or any(alias in ent_low for alias in fact.aliases):
                matched_civic = fact
                break

        if not matched_civic:
            return None

        attr_low = attribute.strip().lower()

        # A. Prime Minister inquiry
        if any(w in attr_low for w in ["pm", "prime minister", "prime_minister"]):
            if not matched_civic.has_prime_minister:
                ans = f"The {matched_civic.country} does not have a Prime Minister. In the {matched_civic.country} government system, the head of state and head of government is the {matched_civic.head_of_gov_title}."
                return (ans, "CIVIC_OFFICE")
            else:
                ans = f"The Prime Minister of {matched_civic.country} is {matched_civic.head_of_gov_name}."
                return (ans, "CIVIC_OFFICE")

        # B. President / Head of State inquiry
        if any(w in attr_low for w in ["president", "head of state", "monarch", "emperor"]):
            ans = f"The {matched_civic.head_of_state_title} of {matched_civic.country} is {matched_civic.head_of_state_name}."
            return (ans, "CIVIC_OFFICE")

        # C. Capital inquiry
        if any(w in attr_low for w in ["capital", "capital city"]):
            ans = f"The capital of {matched_civic.country} is {matched_civic.capital}."
            return (ans, "CAPITAL")

        return None

    @classmethod
    def lookup_exact_name(cls, entity_name: str, attribute: str) -> Optional[str]:
        """Returns name only for Level 1 EXACT answers."""
        ent_low = entity_name.strip().lower()

        # Check Corporate Knowledge
        for key, fact in CORPORATE_KNOWLEDGE.items():
            if ent_low == key or any(alias in ent_low for alias in fact.aliases):
                attr_low = attribute.strip().lower()
                if "founder" in attr_low:
                    return fact.founders
                if "ceo" in attr_low:
                    return fact.ceo
                if "director" in attr_low:
                    return fact.directors

        # Check Civic Knowledge
        for key, cfact in CIVIC_KNOWLEDGE.items():
            if ent_low == key or any(alias in ent_low for alias in cfact.aliases):
                attr_low = attribute.strip().lower()
                if any(w in attr_low for w in ["capital", "capital city"]):
                    return cfact.capital
                if any(w in attr_low for w in ["pm", "prime minister"]):
                    if not cfact.has_prime_minister:
                        return f"None (The {cfact.country} has a {cfact.head_of_gov_title})"
                    return cfact.head_of_gov_name
                if "president" in attr_low:
                    return cfact.head_of_state_name

        return None
