package com.example.dukkanapp.core.guard

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.AppFailure
import com.example.dukkanapp.core.error.AppResult
import com.example.dukkanapp.core.error.guard.guardFailure
import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.testutil.FakeErrorReporter
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardFailureTest {
    private val mapper = DefaultFailureMapper(FakeErrorReporter())

    @Test
    fun `returns success with the value of the block`() {
        assertEquals(
            AppResult.Success<Int>(42), mapper.guardFailure {
                42
            }
        )
    }

    @Test
    fun `turns a thrown AppException into a Failure`() {
        val result = mapper.guardFailure { throw AppException.Network.NoConnection() }
        assertEquals(AppResult.Failure(AppFailure.Network.NoConnection), result)
    }

    @Test
    fun `lets cancellation through`() {
        val thrown = runCatching {
            mapper.guardFailure { throw CancellationException("stop") }
        }.exceptionOrNull()
        assertTrue(thrown is CancellationException)
    }
}