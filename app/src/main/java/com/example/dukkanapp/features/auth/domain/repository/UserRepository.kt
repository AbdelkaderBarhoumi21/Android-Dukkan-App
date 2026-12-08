package com.example.dukkanapp.features.auth.domain.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile

interface UserRepository {
    suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?,
    ): EmptyResult
}