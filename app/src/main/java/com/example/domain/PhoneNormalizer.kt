package com.example.domain

object PhoneNormalizer {

    /**
     * Normalizes a Vietnamese or international phone number into a canonical lookup key.
     * Examples:
     *  - "0912 345 678" -> "+84912345678"
     *  - "84 912-345-678" -> "+84912345678"
     *  - "+84 912345678" -> "+84912345678"
     *  - "+1 (415) 555-0199" -> "+14155550199"
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLeadingPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) return ""

        return when {
            hasLeadingPlus -> "+$digits"
            digits.startsWith("00") && digits.length > 6 -> "+${digits.drop(2)}"
            digits.startsWith("84") && digits.length in 10..12 -> "+$digits"
            digits.startsWith("0") && digits.length in 9..11 -> "+84${digits.drop(1)}"
            else -> digits
        }
    }

    /**
     * Produces a deterministic, rules-compliant Firestore document ID matching `^[a-zA-Z0-9_\-]+$`.
     */
    fun toDocumentId(raw: String): String {
        val normalized = normalize(raw)
        val digitsOnly = normalized.filter { it.isDigit() }
        return if (digitsOnly.isNotEmpty()) "phone_$digitsOnly" else ""
    }

    /**
     * Formats normalized numbers into clean human-readable display form for Vietnamese and global numbers.
     */
    fun formatForDisplay(raw: String): String {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) return raw.trim()

        if (normalized.startsWith("+84") && normalized.length == 12) {
            val local = "0" + normalized.drop(3)
            return "${local.substring(0, 4)} ${local.substring(4, 7)} ${local.substring(7)}"
        }
        if (normalized.startsWith("+84") && normalized.length == 13) {
            val local = "0" + normalized.drop(3)
            return "${local.substring(0, 4)} ${local.substring(4, 7)} ${local.substring(7)}"
        }
        return normalized
    }

    fun isValidPhone(raw: String): Boolean {
        val normalized = normalize(raw)
        val digitCount = normalized.count { it.isDigit() }
        return digitCount in 6..16 && normalized.length in 6..20
    }
}
