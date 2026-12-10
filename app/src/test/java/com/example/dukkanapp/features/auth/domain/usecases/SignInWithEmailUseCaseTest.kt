package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class SignInWithEmailUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase = SignInWithEmailUseCase(
        authRepository, sessionRepository, syncSignedInUser
    )
    private val user = testAuthUser()
    private val params = SignInWithEmailUseCaseParams(
        email = "ab@gmail.com",
        password = "ab123",
        rememberMe = false

    )

    @Before
    fun setUp() {
        coEvery { sessionRepository.setRememberMe(any()) } just Runs
        coEvery {
            syncSignedInUser(
                SyncSignedInUserUseCaseParams(
                    any(),
                    any()
                )
            )
        } returns AppResult.Success(
            Unit
        )
    }

    @Test
    fun `on success saves keep me as logged in and syncs the profile`() = runTest {
        coEvery {
            authRepository.signInWithEmail(any(), any())
        } returns AppResult.Success(user)

        val result = useCase(params)
        assertEquals(AppResult.Success(user), result)
        coVerify { sessionRepository.setRememberMe(false) }
        coVerify { syncSignedInUser(SyncSignedInUserUseCaseParams(user, null)) }
    }

    @Test
    fun `on failure changes nothing`() = runTest {
        coEvery { authRepository.signInWithEmail(any(), any()) } returns AppResult.Failure(
            AppFailure.Auth.InvalidCredentials
        )
        val result = useCase(params)
        assertEquals(AppResult.Failure(AppFailure.Auth.InvalidCredentials), result)
        coVerify(exactly = 0) {
            sessionRepository.setRememberMe(any())
        }
        coVerify(exactly = 0) {
            syncSignedInUser(any())
        }
    }

    @Test
    fun `Params never prints the password`() {
        assertFalse(params.toString().contains("ab123"))
    }
}
