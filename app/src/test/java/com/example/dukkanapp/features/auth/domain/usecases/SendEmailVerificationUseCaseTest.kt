package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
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

class SendEmailVerificationUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val useCase = SendEmailVerificationUseCase(authRepository, languageRepository)

    @Test
    fun `sends the email  in the app language`() = runTest {

        // arrange
        every { languageRepository.selectedLanguageCode } returns flowOf("ar")
        coEvery { authRepository.sendEmailVerification(any()) } returns AppResult.Success(Unit)
        // act
        val result = useCase(NoParams)
        //assert
        assertEquals(AppResult.Success(Unit), result)
        coVerify {
            authRepository.sendEmailVerification("ar")
        }
    }
}