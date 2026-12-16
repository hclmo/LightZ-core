package com.lightz.core.qingguo

/**
 * 青果账密登录参数组装。
 *
 * 步骤对齐 ZZULIpocket 083df79 `QingguoClient.login`（MIT）：
 * password = md5(md5(pwd) + md5(""))，username = base64(账号;;sessionid)，
 * token = md5(md5(params) + md5(nowtime))，params = base64(KingoDes.strEnc(params, deskey))。
 */
object QingguoLoginCodec {

    data class Payload(
        val params: String,
        val token: String,
        val timestamp: String,
        val desKey: String,
        val sessionId: String,
    )

    fun sessionIdOf(loginPage: String): String? =
        Regex("var\\s+_sessionid\\s*=\\s*\"([A-F0-9]+)\"").find(loginPage)?.groupValues?.get(1)

    fun build(
        account: String,
        password: String,
        sessionId: String,
        desKey: String,
        nowTime: String,
    ): Payload {
        val pwd = md5(md5(password) + md5(""))
        val user = encodeBase64("$account;;$sessionId".encodeToByteArray())
        val expression = password.fold(0) { acc, ch ->
            acc or when {
                ch.isDigit() -> 8
                ch in 'a'..'z' -> 4
                ch in 'A'..'Z' -> 2
                else -> 1
            }
        }
        val userZh = if (password.lowercase().contains(account.lowercase())) 1 else 0
        val policy = if (password.length >= 6 && password != account) 1 else 0
        val params = buildString {
            append("_u=").append(user)
            append("&_p=").append(pwd)
            append("&randnumber=")
            append("&isPasswordPolicy=").append(policy)
            append("&txt_mm_expression=").append(expression)
            append("&txt_mm_length=").append(password.length)
            append("&txt_mm_userzh=").append(userZh)
            append("&hid_flag=1&hidlag=1&hid_dxyzm=")
        }
        val token = md5(md5(params) + md5(nowTime))
        return Payload(
            params = KingoDes.encrypt(params, desKey),
            token = token,
            timestamp = nowTime,
            desKey = desKey,
            sessionId = sessionId,
        )
    }

    fun looksLikeLogin(html: String): Boolean =
        (html.contains("name=\"username\"") && html.contains("logon.action")) ||
            (html.contains("_sessionid") && html.contains("cas/login")) ||
            html.contains("凭证已失效") ||
            (html.contains("请重新登录") && html.length < 2000)

    fun statusOf(json: String): String? =
        Regex("\"status\"\\s*:\\s*\"?(\\d+)\"?").find(json)?.groupValues?.get(1)

    fun messageOf(json: String): String =
        Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1).orEmpty()

    fun resultUrlOf(json: String): String? =
        Regex("\"result\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)

    fun md5(text: String): String = Md5.md5(text)

    private fun encodeBase64(data: ByteArray): String = KingoDes.encodeBase64(data)
}
