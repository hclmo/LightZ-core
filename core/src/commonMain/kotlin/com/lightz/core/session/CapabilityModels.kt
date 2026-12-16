package com.lightz.core.session

enum class AcademicTrack {
    UNDERGRAD,
    NOT_UNDERGRAD,
    UNKNOWN,
    ;

    companion object {
        fun fromUndergradProbe(httpStatus: Int): AcademicTrack = when {
            httpStatus in 200..299 -> UNDERGRAD
            httpStatus == 401 || httpStatus == 403 -> NOT_UNDERGRAD
            else -> UNKNOWN
        }
    }
}
