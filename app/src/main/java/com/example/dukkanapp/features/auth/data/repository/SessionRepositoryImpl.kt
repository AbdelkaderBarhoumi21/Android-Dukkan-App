package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.getOrNull
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.AppFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.local.SessionLocalDataSource
import com.example.dukkanapp.features.auth.domain.repository.SessionRepository
import javax.inject.Inject

class SessionRepositoryImpl @Inject constructor(
    private val local: SessionLocalDataSource,
    private val failureMapper: AppFailureMapper
) : SessionRepository {
    override suspend fun setRememberMe(enabled: Boolean) {
        failureMapper.guardFailure {
            local.setRememberMe(enabled)
        }
    }

    override suspend fun isRememberMeEnabled(): Boolean = failureMapper.guardFailure {
        local.isRememberMeEnabled()
    }.getOrNull() ?: false

    override suspend fun clear() {
        failureMapper.guardFailure { local.clear() }
    }

}