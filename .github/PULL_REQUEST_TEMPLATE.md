## 这个 PR 做了什么

<!-- 一句话。是新增插件、修 bug，还是改文档？ -->

## 如果是新增插件

- 插件名 / id：
- 原应用是什么形态：<!-- 原生 Android / H5 / 本地壳+远端后端 / 从零写的 -->
- 需要哪些权限：<!-- llm network storage notifications background clipboard location ... -->
- 是否需要配套服务：<!-- 比如自己的服务器、PC 端 --> 
- 入口类：
- 目录：`plugins/<name>/`

## 自检（勾之前请真的跑过）

- [ ] `python tools/validate_plugin.py --manifest ... --apk ...` 没有 FAIL
- [ ] `./gradlew :plugins:<name>:assembleDebug` 通过
- [ ] 在真实设备或模拟器上导入过这个包，能打开、主要流程能走通
- [ ] `AndroidManifest.xml` 里没有声明任何 Activity / Service / Receiver / Provider / 权限 / `<queries>`
- [ ] 代码里搜过 `API_KEY` / `sk-` / `baseUrl`，没有残留的密钥或自家服务器地址
- [ ] 没有自带 `.so`
- [ ] 宿主已有的库都是 `compileOnly`（recyclerview / okhttp / sqlcipher / androidx.core）
- [ ] 入口类是 `public`、非内部类、有无参构造
- [ ] 长期对象用 `host.context`，弹窗和 `startActivity` 用 `host.activity`

## 签名

IX 1.1 起插件包"自签自证"：`plugin.json` 里带 `publisher.key`，签名由对应私钥产生；
宿主再按 根公钥 / 发布者名单 / 吊销名单 判定这个包能不能装。

- [ ] 我理解这个 PR 提交的是**源码**，由维护者构建并用根私钥签名后发布
      （路径 A）
- [ ] 或者：我在 PR 里附了公钥文件和指纹 `sha256:...`，需要维护者登记进
      `publishers.json` 并重发宿主（路径 B，生效依赖用户升级 IX）
- [ ] `plugin.json` 里的 `publisher.id` 是我自己的标识，不是 `dev.ix.official`

## 如果是修 bug

- 复现步骤：
- 机型 / Android 版本：
- `adb logcat | grep IX` 的相关片段：

## 如果是改文档

- [ ] 改动和代码现状一致（不是按记忆写的）
- [ ] 涉及新的坑，写清了"为什么"而不只是"要这样"
