package com.lightz.core

import com.lightz.core.access.RsaLogin
import com.lightz.core.session.AcademicTrack
import com.lightz.core.sync.CoreError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SYNTHETIC_PEM = """
    -----BEGIN PUBLIC KEY-----
    QUJD
    REY+/=
    -----END PUBLIC KEY-----
"""

class ErrorTrackTest {

    @Test
    fun undergradProbe_successRange() {
        assertEquals(AcademicTrack.UNDERGRAD, AcademicTrack.fromUndergradProbe(200, "STUDENT"))
        assertEquals(AcademicTrack.UNDERGRAD, AcademicTrack.fromUndergradProbe(204))
        assertEquals(AcademicTrack.UNDERGRAD, AcademicTrack.fromUndergradProbe(299, "GRADUATE"))
        assertEquals(AcademicTrack.UNDERGRAD, AcademicTrack.fromUndergradProbe(200, null))
        assertEquals(AcademicTrack.UNDERGRAD, AcademicTrack.fromUndergradProbe(201, ""))
    }

    @Test
    fun undergradProbe_rejectionIsNotAGuessedIdentity() {
        assertEquals(AcademicTrack.NOT_UNDERGRAD, AcademicTrack.fromUndergradProbe(401))
        assertEquals(AcademicTrack.NOT_UNDERGRAD, AcademicTrack.fromUndergradProbe(403, "STUDENT"))
        assertEquals(AcademicTrack.UNKNOWN, AcademicTrack.fromUndergradProbe(0))
        assertEquals(AcademicTrack.UNKNOWN, AcademicTrack.fromUndergradProbe(302))
        assertEquals(AcademicTrack.UNKNOWN, AcademicTrack.fromUndergradProbe(404, "GRADUATE"))
        assertEquals(AcademicTrack.UNKNOWN, AcademicTrack.fromUndergradProbe(500))
    }

    @Test
    fun stripPem_removesHeadersAndWhitespace() {
        assertEquals("QUJDREY+/=", RsaLogin.stripPem(SYNTHETIC_PEM))
        val rsaPem = "-----BEGIN RSA PUBLIC KEY-----\r\nQU JD\tREY=\r\n-----END RSA PUBLIC KEY-----\r\n"
        assertEquals("QUJDREY=", RsaLogin.stripPem(rsaPem))
        assertEquals("QUJD", RsaLogin.stripPem("QUJD"))
    }

    @Test
    fun wrap_onlyAddsPrefix() {
        assertEquals("__RSA__QUJD", RsaLogin.wrap("QUJD"))
        assertTrue(RsaLogin.wrap("QUJD").startsWith(RsaLogin.PREFIX))
        assertFalse(RsaLogin.stripPem("QUJDREY=").contains("BEGIN"))
    }

    @Test
    fun coreError_messagesStayGeneric() {
        val mfa = CoreError.MfaRequired("state-1", "gid-1", "https://example.invalid/attest")
        assertEquals("需要短信验证码", mfa.message)
        assertEquals("登录已失效，请重新登录", CoreError.ReLoginRequired().message)
        assertEquals("学号或密码错误", CoreError.BadCredentials().message)
        val server = CoreError.Server(40001, "服务暂时不可用")
        assertEquals(40001, server.code)
        assertEquals("服务暂时不可用", server.message)
        assertFalse(CoreError.Network().message.orEmpty().contains("@"))
    }
}
