package com.example.dukkanapp.features.onboarding.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.card.AppFloatingCard
import com.example.dukkanapp.core.common.components.display.AppAvatar
import com.example.dukkanapp.core.common.components.display.AppAvatarSize
import com.example.dukkanapp.core.common.components.display.AppBadge
import com.example.dukkanapp.core.common.components.display.AppBadgeVariant
import com.example.dukkanapp.core.common.components.display.AppGradientIconCircle
import com.example.dukkanapp.core.common.components.display.AppHeroRings
import com.example.dukkanapp.core.common.components.display.AppIconTile
import com.example.dukkanapp.core.common.components.display.AppPriceSize
import com.example.dukkanapp.core.common.components.display.AppPriceText
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.onboarding.presentation.model.OnboardingHero

/**
 * The swiping part of a slide: rings with the brand icon in the centre, and three floating cards
 * around them (top-start, end, bottom-start). Pure illustration: hidden from TalkBack, the title
 * and body in the bottom card say the same thing in words.
 */
@Composable
internal fun OnboardingHeroFor(hero: OnboardingHero, @DrawableRes icon: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AppHeroRings { AppGradientIconCircle(icon = icon) }
            when (hero) {
                OnboardingHero.Shop -> ShopCards()
                OnboardingHero.Delivery -> DeliveryCards()
                OnboardingHero.Pay -> PayCards()
            }
        }
    }
}

// The three card slots, measured around the 264 dp rings in Figma 01.3–01.5.
// `offset` follows the layout direction, so in Arabic the cards mirror with the rest of the screen.
private fun BoxScope.topSlot(): Modifier =
    Modifier.align(Alignment.TopStart).offset(x = -AppDimens.space32, y = -AppDimens.space32)

private fun BoxScope.endSlot(): Modifier =
    Modifier.align(Alignment.CenterEnd).offset(x = AppDimens.space48, y = AppDimens.space16)

private fun BoxScope.bottomSlot(): Modifier =
    Modifier.align(Alignment.BottomStart).offset(x = -AppDimens.space32, y = AppDimens.space24)

@Composable
private fun BoxScope.ShopCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        AppIconTile(
            icon = AppIcons.Headphones,
            size = AppDimens.optionTile,
            iconSize = AppDimens.icon,
            radius = AppDimens.radiusMd,
            container = SolidColor(c.field),
            iconColor = c.textPrimary,
        )
        Column {
            Text(stringResource(R.string.onboarding_card_product), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.space4)) {
                AppPriceText(
                    millimes = 459_000,
                    currency = stringResource(R.string.currency_tnd),
                    size = AppPriceSize.Compact,
                    color = c.brand,
                )
                AppBadge(text = stringResource(R.string.onboarding_card_discount), variant = AppBadgeVariant.Discount)
            }
        }
    }
    AppFloatingCard(endSlot()) {
        Row(horizontalArrangement = Arrangement.spacedBy(-AppDimens.space8)) {
            listOf("A", "Y", "S").forEach { initial ->
                AppAvatar(initial = initial, size = AppAvatarSize.Small)
            }
        }
        Text(stringResource(R.string.onboarding_card_shoppers), style = AppTheme.textStyles.labelStrong, color = c.textPrimary)
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.StarFilled, c.gold)
        TwoLines(stringResource(R.string.onboarding_card_rating), stringResource(R.string.onboarding_card_rating_caption))
    }
}

@Composable
private fun BoxScope.DeliveryCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        AppAvatar(initial = "K", size = AppAvatarSize.Small)
        TwoLines(stringResource(R.string.onboarding_card_courier), stringResource(R.string.onboarding_card_courier_caption))
    }
    AppFloatingCard(endSlot()) {
        Column {
            Text(stringResource(R.string.onboarding_card_eta_label), style = AppTheme.textStyles.overline, color = c.brand)
            Text(stringResource(R.string.onboarding_card_eta_time), style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        }
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.Zap, c.brand)
        Text(stringResource(R.string.onboarding_card_live), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
    }
}

@Composable
private fun BoxScope.PayCards() {
    val c = AppTheme.colors
    AppFloatingCard(topSlot()) {
        CardIcon(AppIcons.Banknote, c.success)
        Text(stringResource(R.string.onboarding_card_cash), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
        Box(
            Modifier
                .size(AppDimens.iconMd)
                .background(c.success, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(AppIcons.Check), null, tint = c.onBrand, modifier = Modifier.size(AppDimens.iconXxs))
        }
    }
    AppFloatingCard(endSlot()) {
        Column {
            Text(stringResource(R.string.onboarding_card_coupon_caption), style = AppTheme.textStyles.supporting, color = c.textSecondary)
            Text(
                text = buildAnnotatedString {
                    withStyle(MaterialTheme.typography.titleMedium.toSpanStyle().copy(color = c.deal)) {
                        append(stringResource(R.string.onboarding_card_coupon_discount))
                    }
                    append(" ")
                    withStyle(AppTheme.textStyles.overline.toSpanStyle().copy(color = c.textPrimary)) {
                        append(stringResource(R.string.onboarding_card_coupon_code))
                    }
                },
            )
        }
    }
    AppFloatingCard(bottomSlot()) {
        CardIcon(AppIcons.Sparkles, c.gold)
        Text(stringResource(R.string.onboarding_card_points), style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
    }
}

@Composable
private fun CardIcon(@DrawableRes icon: Int, tint: Color) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(AppDimens.iconSm))
}

@Composable
private fun TwoLines(title: String, caption: String) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = AppTheme.colors.textPrimary)
        Text(caption, style = AppTheme.textStyles.supporting, color = AppTheme.colors.textSecondary)
    }
}
