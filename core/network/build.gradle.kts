plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
    // dto/ 与 qqmusic/ 下的数据类都是 @Serializable，需要编译器生成 serializer。
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.cycling.core.network"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    // QQMusicSessionProvider 读登录态走 :core:datastore 的 QQMusicSessionStore。
    implementation(project(":core:datastore"))

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)

    testImplementation(libs.mockk)
}
