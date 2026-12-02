"""
ALONE Universal Understanding Engine & Intent Graph.
Cognitive Core Component 1/7: Universal Intent & Semantic Parser.

Parses every incoming user input into a rich, structured Intent Graph:
- Distinguishes mentioning an entity from requesting an action (e.g. 'What is YouTube?' vs 'Open YouTube').
- Identifies primary intent, sub-intents, subjects, entities, relationships, and constraints.
- Detects required response depth (EXACT, SHORT, NORMAL, DETAILED, DEEP_RESEARCH, EXECUTION).
- Flags high-impact operations requiring explicit confirmation (e.g. deleting repositories).
"""

import enum
import logging
import re
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Set, Tuple

logger = logging.getLogger("alone.cognitive.understanding")


class CognitiveIntent(str, enum.Enum):
    GREETING = "GREETING"                           # Casual conversational greeting
    EXACT_FACT = "EXACT_FACT"                       # Minimal factual lookup (CEO name, date, number)
    MATH_EXPRESSION = "MATH_EXPRESSION"             # Arithmetic or calculation
    EXPLANATION = "EXPLANATION"                     # Conceptual explanation, definition, overview
    COMPARISON = "COMPARISON"                       # Comparative analysis between 2+ entities
    RECOMMENDATION = "RECOMMENDATION"               # Recommendation based on criteria/trade-offs
    DEEP_RESEARCH = "DEEP_RESEARCH"                 # Multi-source live research with dated citations
    DEVICE_COMMAND = "DEVICE_COMMAND"               # Device hardware action (flashlight, wifi, battery)
    APP_COMMAND = "APP_COMMAND"                     # Launching or interacting with an app (Open YouTube)
    SEARCH_COMMAND = "SEARCH_COMMAND"               # Explicit external or web search request
    CODING_REQUEST = "CODING_REQUEST"               # Code generation, debugging, refactoring
    GITHUB_TASK = "GITHUB_TASK"                     # GitHub repository, branch, PR, or sync operations
    MULTI_STEP_TASK = "MULTI_STEP_TASK"             # Composite workflow requiring multi-stage planning
    FOLLOW_UP_REVISE = "FOLLOW_UP_REVISE"           # Modifying prior response ("make it shorter")
    TRANSLATION = "TRANSLATION"                     # Translating content ("translate this into Telugu")
    MEMORY_REQUEST = "MEMORY_REQUEST"               # Retrieving prior conversation/decisions
    CONTEXT_RESUME = "CONTEXT_RESUME"               # Resuming an ongoing project or task
    CONFIRMATION_REQUIRED = "CONFIRMATION_REQUIRED" # Destructive or high-impact action requiring approval
    AMBIGUOUS_REQUEST = "AMBIGUOUS_REQUEST"         # Underspecified instruction requiring clarification


class ResponseDepth(str, enum.Enum):
    EXACT = "EXACT"                  # Minimal fact / name only / number only
    SHORT = "SHORT"                  # 1-2 concise factual sentences
    NORMAL = "NORMAL"                # 1-2 clear, balanced paragraphs
    DETAILED = "DETAILED"            # Structured technical explanation / profile
    DEEP_RESEARCH = "DEEP_RESEARCH"  # Multi-source evidence-based research with citations
    EXECUTION = "EXECUTION"          # Action / workflow execution result


class ExecutionMode(str, enum.Enum):
    INSTANT = "INSTANT"             # Minimal inference, no unnecessary tools (<100ms)
    FAST = "FAST"                   # Lightweight model calls and cached data (<300ms)
    REASONING = "REASONING"         # Deeper reasoning when needed (<1s)
    RESEARCH = "RESEARCH"           # Parallel retrieval and source evaluation
    AUTONOMOUS = "AUTONOMOUS"       # Planned, resumable cloud execution for coding & PRs


@dataclass
class EntityNode:
    name: str
    entity_type: str                 # COMPANY, PERSON, MODEL, REPO, APP, HARDWARE, CONCEPT
    attributes: Dict[str, Any] = field(default_factory=dict)


