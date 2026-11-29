package com.example.dukkanapp.core.common.components.buttons

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * "Already have an account? **Log in**", "Didn't get it? **Resend link**" (Figma footers).
 * Prompt in `bodySmall` `text/secondary`, action in `bodyStrong` `brand` (or `text/tertiary` when disabled,
 * e.g. "Resend in 0:42"). The whole row is one 48 dp touch target, so TalkBack reads one button.
 */
@Composable
fun AppPromptLink(
    prompt: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes leadingIcon: Int? = null,
) {
    val c = AppTheme.colors
    val actionColor = if (enabled) c.brand else c.textTertiary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.touchTargetMin)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space4, Alignment.CenterHorizontally),
    ) {
        leadingIcon?.let {
            Icon(painterResource(it), contentDescription = null, tint = actionColor, modifier = Modifier.size(AppDimens.iconXs))
        }
        Text(text = prompt, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text(text = action, style = AppTheme.textStyles.bodyStrong, color = actionColor)
    }
}

@Preview(showBackground = true)
@Composable
private fun AppPromptLinkPreview() {
    AppTheme {
        AppPromptLink("Didn't get it?", "Resend link", {}, leadingIcon = AppIcons.RefreshCw)
    }
}
