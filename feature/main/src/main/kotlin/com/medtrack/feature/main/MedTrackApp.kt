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
private val entryLabels = linkedMapOf("sales" to "销量录入", "payment" to "结算录入")

@Composable
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null, finance: FinanceRepository? = null, board:Board=Board(), dashboard:DashboardRepository?=null, exchange:Exchange?=null, repository:String="") {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "main") {
        composable("main") { MainPages(state, contacts, sales, finance, board, onSettings = { nav.navigate("settings") }, onEntry = { nav.navigate(it) }) }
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
        listOf("expense","payment","expense/{id}","payment/{id}","ledger","account/{id}","draft/{id}","financeOptions").forEach { path ->
            composable(path) { entry ->
                if(finance!=null && contacts!=null) FinanceScreen(finance,contacts,path,entry.arguments?.getString("id"),{nav.navigate(it)},{nav.popBackStack()})
            }
        }
        composable("manage") {
            Page("客户管理",{nav.popBackStack()}) {
                item { Button({nav.navigate("customer")},Modifier.fillMaxWidth()) {Text("新增客户")} }
                item { MenuRow("批量新增客户",Icons.Outlined.GroupAdd) {nav.navigate("batch")} }
                item { MenuRow("客户档案",Icons.Outlined.People) {nav.navigate("customers")} }
                item { MenuRow("医院、科室与职称",Icons.Outlined.LocalHospital) {nav.navigate("directory")} }
                item { MenuRow("客户自定义字段",Icons.Outlined.Tune) {nav.navigate("fields")} }
            }
        }
        composable("batch") { if(exchange!=null && contacts!=null) BatchContacts(exchange,contacts,{nav.navigate("sheet")},{nav.popBackStack()}) }
        composable("summary/{type}") { entry ->
            if(finance!=null && contacts!=null) AccountSummary(finance,contacts,entry.arguments?.getString("type").orEmpty(),{nav.navigate(it)},{nav.popBackStack()})
        }
        composable("settings") { SettingsPage(state, onSave, { nav.popBackStack() }, { nav.navigate(it) }) }
        listOf("data","sheet","backup").forEach {path->
            composable(path) {
                if(exchange!=null) DataScreen(path,exchange,{nav.navigate(it)},{nav.popBackStack()})
            }
        }
        composable("about") { VersionPage(repository,{nav.navigate(it)},{nav.popBackStack()}) }
        listOf("changes","licenses","privacy").forEach {path->
            composable(path) { VersionDocument(path) {nav.popBackStack()} }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPages(state: MainState, contacts: com.medtrack.data.ContactRepository?, sales: SalesRepository?, finance: FinanceRepository?, board:Board, onSettings: () -> Unit, onEntry: (String) -> Unit) {
    val customers = contacts?.people?.collectAsState(emptyList())?.value.orEmpty()
    val current=YearMonth.now()
    val book=finance?.ledger?.collectAsState(Ledger())?.value?:Ledger()
    val balance=remember(book) {book.overview()}
    val products=sales?.products?.collectAsState(emptyList())?.value.orEmpty()
    val lines=sales?.lines?.collectAsState(emptyList())?.value.orEmpty()
    val rows=remember(lines) {lines.filter { it.counted }.map { it.sale }}
    val month=remember(rows,current) {rows.filter { it.month==current.toString() }}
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
            when(index) {
                0 -> Home15(current,month,products,sales,balance,onEntry)
                1 -> Sales15(rows,customers.associate {it.id to it.name},products)
                else -> Balance15(balance,onEntry)
            }
        }
    }
    if (showEntries) {
        ModalBottomSheet(onDismissRequest = { showEntries = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("新增录入", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    entryLabels.forEach { (route,label) ->
                        Card({showEntries=false;onEntry(route)},Modifier.weight(1f).testTag("entry_"+route)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Icon(if(route=="sales") Icons.Outlined.BarChart else Icons.Outlined.AccountBalanceWallet,null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(8.dp))
                                Text(label)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(state: MainState, onSave: (AppPreferences) -> Unit, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    Page("设置",onBack) {
        item {
            Text("外观")
            Row(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(selected=state.preferences.theme==mode,onClick={onSave(state.preferences.copy(theme=mode))},
                        enabled=state.loaded && !state.saving,label={Text(when(mode){ThemeMode.SYSTEM->"跟随系统";ThemeMode.LIGHT->"浅色";ThemeMode.DARK->"深色"})})
                }
            }
            state.error?.let {Text(it)}
        }
        item { MenuRow("客户管理",Icons.Outlined.People){onNavigate("manage")} }
        item { MenuRow("产品管理",Icons.Outlined.Inventory2){onNavigate("products")} }
        item { MenuRow("费用管理",Icons.Outlined.AccountBalanceWallet){onNavigate("financeOptions")} }
        item { MenuRow("数据管理",Icons.Outlined.Storage){onNavigate("data")} }
        item { HorizontalDivider() }
        item { MenuRow("业务设置",Icons.Outlined.Tune){onNavigate("business")} }
        item { MenuRow("统计设置",Icons.Outlined.BarChart){onNavigate("statistics")} }
        item { HorizontalDivider() }
        item { MenuRow("版本与关于",Icons.Outlined.Info){onNavigate("about")} }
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
internal fun MenuRow(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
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
