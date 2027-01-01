package com.example.dukkanapp.features.auth.presentation.logic.emailverification

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.feedback.AppToastMessage
import com.example.dukkanapp.core.common.components.feedback.AppToastType
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.common.text.AppUiText
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.usecase.NoParams
import com.example.dukkanapp.features.auth.domain.usecases.CheckEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecases.GetCurrentUserUseCase
import com.example.dukkanapp.features.auth.domain.usecases.SendEmailVerificationUseCase
import com.example.dukkanapp.features.auth.domain.usecases.SignOutUseCase

import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmailVerificationViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val getCurrentUser = mockk<GetCurrentUserUseCase>()
    private val checkEmailVerification = mockk<CheckEmailVerificationUseCase>()
    private val sendEmailVerification = mockk<SendEmailVerificationUseCase>()
    private val signOut = mockk<SignOutUseCase>()

    private val verifiedUser = testAuthUser(isEmailVerified = true)
    private val unverifiedUser = testAuthUser(isEmailVerified = false)

    @Before
    fun setUp() {
        every { getCurrentUser() } returns unverifiedUser
        coEvery { signOut() } just Runs
    }

    /** Builds the ViewModel like navigation would, with the route's two arguments. */
    private fun createViewModel(emailJustSent: Boolean = false) = EmailVerificationViewModel(
        savedStateHandle = SavedStateHandle(
            mapOf("email" to "route@example.com", "emailJustSent" to emailJustSent),
        ),
        getCurrentUser = getCurrentUser,
        checkEmailVerification = checkEmailVerification,
        sendEmailVerification = sendEmailVerification,
        signOut = signOut,
    )

    // ── Start ────────────────────────────────────────────────────────────────

    @Test
    fun `shows the email of the signed-in user`() = runTest {
        assertEquals("amira@example.com", createViewModel().state.value.email)
    }

    @Test
    fun `falls back to the route email when there is no user`() = runTest {
        every { getCurrentUser() } returns null

        assertEquals("route@example.com", createViewModel().state.value.email)
    }

    @Test
    fun `a fresh sign-up starts the 60 second resend cooldown`() = runTest {
        val viewModel = createViewModel(emailJustSent = true)

        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
        assertFalse(viewModel.state.value.canResend)
    }

    @Test
    fun `the cooldown reaches zero after 60 seconds`() = runTest {
        val viewModel = createViewModel(emailJustSent = true)

        advanceUntilIdle() // runs the 60 virtual seconds instantly

        assertEquals(0, viewModel.state.value.resendCooldownSeconds)
        assertTrue(viewModel.state.value.canResend)
    }

    // ── Checking ─────────────────────────────────────────────────────────────

    @Test
    fun `coming back verified after sign-up opens All set`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(verifiedUser)
        val viewModel = createViewModel(emailJustSent = true)

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToAllSet("Amira"), awaitItem())
        }
    }

    @Test
    fun `coming back verified from login opens Home`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(verifiedUser)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToHome, awaitItem())
        }
    }

    @Test
    fun `coming back not verified stays quiet`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(unverifiedUser)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)

        assertFalse(viewModel.state.value.isNotVerified)
        viewModel.effect.test { expectNoEvents() }
    }

    @Test
    fun `tapping check while not verified shows the red box`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Success(unverifiedUser)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        assertTrue(viewModel.state.value.isNotVerified)
        assertFalse(viewModel.state.value.isChecking)
    }

    @Test
    fun `tapping check offline shows a toast`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Network.NoConnection)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Network.NoConnection.toToastMessage()),
                awaitItem(),
            )
        }
    }

    @Test
    fun `a deleted or disabled account is signed out`() = runTest {
        coEvery { checkEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Auth.SessionExpired)
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.CheckClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Auth.SessionExpired.toToastMessage()),
                awaitItem(),
            )
            assertEquals(EmailVerificationEffect.NavigateToAuthOptions, awaitItem())
        }
        coVerify(exactly = 1) { signOut() }
    }

    // ── Resend and leave ─────────────────────────────────────────────────────

    @Test
    fun `resend shows a success toast and starts the cooldown`() = runTest {
        coEvery { sendEmailVerification(NoParams) } returns AppResult.Success(Unit)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ResendClicked)

        viewModel.effect.test {
            val expected = AppToastMessage(
                AppUiText.Res(R.string.email_verification_resent_success),
                AppToastType.Success,
            )
            assertEquals(EmailVerificationEffect.ShowToast(expected), awaitItem())
        }
        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
    }

    @Test
    fun `a rate-limited resend still starts the cooldown`() = runTest {
        coEvery { sendEmailVerification(NoParams) } returns AppResult.Failure(AppFailure.Network.RateLimited)
        val viewModel = createViewModel(emailJustSent = false)

        viewModel.onIntent(EmailVerificationIntent.ResendClicked)

        viewModel.effect.test {
            assertEquals(
                EmailVerificationEffect.ShowToast(AppFailure.Network.RateLimited.toToastMessage()),
                awaitItem(),
            )
        }
        assertEquals(60, viewModel.state.value.resendCooldownSeconds)
    }

    @Test
    fun `Change signs out and opens Sign up`() = runTest {
        val viewModel = createViewModel()

        viewModel.onIntent(EmailVerificationIntent.ChangeEmailClicked)

        viewModel.effect.test {
            assertEquals(EmailVerificationEffect.NavigateToSignUp, awaitItem())
        }
        coVerify(exactly = 1) { signOut() }
    }
}