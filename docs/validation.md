# Medtrack 4.1.0 验证记录

- 191 项自动化测试通过，失败和跳过均为 0。Lint 无错误和警告。执行了 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。
- 在 4.0.0 上复现从结算切至仅兑现时费用卡片未显示的问题。4.1.0 在 Android 10 和 15 模拟环境下通过相同回归测试。还覆盖了关闭最后一个费用功能、快速切换六次和费用页前方的流向入口消失等场景。返回测试按页面顺序等待上一步完成。
- 使用示例账本核对纯销 1,280 盒、进货 1,030 盒及切换产品时的医院和药店分项。SQLite 模拟数据含 30 万条纯销、8 万条进货、10 万条费用和 2 万条盘点记录，按产品查询与全量统计一致。
- 沿用 4.0.0 正式签名、权限与数据库结构。包名 com.medtrack.app，版本码 40，已检查对齐、DEX 和关键类。共 9174738 字节，SHA-256 为 302ef1275706b8c50e0e1729bf5f9ac70fe3eb0908ed98d808a99205171b16de。
- 未在实体手机上实测覆盖安装、实际 GPU 帧率、系统进程回收或第三方 WebDAV。建议升级前导出加密备份。

# Medtrack 4.0.0 验证记录

- 185 项自动化测试通过，失败和跳过均为 0。Lint 无错误和警告。构建任务包括 testDebugUnitTest、:core:model:test、lintDebug、:app:assembleRelease。
- Android 10 与 Android 15 模拟环境覆盖新增录入、业绩趋势、转账、备份恢复与动态导航，以及 320dp 宽度、150% 字号下的底栏与设置入口。页面截图使用模拟账本。
- 与 3.6.0 对比，数据库、数据层、核心业务模型及权限列表未改动。安装包签名证书相同，包名 com.medtrack.app，版本码 39。已检查文件对齐、DEX 与关键类。
- APK 共 9141970 字节，SHA-256 为 27bb2d1bca5c5cf2785cad26d219b9d7e2aa504d1b6e648cc59aed52f657c170。
- 未在实体手机上实测覆盖安装、GPU 动画与第三方 WebDAV。升级前建议导出加密备份。预览版与正式版数据隔离。

# Medtrack 3.6.0 验证记录

- testDebugUnitTest、:core:model:test、lintDebug、:app:assembleRelease 通过。183 项测试，0 失败、0 跳过。Lint 0 错误、0 警告。
- Android 10 和 15 的 Robolectric 测试覆盖旧数据库升级到 Room 21、转账双方、跨产品余额清零、超兑、修改后再确认、备份恢复、手动到账以及医院删除的 8 种勾选组合。旧版兑现流水的金额保持不变，调整标记默认为关闭。
- 50 万条业务记录的 SQLite 检查通过，单产品纯销口径和全量查询对照一致。示例截图使用模拟数据。
- 包名 com.medtrack.app，版本码 38。安装包 8503035 字节，签名证书与 3.5.0 一致。已验证对齐、DEX 和关键类。SHA-256 为 7406dde2d37e401ae1c853b0399937454c10e83958b6b8a45e8e0cb6b0418b44。
- 尚未实测实体手机覆盖升级、第三方 WebDAV 服务或真实用户账本。升级前请保留加密备份。请参阅[真机复测清单](device-acceptance.md)。

# Medtrack 3.5.0 验证记录

- testDebugUnitTest、:core:model:test、lintDebug 与 :app:assembleRelease 均通过。共 177 项测试，0 失败、0 跳过，Lint 0 错误、0 警告。
- Android 10 和 15 的 Robolectric 回归覆盖更改进货终端后立即打开录入、月度追加和替换，以及跨产品报表与账本核对。另有金额精度和溢出边界测试。
- scripts/volume-check.mjs 在内存 SQLite 生成 50 个产品共 50 万条业务记录，其中纯销 30 万、进货 8 万、账款 10 万、盘点 2 万。对照单产品纯销合计一致，返回行数从 300,000 降至 6,000。索引、排序、外键和 quick_check 均通过。该结果仅反映模拟数据的查询范围，不代表手机端耗时。
- 版本码 37，包名 com.medtrack.app，沿用 Room 20 与备份格式 19。正式包 8437499 字节，通过签名、对齐、DEX 校验和关键入口类检查，签名证书与 3.3.1 一致。SHA-256 为 badd2202e1fa5ea2f268e1511e0ef9af5bff39e97eab2b9e96f8fa57ae2cf4ee。
- 未做实体手机覆盖升级、冷启动与帧率测量，也未连接真实 WebDAV 服务。详见[真机复测清单](device-acceptance.md)。

