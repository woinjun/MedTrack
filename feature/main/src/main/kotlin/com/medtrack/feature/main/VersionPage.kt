package com.medtrack.feature.main

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.*
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal fun isNewRelease(installed:String,offered:String):Boolean {
    fun parts(s:String)=s.substringBefore("-").split('.').mapNotNull {it.toIntOrNull()}
    val a=parts(installed)
    val b=parts(offered)
    if(a.size!=3 || b.size!=3)return false
    val i=a.indices.firstOrNull {a[it]!=b[it]}?:return false
    return b[i]>a[i]
}

private fun PackageInfo.signers()=signingInfo?.apkContentsSigners?.toSet().orEmpty()

private fun asset(uri:Uri)=uri.scheme=="https" && uri.port in listOf(-1,443) &&
    uri.host in setOf("release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com")

internal data class Update(val version:String,val url:String,val digest:String,val size:Long?)

internal fun releaseInfo(repo:String,body:String):Update {
    val release=org.json.JSONObject(body)
    require(!release.optBoolean("draft") && !release.optBoolean("prerelease"))
    val tag=release.getString("tag_name")
    require(tag.matches(Regex("v[0-9]+[.][0-9]+[.][0-9]+")))
    val version=tag.drop(1)
    val name="MedTrack-"+version+".apk"
    val assets=release.getJSONArray("assets")
    val apk=(0 until assets.length()).map {assets.getJSONObject(it)}.single {it.getString("name")==name}
    val url="https://github.com/"+repo+"/releases/download/"+tag+"/"+name
    require(apk.getString("browser_download_url")==url)
    val digest=apk.getString("digest").removePrefix("sha256:")
    require(digest.matches(Regex("[0-9a-f]{64}")))
    val size=apk.getLong("size")
    require(size in 1L..256L*1024*1024)
    return Update(version,url,digest,size)
}

private fun connect(url:String)=(URL(url).openConnection() as HttpsURLConnection).apply {
    instanceFollowRedirects=false
    connectTimeout=9000
    readTimeout=30000
    useCaches=false
    setRequestProperty("User-Agent","Medtrack-Android")
}

private class HttpFailure(val code:Int):java.io.IOException()

private fun reason(e:Exception)=when(e){
    is HttpFailure->when(e.code){
        403,429->"GitHub 请求受限，请稍后重试"
        else->"GitHub 返回 HTTP "+e.code
    }
    is java.net.UnknownHostException->"无法解析 GitHub 地址，请切换网络"
    is java.net.SocketTimeoutException->"连接 GitHub 超时，请切换网络或稍后重试"
    is javax.net.ssl.SSLException->"安全连接失败，请检查系统时间和网络"
    is java.io.IOException->"无法连接 GitHub，请切换网络后重试"
    else->"版本信息或安装包校验异常"
}

private fun failure(ctx:Context,stage:String,e:Exception){
    Diagnostics.record(ctx,stage+if(e is HttpFailure)" HTTP "+e.code else "",e)
}

private fun apiRelease(repo:String):Update {
    val connection=connect("https://api.github.com/repos/"+repo+"/releases/latest")
    try{
        if(connection.responseCode!=200)throw HttpFailure(connection.responseCode)
        return releaseInfo(repo,connection.inputStream.bufferedReader().use {it.readText()})
    }finally{connection.disconnect()}
}

// The public release redirect works independently of API quotas.
private fun webRelease(repo:String,installed:String):Update? {
    val base="https://github.com/"+repo+"/releases/"
    val connection=connect(base+"latest")
    val tag=try{
        if(connection.responseCode !in listOf(301,302,307,308))throw HttpFailure(connection.responseCode)
        val location=requireNotNull(connection.getHeaderField("Location"))
        require(location.startsWith(base+"tag/"))
        location.removePrefix(base+"tag/")
    }finally{connection.disconnect()}
    require(tag.matches(Regex("v[0-9]+[.][0-9]+[.][0-9]+")))
    val version=tag.drop(1)
    if(!isNewRelease(installed,version))return null
    val path=base+"download/"+tag+"/"
    val name="MedTrack-"+version+".apk"
    val sums=assetConnection(path+"SHA256SUMS")
    val line=try{
        sums.inputStream.bufferedReader().use {it.readLine().orEmpty().trim()}
    }finally{sums.disconnect()}
    val digest=line.substringBefore("  ")
    require(digest.matches(Regex("[0-9a-f]{64}")) && line==digest+"  "+name)
    return Update(version,path+name,digest,null)
}

