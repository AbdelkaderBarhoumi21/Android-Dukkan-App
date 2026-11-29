package com.example.dukkanapp.features.auth.presentation.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.features.auth.presentation.components.emailverification.EmailVerificationScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationEffect
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationIntent
import com.example.dukkanapp.features.auth.presentation.logic.emailverification.EmailVerificationViewModel

@Composable
fun EmailVerificationScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToAllSet: (firstName: String) -> Unit,
    onNavigateToAuthOptions: () -> Unit,
    onNavigateToSignUp: () -> Unit,
    viewModel: EmailVerificationViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Re-check whenever the user comes back to the app (e.g. after tapping the link in the mail app).
    LifecycleResumeEffect(Unit) {
        viewModel.onIntent(EmailVerificationIntent.ScreenResumed)
        onPauseOrDispose { }
    }

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            EmailVerificationEffect.NavigateToHome -> onNavigateToHome()
            is EmailVerificationEffect.NavigateToAllSet -> onNavigateToAllSet(effect.firstName)
            EmailVerificationEffect.NavigateToAuthOptions -> onNavigateToAuthOptions()
            EmailVerificationEffect.NavigateToSignUp -> onNavigateToSignUp()
            EmailVerificationEffect.OpenEmailApp -> {
                val intent = Intent.makeMainSelectorActivity(
                    Intent.ACTION_MAIN,
                    Intent.CATEGORY_APP_EMAIL
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                try {
                    context.startActivity(intent)

                } catch (
                    _: ActivityNotFoundException
                ) {
                    // No mail app installed: the ViewModel shows a message instead of crashing.
                    viewModel.onIntent(EmailVerificationIntent.EmailAppUnavailable)
                }
            }
        }
    }
    EmailVerificationScreenContent(
        state = state,
        onIntent = viewModel::onIntent
    )
}