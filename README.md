<div align="center">

<img src="docs/medtrack.svg" width="76" height="76" alt="Medtrack">

# Medtrack

**一款离线可用的 Android 医药业务账本**

按产品跟踪医院与药店的纯销、进货和库存，按医生核对结算与转账。

[![正式版](https://img.shields.io/github/v/release/woinjun/MedTrack?label=Medtrack&color=2463EB)](https://github.com/woinjun/MedTrack/releases/latest)
![Android 10 及以上](https://img.shields.io/badge/Android-10%2B-15836C)
[![Android checks](https://github.com/woinjun/MedTrack/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/woinjun/MedTrack/actions/workflows/ci.yml)

**[下载 2.2.2 正式版 APK](https://github.com/woinjun/MedTrack/releases/download/v2.2.2/MedTrack-2.2.2.apk)**　 ·　[版本说明与校验文件](https://github.com/woinjun/MedTrack/releases/latest)　 ·　[使用手册](docs/guide.md)　 ·　[全部截图](docs/screens.md)

</div>

> **升级前请先备份。** 在「设置 → 数据管理」导出加密备份，另存密码。保留原应用，下载正式 APK 覆盖安装，也可在「版本与关于」检查更新。

| 看板 · 本月目标 | 纯销 · 医院明细 | 结算 · 未结余额 |
| :---: | :---: | :---: |
| ![产品看板](docs/screenshots/home.png) | ![按医院查看纯销](docs/screenshots/sales.png) | ![核对医院未结余额](docs/screenshots/balance.png) |

## 2.2.2 深海蓝看板

- 本月业绩、月度趋势和未结算各自独立。医院和药店用不同图标标识。
- 点击圆环设置当月目标，点击业绩数字查看明细。超过目标时圆环保持满格，百分比显示实际完成率。
- 点击折线图中的月份查看当月明细，年份仍可独立切换。

## 进货与盘点

- **分别选择进货和盘点终端。** 同一家医院可以只记纯销，也可以只做盘点。升级后保留原有进货权限，取消勾选不影响历史账目。
- **保存前核对交叉日期。** 同一来源的分段纯销或进货日期交叉时，可查看已有记录。确认是额外发生的业务后再追加。
- **更可靠的盘点核对。** 可以明确勾选「本期无进货」。缺少销售日期或某月进货信息时暂不计算差额。历史业绩试算也按所选月份的业务规则计算。

| 业务管理 · 分别勾选 | 终端库存 · 最近实盘 | 盘点历史 · 账实差异 |
| :---: | :---: | :---: |
| ![独立设置进货和盘点](docs/screenshots/business.png) | ![按终端查看实盘](docs/screenshots/inventory.png) | ![核对盘点历史](docs/screenshots/stock-detail.png) |

以上截图来自 Android 界面测试，使用虚构的示例账本。

## 从第一次录入到月底核对

1. **建立档案。** 在「终端管理」添加医院、药店及关联关系。客户可以手动填写，也可以粘贴名单，核对识别结果后保存。在「产品管理」设置规格、单位和分期结算价。
2. **选择产品。** 在看板切换产品后，纯销、进货、结算与录入表单一起切换。在「设置 → 业务管理」决定是否使用药店销售、进货和库存。
3. **录入业务。** 点右下角加号。纯销选医生，默认归入所属医院，选择关联药店后归入药店。进货直接选终端。跨月录入需要按月分配数量。
4. **月底盘点。** 选盘点日期，在同一张表里填一家或多家。空白表示跳过，0 表示实盘为零。看板汇总的是各家最近一次实盘，日期可能不同。
5. **核对账款。** 从结算页按医院查看医生余额。在个人账本查看纯销、付款和转账，在「数据管理 → 修改记录」核对更正前后的单据。

## 业绩、结算和库存怎么算

### 业绩

每个产品分别为医院、药店各选一种考核来源。以下例子中，医院纯销 120 盒、进货 150 盒，药店纯销 40 盒、进货 60 盒。

| 医院来源 | 药店来源 | 月度业绩 |
| --- | --- | ---: |
| 纯销 | 纯销 | 120 + 40 = **160 盒** |
| 纯销 | 进货 | 120 + 60 = **180 盒** |
| 进货 | 纯销 | 150 + 40 = **190 盒** |
| 进货 | 进货 | 150 + 60 = **210 盒** |

勾选进货终端决定哪些终端可以录入进货。取消勾选不会将该终端的考核来源自动改为纯销。查询自定义日期时，仅统计完整落在区间内的记录。

### 结算

医生应结算金额按**实际纯销量 × 对应期间的结算单价**计算。100 盒按每盒 80 元计，应结算 8,000 元。进货不产生医生结算。遇到跨价期的销量，请分段录入。

个人余额等于应结算减去已结算，再加转入、减转出。允许提前结算，负数显示为「超兑」。看板汇总各医生正余额，超兑不抵减其他医生的应付款。余额跨月保留，转账限同一产品。

### 库存

以盘点日营业结束为界。上次实盘 100 盒，期间进货 20 盒、纯销 30 盒，预计库存为 90 盒。若本次实盘 89 盒，差异为 **−1 盒**。补录会重算差异，实盘数量保持不变。详见[盘点方法与估算条件](docs/guide.md#终端库存)。

## 备份、换机与隐私

日常记账无需注册账号。普通业务表保存在手机上，未做整库加密，请设置设备锁屏。敏感自定义字段和保存的 WebDAV 凭据由设备密钥保护。

| 方式 | 用途 | 注意事项 |
| --- | --- | --- |
| 本地加密备份 | 手动导出或每日备份 | 保留最近 7 份自动备份，换机时请携带 .mtb 文件和密码 |
| WebDAV 云备份 | 上传到自己的 HTTPS 服务 | 支持手动、每日或每周备份，保留当前配置下最近 10 份自动备份 |
| 本机恢复点 | 升级或恢复前留存 | 依赖原安装环境，卸载前另存外部备份 |
| 表格交换 | 分析和对账 | 导出内容为明文，无法恢复完整账本 |

**恢复会替换当前账本。** WebDAV 用于备份，不会自动合并多台手机上的修改。备份加密前的数据上限为 32 MB。请妥善保管密码，操作前阅读[换机说明](docs/guide.md#webdav-备份与换机)。

## 更新与反馈

正式版包名为 `com.medtrack.app`。应用内更新会核对安装包摘要、包名、版本与签名，最后由 Android 提示确认安装。所有正式版及 SHA256SUMS 见 [Releases](https://github.com/woinjun/MedTrack/releases)。

遇到问题请[提交反馈](https://github.com/woinjun/MedTrack/issues)，附应用版本、Android 版本、复现步骤和预期结果。在「版本与关于」连续点三次版本号可导出日志。**请先移除个人信息，不要公开客户资料、账本、备份或授权码。**

<details>
<summary>开发环境与本地构建</summary>

使用 Kotlin、Jetpack Compose、Room 和 Hilt。准备 JDK 17、Android SDK 35 和 Build Tools 35.0.0，设置 `ANDROID_HOME` 或在本机 `local.properties` 指定 `sdk.dir`。

```sh
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core:model:test lintDebug
```

Windows 使用 `gradlew.bat`。调试版位于 `app/build/outputs/apk/debug/app-debug.apk`，与正式版包名不同。正式签名密钥不随源码提供。

[构建与发布](docs/release.md) · [验证记录](docs/validation.md) · [更新记录](CHANGELOG.md)

</details>
