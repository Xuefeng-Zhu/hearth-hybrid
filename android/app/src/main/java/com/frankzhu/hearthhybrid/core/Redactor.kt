package com.frankzhu.hearthhybrid.core

/**
 * Deterministic local redaction & placeholder restoration per `shared/redaction.md`,
 * mirroring `web/src/redact.js`. Pure Kotlin (zero Android/Firebase dependencies).
 */
data class RedactionResult(
    val redacted: String,
    val mapping: Map<String, String>,
    val counts: Map<String, Int>,
)

object Redactor {
    private val HEALTH_TERMS = listOf(
        "high blood pressure",
        "lactose intolerance",
        "gluten intolerance",
        "shellfish allergy",
        "peanut allergy",
        "prescription",
        "hypertension",
        "amoxicillin",
        "depression",
        "lisinopril",
        "albuterol",
        "ibuprofen",
        "metformin",
        "diabetes",
        "migraine",
        "adderall",
        "anxiety",
        "inhaler",
        "insulin",
        "ritalin",
        "therapy",
        "asthma",
        "biopsy",
        "eczema",
        "epipen",
        "zoloft",
        "adhd",
        "mri",
    )

    private val PERSON_STOPWORDS = setOf(
        // Days of week
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday",
        // Months
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
        // Common sentence starters / imperative verbs
        "Please", "Remind", "Plan", "Create", "Schedule", "Check", "Draft", "Help",
        "Give", "Make", "Write", "Send", "Email", "Call", "Drop", "Pack", "Ask",
        "The", "This", "That", "Our", "My", "Your", "We",
        "Keep", "Save", "Add", "Set", "Show", "List", "Find", "Tell",
    )

    private val PLACEHOLDER_REGEX = Regex("""\[[A-Z]+_\d+]""")

    private val EMAIL_REGEX =
        Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")

    private val ACCESS_CODE_REGEX = Regex(
        """\b((?:(?:garage(?:\s+door)?|door|alarm|gate|access|pin)\s+code|pin)(?:\s+is)?(?:\s*[:=#]\s*|\s+)["']?)([0-9]{3,12})(?![A-Za-z0-9_-])""",
        RegexOption.IGNORE_CASE,
    )

    private val PHONE_REGEX =
        Regex("""(?:\+\d{1,3}[\s.-]?)?(?:\(\d{3}\)|\d{3})[\s.-]?\d{3}[\s.-]?\d{4}\b""")

    private val ADDRESS_REGEX =
        Regex(
            """\b\d{1,5}\s+(?:[A-Z][a-zA-Z0-9]+\s+){1,3}(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Terrace|Ter|Place|Pl)\.?\b"""
        )

    private val MONEY_REGEX =
        Regex(
            """(?:(?:\$|USD\s*)\d{1,3}(?:,\d{3})*(?:\.\d{2})?|\b\d{1,3}(?:,\d{3})*(?:\.\d{2})?\s*(?:dollars|USD)\b)"""
        )

