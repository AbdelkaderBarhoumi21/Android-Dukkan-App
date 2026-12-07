package com.example.dukkanapp.features.auth.domain.model

data class SignUpOutCome(
    val user: AuthUser,
    val verificationEmailSent: Boolean
)