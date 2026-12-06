package com.example.dukkanapp.features.auth.domain.model

/**
 * How a user signs in. The values are the provider ids Firebase uses, kept as plain strings
 * so the domain doesn't import Firebase. Also stored in users/{uid}.authProviders.
 */
object AuthProvider {
    const val PASSWORD = "password"
    const val GOOGLE = "google.com"
    const val FACEBOOK = "facebook.com"
}