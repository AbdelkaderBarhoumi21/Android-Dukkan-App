package com.example.dukkanapp.testutil

import com.example.dukkanapp.features.auth.domain.model.AuthProvider
import com.example.dukkanapp.features.auth.domain.model.AuthUser

/** Defaults = a fresh email/password account that hasn't clicked the link yet. */
fun testAuthUser(
    uid: String = "uid-1",
    email: String? = "amira@example.com",
    displayName: String? = "Amira Ben Salah",
    photoUrl: String? = null,
    isEmailVerified: Boolean = false,
    providerIds: List<String> = listOf(AuthProvider.PASSWORD),
) = AuthUser(
    uid = uid,
    email = email,
    displayName = displayName,
    photoUrl = photoUrl,
    isEmailVerified = isEmailVerified,
    providerIds = providerIds,
)