private suspend fun latest(ctx:Context,repo:String,installed:String)=withContext(Dispatchers.IO){
    val update=try{
        apiRelease(repo).takeIf {isNewRelease(installed,it.version)}
    }catch(e:Exception){
        ensureActive()
        failure(ctx,"update.api",e)
        webRelease(repo,installed)
    }
    Diagnostics.record(ctx,if(update==null)"update.current" else "update.available "+update.version)
    update
}

private fun assetConnection(source:String):HttpsURLConnection{
    var url=source
    repeat(5){
        val conn=connect(url)
        try {
            when(conn.responseCode){
                200->return conn
                301,302,303,307,308->{
                    val next=requireNotNull(conn.getHeaderField("Location"))
                    require(asset(next.toUri()))
                    url=next
                }
                else->throw HttpFailure(conn.responseCode)
            }
        }catch(e:Exception){conn.disconnect();throw e}
        conn.disconnect()
    }
    error("下载重定向次数过多")
}

@Suppress("DEPRECATION")
private suspend fun download(ctx:Context,update:Update,installed:PackageInfo):File=withContext(Dispatchers.IO){
    val version=update.version
    val digest=java.security.MessageDigest.getInstance("SHA-256")
    val dir=File(ctx.cacheDir,"updates").apply {mkdirs()}
    val file=File.createTempFile("release-", ".apk",dir)
    val connection=try {assetConnection(update.url)} catch(e:Exception){file.delete();throw e}
    try{
        connection.inputStream.use {input->
            file.outputStream().use {out->
                val buf=ByteArray(65536)
                var size=0L
                while(true){
                    ensureActive()
                    val count=input.read(buf)
                    if(count<0)break
                    size+=count
                    require(size<=(update.size?:256L*1024*1024))
                    digest.update(buf,0,count)
                    out.write(buf,0,count)
                }
            }
        }
        check((update.size==null || file.length()==update.size) && digest.digest().joinToString("") {"%02x".format(it)}==update.digest)
        val apk=checkNotNull(ctx.packageManager.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNING_CERTIFICATES))
        check(apk.packageName==installed.packageName && apk.versionName==version &&
            apk.longVersionCode>installed.longVersionCode && installed.signers().isNotEmpty() &&
            apk.signers()==installed.signers())
        dir.listFiles()?.filter {it!=file && it.lastModified()<System.currentTimeMillis()-86400000}?.forEach {it.delete()}
        file
    }catch(e:Exception){file.delete();throw e}
    finally{connection.disconnect()}
}

