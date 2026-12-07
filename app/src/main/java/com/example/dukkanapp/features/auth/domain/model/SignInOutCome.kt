package com.example.dukkanapp.features.auth.domain.model

data class SignInOutCome(
    val user: AuthUser,
    val isNewUser: Boolean
)