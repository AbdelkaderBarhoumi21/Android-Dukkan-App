package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.remote.AuthRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.toAuthUser
import com.example.dukkanapp.features.auth.data.mapper.toFirebaseCredential
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * Placeholder until the Firebase implementation from the auth guide (§7) is written.
 * Everyone is signed out and every call fails with [AppFailure.Unknown], so the app runs
 * (language → onboarding → auth screens) without Firebase.
 */
class AuthRepositoryImpl @Inject constructor(
    private val remote: AuthRemoteDataSource,
    private val failureMapper: AppFailureMapper
) : AuthRepository {
    override val currentUser: AuthUser?
        get() = remote.currentUser?.toAuthUser()

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String,
    ): AppResult<AuthUser> = failureMapper.guardFailure {
        val user = remote.createUser(email, password)
        // Decision D2: the account exists now. A missing name must not fail sign-up;
        // the result is ignored on purpose (unexpected errors are still reported by the mapper).
        failureMapper.guardFailure { remote.updateDisplayName(user, displayName) }
        user.toAuthUser()
    }

    override suspend fun signInWithEmail(email: String, password: String): AppResult<AuthUser> =
        failureMapper.guardFailure { remote.signInWithEmail(email, password).toAuthUser() }

    override suspend fun signInWithSocial(credential: SocialCredential): AppResult<SignInOutcome> =
        failureMapper.guardFailure {
            val result = remote.signInWithCredential(credential.toFirebaseCredential())
            val user = result.user ?: throw AppException.Auth.NoCurrentUser()
            SignInOutcome(
                user = user.toAuthUser(),
                isNewUser = result.additionalUserInfo?.isNewUser == true,
            )
        }

    override suspend fun sendEmailVerification(languageCode: String): EmptyResult =
        failureMapper.guardFailure { remote.sendEmailVerification(languageCode) }

    override suspend fun reloadCurrentUser(): AppResult<AuthUser> =
        failureMapper.guardFailure { remote.reloadCurrentUser().toAuthUser() }

    override suspend fun sendPasswordResetEmail(email: String, languageCode: String): EmptyResult =
        failureMapper.guardFailure { remote.sendPasswordResetEmail(email, languageCode) }

    override fun signOut() = remote.signOut()
}
