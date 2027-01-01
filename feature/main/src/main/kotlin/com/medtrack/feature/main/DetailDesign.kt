package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight

@Composable
internal fun BadgeIcon(icon:ImageVector,large:Boolean=false,solid:Boolean=false){
    val tint=when {
        solid && icon===DoctorMark->Color(0xFF5353BA)
        solid && icon===HospitalMark->Color(0xFF2366BF)
        else->when(icon){
        HospitalMark,PharmacyMark,DoctorMark,DepartmentMark -> markTint(icon)
        Icons.Outlined.Inventory2,Icons.Outlined.Vaccines,Icons.Outlined.Medication -> Color(0xFF6559D8)
        Icons.Outlined.Storage -> Color(0xFF148779)
        Icons.Outlined.Tune,Icons.Outlined.Event -> Color(0xFFD56A08)
        Icons.Outlined.Info -> Color(0xFF687284)
        else -> lake
        }
    }
    val medical=!solid && (icon===HospitalMark || icon===PharmacyMark || icon===DoctorMark || icon===DepartmentMark)
    Box(Modifier.size(if(large)42.dp else 34.dp).background(if(medical)tint.copy(.12f) else tint,RoundedCornerShape(if(large)14.dp else 10.dp)),contentAlignment=Alignment.Center){
        Icon(icon,null,Modifier.size(if(large)27.dp else 22.dp),tint=if(medical)tint else Color.White)
    }
}

