package com.example.dukkanapp.features.auth.presentation.components.emailverification

import AppMessageBanner
import AppMessageKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.display.AppProgressBar
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.common.text.asString
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AppAuthHeader
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn
import com.example.dukkanapp.features.auth.presentation.components.common.AuthHeaderLogo
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationIntent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationUiState

private const val SIGN_UP_STEP = 2
private const val SIGN_UP_TOTAL_STEPS = 2

@Composable
fun EmailVerificationScreenContent(
    state: EmailVerificationUiState,
    onIntent: (EmailVerificationIntent) -> Unit,
) {
    AppScaffold(
        background = AppScreenBackground.AuroraCompact,
        onNavigationBack = { onIntent(EmailVerificationIntent.BackClicked) },
        topBarActions = {
            AppProgressBar(progress = 1f, modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.signup_step, SIGN_UP_STEP, SIGN_UP_TOTAL_STEPS),
                style = MaterialTheme.typography.labelMedium,
                color = AppTheme.colors.textSecondary,
            )
        },
    ) { padding ->
        AuthFormColumn(padding = padding) {
            Spacer(Modifier.height(AppDimens.space16))
            AppAuthHeader(
                title = stringResource(R.string.verify_title),
                subtitle = stringResource(R.string.verify_subtitle),
                logo = AuthHeaderLogo.Tile(AppIcons.Mail),
            )
            Spacer(Modifier.height(AppDimens.space24))

            SentToCard(
                email = state.email,
                onChange = { onIntent(EmailVerificationIntent.ChangeEmailClicked) })
            Spacer(Modifier.height(AppDimens.space20))

            if (state.isNotVerified) {
                NotVerifiedCard()
                Spacer(Modifier.height(AppDimens.space20))
                HelpCard()
            } else {
                StepsCard()
            }

            // Success / network errors from the guide's ViewModel ("A new email is on its way").
            state.message?.let { message ->
                Spacer(Modifier.height(AppDimens.space16))
                AppMessageBanner(
                    message = message.text.asString(),
                    kind = if (message.isError) AppMessageKind.Error else AppMessageKind.Success,
                )
            }

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space24)
            )

            AppButton(
                text = stringResource(R.string.action_open_email_app),
                onClick = { onIntent(EmailVerificationIntent.OpenEmailAppClicked) },
                leadingIcon = painterResource(AppIcons.Mail),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space12))
            AppButton(
                text = stringResource(R.string.verify_i_have_verified),
                onClick = { onIntent(EmailVerificationIntent.CheckClicked) },
                variant = AppButtonVariant.Outline,
                isLoading = state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(AppDimens.space16))
            ResendRow(
                secondsLeft = state.resendCooldownSeconds,
                enabled = state.canResend,
                onResend = { onIntent(EmailVerificationIntent.ResendClicked) },
            )
        }
    }
}

/** "Sent to amira@… · Change" on a field-colored card. */
@Composable
private fun SentToCard(email: String, onChange: () -> Unit) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.field, RoundedCornerShape(AppDimens.radiusMd))
            .padding(horizontal = AppDimens.space12, vertical = AppDimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(AppDimens.infoTile)
                .background(colors.card, RoundedCornerShape(AppDimens.radiusSm)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(AppIcons.Mail),
                null,
                tint = colors.brand,
                modifier = Modifier.size(AppDimens.iconSm)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = AppDimens.space12)
        ) {
            Text(
                stringResource(R.string.verify_sent_to),
                style = AppTheme.textStyles.caption,
                color = colors.textSecondary
            )
            Text(
                email,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
        AppButton(
            text = stringResource(R.string.action_change),
            onClick = onChange,
            variant = AppButtonVariant.Ghost,
            size = AppButtonSize.Small,
        )
    }
}

