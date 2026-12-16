package com.lightz.core.access

object LoginInput {

    const val MAX_RSA_BYTES = 200

    sealed class Issue {
        abstract val message: String
        open val fixableByWidening: Boolean = false

        object FullWidth : Issue() {
            override val message =
                "检测到全角字符（输入法处于中文/全角状态时打出来的）。统一认证只认半角，" +
                    "请切到英文输入法重输，或点下面的「转为半角」"
            override val fixableByWidening = true
        }

        object NonAscii : Issue() {
            override val message =
                "检测到中文或其他非英文字符。统一认证只接受英文、数字和半角符号；" +
                    "可能是输入法自动联想/自动纠正带进来的，请逐字核对"
        }

        class TooLong(val bytes: Int) : Issue() {
            override val message =
                "输入过长（$bytes 字节，认证接口单次上限 $MAX_RSA_BYTES 字节）。" +
                    "请检查是否粘贴了多余内容"
        }
    }

    fun inspect(text: String): Issue? {
        if (text.isEmpty()) return null
        val bytes = text.encodeToByteArray().size
        if (bytes > MAX_RSA_BYTES) return Issue.TooLong(bytes)
        var hasNonAscii = false
        for (ch in text) {
            if (isFullWidthAscii(ch)) return Issue.FullWidth
            if (ch.code > 0x7F) hasNonAscii = true
        }
        return if (hasNonAscii) Issue.NonAscii else null
    }

    private fun isFullWidthAscii(ch: Char): Boolean =
        ch.code in 0xFF01..0xFF5E || ch.code == 0x3000

    fun toHalfWidth(text: String): String = buildString {
        text.forEach { ch ->
            when (val code = ch.code) {
                0x3000 -> append(' ')
                in 0xFF01..0xFF5E -> append((code - 0xFEE0).toChar())
                else -> append(ch)
            }
        }
    }

    fun friendlySmsError(raw: String): String? =
        if (SMS_FREQUENT.containsMatchIn(raw)) "发送太频繁了，请等 1 分钟后再点「重新发送」" else null

    fun cooldownLeftSec(sentAtMillis: Long?, nowMillis: Long, cooldownSec: Int): Int {
        if (sentAtMillis == null || cooldownSec <= 0) return 0
        val elapsed = (nowMillis - sentAtMillis) / 1000
        return (cooldownSec - elapsed).coerceIn(0, cooldownSec.toLong()).toInt()
    }

    private val SMS_FREQUENT = Regex("频繁|频率|过多|稍后再试|限流|too\\s*many|rate\\s*limit", RegexOption.IGNORE_CASE)
}
