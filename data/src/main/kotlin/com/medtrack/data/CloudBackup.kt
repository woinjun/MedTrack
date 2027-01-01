package com.medtrack.data

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import com.medtrack.database.MedTrackDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val cloudGate=Mutex()
private const val aad="medtrack:webdav:v1"
internal const val cloudJob=602

class CloudBackup(private val device:Protection,private val db:MedTrackDatabase){
    private val ctx=device.ctx
    private val prefs=device.prefs
    val last get()=listOfNotNull(prefs.getString("dav.last",null),prefs.getString("dav.success",null)?.let {"上次成功 · "+it}).joinToString("\n")
    val enabled get()=prefs.contains("dav")
    private fun stamp()=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    fun load():DavSettings {
        val raw=prefs.getString("dav",null)?:return DavSettings()
        val obj=JSONObject(Secrets.decrypt(raw,aad))
        return DavSettings(obj.getString("url"),obj.getString("user"),obj.getString("token"),
            obj.getString("folder"),obj.getString("password"),obj.getInt("days"),obj.optInt("keep",10))
    }
    suspend fun configure(config:DavSettings?)=cloudGate.withLock {
        val jobs=ctx.getSystemService(JobScheduler::class.java)
        if(config==null){
            jobs.cancel(cloudJob)
            device.persist {remove("dav").remove("dav.last").remove("dav.auto").remove("dav.hash").remove("dav.success")}
            return@withLock
        }
        require(config.days in listOf(0,1,7) && config.password.length>=8) {"请设置至少 8 位备份密码"}
        require(config.keep in listOf(7,10,30))
        DavStore(config).test()
        val before=load()
        val raw=JSONObject().put("url",config.url).put("user",config.user).put("token",config.token)
            .put("folder",config.folder).put("password",config.password).put("days",config.days).put("keep",config.keep).toString()
        val sealed=Secrets.encrypt(raw,aad)
        val previous=jobs.getPendingJob(cloudJob)
        if(config.days==0)jobs.cancel(cloudJob)
        else check(jobs.schedule(JobInfo.Builder(cloudJob,ComponentName(ctx,DailyService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(config.days*86400000L)
            .setPersisted(true).build())==JobScheduler.RESULT_SUCCESS)
        try {
            device.persist {
                putString("dav",sealed)
                if(config.password!=before.password || config.keep!=before.keep)remove("dav.hash")
                if(config.url!=before.url || config.folder!=before.folder || config.user!=before.user)
                    remove("dav.last").remove("dav.auto").remove("dav.hash").remove("dav.success")
            }
        }catch(e:Exception){
            if(previous==null)jobs.cancel(cloudJob) else jobs.schedule(previous)
            throw e
        }
    }
    suspend fun backup(auto:Boolean)=cloudGate.withLock {
        if(!enabled)return@withLock
        try {
            val config=load()
            if(auto && config.days==0)return@withLock
            val remote=DavStore(config)
            var hash=""
            val data=Portable(db,ctx.filesDir).create(config.password){hash=it}
            val previous=prefs.getString("dav.auto","").orEmpty().lines().first()
            if(auto && previous.isNotEmpty() && hash==prefs.getString("dav.hash",null) && previous in remote.list()){
                device.persist {putString("dav.last",stamp()+" · 数据未变化，已跳过")}
                return@withLock
            }
            val name=remote.upload(data,auto)
            val keep=mutableListOf<String>()
            if(auto){
                val tracked=listOf(name)+prefs.getString("dav.auto","").orEmpty().lines().filter {it.isNotBlank()}
                keep.addAll(tracked.take(config.keep))
                for(file in tracked.drop(config.keep)){
                    if(runCatching {remote.removeAuto(file)}.isFailure)keep.add(file)
                }
            }
            device.persist {
                putString("dav.success",stamp())
                if(auto)putString("dav.hash",hash).putString("dav.auto",keep.joinToString("\n"))
                putString("dav.last",stamp()+" · 已备份并校验"+if(keep.size>config.keep)"，部分旧文件未清理" else "")
            }
        }catch(e:CancellationException){throw e}
        catch(e:Exception){
            device.persist {putString("dav.last",stamp()+" · 备份失败，请检查网络、权限和容量")}
            throw e
        }
    }
}
