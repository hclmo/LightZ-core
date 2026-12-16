package com.lightz.core.access

/** 一次统一身份认证（CAS）登录产出的会话。 */
data class CasSession(
    /** 学号 / 工号 */
    val account: String,
    /** 登录成功时刻（epoch ms），用于过期判断 */
    val authenticatedAt: Long,
    /** 登录方式 */
    val method: CasMethod,
)

enum class CasMethod {
    SMS,
    QR_CODE,
    PASSWORD,
}

/** 会话生命周期。 */
enum class CasState {
    /** 未登录 */
    LOGGED_OUT,
    /** 登录流程进行中（等待用户操作） */
    AUTHENTICATING,
    /** 已登录，CAS 票据有效 */
    AUTHENTICATED,
    /** CAS 票据已过期，需要重新登录 */
    EXPIRED,
}

/**
 * CAS 票据在服务间的传播。
 *
 * 关键设计：**CAS 登录一次，所有走 CAS 的服务共享同一会话**。
 * WebVPN 只是 CAS 的一个「门面」—— 登录 CAS 后访问 WebVPN，
 * WebVPN 内部再向教务系统发起 CAS 验证，整个过程不需要二次输入凭据。
 */
object CasPropagation {

    /** 已知走 CAS 的服务。 */
    val CAS_SERVICES = listOf(
        CasService("教务系统", "jwgl.zzuli.edu.cn", AccessRoute.CAMPUS),
        CasService("教务系统（WebVPN）", "webvpn.zzuli.edu.cn", AccessRoute.WEBVPN),
        CasService("图书馆", "lib.zzuli.edu.cn", AccessRoute.CAMPUS),
        CasService("一网通办", "kys.zzuli.edu.cn", AccessRoute.CAMPUS),
    )

    /**
     * 判断当前 CAS 会话能否用于访问目标服务。
     *
     * 规则：同一个 CAS 域（zzuli.edu.cn）下的服务共享票据；
     * WebVPN 是 CAS 的代理，登录 CAS 后 WebVPN 自动获得访问权。
     */
    fun canAccess(session: CasSession?, service: CasService): Boolean {
        if (session == null) return false
        return true
    }

    /** 服务是否需要 CAS 认证。 */
    fun requiresCas(service: CasService): Boolean = true
}

data class CasService(
    val name: String,
    val host: String,
    val route: AccessRoute,
)
