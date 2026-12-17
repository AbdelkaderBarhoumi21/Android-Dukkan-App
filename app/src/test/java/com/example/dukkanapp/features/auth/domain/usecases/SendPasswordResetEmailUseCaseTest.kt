package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SendPasswordResetEmailUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val useCase = SendPasswordResetEmailUseCase(authRepository, languageRepository)

    @Test
    fun `sends the reset email in the app language`() = runTest {
        every {
            languageRepository.selectedLanguageCode
        } returns flowOf("fr")
        coEvery {
            authRepository.sendPasswordResetEmail(any(), any())
        } returns AppResult.Success(Unit)

        val result = useCase("ab@gmail.com")

        assertEquals(AppResult.Success(Unit), result)
        coVerify { authRepository.sendPasswordResetEmail("ab@gmail.com", "fr") }
    }
}