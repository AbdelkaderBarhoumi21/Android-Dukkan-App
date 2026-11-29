package com.example.dukkanapp.features.auth.presentation.components.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppPromptLink
import com.example.dukkanapp.core.utils.constants.AppIcons
import java.util.Locale

/**
 * "Didn't get it? Resend in 0:42" (clock, disabled) → "Didn't get it? Resend link" (refresh, enabled).
 * Figma 02.4 and 02.6 / 02.7. The countdown always uses Latin digits, like prices.
 */
@Composable
fun ResendPrompt(
    cooldownSeconds: Int,
    onResend: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isCountingDown = cooldownSeconds > 0
    AppPromptLink(
        prompt = stringResource(R.string.resend_prompt),
        action = if (isCountingDown) {
            stringResource(R.string.resend_in, String.format(Locale.ROOT, "0:%02d", cooldownSeconds))
        } else {
            stringResource(R.string.verify_resend_link)
        },
        onClick = onResend,
        enabled = enabled && !isCountingDown,
        leadingIcon = if (isCountingDown) AppIcons.Clock else AppIcons.RefreshCw,
        modifier = modifier,
    )
}
