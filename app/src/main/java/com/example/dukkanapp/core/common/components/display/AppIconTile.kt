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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme

/** A decorative tile holding one icon. The text next to it should carry the meaning. */
@Composable
fun AppIconTile(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.infoTile,                  // 36 dp
    iconSize: Dp = AppDimens.iconMd,                // 18 dp
    radius: Dp = AppDimens.radiusFull,              // circle
    containerColor: Color = AppTheme.colors.card,
    iconColor: Color = AppTheme.colors.brand,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(containerColor, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(iconSize)
        )
    }
}