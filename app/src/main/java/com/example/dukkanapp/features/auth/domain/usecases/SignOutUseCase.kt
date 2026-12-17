package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

/**
 * Signing out always succeeds for the user: Firebase's signOut() is local and can't fail.
 * Later, the device document is deleted here first (see "Later" at the end of doc 04).
 */

class SignOutUseCase @Inject constructor(
    private val authRepository: AuthRepository,
    private val sessionRepository: SessionRepository
) {
    suspend operator fun invoke() {
        authRepository.signOut()
        // The next person on this phone starts from the default.
        sessionRepository.clear()
    }
}