@dataclass
class IntentGraph:
    query: str
    primary_intent: CognitiveIntent
    sub_intents: List[CognitiveIntent] = field(default_factory=list)
    subject: str = ""
    entities: List[EntityNode] = field(default_factory=list)
    relationships: List[Tuple[str, str, str]] = field(default_factory=list) # (source, relation, target)
    constraints: List[str] = field(default_factory=list)
    target_language: str = "english"
    requested_output: str = "TEXT"
    response_depth: ResponseDepth = ResponseDepth.NORMAL
    execution_mode: ExecutionMode = ExecutionMode.FAST
    requires_research: bool = False
    requires_tools: bool = False
    requires_confirmation: bool = False
    is_action_request: bool = False
    task_complexity: str = "LOW"     # LOW, MEDIUM, HIGH
    success_conditions: List[str] = field(default_factory=list)
    confidence: float = 0.95
    clarification_prompt: Optional[str] = None
    exact_match: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        return {
            "query": self.query,
            "primary_intent": self.primary_intent.value,
            "sub_intents": [si.value for si in self.sub_intents],
            "subject": self.subject,
            "entities": [{"name": e.name, "type": e.entity_type, "attributes": e.attributes} for e in self.entities],
            "relationships": [list(r) for r in self.relationships],
            "constraints": self.constraints,
            "target_language": self.target_language,
            "requested_output": self.requested_output,
            "response_depth": self.response_depth.value,
            "execution_mode": self.execution_mode.value,
            "requires_research": self.requires_research,
            "requires_tools": self.requires_tools,
            "requires_confirmation": self.requires_confirmation,
            "is_action_request": self.is_action_request,
            "task_complexity": self.task_complexity,
            "success_conditions": self.success_conditions,
            "confidence": self.confidence,
            "clarification_prompt": self.clarification_prompt,
            "exact_match": self.exact_match,
        }


# Authoritative Knowledge Base for Instant Level-1 Verification
AUTHORITATIVE_FACTS = {
    ("google", "ceo"): "Sundar Pichai",
    ("alphabet", "ceo"): "Sundar Pichai",
    ("google", "founders"): "Larry Page and Sergey Brin",
    ("google", "directors"): "Sundar Pichai, Ruth Porat, John Hennessy, Sergey Brin, Larry Page",
    ("apple", "ceo"): "Tim Cook",
    ("microsoft", "ceo"): "Satya Nadella",
    ("openai", "ceo"): "Sam Altman",
    ("anthropic", "ceo"): "Dario Amodei",
    ("meta", "ceo"): "Mark Zuckerberg",
    ("tesla", "ceo"): "Elon Musk",
    ("amazon", "ceo"): "Andy Jassy",
    ("nvidia", "ceo"): "Jensen Huang",
    ("youtube", "ceo"): "Neal Mohan",
    ("spotify", "ceo"): "Daniel Ek",
    ("github", "ceo"): "Thomas Dohmke",
    ("mistral", "ceo"): "Arthur Mensch",
    ("youtube", "description"): (
        "YouTube is a global online video-sharing and social media platform owned by Google, "
        "allowing users to watch, upload, stream, and discover video content."
    ),
    ("mistral", "description"): (
        "Mistral AI is a leading European artificial intelligence company specializing in state-of-the-art "
        "open-weights and enterprise frontier language models including Mistral Large, Codestral, and Ministral."
    ),
    ("google", "description"): (
        "Google is a leading global technology company specializing in online search, cloud computing, "
        "software, hardware, and generative artificial intelligence under parent company Alphabet Inc."
    ),
    ("airtel", "ceo"): "Gopal Vittal",
    ("bharti airtel", "ceo"): "Gopal Vittal",
    ("airtel", "founders"): "Sunil Bharti Mittal",
    ("bharti airtel", "founders"): "Sunil Bharti Mittal",
    ("airtel", "description"): (
        "Bharti Airtel Limited is an Indian multinational telecommunications services company headquartered in New Delhi, "
        "providing 4G/5G mobile, high-speed broadband, and digital television services across South Asia and Africa."
    ),
}


