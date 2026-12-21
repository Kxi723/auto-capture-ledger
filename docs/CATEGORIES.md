# 分类体系设计（v1.0）

> 状态：**已定案（2026-12-20）**。名称、emoji、顺序都可以在 App 里随时改。
> 本文件只放通用分类，不含任何个人数据。旧分类怎么合并，导入时在 App 里逐项确认。

## 设计原则

1. **一级分类少而稳定**：支出 12 个、收入 7 个。记账时先点一级，常用子分类会自动排在前面。
2. **能自动推断的不做成分类**：早餐、午餐、晚餐、宵夜不再是分类，而是根据时间自动打上的“餐段”标签，统计时照样能看。
3. **不是消费的不放进分类**：转账、余额调整、借出、还款、投资买卖是独立的记录类型，不计入收支统计。旧数据里用分类凑出来的“余额调整”“转账”都会转成对应类型。
4. **按马来西亚的生活习惯命名**：电子钱包利息、回扣奖励、红包、过路费、打车等都有对应位置。
5. **界面用英文**：项目主人在练英语，App 里只显示英文名称（表中的英文部分），中文名只作本文件的说明。名称可以随时改。
6. **不用 emoji**：分类图标用 App 自带的单色矢量图标，避免不同 Android 或 Samsung 版本的 emoji 显示不一致。

---

## 支出（12 个一级分类）

| 一级分类 | 子分类 |
|---|---|
| 🍜 餐饮 Food & Drinks | 正餐 Meals · 饮料 Drinks · 零食甜点 Snacks & Desserts · 买菜 Groceries · 外卖 Delivery |
| 🚗 交通 Transport | 油费 Fuel · 停车 Parking · 过路费 Toll · 公共交通 Public Transit · 打车 E-hailing · 车辆保养 Car Care |
| 🏠 居家 Home | 房租 Rent · 水电 Water & Electricity · 网络 Internet · 日用品 Household Supplies · 维修 Repairs |
| 📱 账单订阅 Bills & Subscriptions | 手机月费 Mobile Plan · 影音订阅 Streaming & Music · AI 与软件 AI & Software · 其他订阅 Other Subscriptions |
| 🛍️ 购物 Shopping | 网购 Online · 服饰 Clothing · 电子产品 Electronics · 个人用品 Personal Items |
| 🎉 娱乐 Entertainment | 出游活动 Outings · 电影 Movies · 游戏 Games · 旅行 Travel |
| 💗 约会 Dating | 吃饭 Dining · 礼物 Gifts · 花 Flowers · 活动 Activities |
| 🤝 人情社交 Social | 请客 Treats · 礼物 Gifts · 红包 Angpau · 捐款 Donations |
| 💆 护理健康 Care & Health | 理发 Haircut · 个人护理 Personal Care · 看医生 Medical · 药品 Pharmacy · 运动 Fitness |
| 📚 学习成长 Education | 课程 Courses · 书籍文具 Books & Stationery · 学术工具 Academic Tools |
| 🛡️ 保险金融 Insurance & Finance | 保险 Insurance · 银行手续费 Bank Fees · 税务 Tax |
| 📦 其他 Other | 杂项 Misc |

## 收入（7 个一级分类）

| 一级分类 | 子分类 |
|---|---|
| 💼 工资 Salary | 底薪 Basic · 加班 OT · 奖金 Bonus · 津贴 Allowance |
| 🏡 家庭支持 Family Support | （无） |
| 📈 利息收益 Interest & Returns | 钱包利息 Wallet Interest · 银行利息 Bank Interest · 投资收益 Investment Returns |
| 💰 回扣奖励 Cashback & Rewards | （无） |
| 🧧 红包礼金 Gifts & Angpau | （无） |
| 🎓 教育资助 Education Funding | （无） |
| 🎲 其他收入 Other Income | 彩票 Lottery · 杂项 Misc |

## 不属于分类的记录类型

| 类型 | 用途 | 计入收支统计？ |
|---|---|---|
| 转账 Transfer | 自己的两个账户之间搬钱，可带手续费 | 否（手续费算支出） |
| 余额调整 Adjustment | 让 App 余额和真实余额对齐 | 否 |
| 借出 / 借入 / 还款 | 和某个人之间的钱，按人汇总 | 否 |
| 投资买卖 | 钱转进转出投资账户（如黄金） | 否，收益另记为“利息收益” |

## 餐段标签（自动）

| 标签 | 时间 |
|---|---|
| 早餐 | 05:00–10:59 |
| 午餐 | 11:00–15:59 |
| 晚餐 | 16:00–21:59 |
| 宵夜 | 22:00–04:59 |

只用在“餐饮”下的记录，可以手动改。

## 智能推荐（阶段 1 之后）

- 按备注关键字自动选分类，比如备注含某个 AI 服务名就归到“AI 与软件”。规则在 App 里可以自己加。
- 按时间段和最近习惯推荐分类和账户，比如中午用电子钱包付款，默认推荐“餐饮 → 正餐”。
