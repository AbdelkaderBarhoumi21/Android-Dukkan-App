package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * Placeholder until the Firebase implementation from the auth guide (§7) is written.
 * Everyone is signed out and every call fails with [AppFailure.Unknown], so the app runs
 * (language → onboarding → auth screens) without Firebase.
 */
class AuthRepositoryImpl @Inject constructor() : AuthRepository {

    override val currentUser: AuthUser? = null

    override suspend fun signUpWithEmail(email: String, password: String): AppResult<AuthUser> =
        notImplemented()

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> =
        notImplemented()

    override suspend fun sendEmailVerification(languageCode: String): EmptyResult = notImplemented()

    override suspend fun reloadCurrentUser(): AppResult<AuthUser> = notImplemented()

    override fun signOut() = Unit

    // TODO(firebase): replace with FirebaseAuth calls (auth guide §7).
    private fun notImplemented(): AppResult.Failure = AppResult.Failure(AppFailure.Unknown)
}
