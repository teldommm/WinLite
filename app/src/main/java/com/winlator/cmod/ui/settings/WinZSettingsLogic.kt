package com.winlator.cmod.ui.settings

import com.winlator.cmod.core.EnvVars

internal enum class DxvkAsyncMode { NONE, ASYNC, GPL_ASYNC }

internal fun dxvkAsyncMode(version: String): DxvkAsyncMode = when {
    version.contains("gplasync", ignoreCase = true) -> DxvkAsyncMode.GPL_ASYNC
    version.contains("async", ignoreCase = true) -> DxvkAsyncMode.ASYNC
    else -> DxvkAsyncMode.NONE
}

internal fun envValue(raw: String, key: String): String? =
    EnvVars(raw).let { if (it.has(key)) it.get(key) else null }

internal fun envPut(raw: String, key: String, value: String?): String {
    val environment = EnvVars(raw)
    if (value.isNullOrBlank()) environment.remove(key) else environment.put(key, value)
    return environment.toString()
}

internal fun isTurnipDriver(version: String): Boolean {
    val value = version.lowercase()
    return value.contains("turnip") || value.startsWith("tu-") || value.startsWith("mesa-turnip")
}
