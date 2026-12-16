package com.lightz.core.access

/** WebVPN 统一认证的状态机。 */
enum class WebVpnState {
    IDLE,
    WAITING_USER,
    REDIRECTING,
    AUTHENTICATED,
    EAS_READY,
    EXPIRED,
    FAILED,
}

data class WebVpnStep(
    val name: String,
    val description: String,
    val required: Boolean = true,
)

object WebVpnFlow {

    val LOGIN_URL_SUFFIX = "/login?cas_login=true"
    val PORTAL_HOME_KEYWORD = "homes.action"
    val EAS_KEYWORDS = listOf("本科生教务管理", "教务系统", "教务")
    val GRADE_KEYWORDS = listOf("学业成绩", "查看成绩", "成绩")

    fun steps(target: String): List<WebVpnStep> = listOf(
        WebVpnStep("打开 WebVPN 登录页", "加载 $LOGIN_URL_SUFFIX"),
        WebVpnStep("完成统一认证", "扫码或账号密码登录"),
        WebVpnStep("回到门户", "等待 $PORTAL_HOME_KEYWORD"),
        WebVpnStep("打开教务系统", "从门户进入「${EAS_KEYWORDS.first()}」"),
        WebVpnStep("打开目标服务", "进入「$target」"),
    )

    fun isPortalHome(url: String?): Boolean = url?.contains(PORTAL_HOME_KEYWORD) == true

    fun isLoginPage(url: String?): Boolean {
        if (url == null) return true
        val last = url.substringAfterLast('/').lowercase()
        return last.startsWith("login")
    }

    fun inferState(url: String?): WebVpnState = when {
        url == null -> WebVpnState.IDLE
        isPortalHome(url) -> WebVpnState.AUTHENTICATED
        isLoginPage(url) -> WebVpnState.WAITING_USER
        else -> WebVpnState.REDIRECTING
    }
}
