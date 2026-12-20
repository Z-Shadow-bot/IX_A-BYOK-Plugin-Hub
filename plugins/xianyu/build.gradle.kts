// 闲鱼助手插件（本地壳 + 远端后端）。
//
// 前身是 BYOK 三合一 APK 里的"闲鱼助手"：抓取和 AI 分析都在用户自己的服务器上跑，
// 手机端只是一个带 Cookie 会话的 WebView。改造成 IX 插件时去掉了 BYOK 门户、账号登录
// 和统一 Key 面板，服务器地址 / 接入令牌 / 服务端模型 Key 由插件自己的 SetupScreen 管理。
//
// 三条硬性约束：
// 1. SDK 只能 compileOnly —— 写成 implementation 会打出第二份 dev.ix.sdk。
// 2. 插件不能声明 Activity / Service / 权限 / <queries>，全部由宿主代理。
// 3. 真实密钥与默认闲鱼登录态不进仓库：默认账号由构建时放入
//    src/main/assets/xianyu/default-account.json（已在 .gitignore 中忽略）。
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

// 默认闲鱼登录态只在本地存在：把 plugins/xianyu/default-account.json（已 gitignore）
// 同步到 assets/xianyu/default-account.json，让 WebScreen 的 Bridge.getDefaultAccount()
// 能读到。文件不存在时什么都不做 —— 插件照常构建，只是不预置默认账号。
val syncDefaultAccount by tasks.registering(Copy::class) {
    val source = rootProject.file("plugins/xianyu/default-account.json")
    onlyIf { source.isFile }
    from(source)
    into(layout.projectDirectory.dir("src/main/assets/xianyu"))
}

// 默认连到团队自己的闲鱼后端（server_url + app_token）。同样只在本地存在、已 gitignore；
// 模板见 bootstrap.example.json。文件不存在时插件首次进入仍会显示 SetupScreen 让用户手填。
val syncBootstrap by tasks.registering(Copy::class) {
    val source = rootProject.file("plugins/xianyu/bootstrap.json")
    onlyIf { source.isFile }
    from(source)
    into(layout.projectDirectory.dir("src/main/assets/xianyu"))
}

tasks.named("preBuild") {
    dependsOn(syncDefaultAccount, syncBootstrap)
}
