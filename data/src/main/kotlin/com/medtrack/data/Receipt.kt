package com.medtrack.data

import com.medtrack.database.Voucher
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

fun copyProof(input:InputStream,out:OutputStream?):String {
    val md=MessageDigest.getInstance("SHA-256")
    val buf=ByteArray(16384)
    var size=0L
    while(true) {
        val n=input.read(buf)
        if(n<0) break
        size+=n
        require(size<=20L*1024*1024) {"单个凭证不能超过 20 MB"}
        out?.write(buf,0,n)
        md.update(buf,0,n)
    }
    require(size>0) {"凭证文件为空"}
    return md.digest().joinToString("") {"%02x".format(it)}
}

fun Voucher.verifyProof(file:File) {
    require(file.isFile && file.length()==bytes && file.inputStream().use {copyProof(it,null)}==digest) {
        "凭证缺失或内容已变化，请检查文件"
    }
}
