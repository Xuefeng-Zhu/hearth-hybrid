package com.frankzhu.hearthhybrid.core

/**
 * Deterministic keyword/regex classifier fallback used when the on-device
 * Gemini Nano classifier is unavailable. Mirrors `web/src/router.js:classifyPromptFallback`
 * and `web/src/assistant.js:parseClassifierJson`. Never calls cloud models.
 */
object FallbackClassifier {
    private val SENSITIVE_PATTERNS = listOf(
        // Email
        Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b"""),
        // Phone
        Regex("""(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b"""),
        // Money
        Regex(
            """(?:\$|USD\s*)\d[\d,]*(?:\.\d{2})?|\b\d[\d,]*(?:\.\d{2})?\s*(?:dollars|USD)\b""",
            RegexOption.IGNORE_CASE,
        ),
        // Street address
        Regex(
            """\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b"""
        ),
        // Health, financial, credential, or private household keywords
        Regex(
            """\b(?:asthma|diabetes|adhd|eczema|migraine|anxiety|depression|peanut allergy|shellfish allergy|gluten intolerance|lactose intolerance|high blood pressure|hypertension|albuterol|insulin|amoxicillin|ibuprofen|epipen|inhaler|zoloft|adderall|ritalin|metformin|lisinopril|prescription|biopsy|mri|therapy|doctor|pediatrician|medication|diagnosis|symptoms|ssn|social security|bank account|routing number|password|pin code|door code|alarm code|salary|mortgage|tuition|daycare bill|medical bill|privat(?:e|ely))\b""",
            RegexOption.IGNORE_CASE,
        ),
        // Titled person name
        Regex("""\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+"""),
        // Pre-redacted privacy placeholders
        Regex("""\[(?:EMAIL|PHONE|ADDRESS|MONEY|HEALTH|PERSON|CODE)_\d+\]"""),
    )

    private val HIGH_COMPLEXITY_PATTERNS = listOf(
        Regex(
            """\b(?:plan|itinerary|budget|compare|comparison|analyze|analysis|strategy|schedule for the week|5-day|7-day|weekly|monthly|detailed|step-by-step|comprehensive|meal plan|travel plan|pros and cons|optimize|research)\b""",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val WORLD_KNOWLEDGE_PATTERNS = listOf(
        Regex(
            """\b(?:weather|forecast|news|current|today's|latest|hours for|open now|directions to|flight|traffic|stock price|who won|what year|history of|capital of|best restaurants|near me|recipes? for|how far is|search the web|web search|look up online|(?:draft|send|write)\s+an?\s+(?:[\w,]+\s+){0,3}email)\b""",
            RegexOption.IGNORE_CASE,
        ),
    )

    private val WHITESPACE_REGEX = Regex("""\s+""")

    private val JSON_OBJECT_REGEX = Regex("""\{[\s\S]*\}""")
    private val SENSITIVE_FIELD_REGEX = Regex(""""sensitive"\s*:\s*(true|false)""")
    private val COMPLEXITY_FIELD_REGEX = Regex(""""complexity"\s*:\s*"(low|high)"""")
    private val WORLD_KNOWLEDGE_FIELD_REGEX = Regex(""""needs_world_knowledge"\s*:\s*(true|false)""")

    fun classify(prompt: String, onDeviceResult: ClassifierResult? = null): ClassifierResult {
        val text = prompt.trim()
        val containsCode = Redactor.containsNumericAccessCode(text)
        if (onDeviceResult != null) {
            return onDeviceResult.copy(sensitive = onDeviceResult.sensitive || containsCode)
        }

        val sensitive = containsCode || SENSITIVE_PATTERNS.any { it.containsMatchIn(text) }
        val wordCount = if (text.isEmpty()) 0 else text.split(WHITESPACE_REGEX).size
        val complexity = if (wordCount >= 24 || HIGH_COMPLEXITY_PATTERNS.any { it.containsMatchIn(text) }) {
            Complexity.HIGH
        } else {
            Complexity.LOW
        }
        val needsWorldKnowledge = WORLD_KNOWLEDGE_PATTERNS.any { it.containsMatchIn(text) }

        return ClassifierResult(
            sensitive = sensitive,
            complexity = complexity,
            needsWorldKnowledge = needsWorldKnowledge,
        )
    }

    /**
     * Parse strict JSON emitted by the on-device classifier model:
     * `{"sensitive": bool, "complexity": "low"|"high", "needs_world_knowledge": bool}`.
     * Returns `null` if the response is missing or malformed so callers fall back safely.
     */
    fun parseClassifierJson(rawText: String?): ClassifierResult? {
        if (rawText.isNullOrBlank()) return null
        val jsonObject = JSON_OBJECT_REGEX.find(rawText)?.value ?: return null
        val sensitiveStr = SENSITIVE_FIELD_REGEX.find(jsonObject)?.groupValues?.get(1) ?: return null
        val complexityStr = COMPLEXITY_FIELD_REGEX.find(jsonObject)?.groupValues?.get(1) ?: return null
        val wkStr = WORLD_KNOWLEDGE_FIELD_REGEX.find(jsonObject)?.groupValues?.get(1) ?: return null

        return ClassifierResult(
            sensitive = sensitiveStr.toBooleanStrict(),
            complexity = Complexity.fromWire(complexityStr),
            needsWorldKnowledge = wkStr.toBooleanStrict(),
        )
    }
}
