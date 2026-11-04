import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.project

/**
 * feature:*:impl 模块的基线：Compose + Hilt + Navigation 3 + 所有 feature 都要的 core 依赖。
 *
 * 依赖方向按 skill 的模块规则收口：
 * impl → 自己的 api、其他 feature 的 api、core:*；impl 之间互不依赖。
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("sonic.android.library")
        pluginManager.apply("sonic.android.compose")
        pluginManager.apply("sonic.android.hilt")

        dependencies {
            add("implementation", project(":core:model"))
            add("implementation", project(":data"))
            add("implementation", project(":core:ui"))
            add("implementation", project(":core:designsystem"))
            // 每个 feature 都要构造 NavKey / 读 Navigator。
            add("implementation", project(":core:navigation"))

            add("implementation", libs.findLibrary("androidx-navigation3-runtime").get())
            add("implementation", libs.findLibrary("androidx-navigation3-ui").get())
            add("implementation", libs.findLibrary("androidx-lifecycle-viewmodel-navigation3").get())
            add("implementation", libs.findLibrary("androidx-hilt-navigation-compose").get())

            // feature 页面的日志统一走 Timber（和 core / data 层一致），逐个模块单独加容易漏。
            add("implementation", libs.findLibrary("timber").get())

            add("testImplementation", project(":core:testing"))
            add("testImplementation", libs.findLibrary("mockk").get())
        }
    }
}
