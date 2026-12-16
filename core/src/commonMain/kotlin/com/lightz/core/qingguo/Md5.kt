package com.lightz.core.qingguo

/** RFC 1321 MD5，commonMain 可单测，不依赖 java.security。 */
object Md5 {
    fun md5(text: String): String = digest(text.encodeToByteArray()).toHex()

    private fun digest(message: ByteArray): ByteArray {
        val padded = pad(message)
        var a = 0x67452301
        var b = 0xefcdab89.toInt()
        var c = 0x98badcfe.toInt()
        var d = 0x10325476
        var offset = 0
        while (offset < padded.size) {
            val x = IntArray(16) { i ->
                val j = offset + i * 4
                (padded[j].toInt() and 0xff) or
                    ((padded[j + 1].toInt() and 0xff) shl 8) or
                    ((padded[j + 2].toInt() and 0xff) shl 16) or
                    ((padded[j + 3].toInt() and 0xff) shl 24)
            }
            val aa = a
            val bb = b
            val cc = c
            val dd = d
            a = ff(a, b, c, d, x[0], 7, 0xd76aa478.toInt())
            d = ff(d, a, b, c, x[1], 12, 0xe8c7b756.toInt())
            c = ff(c, d, a, b, x[2], 17, 0x242070db)
            b = ff(b, c, d, a, x[3], 22, 0xc1bdceee.toInt())
            a = ff(a, b, c, d, x[4], 7, 0xf57c0faf.toInt())
            d = ff(d, a, b, c, x[5], 12, 0x4787c62a)
            c = ff(c, d, a, b, x[6], 17, 0xa8304613.toInt())
            b = ff(b, c, d, a, x[7], 22, 0xfd469501.toInt())
            a = ff(a, b, c, d, x[8], 7, 0x698098d8)
            d = ff(d, a, b, c, x[9], 12, 0x8b44f7af.toInt())
            c = ff(c, d, a, b, x[10], 17, 0xffff5bb1.toInt())
            b = ff(b, c, d, a, x[11], 22, 0x895cd7be.toInt())
            a = ff(a, b, c, d, x[12], 7, 0x6b901122)
            d = ff(d, a, b, c, x[13], 12, 0xfd987193.toInt())
            c = ff(c, d, a, b, x[14], 17, 0xa679438e.toInt())
            b = ff(b, c, d, a, x[15], 22, 0x49b40821)
            a = gg(a, b, c, d, x[1], 5, 0xf61e2562.toInt())
            d = gg(d, a, b, c, x[6], 9, 0xc040b340.toInt())
            c = gg(c, d, a, b, x[11], 14, 0x265e5a51)
            b = gg(b, c, d, a, x[0], 20, 0xe9b6c7aa.toInt())
            a = gg(a, b, c, d, x[5], 5, 0xd62f105d.toInt())
            d = gg(d, a, b, c, x[10], 9, 0x02441453)
            c = gg(c, d, a, b, x[15], 14, 0xd8a1e681.toInt())
            b = gg(b, c, d, a, x[4], 20, 0xe7d3fbc8.toInt())
            a = gg(a, b, c, d, x[9], 5, 0x21e1cde6)
            d = gg(d, a, b, c, x[14], 9, 0xc33707d6.toInt())
            c = gg(c, d, a, b, x[3], 14, 0xf4d50d87.toInt())
            b = gg(b, c, d, a, x[8], 20, 0x455a14ed)
            a = gg(a, b, c, d, x[13], 5, 0xa9e3e905.toInt())
            d = gg(d, a, b, c, x[2], 9, 0xfcefa3f8.toInt())
            c = gg(c, d, a, b, x[7], 14, 0x676f02d9)
            b = gg(b, c, d, a, x[12], 20, 0x8d2a4c8a.toInt())
            a = hh(a, b, c, d, x[5], 4, 0xfffa3942.toInt())
            d = hh(d, a, b, c, x[8], 11, 0x8771f681.toInt())
            c = hh(c, d, a, b, x[11], 16, 0x6d9d6122)
            b = hh(b, c, d, a, x[14], 23, 0xfde5380c.toInt())
            a = hh(a, b, c, d, x[1], 4, 0xa4beea44.toInt())
            d = hh(d, a, b, c, x[4], 11, 0x4bdecfa9)
            c = hh(c, d, a, b, x[7], 16, 0xf6bb4b60.toInt())
            b = hh(b, c, d, a, x[10], 23, 0xbebfbc70.toInt())
            a = hh(a, b, c, d, x[13], 4, 0x289b7ec6)
            d = hh(d, a, b, c, x[0], 11, 0xeaa127fa.toInt())
            c = hh(c, d, a, b, x[3], 16, 0xd4ef3085.toInt())
            b = hh(b, c, d, a, x[6], 23, 0x04881d05)
            a = hh(a, b, c, d, x[9], 4, 0xd9d4d039.toInt())
            d = hh(d, a, b, c, x[12], 11, 0xe6db99e5.toInt())
            c = hh(c, d, a, b, x[15], 16, 0x1fa27cf8)
            b = hh(b, c, d, a, x[2], 23, 0xc4ac5665.toInt())
            a = ii(a, b, c, d, x[0], 6, 0xf4292244.toInt())
            d = ii(d, a, b, c, x[7], 10, 0x432aff97)
            c = ii(c, d, a, b, x[14], 15, 0xab9423a7.toInt())
            b = ii(b, c, d, a, x[5], 21, 0xfc93a039.toInt())
            a = ii(a, b, c, d, x[12], 6, 0x655b59c3)
            d = ii(d, a, b, c, x[3], 10, 0x8f0ccc92.toInt())
            c = ii(c, d, a, b, x[10], 15, 0xffeff47d.toInt())
            b = ii(b, c, d, a, x[1], 21, 0x85845dd1.toInt())
            a = ii(a, b, c, d, x[8], 6, 0x6fa87e4f)
            d = ii(d, a, b, c, x[15], 10, 0xfe2ce6e0.toInt())
            c = ii(c, d, a, b, x[6], 15, 0xa3014314.toInt())
            b = ii(b, c, d, a, x[13], 21, 0x4e0811a1)
            a = ii(a, b, c, d, x[4], 6, 0xf7537e82.toInt())
            d = ii(d, a, b, c, x[11], 10, 0xbd3af235.toInt())
            c = ii(c, d, a, b, x[2], 15, 0x2ad7d2bb)
            b = ii(b, c, d, a, x[9], 21, 0xeb86d391.toInt())
            a += aa
            b += bb
            c += cc
            d += dd
            offset += 64
        }
        return le(a) + le(b) + le(c) + le(d)
    }

