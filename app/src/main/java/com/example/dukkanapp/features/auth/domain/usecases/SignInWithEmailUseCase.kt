package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.onSuccess
import com.example.dukkanapp.core.usecase.UseCase
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository

data class SignInWithEmailUseCaseParams(
    val email: String,
    val password: String,
    val rememberMe: Boolean
) {
    override fun toString(): String {
        return "SignInWithEmailUseCaseParams(email=$email, password=***, rememberMe=$rememberMe)"
    }
}

class SignInWithEmailUseCase(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository,
    private val syncSignedInUser: SyncSignedInUserUseCase,
) : UseCase<SignInWithEmailUseCaseParams, AuthUser> {
    override suspend fun invoke(params: SignInWithEmailUseCaseParams): AppResult<AuthUser> =
        authRepository.signInWithEmail(params.email, params.password).onSuccess { user ->
            sessionRepository.setRememberMe(params.rememberMe)
            syncSignedInUser(SyncSignedInUserUseCaseParams(user = user))
        }


}