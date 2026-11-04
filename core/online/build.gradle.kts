plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
    // OnlineStore 的插件清单是 @Serializable 数据类。
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cycling.core.online"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    // 取链、在线搜索都要打 QQ 音乐接口，且 QRC 解码器住在 :core:network。
    api(project(":core:network"))

    // LX 音源脚本运行时：QuickJS 在应用内跑用户导入的 JS（AAR 自带 libquickjs.so）。
    implementation(libs.quickjs.android)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.timber)
}
