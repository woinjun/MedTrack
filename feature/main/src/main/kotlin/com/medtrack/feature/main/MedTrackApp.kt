package com.medtrack.feature.main

import androidx.compose.foundation.background
import androidx.core.content.edit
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
import java.time.*

private val tabs = listOf("看板", "销量", "结算")
private val tabIcons = listOf(Icons.Outlined.Dashboard, Icons.Outlined.BarChart, Icons.Outlined.AccountBalanceWallet)
private val entryLabels = linkedMapOf("purchase" to "进货录入","sales" to "纯销录入", "payment" to "结算录入")

@Composable
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null, finance: FinanceRepository? = null, exchange:Exchange?=null, repository:String="") {
    val nav = rememberNavController()
    val context=androidx.compose.ui.platform.LocalContext.current
    val prefs=remember {context.getSharedPreferences("medtrack.selection",android.content.Context.MODE_PRIVATE)}
    var selected by rememberSaveable {mutableStateOf(prefs.getString("product","").orEmpty())}
    val products=sales?.products?.collectAsState(emptyList())?.value.orEmpty()
    val lines=sales?.lines?.collectAsState(emptyList())?.value.orEmpty()
    val rates=sales?.rates?.collectAsState(emptyList())?.value.orEmpty()
    val entries=sales?.entries?.collectAsState(emptyList())?.value.orEmpty()
    val people=contacts?.people?.collectAsState(emptyList())?.value.orEmpty()
    val directory=contacts?.directory?.collectAsState(emptyList())?.value.orEmpty()
    val rules=sales?.rules?.collectAsState(emptyList())?.value.orEmpty()
    val orders=sales?.purchases?.collectAsState(emptyList())?.value.orEmpty()
    val desk=remember(selected,products,lines,rates,entries,people,directory,rules,orders) {
        Desk(selected,products,lines.filter {it.counted}.map {it.sale},rates,entries,people,directory,rules,orders){selected=it;prefs.edit {putString("product",selected)}}
    }
    LaunchedEffect(desk.current?.id) {
        desk.current?.let {if(it.id!=selected)desk.select(it.id)}
    }
    CompositionLocalProvider(LocalDesk provides desk) {
    NavHost(navController = nav, startDestination = "main") {
        composable("main") { MainPages(sales, onSettings = { nav.navigate("settings") }, onEntry = { nav.navigate(it) }) }
        listOf("customer","customers","fields","detail/{id}","edit/{id}").forEach { path ->
            composable(path) { entry ->
                if (contacts != null) ContactsScreen(contacts,path,entry.arguments?.getString("id"),{ nav.navigate(it) },{ nav.popBackStack() })
            }
        }
        listOf("purchase","rules/{id}","sales","sales/{id}","payment","payment/{id}","move/{id}","product","products","productEdit/{id}",
            "hospitalBalance/{id}","summary/{id}","account/{id}").forEach {path->
            composable(path) {entry->
                val id=entry.arguments?.getString("id").orEmpty()
                val go:(String)->Unit={nav.navigate(it)}
                val back:()->Unit={nav.popBackStack()}
                when(val route=path.substringBefore("/")){
                    "purchase"->if(sales!=null)PurchaseForm(sales,go,back)
                    "rules"->if(sales!=null)RulePage(sales,id,back)
                    "products"->Catalog(go,back)
                    "product","productEdit"->if(sales!=null)Profile(sales,id,back)
                    "hospitalBalance","summary"->Balances(route,id,go,back)
                    "account"->Doctor(id,go,back)
                    else->if(sales!=null)Booking(route,id,sales,go,back)
                }
            }
        }
        composable("ledger"){
            val book=finance?.ledger?.collectAsState(Ledger())?.value?:Ledger()
            Page("旧版账本",{nav.popBackStack()}){
                item {Caption("旧版单据没有关联产品，仅供核对。付款不会自动抵扣新账。")}
                if(book.docs.isEmpty())item {Caption("暂无旧版单据")}
                items(book.docs.size){i->
                    val v=book.docs[i]
                    InfoCard(LocalDesk.current.name(v.customer)+" · "+v.category+" · "+displayMoney(v.cents),
                        listOf(v.date,if(v.payment)"付款" else "费用",book.status(v),"已抵扣 "+displayMoney(book.used(v)),v.description,v.basis,v.note).filter {it.isNotBlank()}.joinToString(" · "))
                }
            }
        }
        composable("manage") {
            Page("客户管理",{nav.popBackStack()}) {
                item {Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    ActionTile("新增客户",Icons.Outlined.PersonAdd,true){nav.navigate("customer")}
                    ActionTile("批量新增客户",Icons.Outlined.GroupAdd,false){nav.navigate("batch")}
                }}
                item {MenuGroup {
                    Line("客户档案","查看在册和已归档的客户","",Icons.Outlined.People){nav.navigate("customers")}
                    HorizontalDivider(Modifier.padding(horizontal=16.dp))
                    Line("客户自定义字段","补充档案信息","",Icons.Outlined.Tune){nav.navigate("fields")}
                }}
            }
        }
        composable("batch") { if(exchange!=null && contacts!=null) BatchContacts(exchange,contacts,{nav.popBackStack()}) }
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
    }}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPages(sales: SalesRepository?, onSettings: () -> Unit, onEntry: (String) -> Unit) {
    var period by rememberSaveable {mutableStateOf(YearMonth.now().toString())}
    var volumeReset by rememberSaveable {mutableIntStateOf(0)}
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
        HorizontalPager(verticalAlignment=Alignment.Top, state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            when(index) {
                0 -> Dashboard(sales,onEntry){period=it;volumeReset++;scope.launch {pager.animateScrollToPage(1)}}
                1 -> key(volumeReset){Volume(period,{period=it},onEntry)}
                else -> Settlement(onEntry)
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
                            Column(Modifier.fillMaxWidth().padding(horizontal=3.dp,vertical=17.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                val colors=MaterialTheme.colorScheme
                                val ink=when(route){"purchase"->colors.secondary;"sales"->colors.primary;else->colors.error}
                                val icon=when(route){"purchase"->Icons.Outlined.Inventory2;"sales"->Icons.Outlined.BarChart;else->Icons.Outlined.AccountBalanceWallet}
                                Box(Modifier.size(46.dp).background(ink.copy(alpha=.1f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center) {
                                    Icon(icon,null,Modifier.size(25.dp),tint=ink)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(label,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold)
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
        item {Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){BadgeIcon(Icons.Outlined.Dashboard);Text("Medtrack",fontWeight=FontWeight.Bold,fontSize=22.sp)}}
        item {
            Caption("外观")
            Spacer(Modifier.height(6.dp))
            Segments(listOf("跟随系统","浅色","深色"),state.preferences.theme.ordinal,state.loaded && !state.saving) {
                onSave(state.preferences.copy(theme=ThemeMode.entries[it]))
            }
            state.error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        }
        item {Caption("业务管理")}
        item { MenuGroup {
            Line("客户管理","新增、批量新增与客户档案","",Icons.Outlined.People){onNavigate("manage")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            Line("产品管理","纯销、考核规则与结算价","",Icons.Outlined.Inventory2){onNavigate("products")}
            HorizontalDivider(Modifier.padding(horizontal=16.dp))
            Line("数据管理","导入、导出与备份","",Icons.Outlined.Storage){onNavigate("data")}
        }}
        item { Line("版本与关于","检查更新与查看更新日志","",Icons.Outlined.Info){onNavigate("about")} }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),title = { Text(title,fontWeight=FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } })
    }) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp,6.dp,16.dp,28.dp), verticalArrangement = sectionSpacing, content = content)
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
