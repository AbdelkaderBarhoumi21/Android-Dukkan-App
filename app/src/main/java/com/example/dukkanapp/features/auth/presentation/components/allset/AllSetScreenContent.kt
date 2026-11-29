package com.example.dukkanapp.features.auth.presentation.components.allset

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.display.AppBadge
import com.example.dukkanapp.core.common.components.display.AppBadgeVariant
import com.example.dukkanapp.core.common.components.display.AppGradientIconCircle
import com.example.dukkanapp.core.common.components.display.AppHeroRings
import com.example.dukkanapp.core.common.components.display.AppHeroRingsSize
import com.example.dukkanapp.core.common.components.display.AppIconTile
import com.example.dukkanapp.core.common.components.scaffold.AppScaffold
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.theme.appShadow
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.auth.presentation.components.common.AuthFormColumn

/** Figma 02.5 · All set: shown once, right after the email is verified. */
@Composable
fun AllSetScreenContent(
    firstName: String,
    onAddAddressClick: () -> Unit,
    onStartShoppingClick: () -> Unit,
) {
    AppScaffold(background = AppScreenBackground.AuroraTall) { padding ->
        AuthFormColumn(padding = padding, horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(AppDimens.space48))
            SuccessBadge()
            Spacer(Modifier.height(AppDimens.space32))
            Text(
                text = if (firstName.isBlank()) {
                    stringResource(R.string.all_set_title_no_name)
                } else {
                    stringResource(R.string.all_set_title, firstName)
                },
                style = MaterialTheme.typography.headlineLarge,
                color = AppTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(AppDimens.space8))
            Text(
                text = stringResource(R.string.all_set_body),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(AppDimens.space24))
            WelcomeGiftCard()

            Spacer(
                Modifier
                    .weight(1f)
                    .heightIn(min = AppDimens.space32),
            )

            AppButton(
                text = stringResource(R.string.action_add_address),
                onClick = onAddAddressClick,
                leadingIcon = painterResource(AppIcons.MapPin),
                modifier = Modifier.fillMaxWidth(),
            )
            AppButton(
                text = stringResource(R.string.action_start_shopping),
                onClick = onStartShoppingClick,
                variant = AppButtonVariant.Ghost,
                size = AppButtonSize.Small,
                modifier = Modifier.padding(top = AppDimens.space8),
            )
        }
    }
}

/** Compact rings + brand check + a few confetti pieces around them (decoration only). */
@Composable
private fun SuccessBadge() {
    val c = AppTheme.colors
    // Figma 02.5 confetti, in the order of the spots below.
    val confetti = listOf(c.confettiRose, c.confettiSky, c.success, c.gold, c.confettiBlue, c.deal)
    Box(contentAlignment = Alignment.Center) {
        AppHeroRings(size = AppHeroRingsSize.Compact) {
            AppGradientIconCircle(
                icon = AppIcons.Check,
                size = AppDimens.heroCoreCompact,
                iconSize = AppDimens.heroIconLg,
            )
        }
        Canvas(Modifier.matchParentSize()) { drawConfetti(confetti) }
    }
}

/**
 * Six pieces placed like Figma 02.5, as fractions of the 192 dp ring box so they scale with it.
 * Even indexes are 8 × 14 bars, odd ones 10 dp dots.
 */
private fun DrawScope.drawConfetti(colors: List<Color>) {
    val spots = listOf(
        Offset(0.15f, 1.12f), Offset(0.86f, -0.36f), Offset(1.12f, 0.87f),
        Offset(-0.10f, 0.73f), Offset(1.04f, -0.02f), Offset(0.02f, 0.01f),
    )
    val bar = Size(AppDimens.confettiBarWidth.toPx(), AppDimens.confettiBarHeight.toPx())
    val radius = AppDimens.confettiBarRadius.toPx()
    val dot = AppDimens.confettiDot.toPx() / 2
    spots.forEachIndexed { index, spot ->
        val topLeft = Offset(size.width * spot.x, size.height * spot.y)
        val color = colors[index % colors.size]
        if (index % 2 == 0) {
            drawRoundRect(color = color, topLeft = topLeft, size = bar, cornerRadius = CornerRadius(radius))
        } else {
            drawCircle(color = color, radius = dot, center = topLeft + Offset(dot, dot))
        }
    }
}

/** Figma "Gift": deal-gradient tile, "3 free deliveries", WELCOME15 line, "Unlocked" badge. */
@Composable
private fun WelcomeGiftCard() {
    val c = AppTheme.colors
    val shape = RoundedCornerShape(AppDimens.radiusCard)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appShadow(AppTheme.shadows.card, shape)
            .background(c.card, shape)
            .padding(AppDimens.listRowPaddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.space12),
    ) {
        AppIconTile(
            icon = AppIcons.Gift,
            size = AppDimens.liveOrderTile,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = AppTheme.gradients.deal,
            iconColor = c.onBrand,
        )
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.all_set_gift_title), style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(stringResource(R.string.all_set_gift_subtitle), style = AppTheme.textStyles.supporting, color = c.textSecondary)
        }
        AppBadge(
            text = stringResource(R.string.all_set_unlocked),
            variant = AppBadgeVariant.Applied,
            leadingIcon = painterResource(AppIcons.Check),
        )
    }
}

@AppPreviews
@Composable
private fun AllSetPreview() {
    AppTheme { AllSetScreenContent(firstName = "Amira", onAddAddressClick = {}, onStartShoppingClick = {}) }
}
