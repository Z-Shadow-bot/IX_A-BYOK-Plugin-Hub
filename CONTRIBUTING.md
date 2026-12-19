# 贡献指南

欢迎提插件、修 bug、改文档。

---

## 先说最要紧的一件事：签名

从 1.1.0 起，插件包是**自签自证**的：`plugin.json` 里带一个 `publisher` 块，里面是发布者公钥；`signature.bin` 是这把公钥对应私钥对 `plugin.json` 原始字节的 `SHA256withRSA` 签名。

宿主分两步判断：

1. **自洽**——用包内自带的公钥验签，证明包没被改过、也确实由这把私钥签出；
2. **可信**——查宿主自己的信任列表：这把公钥的指纹要么是内置根密钥（`tools/roots/`），要么在 `publishers.json` 里登记过，且没被吊销。

**自洽不等于可信。** 你自己新生成一把密钥签出来的包，第 1 步过得去，第 2 步会被拒——提示会直接把你的公钥指纹打出来，照着申诉就行。

所以有两条路：

| 路径 | 你要提交什么 | 谁能装 | 需要维护者做什么 |
|---|---|---|---|
| **A. 提源码，由维护者签名**（默认，推荐） | 插件源码目录 + `plugin.json` + 一段说明 | 所有人 | 构建、用根密钥签名、发版 |
| B. 自签，并登记你的公钥 | 已签名的 zip + 公钥 + 指纹 | 装了新版 IX 的人 | 把公钥写进 `publishers.json`、重签名、重发 IX |

**A 是绝大多数情况下的正确答案**：你不用处理私钥，出了问题维护者能直接复现构建。B 适合长期、频繁发版的团队。

## 提交一个新插件（路径 A）

1. **开 issue 先聊两句。** 说清楚插件做什么、原应用是什么形态（原生 / H5 / 本地壳+远端后端）、需要哪些权限。避免写完发现方向不对。

2. **Fork，新建插件目录**，结构照 `samples/hello-plugin`：

   ```
   plugins/<你的插件名>/
   ├── build.gradle.kts
   ├── plugin.json
   ├── src/main/AndroidManifest.xml      # 只有 <application>，没有任何组件
   ├── src/main/java/...                 # 入口类实现 dev.ix.sdk.IxPlugin
   └── src/main/res/...                  # 主题、布局、字符串
   ```

3. **放进本仓库的工程里编译。** 本仓库的 `samples/` 和 `sdk/` 是一个可独立构建的最小工程：

   ```bash
   ./gradlew :samples:hello-plugin:assembleDebug
   ```

   如果你的插件要编进来，在 `settings.gradle.kts` 里 `include(":plugins:<你的插件名>")`，然后
   `./gradlew :plugins:<你的插件名>:assembleDebug`。

4. **自检**（不需要私钥，CI 也是跑这个）：

   ```bash
   python tools/validate_plugin.py --manifest plugins/<name>/plugin.json \
                                   --apk plugins/<name>/build/outputs/apk/debug/<name>-debug.apk
   ```

   打好的 zip 也要过一遍（会验签、会判断发布者是不是内置根）：

   ```bash
   python tools/validate_plugin.py --zip dist/<name>-<ver>.zip --roots tools/roots
   ```

5. **提 PR**，按 `.github/PULL_REQUEST_TEMPLATE.md` 的清单逐条勾。

6. 维护者构建 → 用主私钥签名 → 打进 Release。你的名字会写进提交记录和 Release 说明。

### 路径 B 的额外步骤

如果你的插件必须自己签名（内部测试、或你想自己控制发布节奏）：

1. 生成自己的发布者密钥（私钥自己留着，**永远不要提交**）：

   ```bash
   python tools/trust_tool.py keygen --id com.yourteam.app --out keys/yourteam
   ```

   会得到 `keys/yourteam.pem`（私钥）、`keys/yourteam.pub.pem`（公钥）和一串指纹。

2. 打包时用这把私钥：

   ```bash
   python tools/pack_plugin.py --apk ... --manifest ... \
       --key keys/yourteam.pem --publisher-id com.yourteam.app \
       --out dist/your-plugin-1.0.0.zip
   ```

3. PR 里附上 `keys/yourteam.pub.pem` 和指纹，说明为什么需要独立签名。

4. 维护者执行 `trust_tool.py register` 把公钥写进 `publishers.json`，用根私钥签名单，重新发版 IX。之后你自己签的包 IX 直接认，不用再找维护者签名。

注意两件事：

- **登记生效需要用户升级 IX**（名单在 apk 里，没有在线下发通道）。
- **公钥一旦登记就撤不回来**——只能吊销（`trust_tool.py revoke-key`），而吊销同样要等宿主升级。所以这条路只对长期合作的作者开放。

## 写插件时的硬性要求

不是风格问题，是不满足就会崩的：

1. **SDK 只能 `compileOnly`。** 写成 `implementation` 会打两份 `dev.ix.sdk`。
2. **宿主已有的库也只能 `compileOnly`**（recyclerview、okhttp、sqlcipher、androidx.core）；宿主没有的纯 JVM 库用 `implementation`。
3. **不自带 `.so`。** 可写目录不能 `dlopen`，原生库必须由宿主打包。
4. **入口类必须 `public`、非内部类、有无参构造。**
5. **`AndroidManifest.xml` 里不要声明任何组件、权限、`<queries>`。**
6. **长期对象用 `host.context`，窗口操作（弹窗、startActivity）用 `host.activity`。**
7. **插件里不许出现任何 API Key**，一律走 `host.llm`；`isLlmReady()` 为 false 时用 `host.openLlmSettings()` 引导。

完整清单见 `插件开发说明.md` 第 6 章和第 12 章。

## 我们不接受的插件

- 需要 root、需要改系统设置、需要辅助功能（Accessibility）做自动化点击的；
- 收集用户隐私但没有明确告知与开关的；
- 内置第三方闭源 SDK 的（插件不能声明组件，这类 SDK 基本也跑不起来）；
- 把自己的 API Key 硬编码进包里的（这在 IX 里等于白送）；
- 体积里 90% 是重复打包的第三方库的（先在 issue 里聊，很多库宿主已经有）。

## 修 bug / 改文档

- bug：附上复现步骤、机型与 Android 版本、`adb logcat | grep IX` 的相关片段。
- 文档：`README.md`、`插件开发说明.md`、`插件契约-v2.md` 都可以直接提 PR。发现"说明和代码对不上"是最有价值的 PR。

## 代码风格

没有强制的 formatter，但请跟周围保持一致：

- Kotlin，4 空格缩进，不做无意义的空行分段；
- 注释写"为什么"，不写"是什么"——尤其踩过的坑要写清楚，别人才能不踩；
- 每个插件模块顶部留一段 KDoc，说清"这个插件的前身是什么、改造时砍了什么、为什么"。

## 提交信息

```
plugins/<name>: 一句话说清改了什么

- 具体情况
- 为什么这么改
```

## 行为准则

技术讨论可以对撞，人身攻击不行。就这一条。
