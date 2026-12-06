package com.example.dukkanapp.features.auth.domain.model

/**
 * The signed-in user as the app sees it. Built from Firebase's user by AuthUserMapper (data layer).
 */
data class AuthUser(
    val uid: String,
    /** Null for some Facebook accounts (phone-number sign-ups never shared an email). */
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    /** Cached by Firebase. Only changes after reloadCurrentUser() or a new sign-in. */
    val isEmailVerified: Boolean,
    /** e.g. ["password"], ["google.com"], ["google.com", "password"]. See [AuthProvider]. */
    val providerIds: List<String>,
) {
    /**
     * Decision D1: only email/password-only accounts must click the link.
     * Google already verified the address; Facebook users never typed a password with it.
     */
    val needsEmailVerification: Boolean
        get() = !isEmailVerified && providerIds == listOf(AuthProvider.PASSWORD)

    /** "Amira Ben Salah" → "Amira", for "You're all set, Amira!" (02.5). Empty when unknown. */
    val firstName: String
        get() = displayName?.trim()?.substringBefore(' ').orEmpty()
}