package com.medtrack.data

import android.util.Xml
import com.medtrack.database.newId
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

class DavSettings(val url:String="",val user:String="",val token:String="",val folder:String="/Medtrack/",
                  val password:String="",val days:Int=0,val keep:Int=10)

private val davHttp by lazy {
    OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .callTimeout(120,TimeUnit.SECONDS).readTimeout(45,TimeUnit.SECONDS).writeTimeout(45,TimeUnit.SECONDS).build()
}
private val filePattern=Regex("""Medtrack-(auto|manual)-\d{8}-\d{6}-[a-f0-9]{32}\.mtb""")
private val stamp=DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss",java.util.Locale.ROOT)

class DavStore(private val config:DavSettings,private val client:OkHttpClient) {
    constructor(config:DavSettings):this(config,davHttp)
    private val root:HttpUrl
    private val folder:HttpUrl
    init {
        val url=config.url.trim().toHttpUrlOrNull()
        require(url!=null && url.isHttps && url.username.isEmpty() && url.password.isEmpty() &&
            url.query==null && url.fragment==null) {"请填写完整的 HTTPS WebDAV 地址，不含账号、密码或查询参数"}
        require(config.user.isNotBlank() && ':' !in config.user && config.token.isNotBlank()) {"请填写用户名及授权码"}
        val parts=config.folder.trim('/').split("/")
        require(parts.all { it.isNotBlank() && it!="." && it!=".." && !it.contains('\\') && !it.contains('%') }) {"备份目录格式不正确"}
        root=if(url.encodedPath.endsWith("/"))url else url.newBuilder().addPathSegment("").build()
        folder=root.newBuilder().apply {parts.forEach {addPathSegment(it)};addPathSegment("")}.build()
    }

    private fun request(method:String,url:HttpUrl,bytes:ByteArray?=null,depth:String="1"):ByteArray {
        val body=when(method){
            "PROPFIND"->"""<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>""".toRequestBody("application/xml; charset=utf-8".toMediaType())
            "PUT"->requireNotNull(bytes).toRequestBody("application/octet-stream".toMediaType())
            else->null
        }
        val req=Request.Builder().url(url).header("Authorization",Credentials.basic(config.user,config.token,Charsets.UTF_8))
            .apply {
                if(method=="PROPFIND")header("Depth",depth)
                if(method=="PUT")header("If-None-Match","*")
            }.method(method,body).build()
        client.newCall(req).execute().use {res->
            if(method=="DELETE" && res.code==404)return byteArrayOf()
            if(method=="MKCOL" && res.code==405)return byteArrayOf()
            if(res.code==404)throw NoDirectory()
            require(res.isSuccessful && (method!="PROPFIND" || res.code==207)) {
                when(res.code){
                    401,403->"请检查 WebDAV 用户名、授权码和目录权限"
                    507->"WebDAV 空间不足"
                    in 300..399->"请直接填写最终 HTTPS 地址，不支持重定向"
                    else->"WebDAV 请求失败（HTTP "+res.code+"），请核对服务地址与权限"
                }
            }
            return when(method){
                "PROPFIND","GET"->checkNotNull(res.body).byteStream().limited(if(method=="GET")33*1024*1024 else 2*1024*1024)
                else->byteArrayOf()
            }
        }
    }
    private class NoDirectory:IOException()
    private fun path(name:String):HttpUrl {
        require(filePattern.matches(name)) {"备份文件名无效"}
        return folder.newBuilder().addPathSegment(name).build()
    }

    fun test(){
        try {request("PROPFIND",root,depth="0")}catch(_:NoDirectory){throw IllegalArgumentException("WebDAV 服务地址不存在")}
    }

    fun list():List<String>{
        val xml=try {request("PROPFIND",folder)}catch(_:NoDirectory){return emptyList()}
        val parser=Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true)
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false)
        parser.setInput(xml.inputStream(),"UTF-8")
        val names=mutableSetOf<String>()
        while(parser.next()!=XmlPullParser.END_DOCUMENT){
            if(parser.eventType==XmlPullParser.START_TAG && parser.namespace=="DAV:" && parser.name=="href"){
                // Use only the validated basename. Never send credentials to an address from the response.
                val name=parser.nextText().trim().substringAfterLast("/")
                if(filePattern.matches(name))names.add(name)
            }
        }
        return names.sortedByDescending {it.substringAfter("Medtrack-").substringAfter("-")}
    }

    fun upload(bytes:ByteArray,auto:Boolean):String {
        val name="Medtrack-"+(if(auto)"auto-" else "manual-")+LocalDateTime.now().format(stamp)+"-"+newId().replace("-","")+".mtb"
        var dir=root
        for(part in config.folder.trim('/').split("/")){
            dir=dir.newBuilder().addPathSegment(part).addPathSegment("").build()
            try {request("PROPFIND",dir,depth="0")}catch(_:NoDirectory){request("MKCOL",dir)}
        }
        request("PUT",path(name),bytes)
        require(download(name).contentEquals(bytes)) {"云端文件校验失败，旧备份已保留"}
        return name
    }
    fun download(name:String)=request("GET",path(name))
    internal fun removeAuto(name:String) {
        require(name.startsWith("Medtrack-auto-"))
        request("DELETE",path(name))
    }
}
