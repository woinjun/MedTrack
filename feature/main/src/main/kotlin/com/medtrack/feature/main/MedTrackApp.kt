package com.medtrack.feature.main

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null, finance: FinanceRepository? = null, exchange:Exchange?=null, repository:String="") {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "main") {
        composable("main") { MainPages(contacts, sales, finance, onSettings = { nav.navigate("settings") }, onEntry = { nav.navigate(it) }) }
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
                item {Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    ActionTile("新增客户",Icons.Outlined.PersonAdd,true){nav.navigate("customer")}
                    ActionTile("批量新增客户",Icons.Outlined.GroupAdd,false){nav.navigate("batch")}
                }}
                item {MenuGroup {
                    MenuRow("客户档案",Icons.Outlined.People){nav.navigate("customers")}
                    HorizontalDivider(Modifier.padding(horizontal=16.dp))
                    MenuRow("医院、科室与职称",Icons.Outlined.LocalHospital){nav.navigate("directory")}
                    HorizontalDivider(Modifier.padding(horizontal=16.dp))
                    MenuRow("客户自定义字段",Icons.Outlined.Tune){nav.navigate("fields")}
                }}
            }
        }
        composable("batch") { if(exchange!=null && contacts!=null) BatchContacts(exchange,contacts,{nav.popBackStack()}) }
        composable("hospitalBalance/{hospital}") {entry->
            if(finance!=null && contacts!=null) HospitalBalance(finance,contacts,entry.arguments?.getString("hospital").orEmpty(),{nav.navigate(it)},{nav.popBackStack()})
        }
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
private fun MainPages(contacts: com.medtrack.data.ContactRepository?, sales: SalesRepository?, finance: FinanceRepository?, onSettings: () -> Unit, onEntry: (String) -> Unit) {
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
        topBar = { TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),title = { Text(tabs[pager.currentPage], fontWeight = FontWeight.Bold) }, actions = {
            IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) { Icon(Icons.Outlined.Settings, "设置") }
        }) },
        bottomBar = {
            val colors=MaterialTheme.colorScheme
            Row(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding()
                .selectableGroup().padding(horizontal=16.dp,vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i,label ->
                    val active=pager.currentPage==i
                    val ink=if(active)colors.primary else colors.onSurfaceVariant
                    Column(Modifier.weight(1f).testTag("tab_"+i).clip(RoundedCornerShape(12.dp))
                        .background(if(active)colors.primaryContainer else Color.Transparent)
                        .selectable(selected=active,role=Role.Tab,onClick={scope.launch {pager.animateScrollToPage(i)}})
                        .padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(tabIcons[i],null,Modifier.size(22.dp),tint=ink)
                        Spacer(Modifier.height(3.dp))
                        Text(label,color=ink,fontSize=13.sp,lineHeight=18.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showEntries = true }, modifier = Modifier.testTag("add"),
                shape=RoundedCornerShape(16.dp),containerColor=lake,contentColor=Color.White) {
                Icon(Icons.Outlined.Add, "新增录入")
            }
        },
    ) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            when(index) {
                0 -> Home15(current,month,products,sales,balance,onEntry)
                1 -> Sales15(rows,customers.associate {it.id to it.name},products)
                else -> Balance15(balance,book,contacts,onEntry)
            }
        }
    }
    if (showEntries) {
        ModalBottomSheet(containerColor=MaterialTheme.colorScheme.surface,dragHandle=null,onDismissRequest = { showEntries = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(top=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("新增录入",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    IconButton({showEntries=false}){Icon(Icons.Outlined.Close,"关闭")}
                }
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    entryLabels.forEach { (route,label) ->
                        Card({showEntries=false;onEntry(route)},Modifier.weight(1f).testTag("entry_"+route),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.background)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                val colors=MaterialTheme.colorScheme
                                val salesEntry=route=="sales"
                                Box(Modifier.size(46.dp).background(if(salesEntry)colors.primaryContainer else colors.secondaryContainer,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center) {
                                    Icon(if(salesEntry) Icons.Outlined.BarChart else Icons.Outlined.AccountBalanceWallet,null,Modifier.size(25.dp),tint=if(salesEntry)colors.primary else colors.secondary)
                                }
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
            Caption("外观")
            Spacer(Modifier.height(6.dp))
            Segments(listOf("跟随系统","浅色","深色"),state.preferences.theme.ordinal,state.loaded && !state.saving) {
                onSave(state.preferences.copy(theme=ThemeMode.entries[it]))
            }
            state.error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        }
        item { MenuGroup {
            MenuRow("客户管理",Icons.Outlined.People){onNavigate("manage")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            MenuRow("产品管理",Icons.Outlined.Inventory2){onNavigate("products")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            MenuRow("费用管理",Icons.Outlined.AccountBalanceWallet){onNavigate("financeOptions")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            MenuRow("数据管理",Icons.Outlined.Storage){onNavigate("data")}
        }}
        item { MenuGroup {
            MenuRow("业务设置",Icons.Outlined.Work){onNavigate("business")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            MenuRow("统计设置",Icons.Outlined.BarChart){onNavigate("statistics")}
        }}
        item { MenuRow("版本与关于",Icons.Outlined.Info){onNavigate("about")} }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),title = { Text(title,fontWeight=FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } })
    }) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp,6.dp,16.dp,28.dp), verticalArrangement = gaps15, content = content)
    }
}

@Composable
private fun MenuGroup(content:@Composable ()->Unit){
    Column(Modifier.fillMaxWidth().clip(paperShape).background(MaterialTheme.colorScheme.surface).padding(vertical=3.dp)) {content()}
}

@Composable
internal fun MenuRow(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors=MaterialTheme.colorScheme
    Surface(onClick=onClick,modifier=modifier,shape=paperShape,color=colors.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(icon,null,Modifier.size(21.dp),tint=colors.primary)
            Text(title,Modifier.weight(1f),fontSize=15.sp)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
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
