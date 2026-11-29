package com.example.dukkanapp.core.common.components.display

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons

/**
 * The soft white rings behind a hero icon (Figma 01.1 splash, 01.3–01.5 onboarding, 02.5 all set).
 *
 * [Large]: 264 (28 %) → 200 (45 %) → 140 solid white with a float shadow.
 * [Compact]: 192 (40 %) → 140 (65 %), no shadow (the all-set success badge).
 */
enum class AppHeroRingsSize { Large, Compact }

@Composable
fun AppHeroRings(
    modifier: Modifier = Modifier,
    size: AppHeroRingsSize = AppHeroRingsSize.Large,
    center: @Composable BoxScope.() -> Unit,
) {
    val card = AppTheme.colors.card
    val outer = if (size == AppHeroRingsSize.Large) AppDimens.heroRingOuter else AppDimens.heroRingCompact

    Box(modifier = modifier.size(outer), contentAlignment = Alignment.Center) {
        when (size) {
            AppHeroRingsSize.Large -> {
                Ring(outer, card.copy(alpha = 0.28f))
                Ring(AppDimens.heroRingMiddle, card.copy(alpha = 0.45f))
                Box(
                    Modifier
                        .size(AppDimens.heroRingInner)
                        .appShadow(AppTheme.shadows.float, CircleShape)
                        .background(card, CircleShape),
                )
            }

            AppHeroRingsSize.Compact -> {
                Ring(outer, card.copy(alpha = 0.40f))
                Ring(AppDimens.heroRingInner, card.copy(alpha = 0.65f))
            }
        }
        center()
    }
}

@Composable
private fun Ring(size: Dp, color: Color) {
    Box(
        Modifier
            .size(size)
            .background(color, CircleShape),
    )
}

/** Brand gradient circle with a white icon: the centre of the onboarding and all-set heroes. */
@Composable
fun AppGradientIconCircle(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = AppDimens.heroCore,
    iconSize: Dp = AppDimens.heroIcon,
) {
    Box(
        modifier = modifier
            .size(size)
            .appShadow(AppTheme.shadows.button, CircleShape)
            .background(AppTheme.gradients.brand, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = AppTheme.colors.onBrand,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AppHeroRingsPreview() {
    AppTheme {
        AppHeroRings { AppGradientIconCircle(icon = AppIcons.ShoppingBag) }
    }
}
