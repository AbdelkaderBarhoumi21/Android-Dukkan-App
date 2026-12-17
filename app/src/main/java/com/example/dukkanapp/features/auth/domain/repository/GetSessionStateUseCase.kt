package com.example.dukkanapp.features.auth.domain.repository

import com.example.dukkanapp.features.auth.domain.model.SessionState
import javax.inject.Inject

/** Where does this user belong right now? Used by app start (Part G). */
class GetSessionStateUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    operator fun invoke(): SessionState {
        val user = authRepository.currentUser ?: return SessionState.SignedOut
        return if (user.needsEmailVerification) SessionState.EmailNotVerified else SessionState.SignedIn
    }
}