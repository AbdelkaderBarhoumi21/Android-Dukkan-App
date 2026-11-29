package com.example.dukkanapp.features.auth.presentation.screens

import androidx.compose.runtime.Composable
import com.example.dukkanapp.features.auth.presentation.components.allset.AllSetScreenContent

/**
 * No ViewModel: the name comes from the route and both buttons only navigate.
 * TODO(address): "Add my delivery address" opens the address flow (Figma 03) once it exists.
 */
@Composable
fun AllSetScreen(
    firstName: String,
    onNavigateToAddAddress: () -> Unit,
    onNavigateToHome: () -> Unit,
) {
    AllSetScreenContent(
        firstName = firstName,
        onAddAddressClick = onNavigateToAddAddress,
        onStartShoppingClick = onNavigateToHome,
    )
}
