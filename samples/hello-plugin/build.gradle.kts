// 最小示例插件的构建脚本。
//
// 三条必须记住的：
// 1. SDK 只能 compileOnly —— 写成 implementation 会打出第二份 dev.ix.sdk，运行期冲突。
// 2. applicationId 随便填，插件永远不会被安装。
// 3. 版本基线（AGP / Kotlin / compileSdk / JDK）必须和宿主一致。

plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.20"
}

android {
    namespace = "dev.ix.plugin.hello"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.ix.plugin.hello"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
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
    // compileOnly：SDK 由宿主在运行时提供，不允许打进插件包里。
    // 一旦写成 implementation，插件就会自带一份 dev.ix.sdk 的类，
    // 运行时会和宿主里的那一份冲突，表现为 IxPlugin 强转失败。
    compileOnly(project(":sdk"))

    // 纯 JVM 库、不带 .so 也不带 Android 资源 —— 可以（也必须）随插件打包
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
