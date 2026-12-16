package com.lightz.core.sync

/**
 * 统一失败类型。对齐 ZZULIpocket 083df79 `core/AppError`（MIT）。
 *
 * 界面要给完全不同的提示，所以刻意拆开：
 *  - [ReLoginRequired]：令牌彻底失效 → 引导重新登录
 *  - [MfaRequired]    ：需要短信验证码 → 弹验证码输入
 *  - [Network]        ：网络问题 → 提示数据截至某时刻，而不是当成业务失败
 *  - [Parse]          ：接口结构变了 → 记日志，提示数据格式异常
 *  - [Server]         ：服务端明确返回业务错误
 *  - [BadCredentials] ：账号或密码错误
 *
 * 消息只使用固定中文，不拼接真实账号、学号或密码。
 */
sealed class CoreError(message: String, cause: Throwable? = null) : Exception(message, cause) {

    /** 需要用户重新登录（令牌失效且无法自动刷新）。 */
    class ReLoginRequired(message: String = "登录已失效，请重新登录") : CoreError(message)

    /**
     * 需要短信验证码才能继续登录。
     *
     * [state]、[gid]、[attestBaseUrl] 是认证流程回传的挑战参数，不是账号明文。
     */
    class MfaRequired(
        val state: String,
        val gid: String,
        val attestBaseUrl: String,
    ) : CoreError("需要短信验证码")

    /** 网络不可达或超时。 */
    class Network(message: String = "网络不可用，请检查连接后重试", cause: Throwable? = null) :
        CoreError(message, cause)

    /** 接口返回的结构和预期不符。 */
    class Parse(message: String = "数据格式异常，暂不更新", cause: Throwable? = null) :
        CoreError(message, cause)

    /** 服务端明确返回业务错误（code 非成功）。 */
    class Server(val code: Int, message: String) : CoreError(message)

    /** 账号或密码错误。不回显具体账号。 */
    class BadCredentials(message: String = "学号或密码错误") : CoreError(message)
}
