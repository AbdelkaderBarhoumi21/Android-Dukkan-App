package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SignOutUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val useCase = SignOutUseCase(authRepository, sessionRepository)

    @Test
    fun `signs out of firebase then forgets Remember me`() = runTest {
        every { authRepository.signOut() } just Runs
        coEvery { sessionRepository.clear() } just Runs

        useCase()
        coVerifyOrder {
            authRepository.signOut()
            sessionRepository.clear()
        }
    }
}