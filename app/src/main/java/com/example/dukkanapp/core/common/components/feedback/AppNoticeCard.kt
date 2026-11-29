package com.example.dukkanapp.core.common.components.feedback

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * Inline card that explains the state of the screen (it stays; a toast goes away):
 * - [Success]: `status/success-soft`, `radius/lg`, everything in `status/success-text`
 *   (Figma 02.4 "Check your inbox").
 * - [Neutral]: white card with `Elevation/Card`, `radius/card`, icon in `brand`
 *   (Figma 02.7 "Can't find it?").
 *
 * Errors are never shown here: they go to a toast (doc 12.11).
 */
enum class AppNoticeTone { Success, Neutral }

@Composable
fun AppNoticeCard(
    title: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    tone: AppNoticeTone = AppNoticeTone.Neutral,
    lines: List<String> = emptyList(),
) {
    val c = AppTheme.colors
    val isSuccess = tone == AppNoticeTone.Success
    val shape: Shape = RoundedCornerShape(if (isSuccess) AppDimens.radiusLg else AppDimens.radiusCard)
    val titleColor: Color = if (isSuccess) c.successText else c.textPrimary
    val bodyColor: Color = if (isSuccess) c.successText else c.textSecondary
    val iconColor: Color = if (isSuccess) c.success else c.brand

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isSuccess) Modifier else Modifier.appShadow(AppTheme.shadows.card, shape))
            .background(if (isSuccess) c.successSoft else c.card, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(AppDimens.space16),
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .padding(top = AppDimens.space2)
                .size(AppDimens.iconSm),
        )
        Column(verticalArrangement = Arrangement.spacedBy(AppDimens.space2)) {
            Text(title, style = AppTheme.textStyles.bodyStrong, color = titleColor)
            lines.forEach { line ->
                Text(line, style = AppTheme.textStyles.supporting, color = bodyColor)
            }
        }
    }
}

@Preview
@Composable
private fun AppNoticeCardPreview() {
    AppTheme {
        Column(Modifier.padding(AppDimens.space16), verticalArrangement = Arrangement.spacedBy(AppDimens.space12)) {
            AppNoticeCard(
                title = "Check your inbox",
                icon = AppIcons.Mail,
                tone = AppNoticeTone.Success,
                lines = listOf("Link sent to amira@gmail.com", "It expires in 1 hour."),
            )
            AppNoticeCard(
                title = "Can't find it?",
                icon = AppIcons.Info,
                lines = listOf("Check Spam or Promotions.", "Links expire after 24 hours."),
            )
        }
    }
}
