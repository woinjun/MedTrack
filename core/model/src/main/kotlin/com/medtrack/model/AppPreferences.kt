package com.medtrack.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }
data class AppPreferences(val spaceName: String = "我的业务空间", val theme: ThemeMode = ThemeMode.SYSTEM)

/** Validates configuration at the repository boundary, including non-UI callers. */
fun AppPreferences.validated(): AppPreferences {
    val normalized = spaceName.trim()
    require(normalized.isNotEmpty()) { "请输入业务空间名称" }
    require(normalized.length <= 40) { "业务空间名称最多 40 个字符" }
    return copy(spaceName = normalized)
}
