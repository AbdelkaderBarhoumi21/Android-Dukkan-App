package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.google.firebase.firestore.FieldValue

/** Rule limits (validUser in firestore.rules). Longer values would make the whole write fail. */
private const val MAX_NAME_LENGTH = 50
private const val MAX_DISPLAY_NAME_LENGTH = 101

/** Field names of users/{uid}. Must match the whitelist in firestore.rules (doc 05). */
object UserFields {
    const val EMAIL = "email"
    const val DISPLAY_NAME = "displayName"
    const val FIRST_NAME = "firstName"
    const val LAST_NAME = "lastName"
    const val PHOTO_URL = "photoUrl"
    const val AUTH_PROVIDERS = "authProviders"
    const val LANGUAGE_CODE = "languageCode"
    const val MARKETING_NOTIFICATIONS_ENABLED = "marketingNotificationsEnabled"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val LAST_LOGIN_AT = "lastLoginAt"
}

/** The full document, written once when users/{uid} doesn't exist yet. */
fun AuthUser.toNewUserDocument(languageCode: String, profile: NewUserProfile): Map<String, Any?> =
    buildMap {
        putAll(toSyncFields(languageCode))
        put(UserFields.DISPLAY_NAME, displayName?.take(MAX_DISPLAY_NAME_LENGTH))
        put(UserFields.FIRST_NAME, profile.firstName?.take(MAX_NAME_LENGTH))
        put(UserFields.LAST_NAME, profile.lastName?.take(MAX_NAME_LENGTH))
        put(UserFields.PHOTO_URL, photoUrl)
        put(UserFields.MARKETING_NOTIFICATIONS_ENABLED, profile.marketingOptIn)
        put(UserFields.CREATED_AT, FieldValue.serverTimestamp())
    }


/** What Auth owns and may change between sign-ins. Never names or photo (Edit profile owns them). */
fun AuthUser.toSyncFields(languageCode: String): Map<String, Any?> = buildMap {
    // Omitted, not null, when unknown: the rule compares it with the token's email.
    email?.let { put(UserFields.EMAIL, it) }
    put(UserFields.AUTH_PROVIDERS, providerIds)
    put(UserFields.LANGUAGE_CODE, languageCode)
    put(UserFields.UPDATED_AT, FieldValue.serverTimestamp())
    put(UserFields.LAST_LOGIN_AT, FieldValue.serverTimestamp())
}