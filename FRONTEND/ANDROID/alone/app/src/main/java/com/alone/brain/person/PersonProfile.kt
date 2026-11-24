package com.alone.brain.person

import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType
import com.alone.speech.NaturalVoiceSpeechFormatter
import java.util.Locale

/**
 * Structured Infobox representation for a public figure or person (Wikipedia Infobox Standard).
 */
data class PersonProfile(
    val name: String,
    val headline: String,
    val imageUrl: String? = null,
    val imageCaption: String? = null,
    val attributes: List<Pair<String, String>>,
    val summary: String,
    val sources: List<Pair<String, String>> = emptyList(),
    val aliases: List<String> = emptyList(),
    val detailedBiography: String? = null
) {
    val voiceSummary: String
        get() = NaturalVoiceSpeechFormatter.extractSpeechSummary(summary)

    /**
     * Converts to an AssistantResult for ALONE AI Assistant frame display.
     */
    fun toAssistantResult(): AssistantResult {
        val resultItems = attributes.mapIndexed { idx, attr ->
            ResultItem(
                id = "person_attr_$idx",
                title = attr.first,
                subtitle = attr.second,
                details = name
            )
        }

        return AssistantResult(
            type = ResultType.PERSON,
            title = name,
            summary = summary,
            imageUrl = imageUrl,
            items = resultItems,
            source = sources.firstOrNull()?.first ?: "Wikipedia",
            voiceExplanation = voiceSummary
        )
    }

    /**
     * Converts to clean Markdown with Wikipedia Infobox Table for the ALONE Chatbot.
     */
    fun toMarkdownInfobox(): String {
        val sb = StringBuilder()
        sb.appendLine("### $name")
        sb.appendLine()

        if (!imageUrl.isNullOrBlank()) {
            sb.appendLine("![$name]($imageUrl)")
            if (!imageCaption.isNullOrBlank()) {
                sb.appendLine("*$imageCaption*")
            }
            sb.appendLine()
        }

        sb.appendLine(summary)
        sb.appendLine()

        // Markdown Table (Infobox)
        sb.appendLine("### $name — Profile & Overview")
        sb.appendLine("| Attribute | Details |")
        sb.appendLine("|---|---|")
        attributes.forEach { (key, value) ->
            val cleanValue = value.replace("\n", " • ")
            sb.appendLine("| **$key** | $cleanValue |")
        }
        sb.appendLine()

        if (sources.isNotEmpty()) {
            sb.appendLine("Sources:")
            sources.forEach { (srcTitle, srcUrl) ->
                sb.appendLine("• [$srcTitle]($srcUrl)")
            }
        }
        return sb.toString().trim()
    }

    /**
     * Returns an in-depth, comprehensive multi-section dossier matching ChatGPT standards
     * when the user asks for more information about the person.
     */
    fun toDetailedMarkdown(): String {
        if (!detailedBiography.isNullOrBlank()) {
            return detailedBiography
        }
        val sb = StringBuilder()
        sb.appendLine(toMarkdownInfobox())
        sb.appendLine()
        sb.appendLine("---")
        sb.appendLine("### Additional Background & Key Highlights")
        sb.appendLine("- **Role & Impact**: $headline, driving strategic direction, leadership, and technological innovation.")
        attributes.forEach { (k, v) ->
            val cleanV = v.replace("\n", ", ")
            sb.appendLine("- **$k**: $cleanV")
        }
        return sb.toString().trim()
    }
}

/**
 * Registry and Extractor for Person Profiles & Wikipedia Infoboxes.
 */
object PersonProfileRegistry {

