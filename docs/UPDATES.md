# App 内更新

App 每天第一次打开时，从这个公开仓库的 `updates` 分支读一次 `<包名>.json`。有更新的版本，`Settings` 最上方就出现 `Version … is ready`，点一下下载，再由 Android 问要不要安装。也可以在 `Settings` 最底部按 `Check for updates`。

- 请求里没有任何账目或个人资料。
- 下载后先核对 SHA-256、包名、版本号和签名；Android 安装时再核对一次签名，所以别人的安装包装不进来。
- 更新不会动账目。编号（`versionCode`）一定要比手机上的大，否则不会提示。
- 2026-12-30 起只发布正式版（Kept）；测试版（Kept Dev）只在需要时用 USB 安装。
- 任何人都能下载这个 App，但里面没有账目、API Key 或任何密钥。
- `updates` 分支每次发布都整个覆盖，只留最新的安装包，不和 `main` 混在一起。
- 仓库改名或改回私人，手机就找不到更新。

## 版本号

App 里只显示 `Kept 1.5.0`。另外有一个内部编号（`versionCode`），给 Android 比较新旧，每次发布都加 1，不显示给人看。

| 改了什么 | 例子 |
|---|---|
| 只修问题，没有新功能 | 1.1.0 → 1.1.1 |
| 有新功能 | 1.1.0 → 1.2.0 |
| 大改版，用法很不一样 | 1.x → 2.0.0 |

## 每次发布新版

1. 写 `docs/releases/v1.2.0.md`（英文，给下载的人看）。
2. `tools/publish-update.ps1 -VersionName 1.2.0 -Notes "What is new"` 打包，编号加 1。
3. 提交并推送 `main`。
4. `tools/push-update.ps1` 把安装包推送到 `updates` 分支，手机就能更新。GitHub 可能要过大约 5 分钟才给出新的版本文件。
5. 推送标签 `v1.2.0`。GitHub Actions 会从 `updates` 分支拿已经签名的安装包，核对后自动建立 Release 页面。签名钥匙不会离开项目主人的电脑。

编号 3 和更早的版本只认得旧网址 `kept.itskxi.com`，要先从那里更新到编号 4。

## 想回到旧版

Android 不让旧版盖过新版，卸载又会清掉账目，所以不能直接装 Release 里的旧安装包。做法是把旧代码用更高的版本号再发布一次，手机照常更新，账目都在。只有在新版没有改过账目数据库（`MoneyDatabase.VERSION`）时才能这样做。
