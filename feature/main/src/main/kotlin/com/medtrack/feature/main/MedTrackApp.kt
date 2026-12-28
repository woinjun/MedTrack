package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.medtrack.model.AppPreferences
import com.medtrack.model.ThemeMode
import kotlinx.coroutines.launch
import com.medtrack.data.*
import com.medtrack.database.SalesConfig
import java.time.*
import java.time.format.DateTimeFormatter

private val tabs = listOf("看板", "销量", "结算")
private val tabIcons = listOf(Icons.Outlined.Dashboard, Icons.Outlined.BarChart, Icons.Outlined.AccountBalanceWallet)
private val entryLabels = linkedMapOf("sales" to "销量录入", "expense" to "费用录入", "payment" to "结算录入", "customer" to "新增客户", "product" to "新增产品")
private val destinations = mapOf(
    "expense" to ("费用录入" to "第四阶段开放费用草稿、确认、凭证和费用明细。"),
    "payment" to ("结算录入" to "第四阶段开放付款与预付款。支持无费用单提前付款，超额部分留作客户预付款，后续可抵扣。"),
    "data" to ("数据管理" to "第六阶段开放 Excel / CSV 导入导出、加密备份和恢复。"),
    "security" to ("安全与隐私" to "应用锁与备份保护尚未开放。当前版本仅供基础功能验收，请勿录入敏感信息。"),
    "widgets" to ("看板组件" to "第五阶段开放组件添加、隐藏、排序、尺寸和周期设置。"),
    "notifications" to ("通知设置" to "第六阶段开放销量、统计和备份提醒。"),
)

