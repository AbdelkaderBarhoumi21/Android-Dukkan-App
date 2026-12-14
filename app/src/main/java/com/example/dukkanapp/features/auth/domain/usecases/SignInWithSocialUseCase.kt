package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.onSuccess
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.SignInOutcome
import com.example.dukkanapp.features.auth.domain.model.SocialCredential
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

data class SignInWithSocialUseCaseParams(
    val credential: SocialCredential,
    val rememberMe: Boolean
)

/** "Continue with Google / Facebook" on 02.1 and 02.2. One use case for every provider (OCP). */
class SignInWithSocialUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val syncSignedInUserUseCase: SyncSignedInUserUseCase
) : UseCase<SignInWithSocialUseCaseParams, SignInOutcome> {
    override suspend fun invoke(params: SignInWithSocialUseCaseParams): AppResult<SignInOutcome> =
        authRepository.signInWithSocial(credential = params.credential)
            .onSuccess { outCome ->
                sessionRepository.setRememberMe(params.rememberMe)
                // newProfile = null: the repository builds names from the provider's display name.
                syncSignedInUserUseCase(SyncSignedInUserUseCaseParams(outCome.user))

            }
}