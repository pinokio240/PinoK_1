package re.pinok.media

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import re.pinok.util.AppLog
import java.io.IOException

/**
 * #CLIP-BYTES-DIAGNOSTIC (2026-10-09): диагностика okcdn `&bytes=` для DASH-клипов.
 *
 * Web-плеер VK для on-demand DASH-сегментов okcdn добавляет query-параметр
 * `&bytes=start-end` в URL (сервер отвечает 200, не 206). Стандартный ExoPlayer
 * шлёт HTTP `Range: bytes=` в заголовке. Эта обёртка преобразует ЗАКРЫТЫЙ
 * диапазон (DataSpec.position + length) в `&bytes=start-end` ТОЛЬКО для
 * сегментов okcdn, и логирует каждый такой запрос для диагностики.
 */
class OkCdnQueryRangeDataSource(
    private val base: DataSource,
    private val logTag: String = "ClipBytes",
) : DataSource {

    override fun addTransferListener(transferListener: TransferListener) {
        base.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uriStr = dataSpec.uri.toString()
        val host = dataSpec.uri.host ?: ""
        val q = dataSpecQuery(uriStr)
        val ct = q?.let { Regex("(?:^|&)ct=(\\d+)").find(it)?.groupValues?.get(1) }
        val hasScl = q?.contains("scl=") ?: false
        val path = dataSpec.uri.path ?: ""
        val segment = isOkCdnSegment(host, uriStr)
        val closedRange = dataSpec.length > 0

        AppLog.d(logTag,
            "open: host=$host seg=$segment ct=$ct scl=$hasScl path=$path closed=$closedRange " +
                "pos=${dataSpec.position} len=${dataSpec.length} u=${shortUri(uriStr)}")

        if (segment && closedRange) {
            val start = dataSpec.position
            val end = dataSpec.position + dataSpec.length - 1
            val newUri = appendBytesParam(uriStr, start, end)
            val spec = dataSpec.buildUpon()
                .setUri(Uri.parse(newUri))
                .setPosition(0)
                .build()
            AppLog.d(logTag, "  → bytes=$start-$end (closed) for u=${shortUri(newUri)}")
            // #RANGE-VALID (2026-12-22): после open валидируем ответ на закрытый
            // `&bytes=start-end` (см. validateRangeResponse). Passthrough не трогаем —
            // обработку offset/пропуска байт делает базовый DataSource (как раньше).
            val opened = base.open(spec)
            validateRangeResponse(start, dataSpec.length)
            return opened
        }

        AppLog.d(logTag, "  → passthrough (seg=$segment closed=$closedRange)")
        return base.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        base.read(buffer, offset, length)

    override fun getUri(): Uri = base.uri ?: Uri.EMPTY

    override fun close() = base.close()

    // #RANGE-VALID (2026-12-22): regex Content-Range — порт xgplayer net/helper.js:93
    // (`^bytes\s+(\d+)-(\d+)\/(?:\d+|\*)$`, case-insensitive).
    private val contentRangeRegex =
        Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)

    /**
     * #RANGE-VALID (2026-12-22): валидация ответа на закрытый `&bytes=start-end`,
     * порт семантики xgplayer net/helper.js (parseContentRange helper.js:91-99,
     * getRangeResponseMismatchReason helper.js:57-82, abort-non-206 fetch.js:559-564).
     *
     * Требовать HTTP 206 для этого пути НЕЛЬЗЯ: okcdn на `&bytes=start-end`
     * отвечает 200 без Content-Range (задокументировано в #CLIP-BYTES-DIAGNOSTIC
     * выше), жёсткая 206-проверка сломала бы весь путь okcdn-сегментов.
     * Обёртка проверяет то, что ей доступно:
     * 1. Если сервер прислал Content-Range (partial-ответ по Range-заголовку):
     *    regex `^bytes (\d+)-(\d+)/(\d+|\*)$`; first != запрошенный start ИЛИ
     *    last < first → IOException — retry-механизмы плеера подхватят.
     * 2. Content-Length != last-first+1 → IOException (helper.js:73-79,
     *    «content-length does not match content-range»).
     * 3. Запрошенный end за концом файла (сервер отрезал по total, last ==
     *    total-1) — НЕ ошибка: Content-Length совпадает с last-first+1.
     * 4. Тело больше запрошенного диапазона (Content-Length > length) — сервер
     *    проигнорировал `&bytes=` и отдал файл с нуля; при position=0 плеер
     *    получил бы чужие байты как данные с start → IOException (аналог проверки
     *    «range request must return 206» из xgplayer fetch.js:559-564).
     * Неразбираемый Content-Range пропускается без ошибки (как parseContentRange
     * → null в xgplayer). Unbounded/passthrough-запросы не валидируются.
     */
    private fun validateRangeResponse(requestedStart: Long, requestedLength: Long) {
        val http = base as? HttpDataSource ?: return
        val headers = http.responseHeaders
        var contentRange: String? = null
        var contentLengthHeader: Long? = null
        for ((name, values) in headers) {
            when (name.lowercase()) {
                "content-range" -> contentRange = values.firstOrNull()
                "content-length" -> contentLengthHeader = values.firstOrNull()?.toLongOrNull()
            }
        }
        if (contentRange == null) {
            // 200 без Content-Range — штатный ответ okcdn на `&bytes=` (см.
            // #CLIP-BYTES-DIAGNOSTIC). Доступная проверка: тело не должно быть
            // больше запрошенного диапазона.
            val len = contentLengthHeader
            if (len != null && len > requestedLength) {
                AppLog.w(logTag, "#RANGE-VALID: Content-Length=$len > запрошенных $requestedLength — &bytes= проигнорирован")
                throw IOException(
                    "#RANGE-VALID: сервер прислал $len байт вместо запрошенных $requestedLength — &bytes= проигнорирован")
            }
            return
        }
        val m = contentRangeRegex.matchEntire(contentRange.trim())
        if (m == null) {
            AppLog.w(logTag, "#RANGE-VALID: неразбираемый Content-Range: $contentRange — проверка пропущена")
            return
        }
        val first = m.groupValues[1].toLong()
        val last = m.groupValues[2].toLong()
        if (first != requestedStart) {
            AppLog.w(logTag, "#RANGE-VALID: Content-Range start $first != запрошенного $requestedStart")
            throw IOException(
                "#RANGE-VALID: Content-Range \"$contentRange\": start $first != запрошенный $requestedStart")
        }
        if (last < first) {
            AppLog.w(logTag, "#RANGE-VALID: Content-Range last $last < first $first")
            throw IOException(
                "#RANGE-VALID: Content-Range \"$contentRange\": last $last < first $first")
        }
        val len = contentLengthHeader
        if (len != null && len != last - first + 1) {
            AppLog.w(logTag, "#RANGE-VALID: Content-Length=$len != last-first+1=${last - first + 1}")
            throw IOException(
                "#RANGE-VALID: Content-Length $len != last-first+1=${last - first + 1}")
        }
    }

    /** true если это on-demand DASH-сегмент okcdn (не превью/не манифест). */
    private fun isOkCdnSegment(host: String, uriStr: String): Boolean {
        val okCdnHost = host.endsWith("okcdn.ru") || host.endsWith("vkuser.net")
        if (!okCdnHost) return false
        val q = dataSpecQuery(uriStr) ?: return false
        // #CLIP-SCL (2026-10-10): фильтр `scl=` убран — scl= встречается и у
        // полноценных on-demand DASH-сегментов (VK использует их как обычные
        // потоки). Если оставить отброс, такие клипы получают passthrough без
        // &bytes= и зависают (первый кадр не появляется).
        val ct = Regex("(?:^|&)ct=(\\d+)").find(q)?.groupValues?.get(1) ?: return false
        return ct in setOf("11", "12", "22", "32")
    }

    private fun dataSpecQuery(uriStr: String): String? = Uri.parse(uriStr).query

    /** Дописывает &bytes=start-end в конец query (после sig; sig не покрывает bytes). */
    private fun appendBytesParam(uriStr: String, start: Long, end: Long): String {
        val sep = if (uriStr.contains('?')) "&" else "?"
        return "$uriStr${sep}bytes=$start-$end"
    }

    /** Укорачивает URL для лога (host + первые 80 символов query). */
    private fun shortUri(uriStr: String): String {
        val u = Uri.parse(uriStr)
        val q = u.query ?: ""
        return "${u.host}/?${q.take(80)}…"
    }
}