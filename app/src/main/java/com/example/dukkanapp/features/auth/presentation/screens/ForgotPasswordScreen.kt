package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dukkanapp.core.common.components.feedback.rememberAppToastState
import com.example.dukkanapp.core.common.components.feedback.show
import com.example.dukkanapp.core.common.mvi.AppCollectEffect
import com.example.dukkanapp.core.utils.extension.openEmailApp
import com.example.dukkanapp.features.auth.presentation.components.forgotpassword.ForgotPasswordScreenContent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordEffect
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordIntent
import com.example.dukkanapp.features.auth.presentation.logic.forgotpassword.ForgotPasswordViewModel

@Composable
fun ForgotPasswordScreen(
    onNavigateBack: () -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toastState = rememberAppToastState()
    val context = LocalContext.current

    AppCollectEffect(viewModel.effect) { effect ->
        when (effect) {
            ForgotPasswordEffect.NavigateBack -> onNavigateBack()
            ForgotPasswordEffect.OpenEmailApp ->
                if (!context.openEmailApp()) viewModel.onIntent(ForgotPasswordIntent.EmailAppUnavailable)
            is ForgotPasswordEffect.ShowToast -> toastState.show(effect.message, context)
        }
    }

    ForgotPasswordScreenContent(state = state, onIntent = viewModel::onIntent, toastState = toastState)
}
