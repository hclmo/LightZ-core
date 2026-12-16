package com.lightz.core.service

import com.lightz.core.access.KysQrLogin
import com.lightz.core.access.WebVpnBridge
import com.lightz.core.access.WebVpnState
import com.lightz.core.net.MemoryCookieJar
import com.lightz.core.qingguo.QingguoSession
import com.lightz.core.storage.NetworkClient

/**
 * 把一次登录接到教务和 WebVPN。
 *
 * 扫码或账密只做一次；WebVPN 复用同一 CAS Cookie。
 * 仍回到登录页时 [webVpnNeedsUser] 为 true，宿主打开官方页，不能当成已登录。
 */
class AcademicGateway(private val network: NetworkClient) {
    private val jar = MemoryCookieJar()
    val session = QingguoSession(network, jar)
    val qr = KysQrLogin(network, jar)
    private val webVpn = WebVpnBridge(network, jar)

    var webVpnState: WebVpnState = WebVpnState.IDLE
        private set
    var webVpnNeedsUser: Boolean = false
        private set

    suspend fun loginWithPassword(account: String, password: String) {
        session.login(account, password)
    }

    suspend fun finishQr(account: String): Boolean {
        if (!qr.complete()) return false
        session.adopt(account, qr.jwglCookie().ifBlank { jar.headerFor("jwgl.zzuli.edu.cn") })
        return session.loggedIn() || qr.jwglCookie().contains("JSESSIONID")
    }

    suspend fun openWebVpn(casCookieHeader: String) {
        val result = webVpn.openWithCas(casCookieHeader)
        webVpnState = result.state
        webVpnNeedsUser = result.needsUser
    }

    fun timetableSource(today: () -> kotlinx.datetime.LocalDate) = com.lightz.core.qingguo.QingguoTimetableSource(session, today)

    fun pages() = com.lightz.core.qingguo.QingguoPages(network) { jar.headerFor("jwgl.zzuli.edu.cn") }
}
