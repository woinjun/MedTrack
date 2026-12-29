package com.medtrack.feature.main

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medtrack.data.*
import com.medtrack.database.*
import kotlinx.coroutines.*
import java.time.*

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import java.io.File

import androidx.core.content.edit
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.ui.Alignment

@Composable
fun Unlock(lock:Protection,open:()->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var code by remember {mutableStateOf("")}
    var message by remember {mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    val signal=remember {CancellationSignal()}
    DisposableEffect(Unit) {onDispose {signal.cancel()}}
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp,Alignment.CenterVertically)) {
        Text("MedTrack",style=MaterialTheme.typography.headlineLarge)
        Text("应用已锁定")
        Input("应用密码",code,secret=true) {code=it}
        Text(message,color=MaterialTheme.colorScheme.error)
        Button({
            busy=true
            val entered=code
            code=""
            scope.launch {
                val until=lock.prefs.getLong("wait",0L)
                if(until>System.currentTimeMillis()) message="请稍后再试"
                else if(withContext(Dispatchers.Default) {lock.verify(entered)}) {
                    lock.prefs.edit {remove("attempts").remove("wait")};open()
                } else {
                    val n=lock.prefs.getInt("attempts",0)+1
                    lock.prefs.edit {putInt("attempts",n).putLong("wait",System.currentTimeMillis()+if(n>=5) 30000L else 0L)}
                    message=if(n>=5) "密码错误，请 30 秒后重试" else "密码错误"
                }
                busy=false
            }
        },enabled=!busy && code.isNotEmpty()) {Text("解锁")}
        if(lock.biometric) OutlinedButton({
            val executor=ctx.mainExecutor
            BiometricPrompt.Builder(ctx).setTitle("解锁 MedTrack").setNegativeButton("改用应用密码",executor) {_,_->}
                .build().authenticate(signal,executor,object:BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {open()}
                    override fun onAuthenticationError(errorCode:Int,errString:CharSequence) {message="生物识别不可用，请输入应用密码"}
                })
        }) {Text("使用指纹或生物识别")}
    }
}

@Composable
internal fun LockSettings(lock:Protection,submit:Post,back:()->Unit) {
    var old by remember {mutableStateOf("")}
    var code by remember {mutableStateOf("")}
    var check by remember {mutableStateOf("")}
    var bio by remember {mutableStateOf(lock.biometric)}
    var seconds by remember {mutableIntStateOf(lock.delay)}
    val delays=mapOf(0 to "立即",60 to "1 分钟",300 to "5 分钟",900 to "15 分钟")
    Page("安全与隐私",back) {
        item {InfoCard(if(lock.enabled) "应用锁已开启" else "设置应用锁","冷启动时验证。密码仅用于本机解锁，无法通过备份找回。请先做好加密备份。")}
        if(lock.enabled) item {Input("原应用密码",old,secret=true) {old=it}}
        item {Input(if(lock.enabled) "新密码（不改留空）" else "应用密码（至少 6 位）",code,secret=true) {code=it}}
        item {Input("确认密码",check,secret=true) {check=it}}
        item {Toggle("允许指纹或系统生物识别",bio) {bio=it}}
        item {Choice("离开后锁定",delays[seconds].orEmpty(),delays.map {it.key.toString() to it.value}) {seconds=it.toInt()}}
        item {Button({submit {
            require(code==check) {"两次密码不一致"}
            withContext(Dispatchers.IO) {lock.change(old,code,bio,seconds)}
            back()
        }}) {Text(if(lock.enabled) "保存应用锁" else "启用应用锁")}}
        if(lock.enabled) item {TextButton({submit {withContext(Dispatchers.IO) {lock.change(old,"",false,60,true)};back()}}) {Text("关闭应用锁")}}
        item {InfoCard("保护范围","敏感自定义字段已加密，手机号默认遮罩。普通业务字段和凭证保存在应用私有目录，未做整库加密。")}
    }
}

@Composable
internal fun ReminderSettings(lock:Protection,submit:Post,back:()->Unit) {
    var selected by remember {mutableStateOf(lock.reminders())}
    val ctx=LocalContext.current
    fun save(allowed:Boolean)=submit {
        require(allowed && (selected.isEmpty() || ctx.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled())) {"通知权限未开启，请到系统设置允许通知"}
        lock.alerts(selected);back()
    }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {save(it)}
    Page("通知设置",back) {
        item {Text("系统按日安排，受省电和后台限制影响，月报每月提醒一次。")}
        listOf("销量","月报","备份").forEach {key->item {
            Toggle(key+"提醒",key in selected) {selected=if(it) selected+key else selected-key}
        }}
        item {Button({
            if(android.os.Build.VERSION.SDK_INT>=33 && selected.isNotEmpty()) launcher.launch("android.permission.POST_NOTIFICATIONS")
            else save(true)
        }) {Text("保存提醒")}}
    }
}
