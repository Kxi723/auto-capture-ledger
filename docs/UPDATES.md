# App 内更新

App 每天第一次打开时，从这个公开仓库的 `updates` 分支读一次 `<包名>.json`。有更新的版本，`Me` 最上方就出现 `Version … is ready`，点一下下载，再由 Android 问要不要安装。也可以在 `Me` 最底部按 `Check for updates`。

- 请求里没有任何账目或个人资料。
- 下载后先核对 SHA-256、包名、版本号和签名；Android 安装时再核对一次签名，所以别人的安装包装不进来。
- 更新不会动账目。编号（`versionCode`）一定要比手机上的大，否则不会提示。
- 测试版（Kept Dev）和正式版（Kept）各有自己的版本文件，互不影响。
- 任何人都能下载这个 App，但里面没有账目、API Key 或任何密钥。
- `updates` 分支每次发布都整个覆盖，只留最新的安装包，不和 `main` 混在一起。
- 仓库改名或改回私人，手机就找不到更新。

## 每次发布新版

1. `tools/publish-update.ps1 -Channel release -Notes "What is new"` 打包正式版，编号加 1；再执行 `tools/publish-update.ps1 -KeepNumber -Notes "What is new"` 打包同编号的测试版。
2. 提交 `app/build.gradle.kts` 里新的编号。
3. `tools/push-update.ps1` 把安装包推送到 `updates` 分支。GitHub 可能要过大约 5 分钟才给出新的版本文件。

编号 3 和更早的版本只认得旧网址 `kept.itskxi.com`，要先从那里更新到编号 4。
