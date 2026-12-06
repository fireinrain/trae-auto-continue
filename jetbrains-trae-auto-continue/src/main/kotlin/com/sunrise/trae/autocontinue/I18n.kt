package com.sunrise.trae.autocontinue

import java.util.Locale

object I18n {
    private fun isZh(): Boolean {
        return try {
            val locale = Locale.getDefault()
            val lang = (locale.language ?: "").lowercase(Locale.ROOT)
            val country = (locale.country ?: "").lowercase(Locale.ROOT)
            lang.startsWith("zh") || country.contains("cn") || country.contains("tw") || country.contains("hk")
        } catch (_: Throwable) {
            false
        }
    }

    fun t(en: String, zh: String): String = if (isZh()) zh else en
}