# Medtrack 3.3.1 验证记录

- testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease 运行成功。174 项测试通过，0 失败、0 跳过。Lint 0 错误、7 条警告。
- Android 10 与 15 的 Robolectric 测试检查按月切换、趋势勾选和快捷范围、纯销筛选、盘点入口与深色设置持久化。Android 15 的示例截图覆盖个人对账单、趋势、进货、库存与新增录入。
- 本版沿用 Room 20 和备份格式 19。包名 com.medtrack.app，版本码 36。APK 已验证对齐与签名，证书与 3.3.0 相同。SHA-256 为 df2ab8dede35af0eeeab7689d7628e237920fade9a44a6f8732f9673278b131c。
- 没有验证实体手机覆盖升级、主题切换闪烁、相册和系统分享接收效果，详见[真机复测清单](device-acceptance.md)。

# Medtrack 3.3.0 验证记录

- testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease 均成功。172 项测试通过，无失败、无跳过。Lint 0 错误、6 条警告。
- Room 20 覆盖从 19 升级。Android 10 与 15 的 Robolectric 测试覆盖公司规则、到账与开关的备份、清空、恢复，重复到账拦截和撤销。
- 验证进货与纯销组合、医生实际兑现、提前付款、转账、期初与跨月边界。跨盘点日的整月数据提示待核对，单列实盘数。
- 界面测试覆盖多产品同步、动态费用底栏、手动到账、目标编辑和即时保存。截图均为模拟业务记录。
- 使用 Room 20 的表结构运行 scripts/volume-check.mjs，验证 10 万条纯销、2 万条进货、5 万条账务和 1 万条盘点的内存库查询、汇总与完整性。
- com.medtrack.app 版本码 35，已核对对齐及 3.2.1 签名一致性。正式 APK 的 SHA-256 为 cd898ae75bd89a870faa0ddfd3af818f36c21edf062e8c84ee2b63b38e3a76af。
- 未在实体手机验证覆盖安装、帧率、系统分享及真实 WebDAV 服务，参见[真机复测清单](device-acceptance.md)。

# Medtrack 3.2.1 验证记录

- testDebugUnitTest、:core:model:test、lintDebug、:app:assembleRelease 均成功。162 项测试通过，0 失败、0 跳过。Lint 无错误，6 条非阻断建议。
- Room 19 增加终端考核范围与月度指标。数据库模块 38 项测试通过，覆盖从 18 升级和保留客户排序。加密备份格式 18，验证名单、空名单、未指定药店、总目标与终端目标恢复。
- 测试核对医院进货 150、药店纯销 40 的组合业绩为 190，排除药店后为 150，原始纯销与进货分别保留 160、210。另测期初超兑、转入转出、整月入账日、待定价和选择性显示明细。
- Android 10 和 15 的 Robolectric 用例覆盖修改总目标和保存考核来源后的看板结果。Android 15 Compose 截图使用虚构数据，覆盖趋势、产品管理、业绩管理和对账单预览。
- Node.js 24 运行 scripts/volume-check.mjs，Room 19 内存库核对 10 万条纯销、2 万条进货、5 万条账务、1 万条盘点，以及排序与数据库完整性。未测量实体设备帧率。
- 正式 APK 包名 com.medtrack.app，版本码 34。已核验对齐、包名、版本和签名，证书与 3.0.0 一致。SHA-256 为 91e7f8acc7be81144630ab6b36d16c8f3d1559ab653f3a0ad668a553fdbbc504。
- 未接入实体 Android 设备，未验证实体手机覆盖安装、相册写入、系统分享接收端和真实 WebDAV 服务。参见[真机复测清单](device-acceptance.md)。

# Medtrack 3.0.0 验证记录

- 执行 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。158 项测试通过，0 失败、0 跳过。Lint 无错误，7 条提示涉及 Kotlin 扩展用法、Compose 命名和 Modifier 工厂。
- Room 升级到 18，新增从第 17 版迁移的回归用例。Android 10 与 15 的 Robolectric 测试覆盖医院排列、科室可见位置交换、跨院与过期顺序拒绝、加密备份恢复及内容摘要随数据变更。
- 用 Android 15 的 Compose 测试模拟连续长按拖动，从数据库回读确认客户顺序。产品恢复后等待列表更新，再检查在用页。仓库截图来自测试账本。
- 使用 Node.js 24 运行 scripts/volume-check.mjs，按 Room 18 结构创建内存 SQLite 库。100 家医院、300 家药店、1,000 名客户、50 个产品、10 万条纯销、2 万条进货、5 万条账本记录和 1 万条实盘。逐产品核对数量或金额总和，检查医院排序联动和 quick_check。该检查不测量手机性能或大文件备份容量。
- 包名 com.medtrack.app，版本码 33。通过 zipalign、apksigner 与 aapt 核验，签名证书与 2.5.0 一致。保留现有非混淆构建配置。
- 未执行实体手机覆盖安装、真实 WebDAV 服务器轮换及多机型触控、输入法和拼音测试，详见[真机复测清单](device-acceptance.md)。

