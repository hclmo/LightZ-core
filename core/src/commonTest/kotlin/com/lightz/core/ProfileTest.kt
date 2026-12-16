package com.lightz.core

import com.lightz.core.profile.*
import kotlin.test.*

class ProfileTest {

    @Test
    fun maskIdCard() {
        assertEquals("110101********1234", maskIdCard("110101199001011234"))
        assertEquals("******", maskIdCard("123456"))
    }

    @Test
    fun maskExamNo() {
        assertEquals("1234****5678", maskExamNo("123456785678"))
        assertEquals("********", maskExamNo("12345678"))
    }

    @Test
    fun studentProfile_isBlank() {
        assertTrue(StudentProfile().isBlank())
        assertFalse(StudentProfile(name = "张三").isBlank())
    }
}
