package com.lightz.core.android.net

import com.lightz.core.storage.NetworkClient
import com.lightz.core.storage.NetworkResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** OkHttp 适配。不记录请求体，避免把密码或票据写进日志。阻塞调用放到 IO 线程。 */
class OkHttpNetworkClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build(),
) : NetworkClient {
    override suspend fun get(url: String, headers: Map<String, String>): NetworkResponse =
        withContext(Dispatchers.IO) { execute(Request.Builder().url(url).get(), headers) }

    override suspend fun post(url: String, body: String, headers: Map<String, String>): NetworkResponse {
        val type = headers["Content-Type"] ?: "application/x-www-form-urlencoded"
        return withContext(Dispatchers.IO) {
            execute(Request.Builder().url(url).post(body.toRequestBody(type.toMediaType())), headers)
        }
    }

    private fun execute(builder: Request.Builder, headers: Map<String, String>): NetworkResponse {
        headers.forEach { (name, value) ->
            if (!name.equals("Content-Type", true)) builder.header(name, value)
        }
        client.newCall(builder.build()).execute().use { response ->
            val headerMap = linkedMapOf<String, String>()
            response.headers.forEach { headerMap[it.first] = it.second }
            val cookies = response.headers("Set-Cookie")
            if (cookies.isNotEmpty()) headerMap["Set-Cookie"] = cookies.joinToString("\n")
            response.header("Location")?.let { headerMap["Location"] = it }
            headerMap["X-Final-Url"] = response.request.url.toString()
            return NetworkResponse(response.code, response.body?.string().orEmpty(), headerMap)
        }
    }
}
