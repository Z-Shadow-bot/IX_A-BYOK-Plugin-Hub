// IX 插件契约模块（dev.ix.sdk）
//
// 用法：把整个 sdk/ 目录放进你的工程根目录，在 settings.gradle.kts 里 include(":sdk")，
// 然后在插件模块里写 compileOnly(project(":sdk"))。
//
// 注意：这里的版本号必须与 IX 团队发布的基线一致（AGP 8.13.0 / Kotlin 2.2.20 /
// compileSdk 36 / JDK 17）。不一致时容易出现编译期全绿、运行期 NoClassDefFoundError。
// 这个模块只提供接口，不带任何实现；实现由宿主在运行时提供。

plugins {
    id("com.android.library") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.20"
}

android {
    namespace = "dev.ix.sdk"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Flow 出现在 SDK 的公开签名里，插件侧必须能看到，因此用 api 而非 implementation
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // IxHost 暴露了 ActivityResultRegistry，插件侧要能发文件选择请求，
    // 所以 activity 也必须是 api 而不是 implementation
    api("androidx.activity:activity-ktx:1.11.0")
}
