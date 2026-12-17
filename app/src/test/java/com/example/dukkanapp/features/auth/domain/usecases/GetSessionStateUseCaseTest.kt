package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.features.auth.domain.model.SessionState
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.GetSessionStateUseCase
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class GetSessionStateUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val useCase = GetSessionStateUseCase(authRepository)

    @Test
    fun `no cached user means signed out`() {
        every {
            authRepository.currentUser
        } returns null
        assertEquals(SessionState.SignedOut, useCase())
    }

    @Test
    fun `an  unverified email account is not signed in yet`() {
        every { authRepository.currentUser } returns testAuthUser(isEmailVerified = false)

        assertEquals(SessionState.EmailNotVerified, useCase())
    }

    @Test
    fun `a verified account is signed in`() {
        every {
            authRepository.currentUser
        } returns testAuthUser(isEmailVerified = true)

        assertEquals(SessionState.SignedIn, useCase())
    }

}