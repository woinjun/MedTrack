package com.medtrack.feature.main

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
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

@Suppress("DEPRECATION")
private suspend fun download(ctx:Context,url:String,installed:PackageInfo,version:String):File=withContext(Dispatchers.IO){
    require(asset(url.toUri()))
    val dir=File(ctx.cacheDir,"updates").apply {mkdirs()}
    val file=File.createTempFile("release-", ".apk",dir)
    val connection=URL(url).openConnection() as HttpsURLConnection
    try{
        connection.instanceFollowRedirects=false
        connection.connectTimeout=15000
        connection.readTimeout=30000
        check(connection.responseCode==200)
        connection.inputStream.use {input->
            file.outputStream().use {out->
                val buf=ByteArray(65536)
                var size=0L
                while(true){
                    ensureActive()
                    val count=input.read(buf)
                    if(count<0)break
                    size+=count
                    require(size<=256L*1024*1024)
                    out.write(buf,0,count)
                }
            }
        }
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
internal fun VersionPage(defaultRepo:String,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val current=remember {ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_SIGNING_CERTIFICATES)}
    val installed=current.versionName.orEmpty().substringBefore("-")
    val notes=remember {ctx.assets.open("CHANGELOG.md").bufferedReader().use {it.readText()}.split("## ").drop(1)}
    var checking by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var message by remember {mutableStateOf("")}
    var next by remember {mutableStateOf("")}
    var ready by remember {mutableStateOf<File?>(null)}
    val scope=rememberCoroutineScope()
    val repo=defaultRepo.ifBlank {"woinjun/MedTrack"}
    if(checking){
        val close={checking=false;next=""}
        BackHandler {close()}
        Column(Modifier.fillMaxSize().safeDrawingPadding()){
            TextButton(close){Text("‹  返回")}
            Text("GitHub · 正在访问 Medtrack 发布页",Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.bodySmall)
            ReleaseBrowser(repo, next, {version->
                checking=false
                if(isNewRelease(installed,version))next=version else message="已是最新版本"
            },{url->
                checking=false
                busy=true
                val version=next
                next=""
                scope.launch {
                    try {ready=download(ctx,url,current,version)}
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){message="下载或签名校验失败，请重新检查更新。"}
                    finally{busy=false}
                }
            },{checking=false;next="";message=it})
        }
        return
    }
    Page("版本与关于",back){
        item {Button({checking=true;next="";message=""},Modifier.fillMaxWidth(),enabled=!busy){Text(if(busy)"下载并校验中…" else "检查更新")}}
        if(busy)item {LinearProgressIndicator(Modifier.fillMaxWidth())}
        if(message.isNotEmpty())item {Caption(message)}
        item {Paper {Strip("当前版本"){Text("Medtrack  "+installed,color=MaterialTheme.colorScheme.primary)}}}
        item {Text("更新日志",style=MaterialTheme.typography.titleMedium)}
        items(notes){InfoCard(it.substringBefore('\n').substringBefore("-"),it.substringAfter('\n').trim())}
        item {Row {TextButton({go("privacy")}){Text("隐私说明")};TextButton({go("licenses")}){Text("开源许可")}}}
    }
    if(next!="")AlertDialog({next=""},title={Text("发现新版本 "+next)},text={Text("下载后会自动核对版本和签名。")},
        confirmButton={TextButton({checking=true}){Text("下载更新")}},dismissButton={TextButton({next=""}){Text("稍后")}})
    ready?.let {file->
        AlertDialog({ready=null},title={Text("安装包已验证")},text={Text("请在系统界面确认安装。首次安装可能需要允许此来源。")},
            confirmButton={TextButton({
                try{
                    if(!ctx.packageManager.canRequestPackageInstalls()){
                        ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,("package:"+ctx.packageName).toUri()))
                    }else{
                        val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".updates",file)
                        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        ready=null
                    }
                }catch(_:Exception){message="无法启动系统安装程序";ready=null}
            }){Text("继续安装")}},dismissButton={TextButton({ready=null}){Text("稍后")}})
    }
}

