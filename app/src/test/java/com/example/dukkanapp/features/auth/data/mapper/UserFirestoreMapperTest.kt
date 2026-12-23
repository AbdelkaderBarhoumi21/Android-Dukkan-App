package com.example.dukkanapp.features.auth.data.mapper

import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import com.example.dukkanapp.testutil.testAuthUser
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserFirestoreMapperTest {
    private val user = testAuthUser()

    @Test
    fun `sync fields hold only what Auth owns`() {
        val fields = user.toSyncFields("fr")

        assertEquals(
            setOf(
                UserFields.EMAIL,
                UserFields.AUTH_PROVIDERS,
                UserFields.LANGUAGE_CODE,
                UserFields.UPDATED_AT,
                UserFields.LAST_LOGIN_AT
            ),
            fields.keys
        )
        assertEquals("amira@example.com", fields[UserFields.EMAIL])
        assertEquals(listOf("password"), fields[UserFields.AUTH_PROVIDERS])
        assertEquals("fr", fields[UserFields.LANGUAGE_CODE])
        assertTrue(fields[UserFields.UPDATED_AT] is FieldValue)
    }

    @Test
    fun `sync fields leave out a missing email`() {
        val fields = testAuthUser(email = null).toSyncFields("fr")
        assertFalse(fields.containsKey(UserFields.EMAIL))
    }

    @Test
    fun `the new document adds names, photo, opt-in and createdAt`() {
        val document = user.toNewUserDocument(
            "fr",
            NewUserProfile("Amira", "Ben Salah", marketingOptIn = true)
        )

        assertEquals("Amira Ben Salah", document[UserFields.DISPLAY_NAME])
        assertEquals("Amira", document[UserFields.FIRST_NAME])
        assertEquals("Ben Salah", document[UserFields.LAST_NAME])
        assertEquals(true, document[UserFields.MARKETING_NOTIFICATIONS_ENABLED])
        assertTrue(document[UserFields.CREATED_AT] is FieldValue)
        assertEquals(
            "amira@example.com",
            document[UserFields.EMAIL]
        ) // the sync fields are included
    }

    @Test
    fun `names longer than the rules allow are cut to 50 characters`() {
        val longName = "A".repeat(80)
        val document =
            user.toNewUserDocument("fr", NewUserProfile(longName, null, marketingOptIn = false))
        assertEquals(50, (document[UserFields.FIRST_NAME] as String).length)
    }
}