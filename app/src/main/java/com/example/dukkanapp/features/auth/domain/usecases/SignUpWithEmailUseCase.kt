package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.map
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.model.SignUpOutCome
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject


data class SignUpWithEmailUseCaseParams(
    val fullName: String,
    val email: String,
    val password: String,
    val marketingOptIn: Boolean
) {
    override fun toString(): String = "Params(fullName = $fullName, email=$email, password=****)"
}

class SignUpWithEmailUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val languageRepository: LanguageRepository,
    private val syncSignedInUser: SyncSignedInUserUseCase
) : UseCase<SignUpWithEmailUseCaseParams, SignUpOutCome> {
    override suspend fun invoke(params: SignUpWithEmailUseCaseParams): AppResult<SignUpOutCome> {
        val languageCode = languageRepository.selectedLanguageCode.first()
        return authRepository.signUpWithEmail(
            email = params.email,
            password = params.password,
            displayName = params.fullName
        ).map { user ->
            val emailSend = authRepository.sendEmailVerification(languageCode) is AppResult.Success
            sessionRepository.setRememberMe(true)
            // Best effort: the account exists even if the profile write fails.
            syncSignedInUser(
                SyncSignedInUserUseCaseParams(
                    user = user,
                    newProfile = NewUserProfile.fromFullName(
                        params.fullName, params.marketingOptIn
                    )
                )
            )

            SignUpOutCome(
                user = user,
                verificationEmailSent = emailSend
            )
        }
    }
}