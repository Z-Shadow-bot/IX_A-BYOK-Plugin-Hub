// 这个仓库是一个可以直接构建的最小工程：只含插件契约（:sdk）和最小示例。
//
//   ./gradlew :samples:hello-plugin:assembleDebug
//
// 你自己的插件放进来时，在下面 include(":plugins:xxx") 并新建同名目录。

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "IX"

include(":sdk")
include(":samples:hello-plugin")

// include(":plugins:myplugin")
