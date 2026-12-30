package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.medtrack.data.*
import com.medtrack.database.*
import java.time.*
import kotlinx.coroutines.*

@Composable
internal fun BatchContacts(exchange:Exchange,contacts:ContactRepository,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var raw by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf<List<List<String>>>(emptyList())}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val people by contacts.people.collectAsState(emptyList())
    val header=columns.getValue("客户")
    fun run(commit:Boolean) {
        if(busy)return
        busy=true
        scope.launch {
            try {
                val names=people.map {it.name}.toMutableSet()
                val phones=people.map {it.phone}.filter {it.isNotBlank()}.toMutableSet()
                val list=raw.lines().filter {it.isNotBlank()}.map {it.split('，',',','\t').map(String::trim)}
                require(list.size in 1..5000){"请输入 1 至 5000 行"}
                val valid=if(commit)preview else list.filter {row->
                    val phone=row.getOrNull(4).orEmpty()
                    require(row.size in 2..6 && row[0]!="" && row[1]!=""){"请核对姓名、医院和列数"}
                    if(row[0] in names || phone!="" && phone in phones) false
                    else {names.add(row[0]);phones.add(phone);true}
                }
                if(valid.isNotEmpty())exchange.importRows("客户",listOf(header)+valid,header.associateWith {it},commit)
                if(commit){raw="";preview=emptyList();message="已新增 "+valid.size+" 位客户"}
                else {preview=valid;message="可新增 "+valid.size+" 人，跳过同名或重复手机号 "+(list.size-valid.size)+" 人"}
            } catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message?:"请检查名单"}
            finally {busy=false}
        }
    }
    Page("批量新增客户",back) {
        item {InfoCard("粘贴名单","一行一人，姓名和医院必填。用逗号或制表符分隔各列。")}
        item {OutlinedTextField(raw,{raw=it;preview=emptyList();message=""},Modifier.fillMaxWidth(),enabled=!busy,minLines=4,maxLines=8,label={Text(header.joinToString("、"))})}
        item {Text(message);Button({run(preview.isNotEmpty())},Modifier.fillMaxWidth(),shape=paperShape,enabled=!busy && raw.isNotBlank()){
            Text(if(preview.isEmpty())"检查并预览" else "确认新增 "+preview.size+" 人")
        }}
        items(preview){Text(it.take(4).joinToString(" · "))}
    }
}
