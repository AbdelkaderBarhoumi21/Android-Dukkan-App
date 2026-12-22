package com.example.dukkanapp.features.auth.data.repository

import com.example.dukkanapp.core.error.mapper.DefaultFailureMapper
import com.example.dukkanapp.features.auth.data.datasources.remote.AuthRemoteDataSource
import com.example.dukkanapp.testutil.FakeErrorReporter
import com.example.dukkanapp.testutil.fakeFirebaseUser
import com.google.firebase.auth.AdditionalUserInfo
import com.google.firebase.auth.AuthResult
import io.mockk.every
import io.mockk.mockk
import org.junit.Test

class AuthRepositoryImplTest {
    private val remote = mockk<AuthRemoteDataSource>()
    private val reporter = FakeErrorReporter()
    private val repository = AuthRepositoryImpl(remote, DefaultFailureMapper(reporter))
    private val firebaseUser = fakeFirebaseUser()

    private fun socialResult(isNewUser: Boolean?): AuthResult {
        val result = mockk<AuthResult>()
        every { result.user } returns firebaseUser
        if (isNewUser == null) {
            every {
                result.additionalUserInfo
            } returns null
        } else {
            val info = mockk<AdditionalUserInfo>()
            every { info.isNewUser } returns isNewUser
            every {
                result.additionalUserInfo
            } returns info
        }
        return result
    }
    @Test

}