# Medtrack 2.5.0 验证记录

- Gradle 完成 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。154 项通过，零失败、零跳过。数据模块保留三条 KTX 建议。首轮 Android 10 转院录入用例导航超时，明确等待设置入口前后界面空闲后整套复测通过。
- 使用 Android 15、390 × 900 dp 测试布局，比较趋势、看板未结算、纯销、进货、库存和结算六张卡片的实际宽高，并断言本月业绩更高。检查库存总览不含搜索终端。
- 在 Android 10 与 15 的 Robolectric 环境从 1 至 16 各历史结构升级到 Room 17。检查既有客户、纯销、进货、实盘、进货排除和分配记录。加密备份继续使用格式 16。
- 比对导出的 16 与 17 结构，28 张表仅索引变化。用本机 SQLite 在新结构上检查 EXPLAIN QUERY PLAN，纯销查重命中组合索引，纯销、进货、账本和实盘按日期排序均采用对应索引。没有测量真机提速幅度。
- 正式包 com.medtrack.app，版本码 32。zipalign、apksigner 校验通过，证书与 2.2.3 相同。未在实体手机安装，未连接真实 WebDAV 服务。

# Medtrack 2.2.3 验证记录

- 执行 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。152 项通过，零失败、零跳过。数据模块仍有 3 条 KTX 建议。
- Android 10 和 15 的 Robolectric 用例覆盖取消选择后重开、进货终端确定后立刻返回、连续切换开关、关闭进货后单独盘点。回归时发现延迟返回曾在非主线程执行，修正后完整测试通过。
- 新增业务设置事务用例，核对关闭再启用后的终端关联、模块隔离、无效终端回滚和进货排除项清除。数据库结构仍为 16。
- 使用虚构账本生成 Android 界面截图。未在实体设备测量帧率、检查系统安装或连接真实 WebDAV 服务。
- 正式包 com.medtrack.app，版本码 31。zipalign 与 apksigner 校验通过，签名证书与 2.2.2 一致。

# Medtrack 2.2.2 验证记录

- Gradle 完成 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。150 项通过，无失败或跳过。数据模块保留 3 条 KTX 建议，版本链接图标有既有弃用提示。
- 首轮 Android 10 与 15 测试发现目标标签和数值合并、业绩数字与单位分开影响界面识别。调整语义后，分别从目标文字和圆环编辑，复核进货计入业绩且不产生结算。
- 使用虚构账本重新生成 Android 界面截图并核对看板。未在实体手机验证。未修改数据库或业务计算。
- 正式包 com.medtrack.app，版本码 30。zipalign 和 apksigner 校验通过，签名证书与 2.2.1 一致。

# Medtrack 2.2.1 验证记录

- Gradle 完成 testDebugUnitTest、:core:model:test、lintDebug、:app:assembleRelease。150 项测试通过，无失败、无跳过。数据模块仍有 3 条非阻断 Lint 建议。
- 在 Android 10 和 15 的 Robolectric 环境验证结构 15 升级到 16，核对原有盘点开关、终端关联、实盘数和默认进货权限。加密备份恢复后核对终端排除项和无进货确认。
- 测试勾选进货终端、跨产品隔离、交叉日期提示、整月与分段择一、重复提交及跨月失败回滚。501 家终端分批盘点时，最后一家数据非法会撤销整批写入。
- 验证补录进货撤销无进货确认。用正式版计算代码复核四种来源组合、跨月缺失和三个月各仅一天记录的估算边界。
- 首轮扩展测试发现 Robolectric 重置 SQLite 时仍有上个用例的 Room 刷新任务。界面测试现在先关闭页面与测试数据库，再结束用例，随后整套复测通过。
- 截图和测试只使用虚构数据。未在实体手机上验证输入法与系统升级体验，未连接真实 WebDAV 服务，未测量真机性能增幅。

# Medtrack 2.2.0 验证记录

- Gradle 执行 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease 成功。140 项通过，零跳过。数据模块仍有 3 条非阻断 Lint 建议。
- Room 结构升级到 15，保留旧结构文件并测试从 14 升级。用加密整库备份恢复产品开关、终端关联和实盘数，核对清空测试账本后的库存状态。
- Android 10、15 的 Robolectric 测试覆盖关闭进货后启用库存、选择医院、录入实盘、同日覆盖到零、隔离产品和停用保留。另测跨盘点日、药店归属、缺少纯销、差异与可用天数。客户新增覆盖粘贴一人回填、多人修改确认和重复导入。
- 用虚构账本在 Android 15 环境渲染库存汇总、盘点和历史界面。未连接实体手机，未使用真实业务账本或远端 WebDAV 服务器验证。

