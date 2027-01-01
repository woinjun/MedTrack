# MedTrack 医药业务助手：架构与产品设计评审

> 此文记录早期设计。当前功能以[使用手册](guide.md)为准，开发者可查阅[架构说明](architecture.md)。

设计稿 D0.4 · 2026-12-28 · 依据 V1.2 与用户本轮导航修订 · 历史设计稿

已确认补充：用户认可当前基本逻辑与界面，并明确允许超额付款及无费用单时提前给客户付款。超出抵扣部分形成客户预付款余额，后续确认费用后可抵扣；该规则覆盖此前“禁止超付”的建议。

当前导航决定：底部仅“看板 / 销量 / 结算”三个入口；三个主页右上角单独保留设置齿轮。新增录入统一使用右下角、底部导航栏上方的悬浮加号，不与齿轮并列。点击加号展开销量录入、费用录入、结算录入、新增客户、新增产品菜单。设置移除新增录入分组，保留客户/产品管理及应用设置。该决定覆盖先前新增入口位置方案；其他待确认业务口径不视为已确认。

本轮交付需求审查、技术架构、目录、ER 图、页面图、线框、业务流程、阶段计划和确认清单。不创建 Android 工程，不代表业务规则已获批准。后续参考 UI 只影响视觉表达；业务规则以确认后的文档为准。

## 1. 产品范围与需求审查

产品定位：个人、离线优先的 Android 医药业务台账。核心闭环是“客户/产品建档 → 独立录入销量或合法费用 → 费用分次结算 → 统计追溯 → 加密备份”。销量与费用之间不存在个人利益计算公式。

业务范围：看板/销量/结算三主页滑动与三个底部入口、可定制驾驶舱、客户与自定义字段、产品、日/月销量与渠道、独立费用与分次结算、全部设置分类、导入导出、备份恢复、应用锁、通知、GitHub 构建和更新。云同步、Android 桌面小组件仅预留接口。

以下均为建议，涉及口径的条目需要确认。

| 优先级 | 冲突、遗漏或风险 | 推荐处理 |
|---|---|---|
| P0 | 同月日销量与月销量并存；仅提示不能保证后续统计一致 | 独立保存来源选择，按客户×产品×渠道×自然月唯一管理；切换留痕，原始记录不删除 |
| P0 | 月销量无法精确回答日、跨半月范围 | 月数据不均摊至每天；日图显示“月数据未分摊”；跨部分月份的统计分列精确日数据和无法分摊的月数据 |
| P0 | 客户换医院/科室，会使历史排名漂移 | 保存客户归属历史；业务记录引用录入时归属并保存必要名称快照 |
| P0 | 同月跨医院且选择月来源，医院分布不明确 | 月总量允许分配到当月有效归属，分配之和等于月总量；否则阻止确认，不能复制计入两家医院 |
| P0 | “销量总数”跨单位无意义；同单位不同产品也未必可比 | 首页分单位展示，默认单产品/产品组过滤；同单位跨产品汇总明确标注“件数口径，不代表效价/营收” |
| P0 | 费用缺少确认、撤销、错账处理规则 | 费用草稿→已确认→已作废；仅已确认参与应结算；有有效结算时禁止直接作废费用 |
| P0 | 允许超付与预付后，付款和费用结清不是同一金额 | 付款主单记录真实付款，抵扣明细关联费用；超额保留客户预付款余额；事务保证不重复使用余额与幂等提交 |
| P0 | Keystore 本机密钥不能作为跨设备恢复凭据 | 本机加密和便携备份采用不同密钥保护层；用户持有备份口令/恢复凭据 |
| P0 | 私有仓库、无服务端、无 APK 内置令牌与静默更新相冲突 | 首版更新按钮跳转系统浏览器登录 GitHub 查看和下载；如要自动检查，另行确认公开的发布元数据与 APK 分发位置 |
| P1 | 月均销量和年度起始月份未定义 | 年度可配置；月均默认年度起始至当前月的月数为分母，含零销量月份；未完整月份标记 |
| P1 | 金额小数位设置可能改变账务精度 | 首版人民币、整数分存储；设置只改变展示位数，不改变原始账务与导出精度 |
| P1 | 产品单位、规格后改会改变历史含义 | 已有记录的产品单位/规格禁止原位改语义，建新产品或明确版本；名称改动保留快照 |
| P1 | 库存字段容易被理解为进销存 | 首版建议仅“手工库存参考值”，不随销量自动扣减；如需进销存需增加入库、退货、盘点流水 |
| P1 | 同日多笔合法销售可能被误判重复 | 不对日期+客户+产品+渠道做强唯一；相似记录提示，用户可确认；月来源每业务键仅一条当前总量 |
| P1 | 删除字典、客户和产品破坏历史 | 有引用只能停用/归档；无引用才能硬删；历史筛选仍显示停用项 |
| P1 | 医院覆盖数与客户总数未明确 | 客户数默认未归档；覆盖医院数默认周期内存在有效销量的医院去重；另设“建档医院数” |
| P1 | 月度费用与当月付款不是同一指标 | 费用归属按发生月份，现金结算按支付日期；结算筛选明确使用“费用月份”还是“支付月份” |
| P1 | 自动备份目的地、失败策略未定义 | 用户选择目录并授权；WorkManager 尽力调度、可重试；显示最近成功时间与失败原因，不能承诺准点 |
| P1 | 自定义字段类型修改、多选历史选项未定义 | 有值后不直接改类型；建新字段并预览迁移；停用选项保留历史值 |
| P1 | 附件可能仅保存临时 URI，后来失效 | 从选择器复制到私有目录；记录 MIME、大小、摘要与状态；备份带附件 |
| P1 | 应用密码遗忘、密钥失效及换机风险 | 应用锁与备份口令分离；无后门；通过有效备份恢复，不以“重设密码”承诺解密旧数据 |
| P2 | Excel 大文件、通知权限、字体放大和图表手势遗漏 | 流式解析、行数/体积限制、取消与错误报告；通知拒绝不阻断业务；无障碍与手势测试 |

## 2. 推荐技术架构

