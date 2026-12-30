import app.cash.turbine.test
import com.example.dukkanapp.core.common.components.feedback.toToastMessage
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.ui.toUiText
import com.example.dukkanapp.core.error.validation.ValidationError
import com.example.dukkanapp.features.auth.domain.model.SignUpOutCome
import com.example.dukkanapp.features.auth.domain.usecases.SignUpWithEmailUseCase
import com.example.dukkanapp.features.auth.domain.usecases.SignUpWithEmailUseCaseParams
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpEffect
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpIntent
import com.example.dukkanapp.features.auth.presentation.logic.signup.SignUpViewModel
import com.example.dukkanapp.testutil.MainDispatcherRule
import com.example.dukkanapp.testutil.testAuthUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SignUpViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val signUpWithEmail = mockk<SignUpWithEmailUseCase>()
    private lateinit var viewModel: SignUpViewModel

    @Before
    fun setUp() {
        viewModel = SignUpViewModel(signUpWithEmail)
    }

    /** Types a valid form, with spaces around the name and email like a real user might. */
    private fun fillValidForm() {
        viewModel.onIntent(SignUpIntent.FullNameChanged("  Amira Ben Salah "))
        viewModel.onIntent(SignUpIntent.EmailChanged(" amira@example.com "))
        viewModel.onIntent(SignUpIntent.PasswordChanged("secret123"))
        viewModel.onIntent(SignUpIntent.AcceptTermsChanged(true))
    }

    @Test
    fun `an empty form shows field errors and does not call Firebase`() = runTest {
        viewModel.onIntent(SignUpIntent.SignUpClicked)

        val state = viewModel.state.value

        assertEquals(ValidationError.FullNameEmpty.toUiText(), state.fullNameError)
        assertEquals(ValidationError.EmailEmpty.toUiText(), state.emailError)
        assertEquals(ValidationError.PasswordEmpty.toUiText(), state.passwordError)
        assertEquals(ValidationError.TermsNotAccepted.toUiText(), state.termsError)
        coVerify(exactly = 0) {
            signUpWithEmail(any())
        }
    }

    @Test
    fun `trims the name and email but not the password`() = runTest {
        val params = slot<SignUpWithEmailUseCaseParams>()
        coEvery {
            signUpWithEmail(capture(params))
        } returns AppResult.Success(SignUpOutCome(testAuthUser(), verificationEmailSent = true))
        fillValidForm()
        viewModel.onIntent(SignUpIntent.SignUpClicked)
        assertEquals("Amira Ben Salah", params.captured.fullName)
        assertEquals("amira@example.com", params.captured.email)
        assertEquals("secret123", params.captured.password)
    }

    @Test
    fun `success open Verify email with the resend cooldown`() = runTest {
        coEvery {
            signUpWithEmail(any())
        } returns AppResult.Success(SignUpOutCome(testAuthUser(), verificationEmailSent = true))
        fillValidForm()
        viewModel.onIntent(SignUpIntent.SignUpClicked)
        viewModel.effect.test {
            assertEquals(
                SignUpEffect.NavigateToEmailVerification(
                    "amira@example.com",
                    emailJustSent = true
                ), awaitItem()
            )
        }
    }

    @Test
    fun `when the email failed, Verify email opens without the cooldown`() = runTest {
        coEvery { signUpWithEmail(any()) } returns
                AppResult.Success(SignUpOutCome(testAuthUser(), verificationEmailSent = false))
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        viewModel.effect.test {
            assertEquals(
                SignUpEffect.NavigateToEmailVerification(
                    "amira@example.com",
                    emailJustSent = false
                ), awaitItem()
            )
        }
    }

    @Test
    fun `a failure stops the spinner and shows a toast`() = runTest {
        coEvery { signUpWithEmail(any()) } returns AppResult.Failure(AppFailure.Auth.EmailAlreadyInUse)
        fillValidForm()

        viewModel.onIntent(SignUpIntent.SignUpClicked)

        assertFalse(viewModel.state.value.isLoading)
        viewModel.effect.test {
            assertEquals(
                SignUpEffect.ShowToast(AppFailure.Auth.EmailAlreadyInUse.toToastMessage()),
                awaitItem()
            )
        }
    }

    @Test
    fun `a double tap creates only one account`() = runTest {
        val pending = CompletableDeferred<AppResult<SignUpOutCome>>()
        coEvery {
            signUpWithEmail(any())
        } coAnswers {
            pending.await()
        }
        fillValidForm()
        viewModel.onIntent(SignUpIntent.SignUpClicked)
        viewModel.onIntent(SignUpIntent.SignUpClicked)
        coVerify(exactly = 1) { signUpWithEmail(any()) }
        pending.complete(
            AppResult.Success(
                SignUpOutCome(
                    testAuthUser(),
                    verificationEmailSent = true
                )
            )
        )

    }
}