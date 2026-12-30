package com.medtrack.feature.main

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import java.time.Instant

// Only event codes, route templates and exception types. Never store input, URLs or exception messages.
internal object Diagnostics {
    private fun prefs(ctx:Context)=ctx.getSharedPreferences("diagnostics",Context.MODE_PRIVATE)

    @Synchronized fun record(ctx:Context,event:String,error:Throwable?=null){
        val types=generateSequence(error){it.cause}.take(4).joinToString(" > "){it.javaClass.simpleName}
        val location=error?.stackTrace?.firstOrNull {it.className.startsWith("com.medtrack.")}?.let {
            " "+it.fileName+":"+it.lineNumber
        }.orEmpty()
        val line=(Instant.now().toString()+" "+event+" "+types+location).trimEnd()
        val log=prefs(ctx)
        val recent=log.getString("recent","").orEmpty().lines().takeLast(99)+line
        log.edit {putString("recent",recent.joinToString("\n"))}
    }

    fun report(ctx:Context,version:String)=
        "Medtrack "+version+" / Android API "+Build.VERSION.SDK_INT+"\n"+prefs(ctx).getString("recent","")
}
