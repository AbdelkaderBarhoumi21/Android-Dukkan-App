package com.example.dukkanapp.features.onboarding.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dukkanapp.R
import com.example.dukkanapp.core.common.components.buttons.AppButton
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackground
import com.example.dukkanapp.core.common.components.scaffold.AppScreenBackgroundBox
import com.example.dukkanapp.core.theme.AppButtonSize
import com.example.dukkanapp.core.theme.AppButtonVariant
import com.example.dukkanapp.core.theme.AppDimens
import com.example.dukkanapp.core.theme.AppPreviews
import com.example.dukkanapp.core.theme.AppTheme
import com.example.dukkanapp.features.onboarding.domain.model.OnboardingPageModel
import com.example.dukkanapp.features.onboarding.presentation.logic.OnboardingIntent
import com.example.dukkanapp.features.onboarding.presentation.logic.OnboardingUiState
import com.example.dukkanapp.features.onboarding.presentation.model.toUiModel

/**
 * Figma 01.3–01.5. The hero swipes (a pager); the white bottom card stays and only its text changes.
 * The ViewModel owns [OnboardingUiState.currentPage]; the pager follows it and reports swipes back.
 */
@Composable
fun OnboardingScreenContent(
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = state.currentPage) { state.pages.size }

    // ViewModel → pager: "Next" moves the pager.
    LaunchedEffect(state.currentPage) {
        if (pagerState.currentPage != state.currentPage) pagerState.animateScrollToPage(state.currentPage)
    }
    // Pager → ViewModel: a swipe updates the state once the page has settled.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { onIntent(OnboardingIntent.PageChanged(it)) }
    }

    AppScreenBackgroundBox(background = AppScreenBackground.AuroraTall) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AppDimens.space8),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AppButton(
                    text = stringResource(R.string.onboarding_skip),
                    onClick = { onIntent(OnboardingIntent.SkipClicked) },
                    variant = AppButtonVariant.Ghost,
                    size = AppButtonSize.Small,
                    enabled = !state.isFinishing,
                )
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) { index ->
                OnboardingHeroFor(state.pages[index].hero, state.pages[index].heroIcon)
            }
            OnboardingBottomCard(
                state = state,
                onPrimaryClick = { onIntent(OnboardingIntent.PrimaryActionClicked) },
                onLoginClick = { onIntent(OnboardingIntent.LoginClicked) },
            )
        }
    }
}

@AppPreviews
@Composable
private fun OnboardingPreview() {
    AppTheme {
        OnboardingScreenContent(
            state = OnboardingUiState(
                pages = listOf(OnboardingPageModel.SHOP, OnboardingPageModel.DELIVERY, OnboardingPageModel.PAY)
                    .map { OnboardingPageModel(it).toUiModel() },
            ),
            onIntent = {},
        )
    }
}
