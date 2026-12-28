# MedTrack 医药业务助手

个人使用、本地优先的 Kotlin / Jetpack Compose Android 应用。

## 当前版本

0.3.0-stage3 已开放客户档案、产品、销售渠道和销量统计。

## 安装体验

将 MedTrack-0.3.0-stage3-debug.apk 复制到 Android 10 或更高版本的手机，点开安装。已安装上一版时可直接覆盖安装。请保留原应用，卸载会清除本地数据与密钥。

从主页右下角点「＋ → 新增客户」。先填写姓名，再选医院。没有医院时点「新建医院」，保存后会自动选中。科室随医院联动。客户保存后可从看板或「设置 → 客户管理」找到。没有销量记录的客户归档后可永久删除。

在「设置 → 客户自定义字段」添加字段。单选和多选的选项每行一个。敏感字段用 Android Keystore 加密，详情页通过系统锁屏验证后短时查看。普通姓名、手机号与备注未加密，当前版本尚无加密备份，建议用虚构资料试用。

- 看板、销量、结算三个底部入口，可左右滑动。
- 三主页右上角只有设置；右下角底栏上方悬浮加号打开新增菜单。
- 新增菜单：销量、费用、结算录入以及新增客户、产品。
- 设置内保留档案管理与应用配置，无集中新增分组。
- 看板按未归档客户实时统计人数、建档医院数和本月新增。
- 业务空间名称、浅色/深色/跟随系统通过 Room 保存在本机。
- Room schema v3 支持从 v1、v2 逐级升级，保留旧档案和配置。

从右下角「＋ → 新增产品」保存产品，随后点「＋ → 销量录入」。可切换每日销量和月总量。销售渠道、单位在「设置 → 业务设置」中管理。年度起始月在「设置 → 统计设置」中修改。

同一客户、产品、渠道、月份已有日记录时，再录月总量会弹出选择框。日合计 30 盒和月总量 35 盒只能选一种。可到「销量 → 销量统计与明细」查看两种来源，点击未计入记录的「改用该来源」切换。选择整月查看月数据。作废会影响整笔分配，历史记录仍保留。

费用、预付款、导入导出和应用锁尚未开放。现阶段请用虚构数据试用。

## 开发与构建

Windows / Linux 均可使用 Gradle Wrapper。需要 JDK 17、Android SDK platform 35 与 build-tools 35.0.0，最低设备 Android 10（API 29）。

设置 JAVA_HOME 和 ANDROID_HOME，或在本机 local.properties 指定 sdk.dir。运行：

```sh
./gradlew assembleDebug testDebugUnitTest :core:model:test lintDebug
```

Windows 使用 `gradlew.bat`。依赖版本集中在 `gradle/libs.versions.toml`，兼容组合为 AGP 8.9.2 / Gradle 8.11.1 / Kotlin 2.1.20。首次构建和运行 Robolectric 测试需下载依赖。在 Windows 上建议解压到较短路径。如果 SQLite 测试受系统临时目录路径长度影响，可将本次终端的 JAVA_TOOL_OPTIONS 设置为 `-Djava.io.tmpdir=C:\Temp`，该目录需已存在并可写。

APK 位于 app/build/outputs/apk/debug/app-debug.apk。开发版包名 `com.medtrack.app.debug`，正式包名目前为开发暂定值 `com.medtrack.app`，发布前确认。Release 尚未配置签名或发布任务。

## 模块

- app：应用启动、Hilt 组装、UI 集成测试。
- feature/main：主导航、页面骨架、ViewModel。
- data：Repository 与本地依赖注入。
- core/database：Room entity/DAO/schema。
- core/model：领域配置与输入校验。
- core/designsystem：浅色/深色 Material 3 主题。

阶段一采用上述必要模块，后续按设计目录拆分具体业务 feature，避免空模块堆叠。

## 已确认业务约束

允许提前付款与超额付款；付款和抵扣分别建账，未抵扣部分为客户预付款余额，未来可抵扣同客户费用。禁止重复消耗预付款，不禁止超额付款。销量与个人费用金额独立。详细方案见 docs/product-design.md。

## 数据与发布

应用未申请网络、通讯录或外部存储权限；系统云备份与设备迁移排除本地数据，便携加密备份在后续阶段实现。禁止提交数据库、附件、真实客户数据、签名密钥。测试只用虚构数据。

源码仓库仅在本地初始化，尚未创建 GitHub 仓库或发布 Release。每阶段实际检查结果见 docs/validation.md。
