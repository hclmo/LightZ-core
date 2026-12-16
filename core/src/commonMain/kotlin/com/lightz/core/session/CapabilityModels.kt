package com.lightz.core.session

/**
 * 学籍层次探测结果。401/403 只表示本科教务拒绝，不能据此写成研究生身份。
 * 网络失败保持 UNKNOWN。
 */
enum class AcademicTrack {
    UNDERGRAD,
    NOT_UNDERGRAD,
    UNKNOWN,
    ;

    companion object {
        fun fromUndergradProbe(httpStatus: Int, identity: String? = null): AcademicTrack = when {
            httpStatus in 200..299 -> UNDERGRAD
            httpStatus == 401 || httpStatus == 403 -> NOT_UNDERGRAD
            else -> UNKNOWN
        }
    }
}
