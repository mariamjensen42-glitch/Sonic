plugins {
    alias(libs.plugins.sonic.android.library)
    alias(libs.plugins.sonic.android.hilt)
}

android {
    namespace = "com.cycling.core.player"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    // 播放器要实现 PlayerRepository、读播放事件、存播放状态，还要取在线取链的结果。
    api(project(":core:database"))
    api(project(":core:datastore"))
    api(project(":core:online"))

    api(libs.androidx.media3.exoplayer)
    api(libs.androidx.media3.session)
    implementation(libs.androidx.media3.datasource)

    implementation(libs.timber)

    testImplementation(libs.mockk)
}
