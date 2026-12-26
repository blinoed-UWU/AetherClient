package dev.aetherclient.launcher.core.i18n

object LauncherStrings {
    fun isEnglish(language: String): Boolean = language.equals("EN", ignoreCase = true)

    fun tr(isEn: Boolean, ru: String, en: String): String = if (isEn) en else ru

    fun tr(language: String, ru: String, en: String): String =
        if (isEnglish(language)) en else ru

    /**
     * Proper Russian pluralization rules:
     * - 1, 21, 31... -> [one]
     * - 2..4, 22..24... -> [few]
     * - 0, 5..20, 25..30... -> [many]
     */
    fun pluralRu(count: Int, one: String, few: String, many: String): String {
        val abs = kotlin.math.abs(count)
        val mod100 = abs % 100
        val mod10 = abs % 10
        return when {
            mod100 in 11..19 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    fun formatModulesCount(count: Int, isEn: Boolean): String = if (isEn) {
        if (count == 1) "1 module" else "$count modules"
    } else {
        "$count ${pluralRu(count, "модуль", "модуля", "модулей")}"
    }

    fun formatModsCount(count: Int, isEn: Boolean): String = if (isEn) {
        if (count == 1) "1 mod" else "$count mods"
    } else {
        "$count ${pluralRu(count, "мод", "мода", "модов")}"
    }

    fun formatInstancesCount(count: Int, isEn: Boolean): String = if (isEn) {
        if (count == 1) "1 instance" else "$count instances"
    } else {
        "$count ${pluralRu(count, "сборка", "сборки", "сборок")}"
    }

    fun formatDuration(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val h = clamped / 3600
        val m = (clamped % 3600) / 60
        val s = clamped % 60
        return if (h > 0) {
            String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(java.util.Locale.ROOT, "%02d:%02d", m, s)
        }
    }

    fun categoryLabel(categoryKey: String, isEn: Boolean): String = when (categoryKey.uppercase()) {
        "VISUAL" -> tr(isEn, "Визуалы", "Visual")
        "HUD" -> "HUD"
        "PLAYER" -> tr(isEn, "Игрок", "Player")
        "WORLD" -> tr(isEn, "Мир", "World")
        "UTILITY" -> tr(isEn, "Утилиты", "Utility")
        "CLIENT" -> tr(isEn, "Клиент", "Client")
        else -> categoryKey
    }
}
