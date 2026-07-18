package com.workflowai.gemora.core.parser

/**
 * Maps custom UI DSL tag names to their semantic types.
 *
 * Unknown tags fall back to a generic container that preserves the full
 * parent-child hierarchy; text content inside unknown tags is never
 * promoted to the parent level.
 */
object CustomUiTagRegistry {

    enum class TagKind {
        /** Root user-profile block. */
        USER_PROFILE_ROOT,
        /** Profile card container. */
        USER_PROFILE_CARD,
        /** Viewpoint / perspective header. */
        VIEWPOINT_HEADER,
        /** Identity summary row (name, gender, age). */
        IDENTITY_SUMMARY,
        /** Profile display name. */
        PROFILE_NAME,
        /** Gender indicator. */
        GENDER,
        /** Age indicator. */
        AGE,
        /** Profile field group (labeled key-value rows). */
        PROFILE_FIELD_GROUP,
        /** Single labeled field with data-label attribute. */
        LABELED_FIELD,
        /** Apartment / location info card. */
        APARTMENT_INFO_CARD,
        /** Section title. */
        SECTION_TITLE,
        /** Room info item. */
        ROOM_INFO_ITEM,
        /** Fallback for unknown custom tags. */
        GENERIC_CONTAINER,
    }

    /** Returns the semantic kind for a known custom tag, or GENERIC_CONTAINER. */
    fun classify(tagName: String): TagKind = when (tagName.lowercase()) {
        "ua" -> TagKind.USER_PROFILE_ROOT
        "qb" -> TagKind.USER_PROFILE_CARD
        "qf" -> TagKind.VIEWPOINT_HEADER
        "qc" -> TagKind.IDENTITY_SUMMARY
        "qd" -> TagKind.PROFILE_NAME
        "qe" -> TagKind.GENDER
        "qe2" -> TagKind.AGE
        "qg" -> TagKind.PROFILE_FIELD_GROUP
        "qh" -> TagKind.LABELED_FIELD
        "ap-info" -> TagKind.APARTMENT_INFO_CARD
        "qn2" -> TagKind.SECTION_TITLE
        "rm-item" -> TagKind.ROOM_INFO_ITEM
        else -> TagKind.GENERIC_CONTAINER
    }

    /** Whether the tag name is a known custom UI DSL tag. */
    fun isKnown(tagName: String): Boolean = classify(tagName) != TagKind.GENERIC_CONTAINER

    /** All known custom tags (lowercase). */
    val knownTags: Set<String> = setOf(
        "ua", "qb", "qf", "qc", "qd", "qe", "qe2", "qg", "qh",
        "ap-info", "qn2", "rm-item",
    )

    /**
     * Returns true if tagName should be treated as a custom-UI structural tag
     * rather than passed through as unknown. This catches known custom UI tags
     * and unknown tags that follow the same naming convention (4+ chars, alpha-start).
     *
     * IMPORTANT: Unknown tags with 2-3 characters (mc, ms, ca, cb, qz, cc, mb,
     * abc, xyz, etc.) are NOT treated as custom UI — they are protocol noise
     * whose tag shells are stripped while inner text is preserved.
     */
    fun looksLikeCustomUiTag(tagName: String): Boolean {
        val lower = tagName.lowercase()
        if (isKnown(lower)) return true
        // Only treat 4+ char unknown alphabetic tags as generic containers.
        // Shorter tags are protocol noise — strip the tag, keep inner text.
        if (lower.length in 4..32 && lower.all { it.isLetterOrDigit() || it == '-' }) {
            return lower.first().isLetter()
        }
        return false
    }
}
