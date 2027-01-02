package com.medtrack.data

import android.app.*
import android.app.job.*
import android.content.*
import android.net.Uri
import androidx.core.net.toUri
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
    val auto get()=prefs.contains("tree")
    fun upgradePassword():String{
        val aad="medtrack:upgrade"
        val wrapped=prefs.getString("upgrade-password",null)
        if(wrapped!=null)return Secrets.decrypt(wrapped,aad)
        val password=newId()+newId()
        val value=Secrets.encrypt(password,aad)
        persist {putString("upgrade-password",value)}
        return password
    }

    suspend fun checkpoint(db:MedTrackDatabase,version:String,replace:Boolean=false)=withContext(Dispatchers.IO){
        require(version.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+")))
        val file=java.io.File(ctx.filesDir,"upgrade-"+version+".mtb")
        if(!replace && file.isFile)return@withContext
        val vault=Portable(db,ctx.filesDir)
        val password=upgradePassword()
        val raw=vault.create(password)
        val tmp=java.io.File.createTempFile("upgrade-",".tmp",ctx.filesDir)
        try {
            tmp.outputStream().use {it.write(raw);it.fd.sync()}
            tmp.inputStream().use {vault.preview(it,password)}
            java.nio.file.Files.move(tmp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {tmp.delete()}
    }

    fun retireLegacyOptions() {
        if(prefs.contains("hash") || prefs.contains("alerts")){
            persist {remove("hash").remove("salt").remove("bio").remove("delay").remove("alerts").remove("report")}
            if(!auto) ctx.getSystemService(JobScheduler::class.java).cancel(601)
        }
    }
    private fun schedule() {
        val jobs=ctx.getSystemService(JobScheduler::class.java)
        if(!auto) jobs.cancel(601)
        else check(jobs.schedule(JobInfo.Builder(601,ComponentName(ctx,DailyService::class.java))
            .setPeriodic(86400000L).setPersisted(true).build())==JobScheduler.RESULT_SUCCESS)
    }
    fun configure(uri:Uri?,password:String) {
        val previous=prefs.getString("tree",null)
        persist {
            remove("daily.hash")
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
            ctx.contentResolver.releasePersistableUriPermission(previous.toUri(),Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        schedule()
    }
    suspend fun daily(db:MedTrackDatabase) {
        val destination=prefs.getString("tree",null)?:return
        val uri=destination.toUri()
        val password=Secrets.decrypt(requireNotNull(prefs.getString("protected",null)),"medtrack:auto-backup")
        var hash=""
        val bytes=Portable(db,ctx.filesDir).create(password){hash=it}
        val r=ctx.contentResolver
        val previous=prefs.getString("copies","").orEmpty().lines().filter {it.isNotBlank()}
        val digest=java.security.MessageDigest.getInstance("SHA-256")
        if(previous.isNotEmpty() && hash==prefs.getString("daily.hash",null) &&
            runCatching {r.openInputStream(previous.first().toUri())?.use {input->
                val block=ByteArray(65536)
                while(true){val n=input.read(block);if(n<0)break;digest.update(block,0,n)}
                digest.digest().joinToString(""){"%02x".format(it)}==prefs.getString("daily.check",null)
            }==true}.getOrDefault(false)){
            persist {putString("last","无变化，已跳过 · "+LocalDate.now())}
            return
        }
        val parent=DocumentsContract.buildDocumentUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri))
        val target=checkNotNull(DocumentsContract.createDocument(r,parent,"application/octet-stream","MedTrack-"+LocalDate.now()+"-"+newId().take(6)+".mtb"))
        checkNotNull(r.openOutputStream(target)).use {it.write(bytes)}
        checkNotNull(r.openInputStream(target)).use {check(it.limited(bytes.size).contentEquals(bytes))}
        if(destination!=prefs.getString("tree",null)) return
        val entries=(listOf(target.toString())+previous).distinct()
        persist {putString("daily.check",digest.digest(bytes).joinToString(""){"%02x".format(it)}).putString("daily.hash",hash).putString("copies",entries.take(7).joinToString("\n")).putString("last","已完成 "+LocalDate.now())}
        entries.drop(7).forEach {runCatching {DocumentsContract.deleteDocument(r,it.toUri())}}
    }
}

@AndroidEntryPoint
class DailyService:JobService() {
    @Inject lateinit var db:MedTrackDatabase
    private val tasks=java.util.concurrent.ConcurrentHashMap<Int,Job>()
    override fun onStartJob(params:JobParameters):Boolean {
        val job=CoroutineScope(Dispatchers.IO).launch(start=CoroutineStart.LAZY) {
            val protection=Protection(this@DailyService)
            var retry=false
            try {
                if(params.jobId==cloudJob)CloudBackup(protection,db).backup(true)
                else if(protection.auto) protection.daily(db)
            } catch(e:CancellationException) {throw e}
            catch(_:Exception) {
                if(params.jobId!=cloudJob)protection.persist {putString("last","未完成，请检查备份目录、容量和权限")}
                retry=true
            }
            if(tasks.remove(params.jobId,coroutineContext.job))jobFinished(params,retry)
        }
        tasks.put(params.jobId,job)?.cancel()
        job.start()
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {tasks.remove(params.jobId)?.cancel();return true}
}
