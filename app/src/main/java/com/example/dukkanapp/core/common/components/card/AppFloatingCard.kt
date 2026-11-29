package com.example.dukkanapp.core.common.components.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow

/**
 * Small white card that floats over a hero (Figma 01.3–01.5 `Card/…` layers):
 * `surface/card`, `radius/lg`, `Elevation/Float · sheet`. Content is a row: leading visual + text.
 */
@Composable
fun AppFloatingCard(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AppDimens.radiusLg)
    Row(
        modifier = modifier
            .appShadow(AppTheme.shadows.float, shape)
            .background(AppTheme.colors.card, shape)
            .padding(horizontal = AppDimens.space12, vertical = AppDimens.space8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space8),
        content = content,
    )
}

@Preview
@Composable
private fun AppFloatingCardPreview() {
    AppTheme {
        AppFloatingCard(Modifier.padding(AppDimens.space16)) {
            Text("Live tracking", style = AppTheme.textStyles.bodyStrong, color = AppTheme.colors.textPrimary)
        }
    }
}
