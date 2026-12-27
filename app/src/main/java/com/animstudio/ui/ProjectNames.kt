package com.animstudio.ui

internal object ProjectNames {
    fun clean(name: String): String {
        val s = name.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "_").take(40).trim()
        return if (s.isBlank()) "animacao" else s
    }
}
