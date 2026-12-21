package re.pinok.ui.videoplayer

import androidx.compose.ui.graphics.Color

/**
 * #CTRL-COLOR (2026-12-21): цвет элементов управления видео-плеера
 * (значки, полоса прокрутки, время). Проблема: белый UI сливается со
 * светлыми кадрами видео — пользователь выбирает контрастный пресет.
 * "auto" возвращает null = вызывающий код использует прежний дефолт
 * (VK_WHITE), полная обратная совместимость.
 * НЕ применяется к: текстам панелей (название/описание), VK_GREEN
 * (состояние загрузки), состоянию лайка — только ИКОНКИ управления,
 * ВРЕМЯ и полоса прокрутки.
 */
object VideoControlsTheme {

    /** key/label/argb — argb null = прежний дефолт (белый). */
    data class Preset(val key: String, val label: String, val argb: Long?)

    val PRESETS: List<Preset> = listOf(
        Preset("auto", "Авто (белый)", null),
        Preset("black", "Чёрный", 0xFF1C1C1E),
        Preset("yellow", "Жёлтый", 0xFFFFD54F),
        Preset("orange", "Оранжевый", 0xFFFF9800),
        Preset("red", "Красный", 0xFFEF5350),
        Preset("green", "Зелёный", 0xFF66BB6A),
        Preset("cyan", "Голубой", 0xFF4DD0E1),
    )

    /** Пресет по ключу; неизвестный/пустой key = null (дефолт). */
    fun presetFor(key: String): Preset? = PRESETS.firstOrNull { it.key == key }

    /** Цвет пресета; null — использовать прежний дефолт вызывающего кода. */
    fun colorFor(key: String): Color? = presetFor(key)?.argb?.let { Color(it) }
}
