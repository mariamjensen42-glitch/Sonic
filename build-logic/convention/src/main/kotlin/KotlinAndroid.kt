import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType

/** 所有模块共用的一组 SDK 常量。改版本只改这里。 */
internal object SonicSdk {
    const val COMPILE_SDK = 37

    /**
     * compileSdk 的 minor 版本。37 只有带点的平台目录（android-37.0 / 37.1 / 37.2），
     * 不写 minor 解析不到已安装的平台；AGP 9 的 DSL 用 compileSdkMinor 表达。
     */
    const val COMPILE_SDK_MINOR = 1
    const val MIN_SDK = 30
    const val TARGET_SDK = 36
}

/** 在约定插件里取版本目录，等价于 build 脚本里生成的 `libs` 访问器。 */
internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.version(alias: String): String =
    findVersion(alias).get().requiredVersion

/**
 * Android 库模块的公共 Android 配置。
 * namespace 各模块不同，留在各自的 build 脚本里；这里只统一编译器/平台/Java 版本。
 */
internal fun Project.configureAndroidLibrary() {
    extensions.configure<LibraryExtension> {
        compileSdk = SonicSdk.COMPILE_SDK
        compileSdkMinor = SonicSdk.COMPILE_SDK_MINOR
        defaultConfig.minSdk = SonicSdk.MIN_SDK
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
        buildTypes {
            // 库模块不混淆：R8 只在 :app 跑一次，库里的 minify 配置没有意义还拖慢构建。
            getByName("release").isMinifyEnabled = false
        }
    }
}