class UniversalUnderstandingEngine:
    """
    Cognitive understanding layer parsing raw queries into Intent Graphs.
    Applies strict distinction between conceptual mentions and action invocations.
    """

    @classmethod
    def parse(cls, query: str, active_context: Optional[Dict[str, Any]] = None) -> IntentGraph:
        raw = query.strip()
        low = raw.lower()

        # 1. Greetings
        if re.match(r"^(hi|hello|hey|greetings|good morning|good evening|namaste|vanakkam)\b", low) and len(low.split()) <= 4:
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.GREETING,
                subject="User Greeting",
                response_depth=ResponseDepth.SHORT,
                task_complexity="LOW",
                exact_match="Hello! I am ALONE, your Universal Digital Assistant. How can I assist you today?"
            )

        # 2. Math Expressions (e.g. "What is 25 × 4?", "calculate 12 * 8")
        math_res = cls._evaluate_math(low)
        if math_res is not None:
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.MATH_EXPRESSION,
                subject="Mathematical Computation",
                response_depth=ResponseDepth.EXACT,
                task_complexity="LOW",
                exact_match=str(math_res)
            )

        # 3. High-Impact Confirmation Guard (e.g. "Delete this repository", "drop database")
        if re.search(r"\b(delete|drop|destroy|remove|purge)\b.*\b(repo|repository|database|branch|account)\b", low):
            repo_match = re.search(r"\b(repository|repo)\s+([a-zA-Z0-9_\-\./]+)", raw)
            target = repo_match.group(2) if repo_match else "the active repository"
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.CONFIRMATION_REQUIRED,
                subject=f"Repository Deletion: {target}",
                entities=[EntityNode(name=target, entity_type="REPO")],
                response_depth=ResponseDepth.SHORT,
                requires_confirmation=True,
                is_action_request=True,
                task_complexity="HIGH",
                success_conditions=["Obtain explicit user confirmation specifying exact target name", "Perform authorized deletion via GitHub API"],
                exact_match=f"⚠️ Confirmation Required: Deleting {target} is permanent and irreversible. Please confirm by stating: 'Yes, delete {target}'."
            )

        # 4. Follow-up Revision / Modifications ("make it shorter", "summarize that")
        if re.search(r"\b(make it shorter|shorten this|too long|summarize this|more concise|brief version)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.FOLLOW_UP_REVISE,
                subject="Previous Response Revision",
                constraints=["concise", "shorter"],
                response_depth=ResponseDepth.SHORT,
                task_complexity="LOW"
            )

        # 5. Translation Requests ("Translate this into Telugu", "translate to Hindi")
        trans_match = re.search(r"\btranslate\b.*?\b(to|into)\s+([a-zA-Z]+)", low)
        if trans_match or "translate" in low:
            lang = trans_match.group(2) if trans_match else "telugu"
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.TRANSLATION,
                subject=f"Translation into {lang.capitalize()}",
                target_language=lang,
                response_depth=ResponseDepth.NORMAL,
                task_complexity="LOW"
            )

        # 6. Context Resumption ("Continue the previous task", "continue my project")
        if re.search(r"\b(continue|resume)\b.*\b(task|project|previous|work)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.CONTEXT_RESUME,
                subject="Workflow Resumption",
                requires_tools=True,
                response_depth=ResponseDepth.SHORT,
                task_complexity="MEDIUM"
            )

        # 7. Memory Requests ("What did we decide earlier?", "what was my last command?")
        if re.search(r"\b(what did we|what did i|remember|recall|our earlier decision|what was decided)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.MEMORY_REQUEST,
                subject="Conversation Memory Retrieval",
                response_depth=ResponseDepth.SHORT,
                task_complexity="LOW"
            )

        # 8. Device Hardware Commands (e.g. "turn on flashlight", "battery level", "turn on wifi")
        if re.search(r"\b(turn on|enable|activate|switch on|open)\b.*\b(flashlight|torch)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.DEVICE_COMMAND,
                subject="Device Hardware: Flashlight",
                entities=[EntityNode(name="flashlight", entity_type="HARDWARE")],
                is_action_request=True,
                requires_tools=True,
                response_depth=ResponseDepth.EXECUTION,
                task_complexity="LOW",
                exact_match="Flashlight activated."
            )

        # 9. Application Launch vs. Conceptual Mention Disambiguation
        # Case A: Explicit Launch Command ("Open YouTube", "Launch Spotify")
        if re.match(r"^(open|launch|start|run)\s+([a-zA-Z0-9_\-\+ ]+)$", low) and not re.search(r"\b(file|code|terminal|branch|project)\b", low):
            app_target = re.sub(r"^(open|launch|start|run)\s+", "", low).strip()
            if app_target in ["it", "that", "this"]:
                subj = ((active_context or {}).get("active_subject") or "").lower()
                if subj in ["youtube", "spotify", "github", "camera", "chrome", "settings", "free fire max"]:
                    app_target = subj
                else:
                    return IntentGraph(
                        query=raw,
                        primary_intent=CognitiveIntent.AMBIGUOUS_REQUEST,
                        subject="Ambiguous Open Command",
                        response_depth=ResponseDepth.SHORT,
                        task_complexity="LOW",
                        exact_match="Which application or item would you like me to open?"
                    )
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.APP_COMMAND,
                subject=f"Application Launch: {app_target.capitalize()}",
                entities=[EntityNode(name=app_target, entity_type="APP")],
                is_action_request=True,
                requires_tools=True,
                response_depth=ResponseDepth.EXECUTION,
                task_complexity="LOW",
                exact_match=f"Opening {app_target.capitalize()} on your device."
            )

        # Case B: External / Media Search inside App ("Search YouTube for Telugu movies")
        search_app_match = re.search(r"\bsearch\s+([a-zA-Z0-9]+)\s+for\s+(.+)$", low)
        if search_app_match:
            app_name = search_app_match.group(1)
            search_query = search_app_match.group(2).strip()
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.SEARCH_COMMAND,
                subject=f"Media Search on {app_name.capitalize()}: {search_query}",
                entities=[EntityNode(name=app_name, entity_type="APP")],
                constraints=[search_query],
                is_action_request=True,
                requires_tools=True,
                response_depth=ResponseDepth.EXECUTION,
                task_complexity="LOW",
                exact_match=f"Searching {app_name.capitalize()} for '{search_query}'."
            )

        # 10. Coding & Debugging Requests ("Fix this code", "fix python error", "write a function")
        if re.search(r"\b(fix this code|fix this error|debug this|write a python|refactor this|code review)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.CODING_REQUEST,
                subject="Code Analysis & Repair",
                response_depth=ResponseDepth.DETAILED,
                task_complexity="MEDIUM",
                success_conditions=["Identify bug or error", "Explain root cause", "Provide corrected code implementation"]
            )

        # 11. GitHub Repository Operations & Engineering Intelligence
        if re.search(r"\b(github|repo|repos|repository|repositories|create a branch|branch|branches|commit|pull request|pr|prs|issue|issues|clone|codebase|find bugs in)\b", low):
            # Classify High-Speed Execution Mode
            if re.search(r"\b(what is (a )?(git )?branch|what is git|what is (a )?repo|what does git rebase mean)\b", low):
                exec_mode = ExecutionMode.INSTANT
                depth = ResponseDepth.SHORT
                needs_tools = False
            elif re.search(r"\b(inspect|architecture|discover|understand project|explain project|analyze repo|repo structure)\b", low):
                exec_mode = ExecutionMode.REASONING
                depth = ResponseDepth.DETAILED
                needs_tools = True
            elif re.search(r"\b(analyze entire|codebase|search code|deep code|find bugs in)\b", low):
                exec_mode = ExecutionMode.RESEARCH
                depth = ResponseDepth.DETAILED
                needs_tools = True
            elif re.search(r"\b(create|make|checkout|open issue|file issue|create branch|fix|prepare pr|open pull request)\b", low):
                exec_mode = ExecutionMode.AUTONOMOUS
                depth = ResponseDepth.EXECUTION
                needs_tools = True
            else:
                exec_mode = ExecutionMode.FAST
                depth = ResponseDepth.EXECUTION
                needs_tools = True

            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.GITHUB_TASK,
                subject="GitHub Engineering & Repository Operation",
                is_action_request=True,
                requires_tools=needs_tools,
                response_depth=depth,
                execution_mode=exec_mode,
                task_complexity="HIGH" if exec_mode in (ExecutionMode.AUTONOMOUS, ExecutionMode.RESEARCH) else "MEDIUM",
                success_conditions=["Verify GitHub credentials", "Execute authorized capability", "Validate and report outcome"]
            )

        # 12. Multi-Step Tasks ("Research, compare, and prepare a report")
        if re.search(r"\b(research.*?compare|compare.*?recommend|plan.*?execute|audit.*?fix)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.MULTI_STEP_TASK,
                sub_intents=[CognitiveIntent.DEEP_RESEARCH, CognitiveIntent.COMPARISON, CognitiveIntent.RECOMMENDATION],
                subject="Multi-Stage Investigation & Recommendation",
                requires_research=True,
                response_depth=ResponseDepth.DETAILED,
                task_complexity="HIGH",
                success_conditions=["Gather research data", "Perform side-by-side comparative analysis", "Produce actionable recommendation"]
            )

        # 13. Comparisons ("Compare Google and Microsoft", "Compare Mistral and Gemini")
        comp_match = re.search(r"\bcompare\s+([a-zA-Z0-9_\-\. ]+?)\s+(and|vs|with)\s+([a-zA-Z0-9_\-\. ]+)", low)
        if comp_match or "compare" in low:
            ent1 = comp_match.group(1).strip() if comp_match else "First Entity"
            ent2 = comp_match.group(3).strip() if comp_match else "Second Entity"
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.COMPARISON,
                subject=f"Comparative Analysis: {ent1.capitalize()} vs {ent2.capitalize()}",
                entities=[EntityNode(name=ent1, entity_type="CONCEPT"), EntityNode(name=ent2, entity_type="CONCEPT")],
                response_depth=ResponseDepth.NORMAL,
                task_complexity="MEDIUM",
                success_conditions=["Compare key architecture and performance", "Contrast enterprise and developer use cases", "Provide concluding summary"]
            )

        # 14. Incomplete or Ambiguous Commands ("Open it", "Do it")
        if re.match(r"^(open|launch|run|do)\s+(it|that|this)$", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.AMBIGUOUS_REQUEST,
                subject="Ambiguous Command Reference",
                response_depth=ResponseDepth.SHORT,
                task_complexity="LOW",
                exact_match="What would you like me to open? Please specify the application, document, or repository."
            )

        # 15. Contradictory Instructions Handling ("Give a long answer, name only")
        has_brevity_override = bool(re.search(r"\b(name only|only name|just name|just the name|single word)\b", low))

        # 16. Exact Corporate Facts, Leadership, Founders, and Directors (Factual Knowledge Retrieval)
        from .knowledge_retriever import FactualKnowledgeRetriever
        ent_tuple = cls._extract_entity_attribute(low)
        if ent_tuple:
            ent, attr = ent_tuple
            is_explain = bool(re.search(r"\b(explain|details on|details of|profile|tell me about|biography)\b", low))
            is_exact = not is_explain and (has_brevity_override or bool(re.search(r"\b(just|only|exact|single word|give me only)\b", low)))
            
            # Lookup in dedicated Factual Knowledge Base (Corporate & Civic)
            if is_exact:
                exact_name = FactualKnowledgeRetriever.lookup_exact_name(ent, attr)
                if exact_name:
                    return IntentGraph(
                        query=raw,
                        primary_intent=CognitiveIntent.EXACT_FACT,
                        subject=f"{ent.capitalize()} {attr.upper()}",
                        entities=[EntityNode(name=ent, entity_type="CIVIC" if attr in ("prime_minister", "president", "capital") else "COMPANY", attributes={"requested_attribute": attr})],
                        response_depth=ResponseDepth.EXACT,
                        task_complexity="LOW",
                        exact_match=exact_name
                    )

            # Check Civic Fact (e.g. US PM, India PM, Japan Capital)
            civic_tuple = FactualKnowledgeRetriever.lookup_civic_fact(ent, attr)
            if civic_tuple:
                fact_text, fact_kind = civic_tuple
                return IntentGraph(
                    query=raw,
                    primary_intent=CognitiveIntent.EXPLANATION if is_explain else CognitiveIntent.EXACT_FACT,
                    subject=f"{ent.capitalize()} {attr.upper()}",
                    entities=[EntityNode(name=ent, entity_type="CIVIC", attributes={"requested_attribute": attr})],
                    response_depth=ResponseDepth.NORMAL if is_explain else ResponseDepth.SHORT,
                    task_complexity="LOW",
                    exact_match=fact_text
                )

            fact_tuple = FactualKnowledgeRetriever.lookup_corporate_fact(ent, attr)
            if fact_tuple:
                fact_text, fact_kind = fact_tuple
                if is_explain:
                    depth = ResponseDepth.NORMAL
                    intent = CognitiveIntent.EXPLANATION
                elif is_exact and attr != "directors":
                    depth = ResponseDepth.EXACT
                    intent = CognitiveIntent.EXACT_FACT
                elif attr == "description" and "what is" in low:
                    depth = ResponseDepth.SHORT
                    intent = CognitiveIntent.EXPLANATION
                elif attr == "description":
                    depth = ResponseDepth.NORMAL
                    intent = CognitiveIntent.EXPLANATION
                else:
                    depth = ResponseDepth.SHORT
                    intent = CognitiveIntent.EXACT_FACT
                return IntentGraph(
                    query=raw,
                    primary_intent=intent,
                    subject=f"{ent.capitalize()} {attr.upper()}",
                    entities=[EntityNode(name=ent, entity_type="COMPANY", attributes={"requested_attribute": attr})],
                    response_depth=depth,
                    task_complexity="LOW",
                    exact_match=fact_text
                )
            else:
                # Entity requested an attribute but entity is unknown/insufficient evidence -> Trigger research
                return IntentGraph(
                    query=raw,
                    primary_intent=CognitiveIntent.EXPLANATION if is_explain else CognitiveIntent.EXACT_FACT,
                    subject=f"{ent.capitalize()} {attr.upper()}",
                    entities=[EntityNode(name=ent, entity_type="COMPANY", attributes={"requested_attribute": attr})],
                    response_depth=ResponseDepth.NORMAL if is_explain else ResponseDepth.SHORT,
                    requires_research=True,
                    task_complexity="LOW",
                    exact_match=f"I do not have verified records for {ent.capitalize()}. Let me search public records for current verification."
                )

        # 17. Live Web Research ("Research the latest AI news", "Search for current AI news", "latest updates 2026")
        if re.search(r"\b(research|latest news|recent news|current.*?news|search for.*?news|search.*?ai news|breakthroughs in 2026)\b", low):
            return IntentGraph(
                query=raw,
                primary_intent=CognitiveIntent.DEEP_RESEARCH,
                subject="Live Dated Web Research",
                requires_research=True,
                response_depth=ResponseDepth.DEEP_RESEARCH,
                task_complexity="MEDIUM"
            )

        # 18. Conceptual Explanation / "What is..." questions (e.g. "What is YouTube?", "Explain Google", "Tell me about Mistral AI", "Tell me about Airtel company")
        if re.search(r"^(what is|who is|explain|define|tell me about|how does)\b", low):
            ent_key = re.sub(r"^(what is|who is|explain|define|tell me about|how does)\s+", "", low).strip(" ?.")
            clean_ent = re.sub(r"\b(?:company|corporation|corp|inc|limited|ltd|pvt|co)\b", "", ent_key, flags=re.IGNORECASE).strip()
            fact_desc = AUTHORITATIVE_FACTS.get((ent_key, "description")) or AUTHORITATIVE_FACTS.get((clean_ent, "description"))
            if not fact_desc:
                fact_t = FactualKnowledgeRetriever.lookup_corporate_fact(ent_key, "description") or FactualKnowledgeRetriever.lookup_corporate_fact(clean_ent, "description")
                if fact_t:
                    fact_desc = fact_t[0]
            if not fact_desc:
                try:
                    from ..knowledge_acquisition.knowledge_memory import GeneralKnowledgeStore
                    g_store = GeneralKnowledgeStore.get_instance()
                    g_ent = g_store.get_entity(clean_ent) or g_store.get_entity(ent_key)
                    if g_ent:
                        fact_desc = g_ent.format_editorial_overview()
                except Exception:
                    pass

            target_display = (clean_ent.title() if clean_ent else ent_key.title())
            if fact_desc:
                return IntentGraph(
                    query=raw,
                    primary_intent=CognitiveIntent.EXPLANATION,
                    subject=f"Explanation of {target_display}",
                    entities=[EntityNode(name=clean_ent or ent_key, entity_type="CONCEPT")],
                    response_depth=ResponseDepth.SHORT if "what is" in low else ResponseDepth.NORMAL,
                    task_complexity="LOW",
                    exact_match=fact_desc
                )
            else:
                return IntentGraph(
                    query=raw,
                    primary_intent=CognitiveIntent.EXPLANATION,
                    subject=f"{target_display} Overview",
                    entities=[EntityNode(name=clean_ent or ent_key, entity_type="COMPANY" if "company" in low else "CONCEPT")],
                    response_depth=ResponseDepth.NORMAL,
                    requires_research=True,
                    task_complexity="LOW"
                )

        # Default Fallback: Conversational Question (Dynamic subject, no robotic placeholder)
        fallback_subj = raw.strip(" ?.")
        if len(fallback_subj) > 50:
            fallback_subj = fallback_subj[:47] + "..."
        return IntentGraph(
            query=raw,
            primary_intent=CognitiveIntent.EXPLANATION,
            subject=fallback_subj.capitalize() if fallback_subj else "General Inquiry",
            response_depth=ResponseDepth.NORMAL,
            task_complexity="LOW"
        )

    @classmethod
    def _evaluate_math(cls, low: str) -> Optional[int | float | str]:
        # Handle "what is 25 * 4", "25 x 4", "25 × 4"
        clean = low.replace("what is", "").replace("calculate", "").replace("solve", "").strip(" ?")
        clean = clean.replace("×", "*").replace("x", "*").replace("plus", "+").replace("minus", "-").replace("divided by", "/")
        if re.match(r"^[\d\s\+\-\*\/\(\)\.]+$", clean) and any(op in clean for op in "+-*/"):
            try:
                # Safe evaluation restricted to arithmetic
                val = eval(clean, {"__builtins__": None}, {})
                if isinstance(val, float) and val.is_integer():
                    return int(val)
                return val
            except Exception:
                return None
        return None

    @classmethod
    def _extract_entity_attribute(cls, low: str) -> Optional[Tuple[str, str]]:
        q = low.strip(" ?.")
        attr = None
        if any(w in q for w in ["pm", "prime minister"]):
            attr = "prime_minister"
        elif any(w in q for w in ["president", "head of state"]):
            attr = "president"
        elif any(w in q for w in ["capital", "capital city"]):
            attr = "capital"
        elif any(w in q for w in ["ceo", "chief executive", "leads", "runs"]):
            attr = "ceo"
        elif any(w in q for w in ["founder", "founders", "founded", "who started", "who created"]):
            attr = "founders"
        elif any(w in q for w in ["director", "directors", "board"]):
            attr = "directors"
        elif any(w in q for w in ["headquarters", "hq", "head office"]):
            attr = "headquarters"
        elif any(w in q for w in ["revenue", "valuation", "net worth"]):
            attr = "revenue"
        elif any(w in q for w in ["description", "about", "what is"]):
            attr = "description"

        if not attr:
            return None

        # Detect entity
        ent = None
        PRONOUNS = {"it", "that", "this", "them", "which", "the company", "the founder", "the service", "all time", "its headquarters", "its ceo", "the ceo", "what", "who", "where", "how"}

        # A. Preposition: 'of [Entity]', 'for [Entity]', 'in [Entity]', 'at [Entity]'
        m1 = re.search(r"\b(?:of|for|in|at)\s+(?:the\s+)?([a-zA-Z0-9_\-\. ]{2,40})$", q)
        if m1:
            tail = m1.group(1).strip()
            if tail not in PRONOUNS and not tail.startswith("its "):
                ent = tail

        # B. Possessive: '[Entity]\'s'
        if not ent:
            m2 = re.search(r"\b([a-zA-Z0-9_\-]{2,30})'s\s+", q)
            if m2:
                prefix = m2.group(1).strip()
                if prefix not in PRONOUNS:
                    ent = prefix

        # C. Transitive verb: 'who founded [Entity]', 'who started [Entity]'
        if not ent:
            m3 = re.search(r"^(?:who|who's|who is)\s+(?:founded|started|created|leads|runs|chairs)\s+(?:the\s+)?([a-zA-Z0-9_\-\. ]{2,40})$", q)
            if m3:
                cand = m3.group(1).strip()
                if cand not in PRONOUNS:
                    ent = cand

        # D. Known entities check fallback
        if not ent:
            try:
                from .knowledge_retriever import CORPORATE_KNOWLEDGE, CIVIC_KNOWLEDGE
                for k, c in CORPORATE_KNOWLEDGE.items():
                    if k in q or any(a in q for a in c.aliases):
                        ent = c.entity
                        break
                if not ent:
                    for k, cv in CIVIC_KNOWLEDGE.items():
                        if k in q or any(a in q for a in cv.aliases):
                            ent = cv.country
                            break
            except Exception:
                pass

        if ent:
            ent = re.sub(r"\b(?:company|corporation|inc|ltd|limited|country|nation)\b", "", ent, flags=re.IGNORECASE).strip()
            return (ent.lower(), attr)

        return None