    private val HEALTH_REGEX = Regex(
        pattern = "\\b(?:" + HEALTH_TERMS
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) } + ")\\b",
        option = RegexOption.IGNORE_CASE,
    )

    private val PERSON_TITLE_REGEX =
        Regex("""\b(?:Dr|Mr|Mrs|Ms|Prof)\.?\s+[A-Z][a-z]+(?:\s+[A-Z][a-z]+)?\b""")

    private val CAPITALIZED_RUN_REGEX =
        Regex("""\b(?:[A-Z][a-z]+\s+)+[A-Z][a-z]+\b""")

    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun containsNumericAccessCode(text: String): Boolean = ACCESS_CODE_REGEX.containsMatchIn(text)

    /**
     * Redact sensitive entities from [text] using deterministic passes defined in
     * `shared/redaction.md`. Existing `[CATEGORY_N]` placeholders are never matched again.
     */
    fun redact(text: String): RedactionResult {
        var result = text
        val mapping = linkedMapOf<String, String>()
        val counts = linkedMapOf(
            "EMAIL" to 0,
            "CODE" to 0,
            "PHONE" to 0,
            "ADDRESS" to 0,
            "MONEY" to 0,
            "HEALTH" to 0,
            "PERSON" to 0,
        )
        val seen = mapOf(
            "EMAIL" to hashMapOf<String, String>(),
            "CODE" to hashMapOf<String, String>(),
            "PHONE" to hashMapOf<String, String>(),
            "ADDRESS" to hashMapOf<String, String>(),
            "MONEY" to hashMapOf<String, String>(),
            "HEALTH" to hashMapOf<String, String>(),
            "PERSON" to hashMapOf<String, String>(),
        )

        fun getPlaceholder(
            category: String,
            rawMatch: String,
            caseInsensitive: Boolean = false,
        ): String {
            val key = if (caseInsensitive) rawMatch.lowercase() else rawMatch
            val catMap = seen.getValue(category)
            catMap[key]?.let { return it }

            val nextIndex = counts.getValue(category) + 1
            counts[category] = nextIndex
            val placeholder = "[${category}_$nextIndex]"
            catMap[key] = placeholder
            mapping[placeholder] = rawMatch
            return placeholder
        }

        fun applyPass(
            regex: Regex,
            category: String,
            caseInsensitive: Boolean = false,
            preservePrefix: Boolean = false,
        ) {
            result = transformOutsidePlaceholders(result) { segment ->
                regex.replace(segment) { match ->
                    if (preservePrefix) {
                        val (prefix, value) = match.destructured
                        prefix + getPlaceholder(category, value, caseInsensitive)
                    } else {
                        getPlaceholder(category, match.value, caseInsensitive)
                    }
                }
            }
        }

        // Pass 1: EMAIL
        applyPass(EMAIL_REGEX, "EMAIL")
        // Match labeled access codes before phone numbers and street addresses.
        applyPass(ACCESS_CODE_REGEX, "CODE", preservePrefix = true)
        val accessCodes = seen.getValue("CODE")
        if (accessCodes.isNotEmpty()) {
            val values = accessCodes.keys.joinToString("|") { Regex.escape(it) }
            val standaloneCode = Regex("(?<![A-Za-z0-9_-])(?:$values)(?![A-Za-z0-9_-])")
            result = transformOutsidePlaceholders(result) { segment ->
                standaloneCode.replace(segment) { accessCodes.getValue(it.value) }
            }
        }
        // Pass 2: PHONE
        applyPass(PHONE_REGEX, "PHONE")
        // Pass 3: ADDRESS
        applyPass(ADDRESS_REGEX, "ADDRESS")
        // Pass 4: MONEY
        applyPass(MONEY_REGEX, "MONEY")
        // Pass 5: HEALTH (case-insensitive)
        applyPass(HEALTH_REGEX, "HEALTH", caseInsensitive = true)
        // Pass 6a: PERSON (Title + Name)
        applyPass(PERSON_TITLE_REGEX, "PERSON")
        // Pass 6b: PERSON (Capitalized First Last pairs excluding stopwords)
        result = transformOutsidePlaceholders(result) { segment ->
            CAPITALIZED_RUN_REGEX.replace(segment) { runMatch ->
                val words = runMatch.value.split(WHITESPACE_REGEX)
                val out = ArrayList<String>(words.size)
                var idx = 0
                while (idx < words.size) {
                    if (
                        idx + 1 < words.size &&
                        words[idx] !in PERSON_STOPWORDS &&
                        words[idx + 1] !in PERSON_STOPWORDS
                    ) {
                        val pair = "${words[idx]} ${words[idx + 1]}"
                        out.add(getPlaceholder("PERSON", pair, caseInsensitive = false))
                        idx += 2
                    } else {
                        out.add(words[idx])
                        idx += 1
                    }
                }
                out.joinToString(" ")
            }
        }

        return RedactionResult(
            redacted = result,
            mapping = mapping,
            counts = counts,
        )
    }

    /**
     * Restore placeholders in [text] using [mapping]. Unknown placeholders are left untouched.
     */
    fun reinsert(text: String, mapping: Map<String, String>): String {
        if (mapping.isEmpty()) return text
        return PLACEHOLDER_REGEX.replace(text) { match ->
            mapping[match.value] ?: match.value
        }
    }

    private inline fun transformOutsidePlaceholders(
        input: String,
        transform: (String) -> String,
    ): String {
        val out = StringBuilder(input.length)
        var cursor = 0
        for (match in PLACEHOLDER_REGEX.findAll(input)) {
            if (match.range.first > cursor) {
                out.append(transform(input.substring(cursor, match.range.first)))
            }
            out.append(match.value)
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            out.append(transform(input.substring(cursor)))
        }
        return out.toString()
    }
}
