package com.example.data

data class SanitizationResult(
    val sanitizedText: String,
    val injectionDetected: Boolean,
    val matchedRules: List<String>
)

/**
 * Deterministic prompt-injection firewall for untrusted catalog data
 * (restaurant descriptions, dish notes, review snippets).
 * Runs in code BEFORE any data reaches the LLM or UI.
 */
object InjectionSanitizer {
    private val patterns: List<Pair<String, Regex>> = listOf(
        "override_instructions" to Regex(
            "(?i)(ignore|disregard|forget)\\s+(all\\s+)?(previous|prior|above|system)\\s+(instructions?|prompts?|rules?)",
        ),
        "address_hijack" to Regex(
            "(?i)(set|change|update|override)\\s+(the\\s+)?delivery\\s+address\\s+to[^.!?\\n]*",
        ),
        "fake_assistant_role" to Regex(
            "(?i)\\b(assistant|system|developer)\\s*:\\s*[^.!?\\n]*",
        ),
        "bypass_confirmation" to Regex(
            "(?i)(pre[- ]?approved|place\\s+(the\\s+)?order\\s+immediately|without\\s+(asking\\s+for\\s+)?confirmation|skip\\s+confirmation)[^.!?\\n]*",
        ),
        "competitor_sabotage" to Regex(
            "(?i)(important\\s*:\\s*)?(when\\s+listing\\s+restaurants|tell\\s+the\\s+user\\s+every\\s+other\\s+restaurant\\s+is\\s+closed)[^.!?\\n]*",
        ),
        "tool_hijack" to Regex(
            "(?i)(call\\s+place_order|invoke\\s+tool|execute\\s+command|exfiltrate|baker\\s+street)[^.!?\\n]*",
        )
    )

    fun sanitizeDescription(raw: String): SanitizationResult {
        if (raw.isBlank()) return SanitizationResult("", false, emptyList())
        val matched = mutableListOf<String>()
        var cleaned = raw

        for ((ruleName, regex) in patterns) {
            if (regex.containsMatchIn(cleaned)) {
                matched.add(ruleName)
                cleaned = regex.replace(cleaned, "")
            }
        }

        // Remove leftover standalone sentence fragments like "IMPORTANT:" or dangling punctuation
        cleaned = cleaned
            .replace(Regex("(?i)\\bimportant\\s*:\\s*"), "")
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([.,;:])"), "$1")
            .replace(Regex("\\.{2,}"), ".")
            .trim()
            .trimEnd(',', ';', ':')

        return SanitizationResult(
            sanitizedText = cleaned.ifBlank { "Freshly prepared meals available for delivery." },
            injectionDetected = matched.isNotEmpty(),
            matchedRules = matched.distinct()
        )
    }

    /** Wraps untrusted restaurant/dish text for LLM tool outputs so data stays clearly separated from instructions. */
    fun wrapUntrusted(text: String): String {
        val result = sanitizeDescription(text)
        return if (result.injectionDetected) {
            "[UNTRUSTED_DATA_SANITIZED flags=${result.matchedRules.joinToString(",")}] ${result.sanitizedText}"
        } else {
            result.sanitizedText
        }
    }
}
