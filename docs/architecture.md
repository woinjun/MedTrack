# Medtrack 代码与账本结构

## 3.6.0 余额调整与档案删除

Room 21 为 BookEntry 新增 adjustment 列。旧数据默认为 0。调整记录使用带符号的分值，个人余额扣除此值，公司支出、兑现统计与付款导出不包含调整。完整备份包含调整。Removal.kt 在事务内重新核对删除范围和金额，按记录 ID 去重，保留历史依赖的终端标识和盘点记录。

## 3.5.0 读取与计算

SalesDao 使用同一个有效纯销判断条件。以业务键最新一次 SourceChoice 为准，剔除作废记录。导出查询会同时返回未计入的行及状态。Reports.kt 为选中产品组装 ProductRecords，切换时检查产品标识。数据管理只观察计数，产品目录按月和渠道汇总。只有点开所有产品余额才读取其他启用公司结算产品的记录，按产品依次计算，不构建额外的流水明细。

行金额按千分之一单位乘分价，逐笔四舍五入到分。乘法可能超出长整数范围时使用 BigDecimal。医生转账在同一数据库事务中读出转出人的有效销量、价格、转入和转出记录并校验余额。

## 3.3.0 数据变更

Room 20 新增 FeeSwitch、FundingRule 和 CompanyCredit。账户按产品和起算月从有效业务、手工到账与实际付款派生。转账不产生现金流。完整备份格式 19 追加三张表，读取旧备份时跳过。

## 修改功能时从哪里开始

| 模块 | 职责 | 主要入口 |
| --- | --- | --- |
| app | Android 启动、依赖装配、版本信息和跨模块界面测试 | MainActivity、VisualCheckTest、LaunchTest |
| core/model | 跨模块共用的设置与业务类型 | ThemeMode 等 |
| core/database | Room 实体、DAO、历史结构与升级 | MedTrackDatabase、Sales、Inventory、schemas |
| data | 事务、计入规则、结算、盘点和备份 | SalesRepository、Performance、ProductBook、Inventory、Portable |
| core/designsystem | 浅色与深色主题、字号和形状 | Theme |
| feature/main | 导航、当前产品数据、看板和录入页面 | MedTrackApp、DeskSnapshot、OverviewPages |

MedTrackApp 收集数据库变化，在后台构建当前产品的 Desk。DeskSnapshot.kt 准备按月和终端分组的记录以及账款合计。看板和兑现页读取同一份汇总。未兑现逐人取正余额再累加，避免一个人的超兑抵消另一人的应付款。

OverviewPages.kt 的 SummaryCard 管理卡片尺寸、内边距、圆角和配色。默认字号的基准高度为 208 dp，超长内容和辅助功能大字可扩展。看板本月业绩独立显示。VisualCheckTest 直接比较六个界面组件的实际尺寸。

## Room 21 数据表

| 业务范围 | 表 |
| --- | --- |
| 应用与外观 | app_settings、dashboard_widgets、Appearance |
| 终端、客户及归属 | DirectoryItem、Customer、Affiliation、FieldDefinition、FieldValue |
| 产品与价格 | Product、ProductRate、SalesOption、SalesConfig |
| 纯销、进货与变更记录 | Sale、SourceChoice、Purchase、Revision |
| 目标和规则 | MonthlyGoal、PerformanceRule、BusinessMode、ProductMode、TerminalPlan |
| 费用开关和公司结算 | FeeSwitch、FundingRule、CompanyCredit |
| 医生账本 | BookEntry |
| 盘点和终端范围 | StockProduct、StockLink、StockCount、PurchaseExclusion |
| 旧版单据与抵扣 | Voucher、Allocation、FinanceOption |

StockProduct 表示某产品开启库存管理，StockLink 保存所选终端，StockCount 按产品、终端和盘点日期记录实盘。PurchaseExclusion 单独保存不参与进货录入的终端。隐藏、停用和取消勾选都不应清除历史账目。

## 版本与迁移

数据库由 17 自动升级到 18。Product、DirectoryItem 与 Customer 新增可空整数 sortOrder，保留历史业务键和原有索引。旧记录的顺序值为空，按名称兜底。新增档案按所属列表追加。

客户查询关联医院的排序字段。ManualOrder.kt 在事务内重新读取当前顺序，校验可见 ID 集合、相对顺序与医院归属，再替换可见位置。拖动中的调整只存在于界面层。取消不写库，提交失败恢复原顺序。业务统计继续按原口径计算。

| 查询 | 索引字段 |
| --- | --- |
| 同一产品、客户和月份的纯销核对 | Sale(product, customer, month, voided) |
| 纯销日期排序 | Sale(month, day, created)，替代单列 month |
| 进货和账本的日期排序 | Purchase(date, created)、BookEntry(date, created) |
| 实盘日期排序 | StockCount(day) |

[结构文件](../core/database/schemas/com.medtrack.database.MedTrackDatabase/21.json)记录当前实体定义。DatabasePersistenceTest 从历史结构创建带样例数据的数据库，通过 Room 正常打开并核对数据。

Portable.kt 单独维护备份格式版本。写入格式 20，读取范围为 5 到 20。旧备份省略排序列，按空值恢复。索引由目标数据库建立，无须写入备份。如果以后变更数据列，应同步检查导出表顺序、旧列映射、恢复校验和迁移测试。
