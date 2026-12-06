package com.example.dukkanapp.core.error

import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.testutil.FakeErrorReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultFailureMapperTest {

    private val reporter = FakeErrorReporter()
    private val mapper = DefaultFailureMapper(reporter)

    @Test
    fun `no connection is mapped and not reported`() {
        val failure = mapper.map(AppException.Network.NoConnection())

        assertEquals(AppFailure.Network.NoConnection, failure)
        assertTrue(reporter.reported.isEmpty())
    }

    @Test
    fun `wrong password, unknown user and invalid credential look the same`() {
        assertEquals(
            AppFailure.Auth.InvalidCredentials,
            mapper.map(AppException.Auth.WrongPassword())
        )
        assertEquals(
            AppFailure.Auth.InvalidCredentials,
            mapper.map(AppException.Auth.UserNotFound())
        )
        assertEquals(
            AppFailure.Auth.InvalidCredentials,
            mapper.map(AppException.Auth.InvalidCredential())
        )
    }

    @Test
    fun `no current user becomes SessionExpired`() {
        assertEquals(AppFailure.Auth.SessionExpired, mapper.map(AppException.Auth.NoCurrentUser()))
    }

    @Test
    fun `an unexpected exception becomes Unknown and is reported`() {
        val error = AppException.Unexpected(IllegalStateException("bug"))

        assertEquals(AppFailure.Unknown, mapper.map(error))
        assertEquals(listOf<Throwable>(error), reporter.reported)
    }

    @Test
    fun `a non-AppException becomes Unknown and is reported`() {
        val error = IllegalArgumentException("mapping bug")

        assertEquals(AppFailure.Unknown, mapper.map(error))
        assertEquals(listOf<Throwable>(error), reporter.reported)
    }
}