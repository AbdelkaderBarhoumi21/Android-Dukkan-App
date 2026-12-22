package com.example.dukkanapp.features.auth.data.datasources.local

import androidx.annotation.OptIn
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SessionLocalDataSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private val testScope = TestScope(
        UnconfinedTestDispatcher() + Job()
    )

    private val dataStore by lazy {
        SessionLocalDataSource(
            PreferenceDataStoreFactory.create(
                scope = testScope,
                produceFile = {
                    tempFolder.newFile("session_test.preferences_pb")
                }
            )
        )
    }

    @Test
    fun `Remember Me is off when nothinf is stored`() = testScope.runTest {
        assertFalse(dataStore.isRememberMeEnabled())
    }

    @Test
    fun `stores Remember Me `() = testScope.runTest {
        dataStore.setRememberMe(true)
        assertTrue(
            dataStore.isRememberMeEnabled()
        )
    }

    @Test
    fun `clear goes back to the default`() = testScope.runTest {
        dataStore.setRememberMe(true)

        dataStore.clear()

        assertFalse(dataStore.isRememberMeEnabled())
    }

}