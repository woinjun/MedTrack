package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import kotlinx.coroutines.*

@Composable
internal fun BatchContacts(contacts:ContactRepository,raw:String,update:(String)->Unit,single:(List<String>)->Unit,back:()->Unit) {
    val scope=rememberCoroutineScope()
    var preview by remember {mutableStateOf<ContactBatch?>(null)}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var generation by remember {mutableIntStateOf(0)}
    var editIndex by remember {mutableIntStateOf(-1)}
    fun run(corrected:String?=null) {
        if(busy)return
        val approved=if(corrected==null)preview else null
        val input=corrected?:raw
        if(corrected!=null){generation++;update(corrected)}
        busy=true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val result=contacts.batch(input,approved)
                if(approved==null){
                    if(result.drafts.size==1 && result.rows.size==1){single(result.drafts.single().values);return@launch}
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
    val result=preview
    if(result!=null && editIndex in result.drafts.indices){
        val fields=remember(result,editIndex){result.drafts[editIndex].values.toMutableStateList()}
        BackHandler {editIndex=-1}
        Page("修改识别结果",{editIndex=-1}){
            itemsIndexed(contactColumns){i,label->Input(label,fields[i]){fields[i]=it}}
            item {Button({
                val corrected=result.corrected(editIndex,fields)
                editIndex=-1
                run(corrected)
            },Modifier.fillMaxWidth(),shape=paperShape,enabled=fields[0].isNotBlank() && fields[1].isNotBlank()){Text("确定并重新校验")}}
        }
        return
    }
    BackHandler {if(!busy)back()}
    Page("新增客户",{if(!busy)back()}) {

        item {Paper {
            Text("粘贴名单",style=MaterialTheme.typography.titleMedium)
            key(generation){
                OutlinedTextField(raw,{update(it);preview=null;message=""},Modifier.fillMaxWidth(),enabled=!busy,minLines=4,maxLines=8,
                    label={Text("客户名单")},placeholder={Text("每行一人，可粘贴乱序名单或带表头的表格",fontSize=13.sp)})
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
            itemsIndexed(result.drafts){index,draft->
                Paper {
                    Strip(draft.values[0].ifBlank {"姓名待补充"}){
                        TextButton({editIndex=index},enabled=!busy){Text("修改")}
                    }
                    Text(draft.values.drop(1).take(3).filter {it.isNotBlank()}.joinToString(" · ").ifBlank {"医院待补充"})
                    draft.values[4].takeIf {it.isNotBlank()}?.let {Caption("手机号  "+it)}
                    draft.values[5].takeIf {it.isNotBlank()}?.let {Caption("备注  "+it)}
                    draft.error?.let {Text("跳过 · "+it,color=MaterialTheme.colorScheme.error)}
                }
            }
        }
    }
}