/** A white card with the card shadow (dark mode adds the night-700 outline by itself). */
@Composable
private fun AuthInfoCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(AppDimens.radiusCard)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appShadow(AppTheme.shadows.card, shape)
            .clip(shape)
            .background(AppTheme.colors.card)
            .padding(AppDimens.space16),
        verticalArrangement = Arrangement.spacedBy(AppDimens.space16),
    ) { content() }
}

/** Figma 02.6: the three numbered steps. */
@Composable
private fun StepsCard() {
    AuthInfoCard {
        StepRow(
            1,
            stringResource(R.string.verify_step1_title),
            stringResource(R.string.verify_step1_body)
        )
        StepRow(
            2,
            stringResource(R.string.verify_step2_title),
            stringResource(R.string.verify_step2_body)
        )
        StepRow(
            3,
            stringResource(R.string.verify_step3_title),
            stringResource(R.string.verify_step3_body)
        )
    }
}

@Composable
private fun StepRow(number: Int, title: String, body: String) {
    val colors = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(AppDimens.stepNumber)
                .background(colors.brandSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.brandSoftText,
            )
        }
        Column(modifier = Modifier.padding(start = AppDimens.space12)) {
            Text(title, style = AppTheme.textStyles.bodyStrong, color = colors.textPrimary)
            Text(
                body,
                style = AppTheme.textStyles.helper.copy(fontWeight = FontWeight.Medium),
                color = colors.textSecondary
            )
        }
    }
}

/** Figma 02.7: "Your email isn't verified yet". */
@Composable
private fun NotVerifiedCard() {
    val colors = AppTheme.colors
    AuthInfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(AppDimens.stepNumber)
                    .background(colors.errorSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(AppIcons.CircleAlert),
                    null,
                    tint = colors.error,
                    modifier = Modifier.size(AppDimens.iconSm)
                )
            }
            Column(modifier = Modifier.padding(start = AppDimens.space12)) {
                Text(
                    stringResource(R.string.verify_not_verified_title),
                    style = AppTheme.textStyles.bodyStrong,
                    color = colors.textPrimary,
                )
                Text(
                    stringResource(R.string.verify_not_verified_body),
                    style = AppTheme.textStyles.helper.copy(fontWeight = FontWeight.Medium),
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/** Figma 02.7: "Can't find it?" tips. */
@Composable
private fun HelpCard() {
    val colors = AppTheme.colors
    AuthInfoCard {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.space4)) {
            Text(
                stringResource(R.string.verify_help_title),
                style = AppTheme.textStyles.bodyStrong,
                color = colors.textPrimary,
            )
            Text(
                stringResource(R.string.verify_help_spam),
                style = AppTheme.textStyles.supporting,
                color = colors.textSecondary
            )
            Text(
                stringResource(R.string.verify_help_expiry),
                style = AppTheme.textStyles.supporting,
                color = colors.textSecondary
            )
        }
    }
}

/** "Didn't get it? Resend in 0:42" → "Didn't get it? Resend link". */
@Composable
private fun ResendRow(secondsLeft: Int, enabled: Boolean, onResend: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.resend_prompt),
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colors.textSecondary,
        )
        // Disabled Ghost = textTertiary label, exactly Figma's grey "Resend in 0:60".
        AppButton(
            text = if (secondsLeft > 0) {
                stringResource(R.string.resend_in, "0:%02d".format(secondsLeft))
            } else {
                stringResource(R.string.verify_resend_link)
            },
            onClick = onResend,
            variant = AppButtonVariant.Ghost,
            size = AppButtonSize.Small,
            enabled = enabled,
        )
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun VerifyEmailPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(
                email = "amira.bensalah@gmail.com",
                resendCooldownSeconds = 60
            ),
            onIntent = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun NotVerifiedPreview() {
    AppTheme {
        EmailVerificationScreenContent(
            state = EmailVerificationUiState(
                email = "amira.bensalah@gmail.com",
                isNotVerified = true
            ),
            onIntent = {},
        )
    }
}