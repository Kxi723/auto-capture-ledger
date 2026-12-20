# Money Manager（个人记账 App）

一个替代 Money Manager 的个人原生 Android 记账 App：卡片式账户、通知自动记账、拍收据和语音记账、马币 / 新币切换。

**状态**：规划已定案，即将进入阶段 0（地基）。

## 文档

| 文件 | 内容 |
|---|---|
| [docs/PLAN.md](docs/PLAN.md) | 总体规划：范围、架构、数据模型、自动记账设计、分阶段计划 |
| [docs/CATEGORIES.md](docs/CATEGORIES.md) | 分类体系设计 |
| [GEMINI.md](GEMINI.md) | 给执行者 Gemini 的规则 |
| `tasks/` | Claude 写的任务说明 |
| `reports/` | Gemini 交回的工作报告 |

## 协作方式

Claude 负责规划、架构、写任务和审查；Gemini 负责执行；项目主人最终定案。

## 隐私

真实账本数据（Money Manager 导出的 Excel、数据库、备份）、密钥和签名文件一律不进这个仓库，`.gitignore` 已排除。

## 备注

`src/money.js`、`test/`、`package.json` 是 2026-12-20 验证 Claude 与 Gemini 联动时的测试代码（任务 000），建立 Android 工程时会移除。