# Medtrack 2.1.2 验证记录

- 在 Android 10 和 Android 15 的 Robolectric 环境验证带表头和无表头的乱序识别、逐人修改、二次校验、确认入库、重复导入及旧格式兼容。两种环境都覆盖了修改识别结果后只保存更正姓名的路径。
- 使用虚构长药店名检查纯销和进货表单。验证推荐客户、医院输入框获得焦点后显示建议、快捷日期在自定义区间下方，以及个人账本去掉重复入口。测试表头拦截和正常药店名称区分。
- 2.1.1 已覆盖版本与关于、隐私说明、开源许可、数据管理、导入导出和修改记录。测试示例与界面截图均来自测试数据库。
- 账本结构仍为第 14 版。未连接用户设备或读取用户账本，无法回溯用户设备中异常药店名称的唯一来源。超长名称、大字体、输入法和系统返回仍需在真机上确认。

# Medtrack 2.1.0 验证记录

- 本地执行 Gradle 的 testDebugUnitTest、:core:model:test、lintDebug 和 :app:assembleRelease。128 项测试通过，未跳过。Lint 无错误，数据模块保留 3 条 Uri.parse 的 Kotlin 扩展写法建议。
- 在 Android 10 和 Android 15 的 Robolectric 环境检查连续点击设置后只打开一层、返回、录入、产品开关及版本页。README 截图来自 VisualCheckTest 的内存示例账本。
- 通过模拟 WebDAV 请求验证目录创建、中文路径、列表筛选、上传回读和校验不符的处理。检查拒绝明文 HTTP、路径穿越和地址中携带的凭据。账本继续采用第 14 版数据库和已有加密备份格式。
- 尚未连接真实 WebDAV 服务商或在实体手机上测试。需另行验证厂商后台调度、网络中断、跨设备恢复、连续多日的保留策略、安装升级和实际掉帧情况。大数据汇总测试只验证计算结果。

# Medtrack 1.9.2 验收要点

- 医生未选药店时计入医院。只列出所属医院绑定的启用药店，换客户清空选择。药店改名、停用和重新绑定不改历史销量。
- 在纯销查看客户、科室和药店，核对两类来源合计。单日、同月和跨月进货核对结束日期及备份恢复。

# Medtrack 1.9.1 验收要点

- 同一客户转院前后选择单日、跨变更日期和整月，核对全部计入和分配的结果。未完成分配应整笔回滚。
- 销售日期选择本月，已有 30 支时填写 35 支，补录统计 65 支，核对整月统计 35 支。
- 日志只记录操作阶段、归属数量及错误位置，不输出姓名、金额、备注或销量。

# Medtrack 1.9.0 验收要点

- 检查更新主接口和备用路径，验证连点三次导出日志，日志中不应出现业务内容。
- 在客户名单新增、编辑，进入自定义字段后返回检查未保存的输入。核对个人账本和删除确认。

# Medtrack 1.8.9 验收要点

- 医院纯销 7、医院进货 20、药店纯销 13、药店进货 50 时，四种选择的结果应为 20、33、57、70。关闭区分院内外后不可新增药店进货。
- 新增客户空表单直接返回，修改后确认一次退出。批量粘贴、归属历史和版本页检查小屏显示。
- 当前版本页仅显示该版本更新日志。检查公开版本，确认下载、签名校验和系统安装授权。

# Medtrack 1.8.8 验收要点

- 从 1.8.5 覆盖升级。历史药店自动出现在终端管理，未指定药店的院外销量不新建终端。
- 选择同一产品、月份，分别为医院和药店录入进货；核对重叠提醒只在同一终端触发。检查停用、恢复和重命名后的记录。
- 选择医生，分别录入院内、院外指定药店和院外不指定药店的纯销，核对医生结算与所属医院。
- 选择纯销、进货和组合，核对当月试算，确认历史月份不因切换产品而变化。

# Medtrack 1.8.5 验收要点

- 从 1.8.1 覆盖升级，核对历史月份业绩、院外记录、医生余额与旧备份。新版备份格式为 10，旧版无法读取。
- 切换产品，核对当月纯销、业绩与未结算。进货页、医院明细、进货录入和导出均无渠道选项。
- 同一医院逐笔切换整月进货，核对保留旧记录、改用新记录及恢复明细。新进货在组合考核中只计一次。
- 连续批量新增两次，检查重复提示、医院详情和客户账本。无业务客户删除后不可恢复。
- 真机检查 GitHub 登录、无权限、签名不符、取消安装及同签名覆盖升级。

