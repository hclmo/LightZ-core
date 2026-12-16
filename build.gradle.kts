plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
allprojects {
    group = "com.lightz.core"
    version = "0.1.0-dev.1"
}
