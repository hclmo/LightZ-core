package com.lightz.core

import com.lightz.core.access.*
import com.lightz.core.sync.SyncPolicy
import kotlin.test.*

class SyncAccessTest {

    @Test
    fun syncPolicy_neverSynced() {
        assertTrue(SyncPolicy.shouldRefresh(1000, null))
        assertTrue(SyncPolicy.shouldRefresh(1000, 0))
    }

    @Test
    fun syncPolicy_fresh() {
        assertFalse(SyncPolicy.shouldRefresh(1000 + SyncPolicy.TTL_MS - 1, 1000))
    }

    @Test
    fun syncPolicy_expired() {
        assertTrue(SyncPolicy.shouldRefresh(1000 + SyncPolicy.TTL_MS, 1000))
    }

    @Test
    fun syncPolicy_clockSkew() {
        assertTrue(SyncPolicy.shouldRefresh(500, 1000))
    }

    @Test
    fun accessPolicy_defaultRoute() {
        assertEquals(AccessRoute.CAMPUS, AccessPolicy.defaultRoute(AccessMode.DIRECT, null))
        assertEquals(AccessRoute.WEBVPN, AccessPolicy.defaultRoute(AccessMode.WEBVPN, null))
        assertEquals(AccessRoute.CAMPUS, AccessPolicy.defaultRoute(AccessMode.AUTO, true))
        assertEquals(AccessRoute.WEBVPN, AccessPolicy.defaultRoute(AccessMode.AUTO, false))
        assertEquals(AccessRoute.WEBVPN, AccessPolicy.defaultRoute(AccessMode.AUTO, null))
    }

    @Test
    fun loginInput_inspectClean() {
        assertNull(LoginInput.inspect("20240001"))
        assertNull(LoginInput.inspect("Abc123!@#"))
    }

    @Test
    fun loginInput_fullWidth() {
        val issue = LoginInput.inspect("２０２４０００１")
        assertTrue(issue is LoginInput.Issue.FullWidth)
        assertTrue(issue!!.fixableByWidening)
    }

    @Test
    fun loginInput_nonAscii() {
        val issue = LoginInput.inspect("密码2024")
        assertTrue(issue is LoginInput.Issue.NonAscii)
        assertFalse(issue!!.fixableByWidening)
    }

    @Test
    fun loginInput_tooLong() {
        val long = "a".repeat(201)
        val issue = LoginInput.inspect(long)
        assertTrue(issue is LoginInput.Issue.TooLong)
    }

    @Test
    fun loginInput_toHalfWidth() {
        assertEquals("2024 0001", LoginInput.toHalfWidth("２０２４　０００１"))
        assertEquals("密码2024", LoginInput.toHalfWidth("密码2024"))
    }

    @Test
    fun loginInput_cooldown() {
        assertEquals(0, LoginInput.cooldownLeftSec(null, 0, 60))
        assertEquals(30, LoginInput.cooldownLeftSec(0, 30_000, 60))
        assertEquals(0, LoginInput.cooldownLeftSec(0, 60_000, 60))
        assertEquals(60, LoginInput.cooldownLeftSec(60_000, 0, 60))
    }

    @Test
    fun loginInput_friendlySmsError() {
        assertNotNull(LoginInput.friendlySmsError("发送太频繁"))
        assertNull(LoginInput.friendlySmsError("网络错误"))
    }

    @Test
    fun webVpnFlow_inferState() {
        assertEquals(WebVpnState.IDLE, WebVpnFlow.inferState(null))
        assertEquals(WebVpnState.AUTHENTICATED, WebVpnFlow.inferState("https://webvpn.zzuli.edu.cn/homes.action"))
        assertEquals(WebVpnState.WAITING_USER, WebVpnFlow.inferState("https://webvpn.zzuli.edu.cn/login?cas_login=true"))
        assertEquals(WebVpnState.REDIRECTING, WebVpnFlow.inferState("https://webvpn.zzuli.edu.cn/somepage"))
    }

    @Test
    fun academicTrack_fromProbe() {
        assertEquals(com.lightz.core.session.AcademicTrack.UNDERGRAD, com.lightz.core.session.AcademicTrack.fromUndergradProbe(200))
        assertEquals(com.lightz.core.session.AcademicTrack.NOT_UNDERGRAD, com.lightz.core.session.AcademicTrack.fromUndergradProbe(401))
        assertEquals(com.lightz.core.session.AcademicTrack.NOT_UNDERGRAD, com.lightz.core.session.AcademicTrack.fromUndergradProbe(403))
        assertEquals(com.lightz.core.session.AcademicTrack.UNKNOWN, com.lightz.core.session.AcademicTrack.fromUndergradProbe(0))
    }
}
