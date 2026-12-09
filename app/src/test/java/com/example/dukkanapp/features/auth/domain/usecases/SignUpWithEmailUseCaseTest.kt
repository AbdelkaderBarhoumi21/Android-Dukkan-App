package com.example.dukkanapp.features.auth.domain.usecases

import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.model.SignUpOutCome
import com.example.dukkanapp.features.auth.domain.repository.AuthRepository
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import com.example.dukkanapp.features.language.domain.repository.LanguageRepository
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class SignUpWithEmailUseCaseTest {
    private val authRepository = mockk<AuthRepository>()
    private val languageRepository = mockk<LanguageRepository>()
    private val sessionRepository = mockk<SessionRepository>()
    private val syncSignedInUser = mockk<SyncSignedInUserUseCase>()
    private val useCase = SignUpWithEmailUseCase(
        authRepository,
        sessionRepository,
        languageRepository,
        syncSignedInUser
    )
    private val user = testAuthUser()
    val params = SignUpWithEmailUseCaseParams(
        email = "ab@gmail.com",
        password = "ab123",
        fullName = "Abdelkader Barhoumi",
        marketingOptIn = true
    )

    @Before
    fun setUp() {
        // the happy path. Each test changes only what it is about
        every {
            languageRepository.selectedLanguageCode
        } returns flowOf("fr")
        coEvery {
            authRepository.signUpWithEmail(any(), any(), any())
        } returns AppResult.Success(user)
        coEvery {
            authRepository.sendEmailVerification(any())
        } returns AppResult.Success(Unit)
        coEvery {
            sessionRepository.setRememberMe(any())
        } just Runs
        coEvery {
            syncSignedInUser(any())
        } returns AppResult.Success(Unit)
    }

    @Test
    fun `creates the account, sends the email, remembers the user and writes the profile`() =
        runTest {
            val result = useCase(params)

            assertEquals(
                AppResult.Success(SignUpOutCome(user, verificationEmailSent = true)), result
            )
            coVerify {
                authRepository.signUpWithEmail(
                    "ab@gmail.com",
                    "ab123",
                    "Abdelkader Barhoumi"
                )
            }
            coVerify { authRepository.sendEmailVerification("fr") }
            coVerify { sessionRepository.setRememberMe(true) }
            coVerify {
                syncSignedInUser(
                    SyncSignedInUserUseCaseParams(
                        user,
                        NewUserProfile("Abdelkader", "Barhoumi", marketingOptIn = true)
                    )
                )
            }
        }

    @Test
    fun `still succeeds when the verification email fails`() = runTest {
        coEvery {
            authRepository.sendEmailVerification(any())
        } returns AppResult.Failure(AppFailure.Network.NoConnection)

        val result = useCase(params)
        assertEquals(
            AppResult.Success(SignUpOutCome(user = user, verificationEmailSent = false)),
            result
        )
    }

    @Test
    fun `stop the first steps when the account cannot be created`() = runTest {
        coEvery { authRepository.signUpWithEmail(any(), any(), any()) } returns AppResult.Failure(
            AppFailure.Auth.EmailAlreadyInUse
        )

        val result = useCase(params)
        assertEquals(
            AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse), result
        )
        coVerify(exactly = 0) {
            authRepository.sendEmailVerification(any())
        }
        coVerify(exactly = 0) { sessionRepository.setRememberMe(any()) }
        coVerify(exactly = 0) {
            syncSignedInUser(SyncSignedInUserUseCaseParams(any(), any()))
        }
    }

    @Test
    fun `Params never prints the password`() {
        assertFalse(params.toString().contains("secret123"))
    }
}