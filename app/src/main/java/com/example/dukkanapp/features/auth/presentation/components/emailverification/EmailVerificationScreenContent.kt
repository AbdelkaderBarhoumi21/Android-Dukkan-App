package com.example.dukkanapp.features.auth.presentation.components.emailverification

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.display.AppStepIndicator
import com.example.dukkanapp.core.common.components.feedback.AppNoticeCard
import com.example.dukkanapp.core.common.components.feedback.AppInlineAlert
import com.example.dukkanapp.core.common.components.feedback.AppInlineAlertType
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.ResendPrompt
import com.example.dukkanapp.features.auth.presentation.components.signup.SIGN_UP_TOTAL_STEPS
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationIntent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationUiState

/** Sign-up step 2 of 2. */
private const val VERIFY_STEP = 2

/** Figma 02.6 · Verify your email, and 02.7 · Not verified yet ([EmailVerificationUiState.isNotVerified]). */
@Composable
fun EmailVerificationScreenContent(
    state: EmailVerificationUiState,
    onIntent: (EmailVerificationIntent) -> Unit,
    toastState: AppToastState,
) {
    AppScaffold(
        background = AppScreenBackground.AuroraShort,
        onNavigationBack = { onIntent(EmailVerificationIntent.BackClicked) },
        topBarActions = { AppStepIndicator(step = VERIFY_STEP, totalSteps = SIGN_UP_TOTAL_STEPS) },
        toastState = toastState,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space20))
            AuthHeader(
                title = stringResource(R.string.verify_title),
                subtitle = stringResource(R.string.verify_subtitle),
                logo = AuthHeaderLogo.Tile(icon = AppIcons.MailCheck),
            )
            Spacer(Modifier.height(AppDimens.space24))
            SentToCard(
                email = state.email,
                onChangeClick = { onIntent(EmailVerificationIntent.ChangeEmailClicked) },
                enabled = !state.isSigningOut,
            )
            Spacer(Modifier.height(AppDimens.space20))

            AnimatedContent(targetState = state.isNotVerified, label = "verifyHelp") { isNotVerified ->
                if (isNotVerified) {
                    NotVerifiedHelp(onDismiss = { onIntent(EmailVerificationIntent.NotVerifiedDismissed) })
                } else {
                    VerifySteps()
                }
            }

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24),
            )

            AppButton(
                text = stringResource(R.string.action_open_email_app),
                onClick = { onIntent(EmailVerificationIntent.OpenEmailAppClicked) },
                leadingIcon = painterResource(AppIcons.MailOpen),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space12))
            AppButton(
                text = stringResource(R.string.verify_i_have_verified),
                onClick = { onIntent(EmailVerificationIntent.CheckClicked) },
                variant = AppButtonVariant.Outline,
                leadingIcon = painterResource(AppIcons.CircleCheck),
                isLoading = state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space8))
            ResendPrompt(
                cooldownSeconds = state.resendCooldownSeconds,
                onResend = { onIntent(EmailVerificationIntent.ResendClicked) },
                enabled = !state.isResending,
            )
        }
    }
}

/**
 * 02.7: the Error inline alert (Figma 4.4) sits where the steps were. It explains the state of the
 * screen, so it stays, has no timer and closes with ×. Then the "Can't find it?" tips.
 */
@Composable
private fun NotVerifiedHelp(onDismiss: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.space16)) {
        AppInlineAlert(
            title = stringResource(R.string.verify_not_verified_title),
            body = stringResource(R.string.verify_not_verified_body),
            type = AppInlineAlertType.Error,
            onClose = onDismiss,
        )
        AppNoticeCard(
            title = stringResource(R.string.verify_help_title),
            icon = AppIcons.Info,
            lines = listOf(
                stringResource(R.string.verify_help_spam),
                stringResource(R.string.verify_help_expiry),
            ),
        )
    }
}

@AppPreviews
@Composable
private fun EmailVerificationPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(email = "amira.bensalah@gmail.com", resendCooldownSeconds = 60),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}

@AppPreviews
@Composable
private fun EmailNotVerifiedPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(email = "amira.bensalah@gmail.com", isNotVerified = true),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
