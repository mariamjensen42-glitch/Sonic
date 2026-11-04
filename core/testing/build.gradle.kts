plugins {
    // 测试替身（TestDispatcherRule）放 main：各模块用 testImplementation(project(":core:testing")) 取。
    alias(libs.plugins.sonic.jvm.library)
}

dependencies {
    // dispatcher 切换本身就要用到 coroutines-test 的 setMain / resetMain，必须 api 暴露给调用方。
    api(libs.kotlinx.coroutines.test)
}
