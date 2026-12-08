package com.example.dukkanapp.features.auth.domain.model

data class SignInOutcome(
    val user: AuthUser,
    val isNewUser: Boolean
)