    private val PROFILES = listOf(
        PersonProfile(
            name = "Satya Nadella",
            headline = "Chairman and CEO of Microsoft",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/78/MS-Exec-Nadella-Satya-2017-08-31-22_%28cropped%29.jpg/440px-MS-Exec-Nadella-Satya-2017-08-31-22_%28cropped%29.jpg",
            imageCaption = "Nadella in 2017",
            aliases = listOf(
                "microsoft ceo", "ceo of microsoft", "microsoft's ceo", "satya nadella", "satya", "nadella",
                "who is microsoft ceo", "who is the ceo of microsoft", "head of microsoft"
            ),
            attributes = listOf(
                "Born" to "Satya Narayana Nadella\n19 August 1967 (age 59)\nHyderabad, Telangana, India",
                "Citizenship" to "American",
                "Education" to "Manipal Institute of Technology (B.E.)\nUniversity of Wisconsin, Milwaukee (M.S.)\nUniversity of Chicago (M.B.A.)",
                "Occupation" to "Business executive",
                "Years active" to "1992–present",
                "Title" to "CEO of Microsoft (since 2014)\nChairman of Microsoft (since 2021)",
                "Predecessor" to "Steve Ballmer (CEO)\nJohn W. Thompson (Chairman)",
                "Spouse" to "Anupama Nadella (m. 1992)",
                "Children" to "3",
                "Awards" to "Pravasi Bharatiya Samman (2015)\nPadma Bhushan (2022)"
            ),
            summary = "Satya Narayana Nadella is an Indian-American business executive who serves as the Chairman and Chief Executive Officer of Microsoft. Succeeding Steve Ballmer in 2014, Nadella led Microsoft's major transition toward cloud infrastructure with Azure and pioneering enterprise artificial intelligence.",
            detailedBiography = """### Satya Nadella — Detailed Biography & Leadership Profile
![Satya Nadella](https://upload.wikimedia.org/wikipedia/commons/thumb/7/78/MS-Exec-Nadella-Satya-2017-08-31-22_%28cropped%29.jpg/440px-MS-Exec-Nadella-Satya-2017-08-31-22_%28cropped%29.jpg)
*Nadella in 2017*

**Satya Narayana Nadella** (born August 19, 1967) is an Indian-American business executive who serves as the Chairman and Chief Executive Officer of **Microsoft Corporation**. Widely recognized as one of the most successful corporate leaders in modern history, he transformed Microsoft from a legacy Windows-centric company into a dominant global cloud hyperscaler (Microsoft Azure) and leading AI enterprise.

---

### 1. Early Life & Academic Background
- **Birth & Origins**: Born into a Telugu-speaking Hindu family in Hyderabad, Andhra Pradesh (now Telangana), India. His father, Bukkapuram Nadella Yugandhar, was an Indian Administrative Service (IAS) officer.
- **Education in India**: Attended Hyderabad Public School, Begumpet. Earned a Bachelor's degree in Electrical Engineering from the Manipal Institute of Technology (Karnataka) in 1988.
- **US Higher Studies**: Earned an M.S. in Computer Science from the University of Wisconsin–Milwaukee in 1990, and subsequently an MBA from the University of Chicago Booth School of Business.

---

### 2. Microsoft Career & Rise to CEO
- **Joined in 1992**: Worked at Sun Microsystems before joining Microsoft in 1992.
- **Cloud Infrastructure Transformation**: Led R&D for Microsoft's Online Services Division and later served as President of the Server and Tools Business, orchestrating the creation and scale of **Microsoft Azure**.
- **CEO Appointment (2014)**: Named CEO of Microsoft in February 2014, succeeding Steve Ballmer. Appointed Chairman in 2021.
- **Cultural Shift & Acquisitions**: Replaced cutthroat internal competition with a "learn-it-all" growth mindset. Led multi-billion-dollar landmark acquisitions including **LinkedIn**, **GitHub**, **Mojang (Minecraft)**, **Nuance**, and **Activision Blizzard**.
- **AI Revolution**: Spearheaded Microsoft's historic multi-billion dollar strategic partnership with **OpenAI**, embedding generative AI Copilots across Windows, Office 365, GitHub, and Azure.

---

### 3. Career Timeline & Milestones
| Year | Role / Achievement | Organization |
|---|---|---|
| **1988** | B.E. in Electrical Engineering | Manipal Institute of Technology |
| **1990** | M.S. in Computer Science | University of Wisconsin-Milwaukee |
| **1992** | Joined Microsoft as Technology Executive | Microsoft |
| **2011** | President of Server & Tools Business (Azure) | Microsoft |
| **2014** | Appointed Chief Executive Officer | Microsoft |
| **2021** | Named Chairman of the Board | Microsoft |
| **2022** | Conferred the **Padma Bhushan** Award | Government of India |
| **2023–2026** | Expanded Microsoft Copilot and global enterprise AI leadership | Microsoft & Azure |

Sources:
• [Satya Nadella - Wikipedia](https://en.wikipedia.org/wiki/Satya_Nadella)
• [Microsoft Executive Biography](https://news.microsoft.com/exec/satya-nadella/)""".trimIndent(),
            sources = listOf(
                "Satya Nadella - Wikipedia" to "https://en.wikipedia.org/wiki/Satya_Nadella",
                "Microsoft Leadership Biography" to "https://news.microsoft.com/exec/satya-nadella/"
            )
        ),
        PersonProfile(
            name = "Sundar Pichai",
            headline = "CEO of Alphabet and Google",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/d/d6/Sundar_pichai.png/440px-Sundar_pichai.png",
            imageCaption = "Pichai in 2020",
            aliases = listOf(
                "google ceo", "ceo of google", "alphabet ceo", "ceo of alphabet",
                "google's ceo", "alphabet's ceo", "who is google ceo", "who is the google ceo",
                "who is the ceo of google", "current google ceo", "head of google",
                "sundar pichai", "sundar", "pichai"
            ),
            attributes = listOf(
                "Born" to "Pichai Sundararajan\n10 June 1972 (age 54)\nMadurai, Tamil Nadu, India",
                "Citizenship" to "American",
                "Education" to "IIT Kharagpur (B.Tech)\nStanford University (M.S.)\nWharton School of the University of Pennsylvania (M.B.A.)",
                "Occupation" to "Business executive",
                "Years active" to "2004–present",
                "Title" to "CEO of Google (since 2015)\nCEO of Alphabet Inc. (since 2019)",
                "Predecessor" to "Larry Page",
                "Spouse" to "Anjali Pichai",
                "Children" to "2",
                "Awards" to "Padma Bhushan (2022)"
            ),
            summary = "Sundar Pichai is an Indian-American business executive serving as Chief Executive Officer of Alphabet Inc. and Google. He led the product development and release of Google Chrome, ChromeOS, Google Drive, Android, and Google's Gemini AI.",
            detailedBiography = """### Sundar Pichai — Detailed Biography & Executive Profile
![Sundar Pichai](https://upload.wikimedia.org/wikipedia/commons/thumb/d/d6/Sundar_pichai.png/440px-Sundar_pichai.png)
*Pichai in 2020*

**Pichai Sundararajan** (born June 10, 1972), widely known as **Sundar Pichai**, is an Indian-American technology executive who serves as the Chief Executive Officer of **Alphabet Inc.** and its primary subsidiary **Google**. Renowned for his calm, consensus-building leadership and product vision, he has guided Google through major milestones including the expansion of Google Chrome, Android, Google Cloud, and Google's company-wide transformation into an **AI-First** powerhouse.

---

### 1. Early Life & Academic Background
- **Birth & Family**: Born in Madurai, Tamil Nadu, India. His mother Lakshmi was a stenographer, and his father Regunatha Pichai was an electrical engineer at the British conglomerate General Electric Company (GEC).
- **Early Life in Chennai**: Raised in a humble two-room apartment in Ashok Nagar, Chennai. He showed an extraordinary memory for numbers and phone digits from childhood.
- **IIT Kharagpur (B.Tech)**: Earned his Bachelor of Technology in Metallurgical Engineering from the Indian Institute of Technology (IIT) Kharagpur, graduating with the prestigious Institute Silver Medal.
- **Stanford University (M.S.)**: Moved to the United States on a scholarship to complete his Master of Science in Materials Science and Engineering at Stanford University.
- **Wharton School, Penn (M.B.A.)**: Earned his MBA from the Wharton School of the University of Pennsylvania in 2002, where he was recognized as both a **Siebel Scholar** and a **Palmer Scholar**.

---

### 2. Career Journey Before Google
Prior to entering Google, Pichai worked as an engineer and materials scientist at semiconductor equipment maker **Applied Materials**, and later as a management consultant at **McKinsey & Company**, advising technology companies on product strategy and software operations.

---

### 3. Rise Through Google (2004–2015)
- **2004 (Google Toolbar)**: Joined Google in 2004, leading product management for the Google Toolbar, which allowed one-click search integration in third-party browsers.
- **2008 (Launch of Google Chrome)**: Anticipating browser competition, Pichai championed the development of Google's own web browser. Launched in September 2008, **Google Chrome** rapidly displaced Internet Explorer and Firefox to become the world's most popular web browser.
- **ChromeOS, Drive & Maps**: Directed the development of the lightweight **ChromeOS** for Chromebook laptops, and subsequently took charge of key consumer services including **Google Drive**, **Gmail**, and **Google Maps**.
- **2013 (Android Leadership)**: In March 2013, Pichai succeeded Andy Rubin as the head of **Android**, aligning Google's mobile operating system with developer ecosystems and hardware partnerships worldwide.

---

### 4. CEO Tenure & Alphabet Leadership (2015–Present)
- **Appointed CEO of Google (2015)**: During Google's corporate restructuring into the Alphabet Inc. parent company in August 2015, co-founders Larry Page and Sergey Brin selected Sundar Pichai as CEO of Google.
- **Appointed CEO of Alphabet Inc. (2019)**: In December 2019, Page and Brin officially stepped back from executive roles, appointing Pichai as CEO of Alphabet Inc., putting him in charge of both Google and "Other Bets" (such as Waymo, Verily, and DeepMind).
- **The "AI-First" Strategy**: In 2016, Pichai announced Google's strategic transition from "Mobile-First" to "AI-First." Under his direction, Google pioneered:
  - Custom deep learning silicon: **Tensor Processing Units (TPUs)** and Google Tensor smartphone chips.
  - Generative AI foundation models: Transformers, PaLM, and the frontier **Gemini** multimodal models.
  - AI Overviews and enterprise Gemini integrations across Google Workspace.
- **Google Cloud & Hardware**: Led Google Cloud to multi-billion dollar annual profitability and drove hardware maturity through the Google Pixel and Nest product families.

---

### 5. Career Milestones & Timeline
| Year | Position / Milestone | Organization |
|---|---|---|
| **1993** | B.Tech in Metallurgical Engineering (Silver Medalist) | IIT Kharagpur |
| **1995** | M.S. in Materials Science & Engineering | Stanford University |
| **2002** | M.B.A. (Palmer & Siebel Scholar) | Wharton School of Business |
| **2004** | Joined as Product Manager (Toolbar & Search) | Google |
| **2008** | Spearheaded Launch of Google Chrome Browser | Google |
| **2013** | Appointed Head of Android & Google Apps | Google |
| **2015** | Appointed Chief Executive Officer | Google |
| **2019** | Appointed Chief Executive Officer | Alphabet Inc. |
| **2022** | Conferred the **Padma Bhushan** Award | Government of India |
| **2023–2026** | Steered unified AI leadership with Google DeepMind & Gemini | Alphabet & Google |

---

### 6. Personal Life & Awards
- **Family**: Married to Anjali Pichai (née Haryani), a fellow student from IIT Kharagpur. They have two children, Kavya and Kiran.
- **Awards & Honors**: Awarded the **Padma Bhushan** in 2022 (India's third-highest civilian honor). Consistently ranked among the TIME 100 Most Influential People.
- **Interests**: Enthusiastic follower of cricket and European football (FC Barcelona).

Sources:
• [Sundar Pichai - Wikipedia](https://en.wikipedia.org/wiki/Sundar_Pichai)
• [Alphabet Corporate Governance & Leadership](https://abc.xyz/investor/other/board/)
• [Bloomberg Billionaires Profile](https://www.bloomberg.com/billionaires/)""".trimIndent(),
            sources = listOf(
                "Sundar Pichai - Wikipedia" to "https://en.wikipedia.org/wiki/Sundar_Pichai"
            )
        ),
        PersonProfile(
            name = "Elon Musk",
            headline = "CEO of Tesla & SpaceX, Owner of X",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/cb/Elon_Musk_Royal_Society_crop.jpg/440px-Elon_Musk_Royal_Society_crop.jpg",
            imageCaption = "Musk at the Royal Society",
            aliases = listOf(
                "tesla ceo", "ceo of tesla", "spacex ceo", "ceo of spacex", "x owner", "twitter owner",
                "elon musk", "elon", "musk", "who is tesla ceo", "who is the ceo of tesla"
            ),
            attributes = listOf(
                "Born" to "Elon Reeve Musk\n28 June 1971 (age 55)\nPretoria, South Africa",
                "Citizenship" to "South Africa • Canada • United States",
                "Education" to "Queen's University\nUniversity of Pennsylvania (B.A., B.S.)",
                "Occupation" to "Entrepreneur, investor, engineer",
                "Years active" to "1995–present",
                "Title" to "CEO of Tesla • CEO & Chief Engineer of SpaceX • Owner & CTO of X • Founder of xAI & Neuralink",
                "Children" to "12"
            ),
            summary = "Elon Musk is a technology entrepreneur, investor, and engineer. He is the founder and CEO of SpaceX, CEO of Tesla, founder of xAI, Neuralink, and The Boring Company, and owner and CTO of X (formerly Twitter).",
            detailedBiography = """### Elon Musk — Detailed Biography & Venture Portfolio
![Elon Musk](https://upload.wikimedia.org/wikipedia/commons/thumb/c/cb/Elon_Musk_Royal_Society_crop.jpg/440px-Elon_Musk_Royal_Society_crop.jpg)
*Musk at the Royal Society*

**Elon Reeve Musk** (born June 28, 1971) is a business magnate, engineer, and investor. He is the founder, CEO, and chief engineer of **SpaceX**; CEO and product architect of **Tesla, Inc.**; owner and CTO of **X** (formerly Twitter); founder of **The Boring Company** and **xAI**; and co-founder of **Neuralink** and **OpenAI**. He is routinely recognized as one of the wealthiest and most influential figures in global commerce.

---

### 1. Key Ventures & Roles
- **SpaceX**: Founded in 2002 to reduce space transportation costs and enable the colonization of Mars. Developed Falcon 9, Falcon Heavy, Dragon spacecraft, Starlink satellite internet, and the fully reusable Starship.
- **Tesla**: Joined as an early investor in 2004 and became CEO in 2008. Catalyzed the global shift to electric vehicles with the Roadster, Model S, Model 3, Model X, Model Y, and Cybertruck.
- **xAI & Grok**: Founded in 2023 to develop state-of-the-art AI models, deploying the Colossus supercomputer cluster and developing Grok AI.
- **Neuralink**: Developing implantable brain–computer interfaces (BCIs) to assist individuals with paralysis and cognitive conditions.

Sources:
• [Elon Musk - Wikipedia](https://en.wikipedia.org/wiki/Elon_Musk)""".trimIndent(),
            sources = listOf(
                "Elon Musk - Wikipedia" to "https://en.wikipedia.org/wiki/Elon_Musk"
            )
        ),
        PersonProfile(
            name = "Sam Altman",
            headline = "CEO of OpenAI",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/8/87/Sam_Altman_TechCrunch_Disrupt_2019_%28cropped%29.jpg/440px-Sam_Altman_TechCrunch_Disrupt_2019_%28cropped%29.jpg",
            imageCaption = "Altman in 2019",
            aliases = listOf(
                "openai ceo", "ceo of openai", "chatgpt ceo", "chatgpt founder", "sam altman", "sam", "altman",
                "who is openai ceo", "who is the ceo of openai"
            ),
            attributes = listOf(
                "Born" to "Samuel Harris Altman\n22 April 1985 (age 41)\nChicago, Illinois, U.S.",
                "Citizenship" to "American",
                "Education" to "Stanford University (dropped out)",
                "Occupation" to "Entrepreneur, investor, AI executive",
                "Years active" to "2005–present",
                "Title" to "CEO of OpenAI (since 2019) • Former President of Y Combinator"
            ),
            summary = "Sam Altman is an American entrepreneur and investor who is the Chief Executive Officer of OpenAI, the artificial intelligence company that created ChatGPT and GPT-4.",
            sources = listOf(
                "Sam Altman - Wikipedia" to "https://en.wikipedia.org/wiki/Sam_Altman"
            )
        ),
        PersonProfile(
            name = "Jensen Huang",
            headline = "Founder, President and CEO of Nvidia",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/d/d4/Jensen_Huang_at_Computex_2024.jpg/440px-Jensen_Huang_at_Computex_2024.jpg",
            imageCaption = "Huang in 2024",
            aliases = listOf(
                "nvidia ceo", "ceo of nvidia", "jensen huang", "jensen", "huang",
                "who is nvidia ceo", "who is the ceo of nvidia",
                "who is the ceo of nvidia company", "ceo of nvidia company", "nvidia's ceo", "nvidia leader"
            ),
            attributes = listOf(
                "Born" to "Jen-Hsun Huang\n17 February 1963 (age 63)\nTainan, Taiwan",
                "Citizenship" to "Taiwanese • American",
                "Education" to "Oregon State University (B.S.)\nStanford University (M.S.)",
                "Occupation" to "Electrical engineer, business executive",
                "Years active" to "1984–present",
                "Title" to "President and CEO of Nvidia (since 1993)"
            ),
            summary = "Jensen Huang is a Taiwanese-American electrical engineer and executive who co-founded Nvidia in 1993, pioneering GPUs for 3D computer graphics and building the foundational accelerated computing architecture for generative AI.",
            sources = listOf(
                "Jensen Huang - Wikipedia" to "https://en.wikipedia.org/wiki/Jensen_Huang"
            )
        ),
        PersonProfile(
            name = "Mukesh Ambani",
            headline = "Chairman and Managing Director of Reliance Industries",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/6/69/Mukesh_Ambani.jpg/440px-Mukesh_Ambani.jpg",
            imageCaption = "Mukesh Ambani",
            aliases = listOf(
                "mukesh ambani", "ambani", "reliance director", "director of reliance",
                "director of reliance company", "director of reliance industries",
                "reliance chairman", "chairman of reliance", "reliance ceo", "ceo of reliance",
                "who is the director of reliance", "who is the director of reliance industries",
                "who is the director of reliance company", "who is the chairman of reliance"
            ),
            attributes = listOf(
                "Born" to "19 April 1957 (age 68)\nAden, Colony of Aden (now Yemen)",
                "Citizenship" to "Indian",
                "Alma mater" to "Institute of Chemical Technology (B.E.)\nStanford University (attended MBA)",
                "Occupation" to "Chairman & Managing Director, Reliance Industries",
                "Years active" to "1981–present",
                "Title" to "Chairman and Managing Director (Reliance Industries Limited)"
            ),
            summary = "Mukesh Ambani is an Indian business magnate and the Chairman and Managing Director of Reliance Industries Limited (RIL), leading India's most valuable company across energy, petrochemicals, retail, telecommunications (Jio), and digital services.",
            sources = listOf(
                "Mukesh Ambani - Wikipedia" to "https://en.wikipedia.org/wiki/Mukesh_Ambani"
            )
        ),
        PersonProfile(
            name = "Sunil Bharti Mittal",
            headline = "Founder and Chairman of Bharti Airtel",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/e/e0/Sunil_Bharti_Mittal_at_World_Economic_Forum.jpg/440px-Sunil_Bharti_Mittal_at_World_Economic_Forum.jpg",
            imageCaption = "Sunil Bharti Mittal",
            aliases = listOf(
                "sunil mittal", "sunil bharti mittal", "mittal", "airtel director", "director of airtel",
                "director of airtel company", "airtel company director", "airtel company director name",
                "airtel chairman", "chairman of airtel", "airtel ceo", "ceo of airtel",
                "who is the director of airtel", "who is the director of airtel company",
                "who is the chairman of airtel", "bharti airtel director"
            ),
            attributes = listOf(
                "Born" to "23 October 1957 (age 68)\nLudhiana, Punjab, India",
                "Citizenship" to "Indian",
                "Alma mater" to "Panjab University (B.A., B.Sc.)",
                "Occupation" to "Founder & Chairman, Bharti Enterprises (Bharti Airtel)",
                "Years active" to "1976–present",
                "Executive Leadership" to "Sunil Bharti Mittal (Chairman) • Gopal Vittal (Vice Chairman, MD and CEO)",
                "Title" to "Founder and Chairman (Bharti Airtel Limited)"
            ),
            summary = "Sunil Bharti Mittal is an Indian billionaire entrepreneur, philanthropist, and the founder and Chairman of Bharti Enterprises. Bharti Airtel is India's pioneer telecom provider, serving over 500 million subscribers across South Asia and Africa. Gopal Vittal serves as Vice Chairman and Managing Director & CEO.",
            sources = listOf(
                "Sunil Bharti Mittal - Wikipedia" to "https://en.wikipedia.org/wiki/Sunil_Mittal",
                "Bharti Airtel - Leadership" to "https://www.airtel.in"
            )
        ),
        PersonProfile(
            name = "Mark Zuckerberg",
            headline = "Founder, Chairman and CEO of Meta",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/1/18/Mark_Zuckerberg_F8_2019_Keynote_%2832830578187%29_%28cropped%29.jpg/440px-Mark_Zuckerberg_F8_2019_Keynote_%2832830578187%29_%28cropped%29.jpg",
            imageCaption = "Zuckerberg in 2019",
            aliases = listOf(
                "meta ceo", "ceo of meta", "facebook ceo", "ceo of facebook", "mark zuckerberg", "zuckerberg",
                "who is meta ceo", "who is the ceo of meta"
            ),
            attributes = listOf(
                "Born" to "Mark Elliot Zuckerberg\n14 May 1984 (age 42)\nWhite Plains, New York, U.S.",
                "Citizenship" to "American",
                "Education" to "Harvard University (Hon. LL.D. 2017)",
                "Occupation" to "Internet entrepreneur, software engineer",
                "Years active" to "2004–present",
                "Title" to "Founder, Chairman and CEO of Meta Platforms",
                "Spouse" to "Priscilla Chan (m. 2012)"
            ),
            summary = "Mark Zuckerberg is an American technology entrepreneur who co-founded Facebook (now Meta Platforms) and leads its global platforms including Instagram, WhatsApp, Messenger, and open-source Llama AI models.",
            sources = listOf(
                "Mark Zuckerberg - Wikipedia" to "https://en.wikipedia.org/wiki/Mark_Zuckerberg"
            )
        ),
        PersonProfile(
            name = "Bill Gates",
            headline = "Co-founder of Microsoft & Philanthropist",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a8/Bill_Gates_2017_%28cropped%29.jpg/440px-Bill_Gates_2017_%28cropped%29.jpg",
            imageCaption = "Gates in 2017",
            aliases = listOf(
                "bill gates", "gates", "founder of microsoft", "microsoft founder"
            ),
            attributes = listOf(
                "Born" to "William Henry Gates III\n28 October 1955 (age 70)\nSeattle, Washington, U.S.",
                "Citizenship" to "American",
                "Education" to "Harvard University (dropped out, Hon. LL.D. 2007)",
                "Occupation" to "Software developer, investor, philanthropist",
                "Years active" to "1975–present",
                "Title" to "Co-chair of Bill & Melinda Gates Foundation • Former CEO of Microsoft"
            ),
            summary = "Bill Gates is an American business magnate, software developer, and philanthropist who co-founded Microsoft Corporation with Paul Allen and leads global public health initiatives through the Gates Foundation.",
            sources = listOf(
                "Bill Gates - Wikipedia" to "https://en.wikipedia.org/wiki/Bill_Gates"
            )
        ),
        PersonProfile(
            name = "A. P. J. Abdul Kalam",
            headline = "11th President of India & Aerospace Scientist",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/b/b0/A._P._J._Abdul_Kalam_in_2008.jpg/440px-A._P._J._Abdul_Kalam_in_2008.jpg",
            imageCaption = "Dr. Kalam in 2008",
            aliases = listOf(
                "apj abdul kalam", "abdul kalam", "kalam", "dr kalam", "missile man of india"
            ),
            attributes = listOf(
                "Born" to "Avul Pakir Jainulabdeen Abdul Kalam\n15 October 1931\nRameswaram, Tamil Nadu, India",
                "Died" to "27 July 2015 (aged 83)\nShillong, Meghalaya, India",
                "Citizenship" to "Indian",
                "Education" to "St. Joseph's College, Tiruchirappalli (B.Sc.)\nMadras Institute of Technology (Aerospace Engineering)",
                "Occupation" to "Aerospace scientist, author, statesman",
                "Title" to "11th President of India (2002–2007)",
                "Predecessor" to "K. R. Narayanan",
                "Successor" to "Pratibha Patil",
                "Awards" to "Bharat Ratna (1997)\nPadma Vibhushan (1990)\nPadma Bhushan (1981)"
            ),
            summary = "Dr. A. P. J. Abdul Kalam was an Indian aerospace scientist and statesman who served as the 11th President of India from 2002 to 2007. Widely celebrated as the 'Missile Man of India', he led the development of India's civilian space programme and military missile projects.",
            sources = listOf(
                "Official Portal of Dr. A.P.J. Abdul Kalam" to "http://www.abdulkalam.nic.in/",
                "A. P. J. Abdul Kalam - Wikipedia" to "https://en.wikipedia.org/wiki/A._P._J._Abdul_Kalam",
                "A.P.J. Abdul Kalam - Britannica" to "https://www.britannica.com/biography/A-P-J-Abdul-Kalam"
            )
        )
    )