# Medtrack 1.8.1 本地验收

- com.medtrack.app，版本号 17。沿用 1.8.0 签名，APK v3 签名和 zipalign 验证通过。SHA-256 为 `ca286a0b67d4c54aa23fd75e02925c1c95cd60f7f989a540a53b4dfeed0bc14e`。
- 最终 assembleRelease、testDebugUnitTest、core:model:test 和 lintDebug 通过。100 项测试，0 失败、0 跳过。data 有三条 UseKtx 建议。
- Android 10、15 模拟环境核对产品和医生删除、恢复前后的销量、进货、归属、付款和转账余额。界面测试覆盖两类档案的删除恢复。新增产品测试曾有一次超时，专项及全量复测通过。未进行真机覆盖升级。

# Medtrack 1.8.0 本地验收

- 版本号 16，包名 com.medtrack.app。正式 APK 延用 1.7.0 的签名，v3 签名和 zipalign 验证通过。SHA-256 为 `8a97c3897ef59d8acdfea4d32246a5c9703e8112f4d48dbe2008009507af26da`。
- assembleRelease、testDebugUnitTest、core:model:test、lintDebug 通过。98 项测试通过，0 失败、0 跳过。Lint 有三条 UseKtx 建议和一条 Modifier 参数顺序建议。
- 自动化检查覆盖动态底栏、看板业绩详情及医院下钻。尚未在实体手机上验证覆盖升级。

# Medtrack 1.7.0 本地验收

- 版本号 15，包名 com.medtrack.app。正式 APK 使用与 1.6.1 一致的 v3 签名，zipalign 通过。SHA-256 为 `fe12b389ef51324ba77a1001778d834f942677a0ed60e5366560583d9deb1e08`。
- assembleRelease、testDebugUnitTest、core:model:test、lintDebug 通过。98 项测试通过，0 失败、0 跳过。data 保留三条 UseKtx 建议。
- 验证 Room 1 至 8 升级到 9、开关和历史规则、进货留档、账款核对、加密备份和恢复。
- Robolectric API 29、35 验证同页连续粘贴、退出重进、异常行、同名跨医院和科室、重复号码与提交时复核。使用虚构数据，未在实体手机上覆盖安装。

# Medtrack 1.6.1 本地验收

- 版本检查、assembleRelease、testDebugUnitTest、core:model:test、lintDebug 通过。92 项测试通过，0 失败、0 跳过。data 模块保留 3 条 UseKtx 建议。
- Room 1 至 7 升级到 8 测试通过。验证旧版销量与单价保留、四种考核组合、单渠道不考核、产品与月份隔离、进货重复核对、整月切回逐笔、进货导出、加密备份恢复和清空。
- Robolectric API 29、35 验证由整月进货形成业绩但不影响结算、按医院和科室查看纯销等操作。API 35 用虚构数据渲染 14 张页面图。未做实体手机覆盖安装。
- 正式包 com.medtrack.app，versionCode 14。v3 签名与 1.6.0 一致，zipalign 通过。APK SHA-256 为 `2c068dae3732b2fe2a5c354f1767fb35d7102cf9c58eb126a8442107f4bbf8d8`。

# Medtrack 1.6.0 本地验收

- 版本检查、assembleRelease、testDebugUnitTest、core:model:test、lintDebug 通过。86 项测试通过，0 失败、0 跳过。data 模块保留 3 条 UseKtx 建议。
- 已验证 Room 1 至 6 升级到 7。验证跨月分段回滚、单月价格覆盖后恢复、已录单价保留、产品隔离、转账限额与幂等、超兑、业务数据清空和加密备份恢复。
- Robolectric API 29 和 35 验证了客户与产品创建、目标二次编辑、按医院及科室查看销量、无销量提前结算等操作。API 35 使用虚构资料绘制 12 张界面图。未在实体手机上覆盖安装。
- 正式包 com.medtrack.app，versionCode 13。v3 签名证书与 1.5.2 相同，zipalign 校验通过。本地 APK 的 SHA-256 为 `41172aa0cbe65052e0e045d616c45a6c48c5790183c89d246e1a3737aafac823`。

# MedTrack 1.5.2 本地验收