沿用 Kotlin、Compose、Material 3、Room、MVVM + Repository、Hilt、Coroutines/Flow、Navigation Compose；minSdk 29。具体 Kotlin/AGP/Gradle/JDK/Compose/Room 版本在第一阶段验证兼容后写入版本目录，当前不猜测“最新版本”。

本地数据库作为业务事实唯一来源，ViewModel 输出不可变 UiState；界面只发送意图。复杂规则放在纯 Kotlin UseCase，简单查询通过 Repository。采用适度 Gradle 模块化，避免为每个页面创建模块。

```mermaid
flowchart TB
  UI[Compose / Material 3 / Navigation] --> VM[ViewModel / StateFlow]
  VM --> UC[UseCase：销量来源、确认费用、结算、恢复]
  VM --> RI[Repository 接口]
  UC --> RI
  RI --> RE[Repository 实现 / 事务边界]
  RE --> DB[Room / SQLite：业务唯一事实源]
  RE --> FS[私有附件文件存储]
  RE --> PREF[DataStore：设备与界面偏好]
  SEC[Keystore / 认证 / 加密服务] --> RE
  WK[WorkManager：备份与提醒] --> UC
  IO[导入预览 / 导出 / 备份适配器] --> UC
  FUT[未来 SyncGateway 接口] -.未来实现.-> RE
```

| 能力 | 方案及边界 |
|---|---|
| 业务存储 | Room + SQLite；Flow 驱动 UI，复杂统计 SQL/View；不把汇总值作为账务事实 |
| 偏好 | Proto DataStore 存主题、字体、自动锁、设备通知偏好；AppSettings 存需备份的业务周期、空间名。每个设置只有一个权威存储位置 |
| 导航 | 根导航图 + 看板/销量/结算三主页 HorizontalPager；右下角悬浮加号展开新增录入菜单；设置保留档案管理与应用设置；明细只传 ID 和过滤器 |
| 安全 | 平台 Keystore + 标准 AEAD 加密封装；BiometricPrompt；不自创加密算法；字段/附件按需加密 |
| 后台 | WorkManager；备份任务唯一命名，重试可观测；精确时间提醒需另评估，不申请无关权限 |
| 文件 | Storage Access Framework 选择输入与备份目录，分享使用 FileProvider；不申请全盘访问权限 |
| 导入导出 | CSV 优先、XLSX 通过接口隔离。选库前验证 Android 兼容、内存、许可证与中文；旧 .xls 是否支持需确认 |
| 图表 | Compose 可访问图表组件，选库前做折线/柱状性能验证；同页面提供明细表，不让图表承载唯一信息 |
| 分页 | Room + Paging 3 处理大列表；搜索去抖；统计避免每卡重复全表扫描 |
| 未来同步 | UUID、修订号、更新时间/作废记录和 Repository 接口预留；不把时间戳当成已解决的多端冲突算法 |

