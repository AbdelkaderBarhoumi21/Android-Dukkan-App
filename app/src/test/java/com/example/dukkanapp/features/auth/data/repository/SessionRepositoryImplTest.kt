package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.local.SessionLocalDataSource
import com.example.dukkanapp.testutil.FakeErrorReporter
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRepositoryImplTest {
    private val local = mockk<SessionLocalDataSource>()
    private val repository =
        SessionRepositoryImpl(local, DefaultFailureMapper(FakeErrorReporter()))

    @Test
    fun `returns the stored value`() = runTest {

        coEvery {
            local.isRememberMeEnabled()
        } returns true
        assertTrue(repository.isRememberMeEnabled())
    }

    @Test
    fun `a disk error means not remembered`() = runTest {
        coEvery {
            local.isRememberMeEnabled()
        } throws AppException.Storage.Io()

        assertFalse(repository.isRememberMeEnabled())
    }

    @Test
    fun `a failed writes does not crash`() = runTest {
        coEvery {
            local.setRememberMe(any())
        } throws AppException.Storage.Io()

        repository.setRememberMe(true)
    }

}