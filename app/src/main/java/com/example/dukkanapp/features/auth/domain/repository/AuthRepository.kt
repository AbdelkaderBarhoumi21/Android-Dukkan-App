package com.example.dukkanapp.features.auth.domain.repository

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential

/** Identity only (Firebase Auth). The profile document is UserRepository's job. Never throws. */
interface AuthRepository {
    /** Cached on disk by Firebase: no network call, safe at app start. null = signed out. */
    val currentUser: AuthUser?

    /** Creates the account and sets its display name (best effort). The user is signed in afterwards. */
    suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String
    ): AppResult<AuthUser>

    suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser>

    /** Exchanges a Google/Facebook token for a Firebase session. Creates the account on first use. */
    suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome>

    /** [languageCode] picks the language of Firebase's email template ("ar", "fr", "en"). */
    suspend fun sendEmailVerification(languageCode: String): EmptyResult

    /** Fetches the user from the server: the cached isEmailVerified never changes on its own. */
    suspend fun reloadCurrentUser(): AppResult<AuthUser>

    /** Succeeds for unknown emails too (email enumeration protection, decision D8). */
    suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult

    /** Local only, instant, can't fail. Does not sign out of Google (Part I). */
    fun signOut()
}