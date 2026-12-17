package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class SendPasswordResetEmailUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val languageRepository: LanguageRepository
) : UseCase<String, Unit> {
    override suspend fun invoke(params: String): EmptyResult =
        authRepository.sendPasswordResetEmail(
            params,
            languageCode = languageRepository.selectedLanguageCode.first()
        )
}