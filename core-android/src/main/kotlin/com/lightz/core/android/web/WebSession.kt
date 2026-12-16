package com.lightz.core.android.web

import android.content.Context
import android.net.Uri
import com.lightz.core.storage.AuthenticatedPage

/**
 * Android WebView 会话骨架。
 *
 * 青果登录后的 Cookie 常为 HttpOnly，OkHttp 读不到，只能由已登录的 WebView 代发请求。
 * 本类不在构造时创建 WebView，避免在非主线程初始化导致崩溃。完整的页面内 JS fetch
 * 需要宿主在主线程调用 [attach]，传入已经完成官方登录的 WebView。
 *
 * 未 attach 时 [fetch] 与 [post] 返回 null，不抛出可能带 Cookie 的异常，也不记录 Cookie。
 * 即使已经 attach，页面内请求仍由宿主补齐；这里不读取、不拼接、不记录 Cookie。
 */
class WebSession(
    @Suppress("unused") private val context: Context,
) : AuthenticatedPage {
    private var webView: android.webkit.WebView? = null
    private var lastUrl: String? = null

    fun attach(webView: android.webkit.WebView) {
        this.webView = webView
        lastUrl = webView.url
    }

    override fun landedOnHost(host: String): Boolean {
        val current = webView?.url ?: lastUrl
        lastUrl = current
        val landed = current?.let { runCatching { Uri.parse(it).host }.getOrNull() }
        return landed != null && landed.equals(host, ignoreCase = true)
    }

    override suspend fun fetch(path: String): String? = unavailable(path)

    override suspend fun post(path: String, form: Map<String, String>): String? =
        unavailable(path + form.size)

    /** 骨架不发请求。未 attach 与尚未接入 JS fetch 都返回 null。 */
    private fun unavailable(ignored: Any?): String? {
        if (webView == null || ignored == null) return null
        return null
    }
}
