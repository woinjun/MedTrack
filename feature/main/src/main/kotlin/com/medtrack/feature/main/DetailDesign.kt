package com.medtrack.feature.main

import androidx.activity.compose.BackHandler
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
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.*
import kotlinx.coroutines.*

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role

@Composable
internal fun RowScope.ActionTile(title:String,icon:ImageVector,selected:Boolean,action:()->Unit){
    val colors=MaterialTheme.colorScheme
    val ink=if(selected)colors.primary else colors.onSurfaceVariant
    Column(Modifier.weight(1f).clip(paperShape).background(if(selected)colors.primaryContainer else colors.surface)
        .border(1.5.dp,if(selected)colors.primary else Color.Transparent,paperShape)
        .selectable(selected=selected,role=Role.RadioButton,onClick=action).padding(vertical=15.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
        Icon(icon,null,Modifier.size(34.dp),tint=ink)
        Text(title,fontSize=16.sp,fontWeight=FontWeight.Bold,color=ink)
    }
}

@Composable
internal fun BadgeIcon(icon:ImageVector){
    val colors=MaterialTheme.colorScheme
    Box(Modifier.size(40.dp).background(colors.primaryContainer,RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
        Icon(icon,null,Modifier.size(22.dp),tint=colors.primary)
    }
}

@Composable
internal fun DebtRow(title:String,subtitle:String,value:Long,max:Long,isHospital:Boolean,action:()->Unit){
    Card(action,Modifier.fillMaxWidth(),shape=paperShape){
        Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=if(isHospital)9.dp else 14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            BadgeIcon(if(isHospital)Icons.Outlined.LocalHospital else Icons.Outlined.Person)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(title,Modifier.weight(1f),fontWeight=FontWeight.Bold,lineHeight=21.sp)
                    Text(displayMoney(value),color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold,fontSize=17.sp)
                }
                Caption(subtitle)
                if(value>0)Rail(value.toFloat()/max.coerceAtLeast(1).toFloat())
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun HospitalBalance(finance:FinanceRepository,contacts:ContactRepository,id:String,go:(String)->Unit,back:()->Unit){
    val book by finance.ledger.collectAsState(Ledger())
    val people by contacts.people.collectAsState(emptyList())
    val directory by contacts.directory.collectAsState(emptyList())
    val names=remember(people){people.associate {it.id to it.name}}
    val doctors=remember(book,id){book.byHospitalDoctors(id)}
    val max=doctors.firstOrNull()?.value?.pending?:1L
    Page(directory.find {it.id==id}?.name?:"历史医院",back){
        item {
            Hero {
                Text("未结算")
                Text(displayMoney(doctors.sumOf {it.value.pending}),fontWeight=FontWeight.Bold,fontSize=34.sp,lineHeight=44.sp)
                Text("共 "+doctors.size+" 位医生",color=hint)
            }
        }
        item {Text("医生未结算",fontWeight=FontWeight.Bold)}
        items(doctors,key={it.key}){(customer,balance)->
            DebtRow(names[customer]?:"已归档","应结 "+money(balance.due)+"　已结 "+money(balance.settled),
                balance.pending,max,false){go("account/"+customer)}
        }
    }
}

@Composable
internal fun Selector(label:String,value:String,icon:ImageVector,action:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(horizontal=14.dp,vertical=13.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(icon,null,Modifier.size(21.dp),tint=MaterialTheme.colorScheme.primary)
        Text(label,fontSize=15.sp)
        Text(value.ifBlank {"请选择"},Modifier.weight(1f),fontSize=14.sp,
            textAlign=androidx.compose.ui.text.style.TextAlign.End,color=if(value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PickOption(title:String,selected:String,icon:ImageVector,options:List<Pair<String,String>>,choose:(String)->Unit){
    var open by remember {mutableStateOf(false)}
    Box {
        Selector(title,selected,icon){open=true}
        DropdownMenu(open,{open=false}){
            options.forEach {(key,label)->DropdownMenuItem({Text(label)},{open=false;choose(key)})}
            if(options.isEmpty()) DropdownMenuItem({Text("暂无选项")},{open=false})
        }
    }
}

@Composable
private fun RowScope.DirectoryFilter(all:String,options:List<Pair<String,String>>,id:String,choose:(String)->Unit){
    var open by remember {mutableStateOf(false)}
    val colors=MaterialTheme.colorScheme
    Box(Modifier.weight(1f)){
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface)
            .clickable {open=true}.heightIn(min=48.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
            Text(options.find {it.first==id}?.second?:all,Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp)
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
internal fun CustomerDirectory(people:List<Customer>,directory:List<DirectoryItem>,pick:Boolean,back:()->Unit,select:(String)->Unit){
    var query by rememberSaveable {mutableStateOf("")}
    var archived by rememberSaveable {mutableStateOf(false)}
    var hospital by rememberSaveable {mutableStateOf("")}
    var department by rememberSaveable {mutableStateOf("")}
    val labels=remember(directory){directory.associate {it.id to it.name}}
    val pool=remember(people,archived){people.filter {it.archived==archived}}
    val hospitals=pool.mapNotNull {it.hospital}.distinct().map {it to labels[it].orEmpty()}.sortedBy {it.second}
    val scope=pool.filter {hospital=="" || it.hospital==hospital}
    val departments=scope.mapNotNull {labels[it.department]}.distinct().sorted().map {it to it}
    val matches=scope.filter {p->(department=="" || labels[p.department]==department) &&
        listOfNotNull(p.name,p.phone,labels[p.hospital],labels[p.department],labels[p.title]).any {it.contains(query.trim(),true)}
    }.sortedBy {it.name}
    Page(if(pick)"选择客户" else "客户档案",back){
        item {
            OutlinedTextField(query,{query=it},singleLine=true,modifier=Modifier.fillMaxWidth().testTag("customerSearch"),
                leadingIcon={Icon(Icons.Outlined.Search,null)},placeholder={Text("搜索姓名、医院、科室或手机",fontSize=14.sp)},
                trailingIcon={if(query!="")IconButton({query=""}){Icon(Icons.Outlined.Close,"清空搜索")}},
                shape=paperShape,colors=OutlinedTextFieldDefaults.colors(
                    focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor=Color.Transparent))
        }
        item {Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            DirectoryFilter("全部医院",hospitals,hospital){hospital=it;department=""}
            DirectoryFilter("全部科室",departments,department){department=it}
        }}
        if(!pick)item {Segments(listOf("在册","已归档"),if(archived)1 else 0){archived=it==1;hospital="";department=""}}
        item {Caption("共 "+matches.size+" 位客户")}
        if(matches.isEmpty())item {Text("没有符合条件的客户")}
        items(matches,key={it.id}){p->
            Card({select(p.id)},Modifier.fillMaxWidth()){
                Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer,CircleShape),contentAlignment=Alignment.Center){
                        Text(p.name.take(1),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.primary)
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text(p.name,fontWeight=FontWeight.Bold)
                        Caption(listOfNotNull(labels[p.hospital],labels[p.department],labels[p.title]).joinToString(" · "))
                        if(p.phone.isNotBlank())Caption(if(p.phone.length>=7)p.phone.take(3)+" **** "+p.phone.takeLast(4) else "••••")
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
