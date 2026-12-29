package com.medtrack.data

import android.app.*
import android.app.job.*
import android.content.*
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import com.medtrack.database.*
import dagger.hilt.android.AndroidEntryPoint
import java.security.MessageDigest
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.*

class Protection(val ctx:Context) {
    // The KTX edit helper discards commit's Boolean result. Fail visibly on write errors.
    @android.annotation.SuppressLint("UseKtx")
    internal fun persist(change:SharedPreferences.Editor.()->Unit) {
        check(prefs.edit().apply(change).commit())
    }
    val prefs=ctx.getSharedPreferences("device-only",Context.MODE_PRIVATE)
    val enabled get()=prefs.contains("hash")
    val biometric get()=prefs.getBoolean("bio",false)
    val delay get()=prefs.getInt("delay",60)
    val auto get()=prefs.contains("tree")
    fun verify(code:String):Boolean {
        if(!enabled) return false
        val salt=Base64.decode(prefs.getString("salt",""),Base64.NO_WRAP)
        val hash=Base64.decode(prefs.getString("hash",""),Base64.NO_WRAP)
        return MessageDigest.isEqual(hash,derive(code,salt))
    }
    fun change(old:String,code:String,bio:Boolean,seconds:Int,disable:Boolean=false) {
        require(!enabled || verify(old)) {"原应用密码错误"}
        persist {
            if(disable) remove("hash").remove("salt").remove("bio")
            else {
                if(code!="" || !enabled) {
                    require(code.length>=6) {"应用密码至少 6 位"}
                    val salt=randomBytes(16)
                    putString("salt",Base64.encodeToString(salt,Base64.NO_WRAP))
                        .putString("hash",Base64.encodeToString(derive(code,salt),Base64.NO_WRAP))
                }
                putBoolean("bio",bio).putInt("delay",seconds)
            }
        }
        check(enabled!=disable)
    }
    private fun schedule() {
        val jobs=ctx.getSystemService(JobScheduler::class.java)
        if(!auto && reminders().isEmpty()) jobs.cancel(601)
        else check(jobs.schedule(JobInfo.Builder(601,ComponentName(ctx,DailyService::class.java))
            .setPeriodic(86400000L).setPersisted(true).build())==JobScheduler.RESULT_SUCCESS)
    }
    fun reminders()=prefs.getStringSet("alerts",emptySet()).orEmpty()
    fun alerts(items:Set<String>) {
        persist {putStringSet("alerts",items)}
        schedule()
    }
    fun configure(uri:Uri?,password:String) {
        val previous=prefs.getString("tree",null)
        persist {
            if(uri==null) remove("tree").remove("protected").remove("copies")
            else {
                require(password.length>=8)
                val wrapped=Secrets.encrypt(password,"medtrack:auto-backup")
                ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                putString("tree",uri.toString()).putString("protected",wrapped)
                if(uri.toString()!=previous) remove("copies")
            }
        }
        if(previous!=null && previous!=uri?.toString()) runCatching {
            ctx.contentResolver.releasePersistableUriPermission(Uri.parse(previous),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        schedule()
    }
    suspend fun daily(db:MedTrackDatabase) {
        val destination=prefs.getString("tree",null)?:return
        val uri=Uri.parse(destination)
        val password=Secrets.decrypt(requireNotNull(prefs.getString("protected",null)),"medtrack:auto-backup")
        val bytes=Portable(db,ctx.filesDir).create(password)
        val r=ctx.contentResolver
        val parent=DocumentsContract.buildDocumentUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri))
        val target=checkNotNull(DocumentsContract.createDocument(r,parent,"application/octet-stream","MedTrack-"+LocalDate.now()+"-"+newId().take(6)+".mtb"))
        checkNotNull(r.openOutputStream(target)).use {it.write(bytes)}
        checkNotNull(r.openInputStream(target)).use {check(it.limited(bytes.size).contentEquals(bytes))}
        if(destination!=prefs.getString("tree",null)) return
        val previous=prefs.getString("copies","").orEmpty().lines().filter {it.isNotBlank()}
        val entries=(listOf(target.toString())+previous).distinct()
        persist {putString("copies",entries.take(7).joinToString("\n")).putString("last","已完成 "+LocalDate.now())}
        entries.drop(7).forEach {runCatching {DocumentsContract.deleteDocument(r,Uri.parse(it))}}
    }
}

@AndroidEntryPoint
class DailyService:JobService() {
    @Inject lateinit var db:MedTrackDatabase
    private var job:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        job=CoroutineScope(Dispatchers.IO).launch {
            val protection=Protection(this@DailyService)
            var retry=false
            try {
                if(protection.auto) protection.daily(db)
            } catch(e:CancellationException) {throw e}
            catch(_:Exception) {
                protection.persist {putString("last","未完成，请检查备份目录、容量和权限")}
                retry=true
            }
            val alerts=protection.reminders()
            val today=LocalDate.now()
            val messages=buildList {
                if("销量" in alerts) add("请核对销量记录")
                if("月报" in alerts && protection.prefs.getString("report",null)!=today.toString().take(7)) add("请查看月度统计")
                if("备份" in alerts) add(if(retry) "请检查备份设置" else "请核对数据备份")
            }
            if(messages.isNotEmpty() && checkSelfPermission("android.permission.POST_NOTIFICATIONS")==android.content.pm.PackageManager.PERMISSION_GRANTED ||
                messages.isNotEmpty() && android.os.Build.VERSION.SDK_INT<33) {
                runCatching {
                    val manager=getSystemService(NotificationManager::class.java)
                    manager.createNotificationChannel(NotificationChannel("daily","业务提醒",NotificationManager.IMPORTANCE_DEFAULT))
                    val intent=packageManager.getLaunchIntentForPackage(packageName)
                    manager.notify(600,Notification.Builder(this@DailyService,"daily").setSmallIcon(applicationInfo.icon)
                        .setContentTitle("MedTrack").setContentText(messages.joinToString(" · "))
                        .setContentIntent(PendingIntent.getActivity(this@DailyService,0,intent,PendingIntent.FLAG_IMMUTABLE))
                        .setAutoCancel(true).build())
                    protection.persist {putString("report",today.toString().take(7))}
                }
            }
            jobFinished(params,retry)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {job?.cancel();return true}
}
