# MedTrack 0.1.0-stage1 验收记录

开发版包名为 com.medtrack.app.debug，最低 API 29，目标 API 35。构建使用工作区内的 JDK 17、Gradle 8.11.1、Android SDK 35 与 Build Tools 35.0.0。

## 实际构建

执行 `gradle --no-daemon --console=plain assembleDebug testDebugUnitTest :core:model:test lintDebug --continue --max-workers=3`。最终构建成功，270 个任务中 40 个执行，230 个复用已有结果。5 个 Android 模块的 Lint 报告均无问题。

| 检查 | 结果 |
|---|---|
| AppPreferencesTest | 3 项通过，覆盖名称去空格、空值和长度限制 |
| DatabasePersistenceTest | 2 项通过，关闭并重开文件数据库后名称与主题一致 |
| LaunchTest | 2 项通过，启动真实应用类和主 Activity，编辑并保存设置、返回、重建 Activity 后验证名称和深色选项 |
| NavigationTest | 6 项通过，覆盖三页切换和左右滑动、加号与齿轮位置、设置和结算录入入口、返回原主页 |
| 合计 | 13 项通过，0 项失败，0 项跳过 |

Android 相关测试分别在 Robolectric API 29 和 35 下运行。结算入口测试先确认按钮可见，再调用 Compose 的语义点击动作。它验证路由及返回，不代表已经验证实体屏幕触控。最初的文件数据库测试因 Windows 临时路径过长失败，调整到短路径后通过。

## 构建产物

交付文件 MedTrack-0.1.0-stage1-debug.apk 通过 apksigner 的 v2 签名验证和 zipalign 的 4 字节对齐检查。SHA-256 为 `7C65A05F21A62302F694E20EFF2E8F91CD03521B0E510B86F3DC5E26AF8E7267`。

## 尚未验证或开放的内容

ADB 未发现已连接设备，工作区没有 Android 模拟器，尚未完成真机或完整系统镜像的安装、触控与视觉验收。调试版用于体验导航和设置。客户、产品、销量、费用和结算仅开放页面入口，不保存业务记录。预付款规则已在设计文档中保留。下一阶段为客户档案、医院科室与自定义字段。
