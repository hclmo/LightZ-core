package com.lightz.core.access

enum class AccessRoute {
    CAMPUS,
    WEBVPN,
}

enum class AccessMode {
    AUTO,
    DIRECT,
    WEBVPN,
}

enum class ServiceCapability {
    UNVERIFIED,
    UNAVAILABLE,
    WEB_ONLY,
    NEEDS_AUTHORIZATION,
    READY,
}

data class ServiceAccess(
    val service: String,
    val route: AccessRoute,
    val capability: ServiceCapability,
    val officialEntry: String? = null,
)

object AccessPolicy {
    fun defaultRoute(mode: AccessMode, campusAvailable: Boolean?): AccessRoute = when (mode) {
        AccessMode.DIRECT -> AccessRoute.CAMPUS
        AccessMode.WEBVPN -> AccessRoute.WEBVPN
        AccessMode.AUTO -> if (campusAvailable == true) AccessRoute.CAMPUS else AccessRoute.WEBVPN
    }

    fun resolveMode(mode: AccessMode): String = when (mode) {
        AccessMode.AUTO -> "自动选择"
        AccessMode.DIRECT -> "校园网直连"
        AccessMode.WEBVPN -> "WebVPN"
    }
}
