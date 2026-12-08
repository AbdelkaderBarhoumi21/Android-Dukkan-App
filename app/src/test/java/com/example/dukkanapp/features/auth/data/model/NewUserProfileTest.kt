package com.example.dukkanapp.features.auth.data.model

import com.example.dukkanapp.features.auth.domain.model.NewUserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class NewUserProfileTest {

    @Test
    fun `splits the first word from the rest`() {
        val profile = NewUserProfile.fromFullName("Amira Ben Salah")

        assertEquals("Amira", profile.firstName)
        assertEquals("Ben Salah", profile.lastName)
    }

    @Test
    fun `a single name has no last name`() {
        val profile = NewUserProfile.fromFullName("Amira")

        assertEquals("Amira", profile.firstName)
        assertEquals(null, profile.lastName)
    }

    @Test
    fun `a missing or blank name gives no names`() {
        assertEquals(NewUserProfile(null, null, false), NewUserProfile.fromFullName(null))
        assertEquals(NewUserProfile(null, null, false), NewUserProfile.fromFullName("   "))
    }

    @Test
    fun `extra spaces are ignored and the opt-in is kept`() {
        val profile = NewUserProfile.fromFullName("  Amira   Ben Salah  ", marketingOptIn = true)

        assertEquals(NewUserProfile("Amira", "Ben Salah", marketingOptIn = true), profile)
    }
}