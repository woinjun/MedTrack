package com.medtrack.feature.main

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.core.net.toUri
import com.medtrack.model.githubRepository
import com.medtrack.model.updateStatus
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*

private fun PackageInfo.certificates()=signingInfo?.apkContentsSigners?.map {it.toCharsString()}?.toSet().orEmpty()

@Suppress("DEPRECATION")
private fun inspect(ctx:Context,installed:PackageInfo,uri:Uri):String {
    val file=File.createTempFile("update-", ".apk",ctx.cacheDir)
    try {
        val digest=MessageDigest.getInstance("SHA-256")
        checkNotNull(ctx.contentResolver.openInputStream(uri)).use {input->
            file.outputStream().use {out->
                val buffer=ByteArray(65536)
                var total=0L
                while(true) {
                    val count=input.read(buffer)
                    if(count<0) break
                    total+=count
                    require(total<=256L*1024*1024)
                    digest.update(buffer,0,count)
                    out.write(buffer,0,count)
                }
            }
        }
        val candidate=checkNotNull(ctx.packageManager.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNING_CERTIFICATES))
        val certs=installed.certificates()
        val result=updateStatus(candidate.packageName==installed.packageName,certs.isNotEmpty() && certs==candidate.certificates(),
            installed.longVersionCode,candidate.longVersionCode)
        return "$result\n\n${candidate.packageName}\n${candidate.versionName} · ${candidate.longVersionCode}\nSHA-256\n"+
            digest.digest().joinToString("") {"%02x".format(it)}
    } finally {file.delete()}
}

@Composable
@Suppress("DEPRECATION")
internal fun VersionPage(defaultRepo:String,go:(String)->Unit,back:()->Unit) {
    val ctx=LocalContext.current
    val current=remember {ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_SIGNING_CERTIFICATES)}
    val prefs=remember {ctx.getSharedPreferences("update-source",Context.MODE_PRIVATE)}
    var saved by remember {mutableStateOf(prefs.getString("repository",defaultRepo).orEmpty().ifBlank {"woinjun/MedTrack"})}
    var raw by remember {mutableStateOf(saved)}
    val repo=githubRepository(raw)
    var result by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri->
        if(uri!=null) {
            busy=true
            scope.launch {
                try {result=withContext(Dispatchers.IO) {inspect(ctx,current,uri)}}
                catch(e:CancellationException) {throw e}
                catch(_:Exception) {result="无法核对，请选择完整 APK（最多 256 MB），并检查可用空间。"}
                finally {busy=false}
            }
        }
    }
    Page("版本与关于",back) {
        item { InfoCard("Medtrack "+current.versionName,"版本号 "+current.longVersionCode+" · Android 10 及以上\n"+current.packageName) }
        item { Input("GitHub 仓库地址",raw) {raw=it}
            Text("填写 owner/repo 或 https://github.com/owner/repo。只使用你信任的仓库。")
            Button({
                saved=repo.orEmpty()
                prefs.edit {putString("repository",saved)}
                raw=saved
            },enabled=(repo!=null || raw.isBlank()) && raw!=saved) {Text(if(raw.isBlank()) "清除地址" else "保存地址")}
        }
        item {
            Text(if(saved.isEmpty()) "未设置仓库，暂时无法查看发布页。" else "使用浏览器登录 GitHub，对照当前版本并下载。应用不会自动安装。")
            OutlinedButton({
                val slug=githubRepository(saved)?:return@OutlinedButton
                try {ctx.startActivity(Intent(Intent.ACTION_VIEW,"https://github.com/$slug/releases/latest".toUri()))}
                catch(_:android.content.ActivityNotFoundException) {result="未找到可打开 GitHub 的浏览器。"}
            },enabled=repo!=null && raw==saved) { Text("检查更新与下载 · 浏览器") }
        }
        item {
            OutlinedButton({pick.launch(arrayOf("*/*"))},enabled=!busy) {Text(if(busy) "正在读取…" else "核对已下载的 APK")}
            Text("覆盖安装前先做加密备份。测试版和正式版分别保存数据。")
        }
        items(listOf("changes" to "更新日志","privacy" to "隐私说明","licenses" to "开源许可")) { (path,label)->
            TextButton({go(path)},Modifier.fillMaxWidth()) {Text(label)}
        }
    }
    if(result!="") AlertDialog({result=""},title={Text("核对结果")},text={SelectionContainer {Text(result)}},
        confirmButton={TextButton({result=""}) {Text("关闭")}})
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
                item {InfoCard("文件与网络","应用不申请联网权限。更新页由外部浏览器打开。导出和备份写入你选择的文件位置，云盘目录可能由文件服务同步。表格为明文。")}
                item {InfoCard("设备权限","敏感字段由系统锁屏验证。后台备份由你开启。关闭自动备份后不再按日写入，既有备份保留。")}
            }
            else->{
                item {InfoCard("Apache License 2.0","本应用使用 Kotlin、AndroidX、Jetpack Compose、Material 3、Room、Dagger Hilt 和 kotlinx.coroutines 等开源组件。")}
                item {SelectionContainer {Text(remember {ctx.assets.open("Apache-2.0.txt").bufferedReader().use {it.readText()}})}}
            }
        }
    }
}
