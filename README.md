<div align="center">

# Medtrack

**面向个人医药业务的 Android 账本**

按产品跟踪目标、医院与药店的纯销、进货和实盘库存，逐笔核对结算与余额。

[![版本](https://img.shields.io/badge/Medtrack-2.2.0-2369d8)](https://github.com/woinjun/MedTrack/releases/latest)
![平台](https://img.shields.io/badge/Android-10%2B-218455)
![构建](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-6951bc)

**[下载正式版 APK](https://github.com/woinjun/MedTrack/releases/download/v2.2.0/MedTrack-2.2.0.apk)**　·　[版本说明与校验文件](https://github.com/woinjun/MedTrack/releases/latest)　·　[反馈问题](https://github.com/woinjun/MedTrack/issues)

</div>

## 应用预览

| 终端库存 | 库存盘点 | 盘点历史 |
| :---: | :---: | :---: |
| ![终端库存](docs/screenshots/inventory.png) | ![库存盘点](docs/screenshots/stocktake.png) | ![盘点历史](docs/screenshots/stock-detail.png) |

| 看板 · 目标与趋势 | 纯销 · 医院与药店 | 进货 · 终端汇总 |
|:---:|:---:|:---:|
| ![看板](docs/screenshots/home.png) | ![纯销](docs/screenshots/sales.png) | ![进货](docs/screenshots/orders.png) |

| 结算 · 未结余额 | 个人账本 · 逐笔核对 | 备份 · WebDAV |
|:---:|:---:|:---:|
| ![按医院查看未结算金额](docs/screenshots/balance.png) | ![个人账本](docs/screenshots/personal.png) | ![WebDAV 设置](docs/screenshots/webdav.png) |

| 版本与关于 | 数据管理 | 修改记录 |
|:---:|:---:|:---:|
| ![版本与更新](docs/screenshots/about.png) | ![本机数据与备份](docs/screenshots/data.png) | ![修改前后对照](docs/screenshots/changes.png) |

[查看录入、常用客户、日期选择及深色模式截图](docs/screens.md)

截图由 Android 界面测试在示例账本中生成。机构、人物和金额均为虚构数据。

## 从第一笔记录开始

1. **建立档案**　在设置中添加医院和药店。药店可以关联多家医院。客户支持手动填写、乱序名单识别、逐行校对和自定义字段。
2. **设置产品**　填写名称、规格、单位和分期结算价。按产品决定是否启用药店销售和进货管理，再选择考核来源。
3. **录入业务**　在看板选择产品、填写本月目标。点右下角的加号，选择纯销、进货或结算。选客户时会按当前产品的业务记录推荐最多三位常用客户。切换产品后，底栏各页和录入表单会一起切换。
4. **核对数据**　点看板业绩数字进入详情。点来源卡片查看该项总量及各终端数量。进入纯销页的「各医院纯销」，选择一家医院，即可按客户或科室查看。
5. **备份账本**　首次录入后建议创建一份加密备份并另存密码。日常记账无需注册账号，也无需持续联网。

## 业绩与结算怎么算

同一种产品，医院和药店可以各选一种考核来源。每类终端只计一次。假设本月医院纯销 120 盒、进货 150 盒，药店纯销 40 盒、进货 60 盒。

| 医院考核来源 | 药店考核来源 | 本月业绩 |
| --- | --- | ---: |
| 纯销 | 纯销 | 160 盒 |
| 纯销 | 进货 | 180 盒 |
| 进货 | 纯销 | 190 盒 |
| 进货 | 进货 | 210 盒 |

- **纯销** 默认归入客户所属医院，选择关联药店后记入药店纯销。整月与分段记录重叠时，可按界面提示补录或核对整月数据。区间查询只包含完整落在所选期间内的记录。
- **库存**　在「设置 → 业务管理」按产品开启库存管理并勾选盘点终端。从右下角加号进入库存盘点，同一张表可记一家或多家。看板和进货页可查看最近实盘。关闭后保留历史。详见[盘点与核对方法](docs/guide.md)。
- **进货** 按医院或药店记录，不分摊给医生，也不计入结算。每个产品的业务开关按月生效，已结束月份保留当时的规则。
- **结算** 按实际纯销量乘以对应期间的单价计算。例如 100 盒按每盒 80 元计，应结算 8,000 元。已有销量保留成交时的结算价，未结余额跨月延续。
- **个人账本** 余额等于应结算减已结算，加转入、减转出。允许提前结算，负余额显示为「超兑」。医院和看板只汇总正余额。转账限同一产品，修改和删除可在数据管理中查看操作记录。

## 安装与升级

支持 **Android 10 及以上**。从 [GitHub Releases](https://github.com/woinjun/MedTrack/releases/latest) 下载 APK，按系统提示安装。正式版包名为 `com.medtrack.app`。

> 升级前先在「设置 → 数据管理」导出加密备份并妥善保存密码。保留旧应用，使用相同签名的正式包直接覆盖安装。调试版与正式版使用不同包名，迁移时请使用备份恢复。

「设置 → 版本与关于」支持检查更新、下载和打开仓库。应用会检查下载文件的摘要、包名、版本和签名，再由 Android 系统请求安装确认。亦可使用发布页提供的 `SHA256SUMS` 手动核对。

## 备份与隐私

| 方式 | 适用场景 | 使用说明 |
| --- | --- | --- |
| 本地加密备份 | 换机、手动留存 | 导出 `.mtb` 文件，可开启每日自动备份，保留最近 7 份自动备份 |
| WebDAV 云备份 | 自选远端存储 | 手动上传或每天、每周自动上传，校验通过后保留当前配置下最近 10 份自动备份 |
| 本机恢复点 | 升级或恢复前留存 | 依赖原安装环境，卸载前请另存外部备份 |
| 表格交换 | 分析和对账 | 表格为明文，只导出所需字段。整库恢复请使用加密备份 |

在「数据管理 → WebDAV 云备份」填写 HTTPS 服务地址、用户名、授权码和目录，测试连接，另设备份密码后保存。选择「立即备份」完成首次上传。换机后填写相同的服务信息和目录，在「查看云端备份」中选择文件，输入创建时的密码预览。**确认恢复会替换整个账本**，应用会先在本机建立恢复点。

自动任务由 Android 调度，可能因省电策略或网络条件延后。WebDAV 用于保存备份，不能实时合并多台设备上的修改。手动上传的备份需自行管理。

业务数据默认保存在本机。普通业务表没有整库加密，请设置设备锁屏。敏感自定义字段、保存的 WebDAV 凭据和备份密码使用设备密钥保护。备份加密前的数据上限为 32 MB。忘记备份密码可能导致无法恢复。

## 问题反馈

请在 [Issues](https://github.com/woinjun/MedTrack/issues) 中说明应用版本、Android 版本、操作步骤和预期结果。连续点击版本号三次可导出诊断日志。提交前请检查并移除个人信息，切勿公开真实客户资料、备份文件、授权码或签名密钥。

## 开发与构建

使用 Kotlin、Jetpack Compose、Room 和 Hilt。构建环境需要 JDK 17、Android SDK 35、Build Tools 35.0.0。设置 `ANDROID_HOME` 或在本机 `local.properties` 指定 `sdk.dir`。

```sh
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest :core:model:test lintDebug
```

Windows 使用 `gradlew.bat`。调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。正式签名由维护者在本地完成。

[详细使用说明](docs/guide.md) · [更新记录](CHANGELOG.md) · [构建与发布](docs/release.md) · [验证记录](docs/validation.md)
