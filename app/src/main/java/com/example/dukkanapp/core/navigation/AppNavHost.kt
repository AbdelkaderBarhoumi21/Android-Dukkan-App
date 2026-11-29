package com.example.dukkanapp.core.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.dukkanapp.features.auth.presentation.screens.AllSetScreen
import com.example.dukkanapp.features.auth.presentation.screens.AuthOptionsScreen
import com.example.dukkanapp.features.auth.presentation.screens.EmailVerificationScreen
import com.example.dukkanapp.features.auth.presentation.screens.ForgotPasswordScreen
import com.example.dukkanapp.features.auth.presentation.screens.LoginScreen
import com.example.dukkanapp.features.auth.presentation.screens.SignUpScreen
import com.example.dukkanapp.features.language.presentation.screens.LanguageSelectionScreen
import com.example.dukkanapp.features.onboarding.presentation.screens.OnboardingScreen

/*
   AppNavHost                -> HOW to navigate (popUpTo, launchSingleTop). Knows routes.
   XxxScreen                 -> glue: collects state + effects, maps effects to the lambdas below
   XxxViewModel              -> WHEN and WHERE to navigate (sends an Effect). Never sees NavController.
   XxxScreenContent          -> stateless UI: state + onIntent
 */
@Composable
fun AppNavHost(startDestination: AppRoute) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = startDestination) {

        composable<AppRoute.LanguageSelectionScreen> {
            LanguageSelectionScreen(
                onNavigationToOnboarding = {
                    navController.navigate(AppRoute.OnboardingScreen) {
                        popUpTo(AppRoute.LanguageSelectionScreen) { inclusive = true }
                    }
                },
            )
        }

        composable<AppRoute.OnboardingScreen> {
            OnboardingScreen(
                onNavigateToLogin = {
                    navController.navigate(AppRoute.LoginScreen) {
                        popUpTo(AppRoute.OnboardingScreen) { inclusive = true }
                    }
                },
                onNavigateToAuthOptions = {
                    navController.navigate(AppRoute.AuthOptionsScreen) {
                        popUpTo(AppRoute.OnboardingScreen) { inclusive = true }
                    }
                },
            )
        }

        composable<AppRoute.AuthOptionsScreen> {
            AuthOptionsScreen(
                onNavigateToSignUp = { navController.navigate(AppRoute.SignUpScreen) { launchSingleTop = true } },
                onNavigateToLogin = { navController.navigate(AppRoute.LoginScreen) { launchSingleTop = true } },
            )
        }

        composable<AppRoute.LoginScreen> {
            LoginScreen(
                onNavigateBack = { navController.backOrAuthOptions() },
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToSignUp = {
                    navController.navigate(AppRoute.SignUpScreen) {
                        popUpTo(AppRoute.LoginScreen) { inclusive = true }
                        launchSingleTop = true // no second copy if it's already on top
                    }
                },
                onNavigateToForgotPassword = { navController.navigate(AppRoute.ForgotPasswordScreen) },
            )
        }

        composable<AppRoute.SignUpScreen> {
            SignUpScreen(
                onNavigateBack = { navController.backOrAuthOptions() },
                onNavigateToLogin = {
                    navController.navigate(AppRoute.LoginScreen) {
                        popUpTo(AppRoute.SignUpScreen) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToEmailVerification = { email, emailJustSent ->
                    navController.navigateAsRoot(AppRoute.EmailVerificationScreen(email, emailJustSent))
                },
            )
        }

        composable<AppRoute.EmailVerificationScreen> {
            EmailVerificationScreen(
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToAllSet = { firstName -> navController.navigateAsRoot(AppRoute.AllSetScreen(firstName)) },
                onNavigateToAuthOptions = { navController.navigateAsRoot(AppRoute.AuthOptionsScreen) },
                onNavigateToSignUp = { navController.navigateAsRoot(AppRoute.SignUpScreen) },
            )
        }

        composable<AppRoute.ForgotPasswordScreen> {
            ForgotPasswordScreen(onNavigateBack = { navController.popBackStack() })
        }

        composable<AppRoute.AllSetScreen> { entry ->
            val route = entry.toRoute<AppRoute.AllSetScreen>()
            AllSetScreen(
                firstName = route.firstName,
                // TODO(address): open the address flow (Figma 03) once it exists.
                onNavigateToAddAddress = { navController.navigateAsRoot(AppRoute.HomeScreen) },
                onNavigateToHome = { navController.navigateAsRoot(AppRoute.HomeScreen) },
            )
        }

        composable<AppRoute.HomeScreen> {
            // TODO(home): Home screen (Figma 04).
        }
    }
}

/** [route] becomes the only screen: "back" exits the app instead of returning to the auth forms. */
private fun NavController.navigateAsRoot(route: AppRoute) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
    }
}

/**
 * Back from Log in / Sign up. When they were opened from onboarding ("Already have an account?")
 * there is nothing behind them, so go to Welcome instead of closing the app.
 */
private fun NavController.backOrAuthOptions() {
    if (previousBackStackEntry != null) popBackStack() else navigateAsRoot(AppRoute.AuthOptionsScreen)
}
