# App 内更新

App 每天第一次打开时，读一次 `https://kept.itskxi.com/<包名>.json`。有更新的版本，`Me` 最上方就出现 `Version … is ready`，点一下下载，再由 Android 问要不要安装。也可以在 `Me` 最底部按 `Check for updates`。

- 请求里没有任何账目或个人资料。
- 下载后先核对 SHA-256、包名、版本号和签名；Android 安装时再核对一次签名，所以别人的安装包装不进来。
- 更新不会动账目。编号（`versionCode`）一定要比手机上的大，否则不会提示。
- 测试版（Kept Dev）和正式版（Kept）各有自己的版本文件，互不影响。
- 拿到网址的人都能下载这个 App，但里面没有账目、API Key 或任何密钥。

- 网址刚设好时，手机可能还记着「找不到」，最多 30 分钟后才检查得到。

## 第一次设定（项目主人在 Cloudflare 做，只做一次）

用一个独立的 Pages 项目，不会动到 `itskxi.com` 现有的网站。

1. 登入 Cloudflare，打开 **Workers & Pages**，新建一个 **Pages** 项目，选直接上传文件（Upload assets），名称填 `kept-update`。
2. 把整个 `dist/kept-update` 文件夹拖进去，按部署。
3. 在这个项目的 **Custom domains** 加上 `kept.itskxi.com`，等状态变成 Active。

## 每次发布新版

1. 执行 `tools/publish-update.ps1 -Notes "What is new"`（正式版加 `-Channel release`）。它会把编号加 1、打包、压缩，放进 `dist/kept-update`。脚本不会上传任何东西。
2. 在 `kept-update` 项目新建一次部署，把**整个** `dist/kept-update` 文件夹再拖进去。
3. 提交 `app/build.gradle.kts` 里新的编号。

Cloudflare Pages 单个文件最多 25 MB。App 约 44 MB，压缩后约 17 MB；脚本会检查，太大就停下。
