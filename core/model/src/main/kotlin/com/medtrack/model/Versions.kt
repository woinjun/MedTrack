package com.medtrack.model

fun githubRepository(input:String):String? {
    val slug=input.trim().removePrefix("https://github.com/").removeSuffix("/").removeSuffix(".git")
    val owner=slug.substringBefore('/')
    val project=slug.substringAfter('/',"")
    if(!owner.matches(Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}")) || owner.endsWith('-')) return null
    if(!project.matches(Regex("[A-Za-z0-9_.-]{1,100}")) || project in setOf(".","..")) return null
    return "$owner/$project"
}

fun updateStatus(samePackage:Boolean,sameCertificate:Boolean,installed:Long,candidate:Long)=when {
    !samePackage->"包名不同，无法覆盖当前应用。"
    !sameCertificate->"签名证书不同，请勿卸载旧版，先核对来源。"
    candidate<installed->"所选版本较旧。"
    candidate==installed->"版本号相同，无需更新。"
    else->"版本号更高，包名和签名证书一致。请核对发布页摘要，安装时由系统验签。"
}
