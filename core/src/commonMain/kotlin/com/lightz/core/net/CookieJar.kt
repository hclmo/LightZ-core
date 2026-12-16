package com.lightz.core.net

/** 按 host 分组的内存 Cookie。CAS 与教务同名不同域，必须分开存。 */
class MemoryCookieJar {
    private val store = mutableMapOf<String, MutableMap<String, String>>()

    fun save(host: String, name: String, value: String) {
        store.getOrPut(host) { linkedMapOf() }[name] = value
    }

    fun saveHeader(host: String, setCookie: String) {
        val first = setCookie.substringBefore(';')
        val index = first.indexOf('=')
        if (index > 0) save(host, first.substring(0, index).trim(), first.substring(index + 1).trim())
    }

    fun headerFor(host: String): String =
        store[host].orEmpty().entries.joinToString("; ") { "${it.key}=${it.value}" }

    fun names(host: String): Set<String> = store[host].orEmpty().keys.toSet()

    fun has(host: String, name: String): Boolean = store[host]?.containsKey(name) == true

    fun clear() = store.clear()

    fun clear(host: String) {
        store.remove(host)
    }
}