Android 官方建议离线优先应用以本地数据源作为事实来源：[离线优先架构](https://developer.android.com/topic/architecture/data-layer/offline-first)。Room 迁移需保留 schema 并测试升级：[Room Migration](https://developer.android.com/training/data-storage/room/migrating-db-versions)。

## 3. 完整目标目录

下面是最终目录规划，不表示本轮已创建这些代码。阶段一只建立所需模块与页面骨架，后续功能按阶段填充。

```text
MedTrack/
├── README.md                         # 开发、运行、备份及构建说明
├── AGENTS.md                         # 不改已确认规则、阶段门禁、数据规范
├── CHANGELOG.md
├── .gitignore                        # 数据库/附件/口令/签名/本地配置
├── .github/
│   ├── workflows/ci.yml              # lint、单测、Debug APK
│   ├── workflows/release.yml         # 人工批准后签名发布
│   └── pull_request_template.md
├── docs/
│   ├── requirements-v1.2.md          # 原始需求原文
│   ├── product-decisions.md          # 待确认/已确认/变更原因
│   ├── architecture.md
│   ├── data-model.md
│   ├── business-rules.md
│   ├── navigation.md
│   ├── ui-spec.md
│   ├── import-export-format.md
│   ├── backup-format.md
│   ├── testing.md
│   ├── privacy.md
│   └── adr/                          # 架构决策记录
├── gradle/libs.versions.toml
├── gradle/wrapper/
├── gradlew / gradlew.bat
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── build-logic/                      # 通用 Android/Kotlin 构建约定
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/AndroidManifest.xml
│       ├── main/kotlin/.../MedTrackApplication.kt
│       ├── main/kotlin/.../MainActivity.kt
│       ├── main/kotlin/.../navigation/
│       ├── main/kotlin/.../di/
│       ├── main/res/xml/             # 备份排除规则、分享路径
│       ├── debug/                   # 虚构示例数据入口
│       ├── test/
│       └── androidTest/
├── core/
│   ├── model/                       # Money、Quantity、期间、ID
│   ├── common/                      # Clock、结果类型、校验
│   ├── designsystem/                # 主题、间距、卡片、空状态、图标
│   ├── database/
│   │   ├── schemas/                 # Room schema 入库
│   │   └── src/{main,test,androidTest}/
│   │       └── .../{entity,dao,view,migration}/
│   ├── preferences/
│   ├── security/
│   ├── files/                       # 私有附件、SAF、分享
│   └── testing/                     # 虚构 fixture、测试规则
├── domain/
│   └── src/{main,test}/kotlin/.../
│       ├── repository/              # 接口
│       ├── sales/                   # 来源决议、统计口径
│       ├── settlement/              # 确认、作废、余额校验
│       └── backup/                  # 恢复用例接口
├── data/
│   └── src/{main,test,androidTest}/.../
│       ├── repository/
│       ├── mapper/
│       └── transaction/
├── feature/
│   ├── home/
│   ├── customer/
│   ├── product/
│   ├── sales/
│   ├── expense/
│   ├── settlement/
│   ├── settings/                    # 含字典、自定义字段配置
│   └── datamanagement/              # 导入、导出、备份、恢复 UI
│       # 每个 feature：build.gradle.kts + src/main/.../{ui,state,navigation}
│       # 按需要添加 src/test、src/androidTest
├── integration/
│   ├── spreadsheet/                 # Excel/CSV 编解码
│   ├── backup/                      # 便携包格式/版本/迁移
│   └── update/                      # 浏览器发布页与未来更新源接口
└── benchmark/                       # 后期 Macrobenchmark / 基线配置
```

依赖方向：app 组装 feature 与 data；feature → domain/model/designsystem；data → domain/database/security/files；domain 不依赖 Android UI、Room 或 data；integration 实现 domain 定义的端口，禁止循环依赖。

## 4. 数据模型与 ER 图

### 4.1 共通规范

- 主键 UUID 文本；业务实体含 createdAt、updatedAt、revision；业务日期为 LocalDate（epochDay），月份为 YYYY-MM；审计时间为 UTC Instant。
- 人民币金额为 Long 分；销量建议 Long 定点千分量（如 1.250 存 1250），输入超过三位拒绝并提示，禁止 Double；是否只允许整数由产品规则控制。总量运算检查溢出。
- 客户归档、产品停用、字典停用独立于业务单据作废。统计仅排除作废记录，不因客户归档而丢掉历史销量。
- 外键默认 RESTRICT；外键列建立索引；所有导入写入通过业务用例，不能绕开约束直接插表。

### 4.2 核心表

| 表 | 核心字段/约束 |
|---|---|
| Hospital | id、name、normalizedName、status；名称相似提示，不按模糊名称自动合并 |
| Department | id、hospitalId、name、status；唯一 hospitalId+normalizedName；保留 UNIQUE(id,hospitalId) 支持复合引用 |
| ProfessionalTitle | id、name、sortOrder、status |
| Customer | id、name、phone、titleId?、note、archivedAt?；手机号不强唯一 |
| CustomerAffiliation | id、customerId、hospitalId、departmentId?、validFrom、validTo?；结束日期不含当天；同客户默认不重叠；复合外键保证科室属于医院 |
| ProductUnit | id、name、allowFraction、status；有历史后不更改单位含义 |
| Product | id、name、spec、unitId、purchasePriceMinor?、salePriceMinor?、manualStockScaled?、note、status |
| SalesChannel | id、name、status；关闭渠道功能后统一选择“未分类”，旧数据仍保留原渠道 |
| SalesBucket | id、customerId、productId、channelId、month；四字段 UNIQUE；selectedSource=DAILY/MONTHLY/UNRESOLVED、revision；决议审计留痕 |
| SalesRecord | id、bucketId、kind、date?、quantityScaled、unitId、note、status、requestId UNIQUE；DAILY 必有同月 date；MONTHLY 不存假日期 |
| SalesAllocation | id、salesRecordId、affiliationId、quantityScaled、hospital/department/product/unitNameSnapshot；日记录通常一条，月总量允许分归属 |
| ExpenseCategory | id、name、status |
| ExpenseRecord | id、customerId、affiliationId、categoryId、amountMinor、currency、occurrenceMonth、occurrenceDate、serviceDescription、basis、note、status、confirmedAt?、名称快照 |
| PaymentMethod | id、name、status |
| CustomerPayment | id、customerId、amountMinor、currency、paidDate、paymentMethodId、businessBasis、note、status=VALID/VOID、voidReason?、requestId UNIQUE；允许无费用关联、允许金额超过现有未付费用 |
| SettlementRecord | id、paymentId、expenseId、amountMinor、allocatedDate、status=VALID/VOID、voidReason?、requestId UNIQUE；作为付款抵扣费用的分配明细，不再重复记录现金支出 |
| CustomFieldDefinition | id、name、type、required、visible、sensitive、sortOrder、status、schemaVersion；已有值后冻结 type |
| CustomFieldOption | id、fieldDefinitionId、label、sortOrder、status；改显示名保留标识，删除改为停用 |
| CustomFieldValue | id、customerId、fieldDefinitionId、textValue?/integerValue?/decimalText?/dateValue?/ciphertext?/nonce?/keyVersion?；客户+定义 UNIQUE；类型互斥校验 |
| CustomFieldSelection | valueId、optionId、definitionId；复合主键；复合外键保证值与选项属于同一字段；单选最多一项 |
| DashboardWidget | id、widgetType、visible、sortOrder、sizePreset、periodRule、filterJson、configVersion；可增删实例，隐藏保留配置 |
| Attachment | id、relativePath、mime、size、digest、cryptoVersion、state=STAGING/READY；不存照片原始外部 URI 为唯一副本 |
| ExpenseAttachment | expenseId、attachmentId；复合主键、真实外键 |
| PaymentAttachment | paymentId、attachmentId；复合主键、真实外键；支付凭证关联真实付款主单 |
| AppSettings | key、typedValue、schemaVersion；空间名、年度起始月、业务时区等可迁移业务配置 |
| AuditEvent | id、entityType、entityId、action、at、revisionBefore/After、redactedDetail；记录来源切换、确认/作废/恢复，不复制敏感明文 |
| ImportBatch | id、sourceDigest、formatVersion、status、createdAt；幂等批次与导入结果追溯 |
| ImportItem | batchId、rowNumber、targetType、targetId、result；批次+行号唯一；不记录整行敏感内容 |

SalesBucket、归属历史、分配、选项和关联表是为满足原需求完整性所需的补充。单据金额、已付合计、欠款、结算状态均不重复持久化为可手改字段；页面使用查询投影计算。SalesRecord 的“有效月记录唯一”用 SQLite 部分唯一索引在建库和迁移中维护，条件为 kind=MONTHLY 且未作废；归属区间不重叠、分配和总量相等由事务校验。

```mermaid
erDiagram
  Hospital ||--o{ Department : contains
  Hospital ||--o{ CustomerAffiliation : hosts
  Department o|--o{ CustomerAffiliation : belongs
  Customer ||--o{ CustomerAffiliation : history
  ProfessionalTitle o|--o{ Customer : title
  ProductUnit ||--o{ Product : measures
  Customer ||--o{ SalesBucket : owns
  Product ||--o{ SalesBucket : sold
  SalesChannel ||--o{ SalesBucket : channel
  SalesBucket ||--o{ SalesRecord : source_records
  ProductUnit ||--o{ SalesRecord : unit_snapshot
  SalesRecord ||--|{ SalesAllocation : allocation
  CustomerAffiliation ||--o{ SalesAllocation : historical_owner
  Customer ||--o{ ExpenseRecord : incurs
  CustomerAffiliation ||--o{ ExpenseRecord : historical_owner
  ExpenseCategory ||--o{ ExpenseRecord : categorizes
  ExpenseRecord ||--o{ SettlementRecord : paid_in_parts
  Customer ||--o{ CustomerPayment : pays_in_advance
  PaymentMethod ||--o{ CustomerPayment : paid_by
  CustomerPayment ||--o{ SettlementRecord : allocated_to_expense
  Customer ||--o{ CustomFieldValue : has
  CustomFieldDefinition ||--o{ CustomFieldValue : defines
  CustomFieldDefinition ||--o{ CustomFieldOption : options
  CustomFieldValue ||--o{ CustomFieldSelection : selects
  CustomFieldOption ||--o{ CustomFieldSelection : selected
  ExpenseRecord ||--o{ ExpenseAttachment : vouchers
  CustomerPayment ||--o{ PaymentAttachment : receipts
  Attachment ||--o{ ExpenseAttachment : file
  Attachment ||--o{ PaymentAttachment : file
  ImportBatch ||--o{ ImportItem : rows
  DashboardWidget { string id PK }
  AppSettings { string key PK }
  AuditEvent { string id PK }
```

ER 中归属与客户的跨表一致性通过复合唯一键/复合外键及事务保证；图显示概念关系，字段表说明约束。设置、组件与审计为独立根；审计、导入结果的多类型目标用于追溯，不承担业务外键完整性。

关键索引：SalesRecord(bucketId,kind,status,date)、SalesAllocation(affiliationId,salesRecordId)、ExpenseRecord(customerId,occurrenceMonth,status)、ExpenseRecord(affiliationId,categoryId,occurrenceMonth)、SettlementRecord(expenseId,status)、SettlementRecord(allocatedDate,status)、SettlementRecord(paymentId,status)、CustomerPayment(customerId,paidDate,status)、Customer(name)、Customer(phone)。搜索先支持前缀/精确匹配；中间号码搜索与中文模糊匹配依据样本规模验证，再决定搜索索引方案。

### 4.3 迁移与历史

每次结构改动保留 Room schema、编写并测试全部支持的升级路径，禁止 destructive migration。已确认费用及有效结算不能静默改金额：无付款的费用允许撤销确认再修订；有抵扣时先撤销抵扣，再修订费用；真实发生的付款继续存在并回到客户预付款余额，不能为了改费用而作废真实付款。作废需要原因并保留原金额与时间。退款、退货属于真实反向业务，不能用作废伪装，是否首版支持需确认。

## 5. 核心业务规则与流程

### 5.1 销量来源

业务键 K=客户×产品×渠道×自然月。日与月记录均保留。仅有一种来源时自动采用该来源；首次出现两种来源时必须选择，取消则不提交本次变更。批量导入存在未决冲突时停在预览，不能无提示纳入总数。

选择以“整月来源”为粒度，不能按天混合叠加。之后修改另一来源时提示其不参与统计；来源切换展示旧值、新值和差额，确认后同事务更新决议与审计。月来源=0 与无月记录不同；零销量允许显式记录。被选来源最后一条记录作废时需同时确认新来源或无数据。

例：甲客户、产品 A、院内渠道、12 月，日记录 10+20=30 盒，月记录 35 盒。选择日则 30，选择月则 35，绝不为 65。医院排名按分配记录汇总，再与总量核对。

日级与部分月份查询：若选择月来源，原日记录仅可作为“未采用来源”查看，不填入有效日曲线。季度/年度含完整月可聚合月来源；自定义 12/10–12/20 时，单列“12 月月度记录 35 盒，无法归属此区间”，精确总数显示不完整，绝不把 35 算入十天。

```mermaid
flowchart TD
  A[选日/月、客户、产品、渠道] --> B[校验日期、单位、数量与历史归属]
  B --> C{同业务键是否已有另一来源}
  C -- 否 --> D[事务保存记录与来源]
  C -- 是 --> E[展示日汇总、月总量和差额]
  E --> F{用户选择整月来源}
  F -- 取消 --> X[保留表单，不提交]
  F -- 日或月 --> G[事务保存双方原始数据、决议与审计]
  D --> H[统一有效销量查询]
  G --> H
  H --> I[分单位统计，点击追溯原记录]
```

### 5.2 费用、提前付款与结算

已确认：允许先给客户付款，即使尚无费用单；也允许付款超过当前应结算金额。以“付款主单 + 抵扣明细”分别记录资金流与费用结清，超额部分作为客户预付款余额保留，不作为错误拦截。

- 应结算：已确认且未作废的费用金额。
- 已付款：客户有效付款主单合计，是实际资金支出；不因之后抵扣而重复增加。
- 已结算（已抵扣费用）：有效抵扣明细合计。
- 未结算费用：应结算 − 已抵扣费用，始终不小于零。
- 预付款余额：有效付款 − 有效抵扣（首版暂不含真实退款流水）。
- 客户净额可辅助展示“待付/预存”，但不得把未抵扣费用和预付款直接净额化后隐藏；两者可能同时存在。不同客户、币种的余额不能互抵。

录入时先选客户，再填写付款金额、日期、方式、业务依据与凭证。可选“全部作为预付款”，此时不要求费用单；也可选择抵扣同一客户的已确认费用，预览本次抵扣与剩余预付。新费用确认后提示可用预付款，用户选择抵扣，不静默自动消耗余额。付款可逐次抵扣未来多张费用，一张费用也可由多笔付款抵扣。

金额采用整数分。事务检查同客户、同币种、有效付款/已确认费用、请求幂等和并发修订号；每笔付款的累计抵扣不超过该笔付款，每张费用累计抵扣不超过费用金额。限制的是“重复抵扣”，不是超额付款。禁止同一笔付款既全部算作费用已结算、又全部保留预付款余额。

发生月份筛选费用及其截至查询时点的抵扣；支付月份筛选现金付款；预付款余额为截至时点累计值，不是当月付款减当月费用。列表及导出明确这三种日期口径，所有汇总可追溯到付款和分配明细。费用为零时完成率显示“— / 暂无应结算”，即使已有预付款也不显示无限或超过 100%。

```mermaid
flowchart TD
  A[选择客户，填写付款金额/日期/方式/业务依据] --> B{本次是否抵扣已有费用}
  B -- 否或尚无费用 --> C[全部记入客户预付款]
  B -- 是 --> D[选择同客户已确认费用，预览抵扣与超额预付]
  D --> E[事务校验幂等与双方可抵扣余额]
  C --> F[保存真实付款主单]
  E --> F
  F --> G[保存分配明细，计算未结算与预付款余额]
  G --> H[未来确认费用，提示可用预付款]
  H --> I{用户确认抵扣}
  I -- 是 --> J[事务新增抵扣；现金已付款不重复增加]
  I -- 否 --> K[保留预付款与未结算费用]
```

验收示例（虚构）：

1. 当前费用 1,000 元，已付款并抵扣 500 元；再付款 800 元并抵扣剩余 500 元后：累计已付款 1,300 元、已结算 1,000 元、未结算 0 元、预付款余额 300 元。
2. 没有费用，先付款 2,000 元：应结算 0、已结算 0、预付款 2,000；以后确认 600 元费用并抵扣后，预付款剩余 1,400 元，累计现金付款仍为 2,000 元。
3. 撤销一笔 200 元抵扣：原付款保留，预付款回补 200 元，费用未结算增加 200 元。真实付款录错需先撤销关联抵扣，再作废付款并留痕；真实退回资金要记退款流水，不冒充作废。退款功能仍待确认。

### 5.3 导入、导出与恢复

```mermaid
flowchart TD
  A[选择 CSV / XLSX] --> B[解析到暂存区，识别模板版本]
  B --> C[字段映射、类型、字典及客户匹配]
  C --> D[逐行错误、重复候选及来源冲突预览]
  D --> E{修正或明确接受处理方式}
  E -- 否 --> C
  E -- 是 --> F[确认导入，幂等批次事务写入]
  F --> G[结果统计与错误报告]
  H[选择加密备份] --> I[输入口令，验证包完整性及版本]
  I --> J[临时数据库迁移、附件摘要及关联检查]
  J --> K[预览记录数、日期与覆盖范围]
  K --> L{用户确认整库恢复}
  L -- 否 --> M[清理暂存，保留当前数据]
  L -- 是 --> N[当前数据恢复点、暂停写入]
  N --> O[切换数据库与附件目录，重建本机加密]
  O --> P{最终验证成功}
  P -- 否 --> Q[按恢复日志回滚]
  P -- 是 --> R[完成，重新设置设备锁与通知]
```

导出支持字段/时间范围选择，敏感字段默认排除；敏感导出需单独确认并重新认证。CSV 对以 =、+、-、@ 开头的文本做安全文本处理，XLSX 写文本单元格，避免被当作公式；保留 UTF-8 中文、引号与换行。客户同名/同手机号仅提示候选，不自动合并。附件不默认嵌入 Excel，提供索引或另行选择附件包。

导入建议首版整批成功或整批不写；大文件先限制规模，解析可取消；提交阶段只在事务边界取消。普通重复提示与技术重试幂等分开，允许真实相同业务。

## 6. 页面层级与导航

底部仅“看板 / 销量 / 结算”三个 Tab。三个主页右上角单独放设置齿轮，右下角底栏上方放悬浮加号；设置和其他二级页采用左上返回，不显示悬浮加号。

- 看板：全局数据概览，点击销量和结算卡片进入对应主页。
- 销量：默认展示本月销量、近月趋势、产品/医院/客户销量明细。
- 结算：展示应结算、已结算、未结算、完成率、截至当前的客户预付款余额，以及按付款日期查询的实际付款流水。
- 悬浮加号：在看板、销量、结算三个主页面均出现，位于右下角、导航栏上缘约 16–24dp，按钮约 56dp；展开销量录入、费用录入、结算录入、新增客户、新增产品。取消后留在原主页，进入表单再返回时回到发起页；列表底部预留空间，避免遮挡最后一项。
- 设置：保留客户管理、产品管理和原有应用设置分类，移除“新增与录入”分组。

```mermaid
flowchart TD
  ROOT[启动 / 应用锁] --> SHELL[主容器：三个主页可左右滑动]
  SHELL --> HOME[看板]
  SHELL --> STATS[销量：默认本月]
  SHELL --> GLOBAL[结算：应结算/已结算/未结算]
  SHELL --> SET[齿轮：设置中心]
  HOME --> STATS
  HOME --> GLOBAL
  SET --> WIDGET[看板组件管理]
  SET --> CUST[客户管理]
  SET --> PROD[产品管理]
  SHELL --> ADD[右下角悬浮加号：新增录入菜单]
  STATS --> DETAIL[客户/医院/产品明细与来源记录]
  STATS --> CONFLICT[月销量来源比较]
  CUST --> HOSP[医院列表 → 科室 → 客户列表]
  CUST --> CD[客户详情：基础/销量/费用/结算]
  HOSP --> CD
  CD --> CE[新增/编辑客户及自定义字段]
  PROD --> PD[产品详情：历史/趋势/医院分布]
  PD --> PE[新增/编辑产品]
  ADD --> SE[日/月销量录入]
  ADD --> EE[费用录入]
  ADD --> PAY[结算录入：先选费用]
  ADD --> CE
  ADD --> PE
  GLOBAL --> ED[费用详情与付款时间线]
  CD --> ED
  ED --> SD[单笔结算详情 / 作废]
  WIDGET --> WE[组件编辑：尺寸/周期/筛选]
  SET --> INFO[个人与应用信息]
  SET --> DATA[数据管理]
  DATA --> IMPORT[字段映射 → 导入预览 → 结果]
  DATA --> EXPORT[导出配置 → 分享]
  DATA --> BACKUP[备份/恢复详情与确认]
  DATA --> STORAGE[空间管理/清理预览]
  SET --> SECURITY[安全隐私：锁/生物识别/脱敏]
  SET --> LOOK[个性化：主题/字体/组件]
  SET --> BIZ[业务设置：七类字典/自定义字段]
  BIZ --> DICT[字典列表与编辑]
  BIZ --> FIELD[自定义字段编辑/选项管理]
  SET --> STATSET[统计：周期/年度/月均/显示]
  SET --> NOTICE[通知：销量/月报/备份/更新]
  SET --> VERSION[版本：仓库/下载/日志/许可/隐私]
```

三级明细允许继续进入记录详情，不为“最多三级”牺牲追溯。返回保留列表筛选、滚动位置；编辑未保存时询问保存草稿/放弃；从设置返回原来的看板、销量或结算主页；新增与录入由三个主页右下角的悬浮加号进入。主页面横滑只在主页容器生效，图表拖动、表单、组件排序时不抢手势。

## 7. UI 规范与主要页面线框

尚未收到 UI 参考图；以下为商务蓝白方向草案，不是最终视觉稿。全部示例为虚构。

设计基线：Material 3 语义色，浅色蓝白、深色深蓝灰；主色暂定 #2463EB；卡片圆角 16dp，表单 12dp，间距 4/8/12/16/24dp；正文 14–16sp，主数字 32–40sp；触摸区至少 48dp。遵循系统字体缩放、TalkBack 标签、状态文字与图标双编码；内容避让状态栏、手势栏和键盘。普通动画 150–250ms，尊重减少动画设置。

### 首页与主导航

```text
┌────────────────────────────────┐
│ 看板 · 我的业务空间           ⚙ │
│ 2026 年 12 月             [筛选]│
│ ┌本月销量 · 盒────────────────┐│
│ │ 1,280                    →  ││
│ │ 另有 240 支 · 分单位查看     ││
│ └─────────────────────────────┘│
│ [年度 12,460 盒] [月均 1,038 盒]│
│ [客户 86] [覆盖医院 12] [产品 8]│
│ [本月新增客户 4]                │
│ 应结算 ¥8,000  已结算 ¥5,000    │
│ 未结算 ¥3,000     查看费用/结算 →│
│ 月销量趋势 · 盒   [折线 / 柱状] │
│ 医院排行 / 产品排行 / 客户排行  │
│ 月费用统计              [ ＋ ] │
├────────────────────────────────┤
│ 看板          销量        结算  │
└────────────────────────────────┘
```

所有卡片跳转携带相同周期/单位/过滤条件；冲突、缺失月份与月度未分摊显示数据完整性提示。编辑布局中可添加、移除、隐藏、长按拖动或按钮上移下移、选择 S/M/L 尺寸、修改周期和恢复默认；使用离散尺寸避免自由缩放破坏移动布局。窄屏一列/两列按组件最小宽度适配。

### 销量与结算主页

```text
销量                         ⚙      结算                         ⚙
2026 年 12 月                       2026 年 12 月 · 费用月份
本月 1,280 盒 / 另有 240 支          未结算 ¥3,000
近三个月销量趋势                    应结算 ¥8,000 / 已结算 ¥5,000
产品销量明细 →                      完成率 62.5%
医院销量明细 →                      待结算客户 / 费用明细 →
客户销量明细 →                      历史结算记录 →
                        [ ＋ ]                              [ ＋ ]
看板        销量        结算         看板        销量        结算
```

### 客户列表、客户详情（从设置进入）

```text
← 客户管理（设置内）      ← 林医生（示例）        编辑
[搜索姓名 / 医院 / 手机号]            示例医院 · 心内科 · 主任医师
[医院] [科室] [职称] [全部]           电话：138 **** 0000 [拨号]
示例医院 A       24 位客户  →         [基础] [销量] [费用] [结算]
  心内科         8 位客户   →         应结算 1,000 / 已结算 500
  呼吸科         6 位客户   →         未结算 500 / 完成率 50%
示例医院 B       18 位客户  →         12/18 学术服务 1,000 部分结算 →
[筛选：仅未归档]                     费用与结算明细 →
从设置进入与返回                     自定义字段遵循显示/脱敏规则
```

客户表单含姓名、手机号、医院/科室联动、职称、备注及动态字段；必填说明贴近控件，手机号默认不自动请求联系人权限。查看全部、搜索医院也能直接定位客户，空结果显示清除筛选。

### 产品列表与详情（从设置进入）

```text
← 产品管理（设置内）      ← 示例产品 A          编辑
[搜索产品名 / 规格]                   10 mg × 10 · 盒 · 启用
[启用] [全部] [停用]                  销售价 ¥25.00（可选）
示例产品 A · 10 mg × 10 · 盒  →       手工库存 100 盒（仅参考）
本月 320 盒                          [历史销量] [趋势] [医院分布]
示例产品 B · 2 ml · 支         →       本月 320 盒 · 院内 280 / 院外 40
本月 240 支                          12/18 示例医院 A  20 盒 →
从设置进入与返回                     [停用产品]
```

### 悬浮加号菜单、销量录入与冲突

```text
悬浮 ＋ → 新增录入菜单           ← 销量录入
新增与录入                          [每日] [月度]
[销量录入]  [费用录入]              日期 2026-12-18 / 月份 2026-12
[结算录入]  [新增客户]              客户 [搜索选择] → 自动显示医院科室
[新增产品]                          产品 [搜索选择]   单位：盒（锁定）
[关闭菜单]                          渠道 [院内]   数量 [     ]
                                    备注 [                 ]
                                    [保存] [保存并继续]

来源冲突：示例客户 / 产品 A / 院内 / 12 月
日记录合计 30 盒（2 笔）     月记录 35 盒（1 笔）
( ) 使用日记录  ( ) 使用月记录
原始记录均保留；本月采用所选来源，差额 5 盒。
[取消本次保存]                                  [确认并保存]
```

### 费用、结算与全局查询

```text
← 费用录入                    ← 结算录入
客户 [选择]                   客户 [选择] · 费用可选
医院/科室 [按发生日期归属]     应结算 ¥1,000.00
费用月份 [2026-12]            已结算 ¥500.00 / 剩余 ¥500.00
发生日期 [2026-12-18]          本次付款 [       ] 元 · 允许超额
费用类型 [学术会议费用]       支付日期 [2026-12-20]
金额 [         ] 元           支付方式 [银行转账]
服务说明 [必填]               支付凭证 [添加图片/PDF]
合同或审批依据 [必填]         备注 [                 ]
凭证 [添加]  备注 [     ]      [保存付款与抵扣]
[保存草稿] [确认费用]          未抵扣部分保留为客户预付款

结算（底部第三项）                 [导出]  ⚙
[费用月份 ▼] [医院] [费用类型] [结算状态]
应结算 ¥8,000 / 已结算 ¥5,000 / 未结算 ¥3,000
示例客户 A · 2 笔费用 · 未结算 ¥500 →
示例客户 B · 1 笔费用 · 已全部结算   →
点开费用：依据、凭证、结算时间线、作废说明；新增结算从主页悬浮加号进入
```

### 设置、导入及恢复

```text
← 设置中心                   ← 导入预览
档案管理：客户管理 / 产品管理
业务空间：我的业务空间       文件 → 字段映射 → 校验 → 确认
个人与应用信息          →    共 120 行：通过 116 / 待处理 4
数据管理                →    第 8 行：客户重名，选择关联对象
安全与隐私              →    第 15 行：与已有月销量来源冲突
个性化                  →    [查看错误] [返回修正] [确认导入]
业务设置                →
统计设置                →    ← 恢复预览
通知设置                →    备份日期 / 格式版本 / 记录数量
版本管理                →    附件校验结果 / 将替换当前数据
                             [取消] [创建恢复点并恢复]
```

通用页面状态：首次空数据、加载、无搜索结果、校验失败、存储不足、附件丢失、授权过期、导入取消、数据库升级失败均给可执行恢复入口。离线是正常状态，不展示持续错误横幅。

## 8. 安全与备份设计边界

敏感自定义字段从首次实现时就加密，不等第六阶段才补。字段的密文、随机 nonce、版本与必要认证上下文一起保存；默认遮罩，单次查看需认证并限时恢复遮罩；日志、异常、剪贴板、最近任务缩略图和导出均避免泄露。普通手机号需要搜索，默认私有数据库保存并界面脱敏；如果要求手机号也加密检索，需要单独确认精确匹配索引与搜索能力。

Keystore 密钥不可导出，不能直接把数据库复制到另一台手机后继续用旧密钥解密：[Android Keystore](https://developer.android.com/privacy-and-security/keystore)。建议使用标准库实现数据密钥封装：本机由 Keystore 保护；便携备份由用户备份口令派生的密钥保护，备份包包含必要参数、格式版本、清单和受保护的数据密钥。恢复后重新用新设备 Keystore 封装；不将明文口令写入设置，不将明文敏感数据写入暂存文件。

备份包含一致时间点的业务表、配置与附件；不含设备解锁凭据、系统生物识别和原设备 Keystore 私钥。数据库与附件备份通过写入协调和暂存清单形成一致快照，不能直接复制仍有 WAL 写入的 .db 文件。大包使用经过验证的流式加密方案，避免自行拼接分块协议。

跨数据库/文件系统没有天然整体事务：附件采用暂存→校验→原子改名→关联提交、失败补偿和孤儿文件清理；恢复使用旁路目录、持久恢复日志和重启恢复检查。系统备份/设备迁移规则需排除受本机密钥约束的数据，防止系统意外还原成不可解密状态：[Auto Backup](https://developer.android.com/identity/data/autobackup)。

首版恢复建议整库替换，暂不做复杂跨库合并；恢复前显示差异、创建安全恢复点并确认。密码遗失不承诺可恢复；自动备份若需要无人值守，用户首次设置便携备份凭据并确认后台使用方式。确认硬件/锁策略与后台工作兼容后才启用。

## 9. 分阶段实施与验收

每阶段验收通过才进入下一阶段，保留可安装 APK/版本标签及变更记录；阶段结束报告完成内容、修改文件、实际命令结果、已知问题和下一步。以下为工作包，不承诺未经工程验证的工期。

| 阶段 | 实现顺序与交付 | 必须通过的验收 |
|---|---|---|
| 0 本轮设计 | 核对 V1.2、口径、模型、页面、线框；收到 UI 图后修订；确认决定日志 | P0 口径与应用标识获确认，原型方向确认 |
| 1 项目基础 | 版本兼容验证→Gradle/Hilt/Room→主题/通用状态→看板/销量/结算三主页滑动、底栏上方悬浮加号与设置→基础 schema；建立文档与本地构建脚本 | assembleDebug、单测、lint；API 29 及当前目标版本模拟器启动/导航；切换不丢状态；数据库首次创建通过 |
| 2 客户管理 | 字典→客户 CRUD/归档→分类搜索→详情→归属历史→动态字段与敏感存储 | 医院科室一致性；同名/同号提示；类型/必填/选项验证；归档保留历史；进程重启后数据与脱敏正确 |
| 3 产品与销量 | 产品/单位/渠道→日月录入→来源决议→归属分配→统计/明细 | 30 与 35 来源切换结果；零值/跨年/季度/部分月；混合单位；同月跨院；重复点击、导入预留幂等；统计可追溯 |
| 4 费用与结算 | 类型/支付方式→草稿与确认→附件→付款主单/预付款→分次抵扣→全局查询→作废 | 超额800抵扣500留存300；无费用先付2000；跨月抵扣600；并发禁止重复抵扣；零应结算；日期口径；作废回补；销量不影响费用 |
| 5 驾驶舱与个性化 | 全部 15 类默认组件→图表/排行→点击下钻→布局增删隐藏排序尺寸周期→主题字体 | 卡片与明细同口径；重启布局恢复；恢复默认；长文字/大字体/深色；图表手势不触发主页误滑 |
| 6 数据与完整安全 | CSV→XLSX 选库验证→映射/预览/错误→字段导出→便携备份→恢复→锁/生物识别→通知/空间管理 | 中文/公式文本/大文件；备份错口令/损坏/旧版本/空间不足；换设备恢复敏感字段与附件；取消/中断不破坏原库；权限拒绝有反馈 |
| 7 构建与版本管理 | GitHub 私有仓库→提交 CI→Debug 产物→Release 签名与人工门禁→日志/版本/更新入口 | 全新 runner 可构建；Secrets 不出日志/包；相同签名覆盖安装保留数据；versionCode 单调递增；下载流程实机可用 |
| 8 全面回归与发布准备 | 端到端测试→历史版本迁移→恢复故障注入→性能与可访问性→隐私/许可→试用修复 | 所有 P0/P1 缺陷关闭或明确接受；基于真实执行结果验收；用户明确确认后才正式发布 |

第七阶段负责完整发布流程；如你同意，基础 CI 可在第一阶段提前建立以便每阶段留可安装产物，这只调整保障措施顺序，不删减后期发布工作。第八阶段是完整回归，不意味着前面阶段不测试。

建议性能验收数据集：1 万客户、100 万销量、10 万费用、20 万结算的虚构数据作为上限压力样本，实际常用规模另确认；先在指定参考设备测量，再约定 P95 搜索与首页时延目标。内存/耗时没有实测之前不写“已达标”。

重点自动化：纯 Kotlin 测业务口径与精确数值；Room 仪器测试外键/索引/事务/Migration；Compose 测表单/返回/导航/可访问性；端到端测“录入→统计→备份→换设备恢复”；故障注入覆盖进程终止、授权撤销、文件损坏和磁盘满。

## 10. GitHub 与发布策略

源码仓库建议私有。CI 执行 lint、testDebugUnitTest、assembleDebug，适合时跑模拟器仪器测试；依赖/Actions 固定经过验证的版本，工作流最小权限；只上传 APK、必要测试报告和 schema，绝不上传真实业务文件。测试产物有保留期限，不能视为长期安装包仓库：[GitHub 构建产物下载](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/download-workflow-artifacts)。

Release 工作流需要明确发布授权，签名密钥经 GitHub Secrets 注入临时路径，用完清理；另外离线备份签名密钥，密钥遗失会影响持续更新。Debug 与 Release 使用不同 applicationId 后缀，避免个人账本被调试构建覆盖。应用备份包与签名密钥备份是不同对象。

私有 Release 资源不能匿名获取：[GitHub Release assets API](https://docs.github.com/en/rest/releases/assets)。建议首版“检查更新/下载新版本”打开已登录的浏览器，由用户安装；自动联网检查需要另选公开元数据或用户认证流程，不能声称无服务器、无认证也能自动访问私有 Release。任何方案均不在 APK 内置私人访问令牌，也不静默安装。

## 11. 待确认产品问题

优先确认前六项；其余可在对应阶段启动前确认，不会自行把建议写成既定规则。

| 编号 | 问题 | 推荐默认 |
|---|---|---|
| Q1 | 日/月冲突是否按客户×产品×渠道×自然月选择一种来源？ | 是，保留原始记录，整月互斥，变更留痕 |
| Q2 | 月度来源遇到日图、部分月份查询如何处理？ | 不均摊；分列不可分摊月数据，标记精确统计不完整 |
| Q3 | 客户是否可能同时在多个医院/科室？历史按发生时还是现归属？ | 首版一个有效归属；换院保留历史；月内跨院允许分配月总量 |
| Q4 | 提前付款、超额付款已确认；是否首版还需要真实退款/退货？ | 已纳入预付款和后续跨单抵扣；真实退款/退货仍待确认，不能用作废替代 |
| Q5 | 能否接受私有仓库通过浏览器登录下载，暂不后台自动检查？ | 接受；若必须自动检查，确认是否允许公开版本清单/安装包 |
| Q6 | 库存是否只作参考？销量能否有小数？币种是什么？ | 手工参考库存；产品可限制整数，其余最多三位小数；人民币分 |
| Q7 | 月均分母、年度起始月、覆盖医院定义？ | 年度起始到当前月（含零月）；1 月起；有有效销量的医院 |
| Q8 | 应结算费用确认需哪些信息？是否必须上传凭证？ | 金额、月份、日期、客户、类型、服务说明、依据必填；凭证可后补 |
| Q9 | 姓名/手机号等普通字段是否也要求加密检索？ | 手机号私有库保存、展示脱敏；敏感自定义字段强制加密 |
| Q10 | 备份目的地、频率、保留数量、恢复方式？ | 用户指定目录；每日尽力执行；保留最近 7 份；整库替换并保留恢复点 |
| Q11 | Excel 是否需要旧 .xls？是否已有历史表和模板？ | 首版 .xlsx 与 UTF-8 CSV；待提供匿名字段样例后定映射 |
| Q12 | 首页默认 15 类组件是否全部可见？ | 全部存在，核心上置，排行/费用在下方；尺寸 S/M/L |
| Q13 | 提醒时间、附件类型/限额、常用数据规模？ | 后续确认；暂建议图片/PDF、单件 20MB，参数可调整 |
| Q14 | 包名、GitHub 仓库名、版权署名、参考手机和 UI 图？ | 仓库名 MedTrack；包名由你确认，发布后保持稳定；等待 UI 图 |
| Q15 | 是否同意先加密字段、阶段一提前基础 CI？ | 同意；安全随功能交付，发布流程仍阶段七完成 |

## 12. 本轮交付状态

完成：产品检查、架构推荐、完整目标目录、概念 ER 图与约束、导航图、主要页面线框、三组流程、阶段验收、确认清单。

未进行：Android 编码、工程初始化、数据库创建、编译、模拟器测试、APK 签名、仓库创建或发布。因此本轮没有 APK，也没有 Android 编译/测试通过的结论。

下一步：确认 Q1–Q6 与架构/页面方向，补充参考 UI 图片；更新决定日志后，按确认范围进入第一阶段。
