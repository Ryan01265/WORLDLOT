package com.example.core.i18n

enum class AppLanguage(val code: String, val nativeLabel: String) {
    ITALIAN("it", "Italiano"),
    ENGLISH("en", "English");

    companion object {
        val DEFAULT = ITALIAN

        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: DEFAULT
    }
}