    /**
     * Checks if a query is asking for information about a specific person or leadership role.
     */
    fun isPersonQuery(query: String): Boolean {
        val lower = query.lowercase(Locale.ROOT).trim()

        // Exclude obvious non-person technological / conceptual inquiries unless leadership is explicitly requested
        val isExplicitTech = lower.contains("gemini") || lower.contains("chatgpt") || lower.contains("claude") ||
                lower.contains("llama") || lower.contains("mistral") || lower.contains("rag ai") ||
                lower.contains("deepseek") || lower.contains("algorithm") || lower.contains("framework")
        val asksLeadership = lower.contains("ceo") || lower.contains("founder") || lower.contains("who made") ||
                lower.contains("who created") || lower.contains("who built") || lower.contains("who is")

        if (isExplicitTech && !asksLeadership) {
            return false
        }

        // 1. Direct match on registered full person names (with word boundaries)
        val fullPersonPattern = Regex(
            "(?i)\\b(?:sundar\\s+pichai|mark\\s+zuckerberg|satya\\s+nadella|elon\\s+musk|" +
            "sam\\s+altman|jensen\\s+huang|bill\\s+gates|abdul\\s+kalam|apj\\s+abdul\\s+kalam|" +
            "steve\\s+jobs|tim\\s+cook|jeff\\s+bezos|larry\\s+page|sergey\\s+brin)\\b"
        )
        if (fullPersonPattern.containsMatchIn(lower)) return true

        // 2. Explicit person / leadership inquiries
        val leadershipRolePattern = Regex(
            "(?i)\\b(?:who\\s+is|who\\s+was|biography\\s+of|profile\\s+of|" +
            "tell\\s+me\\s+about\\s+the\\s+person|the\\s+person|this\\s+person|that\\s+person|" +
            "ceo\\s+of|founder\\s+of|president\\s+of|head\\s+of|owner\\s+of)\\b"
        )
        if (leadershipRolePattern.containsMatchIn(lower)) return true

        // 3. Queries ending with or specifying CEO/founder explicitly
        if (Regex("(?i)\\b(?:ceo|founder|president)\\b").containsMatchIn(lower) &&
            !lower.startsWith("what is") && !lower.startsWith("how")
        ) {
            return true
        }

        return false
    }

