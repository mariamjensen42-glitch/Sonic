import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Hilt 叠加插件：KSP 处理器 + 运行时。调用方仍需 apply `sonic.android.library`。 */
class AndroidHiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.google.devtools.ksp")
        pluginManager.apply("com.google.dagger.hilt.android")

        dependencies {
            add("implementation", libs.findLibrary("androidx-hilt-android").get())
            add("ksp", libs.findLibrary("androidx-hilt-compiler").get())
        }
    }
}