@Composable
internal fun Selector(label:String,value:String,icon:ImageVector,action:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(horizontal=14.dp,vertical=13.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(icon,null,Modifier.size(22.dp),tint=markTint(icon))
        val stacked=value.length>9 && label !in listOf("销售日期","进货日期","生效月份")
        if(stacked){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Caption(label)
                Text(value,style=MaterialTheme.typography.labelLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
            }
        }else{
            Text(label,fontSize=15.sp)
            Text(value.ifBlank {"请选择"},Modifier.weight(1f),fontSize=14.sp,maxLines=2,overflow=TextOverflow.Ellipsis,
                textAlign=androidx.compose.ui.text.style.TextAlign.End,color=if(value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RowScope.DirectoryFilter(all:String,options:List<Pair<String,String>>,id:String,choose:(String)->Unit){
    var open by remember {mutableStateOf(false)}
    val colors=MaterialTheme.colorScheme
    Box(Modifier.weight(1f)){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface)
            .clickable {open=true}.heightIn(min=48.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
            Text(options.find {it.first==id}?.second?:all,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=14.sp)
            Icon(Icons.Outlined.KeyboardArrowDown,null,tint=colors.primary)
        }
        DropdownMenu(open,{open=false}){
            (listOf("" to all)+options).forEach {(key,label)->
                DropdownMenuItem({Text(label)},{choose(key);open=false})
            }
        }
    }
}

@Composable
internal fun CustomerDirectory(people:List<Customer>,directory:List<DirectoryItem>,pick:Boolean,back:()->Unit,add:(()->Unit)?=null,recommend:Boolean=true,select:(String)->Unit){
    var query by rememberSaveable {mutableStateOf("")}
    var archived by rememberSaveable {mutableStateOf(false)}
    var hospital by rememberSaveable {mutableStateOf("")}
    var department by rememberSaveable {mutableStateOf("")}
    val labels=remember(directory){directory.associate {it.id to it.name}}
    val pool=remember(people,archived){people.filter {it.archived==archived}}
    val hospitals=remember(pool,directory){val used=pool.mapNotNull {it.hospital}.toSet();directory.filter {it.id in used}.sortedByDescending {it.active}.map {it.id to it.name}}
    val scope=remember(pool,hospital){pool.filter {hospital=="" || it.hospital==hospital}}
    val departments=remember(scope,labels){scope.mapNotNull {labels[it.department]}.distinct().sorted().map {it to it}}
    val matches=remember(scope,labels,department,query){scope.filter {p->(department=="" || labels[p.department]==department) &&
        listOfNotNull(p.name,p.phone,labels[p.hospital],labels[p.department],labels[p.title]).any {it.matchesSearch(query)}
    }}
    val desk=LocalDesk.current
    val frequent=remember(pick,recommend,desk.rows,desk.bills,matches,query){
        if(!pick || !recommend || query.isNotBlank())emptyList() else {
            val count=mutableMapOf<String,Int>()
            val recent=mutableMapOf<String,Long>()
            fun visit(id:String,created:Long){
                count[id]=(count[id]?:0)+1
                recent[id]=maxOf(recent[id]?:0L,created)
            }
            desk.rows.distinctBy {it.batch to it.customer}.forEach {visit(it.customer,it.created)}
            desk.bills.forEach {b->visit(b.customer,b.created);b.recipient?.let {visit(it,b.created)}}
            matches.filter {it.id in count}.sortedWith(compareByDescending<Customer>{count[it.id]}.thenByDescending {recent[it.id]}).take(3)
        }
    }
    val other=remember(matches,frequent){if(frequent.isEmpty())matches else matches.filterNot {it in frequent}}
    val order=orderFor(if(frequent.isEmpty())matches else frequent+other,com.medtrack.data.OrderList.CUSTOMERS,!pick && !archived && query.isBlank(),{it.id},{it.hospital.orEmpty()})
    Page(if(pick)"选择客户" else "客户管理",back,order){
        item {
            ManagementSearch(if(pick)"搜索姓名、医院、科室或手机" else "搜索客户",query,"customerSearch"){query=it}
        }
        item {Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            DirectoryFilter("全部医院",hospitals,hospital){hospital=it;department=""}
            DirectoryFilter("全部科室",departments,department){department=it}
        }}
        if(!pick && (archived || people.any {it.archived}))item {Segments(listOf("在册","已删除"),if(archived)1 else 0){archived=it==1;hospital="";department=""}}
        if(add!=null)item {Strip("共 "+matches.size+" 位客户"){Button(add){Icon(Icons.Outlined.Add,null);Text("新增客户")}}}
        else item {Caption("共 "+matches.size+" 位客户")}
        if(matches.isEmpty())item {Text("没有符合条件的客户")}
        if(frequent.isNotEmpty())item {SectionLabel("常用客户")}
        items(order.rows,key={it.id}){p->
            if(frequent.isNotEmpty() && p==other.firstOrNull()) {
                SectionLabel("其他客户")
                Spacer(Modifier.height(8.dp))
            }
            order.Cell(this,p.id){Card({select(p.id)},Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface)){
                Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    BadgeIcon(DoctorMark,large=true)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(p.name,fontSize=18.sp,fontWeight=FontWeight.Bold)
                        val location=listOfNotNull(labels[p.hospital],labels[p.department]).joinToString(" · ")
                        if(location.isNotBlank())Text(location,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        if(!pick){
                            labels[p.title]?.takeIf {it.isNotBlank()}?.let {Text(it,fontSize=13.sp,color=MaterialTheme.colorScheme.primary)}
                            if(p.note.isNotBlank())Text(p.note,fontSize=13.sp,maxLines=1,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }}
        }
    }
}

@Composable
internal fun ManagementSearch(hint:String,query:String,tag:String=hint,change:(String)->Unit){
            OutlinedTextField(query,change,singleLine=true,modifier=Modifier.fillMaxWidth().testTag(tag),
                leadingIcon={Icon(Icons.Outlined.Search,null)},placeholder={Text(hint,fontSize=14.sp)},
                trailingIcon={if(query!="")IconButton({change("")}){Icon(Icons.Outlined.Close,"清空搜索")}},
                shape=paperShape,colors=OutlinedTextFieldDefaults.colors(
                    focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor=Color.Transparent))
}