- 构建成功，82 项测试全部通过，无跳过。Lint 无错误，保留 3 条警告。
- 已检查销量录入、客户选择和筛选、按医院查看医生未结算金额等流程。包含跨医院余额测试。
- 使用 Robolectric API 35 原生绘图和虚构数据生成 10 张浅色界面图，尚未真机验证。
- versionCode 12，包名和签名延续上一版。APK v3 签名和 zipalign 校验通过。SHA-256 为 `5bb670d4ea1c6c0abd35155c58d68aa257e56151df9dfa726dfe5c1b717d4220`。

# MedTrack 1.5.1 界面验收

- 本地构建及 80 项测试通过，无失败、错误或跳过。Lint 无错误，保留 3 条 UseKtx 建议。
- Robolectric API 35 原生绘图使用 390 × 810 dp 中文浅色配置，已检查看板、销量、结算和设置截图。图中使用虚构数据。深色外观切换已通过交互测试，真机仍待复核。
- versionCode 11，正式包名与签名未变。APK v3 签名和 zipalign 通过。SHA-256 为 `18c37df0fdf100236290b6ea1384821f7a6f29cbc7339b4f32585e16b27aa07d`。

# MedTrack 1.5.0 本地验收

- 版本脚本、Release 构建、testDebugUnitTest、core:model:test、lintDebug 通过。79 项测试，无失败、错误或跳过。Lint 为 0 错误、3 条 UseKtx 提示。
- Robolectric API 29 和 35 覆盖旧库升级、月目标重复修改、分段单价、名单预演、医院下钻、颜色切换、提前付款、预付款抵扣及新备份恢复。
- 1.0.0 与 1.5.0 正式 APK 的包名 com.medtrack.app 和证书 SHA-256 一致，版本号 9 升至 10。v3 验签、zipalign 4 字节检查通过。
- APK SHA-256 为 `abe7fc1118f66573602661c7e807b4b25d40bdaa29964d675e6e185eb8957a0f`。
- 未在真机覆盖安装，也未使用实际旧版 .mtb 文件验证恢复。请先保留 1.0.0 加密备份，详见 device-acceptance.md。

# MedTrack 1.0.0 自用签名版

- 正式包 com.medtrack.app，versionCode 9，最低 API 29。数据库沿用 v5。
- 版本检查、Debug 和 Release 构建通过。75 项测试通过，无失败、错误或跳过。Lint 为 0 错误、3 条 UseKtx 提示。
- apksigner 验证 v3 签名通过，zipalign 4 字节检查通过，aapt 未显示 debuggable。
- 证书 SHA-256 为 `69531df282ff5cde9a6fd94a7146246b95c168a2a98346ace16a601adbe5e453`。
- APK SHA-256 为 `60307020295e71fdb71dddb1b7a18796cce4c45ef554a005f40063af087df42a`。
- 用户反馈测试版在手机上无明显问题。正式版真机安装和跨包迁移尚未验证，操作见 README。

# MedTrack 0.8.0-stage8 本地验收

执行 `assembleDebug :app:assembleRelease testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功。462 个任务中 59 个执行，403 个复用结果。Lint 无错误，数据模块有 3 条 UseKtx 风格提示。版本脚本通过。

75 项测试通过，无失败、错误、跳过。Android 测试使用 Robolectric API 29、35。数据库沿用 v5。

| 类别 | 项数 | 主要结果 |
|---|---:|---|
| 界面、导航、看板 | 28 | 预付 2,000 元、确认 600 元费用、抵扣后余额 1,400 元，实际付款保持 2,000 元。原弹窗在打开选择器时测试进程内存耗尽，改为独立页面后单独复测和全量回归均通过 |
| 费用、客户、销量 | 18 | 一款多单、撤销、跨客户拦截、并发抵扣、金额溢出、完成率舍入、销量来源确认过期和渠道隔离 |
| 导入与恢复 | 12 | 5,000 行 CSV 和 XLSX 往返、错行、重复与草稿、月份筛选。恢复包含客户、销量来源、凭证、抵扣和看板配置。模拟凭证写入目录不存在，确认原库回滚 |
| Room | 10 | 文件重开与 v1 至 v4 升级至 v5 |
| 配置、版本 | 5 | 名称校验、仓库地址和版本比对 |
| 大样本内存计算 | 2 | 1 万客户、10 万费用、10 万付款和 20 万条抵扣汇总 61 ms。100 万行销量分单位汇总 135 ms。均为最终一次本地 JVM 测量，不含样本生成、数据库读取或界面渲染，不能推断手机性能 |

Debug 包名 com.medtrack.app.debug，版本号 8，与第七版证书相同，APK v2 验签通过。SHA-256 为 5C789D284E560610542F9F1CFD786EE8816D7CB5F46F9CA1F6E03247F19769A3。两个包均通过 zipalign 检查且包含当前更新日志。Release 未签名，未发布。

ADB 未检测到设备，未找到 Android 模拟器。真机安装、指纹、跨设备敏感字段恢复、后台任务、手机性能、生产签名及发布仍待验收。详见 [真机验收清单](device-acceptance.md)。

# MedTrack 0.7.0-stage7 验收记录

执行 `assembleDebug :app:assembleRelease testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功。462 个任务中 20 个执行，442 个复用结果。Lint 无错误，保留数据模块 3 条 UseKtx 风格提示。首次界面测试发现日志未打包，增加 preBuild 依赖后复测通过。

