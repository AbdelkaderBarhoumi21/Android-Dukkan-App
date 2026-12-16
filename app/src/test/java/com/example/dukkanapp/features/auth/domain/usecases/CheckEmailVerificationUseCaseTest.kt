package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckEmailVerificationUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val useCase = CheckEmailVerificationUseCase(authRepository)

    @Test
    fun `returns the user fresh from the server`() = runTest {
        val freshUser = testAuthUser(isEmailVerified = true)
        coEvery { authRepository.reloadCurrentUser() } returns AppResult.Success(freshUser)

        val result = useCase(NoParams)
        assertEquals(AppResult.Success(freshUser), result)
    }
}