package com.medtrack.feature.main
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.medtrack.data.*
import com.medtrack.database.newId
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun CloudPage(vault:Portable,exchange:Exchange,lock:Protection,submit:Submit,back:()->Unit,notify:(String)->Unit){
    val cloud=remember {CloudBackup(lock,exchange.db)}
    var saved by remember {mutableStateOf<DavSettings?>(null)}
    var url by remember {mutableStateOf("")}
    var folder by remember {mutableStateOf("/Medtrack/")}
    var user by remember {mutableStateOf("")}
    var token by remember {mutableStateOf("")}
    var password by remember {mutableStateOf("")}
    var confirm by remember {mutableStateOf("")}
    var keep by remember {mutableIntStateOf(10)}
    var days by remember {mutableIntStateOf(0)}
    var files by remember {mutableStateOf<List<String>?>(null)}
    var last by remember {mutableStateOf(cloud.last)}
    var remove by remember {mutableStateOf(false)}
    var editing by remember {mutableStateOf(!cloud.enabled)}
    var selection by remember {mutableStateOf<String?>(null)}
    var key by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf("")}
    var bytes by remember {mutableStateOf<ByteArray?>(null)}
    val intervals=listOf(0,1,7)
    fun populate(c:DavSettings) {
        url=c.url;folder=c.folder;user=c.user;token=c.token
        password=c.password;confirm=c.password;days=c.days;keep=c.keep
    }
    fun draft()=DavSettings(url.trim(),user.trim(),token,folder.trim(),password,days,keep)
    fun runCloud(action:suspend ()->Unit)=submit {
        try {action()}
        catch(e:CancellationException){throw e}
        catch(e:IllegalArgumentException){notify(e.message?.takeIf {it.any {c->c.code>255}}?:"请检查服务地址、备份文件和密码")}
        catch(_:Exception){notify("操作失败，请检查网络、服务地址、授权码及备份密码。")}
        finally {last=cloud.last}
    }
    LaunchedEffect(Unit){
        if(cloud.enabled)runCloud {
            saved=withContext(Dispatchers.IO){cloud.load()}
            populate(requireNotNull(saved))
        }
    }
    Page("WebDAV 云备份",back) {
        if(editing){
            item {Input("HTTPS 服务地址",url){if(url!=it && token.isNotEmpty())token="";url=it}}
            item {Input("用户名",user){user=it}}
            item {Input("密码或应用授权码",token,secret=true){token=it}}
            item {Input("备份目录",folder){folder=it}}
            item {OutlinedButton({val c=draft();runCloud {
                withContext(Dispatchers.IO){DavStore(c).test()}
                notify("已连接 WebDAV 服务。首次备份时会创建目录并检查写入权限。")
            }},Modifier.fillMaxWidth()){Text("测试连接")}}
            item {Input("备份密码（至少 8 位）",password,secret=true){password=it}}
            item {Input("再次输入备份密码",confirm,secret=true){confirm=it}}
            item {Caption("自动备份")}
            item {Segments(listOf("关闭","每天","每周"),intervals.indexOf(days)){days=intervals[it]}}
            if(days>0)item {Segments(listOf("保留 7 份","10 份","30 份"),listOf(7,10,30).indexOf(keep)){keep=listOf(7,10,30)[it]}}
            item {Caption("凭据和备份密码加密保存在本机。请另存密码，换机恢复时需要使用。自动备份在数据无变化时跳过。")}
            item {Button({
                val c=draft()
                runCloud {
                    withContext(Dispatchers.IO){cloud.configure(c)}
                    files=null;saved=c;editing=false
                    notify("设置已保存。可立即备份或查看云端文件。")
                }
            },Modifier.fillMaxWidth(),enabled=password.length>=8 && password==confirm){Text("保存设置")}}
            if(saved!=null)item {TextButton({populate(requireNotNull(saved));editing=false}){Text("取消修改")}}
        }else{
            saved?.let {c->
                item {InfoCard(c.url,c.folder+" · "+when(c.days){1->"每天备份 · 保留 "+c.keep+" 份";7->"每周备份 · 保留 "+c.keep+" 份";else->"手动备份"})}
                if(last.isNotBlank())item {Caption(last)}
                item {Button({runCloud {
                    withContext(Dispatchers.IO){cloud.backup(false)}
                    files=null;notify(cloud.last)
                }},Modifier.fillMaxWidth()){Text("立即备份")}}
                item {OutlinedButton({runCloud {
                    files=withContext(Dispatchers.IO){DavStore(c).list()}
                }},Modifier.fillMaxWidth()){Text("查看云端备份")}}
                item {TextButton({editing=true}){Text("修改设置")}}
                files?.let {list->
                    if(list.isEmpty())item {Caption("此目录暂无 Medtrack 云备份")}
                    items(list,key={it}){name->
                        val date=name.substringAfter("Medtrack-").substringAfter("-")
                        Paper {
                            Text(date.take(4)+"-"+date.substring(4,6)+"-"+date.substring(6,8)+"  "+date.substring(9,11)+":"+date.substring(11,13)+" · "+if(name.startsWith("Medtrack-auto"))"自动" else "手动")
                            TextButton({selection=name;key=c.password}){Text("预览并恢复")}
                        }
                    }
                }
            }
            item {TextButton({remove=true}){Text("移除本机配置",color=MaterialTheme.colorScheme.error)}}
        }
    }
    if(remove)AlertDialog({remove=false},title={Text("关闭自动备份并移除凭据？")},text={Text("云端文件会保留，请确认已另存备份密码。")},
        confirmButton={TextButton({remove=false;runCloud {withContext(Dispatchers.IO){cloud.configure(null)};back()}}){Text("移除")}},
        dismissButton={TextButton({remove=false}){Text("取消")}})
    selection?.let {name->
        fun cancel(){selection=null;bytes=null;key="";preview=""}
        AlertDialog({cancel()},title={Text(if(bytes==null)"预览云端备份" else "确认替换整个账本？")},
            text={if(bytes==null)Input("创建此备份时的密码",key,secret=true){key=it}
                else Text(preview+"\n\n将先建立本地恢复点，再替换当前账本。恢复点使用本次输入的密码。",Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))},
            confirmButton={TextButton({
                val raw=bytes
                val passwordUsed=key
                if(raw==null)runCloud {
                    val result=withContext(Dispatchers.IO){
                        val data=DavStore(requireNotNull(saved)).download(name)
                        vault.preview(data.inputStream(),passwordUsed) to data
                    }
                    preview=result.first;bytes=result.second
                }else {
                    cancel()
                    runCloud {
                        withContext(Dispatchers.IO+NonCancellable){
                            vault.restore(raw.inputStream(),passwordUsed,File(lock.ctx.filesDir,"recover-"+newId()+".mtb"))
                        }
                        notify("已恢复，原账本可在本地备份与恢复中查看。")
                    }
                }
            },enabled=key.length>=8){Text(if(bytes==null)"下载预览" else "确认替换")}},
            dismissButton={TextButton({cancel()}){Text("取消")}})
    }
}
