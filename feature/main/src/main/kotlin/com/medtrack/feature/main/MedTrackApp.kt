package com.medtrack.feature.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.core.content.edit
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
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
import com.medtrack.database.Kind
import java.time.*

private enum class MainTab(val label:String,val icon:ImageVector){
    Board("看板",Icons.Outlined.Dashboard),
    Sales("纯销",Icons.Outlined.BarChart),
    VolumeOnly("销量",Icons.Outlined.BarChart),
    Orders("进货",Icons.Outlined.Inventory2),
    Balance("结算",Icons.Outlined.AccountBalanceWallet)
}

@Composable
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null, exchange:Exchange?=null, repository:String="") {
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
    val modes=sales?.modes?.collectAsState(emptyList())?.value.orEmpty()
    var history by rememberSaveable {mutableStateOf("")}
    val desk=remember(selected,history,products,lines,rates,entries,people,directory,rules,orders,modes) {
        val current=history.ifEmpty {selected.takeIf {id->products.any {it.id==id && it.active}}.orEmpty()}
        Desk(current,products,lines.filter {it.counted}.map {it.sale},rates,entries,people,directory,rules,orders,modes){id->
            if(products.any {it.id==id && !it.active})history=id
            else {history="";selected=id;prefs.edit {putString("product",id)}}
        }
    }
    LaunchedEffect(desk.current?.id,desk.current?.active) {
        desk.current?.let {if(it.active && (it.id!=selected || history.isNotEmpty()))desk.select(it.id)}
    }
    CompositionLocalProvider(LocalDesk provides desk) {
    NavHost(navController = nav, startDestination = "main") {
        composable("main") { MainPages(sales, onSettings = { nav.navigate("settings") }, onEntry = { nav.navigate(it) }) }
        composable("performance/{month}"){entry->
            val month=requireNotNull(entry.arguments?.getString("month"))
            Volume(Report.Performance,month,{nav.navigate(it)},back={nav.popBackStack()})
        }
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
        composable("business"){if(sales!=null)BusinessPage(sales){nav.popBackStack()}}
        composable("terminals") {if(contacts!=null)TerminalManager(contacts,Kind.HOSPITAL){nav.popBackStack()}}
        composable("pharmacies") {if(contacts!=null)TerminalManager(contacts,Kind.PHARMACY){nav.popBackStack()}}
        composable("manage") {
            Page("客户管理",{nav.popBackStack()}) {
                item {Line("新增客户","单个填写或批量粘贴名单","",Icons.Outlined.PersonAdd){nav.navigate("customer")}}
                item {MenuGroup {
                    Line("客户档案","查看医生资料与个人账本","",Icons.Outlined.People){nav.navigate("customers")}
                    HorizontalDivider(Modifier.padding(start=58.dp),thickness=0.5.dp)
                    Line("客户自定义字段","补充档案信息","",Icons.Outlined.Tune){nav.navigate("fields")}
                }}
            }
        }
        composable("batch") { if(contacts!=null) BatchContacts(contacts,{nav.popBackStack()}) }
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

private fun mainTabs(purchases:Boolean)=if(purchases)
    listOf(MainTab.Board,MainTab.Sales,MainTab.Orders,MainTab.Balance)
else listOf(MainTab.Board,MainTab.VolumeOnly,MainTab.Balance)

@Composable
internal fun AppDock(purchases:Boolean,selected:Int,preview:Boolean=false,onSelect:(Int)->Unit){
    val tabs=mainTabs(purchases)
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface).then(if(preview)Modifier else Modifier.navigationBarsPadding())
        .selectableGroup().padding(horizontal=12.dp,vertical=3.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        tabs.forEachIndexed { i,tab ->
            val active=selected==i
            val ink=if(active)colors.primary else colors.onSurfaceVariant
            Column(Modifier.weight(1f).testTag((if(preview)"preview_tab_" else "tab_")+i).clip(RoundedCornerShape(12.dp))
                .selectable(selected=active,role=Role.Tab,onClick={onSelect(i)})
                .padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Icon(tab.icon,null,Modifier.size(25.dp),tint=ink)
                Spacer(Modifier.height(3.dp))
                Text(tab.label,color=ink,fontSize=12.sp,lineHeight=16.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPages(sales: SalesRepository?, onSettings: () -> Unit, onEntry: (String) -> Unit) {
    val mode=LocalDesk.current.mode
    val readOnly=LocalDesk.current.current?.active==false
    val entryLabels=buildMap {
        put("sales",if(mode.purchases)"纯销录入" else "销量录入")
        if(mode.purchases)put("purchase","进货录入")
        put("payment","结算录入")
    }
    val tabs=mainTabs(mode.purchases)
    val pager = key(mode.purchases){rememberPagerState(pageCount = { tabs.size })}
    val scope = rememberCoroutineScope()
    var showEntries by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),title = { Text(tabs[pager.currentPage.coerceAtMost(tabs.lastIndex)].label, fontSize=30.sp,letterSpacing=(-0.6).sp,fontWeight = FontWeight.Bold) }, actions = {
            IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) { Icon(Icons.Outlined.Settings, "设置",tint=MaterialTheme.colorScheme.primary) }
        }) },
        bottomBar = {
            AppDock(mode.purchases,pager.currentPage) {i->scope.launch {pager.animateScrollToPage(i)}}
        },
        floatingActionButton = {
            if(!readOnly)FloatingActionButton(onClick = { showEntries = true }, modifier = Modifier.testTag("add"),
                shape=RoundedCornerShape(50),containerColor=lake,contentColor=Color.White) {
                Icon(Icons.Outlined.Add, "新增录入")
            }
        },
    ) { padding ->
        HorizontalPager(verticalAlignment=Alignment.Top, state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            val tab=tabs.getOrNull(index)?:return@HorizontalPager
            key(tab,mode){
                when(tab) {
                    MainTab.Board -> Dashboard(sales,onEntry){onEntry("performance/"+it)}
                    MainTab.Sales,MainTab.VolumeOnly -> Volume(Report.Sales,YearMonth.now().toString(),onEntry,active=pager.currentPage==index)
                    MainTab.Orders -> Volume(Report.Purchases,YearMonth.now().toString(),onEntry,active=pager.currentPage==index)
                    MainTab.Balance -> Settlement(onEntry)
                }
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
                LocalDesk.current.current?.let {Caption(it.full)}
                entryLabels.forEach { (route,label) ->
                    val colors=MaterialTheme.colorScheme
                    val ink=when(route){"purchase"->if(colors.background.luminance()>.5f)Color(0xff00766b) else Color(0xff6cd9c0);"sales"->colors.primary;else->if(colors.background.luminance()>.5f)Color(0xff6951bc) else Color(0xffcabaff)}
                    val icon=when(route){"purchase"->Icons.Outlined.Inventory2;"sales"->Icons.Outlined.BarChart;else->Icons.Outlined.AccountBalanceWallet}
                    val detail=when(route){"purchase"->"医院或药店 · 逐笔或整月";"sales"->"选择客户 · 区间或整月";else->"选择客户 · 金额与结算方式"}
                    Card({showEntries=false;onEntry(route)},Modifier.fillMaxWidth().testTag("entry_"+route),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=ink.copy(.07f))) {
                        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Box(Modifier.size(44.dp).background(ink.copy(.12f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
                                Icon(icon,null,Modifier.size(24.dp),tint=ink)
                            }
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                Text(label,fontWeight=FontWeight.SemiBold,fontSize=16.sp,color=colors.onSurface)
                                Caption(detail)
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint=ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingLink(title:String,hint:String,icon:ImageVector,open:()->Unit){
    Row(Modifier.fillMaxWidth().clip(paperShape).background(MaterialTheme.colorScheme.surface)
        .clickable(onClick=open).padding(horizontal=14.dp,vertical=11.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        BadgeIcon(icon)
        Text(title,fontWeight=FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Caption(hint)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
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
        item {Caption("基础资料")}
        item { MenuGroup {
            SettingLink("客户管理","档案与新增",Icons.Outlined.People){onNavigate("manage")}
            HorizontalDivider(Modifier.padding(start=58.dp),thickness=0.5.dp)
            SettingLink("终端管理","医院与药店",Icons.Outlined.Storefront){onNavigate("terminals")}
            HorizontalDivider(Modifier.padding(start=58.dp),thickness=0.5.dp)
            SettingLink("产品管理","资料与定价",Icons.Outlined.Inventory2){onNavigate("products")}
        }}
        item {Caption("业务与数据")}
        item {MenuGroup {
            SettingLink("业务管理","渠道与进货",Icons.Outlined.Tune){onNavigate("business")}
            HorizontalDivider(Modifier.padding(start=58.dp),thickness=0.5.dp)
            SettingLink("数据管理","备份与导出",Icons.Outlined.Storage){onNavigate("data")}
        }}
        item { SettingLink("版本与关于","检查更新",Icons.Outlined.Info){onNavigate("about")} }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, onBack: () -> Unit, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        CenterAlignedTopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),title = { Text(title,fontSize=18.sp,fontWeight=FontWeight.SemiBold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "返回",Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary) } })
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
