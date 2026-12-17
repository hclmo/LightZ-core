package com.lightz.core.android.web

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.resume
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
    private var servicePrefix: String? = null

    fun attach(webView: android.webkit.WebView, prefix: String) {
        this.webView = webView
        lastUrl = webView.url
        servicePrefix = prefix
    }

    fun detach() {
        webView = null
        lastUrl = null
        servicePrefix = null
    }

    override fun landedOnHost(host: String): Boolean {
        val current = webView?.url?.takeIf { it == lastUrl }
        val landed = current?.let { runCatching { Uri.parse(it).host }.getOrNull() }
        return landed != null && landed.equals(host, ignoreCase = true)
    }

    override suspend fun fetch(path: String): String? = request(path, null)

    override suspend fun post(path: String, form: Map<String, String>): String? =
        request(path, form)

    private suspend fun request(path: String, form: Map<String, String>?): String? = withContext(Dispatchers.Main.immediate) {
        val view = webView ?: return@withContext null
        val prefix = servicePrefix ?: return@withContext null
        val attached = lastUrl ?: return@withContext null
        if (view.url != attached || !path.startsWith('/') || path.startsWith("//") ||
            '\\' in path || '#' in path || path.substringBefore('?').split('/').any { it == ".." || it == "." || '%' in it }) {
            return@withContext null
        }
        val key = "lightz_${UUID.randomUUID().toString().replace("-", "") }"
        val property = "window[${JSONObject.quote(key)}]"
        val target = JSONObject.quote(prefix + path)
        val method = if (form == null) "GET" else "POST"
        val body = if (form == null) "" else ",body:new URLSearchParams(${JSONObject(form).toString()})"
        val start = """
            (() => {
              const result = { ready: false, text: null };
              $property = result;
              fetch($target, { method: '$method', mode: 'same-origin', redirect: 'follow',
                credentials: 'same-origin', cache: 'no-store'$body })
                .then(async response => {
                  if (!response.ok || !response.body) return;
                  const reader = response.body.getReader();
                  const charset = (response.headers.get('content-type') || '').match(/charset\s*=\s*([\w-]+)/i);
                  const decoder = new TextDecoder(charset ? charset[1] : 'utf-8');
                  let size = 0;
                  let text = '';
                  while (true) {
                    const chunk = await reader.read();
                    if (chunk.done) break;
                    size += chunk.value.length;
                    if (size > 786432) { await reader.cancel(); return; }
                    text += decoder.decode(chunk.value, { stream: true });
                  }
                  result.text = text + decoder.decode();
                }).catch(() => {}).finally(() => { result.ready = true; });
            })();
        """.trimIndent()
        try {
            withTimeoutOrNull(15_000) {
                view.evaluate(start)
                while (webView === view && view.url == attached) {
                    val result = view.evaluate("$property && $property.ready ? JSON.stringify($property.text) : null")
                    if (result != "null" && result != null) {
                        val encoded = Json.decodeFromString<String>(result)
                        return@withTimeoutOrNull Json.decodeFromString<String?>(encoded)
                    }
                    delay(200)
                }
                null
            }
        } finally {
            if (webView === view && view.url == attached) view.evaluateJavascript("delete $property", null)
        }
    }

    private suspend fun android.webkit.WebView.evaluate(script: String): String? =
        suspendCancellableCoroutine { continuation ->
            evaluateJavascript(script) { value -> if (continuation.isActive) continuation.resume(value) }
        }
}
