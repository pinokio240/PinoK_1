// File: media/VideoPlayerConfig.kt
package re.pinok.media

import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter

/**
 * #VIDEO-NET (2026-10-02): единый конфиг буферизации для ВСЕХ видео-ExoPlayer
 * (полноэкранный плеер, клипы, «кружки», истории-видео, PiP, фоновое видео
 * через VideoPlaybackBus).
 *
 * По образцу аудио PlayerService (DefaultLoadControl 30s/120s/2.5s/5s), но с
 * учётом специфики видео:
 *  - видео-потоки тяжелее аудио → буфер считаем по ВРЕМЕНИ, а не по байтам
 *    (setPrioritizeTimeOverSizeThresholds(true) на слабой сети);
 *  - back buffer для перемотки назад при скачках (retainBackBufferFromKeyframe=false);
 *  - на мобильной сети (не Wi-Fi) — более щадящий буфер: реже обрывы и быстрее
 *    возобновление после ребуферинга.
 *
 * НЕ трогаем аудио PlayerService/PlayerConnection — там свои значения буфера.
 */
object VideoPlayerConfig {

    // ── Wi-Fi / Ethernet (стабильная сеть) ──
    private const val BUFFER_MIN_MS_WIFI = 8_000
    private const val BUFFER_MAX_MS_WIFI = 40_000

    // #LONGVIDEO-BUFFER (2026-12-02): для длинных видео (>30мин) увеличиваем
    // maxBuffer до 90s на Wi-Fi и 120s на мобильной — больше места для
    // восстановления после сетевых скачков, меньше ребуферингов на 1-5ч контенте.
    private const val BUFFER_MAX_MS_WIFI_LONG = 90_000
    private const val BUFFER_MAX_MS_MOBILE_LONG = 120_000

    // ── Мобильная / оффлайн / нестабильная сеть (более щадящий) ──
    private const val BUFFER_MIN_MS_MOBILE = 12_000
    private const val BUFFER_MAX_MS_MOBILE = 60_000

    // Общие для всех: скорость возобновления после паузы и после ребуферинга.
    private const val BUFFER_FOR_PLAYBACK_MS = 2_500
    private const val BUFFER_FOR_REBUFFER_MS = 5_000

    // Back buffer: сколько млс хранить ПЕРЕД текущей позицией (для перемотки
    // назад при скачках на слабой сети). retainBackBufferFromKeyframe=false —
    // держим ровно [BACK_BUFFER_MS], не до ближайшего keyframe.
    private const val BACK_BUFFER_MS = 30_000

    // Wake mode для ФОНОВОГО воспроизведения сетевого видео: NETWORK держит CPU
    // активным для докачки, чтобы плеер не засыпал при погашенном экране.
    const val WAKE_MODE_NETWORK: Int = C.WAKE_MODE_NETWORK

    /** True, если текущая сеть стабильная (Wi-Fi/Ethernet). Паттерн как в
     *  PlayerConnection.isOnWifiForPrecache(). */
    fun isOnWifi(): Boolean {
        return try {
            val type = re.pinok.SovaApp.getOrNull()?.networkObserver?.connectionType() ?: return false
            type == "Wi-Fi" || type == "Ethernet"
        } catch (_: Exception) { false }
    }

    /**
     * DefaultLoadControl для видео-ExoPlayer. Выбирает буфер под текущую сеть:
     * на Wi-Fi — 8s/40s, на мобильной — 12s/60s (реже обрывы, быстрее
     * возобновление после ребуферинга).
     *
     * #LONGVIDEO-BUFFER (2026-12-02): для длинных видео (>30мин) — увеличенный
     * maxBuffer (90s Wi-Fi / 120s mobile). Передай isLongContent=true когда
     * видео длиннее 30 минут — меньше ребуферингов на 1-5ч контенте.
     */
    fun defaultLoadControl(isOnWifi: Boolean, isLongContent: Boolean = false): DefaultLoadControl {
        val maxBuffer = if (isLongContent) {
            if (isOnWifi) BUFFER_MAX_MS_WIFI_LONG else BUFFER_MAX_MS_MOBILE_LONG
        } else {
            if (isOnWifi) BUFFER_MAX_MS_WIFI else BUFFER_MAX_MS_MOBILE
        }
        val minBuffer = if (isOnWifi) BUFFER_MIN_MS_WIFI else BUFFER_MIN_MS_MOBILE
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBuffer, maxBuffer,
                BUFFER_FOR_PLAYBACK_MS, BUFFER_FOR_REBUFFER_MS,
            )
            .setBackBuffer(BACK_BUFFER_MS, /* retainBackBufferFromKeyframe = */ false)
            .setPrioritizeTimeOverSizeThresholds(!isOnWifi)
            .build()
    }

    /** Шорткат: буфер под ТЕКУЩУЮ сеть (определяется автоматически). */
    fun defaultLoadControl(): DefaultLoadControl = defaultLoadControl(isOnWifi = isOnWifi())

    /** #LONGVIDEO-BUFFER: буфер для длинного видео (>30мин). */
    fun defaultLoadControlLongContent(): DefaultLoadControl =
        defaultLoadControl(isOnWifi = isOnWifi(), isLongContent = true)

    // #VIDEO-JITTER-DIAG (2026-12-04): общий DefaultBandwidthMeter для ГЛАВНОГО
    // плеера видео. Создаётся один раз на всё приложение и переживает
    // пересоздания ExoPlayer (retryWithFreshUrl / приход OK-метаданных / HTTP 400
    // fallback). Без общего метра каждое пересоздание плеера создавало бы НОВЫЙ
    // DefaultBandwidthMeter с оценкой ~1 Мбит/с — качество «проваливалось» бы вниз
    // и затем медленно ползло вверх, что выглядит как постоянные «скачки качества
    // и скорости» даже на стабильном Wi-Fi.
    //
    // NULL-политика: SovaApp.get() не может вернуть null после onCreate() — плеер
    // без инициализированного app всё равно не создаётся, поэтому конкретный
    // app-контекст здесь гарантирован.
    @Volatile
    private var sharedBandwidthMeterRef: DefaultBandwidthMeter? = null

    /** Один общий видео-DefaultBandwidthMeter (стабильные оценки между плеерами). */
    fun sharedVideoBandwidthMeter(): DefaultBandwidthMeter {
        sharedBandwidthMeterRef?.let { return it }
        synchronized(this) {
            sharedBandwidthMeterRef?.let { return it }
            // SovaApp.get() доступен только после onCreate() — плеер без app
            // всё равно не создаётся, поэтому здесь он не может быть null.
            val app = re.pinok.SovaApp.get()
            val meter = DefaultBandwidthMeter.Builder(app).build()
            sharedBandwidthMeterRef = meter
            return meter
        }
    }
}