package com.example.dukkanapp.core.common.components.feedback

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.R
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * Figma 4.4 `Inline alert`: a message that belongs to the screen, stays in place, has no timer
 * and closes with ×. Use it when the message explains the current state (02.7 "Your email isn't
 * verified yet"); use a toast for things that just happened.
 */
enum class AppInlineAlertType { Error, Warning, Success, Info }

@Composable
fun AppInlineAlert(
    title: String,
    type: AppInlineAlertType,
    modifier: Modifier = Modifier,
    body: String? = null,
    onClose: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    val style = inlineAlertStyle(type)
    val shape = RoundedCornerShape(AppDimens.radiusMd)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(style.fill, shape)
            // Figma: only Error has a border (`status/error-border`).
            .then(if (style.border != null) Modifier.border(AppDimens.strokeHairline, style.border, shape) else Modifier)
            .semantics {
                liveRegion = if (type == AppInlineAlertType.Error) LiveRegionMode.Assertive else LiveRegionMode.Polite
            }
            .padding(start = AppDimens.listRowPaddingH, top = AppDimens.listRowPaddingH, end = AppDimens.space12, bottom = AppDimens.listRowPaddingH),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(AppDimens.icon), contentAlignment = Alignment.Center) {
            Icon(painterResource(style.icon), contentDescription = null, tint = style.iconColor, modifier = Modifier.size(AppDimens.iconMd))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppDimens.space2)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary) }
        }
        if (onClose != null) {
            Box(
                modifier = Modifier
                    .size(AppDimens.icon)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(AppIcons.X),
                    contentDescription = stringResource(R.string.cd_dismiss),
                    tint = c.textTertiary,
                    modifier = Modifier.size(AppDimens.iconSm),
                )
            }
        }
    }
}

private class InlineAlertStyle(val fill: Color, val border: Color?, @param:DrawableRes val icon: Int, val iconColor: Color)

@Composable
private fun inlineAlertStyle(type: AppInlineAlertType): InlineAlertStyle {
    val c = AppTheme.colors
    return when (type) {
        AppInlineAlertType.Error -> InlineAlertStyle(c.errorSoft, c.errorBorder, AppIcons.CircleAlert, c.error)
        AppInlineAlertType.Warning -> InlineAlertStyle(c.warningSoft, null, AppIcons.CircleAlert, c.warning)
        AppInlineAlertType.Success -> InlineAlertStyle(c.successSoft, null, AppIcons.CircleCheck, c.success)
        AppInlineAlertType.Info -> InlineAlertStyle(c.brandSoft, null, AppIcons.Info, c.brand)
    }
}

@Preview(showBackground = true)
@Composable
private fun AppInlineAlertPreview() {
    AppTheme {
        Column(Modifier.padding(AppDimens.space16), verticalArrangement = Arrangement.spacedBy(AppDimens.space12)) {
            AppInlineAlertType.entries.forEach { type ->
                AppInlineAlert(
                    title = "Your email isn't verified yet",
                    body = "Open the link we sent, then tap I've verified.",
                    type = type,
                    onClose = {},
                )
            }
        }
    }
}
