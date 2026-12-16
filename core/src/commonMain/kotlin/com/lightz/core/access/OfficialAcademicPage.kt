package com.lightz.core.access

import com.lightz.core.school.SchoolProfile

class OfficialAcademicPage internal constructor(val entry: String, val allowedHosts: Set<String>, val serviceHost: String) {
    fun academicPrefix(host: String?, path: String): String? {
        if (host != serviceHost) return null
        val academicPath = Regex("/(?:student|frame)/[^/]+$").find(path) ?: return null
        val prefix = path.substring(0, academicPath.range.first)
        return if (serviceHost == SchoolProfile.JWGL_BASE.removePrefix("https://")) {
            prefix.takeIf { it.isEmpty() }
        } else {
            prefix.takeIf { Regex("/[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*").matches(it) }
        }
    }
}

fun AccessRoute.officialAcademicPage(): OfficialAcademicPage {
    val casHost = SchoolProfile.SSO_BASE.removePrefix("https://")
    val serviceHost = when (this) {
        AccessRoute.CAMPUS -> SchoolProfile.JWGL_BASE
        AccessRoute.WEBVPN -> SchoolProfile.WEBVPN_BASE
    }.removePrefix("https://")
    return OfficialAcademicPage(CasTicketReuse.entryFor(this), setOf(casHost, serviceHost), serviceHost)
}
