pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Sonic"

// 构建约定插件（build-logic/convention）作为 included build：
// 它自己的 settings 声明仓库和 libs 版本目录，与根工程互不干扰。
includeBuild("build-logic")

include(":app")
include(":core:model")
include(":core:domain")
include(":core:database")
include(":core:datastore")
include(":core:network")
include(":core:online")
include(":core:player")
include(":core:lyrics")
include(":core:designsystem")
include(":core:ui")
include(":core:navigation")
include(":core:testing")
include(":data")
include(":feature:account")
include(":feature:ai")
include(":feature:albumdetail")
include(":feature:albums")
include(":feature:artistdetail")
include(":feature:artists")
include(":feature:download")
include(":feature:equalizer")
include(":feature:folder")
include(":feature:home")
include(":feature:leaderboard")
include(":feature:mymusic")
include(":feature:onlinesources")
include(":feature:player")
include(":feature:playlistdetail")
include(":feature:scrape")
include(":feature:search")
include(":feature:settings")
include(":feature:songdetail")
include(":feature:songs")
include(":feature:square")
include(":feature:stats")
include(":feature:widget")
include(":benchmark")
