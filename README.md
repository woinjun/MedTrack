<div align="center">

<img src="docs/medtrack.svg" width="76" height="76" alt="Medtrack">

# Medtrack

**把医院、药店和医生的业务记在同一本离线账本里**

Android 10 及以上 · 无需账号 · 按产品核算业绩，按终端盘点，按医生结算

[![正式版](https://img.shields.io/github/v/release/woinjun/MedTrack?label=Medtrack&color=2463EB)](https://github.com/woinjun/MedTrack/releases/latest)
![Android 10 及以上](https://img.shields.io/badge/Android-10%2B-15836C)
[![Android checks](https://github.com/woinjun/MedTrack/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/woinjun/MedTrack/actions/workflows/ci.yml)

**[下载 3.2.1 正式版 APK](https://github.com/woinjun/MedTrack/releases/download/v3.2.1/MedTrack-3.2.1.apk)**　 ·　[版本说明与校验文件](https://github.com/woinjun/MedTrack/releases/latest)　 ·　[使用手册](docs/guide.md)　 ·　[全部截图](docs/screens.md)　 ·　[验证记录](docs/validation.md)

</div>

> **升级前请先备份。** 在「设置 → 数据管理」导出加密备份，另存密码。保留原应用，下载正式 APK 覆盖安装，也可在「版本与关于」检查更新。

| 看板 · 本月目标 | 纯销 · 医院明细 | 结算 · 未结余额 |
| :---: | :---: | :---: |
| ![产品看板](docs/screenshots/home.png) | ![按医院查看纯销](docs/screenshots/sales.png) | ![核对医院未结余额](docs/screenshots/balance.png) |

## 3.2.1 · 目标、趋势和对账

| 业绩管理 | 趋势分析 | 个人对账单 |
| :---: | :---: | :---: |
| ![按产品设置目标与考核来源](docs/screenshots/rules.png) | ![比较终端、客户或科室](docs/screenshots/trends.png) | ![按区间分享明细](docs/screenshots/statement.png) |

- **分配指标。** 在「设置 → 业绩管理」选择考核来源、参与的终端和每月目标。未勾选的终端照常记账，业绩汇总排除该终端。
- **追踪变化。** 看板的「趋势分析」支持选择 1～10 个对象。纯销可以按终端、客户或科室查看，进货与业绩按终端查看。
- **分享对账单。** 在客户详情或个人账本点击分享，选择产品、日期和明细类型。转账对象姓名默认隐藏，分享前可预览每一页。

## 档案与日常操作

| 客户档案 | 终端管理 | 盘点历史 |
| :---: | :---: | :---: |
| ![姓名、归属、职称和备注](docs/screenshots/manage.png) | ![医院列表](docs/screenshots/terminals.png) | ![盘点历史](docs/screenshots/stock-detail.png) |

- **常跑的医院放前面。** 在终端管理长按医院或药店，拖动后松手保存。医院顺序同步到客户管理。产品也能单独排序，切换产品时沿用。
- **在科室里整理客户。** 按医院、科室筛选，再长按客户调整顺序。其他科室的位置保留。搜索时可输入姓名、拼音或首字母，清空搜索后再拖动。
- **看清业绩进度。** 在业绩管理设置目标，达标后圆环变绿，百分比继续显示实际完成率。月度折线只绘制到当前月，点月份可查明细。
- **恢复前先核对。** 备份和本机的医院、药店、客户、产品及各类业务记录数量并列展示。本地与 WebDAV 自动备份会检查数据变化。

截图来自 Android 界面测试，使用虚构账本。[浏览更多页面](docs/screens.md) · [查看更新记录](CHANGELOG.md)

## 从第一次录入到月底核对

1. **建立档案。** 在「终端管理」添加医院、药店及关联关系。客户可以手动填写，也可以粘贴名单，核对识别结果后保存。在「产品管理」设置规格、单位和分期结算价。
2. **选择产品。** 在「设置 → 产品管理」点选产品后，纯销、进货、结算与录入表单一起切换。在「设置 → 业务管理」决定是否使用药店销售、进货和库存。
3. **录入业务。** 点右下角加号。纯销选医生，默认归入所属医院，选择关联药店后归入药店。进货直接选终端。跨月录入需要按月分配数量。
4. **月底盘点。** 选盘点日期，在同一张表里填一家或多家。空白表示跳过，0 表示实盘为零。看板汇总的是各家最近一次实盘，日期可能不同。
5. **核对账款。** 从结算页按医院查看医生余额。在个人账本查看纯销、付款和转账，在「数据管理 → 修改记录」核对更正前后的单据。

## 业绩、结算和库存怎么算

### 业绩

先在「设置 → 产品管理」点选产品，再进入「业绩管理」，为医院、药店各选一种考核来源。以下例子中，医院纯销 120 盒、进货 150 盒，药店纯销 40 盒、进货 60 盒。

| 医院来源 | 药店来源 | 月度业绩 |
| --- | --- | ---: |
| 纯销 | 纯销 | 120 + 40 = **160 盒** |
| 纯销 | 进货 | 120 + 60 = **180 盒** |
| 进货 | 纯销 | 150 + 40 = **190 盒** |
| 进货 | 进货 | 150 + 60 = **210 盒** |

如果只考核医院，第三行的业绩为 150 盒，原始纯销和进货合计仍分别为 160 和 210 盒。自定义考核名单后，新建终端需要手动加入。找不到具体门店的历史药店纯销可单独勾选「未指定药店」。

勾选进货终端决定哪些终端可以录入进货。取消勾选不会将该终端的考核来源自动改为纯销。查询自定义日期时，仅统计完整落在区间内的记录。

### 结算

医生应结算金额按**实际纯销量 × 对应期间的结算单价**计算。100 盒按每盒 80 元计，应结算 8,000 元。进货不产生医生结算。遇到跨价期的销量，请分段录入。

个人余额等于应结算减去已结算，再加转入、减转出。允许提前结算，负数显示为「超兑」。看板汇总各医生正余额，超兑不抵减其他医生的应付款。余额跨月保留，转账限同一产品。

### 库存

以盘点日营业结束为界。上次实盘 100 盒，期间进货 20 盒、纯销 30 盒，预计库存为 90 盒。若本次实盘 89 盒，差异为 **−1 盒**。补录会重算差异，实盘数量保持不变。详见[盘点方法与估算条件](docs/guide.md#终端库存)。

## 备份、换机与隐私

3.2.1 备份包含终端考核名单与分月指标，恢复时请使用相同或更新的版本。对账图片独立保存在相册或发送给接收方，包含客户姓名和账款信息。分享前请核对预览，尤其是转账对象姓名。

日常记账无需注册账号。普通业务表保存在手机上，未做整库加密，请设置设备锁屏。敏感自定义字段和保存的 WebDAV 凭据由设备密钥保护。

| 方式 | 用途 | 注意事项 |
| --- | --- | --- |
| 本地加密备份 | 手动导出或每日备份 | 保留最近 7 份自动备份，换机时请携带 .mtb 文件和密码 |
| WebDAV 云备份 | 上传到自己的 HTTPS 服务 | 支持手动、每日或每周备份，可保留最近 7、10 或 30 份自动备份 |
| 本机恢复点 | 升级或恢复前留存 | 依赖原安装环境，卸载前另存外部备份 |
| 表格交换 | 分析和对账 | 导出内容为明文，无法恢复完整账本 |

**恢复会替换当前账本。** WebDAV 用于备份，不会自动合并多台手机上的修改。备份加密前的数据上限为 32 MB。请妥善保管密码，操作前阅读[换机说明](docs/guide.md#webdav-备份与换机)。

## 更新与反馈

正式版包名为 `com.medtrack.app`。应用内更新会核对安装包摘要、包名、版本与签名，最后由 Android 提示确认安装。仅保留最新正式版与 SHA256SUMS，见 [Releases](https://github.com/woinjun/MedTrack/releases)。

遇到问题请[提交反馈](https://github.com/woinjun/MedTrack/issues)，附应用版本、Android 版本、复现步骤和预期结果。在「版本与关于」连续点三次版本号可导出日志。**请先移除个人信息，不要公开客户资料、账本、备份或授权码。**

<details>
<summary>开发环境与本地构建</summary>

使用 Kotlin、Jetpack Compose、Room 和 Hilt。[代码结构与数据库](docs/architecture.md) · [构建与发布](docs/release.md) · [真机验收](docs/device-acceptance.md)

准备 JDK 17、Android SDK 35 和 Build Tools 35.0.0，设置 `ANDROID_HOME` 或在本机 `local.properties` 指定 `sdk.dir`。

```sh
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core:model:test lintDebug
```

Windows 使用 `gradlew.bat`。调试版位于 `app/build/outputs/apk/debug/app-debug.apk`，与正式版包名不同。正式签名密钥不随源码提供。

[构建与发布](docs/release.md) · [验证记录](docs/validation.md) · [更新记录](CHANGELOG.md)

</details>
