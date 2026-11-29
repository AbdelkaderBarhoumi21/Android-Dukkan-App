package com.example.dukkanapp.features.onboarding.domain.model

/** One onboarding slide. The domain only knows its id; the presentation layer owns texts and visuals. */
data class OnboardingPageModel(
    val id: String,
) {
    companion object {
        const val SHOP = "shop"
        const val DELIVERY = "delivery"
        const val PAY = "pay"
    }
}
