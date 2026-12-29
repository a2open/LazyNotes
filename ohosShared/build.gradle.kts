// 鸿蒙构建不加载 Android、Room Gradle 插件或 SKIE。
plugins {
    alias(libs.plugins.ohos.multiplatform) apply false
    alias(libs.plugins.ohos.serialization) apply false
    alias(libs.plugins.ohos.interop) apply false
}
