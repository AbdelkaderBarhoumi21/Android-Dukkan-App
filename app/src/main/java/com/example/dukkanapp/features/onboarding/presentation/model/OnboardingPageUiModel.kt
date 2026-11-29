package com.example.dukkanapp.features.onboarding.presentation.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.dukkanapp.R
import com.example.dukkanapp.core.utils.constants.AppIcons
import com.example.dukkanapp.features.onboarding.domain.model.OnboardingPageModel

/** Which hero the slide draws (Figma 01.3, 01.4, 01.5). */
enum class OnboardingHero { Shop, Delivery, Pay }

data class OnboardingPageUiModel(
    val hero: OnboardingHero,
    @get:StringRes val titleRes: Int,
    @get:StringRes val bodyRes: Int,
    @get:DrawableRes val heroIcon: Int,
)

fun OnboardingPageModel.toUiModel(): OnboardingPageUiModel = when (id) {
    OnboardingPageModel.DELIVERY -> OnboardingPageUiModel(
        hero = OnboardingHero.Delivery,
        titleRes = R.string.onboarding_delivery_title,
        bodyRes = R.string.onboarding_delivery_body,
        heroIcon = AppIcons.Truck,
    )

    OnboardingPageModel.PAY -> OnboardingPageUiModel(
        hero = OnboardingHero.Pay,
        titleRes = R.string.onboarding_pay_title,
        bodyRes = R.string.onboarding_pay_body,
        heroIcon = AppIcons.Wallet,
    )

    else -> OnboardingPageUiModel(
        hero = OnboardingHero.Shop,
        titleRes = R.string.onboarding_shop_title,
        bodyRes = R.string.onboarding_shop_body,
        heroIcon = AppIcons.ShoppingBag,
    )
}
