package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

// Google	 => no need for verification because Google already verified the email
// Mail + Password => need email verification
class SendEmailVerificationUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val languageRepository: LanguageRepository,
) : UseCase<NoParams, Unit> {
    override suspend fun invoke(params: NoParams): EmptyResult =
        authRepository.sendEmailVerification(languageRepository.selectedLanguageCode.first())
}