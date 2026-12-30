package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.medtrack.data.*
import kotlinx.coroutines.*

@Composable
internal fun BatchContacts(contacts:ContactRepository,raw:String,update:(String)->Unit,single:()->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var preview by remember {mutableStateOf<ContactBatch?>(null)}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var generation by remember {mutableIntStateOf(0)}
    fun run() {
        if(busy)return
        val approved=preview
        val input=raw
        busy=true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val result=contacts.batch(input,approved)
                if(approved==null){
                    preview=result
                    message="可新增 "+result.rows.size+" 人，跳过 "+result.skipped.size+" 行"
                } else {
                    update("")
                    generation++
                    preview=null
                    message="已新增 "+result.rows.size+" 位客户"
                }
            } catch(e:CancellationException){throw e}
            catch(e:Exception){preview=null;message=(if(e is IllegalArgumentException)e.message else "请核对资料或存储空间").orEmpty()+"，本批未写入"}
            finally {busy=false}
        }
    }
    BackHandler {if(!busy)back()}
    Page("新增客户",{if(!busy)back()}) {
        item {Segments(listOf("单个新增","批量新增"),1){if(it==0 && !busy)single()}}
        item {Paper {
            Text("粘贴名单",style=MaterialTheme.typography.titleMedium)
            Text("每行一位客户，姓名和医院必填",fontSize=14.sp,lineHeight=21.sp,fontWeight=FontWeight.Medium)
            Caption("字段间用逗号、空格或制表符分隔。")
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary.copy(.06f),MaterialTheme.shapes.medium).padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text("填写示例",color=MaterialTheme.colorScheme.primary,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                Text("林一，明湖医院，内科，主任",fontSize=14.sp,lineHeight=21.sp)
                Text("王二，南山医院",fontSize=14.sp,lineHeight=21.sp)
            }
            key(generation){
                OutlinedTextField(raw,{update(it);preview=null;message=""},Modifier.fillMaxWidth(),enabled=!busy,minLines=4,maxLines=8,
                    label={Text("客户名单")},placeholder={Text("姓名、医院、科室、职称、手机号、备注",fontSize=13.sp)})
            }
        }}
        item {Column(verticalArrangement=sectionSpacing){
            if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.titleMedium)
            val n=preview?.rows?.size?:0
            if((preview?.sameNames?:0)>0)Caption("有 ${preview?.sameNames} 位同名客户的医院或科室不同，请核对后确认。")
            Button({run()},Modifier.fillMaxWidth(),shape=paperShape,enabled=!busy && raw.isNotBlank() && (preview==null || n>0)){
                Text(if(busy)"处理中…" else if(preview==null)"检查并预览" else if(n==0)"请修改名单" else "确认新增 $n 人")
            }
        }}
        preview?.let {result->
            items(result.skipped){Text(it,color=MaterialTheme.colorScheme.error)}
            items(result.rows){Text(it.take(4).filter(String::isNotBlank).joinToString(" · "))}
        }
    }
}
