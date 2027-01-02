package com.medtrack.feature.main
import com.medtrack.data.saveOrder
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.core.content.edit
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.list.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import kotlinx.coroutines.CancellationException
import ui.feice.mochi.shape.MochiRoundedRectangle
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    Board("看板",Lucide.Dashboard),
    Sales("纯销",Lucide.BarChart),
    Orders("流向",Lucide.Inventory2),
    Balance("费用",Lucide.AccountBalanceWallet)
}

@Composable
fun MedTrackApp(state: MainState, onSave: (AppPreferences) -> Unit, contacts: com.medtrack.data.ContactRepository? = null, sales: SalesRepository? = null, exchange:Exchange?=null, repository:String="") {
    val nav = rememberNavController()
    val context=androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(nav){
        nav.currentBackStackEntryFlow.collect {entry->
            Diagnostics.record(context,"screen "+entry.destination.route?.substringBefore("/"))
        }
    }
    val prefs=remember {context.getSharedPreferences("medtrack.selection",android.content.Context.MODE_PRIVATE)}
    var selected by rememberSaveable {mutableStateOf(prefs.getString("product","").orEmpty())}
    val products=sales?.products?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val latestProducts by rememberUpdatedState(products)
    val rates=sales?.rates?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val people=contacts?.people?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val directory=contacts?.directory?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val plans=sales?.plans?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val goals=sales?.goals?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val rules=sales?.rules?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val modes=sales?.modes?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    val accounts=remember(sales){sales?.accounts}?.collectAsStateWithLifecycle(Accounts())?.value?:Accounts()
    val stock=remember(sales){sales?.inventory}?.collectAsStateWithLifecycle(Inventory())?.value?:Inventory()
    val overrides=sales?.productModes?.collectAsStateWithLifecycle(emptyList())?.value.orEmpty()
    var history by rememberSaveable {mutableStateOf("")}
    val current=remember(products,history,selected) { products.firstOrNull {it.id==history && !it.active}?.id
        ?:products.firstOrNull {it.id==selected && it.active}?.id
        ?:products.firstOrNull {it.active}?.id.orEmpty() }
    val records by remember(sales,current){
        sales?.records(current)?:kotlinx.coroutines.flow.flowOf(ProductRecords(current))
    }.collectAsStateWithLifecycle(null)
    var retry by remember {mutableIntStateOf(0)}
    var failed by remember {mutableStateOf(false)}
    val snapshot by produceState<Desk?>(null,retry,current,products,records,rates,people,directory,rules,modes,overrides,stock,plans,goals,accounts) {
        val data=records?.takeIf {it.product==current}?:return@produceState
        val previous=value
        failed=false
        val started=android.os.SystemClock.elapsedRealtime()
        try {
            value=withContext(Dispatchers.Default){Desk(current,products,data.sales,rates,data.bills,people,directory,rules,data.orders,modes,overrides,stock,previous,plans,goals,accounts){id->
            if(latestProducts.any {it.id==id && !it.active})history=id
            else {history="";selected=id;prefs.edit {putString("product",id)}}
        }}
            val elapsed=android.os.SystemClock.elapsedRealtime()-started
            if(elapsed>500) Diagnostics.record(context,"dashboard.slow ms=$elapsed")
        } catch(cancel:CancellationException){throw cancel}
        catch(e:Exception){
            Diagnostics.record(context,"dashboard.load",e)
            failed=true
        }
    }
    if(failed || snapshot==null){
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
            if(failed) Button({retry++}){Text("加载失败，点击重试")} else CircularProgressIndicator()
        }
        return
    }
    val desk=requireNotNull(snapshot)
    LaunchedEffect(desk.current?.id,desk.current?.active) {
        desk.current?.let {if(it.active && (it.id!=selected || history.isNotEmpty()))desk.select(it.id)}
    }
    val orderScope=rememberCoroutineScope()
    val writer:Writer={kind,before,after,rollback->
        orderScope.launch {
            try {exchange?.db?.saveOrder(kind,before,after)}
            catch (e:kotlinx.coroutines.CancellationException){throw e}
            catch (_:Exception){
                rollback()
                android.widget.Toast.makeText(context,"排序未保存，请重试",android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    CompositionLocalProvider(LocalCatalogRepo provides sales, LocalProducts provides products, LocalDesk provides desk, LocalWriter provides writer.takeIf {exchange!=null}) {
    NavHost(navController=nav,startDestination="main",
        enterTransition={slideInHorizontally(tween(165)){it/12}+fadeIn(tween(170))},
        exitTransition={slideOutHorizontally(tween(145)){-it/18}+fadeOut(tween(150))},
        popEnterTransition={slideInHorizontally(tween(145)){-it/18}+fadeIn(tween(150))},
        popExitTransition={slideOutHorizontally(tween(145)){it/12}+fadeOut(tween(145))}
    ) {
        // A departing screen may still receive taps or finish a save during the transition.
        fun screen(route:String,body:@Composable (androidx.navigation.NavBackStackEntry,(String)->Unit,()->Unit)->Unit){
            composable(route){entry->
                body(entry,{next->
                    if(nav.currentBackStackEntry===entry)nav.navigate(next){launchSingleTop=true}
                },{
                    if(nav.currentBackStackEntry===entry && nav.previousBackStackEntry!=null)nav.popBackStack()
                })
            }
        }
        screen("main"){_,go,_->MainPages(sales,{go("settings")},go)}
        screen("source/{kind}/{period}"){entry,_,back->
            SourcePage(entry.arguments?.getString("kind").orEmpty(),entry.arguments?.getString("period").orEmpty().replace("~","/"),back)
        }
        screen("plan"){_,go,back->if(sales!=null)PlanPage(sales,go,back)}
        screen("trends"){_,_,back->Trends(back)}
        screen("statement/{id}"){entry,_,back->if(sales!=null)Statement(entry.arguments?.getString("id").orEmpty(),sales,back)}
        screen("performance/{month}"){entry,go,back->
            val month=requireNotNull(entry.arguments?.getString("month"))
            Volume(Report.Performance,month.replace("~","/"),go,back=back)
        }
        listOf("customer","customers","detail/{id}","edit/{id}").forEach {path->
            screen(path){entry,go,back->
                if(contacts!=null)ContactsScreen(contacts,path,entry.arguments?.getString("id"),go,back)
            }
        }
        listOf("purchase","sales","sales/{id}","payment","payment/{id}","move/{id}","product","products","productEdit/{id}",
            "hospitalBalance/{id}","summary/{id}","account/{id}").forEach {path->
            screen(path){entry,go,back->
                val id=entry.arguments?.getString("id").orEmpty()
                when(val route=path.substringBefore("/")){
                    "purchase"->if(sales!=null)PurchaseForm(sales,go,back)
                    "products"->if(sales!=null)Catalog(sales,go,back)
                    "product","productEdit"->if(sales!=null)Profile(sales,id,back)
                    "hospitalBalance","summary"->Balances(route,id,go,back)
                    "account"->Doctor(id,go,back,contacts)
                    else->if(sales!=null)Booking(route,id,sales,go,back)
                }
            }
        }
        screen("record/{kind}/{id}"){entry,go,back->
            if(sales!=null)RecordPage(sales,entry.arguments?.getString("kind").orEmpty(),entry.arguments?.getString("id").orEmpty(),go,back)
        }
        screen("changes"){_,_,back->if(sales!=null)ChangeList(sales,back)}
        screen("account"){_,go,back->if(sales!=null)CompanyPage(sales,go,back)}
        screen("credit"){_,_,back->if(sales!=null)CreditPage(sales,back)}
        screen("inventory"){_,go,back->StockPage(go,back)}
        screen("count/{id}/{day}"){entry,_,back->if(sales!=null)StockForm(sales,back,entry.arguments?.getString("id"),entry.arguments?.getString("day"))}
        screen("stocktake"){_,_,back->if(sales!=null)StockForm(sales,back)}
        screen("stock/{id}"){entry,go,back->StockHistory(entry.arguments?.getString("id").orEmpty(),go,back)}
        screen("business"){_,_,back->if(sales!=null)BusinessPage(sales,back)}
        screen("terminals"){_,_,back->if(contacts!=null)TerminalManager(contacts,Kind.HOSPITAL,back)}
        screen("pharmacies"){_,_,back->if(contacts!=null)TerminalManager(contacts,Kind.PHARMACY,back)}
        screen("settings"){_,go,back->SettingsPage(state,onSave,back,go)}
        listOf("data","sheet","backup","dav").forEach {path->
            screen(path){_,go,back->if(exchange!=null)DataScreen(path,exchange,go,back)}
        }
        screen("about"){_,go,back->VersionPage(exchange,repository,go,back)}
        listOf("licenses","privacy").forEach {path->
            screen(path){_,_,back->VersionDocument(path,back)}
        }
    }}
}

@Composable
private fun mainTabs(flow:Boolean,fees:Boolean)=remember(flow,fees) { buildList {
    add(MainTab.Board);add(MainTab.Sales)
    if(flow)add(MainTab.Orders)
    if(fees)add(MainTab.Balance)
} }

@Composable
internal fun AppDock(purchases:Boolean,selected:Int,preview:Boolean=false,fees:Boolean=true,onSelect:(Int)->Unit){
    val tabs=mainTabs(purchases,fees)
    val colors=MaterialTheme.colorScheme
    val items = remember(tabs) { tabs.map { tab ->
        MochiTabItem(tab.label) { tint -> Icon(tab.icon, null, Modifier.size(22.dp), tint = tint) }
    } }
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    key(tabs) { MochiTabBar(
        selectedIndex = selected.coerceIn(tabs.indices), onSelect = { if(it in tabs.indices) onSelect(it) }, items = items,
        tagPrefix = if(preview) "preview_tab_" else "tab_",
        modifier = (if (preview) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 14.dp, vertical = 9.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        colors = MochiTabBarDefaults.colors(container = colors.surface, indicator = colors.primaryContainer,
            selectedContent = colors.onPrimaryContainer, content = colors.onSurfaceVariant, shadow = colors.onSurface.copy(alpha=.38f)),
        behavior = MochiTabBarDefaults.behavior(height = 46.dp + 20.dp * scale, itemWidth = 100.dp, gel = .23f, pressScale = 1.035f)
    ) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPages(sales: SalesRepository?, onSettings: () -> Unit, onEntry: (String) -> Unit) {
    val mode=LocalDesk.current.mode
    val readOnly=LocalDesk.current.current?.active==false
    val tracking=LocalDesk.current.tracking
    val d=LocalDesk.current
    val flow=mode.purchases || tracking
    val fees=d.fees.company || d.fees.payout
    val manualCredit=d.fees.company && d.funding?.manual==true
    val entryLabels=remember(mode.purchases,manualCredit,d.fees.payout,tracking) { buildMap {
        put("sales","纯销录入")
        if(mode.purchases)put("purchase","进货录入")
        if(manualCredit)put("credit","结算到账")
        if(d.fees.payout)put("payment","兑现录入")
        if(tracking)put("stocktake","库存盘点")
    } }
    val tabs=mainTabs(flow,fees)
    // Persist the destination, never a numeric page from an older set of tabs.
    var destination by rememberSaveable { mutableStateOf(MainTab.Board) }
    val context=androidx.compose.ui.platform.LocalContext.current
    key(tabs){
    val pager=remember { PagerState(currentPage=tabs.indexOf(destination).coerceAtLeast(0),pageCount={tabs.size}) }
    LaunchedEffect(pager){
        Diagnostics.record(context,"tabs "+tabs.joinToString {it.name}+" restore="+tabs[pager.currentPage].name)
        snapshotFlow { pager.settledPage }.collect { destination=tabs.getOrElse(it){MainTab.Board} }
    }
    val scope = rememberCoroutineScope()
    var showEntries by remember(d.current?.id) { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent,scrolledContainerColor=androidx.compose.ui.graphics.Color.Transparent),title = { Text(tabs[pager.targetPage.coerceAtMost(tabs.lastIndex)].label, fontSize=25.sp,letterSpacing=(-0.6).sp,fontWeight = FontWeight.Bold) }, actions = {
            IconButton(onClick = {destination=tabs.getOrElse(pager.targetPage){MainTab.Board};onSettings()}, modifier = Modifier.testTag("settings")) { Icon(Lucide.Settings, "设置",Modifier.background(MaterialTheme.colorScheme.surface,MochiRoundedRectangle(12.dp)).padding(8.dp),tint=MaterialTheme.colorScheme.primary) }
        }) },
        bottomBar = {
            var motion by remember(pager){mutableStateOf<kotlinx.coroutines.Job?>(null)}
            AppDock(flow,pager.targetPage,fees=fees) {i->
                if(i!=pager.targetPage || pager.isScrollInProgress){
                    motion?.cancel()
                    motion=scope.launch {
                        if(kotlin.math.abs(pager.currentPage-i)>1)pager.scrollToPage(i)
                        else pager.animateScrollToPage(i,animationSpec=com.medtrack.designsystem.MedTrackStyle.spring)
                    }
                }
            }
        },
        floatingActionButton = {
            if(!readOnly)FloatingActionButton(onClick = { showEntries = true }, modifier = Modifier.testTag("add"),
                shape=MochiRoundedRectangle(18.dp),containerColor=lake,contentColor=Color.White) {
                Icon(Lucide.Add, "新增录入")
            }
        },
    ) { padding ->
        HorizontalPager(key={tabs[it].name},verticalAlignment=Alignment.Top, state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            val tab=tabs.getOrElse(index){MainTab.Board}
            key(tab,mode,d.current?.id){
                when(tab) {
                    MainTab.Board -> Dashboard(onEntry){onEntry("performance/"+it)}
                    MainTab.Sales -> Volume(Report.Sales,YearMonth.now().toString(),onEntry,active=pager.currentPage==index)
                    MainTab.Orders -> PurchaseStock(onEntry,pager.currentPage==index)
                    MainTab.Balance -> if(sales!=null)FeesPage(sales,onEntry) else EmptyProducts(onEntry)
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
                    IconButton({showEntries=false}){Icon(Lucide.Close,"关闭")}
                }
                LocalDesk.current.current?.let {Caption(it.full)}
                entryLabels.forEach { (route,label) ->
                    val colors=MaterialTheme.colorScheme
                    val dark=colors.background.luminance()<.45f
                    val (icon,ink)=when(route){
                        "sales"->Lucide.BarChart to colors.primary
                        "purchase"->Lucide.MoveToInbox to if(dark)Color(0xff6cd9c0) else Color(0xff00766b)
                        "stocktake"->Lucide.FactCheck to if(dark)Color(0xffcabaff) else Color(0xff6951bc)
                        "payment"->Lucide.AccountBalanceWallet to if(dark)Color(0xffffa6ad) else Color(0xffb8314c)
                        else->Lucide.Payments to if(dark)Color(0xffffc072) else Color(0xffad5800)
                    }
                    Card({showEntries=false;onEntry(route)},Modifier.fillMaxWidth().testTag("entry_"+route),shape=MochiRoundedRectangle(18.dp),colors=CardDefaults.cardColors(containerColor=ink.copy(.07f))) {
                        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Box(Modifier.size(46.dp).background(ink.copy(.12f),MochiRoundedRectangle(14.dp)),contentAlignment=Alignment.Center){
                                Icon(icon,null,Modifier.size(26.dp),tint=ink)
                            }
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                Text(label,fontWeight=FontWeight.SemiBold,fontSize=16.sp,color=colors.onSurface)
                            }
                            Icon(Lucide.KeyboardArrowRight,null,tint=ink)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
internal fun SettingLink(title:String,icon:ImageVector,detail:String="",external:Boolean=false,open:()->Unit){
    MochiListRow(title = title, subtitle = detail.ifBlank { null }, onClick = open,
        leading = { BadgeIcon(icon) }, trailing = {
            Icon(if (external) Lucide.OpenInNew else Lucide.KeyboardArrowRight, null,
                Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        })
}

@Composable
private fun SettingsPage(state: MainState, onSave: (AppPreferences) -> Unit, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    Page("设置",onBack) {
        item {Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){BadgeIcon(Lucide.Dashboard);Text("Medtrack",fontWeight=FontWeight.Bold,fontSize=22.sp)}}
        item {
            SectionLabel("外观")
            Spacer(Modifier.height(6.dp))
            Segments(listOf("跟随系统","浅色","深色"),state.preferences.theme.ordinal,state.loaded && !state.saving) {
                onSave(state.preferences.copy(theme=ThemeMode.entries[it]))
            }
            state.error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        }
        item {SectionLabel("基础资料")}
        item { MenuGroup {
            SettingLink("产品管理",Lucide.Inventory2){onNavigate("products")}
            SettingLink("业绩管理",Lucide.Flag){onNavigate("plan")}
            SettingLink("终端管理",HospitalMark){onNavigate("terminals")}
            SettingLink("客户管理",DoctorMark){onNavigate("customers")}
        }}
        item {SectionLabel("业务与数据")}
        item {MenuGroup {
            SettingLink("业务管理",Lucide.Tune){onNavigate("business")}
            SettingLink("数据管理",Lucide.Storage){onNavigate("data")}
        }}
        item { MenuGroup { SettingLink("版本与关于",Lucide.Info){onNavigate("about")} } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Page(title: String, onBack: () -> Unit, order:DragOrder<*>?=null,actions:@Composable androidx.compose.foundation.layout.RowScope.()->Unit={},content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    PageWithFooter(title,onBack,{},order,actions,content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageWithFooter(title:String,onBack:()->Unit,footer:@Composable ()->Unit,order:DragOrder<*>?=null,actions:@Composable androidx.compose.foundation.layout.RowScope.()->Unit={},content:androidx.compose.foundation.lazy.LazyListScope.()->Unit){
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    Scaffold(modifier=Modifier.imePadding().pointerInput(focus){detectTapGestures {focus.clearFocus()}},containerColor = MaterialTheme.colorScheme.background,bottomBar=footer, topBar = {
        CenterAlignedTopAppBar(actions=actions,colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent,scrolledContainerColor=androidx.compose.ui.graphics.Color.Transparent),title = { Text(title,fontSize=18.sp,fontWeight=FontWeight.SemiBold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Lucide.KeyboardArrowLeft, "返回",Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary) } })
    }) { padding ->
        LazyColumn(state=order?.scroll?:androidx.compose.foundation.lazy.rememberLazyListState(),modifier = Modifier.padding(padding).fillMaxSize().then(order?.run {Modifier.gesture()}?:Modifier), contentPadding = PaddingValues(16.dp,6.dp,16.dp,28.dp), verticalArrangement = sectionSpacing, content = content)
    }
}


@Composable
internal fun SectionLabel(title:String){
    Text(title,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium,
        color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=4.dp,top=3.dp))
}

@Composable
internal fun MenuGroup(content:@Composable ()->Unit){
    MochiListSection(colors=MochiListDefaults.colors(container=MaterialTheme.colorScheme.surface), animateHeight=false, content=content)
}

@Composable
internal fun MenuRow(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors=MaterialTheme.colorScheme
    Surface(onClick=onClick,modifier=modifier,shape=paperShape,color=colors.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(icon,null,Modifier.size(21.dp),tint=colors.primary)
            Text(title,Modifier.weight(1f),fontSize=15.sp)
            Icon(Lucide.KeyboardArrowRight,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun InfoCard(title: String, description: String) {
    Paper {
        Text(title,style=MaterialTheme.typography.titleMedium)
        Text(description,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