    /**
     * Looks up a registered profile by name, role, or alias with strict word-boundary matching.
     */
    fun findProfile(query: String): PersonProfile? {
        val lower = query.lowercase(Locale.ROOT).trim()
        if (lower.isBlank()) return null

        // If the query is explicitly asking about non-person systems/tools like "Gemini AI",
        // never falsely resolve to a person profile unless an explicit leadership/founder role is queried.
        val mentionsTech = lower.contains("gemini") || lower.contains("chatgpt") || lower.contains("claude") ||
                lower.contains("llama") || lower.contains("mistral") || lower.contains("rag ai") ||
                lower.contains("deepseek") || lower.contains("python") || lower.contains("android")
        val asksPersonRole = lower.contains("ceo") || lower.contains("founder") || lower.contains("who made") ||
                lower.contains("who created") || lower.contains("who built")

        if (mentionsTech && !asksPersonRole) {
            return null
        }

        // 1. Exact match on name or aliases
        for (profile in PROFILES) {
            val profileLower = profile.name.lowercase(Locale.ROOT)
            if (lower == profileLower) return profile
            if (profile.aliases.any { it.equals(lower, ignoreCase = true) }) return profile
        }

        // 2. Multi-word alias / role matching with word boundaries (e.g. "google ceo", "ceo of meta", "sundar pichai")
        for (profile in PROFILES) {
            for (alias in profile.aliases) {
                val aliasLower = alias.lowercase(Locale.ROOT).trim()
                // Multi-word aliases (e.g. "google ceo", "meta ceo", "elon musk")
                if (aliasLower.contains(" ")) {
                    val pattern = Regex("(?i)\\b" + Regex.escape(aliasLower) + "\\b")
                    if (pattern.containsMatchIn(lower)) {
                        return profile
                    }
                }
            }
        }

        // 3. Full name containment with word boundaries (e.g. "tell me about Satya Nadella")
        for (profile in PROFILES) {
            val profileLower = profile.name.lowercase(Locale.ROOT)
            val namePattern = Regex("(?i)\\b" + Regex.escape(profileLower) + "\\b")
            if (namePattern.containsMatchIn(lower)) {
                return profile
            }
        }

        // 4. Distinct last names or unique identifiers (e.g. "Zuckerberg", "Pichai", "Nadella", "Kalam", "Huang")
        // Disallow generic or ambiguous single words like "mark", "bill", "sam", "gates" unless explicitly queried as a name
        val distinctLastNames = mapOf(
            "zuckerberg" to "Mark Zuckerberg",
            "pichai" to "Sundar Pichai",
            "nadella" to "Satya Nadella",
            "kalam" to "A. P. J. Abdul Kalam",
            "huang" to "Jensen Huang",
            "ambani" to "Mukesh Ambani",
            "mittal" to "Sunil Bharti Mittal",
            "altman" to "Sam Altman"
        )
        for ((lastName, targetName) in distinctLastNames) {
            val pattern = Regex("(?i)\\b" + Regex.escape(lastName) + "\\b")
            if (pattern.containsMatchIn(lower)) {
                return PROFILES.firstOrNull { it.name == targetName }
            }
        }

        // 5. Standalone single-word name queries (e.g. User literally just typed "Elon" or "Sundar")
        if (lower == "elon") return PROFILES.firstOrNull { it.name == "Elon Musk" }
        if (lower == "sundar") return PROFILES.firstOrNull { it.name == "Sundar Pichai" }
        if (lower == "satya") return PROFILES.firstOrNull { it.name == "Satya Nadella" }

        return null
    }

