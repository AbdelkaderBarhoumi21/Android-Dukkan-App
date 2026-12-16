package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * "I've verified" and every ON_RESUME of 02.6. Returns the fresh user: the caller reads
 * isEmailVerified (navigate or show 02.7) and firstName (02.5 greeting).
 */
class CheckEmailVerificationUseCase @Inject constructor(
    private val authRepository: AuthRepository
) : UseCase<NoParams, AuthUser> {
    override suspend fun invoke(params: NoParams): AppResult<AuthUser> =
        authRepository.reloadCurrentUser()
}