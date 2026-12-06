package com.example.dukkanapp.core.guard

import com.example.dukkanapp.core.error.AppException
import com.example.dukkanapp.core.error.guard.guardException
import com.example.dukkanapp.core.error.guard.guardLocalException
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class GuardExceptionTest {
    @Test
    fun `guardException maps a firebase exception to an AppException`() {
        val thrown = runCatching {
            guardException { throw FirebaseNetworkException("offline") }
        }.exceptionOrNull()

        assertTrue(
            thrown is AppException.Network.NoConnection
        )
    }

    @Test
    fun `guardException lets cancellation through untouched`() {
        val cancellation = CancellationException("stop")
        val thrown = runCatching {
            guardException {
                throw cancellation
            }
        }.exceptionOrNull()
        assertSame(cancellation, thrown)
    }

    @Test
    fun `Flow guardException rethrows cancellation instead of swallowing it`() = runTest {
        val thrown = runCatching {
            flow<Int> { throw CancellationException("stop") }.guardException().toList()
        }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        assertEquals("stop", thrown?.message)
    }

    @Test
    fun `Flow guardLocalException maps a disk error to Storage Io`() = runTest {
        val thrown = runCatching {
            flow<Int> { throw IOException("disk full") }.guardLocalException().toList()
        }.exceptionOrNull()

        assertTrue(thrown is AppException.Storage.Io)
    }
}