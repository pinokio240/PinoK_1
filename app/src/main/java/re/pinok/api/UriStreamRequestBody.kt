package re.pinok.api

import android.content.ContentResolver
import android.net.Uri
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException

/**
 * #UPLOAD-STREAM (по мотивам Fenrir dev.ragnarok.fenrir.api.util.ProgressRequestBody):
 * стриминговый [RequestBody] прямо из ContentResolver Uri.
 *
 * Файл НИКОГДА не материализуется в кэш и не читается в память целиком:
 * поток открывается лениво в [writeTo] (на каждую попытку OkHttp — ретраи
 * корректны), данные идут в сеть чанками. В память проекта это пришло
 * вместо паттерна «copy content:// → temp File → asRequestBody».
 *
 * @param sizeBytes размер файла (OpenableColumns.SIZE из пикера); -1 →
 *        chunked transfer (OkHttp не шлёт Content-Length).
 */
class UriStreamRequestBody(
    private val resolver: ContentResolver,
    private val uri: Uri,
    private val mime: MediaType?,
    private val sizeBytes: Long = -1L,
    private val onProgress: ((written: Long, total: Long) -> Unit)? = null,
) : RequestBody() {

    override fun contentType(): MediaType? = mime

    override fun contentLength(): Long = sizeBytes

    @Throws(IOException::class)
    override fun writeTo(sink: BufferedSink) {
        val input = resolver.openInputStream(uri)
            ?: throw IOException("cannot open input stream for $uri")
        input.use { ins ->
            // #ATTACH-LENGTH-FIX: OkHttp полагается на то, что writeTo запишет РОВНО
            // contentLength() байт (заголовок Content-Length). Раньше поток писался
            // вручную по 8192 без сверки с sizeBytes — если провайдер отдал стрим
            // короче (лживая/устаревшая колонка OpenableColumns.SIZE, lazy-сервис)
            // closing multipart-boundary не дописывался и сервер ждал недостающие
            // байты → вечное зависание/таймаут прикрепления. Теперь пишем ровно
            // sizeBytes байт (счётчик + отсечка) и при недоборе бросаем IOException,
            // чтобы OkHttp корректно зафейлил (и ретраи отыграли).
            if (sizeBytes > 0) {
                // Пишем РОВНО sizeBytes байт (не больше, не меньше) через sink.
                // При недоборе — IOException, чтобы OkHttp корректно зафейлил
                // запрос вместо «зависшего» multipart с недописанным boundary.
                val buf = ByteArray(BUFFER_SIZE)
                var written = 0L
                while (written < sizeBytes) {
                    val want = kotlin.math.min(BUFFER_SIZE.toLong(), sizeBytes - written).toInt()
                    val r = ins.read(buf, 0, want)
                    if (r == -1) {
                        throw IOException("stream too short: wrote $written of $sizeBytes bytes for $uri")
                    }
                    sink.write(buf, 0, r)
                    written += r
                    onProgress?.invoke(written, sizeBytes)
                }
            } else {
                // sizeBytes неизвестен → chunked (OkHttp без Content-Length).
                val buf = ByteArray(BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val r = ins.read(buf)
                    if (r == -1) break
                    sink.write(buf, 0, r)
                    total += r
                }
                onProgress?.invoke(total, total)
            }
            sink.flush()
        }
    }

    private companion object {
        const val BUFFER_SIZE = 8192
    }
}
