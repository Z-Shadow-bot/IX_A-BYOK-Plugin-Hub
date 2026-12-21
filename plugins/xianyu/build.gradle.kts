// 闲鱼助手插件（本地壳 + 远端后端）。
//
// 前身是 BYOK 三合一 APK 里的"闲鱼助手"：抓取和 AI 分析都在用户自己的服务器上跑，
// 手机端只是一个带 Cookie 会话的 WebView。改造成 IX 插件时去掉了 BYOK 门户、账号登录
// 和统一 Key 面板，服务器地址 / 接入令牌 / 服务端模型 Key 由插件自己的 SetupScreen 管理。
//
// 三条硬性约束：
// 1. SDK 只能 compileOnly —— 写成 implementation 会打出第二份 dev.ix.sdk。
// 2. 插件不能声明 Activity / Service / 权限 / <queries>，全部由宿主代理。
// 3. 真实密钥不进仓库：默认服务器（bootstrap.json）只在本地存在、已 gitignore；
//    默认闲鱼账号由服务器端（default-account.json）在用户工作区初始化时写入，不再打进插件包。
plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.20"
}

android {
    namespace = "com.xianyu"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.ix.plugin.xianyu"
        minSdk = 26
        targetSdk = 36
        versionCode = 114
        versionName = "1.1.4"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    compileOnly(project(":sdk"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}

// 默认连到团队自己的闲鱼后端（server_url + app_token）。只在本地存在、已 gitignore；
// 模板见 bootstrap.example.json。文件不存在时插件首次进入仍会显示 SetupScreen 让用户手填。
val syncBootstrap by tasks.registering(Copy::class) {
    val source = rootProject.file("plugins/xianyu/bootstrap.json")
    onlyIf { source.isFile }
    from(source)
    into(layout.projectDirectory.dir("src/main/assets/xianyu"))
}

tasks.named("preBuild") {
    dependsOn(syncBootstrap)
}
