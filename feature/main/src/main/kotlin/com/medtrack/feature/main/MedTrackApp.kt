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
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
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
    Orders("流向",Icons.Outlined.Inventory2),
    Balance("费用",Icons.Outlined.AccountBalanceWallet)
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
    val current=products.firstOrNull {it.id==history && !it.active}?.id
        ?:products.firstOrNull {it.id==selected && it.active}?.id
        ?:products.firstOrNull {it.active}?.id.orEmpty()
    val records by remember(sales,current){
        sales?.records(current)?:kotlinx.coroutines.flow.flowOf(ProductRecords(current))
    }.collectAsStateWithLifecycle(null)
    val snapshot by produceState<Desk?>(null,current,products,records,rates,people,directory,rules,modes,overrides,stock,plans,goals,accounts) {
        val data=records?.takeIf {it.product==current}?:return@produceState
        val previous=value
        value=withContext(Dispatchers.Default){Desk(current,products,data.sales,rates,data.bills,people,directory,rules,data.orders,modes,overrides,stock,previous,plans,goals,accounts){id->
            if(latestProducts.any {it.id==id && !it.active})history=id
            else {history="";selected=id;prefs.edit {putString("product",id)}}
        }}
    }
    val desk=snapshot?:return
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
    CompositionLocalProvider(LocalProducts provides products, LocalDesk provides desk, LocalWriter provides writer.takeIf {exchange!=null}) {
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

private fun mainTabs(flow:Boolean,fees:Boolean)=buildList {
    add(MainTab.Board);add(MainTab.Sales)
    if(flow)add(MainTab.Orders)
    if(fees)add(MainTab.Balance)
}

@Composable
internal fun AppDock(purchases:Boolean,selected:Int,preview:Boolean=false,fees:Boolean=true,onSelect:(Int)->Unit){
    val tabs=mainTabs(purchases,fees)
    val colors=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface).then(if(preview)Modifier else Modifier.navigationBarsPadding())
        .selectableGroup().padding(horizontal=12.dp,vertical=3.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        tabs.forEachIndexed { i,tab ->
            val active=selected==i
            val ink=if(active)colors.primary else colors.onSurfaceVariant
            Column(Modifier.weight(1f).testTag((if(preview)"preview_tab_" else "tab_")+i).clip(RoundedCornerShape(12.dp))
                .selectable(selected=active,role=Role.Tab,onClick={onSelect(i)})
                .padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp,30.dp).background(if(active)colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){
                    Icon(tab.icon,null,Modifier.size(23.dp),tint=ink)
                }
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
    val tracking=LocalDesk.current.tracking
    val d=LocalDesk.current
    val flow=mode.purchases || tracking
    val fees=d.fees.company || d.fees.payout
    val entryLabels=buildMap {
        put("sales","纯销录入")
        if(mode.purchases)put("purchase","进货录入")
        if(d.fees.company && d.funding?.manual==true)put("credit","结算到账")
        if(d.fees.payout)put("payment","兑现录入")
        if(tracking)put("stocktake","库存盘点")
    }
    val tabs=mainTabs(flow,fees)
    val pager = key(tabs){rememberPagerState(pageCount = { tabs.size })}
    val scope = rememberCoroutineScope()
    var showEntries by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent,scrolledContainerColor=androidx.compose.ui.graphics.Color.Transparent),title = { Text(tabs[pager.targetPage.coerceAtMost(tabs.lastIndex)].label, fontSize=27.sp,letterSpacing=(-0.6).sp,fontWeight = FontWeight.Bold) }, actions = {
            IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) { Icon(Icons.Outlined.Settings, "设置",Modifier.background(MaterialTheme.colorScheme.surface,RoundedCornerShape(12.dp)).padding(8.dp),tint=MaterialTheme.colorScheme.primary) }
        }) },
        bottomBar = {
            var motion by remember(pager){mutableStateOf<kotlinx.coroutines.Job?>(null)}
            AppDock(flow,pager.targetPage,fees=fees) {i->
                if(i!=pager.targetPage || pager.isScrollInProgress){
                    motion?.cancel()
                    motion=scope.launch {
                        if(kotlin.math.abs(pager.currentPage-i)>1)pager.scrollToPage(i)
                        else pager.animateScrollToPage(i,animationSpec=tween(180))
                    }
                }
            }
        },
        floatingActionButton = {
            if(!readOnly)FloatingActionButton(onClick = { showEntries = true }, modifier = Modifier.testTag("add"),
                shape=RoundedCornerShape(18.dp),containerColor=lake,contentColor=Color.White) {
                Icon(Icons.Outlined.Add, "新增录入")
            }
        },
    ) { padding ->
        HorizontalPager(verticalAlignment=Alignment.Top, state = pager, modifier = Modifier.padding(padding).fillMaxSize().testTag("main_pager")) { index ->
            val tab=tabs.getOrNull(index)?:return@HorizontalPager
            key(tab,mode,d.current?.id){
                when(tab) {
                    MainTab.Board -> Dashboard(onEntry){onEntry("performance/"+it)}
                    MainTab.Sales -> Volume(Report.Sales,YearMonth.now().toString(),onEntry,active=pager.currentPage==index)
                    MainTab.Orders -> PurchaseStock(onEntry,pager.currentPage==index)
                    MainTab.Balance -> if(sales!=null)FeesPage(sales,onEntry)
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
                    val dark=colors.background.luminance()<.45f
                    val (icon,ink)=when(route){
                        "sales"->Icons.Outlined.BarChart to colors.primary
                        "purchase"->Icons.Outlined.MoveToInbox to if(dark)Color(0xff6cd9c0) else Color(0xff00766b)
                        "stocktake"->Icons.AutoMirrored.Outlined.FactCheck to if(dark)Color(0xffcabaff) else Color(0xff6951bc)
                        "payment"->Icons.Outlined.NorthEast to if(dark)Color(0xffffa6ad) else Color(0xffb8314c)
                        else->Icons.Outlined.SouthWest to if(dark)Color(0xffffc072) else Color(0xffad5800)
                    }
                    Card({showEntries=false;onEntry(route)},Modifier.fillMaxWidth().testTag("entry_"+route),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=ink.copy(.07f))) {
                        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                            Box(Modifier.size(46.dp).background(ink.copy(.12f),RoundedCornerShape(14.dp)),contentAlignment=Alignment.Center){
                                if(route=="credit" || route=="payment"){
                                    Icon(Icons.Outlined.AccountBalanceWallet,null,Modifier.size(25.dp),tint=ink)
                                    Icon(icon,null,Modifier.align(Alignment.BottomEnd).padding(2.dp).background(colors.surface,RoundedCornerShape(6.dp)).size(16.dp),tint=ink)
                                }else Icon(icon,null,Modifier.size(26.dp),tint=ink)
                            }
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){
                                Text(label,fontWeight=FontWeight.SemiBold,fontSize=16.sp,color=colors.onSurface)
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
internal fun SettingLink(title:String,icon:ImageVector,detail:String="",external:Boolean=false,open:()->Unit){
    Row(Modifier.fillMaxWidth().clip(paperShape).background(MaterialTheme.colorScheme.surface)
        .clickable(onClick=open).padding(horizontal=14.dp,vertical=11.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        BadgeIcon(icon,solid=true)
        Column(Modifier.weight(1f)){
            Text(title,style=MaterialTheme.typography.labelLarge)
            if(detail.isNotEmpty())Caption(detail)
        }
        Icon(if(external)Icons.AutoMirrored.Outlined.OpenInNew else Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,
            Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsPage(state: MainState, onSave: (AppPreferences) -> Unit, onBack: () -> Unit, onNavigate: (String) -> Unit) {
    Page("设置",onBack) {
        item {Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){BadgeIcon(Icons.Outlined.Dashboard);Text("Medtrack",fontWeight=FontWeight.Bold,fontSize=22.sp)}}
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
            SettingLink("产品管理",Icons.Outlined.Inventory2){onNavigate("products")}
            MenuDivider()
            SettingLink("业绩管理",Icons.Outlined.Flag){onNavigate("plan")}
            MenuDivider()
            SettingLink("终端管理",HospitalMark){onNavigate("terminals")}
            MenuDivider()
            SettingLink("客户管理",DoctorMark){onNavigate("customers")}
        }}
        item {SectionLabel("业务与数据")}
        item {MenuGroup {
            SettingLink("业务管理",Icons.Outlined.Tune){onNavigate("business")}
            MenuDivider()
            SettingLink("数据管理",Icons.Outlined.Storage){onNavigate("data")}
        }}
        item { SettingLink("版本与关于",Icons.Outlined.Info){onNavigate("about")} }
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
    Scaffold(modifier=Modifier.pointerInput(focus){detectTapGestures {focus.clearFocus()}},containerColor = MaterialTheme.colorScheme.background,bottomBar=footer, topBar = {
        CenterAlignedTopAppBar(actions=actions,colors=TopAppBarDefaults.topAppBarColors(containerColor=androidx.compose.ui.graphics.Color.Transparent,scrolledContainerColor=androidx.compose.ui.graphics.Color.Transparent),title = { Text(title,fontSize=18.sp,fontWeight=FontWeight.SemiBold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "返回",Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary) } })
    }) { padding ->
        LazyColumn(state=order?.scroll?:androidx.compose.foundation.lazy.rememberLazyListState(),modifier = Modifier.padding(padding).fillMaxSize().then(order?.run {Modifier.gesture()}?:Modifier), contentPadding = PaddingValues(16.dp,6.dp,16.dp,28.dp), verticalArrangement = sectionSpacing, content = content)
    }
}

@Composable
internal fun MenuDivider()=HorizontalDivider(Modifier.padding(start=58.dp),thickness=0.5.dp)

@Composable
internal fun SectionLabel(title:String){
    Text(title,style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Medium,
        color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=4.dp,top=3.dp))
}

@Composable
internal fun MenuGroup(content:@Composable ()->Unit){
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
    Paper {
        Text(title,style=MaterialTheme.typography.titleMedium)
        Text(description,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
