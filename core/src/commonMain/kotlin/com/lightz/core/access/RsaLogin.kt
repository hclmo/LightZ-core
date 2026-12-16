package com.lightz.core.access

/**
 * 统一认证密码参数的纯字符串包装。
 *
 * 学校登录接口要求密文带 `__RSA__` 前缀。真正的 RSA/PKCS1 加密依赖
 * `java.security` / `javax.crypto`，只放在 `core-android` 的 `RsaEncryptor`。
 * commonMain 不调用这些平台 API，这里只拼接前缀、去掉 PEM 头尾和空白。
 */
object RsaLogin {

    const val PREFIX = "__RSA__"

    /** 把已经算好的 Base64 密文包成登录参数。不接触明文。 */
    fun wrap(base64Cipher: String): String = PREFIX + base64Cipher

    /**
     * 去掉 PEM 的 BEGIN/END 行和全部空白，留下 Base64 正文。
     * 同时接受 `PUBLIC KEY` 与 `RSA PUBLIC KEY` 两种头。
     */
    fun stripPem(pem: String): String {
        val withoutHeaders = pem
            .replace(Regex("-----BEGIN [A-Z ]+-----"), "")
            .replace(Regex("-----END [A-Z ]+-----"), "")
        return withoutHeaders.filterNot(Char::isWhitespace)
    }
}
