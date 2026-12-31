package com.medtrack.app

import com.medtrack.data.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=android.app.Application::class)
class DavTest {
    private val config=DavSettings("https://dav.invalid/files","test","sample","/Medtrack/测试/")
    @Test fun pathsAndVerification(){
        val files=mutableMapOf<String,ByteArray>()
        val folders=mutableSetOf("/files/")
        var corrupt=false
        val client=OkHttpClient.Builder().addInterceptor {chain->
            val req=chain.request()
            assertEquals("dav.invalid",req.url.host)
            assertNotNull(req.header("Authorization"))
            val path=req.url.encodedPath
            val name=path.substringAfterLast("/")
            var code=200
            var result=byteArrayOf()
            when(req.method){
                "PROPFIND"->{
                    code=if(path in folders)207 else 404
                    result=("<d:multistatus xmlns:d='DAV:'>"+(files.keys+"unrelated.mtb").joinToString("") {
                        "<d:response><d:href>"+path+it+"</d:href></d:response>"
                    }+"</d:multistatus>").toByteArray()
                }
                "MKCOL"->{folders.add(path);code=201}
                "PUT"->{
                    assertEquals("*",req.header("If-None-Match"))
                    val buffer=Buffer()
                    req.body!!.writeTo(buffer)
                    files[name]=buffer.readByteArray()
                    code=201
                }
                "GET"->result=if(corrupt)byteArrayOf() else files.getValue(name)
                else->fail()
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("test").body(result.toResponseBody()).build()
        }.build()
        val remote=DavStore(config,client)
        remote.test()
        assertTrue(remote.list().isEmpty())
        val data=byteArrayOf(5,3,9)
        val id=remote.upload(data,false)
        assertEquals(listOf(id),remote.list())
        assertArrayEquals(data,remote.download(id))
        assertTrue(folders.contains("/files/Medtrack/%E6%B5%8B%E8%AF%95/"))
        corrupt=true
        assertTrue(runCatching {remote.upload(data,true)}.isFailure)
        assertTrue(files.containsKey(id))
        assertTrue(runCatching {remote.download("../"+id)}.isFailure)
    }
    @Test fun invalidEndpoints(){
        listOf("http://dav.invalid","https://user:pwd@dav.invalid","https://dav.invalid/?auth=x").forEach {
            assertTrue(runCatching {DavStore(DavSettings(it,"test","test"))}.isFailure)
        }
        assertTrue(runCatching {DavStore(DavSettings(config.url,"test","test","../other"))}.isFailure)
    }
}
