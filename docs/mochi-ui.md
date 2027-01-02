# Medtrack · Mochi 界面分支

基线为 3.6.0 (a647b6d)。正式版和预览版共用业务源码。预览通过构建参数获得独立包名 com.medtrack.app.mochi 和调试证书，不能读取正式版的私有目录，也不能用正式版更新覆盖。仅用示例数据或备份副本测试。WebDAV 仍能操作所配置的远端，测试请使用独立目录。

## 构建和回归

- 采用原 AGP 8.9.2、Kotlin 2.1.20、KSP 2.1.20-1.0.32、JDK 17、Compose BOM 2025.04.01、Material 3、minSdk 29 及 compileSdk/targetSdk 35。
- 在仓库根目录使用 Gradle 8.11.1 运行 `gradle -PmochiPreview=true testDebugUnitTest :core:model:test lintDebug :app:assembleRelease`。安装产物位于 app/build/outputs/apk/release。省略该属性即可恢复原有正式构建配置。
- VisualCheckTest 通过 Robolectric 和模拟账本将截图写入 app/build/preview。docs/screenshots 留作正式版对照。NavigationTest 覆盖原有滑动、动态导航、快捷新增和 320dp 宽度下 1.5 倍字体的导航操作。
- 手机复测请覆盖软件键盘收起、切换系统深浅色、按住底栏滑动、盘点数量输入、云端备份恢复、会触发系统权限的凭证及安装流程。自动化测试不能验证实际 GPU 帧率和系统安全界面。

## 依赖选择

[官方 0.8.8](https://github.com/feice11/mochi-compose/tree/v0.8.8) Android AAR 的 minCompileSdk 为 36，POM 使用 Kotlin 2.3.21 和 Compose BOM 2026.02.00。0.2.0 使用与当前项目相同的 BOM，但 POM 声明 Kotlin 2.3.0。为保留现有 Kotlin、Hilt、Room、KSP 和编译 SDK，选用 [0.2.0 源码](https://github.com/feice11/mochi-compose/tree/v0.2.0) 的组件子集与现有 Material 3 互操作，未使用新版二进制包或 mochi-m3。没有跳过元数据检查。

- core/designsystem 中 ui.feice.mochi 目录取自 Maven Central 的 io.github.feice11:mochi-compose:0.2.0:sources，Apache 2.0，© 2026 mochi-compose contributors。源码包 SHA-256 为 a5c359519252c1b9a93a73ce30e0311c1108e0cb6cfdbcff3ca80249fa0172c9。
- com.kyant.capsule 目录来自 io.github.kyant0:capsule:2.1.3:sources，Apache 2.0，Kyant0。源码包 SHA-256 为 219abe78d1c13b11d3fa976b527e4988e85c8b59ecabdb3b245293712fcfac79。
- Lucide.kt 的路径由 lucide-static 0.468.0 的 SVG 转换，并保留每条路径独立的坐标原点。图标在使用时构建并缓存。ISC 和 Feather MIT 许可见 app/src/main/assets/Lucide-LICENSE.txt，Apache 2.0 见同目录 Apache-2.0.txt。许可可在版本与关于中查看。
- 本地适配仅供本应用使用。MedTrackTheme 将同一色板供给 MochiTheme 和 MaterialTheme。MochiTabBar 保留 pager 和标签语义，MochiListSection、MochiListRow、MochiSwitch、MochiSegmentedControl 供设置、数据和业务页面复用。长文本与大字体沿用可换行按钮。输入框、日期、弹窗、底部面板继续使用 Material 3 及统一主题，保留原有路由和表单校验。
- 将 ImmutableList 参数调整为只读 List，移除独立取色、独立窗口刷新率控制、导航遮罩和全屏背景采样。仅在底栏保留局部光泽与弹性融合，未接入 Backdrop 背景折射。API 33 以下或软件画布使用非着色器绘制。未引入展示应用、整套图标库或新联网组件。