// GitHub owns the login session. No JavaScript bridge, cookies or credentials are passed to application code.
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ReleaseBrowser(repo:String,version:String,found:(String)->Unit,save:(String)->Unit,fail:(String)->Unit){
    val target="https://github.com/"+repo+"/releases/"+if(version=="")"latest" else "download/v"+version+"/MedTrack-"+version+".apk"
    var done by remember {mutableStateOf(false)}
    var login by remember {mutableStateOf(false)}
    fun receive(uri:Uri):Boolean {
        if(done || version=="" || !asset(uri))return false
        done=true
        save(uri.toString())
        return true
    }
    fun error(msg:String){if(!done){done=true;fail(msg)}}
    AndroidView(modifier=Modifier.fillMaxSize(),factory={context->
        WebView(context).apply{
            settings.apply{allowFileAccess=false;allowContentAccess=false;javaScriptEnabled=true;domStorageEnabled=true;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW}
            CookieManager.getInstance().setAcceptThirdPartyCookies(this,false)
            setDownloadListener {url,_,_,_,_->if(!receive(url.toUri()))error("未找到可验证的 GitHub 安装包。")}
            webViewClient=object:WebViewClient(){
                override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean{
                    val uri=request.url
                    if(request.isForMainFrame && receive(uri))return true
                    return uri.scheme!="https" || uri.host!="github.com" || uri.port !in listOf(-1,443)
                }
                override fun onReceivedHttpError(view:WebView,request:WebResourceRequest,response:WebResourceResponse){
                    if(!request.isForMainFrame || done)return
                    if(!login && response.statusCode in listOf(401,403,404)){
                        login=true
                        view.loadUrl("https://github.com/login?return_to="+Uri.encode(target))
                    }else error("无法访问发布页，请确认账号权限和网络连接。")
                }
                override fun onReceivedError(view:WebView,request:WebResourceRequest,e:WebResourceError){
                    if(request.isForMainFrame && !done)error("访问 GitHub 失败，请检查网络后重试。")
                }
                override fun onPageFinished(view:WebView,url:String){
                    if(done)return
                    val uri=url.toUri()
                    if(uri.scheme!="https" || uri.host!="github.com")return
                    val path=uri.path.orEmpty()
                    if(login && (path=="/" || path=="/dashboard")){view.loadUrl(target);return}
                    if(version=="" && path.startsWith("/"+repo+"/releases/tag/")){
                        val v=path.substringAfterLast('/').removePrefix("v")
                        if(!v.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")))return error("无法识别发布版本")
                        done=true
                        found(v)
                    }
                }
            }
            loadUrl(target)
        }
    },onRelease={done=true;it.stopLoading();it.destroy()})
}

@Composable
internal fun VersionDocument(path:String,back:()->Unit) {
    val ctx=LocalContext.current
    val title=when(path) {"changes"->"更新日志";"privacy"->"隐私说明";else->"开源许可"}
    val notes=remember(path) {
        if(path=="changes") ctx.assets.open("CHANGELOG.md").bufferedReader().use {it.readText()}.split("## ").drop(1)
        else emptyList()
    }
    Page(title,back) {
        when(path) {
            "changes"->items(notes) {InfoCard(it.substringBefore('\n'),it.substringAfter('\n').trim())}
            "privacy"->{
                item {InfoCard("本机保存","客户、产品、进货、考核规则、纯销、结算、转账、旧单据和偏好保存在本机。敏感自定义字段加密，普通业务数据和本地凭证未整库加密。卸载会清除应用私有数据。")}
                item {InfoCard("文件与网络","点击检查更新时联网访问 GitHub，私有仓库需要登录。业务数据不参与更新请求。导出和备份写入你选择的文件位置，云盘目录可能由文件服务同步。表格为明文。")}
                item {InfoCard("设备权限","敏感字段由系统锁屏验证。后台备份由你开启。关闭自动备份后不再按日写入，既有备份保留。")}
            }
            else->{
                item {InfoCard("Apache License 2.0","本应用使用 Kotlin、AndroidX、Jetpack Compose、Material 3、Room、Dagger Hilt 和 kotlinx.coroutines 等开源组件。")}
                item {SelectionContainer {Text(remember {ctx.assets.open("Apache-2.0.txt").bufferedReader().use {it.readText()}})}}
            }
        }
    }
}
