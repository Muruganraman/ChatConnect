package com.chatconnect.app

import com.chatconnect.app.util.ValidationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationUtilsTest {

    @Test
    fun convertsHttpAndHttpsToWsAndWss() {
        assertEquals(
            "wss://api.chatconnect.example.com/ws/chat",
            ValidationUtils.toWebSocketUrl("https://api.chatconnect.example.com/")
        )
        assertEquals(
            "ws://192.168.1.10:8080/ws/chat",
            ValidationUtils.toWebSocketUrl("http://192.168.1.10:8080")
        )
    }

    @Test
    fun validatesServerUrlRules() {
        assertTrue(ValidationUtils.isValidServerUrl("https://chat.example.com", allowHttp = false))
        assertFalse(ValidationUtils.isValidServerUrl("http://chat.example.com", allowHttp = false))
        assertTrue(ValidationUtils.isValidServerUrl("http://192.168.1.10:8080", allowHttp = true))
    }

    @Test
    fun validatesUserRegistrationFields() {
        assertTrue(ValidationUtils.isValidUsername("alice_01"))
        assertFalse(ValidationUtils.isValidUsername("ab"))
        assertTrue(ValidationUtils.isValidMobile("+919876543210"))
        assertFalse(ValidationUtils.isValidMobile("123"))
        assertTrue(ValidationUtils.isValidPassword("StrongPass!9"))
        assertFalse(ValidationUtils.isValidPassword("short"))
    }
}