61 项自动化测试通过，失败、错误和跳过均为零。Android 测试使用 Robolectric API 29、35。新增版本与日志页面 2 项、仓库地址校验及版本比较 2 项。两个 APK 均已检查版本、文件对齐和日志、许可文件。Debug 包 v2 签名与第六版相同。

- Debug 版本 0.7.0-stage7（7），SHA-256 为 09452353B4031139C8E6DE7EED54F9A48735A6060804B29559A032C451858217。
- Release 版本 0.7.0（7），未签名，仅本地验证打包。
- 两份工作流已用 SnakeYAML 检查结构和 Action 引用格式。Node 版本脚本通过本地检查，正确标签能提取更新记录，错误标签被拒绝。

未推送代码，未在托管运行器执行 Actions。生产签名、发布、浏览器下载、真机 APK 核对及覆盖升级未实测。仍需配置受保护环境和独立生产签名，详见 release.md。

# MedTrack 0.6.0-stage6 验收记录

执行 `assembleDebug testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功。270 个任务中 66 个执行，204 个复用结果。Lint 无错误，数据模块 3 条 UseKtx 建议改用 String.toUri，离线环境保留 Uri.parse。

57 项测试通过，失败、错误、跳过均为零。Android 自动化测试使用 Robolectric API 29、35。

- TransferTest 8 项。CSV 和 XLSX 中文、引号、换行和公式文本往返，映射、预演、出错回滚、重复客户、产品及销量导入。独立数据库之间恢复客户、付款、凭证与恢复点，核对密码错误及文件截断时原库不变。测试应用密码启用、校验和关闭。
- 启动与界面 16 项，包含数据安全检查、备份密码为空时禁止创建、应用锁启用后重建 Activity 与密码解锁。导航 6 项、看板 2 项、客户 2 项、费用结算 8 项、销量 2 项、数据库 10 项、配置模型 3 项。
- 版本号 6，包名 com.medtrack.app.debug。签名与第五版一致，APK v2 验签及 zipalign -c 4 均通过。SHA-256 为 C230E1D55B2A90ACCCF88E85F2B534A4860C453B7204ABB2C8A2F38378D04322。

未进行真机安装和跨手机验证。设备 Keystore 敏感字段换机、指纹、系统文件选择器、后台备份轮换、通知到达、磁盘满和进程中断尚未实测。XLSX 为应用内往返测试，未用桌面 Excel 验收。恢复会替换现有账本，试用请使用虚构资料。

# MedTrack 0.5.0-stage5 验收记录

执行 `assembleDebug testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功，270 个任务中 11 个执行，259 个复用结果。5 个 Android 模块 Lint 均无问题。

47 项自动化测试通过，失败、错误、跳过均为零。Android 测试使用 Robolectric API 29、35。

- 看板持久化 2 项。文件数据库关闭重开后检查布局、字体、颜色、周期，覆盖跨年、无效配置回滚、清空与恢复。
- 启动与界面 14 项、导航 6 项。覆盖长按拖动、130% 字体、隐藏后重建界面、恢复默认、切换上月、30 盒销量卡片及图表单位明细。测试曾同时匹配横向和纵向列表，限定滚动目标后重跑通过。
- Room 10 项。验证文件重开、v1 至 v4 升级至 v5。第四版样本中付款 2,000 元、抵扣 600 元，升级后预付款余额仍为 1,400 元。
- 费用结算 8 项、客户 2 项、销量 2 项、配置模型 3 项。

安装包 com.medtrack.app.debug，版本号 5，v2 签名及 zipalign -c 4 验证通过，证书与第四版一致。APK SHA-256 为 BBDF519BF718369838895F41E9DD368061B7BF4D6A9BDDD968D24AD02E71008C。

未在真机或系统模拟器上安装。未验证大数据量下的图表性能、所有设备尺寸和字体组合。应用锁与加密备份尚未开放。

# MedTrack 0.4.0-stage4 验收记录

