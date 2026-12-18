package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.google.firebase.auth.FirebaseUser

/** providerData always starts with Firebase's own entry: it is not a way to sign in. */
private const val FIREBASE_PROVIDER_ID = "firebase"

fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
    uid = uid,
    // Some Facebook users have no top-level email but their provider entry does.
    email = email ?: providerData.firstNotNullOfOrNull { it.email },
    displayName = displayName?.takeIf { it.isNotBlank() },
    photoUrl = photoUrl?.toString(),
    isEmailVerified = isEmailVerified,
    providerIds = providerData.map { it.providerId }.filter { it != FIREBASE_PROVIDER_ID }
        .distinct()
)