@Composable
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "main") {
        composable("main") { MainPages(state, contacts, sales, onSettings = { nav.navigate("settings") }, onEntry = { nav.navigate(it) }) }
        listOf("customer","customers","directory","fields","detail/{id}","edit/{id}").forEach { path ->
            composable(path) { entry ->
                if (contacts != null) ContactsScreen(contacts,path,entry.arguments?.getString("id"),{ nav.navigate(it) },{ nav.popBackStack() })
            }
        }
        listOf("sales","sales/{id}","product","products","business","statistics","productEdit/{id}",
            "productDetail/{id}","report","customerSales/{id}","productSales/{id}").forEach { path ->
            composable(path) { entry ->
                if(sales!=null && contacts!=null) SalesScreen(sales,contacts,path,entry.arguments?.getString("id"),{nav.navigate(it)},{nav.popBackStack()})
            }
        }
        composable("settings") { SettingsPage(state, onSave, { nav.popBackStack() }, { nav.navigate(it) }) }
        destinations.forEach { (route, copy) ->
            composable(route) { PlannedPage(copy.first, copy.second) { nav.popBackStack() } }
        }
        composable("about") {
            Page("关于应用", { nav.popBackStack() }) {
                item { InfoCard("MedTrack 医药业务助手", "0.3.0 · 产品与销量版\nAndroid 10 及以上 · 本地优先") }
                item { InfoCard("客户管理", "可维护医院、科室、职称与自定义字段，搜索和归档客户。") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPages(state: MainState, contacts: com.medtrack.data.ContactRepository?, sales: SalesRepository?, onSettings: () -> Unit, onEntry: (String) -> Unit) {
    val people = contacts?.people?.collectAsState(emptyList())?.value.orEmpty().filterNot { it.archived }
    val current=YearMonth.now()
    val cfg=sales?.config?.collectAsState(SalesConfig())?.value?:SalesConfig()
    val products=sales?.products?.collectAsState(emptyList())?.value.orEmpty()
    val rows=sales?.lines?.collectAsState(emptyList())?.value.orEmpty().filter { it.counted }.map { it.sale }
    val month=rows.filter { it.month==current.toString() }
    val start=financialStart(current,cfg.yearStart)
    val year=rows.filter { it.month in start.toString()..current.toString() }
    val months=java.time.temporal.ChronoUnit.MONTHS.between(start,current).toInt()+1
    val monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    var showEntries by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text(tabs[pager.currentPage], fontWeight = FontWeight.Bold) }, actions = {
            IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) { Icon(Icons.Outlined.Settings, "设置") }
        }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(selected = pager.currentPage == i,
                        onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        icon = { Icon(tabIcons[i], null) }, label = { Text(label) }, modifier = Modifier.testTag("tab_$i"))
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showEntries = true }, modifier = Modifier.testTag("add"),
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                Icon(Icons.Outlined.Add, "新增录入")
            }
        },
    ) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (index == 0) state.preferences.spaceName else "本月${tabs[index]}情况", modifier = Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.labelLarge)
                    Text(LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy 年 M 月")), style = MaterialTheme.typography.labelMedium)
                } }
                when (index) {
                    0 -> {
                        item { MetricCard("本月销量", month.totals(), "按单位统计 · 本月覆盖医院 "+month.distinctBy { it.hospital }.size, prominent = true) }
                        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MetricCard("年度销量", year.totals(), "$start 起", modifier = Modifier.weight(1f))
                            MetricCard("月均销量", year.totals(months), "含本月及零销量月", modifier = Modifier.weight(1f))
                        } }
                        item { MenuRow("客户 ${people.size}　·　本月新增 ${people.count { it.created>=monthStart }}", Icons.Outlined.People) { onEntry("customers") } }
                        item { InfoCard("建档医院 ${people.mapNotNull { it.hospital }.distinct().size}　·　启用产品 ${products.count { it.active }}", "按在册客户的当前医院统计") }
                        item { InfoCard("费用与结算", "应结算 ¥0.00　已结算 ¥0.00\n未结算 ¥0.00　预付款 ¥0.00") }
                        if (people.isEmpty()) item { InfoCard("建立第一份客户档案", "点右下角＋，选择「新增客户」。没有医院时可在表单里直接添加。") }
                    }
                    1 -> {
                        item { MetricCard("本月销量", month.totals(), "按单位汇总数量，不代表效价或营收", prominent = true) }
                        item { MenuRow("销量统计与明细",Icons.Outlined.BarChart) { onEntry("report") } }
                        item { Trend(rows,current.minusMonths(2),current) }
                        month.groupBy { it.product }.forEach { (id,list) ->
                            item { MenuRow(list.first().description+" · "+list.totals(),Icons.Outlined.Inventory2) { onEntry("productSales/"+id) } }
                        }
                    }
                    2 -> {
                        item { MetricCard("未结算费用", "¥0.00", "应结算 ¥0.00　·　已结算 ¥0.00", prominent = true) }
                        item { MetricCard("客户预付款余额", "¥0.00", "超额付款与提前付款保留为预付款") }
                        item { InfoCard("结算完成率　—", "暂无应结算费用") }
                        item { InfoCard("暂无结算记录", "支持一笔费用多次付款，也支持先付款、后抵扣。付款与费用抵扣分别记录，不重复计入。") }
                    }
                }
                state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            }
        }
    }
    if (showEntries) {
        ModalBottomSheet(onDismissRequest = { showEntries = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("新增录入", style = MaterialTheme.typography.headlineSmall)
                Text("选择需要录入的业务", style = MaterialTheme.typography.bodyMedium)
                entryLabels.forEach { (route, label) ->
                    val icon = when (route) {
                        "sales" -> Icons.Outlined.BarChart
                        "expense" -> Icons.AutoMirrored.Outlined.ReceiptLong
                        "payment" -> Icons.Outlined.AccountBalanceWallet
                        "customer" -> Icons.Outlined.PersonAdd
                        else -> Icons.Outlined.Inventory2
                    }
                    MenuRow(label, icon, Modifier.testTag("entry_$route")) { showEntries = false; onEntry(route) }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(state: MainState, onSave: (AppPreferences) -> Unit, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    var name by rememberSaveable(state.preferences.spaceName) { mutableStateOf(state.preferences.spaceName) }
    var theme by rememberSaveable(state.preferences.theme) { mutableStateOf(state.preferences.theme) }
    val changed = name.trim() != state.preferences.spaceName || theme != state.preferences.theme
    val valid = name.trim().isNotEmpty() && name.trim().length <= 40
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val requestBack = { if (changed) confirmDiscard = true else onBack() }
    BackHandler(enabled = changed) { confirmDiscard = true }
    if (confirmDiscard) {
        AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text("放弃未保存的设置？") },
            text = { Text("返回后仍使用上次保存的名称与外观。") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("放弃修改") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") } })
    }
    Page("设置", requestBack) {
        item { Text("业务空间", style = MaterialTheme.typography.titleMedium) }
        item { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("空间名称") },
            singleLine = true, isError = !valid, supportingText = { Text("1–40 个字符") }, modifier = Modifier.fillMaxWidth()) }
        item {
            Text("外观", style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = theme == mode, role = Role.RadioButton, onClick = { theme = mode }
                    ), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = theme == mode, onClick = null, modifier = Modifier.padding(12.dp))
                        Text(when (mode) { ThemeMode.SYSTEM -> "跟随系统"; ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色" })
                    }
                }
            }
            Button(onClick = { onSave(AppPreferences(name.trim(), theme)) }, enabled = valid && changed && state.loaded && !state.saving) {
                Text(if (state.saving) "保存中…" else "保存设置")
            }
            Text(if (!changed && state.loaded) "当前设置已保存到本机" else "保存后生效", style = MaterialTheme.typography.bodySmall)
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        item { Text("档案管理", style = MaterialTheme.typography.titleMedium) }
        item { MenuRow("客户管理", Icons.Outlined.People) { onNavigate("customers") } }
        item { MenuRow("医院、科室与职称", Icons.Outlined.LocalHospital) { onNavigate("directory") } }
        item { MenuRow("客户自定义字段", Icons.Outlined.Tune) { onNavigate("fields") } }
        item { MenuRow("产品管理", Icons.Outlined.Inventory2) { onNavigate("products") } }
        item { Text("应用设置", style = MaterialTheme.typography.titleMedium) }
        listOf("data" to "数据管理", "security" to "安全与隐私", "widgets" to "看板组件", "business" to "业务设置",
            "statistics" to "统计设置", "notifications" to "通知设置", "about" to "版本与关于").forEach { (route, label) ->
            item { MenuRow(label, Icons.Outlined.Tune) { onNavigate(route) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(title) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } })
    }) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun PlannedPage(title: String, description: String, onBack: () -> Unit) {
    Page(title, onBack) {
        item { InfoCard("功能尚未开放", description) }
        item { Text("当前仅提供页面骨架，不接收或保存业务数据。", style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun MenuRow(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null); Text(title, modifier = Modifier.weight(1f)); Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, detail: String, modifier: Modifier = Modifier, prominent: Boolean = false) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(
        containerColor = if (prominent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(value, fontSize = if (prominent) 36.sp else 26.sp, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun InfoCard(title: String, description: String) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
