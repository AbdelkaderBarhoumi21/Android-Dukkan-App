package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.EmptyResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.remote.UserRemoteDataSource
import com.example.dukkanapp.features.auth.data.mapper.toNewUserDocument
import com.example.dukkanapp.features.auth.data.mapper.toSyncFields
import com.example.dukkanapp.features.auth.domain.model.AuthUser
import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.features.auth.domain.repository.UserRepository
import javax.inject.Inject

class UserRepositoryImpl @Inject constructor(
    private val remote: UserRemoteDataSource,
    private val failureMapper: AppFailureMapper
) : UserRepository {
    override suspend fun createOrSyncProfile(
        user: AuthUser,
        languageCode: String,
        newProfile: NewUserProfile?
    ): EmptyResult = failureMapper.guardFailure {
        // A first Google/Facebook sign-in has no form: names come from the provider.
        val profile = newProfile ?: NewUserProfile.fromFullName(user.displayName)
        remote.createOrUpdate(
            uid = user.uid,
            newDocument = user.toNewUserDocument(languageCode, profile),
            syncFields = user.toSyncFields(languageCode)
        )
    }
}