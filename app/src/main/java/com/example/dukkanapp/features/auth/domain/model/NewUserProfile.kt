package com.example.dukkanapp.features.auth.domain.model

/**
 * Fields written once, when users/{uid} is created. Sign-up fills it from the form (02.3);
 * a first Google/Facebook sign-in builds it from the provider's display name.
 * Never rewritten on later sign-ins, so the user's own profile edits are kept.
 */
data class NewUserProfile(
    /** Null when the provider gave no name. */
    val firstName: String?,
    /** Null when the name is a single word ("Amira"). */
    val lastName: String?,
    /** "Send me deals by email" (02.3). Opt-in: false unless ticked. */
    val marketingOptIn: Boolean,
) {
    companion object {
        /**
         * Splits a provider display name at the first run of spaces:
         * - "Amira Ben Salah" → ("Amira", "Ben Salah")
         * - "Amira"           → ("Amira", null)
         * - "  Amira   Ben  " → ("Amira", "Ben")
         * - "", "   " or null → (null, null)
         */
        fun fromFullName(fullName: String?, marketingOptIn: Boolean = false): NewUserProfile {
            // orEmpty(): null → "" (no crash). trim(): drop outer spaces.
            // \\s+ = one or more spaces, so double spaces make no empty piece.
            // limit = 2: everything after the first word stays together as the last name.
            val parts = fullName.orEmpty().trim().split(Regex("\\s+"), limit = 2)
            return NewUserProfile(
                // getOrNull(i): null when the piece doesn't exist.
                // takeIf { isNotEmpty() }: "".split(...) gives [""], so a blank name becomes null.
                firstName = parts.getOrNull(0)?.takeIf { it.isNotEmpty() },
                lastName = parts.getOrNull(1)?.takeIf { it.isNotEmpty() },
                marketingOptIn = marketingOptIn,
            )
        }
    }
}
