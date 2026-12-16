package com.lightz.core.android.net

import android.util.Base64
import com.lightz.core.access.RsaLogin
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

/**
 * Android/JVM 上的 RSA/PKCS1 加密。
 *
 * commonMain 的 [RsaLogin] 只做字符串包装；真正加密放在这里，避免 KMP 公共模块依赖
 * `javax.crypto`。不记录明文、密文或 PEM。
 */
object RsaEncryptor {

    private const val TRANSFORMATION = "RSA/ECB/PKCS1Padding"

    fun parsePem(pem: String): RSAPublicKey {
        val body = RsaLogin.stripPem(pem)
        val der = Base64.decode(body, Base64.DEFAULT)
        val spec = X509EncodedKeySpec(der)
        return KeyFactory.getInstance("RSA").generatePublic(spec) as RSAPublicKey
    }

    /** 加密并加上 `__RSA__` 前缀。调用方不要把返回值或 [plain] 写入日志。 */
    fun encryptPkcs1(plain: String, publicKey: RSAPublicKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val base64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return RsaLogin.wrap(base64)
    }
}