@Suppress("DEPRECATION")
@Composable
internal fun VersionPage(exchange:com.medtrack.data.Exchange?,defaultRepo:String,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val current=remember {ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_SIGNING_CERTIFICATES)}
    val installed=current.versionName.orEmpty().substringBefore("-")
    val notes=remember {ctx.assets.open("CHANGELOG.md").bufferedReader().use {it.readText()}.split("## ").drop(1).firstOrNull {it.substringBefore('\n').substringBefore("-")==installed}?.substringAfter('\n')?.trim().orEmpty()}
    var checking by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var message by remember {mutableStateOf("")}
    var next by remember {mutableStateOf<Update?>(null)}
    var ready by remember {mutableStateOf<File?>(null)}
    val scope=rememberCoroutineScope()
    val repo=defaultRepo.ifBlank {"woinjun/MedTrack"}
    var taps by remember {mutableIntStateOf(0)}
    var firstTap by remember {mutableLongStateOf(0L)}
    var exporting by remember {mutableStateOf(false)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
        if(uri!=null)scope.launch {
            try{
                withContext(Dispatchers.IO){
                    checkNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {
                        it.write(Diagnostics.report(ctx,installed))
                    }
                }
                message="诊断日志已保存"
            }catch(e:CancellationException){throw e}
            catch(_:Exception){message="保存失败，请重新选择位置"}
        }
    }
    if(exporting)AlertDialog({exporting=false},title={Text("导出诊断日志？")},
        text={Text("包含系统和应用版本、最近页面、更新状态及错误类型。不会自动上传。")},
        confirmButton={TextButton({
            exporting=false
            try{export.launch("Medtrack-"+installed+"-"+System.currentTimeMillis()+".txt")}
            catch(_:android.content.ActivityNotFoundException){message="未找到系统文件选择器"}
        }){Text("保存到本机")}},dismissButton={TextButton({exporting=false}){Text("取消")}})
    fun tapVersion(){
        val now=android.os.SystemClock.elapsedRealtime()
        if(taps==0 || now-firstTap>2000){firstTap=now;taps=0}
        taps++
        if(taps==3){taps=0;exporting=true}
    }
    fun checkUpdate(){
        if(checking || busy)return
        checking=true
        message=""
        scope.launch {
            try {
                val update=latest(ctx,repo,installed)
                if(update!=null)next=update else message="已是最新版本"
            }catch(e:CancellationException){throw e}
            catch(e:Exception){failure(ctx,"update.web",e);message=reason(e)}
            finally{checking=false}
        }
    }
    fun fetch(update:Update){
        next=null
        busy=true
        message=""
        scope.launch{
            try {
                val apk=download(ctx,update,current)
                try {
                    com.medtrack.data.Protection(ctx).checkpoint(requireNotNull(exchange).db,update.version,true)
                }catch(e:CancellationException){throw e}
                catch(e:Exception){failure(ctx,"upgrade.backup",e);message="创建升级恢复点失败，请检查存储空间并手动备份";return@launch}
                ready=apk
                Diagnostics.record(ctx,"apk.verified")
            }
            catch(e:CancellationException){throw e}
            catch(e:Exception){failure(ctx,"apk.download",e);message=reason(e)}
            finally{busy=false}
        }
    }
    Page("版本与关于",back){
        item {Button(::checkUpdate,Modifier.fillMaxWidth(),enabled=!busy && !checking){
            Text(when{checking->"正在检查…";busy->"下载并校验中…";else->"检查更新"})
        }}
        if(busy || checking)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(message.isNotEmpty())item {Caption(message)}
        item {Paper {Strip("当前版本"){Text("Medtrack  "+installed,Modifier.clickable {tapVersion()}.padding(vertical=12.dp),color=MaterialTheme.colorScheme.primary)}}}
        item {TextButton({
            try {ctx.startActivity(Intent(Intent.ACTION_VIEW,("https://github.com/"+repo).toUri()))}
            catch(_:android.content.ActivityNotFoundException){message="请安装浏览器后打开仓库"}
        },Modifier.fillMaxWidth()){Strip("GitHub 仓库"){Text("打开 ↗")}}}
        item {Text("更新日志",style=MaterialTheme.typography.titleMedium)}
        item {InfoCard(installed,notes)}
        item {Row {TextButton({go("privacy")}){Text("隐私说明")};TextButton({go("licenses")}){Text("开源许可")}}}
    }
    next?.let {update->AlertDialog({next=null},title={Text("发现新版本 "+update.version)},
        text={Text((update.size?.let {"安装包约 "+(it/1048576+1)+" MB，"}?:"")+"下载后将自动核验文件和签名。")},
        confirmButton={TextButton({fetch(update)}){Text("下载更新")}},dismissButton={TextButton({next=null}){Text("稍后")}})}
    ready?.let {file->
        AlertDialog({ready=null},title={Text("安装包已验证")},text={Text("已创建本机恢复点，请在系统界面确认安装。首次安装可能需要允许此来源。")},
            confirmButton={TextButton({
                try{
                    if(!ctx.packageManager.canRequestPackageInstalls()){
                        ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,("package:"+ctx.packageName).toUri()))
                    }else{
                        val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",file)
                        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        ready=null
                    }
                }catch(e:Exception){failure(ctx,"apk.install",e);message="无法启动系统安装程序";ready=null}
            }){Text("安装")}},dismissButton={TextButton({ready=null}){Text("稍后")}})
    }
}

@Composable
internal fun VersionDocument(path:String,back:()->Unit) {
    val ctx=LocalContext.current
    val title=when(path) {"privacy"->"隐私说明";else->"开源许可"}
    Page(title,back) {
        when(path) {
            "privacy"->{
                item {InfoCard("本机保存","客户、产品、进货、考核规则、纯销、结算、转账、旧单据和偏好保存在本机。敏感自定义字段加密，普通业务数据和本地凭证未整库加密。卸载会清除应用私有数据。")}
                item {InfoCard("文件与网络","点击检查更新时访问 GitHub，确认后下载安装包。业务数据不参与更新请求。导出和备份写入你选择的文件位置，云盘目录可能由文件服务同步。表格为明文。启用 WebDAV 后，加密备份上传至指定服务器。")}
                item {InfoCard("设备权限","敏感字段由系统锁屏验证。后台备份由你开启。关闭自动备份后不再按日写入，既有备份保留。")}
            }
            else->{
                item {InfoCard("Apache License 2.0","本应用使用 Kotlin、AndroidX、Jetpack Compose、Material 3、Room、Dagger Hilt、OkHttp、Okio 和 kotlinx.coroutines 等开源组件。")}
                item {SelectionContainer {Text(remember {ctx.assets.open("Apache-2.0.txt").bufferedReader().use {it.readText()}})}}
            }
        }
    }
}
