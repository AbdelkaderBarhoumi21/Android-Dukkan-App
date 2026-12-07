package com.example.dukkanapp.features.auth.domain.model

/**
 * A token from Google or Facebook, ready to be exchanged for a Firebase session.
 * The screen obtains it (needs an Activity), the repository exchanges it.
 *
 * Not data classes on purpose: data class toString() would print the token into logs.
 */
sealed interface SocialCredential {
    val providerId: String

    class Google(val idToken: String) : SocialCredential {
        override val providerId = AuthProvider.GOOGLE
        override fun toString() = "SocialCredential.Google(idToken=***)"
    }

    class Facebook(val accessToken: String) : SocialCredential {
        override val providerId = AuthProvider.FACEBOOK
        override fun toString() = "SocialCredential.Facebook(accessToken=***)"
    }
}