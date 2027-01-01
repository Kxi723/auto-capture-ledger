# Google Drive 备份设定（一次性）

备份用 Google Drive API，范围只有 `drive.file`：App 只能看到、修改它自己建立的备份文件（Drive 里的 `Kept` 文件夹），看不到你 Drive 里的其他任何东西。

这份设定**没有任何密码或密钥要放进 App 或 git**：Google 靠「包名 ＋ 签名指纹」认出这个 App。

## 需要的资料
| 项目 | 测试版（Money Dev） | 正式版（以后） |
|---|---|---|
| 包名 | `com.itskxi.money.dev` | `com.itskxi.money` |
| SHA-1 签名指纹 | `DF:F1:4D:59:DA:94:2E:4B:B9:23:A5:1C:4B:A6:9C:BD:AA:93:37:7A`（这台电脑的 debug 签名） | 执行 `tools/setup-signing.ps1` 后显示的 SHA1 |

指纹是公开资料，不是密钥。换了电脑编译测试版，debug 签名会不同，要再加一组。查指纹的命令：

```powershell
& 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe' -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android
```

## 步骤
1. 打开 <https://console.cloud.google.com/>，用**要存放备份的 Google 账号**登录。
2. 顶部的项目选单 → **新建项目**，名称随意（例如 `Money`）→ 建立，然后切换到这个项目。
3. 左侧选单 **API 和服务 → 库**，搜寻 **Google Drive API** → **启用**。
4. 左侧选单 **Google Auth Platform**（旧版界面叫「OAuth 同意屏幕」）→ **开始**：
   - 应用名称：`Money`；用户支持邮箱：你自己的邮箱。
   - 受众群体：**外部（External）**。
   - 联系邮箱：你自己的邮箱 → 同意条款 → 建立。
5. **数据访问（Data access）** → **添加或移除范围** → 勾选或手动输入 `https://www.googleapis.com/auth/drive.file` → 更新 → 保存。
6. **受众群体（Audience）**：
   - 在「测试用户」里加入你自己的 Gmail。
   - 然后按 **发布应用（Publish app）** 改成「正式版（In production）」。`drive.file` 是非敏感范围，不需要 Google 审核；不发布的话，授权每 7 天会失效一次，自动备份就会停。
7. **客户端（Clients）** → **建立客户端**：
   - 应用类型：**Android**；名称：`Money Dev`。
   - 包名：`com.itskxi.money.dev`。
   - SHA-1 证书指纹：上表里的测试版指纹。
   - 建立。**不需要**下载或复制任何东西给 App。
8. 回到手机：Settings → **Connect Google Drive**，选你的账号并允许。第一次连接会立刻做一次备份；App 里还没有账户时不会上传，免得多出一份空的备份。

## 正式版的签名和 Google 客户端（一次性）
1. 项目主人执行 `tools/setup-signing.ps1`，自己设定密码。钥匙放在 `%USERPROFILE%\.money-signing`（不在项目里），密码由 Windows 加密保存。钥匙文件要另外备份一份，密码记在密码管理器里：两样丢了任何一样，都不能再更新正式版。
2. 在同一个 Google 项目里，照上面第 7 步再建立一个 **Android** 客户端：名称 `Money`，包名 `com.itskxi.money`，SHA-1 填第 1 步显示的指纹。
3. 以后打包正式版用 `tools/build-release.ps1`，成品是 `app/build/outputs/apk/release/money.apk`。每次更新要把 `app/build.gradle.kts` 的 `versionCode` 加 1。

## 从测试版搬到正式版
两个 App 共用 Drive 的 `Kept` 文件夹。正式版的备份叫 `backup-…`，测试版的叫 `backup-dev-…`（2026-12-27 以前的名字前面多了 `money-`，照样认得），清单里标 `Kept Dev`；各自只清理自己的旧备份。

1. 在 Kept Dev 先把待确认的账目全部确认。照片、录音和「还没填时间」的记号不进备份，备份页会提示还剩几笔。
2. Kept Dev：Settings → Backup and restore → **Save backup file**。
3. 装正式版，用 **Restore from file** 选那个文件，核对总资产、每个账户的余额和账目笔数。
4. 正式版连接 Google Drive，重新填 API Key，打开通知权限，设定付款来源的账户、`My name` 和主题。
5. 核对无误后，关掉 Kept Dev 的通知权限和每日备份，删掉第 2 步的文件（没有加密）。Kept Dev 先留着。

## 出问题时
- 点 Connect 后提示失败、代码 10：包名或 SHA-1 填错，或者第 7 步的客户端还没建立好（有时要等几分钟生效）。
- 看到「Google 尚未验证此应用」：第 6 步没有发布，或者你的账号不在测试用户里。
- Drive 里找不到备份：在 Drive 根目录找 `Kept` 文件夹。