    private fun pad(message: ByteArray): ByteArray {
        val bitLen = message.size.toLong() * 8
        var size = message.size + 1
        while (size % 64 != 56) size++
        val out = ByteArray(size + 8)
        message.copyInto(out)
        out[message.size] = 0x80.toByte()
        for (i in 0 until 8) out[size + i] = ((bitLen ushr (8 * i)) and 0xff).toByte()
        return out
    }

    private fun ff(a: Int, b: Int, c: Int, d: Int, x: Int, s: Int, ac: Int): Int =
        b + (a + ((b and c) or (b.inv() and d)) + x + ac).rotateLeft(s)

    private fun gg(a: Int, b: Int, c: Int, d: Int, x: Int, s: Int, ac: Int): Int =
        b + (a + ((b and d) or (c and d.inv())) + x + ac).rotateLeft(s)

    private fun hh(a: Int, b: Int, c: Int, d: Int, x: Int, s: Int, ac: Int): Int =
        b + (a + (b xor c xor d) + x + ac).rotateLeft(s)

    private fun ii(a: Int, b: Int, c: Int, d: Int, x: Int, s: Int, ac: Int): Int =
        b + (a + (c xor (b or d.inv())) + x + ac).rotateLeft(s)

    private fun Int.rotateLeft(bits: Int): Int = (this shl bits) or (this ushr (32 - bits))

    private fun le(value: Int) = byteArrayOf(
        (value and 0xff).toByte(),
        ((value ushr 8) and 0xff).toByte(),
        ((value ushr 16) and 0xff).toByte(),
        ((value ushr 24) and 0xff).toByte(),
    )

    private fun ByteArray.toHex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}
