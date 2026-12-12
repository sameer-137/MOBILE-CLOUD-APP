package com.example

import com.example.utils.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    @Test
    fun `validateEmail accepts valid email and rejects malformed inputs`() {
        assertTrue(Validators.validateEmail("alice.dev@pulsecloud.io").isValid)
        assertFalse(Validators.validateEmail("").isValid)
        assertFalse(Validators.validateEmail("not-an-email").isValid)
        assertFalse(Validators.validateEmail("user@domain").isValid)
    }

    @Test
    fun `validatePassword enforces length 8, uppercase letter, and digit`() {
        assertTrue(Validators.validatePassword("CloudPass1").isValid)
        assertFalse(Validators.validatePassword("Short1A").isValid)
        assertFalse(Validators.validatePassword("lowercase12").isValid)
        assertFalse(Validators.validatePassword("NoDigitsHere").isValid)
    }

    @Test
    fun `validateConfirmPassword matches exact non-empty strings`() {
        assertTrue(Validators.validateConfirmPassword("CloudPass1", "CloudPass1").isValid)
        assertFalse(Validators.validateConfirmPassword("CloudPass1", "CloudPass2").isValid)
        assertFalse(Validators.validateConfirmPassword("", "").isValid)
    }

    @Test
    fun `validatePostTitle and validatePostBody enforce Firestore rule bounds`() {
        assertTrue(Validators.validatePostTitle("Valid Headline").isValid)
        assertFalse(Validators.validatePostTitle("   ").isValid)
        assertFalse(Validators.validatePostTitle("A".repeat(141)).isValid)

        assertTrue(Validators.validatePostBody("Valid body text").isValid)
        assertFalse(Validators.validatePostBody("").isValid)
        assertFalse(Validators.validatePostBody("B".repeat(2001)).isValid)
    }

    @Test
    fun `validateNote and parseAndValidateTags enforce max length and tag limit`() {
        assertTrue(Validators.validateNote("Short cloud note").isValid)
        assertFalse(Validators.validateNote("N".repeat(501)).isValid)

        val tags = Validators.parseAndValidateTags("Cloud, Android, REST, cloud, Auth, Firestore, Extra")
        assertEquals(listOf("cloud", "android", "rest", "auth", "firestore"), tags)
    }
}
