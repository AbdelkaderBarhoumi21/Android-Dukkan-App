package com.example.dukkanapp.core.common.components.display

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * A decorative tile holding one icon. The text next to it carries the meaning.
 * Pass [container] as a gradient for the brand tiles (auth headers, gift tile) or a solid colour.
 */
@Composable
fun AppIconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.infoTile,
    iconSize: Dp = AppDimens.iconMd,
    radius: Dp = AppDimens.radiusFull,
    container: Brush = SolidColor(AppTheme.colors.card),
    iconColor: Color = AppTheme.colors.brand,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(container, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Preview
@Composable
private fun AppIconTilePreview() {
    AppTheme {
        AppIconTile(
            icon = AppIcons.UserPlus,
            size = AppDimens.logoMark,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = AppTheme.gradients.brand,
            iconColor = AppTheme.colors.onBrand,
        )
    }
}