执行 `assembleDebug testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功，270 个任务中 64 个执行，206 个复用结果。5 个 Android 模块 Lint 均无问题。

39 项测试通过，失败、错误、跳过均为零。Android 测试使用 Robolectric API 29、35。

- 费用结算 8 项。覆盖无单付款 2,000 元、跨月抵扣 600 元、累计付款不变、余额 1,400 元、撤销回补、草稿保护、分次结算、超额预付 300 元、失败事务回滚、防重复提交、跨客户拒绝、并发余额保护、凭证内容变化和 CSV 关联导出。
- 启动与界面 10 项、导航 6 项。新增从加号选客户、无费用单录入 2,000 元、检查结算页和明细的界面测试。
- Room 8 项。验证文件重开、v1 / v2 / v3 升级至 v4，保留设置、客户、归属、销量与来源决议。
- 客户 2 项、销量 2 项、配置模型 3 项。

安装包 com.medtrack.app.debug，版本号 4，v2 签名及 zipalign -c 4 验证通过，证书与第三版一致。APK SHA-256 为 4912F09CDF4564F5BB5556DC026D92DC3632466CFE6D88EA5AE65E808E5D0C39。

未实测真机安装、系统文件选择器或大数据量性能。单据及凭证未加密，测试请用虚构资料。尚无退款流水、历史月末余额重建及便携加密备份。

# MedTrack 0.3.0-stage3 验收记录

执行 `assembleDebug testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3` 成功，270 个任务中 65 个执行，205 个复用结果。5 个 Android 模块 Lint 均无问题。

27 项测试通过，失败、错误、跳过均为零。Android 测试使用 Robolectric API 29 和 35。

- 启动与界面 8 项，覆盖客户、产品建档，从悬浮加号录入 30 盒，核对看板与统计页，设置重开。
- 销量 2 项，覆盖日 30 与月 35 择一、取消和切换、重复提交、作废保护、整月与部分月、跨年季度、两种单位、精度、重复产品、同月跨院、渠道关闭与零值。
- Room 6 项，覆盖文件重开、v1 → v3 保留设置及组件、v2 → v3 保留客户和归属。
- 客户业务 2 项、导航 6 项、配置模型 3 项。

安装包 com.medtrack.app.debug，版本号 3，v2 签名验证与 zipalign -c 4 通过，证书与第二阶段一致。APK SHA-256 为 E2D3A9BB707DAEFD4B0C3CB68A5A54B793853CBC5E94DBAC6370EF65ED6EC150。

本轮未在真机或系统模拟器上安装。统计页当前读取全部本地销量，大数据量下性能尚未验证。费用、付款和预付款抵扣留待第四阶段。

# MedTrack 0.2.0-stage2 验收记录

已使用工作区 Gradle 8.11.1 执行 `assembleDebug testDebugUnitTest :core:model:test lintDebug --offline --continue --max-workers=3`，最终构建成功。270 个任务中 71 个执行，199 个使用已有结果。5 个 Android 模块的 Lint 均无问题。

共 19 项测试通过，无失败、跳过或错误。Android 相关用例使用 Robolectric API 29、35。

| 检查 | 结果 |
|---|---|
| 客户业务 | 2 项通过。无效日期回滚、重复提示、跨院科室校验、转院历史、已有值保护、归档恢复和删除 |
| 启动与界面 | 4 项通过。设置持久化、从悬浮加号新增客户、创建医院、返回看板查看人数、进入客户详情 |
| 导航 | 6 项通过。三主页滑动、设置、悬浮加号位置及结算入口 |
| Room | 4 项通过。文件数据库重开、使用 v1 导出结构升级至 v2 后保留设置和组件 |
| 名称校验 | 3 项通过 |

本次修复了新建医院弹窗在测试环境内布局异常、保存后页面导航线程错误。测试使用虚构客户，部分按钮通过 Compose 语义点击验证。

APK 通过 v2 签名验证和 4 字节对齐检查。包名 com.medtrack.app.debug，版本号 2，与上一版签名证书一致。SHA-256 为 `3A11454604D573CD3AF82D24FE34A9E6E27D64171E7C266F02CC85F9E2F0834E`。

尚未在实体手机上测试覆盖安装、系统凭据验证和 Android Keystore 加解密，未验证全部字段类型的界面组合。未保存的编辑内容在屏幕旋转或进程回收后可能丢失。当前备份功能未开放。下一阶段为产品、渠道和日月销量。

---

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

## 2.0.0 回归检查

- 旧库升级至第 14 版，检查药店关联、旧规则、历史月份和价格。修改一个产品的开关，切换到另一产品验证相互独立。
- 核对看板来源与纯销分类对应的总量和终端列表。进入各医院纯销，切换客户和科室，核对合计。
- 验证修改和删除后账本余额、修改记录及加密备份恢复。安装前单独保留外部备份，升级后检查本机恢复点。