    /**
     * Dynamically extracts structured person profile attributes from web search snippets.
     */
    fun extractFromSnippets(personName: String, snippets: List<String>): PersonProfile {
        val fullText = snippets.joinToString("\n")
        val attributes = mutableListOf<Pair<String, String>>()

        // Extract Born
        val bornMatch = Regex("(?i)born\\s*[:–-]?\\s*([^\n;.]+)", RegexOption.IGNORE_CASE).find(fullText)
        if (bornMatch != null) {
            attributes.add("Born" to bornMatch.groupValues[1].trim())
        }

        // Extract Education
        val eduMatch = Regex("(?i)(?:education|alma mater)\\s*[:–-]?\\s*([^\n;.]+)", RegexOption.IGNORE_CASE).find(fullText)
        if (eduMatch != null) {
            attributes.add("Education" to eduMatch.groupValues[1].trim())
        }

        // Extract Title / Occupation
        val roleMatch = Regex("(?i)(?:occupation|title|role)\\s*[:–-]?\\s*([^\n;.]+)", RegexOption.IGNORE_CASE).find(fullText)
        if (roleMatch != null) {
            attributes.add("Title" to roleMatch.groupValues[1].trim())
        }

        val primarySnippet = snippets.firstOrNull { it.length > 50 } ?: "$personName is a prominent figure."
        val headline = attributes.firstOrNull { it.first == "Title" }?.second ?: "Public Profile"

        return PersonProfile(
            name = personName,
            headline = headline,
            attributes = attributes,
            summary = primarySnippet,
            sources = listOf("Wikipedia & Web Sources" to "https://en.wikipedia.org/wiki/" + personName.replace(" ", "_"))
        )
    }
}
