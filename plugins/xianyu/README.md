# 闲鱼助手（`dev.ix.plugin.xianyu`）

IX 插件形态的闲鱼助手：**本地壳 + 远端后端**。抓取（Playwright + Chromium）和 AI 分析都在用户自己的服务器上跑
（`/srv/stack-desk/goofish`，FastAPI + SQLite），手机端只是内置了前端构建产物的 WebView 壳。

本目录是把 v1.1.3 的插件源码补回仓库，并按 issue #1 修复后的版本（versionCode `114` / version `1.1.4`）。

## 目录

```
plugins/xianyu/
├── build.gradle.kts            插件模块（compileOnly :sdk；构建前同步默认服务器配置）
├── plugin.json                 清单（version 1.1.4 / versionCode 114）
├── web-ui/                     前端源码（Vue 3 + Vite），构建到 ../dist
└── src/main/
    ├── AndroidManifest.xml     只有 <application>，不声明任何组件/权限
    ├── res/values/             Theme.Xianyu / colors / strings
    ├── java/com/xianyu/
    │   ├── XianyuPlugin.kt     入口（IxPlugin）
    │   ├── XianyuInstance.kt   会话与生命周期
    │   ├── XianyuRuntime.kt    宿主引用 / IO 作用域 / 主线程投递
    │   ├── data/               ConfigStore（服务器地址/设备号/会话）、Vault（Keystore AES-GCM）
    │   ├── net/MobileApi.kt    /api/mobile/session、/api/mobile/key、/health
    │   ├── web/AssetRouter.kt  同源 /app* 与 /assets/* 映射到内置前端
    │   └── ui/                 Navigator、XyScreen、SetupScreen、WebScreen、UiKit
    └── assets/xianyu/          前端构建产物（由 web-ui 构建后复制）
```

## issue #1 修了什么

1. **多个退出按钮 / UI 冗杂**
   - 去掉 `WebScreen` 自绘的顶栏（`← 标题 ⚙`）。宿主 `PluginHostActivity` 的 MaterialToolbar 已经提供唯一的返回箭头和插件标题，之前等于在宿主栏下面又画了一条带返回键的栏。
   - 前端 `HelpView` 改成插件版简明帮助页，去掉页头返回箭头与底部「返回工作台」；`LoginView` 去掉「返回 BYOK 工作台」。
   - 服务器设置入口移到「系统设置 → 服务器设置」，经 JS 桥 `XianyuNative.openServerSettings()` 打开原生 `SetupScreen`，不再需要常驻顶栏齿轮。
2. **搜索图片无法显示**
   - 根因：后端抓到的图片链接是 `http://img.alicdn.com/...`，工作区是 HTTPS，WebView/浏览器按混合内容拦截。
   - 前端新增 `lib/media.ts#toSecureImageUrl` 统一升级为 `https://`，`ResultCard` 加 `referrerpolicy="no-referrer"` 与失败占位（不再显示溢出的 alt 文本）。
   - 原生 WebView 设置 `MIXED_CONTENT_COMPATIBILITY_MODE` 作为兜底。
3. **进入闲鱼：手机上打开闲鱼 App，而不是闲鱼网页**
   - 点击商品标题 / 图片外链 / 底部「去闲鱼看」/ AI 精选「看商品」时，插件内经 JS 桥 `XianyuNative.openItem(url)` 交给原生。
   - 原生优先用闲鱼商品深链 `fleamarket://item?id=<商品ID>`（`setPackage("com.taobao.idlefish")`，依次尝试几种 path），失败再退回浏览器；普通网页端仍保持 `target="_blank"` 打开 `https://www.goofish.com/item?id=...`。
   - `WebView` 关闭多窗口（`setSupportMultipleWindows(false)`），`target="_blank"` 不会再被吞掉；`shouldOverrideUrlLoading` 里也把 `goofish.com/item` 交给同一套唤端逻辑。
   - 结果卡片底部入口改成更醒目的「去闲鱼看」胶囊按钮。
4. **默认服务器 + 统一 IX 的模型配置（后续补充）**
   - 构建时把 `plugins/xianyu/bootstrap.json`（`server_url` + `app_token`，已 gitignore，模板 `bootstrap.example.json`）同步进 `assets/xianyu/bootstrap.json`。`ConfigStore` 在没有用户保存配置时直接使用它：首次进入不再显示 SetupScreen，直接连团队服务器。文件不存在时退回手动填写。
   - 进入工作区时优先读取 IX「大模型设置」里的 Base URL / Key / 模型（`HostLlmConfigReader`），通过 `POST /api/mobile/key` 的 `base_url` / `model` / `api_key` 一起同步到闲鱼服务器工作区。之后 DeepSeek 等模型只在 IX 配一次，闲鱼后台 AI 分析用的是同一把 Key、同一个模型；读不到宿主配置时才退回 SetupScreen 里手填的「服务端模型 Key」。
5. **默认账号 + 可自行添加**
   - 默认闲鱼账号改为**服务器端维护**：后端项目根目录的 `default-account.json`（或 `GOOFISH_DEFAULT_ACCOUNT_FILE`，不进仓库）由 `src/services/default_account_service.py` 在用户工作区初始化（`ensure_user_workspace`）和 `GET /api/accounts` 时写入 `state/default.json`；插件包不再携带闲鱼 Cookie，网页端与插件端所有用户都能看到同一个默认账号。
   - 前端 `AccountsView` 只负责展示：列表里 `default` 账号标「默认」徽标、可「更新」登录态、不显示删除，用户仍可点「+ 添加账号」加自己的账号。

## 构建

```bash
# 1. 前端（产物在 plugins/xianyu/dist）
cd plugins/xianyu/web-ui
npm ci
npm run build

# 2. 把 dist 复制进插件 assets（清掉旧的 assets 与 index.html 再复制，别动 bootstrap.json）
#    Windows: Remove-Item ..\src\main\assets\xianyu\assets -Recurse -Force
#             Remove-Item ..\src\main\assets\xianyu\index.html -Force
#             Copy-Item ..\dist\* ..\src\main\assets\xianyu -Recurse -Force

# 3. （可选）注入默认服务器（不进仓库；模板 bootstrap.example.json）
#    plugins/xianyu/bootstrap.json         {"server_url":"https://…","app_token":"GOOFISH_MOBILE_APP_TOKEN"}
#    Gradle 的 syncBootstrap 会自动同步到 src/main/assets/xianyu/

# 4. 在仓库根目录编译插件 APK（需要 JDK 17 + Android SDK 36）
./gradlew :plugins:xianyu:assembleDebug

# 5. 交给维护者用根密钥签名打包（路径 A）
python tools/pack_plugin.py \
  --apk plugins/xianyu/build/outputs/apk/debug/xianyu-debug.apk \
  --manifest plugins/xianyu/plugin.json \
  --key <官方根私钥> --publisher-id dev.ix.official \
  --roots tools/roots --out dist/xianyu-1.1.4.zip
```

> 注意：默认闲鱼账号（`default-account.json`，真实 Cookie）只放在服务器上（项目根目录，权限 600，不进仓库），由后端
> `default_account_service.py` 写入每个用户的 `state/default.json`；插件仓库与插件包内不包含任何 Cookie。
