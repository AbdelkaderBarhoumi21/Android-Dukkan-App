package com.example.dukkanapp.features.auth.presentation.components.forgotpassword

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.feedback.AppNoticeCard
import com.example.dukkanapp.core.common.components.feedback.AppNoticeTone
import com.example.dukkanapp.core.common.components.feedback.AppToastPlacement
import com.example.dukkanapp.core.common.components.feedback.AppToastState
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.textfield.AppFieldStatus
import com.example.dukkanapp.core.common.components.textfield.AppTextField
import com.example.dukkanapp.core.common.text.asString
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.components.common.ResendPrompt
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordIntent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordUiState

/**
 * Figma 02.4 · Forgot password. The success toast sits at the bottom, so it doesn't cover the
 * "Check your inbox" card it confirms.
 */
@Composable
fun ForgotPasswordScreenContent(
    state: ForgotPasswordUiState,
    onIntent: (ForgotPasswordIntent) -> Unit,
    toastState: AppToastState,
) {
    val focusManager = LocalFocusManager.current
    AppScaffold(
        onNavigationBack = { onIntent(ForgotPasswordIntent.BackClicked) },
        toastState = toastState,
        toastPlacement = AppToastPlacement.Bottom,
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space20))
            AuthHeader(
                title = stringResource(R.string.forgot_title),
                subtitle = stringResource(R.string.forgot_subtitle),
                logo = AuthHeaderLogo.Tile(icon = AppIcons.Lock),
            )
            Spacer(Modifier.height(AppDimens.space24))
            AppTextField(
                value = state.email,
                onValueChange = { onIntent(ForgotPasswordIntent.EmailChanged(it)) },
                label = stringResource(R.string.label_email),
                placeholder = stringResource(R.string.auth_email_placeholder),
                leadingIcon = painterResource(AppIcons.Mail),
                helperText = state.emailError?.asString(),
                status = if (state.emailError != null) AppFieldStatus.Error else AppFieldStatus.Default,
                enabled = !state.isSending,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    focusManager.clearFocus()
                    onIntent(ForgotPasswordIntent.SendLinkClicked)
                }),
            )
            AnimatedVisibility(visible = state.isLinkSent) {
                AppNoticeCard(
                    title = stringResource(R.string.forgot_sent_title),
                    icon = AppIcons.Mail,
                    tone = AppNoticeTone.Success,
                    lines = listOf(
                        stringResource(R.string.forgot_sent_body, state.email.trim()),
                        stringResource(R.string.forgot_sent_expiry),
                    ),
                    modifier = Modifier.padding(top = AppDimens.space24),
                )
            }
            Spacer(Modifier.height(AppDimens.space24))
            if (state.isLinkSent) {
                SentActions(state = state, onIntent = onIntent)
            } else {
                AppButton(
                    text = stringResource(R.string.forgot_send_link),
                    onClick = {
                        focusManager.clearFocus()
                        onIntent(ForgotPasswordIntent.SendLinkClicked)
                    },
                    trailingIcon = painterResource(AppIcons.ArrowRight),
                    isLoading = state.isSending,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** After sending: "Open email app" and the resend countdown. */
@Composable
private fun SentActions(state: ForgotPasswordUiState, onIntent: (ForgotPasswordIntent) -> Unit) {
    Column {
        AppButton(
            text = stringResource(R.string.action_open_email_app),
            onClick = { onIntent(ForgotPasswordIntent.OpenEmailAppClicked) },
            leadingIcon = painterResource(AppIcons.Mail),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(AppDimens.space8))
        ResendPrompt(
            cooldownSeconds = state.resendCooldownSeconds,
            onResend = { onIntent(ForgotPasswordIntent.ResendClicked) },
            enabled = !state.isSending,
        )
    }
}

@AppPreviews
@Composable
private fun ForgotPasswordSentPreview() {
    AppTheme {
        ForgotPasswordScreenContent(
            state = ForgotPasswordUiState(email = "amira.bensalah@gmail.com", isLinkSent = true, resendCooldownSeconds = 42),
            onIntent = {},
            toastState = rememberAppToastState(),
        )
    }
}
