package re.pinok.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import re.pinok.util.AppLog

/**
 * W30-3 #VIDEO-BG-PLAYER: шина между видео-экраном (VideoPlayerScreen) и
 * [VideoPlaybackService] — фоновое воспроизведение видео БЕЗ картинки
 * (только аудиодорожка) с медиа-уведомлением и кнопками прокрутки «±N сек»
 * на lock-screen (шаг N — SovaPrefs.videoSeekStepSec, настройка 5/10/15).
 *
 * Паттерн: audio PlayerService (Fix #138) владеет своим ExoPlayer'ом, но у видео
 * плеер живёт в Activity (VideoPlayerScreen создаёт/релизит инстанс сам) —
 * поэтому сервис берёт ССЫЛКУ на тот же инстанс через эту шину (один процесс).
 *
 * Контракт вызовов из VideoPlayerScreen (docs/W30-VIDEO-IM-PARITY-PLAN.md §2.4):
 *  - onPlayerReady(context, player, title, videoKey) — после создания/настройки ExoPlayer;
 *  - onBackgrounded(context) — Activity ушла в фон (onStop): если видео играет,
 *    поднимаем foreground-сервис (media3 рисует MediaStyle-уведомление);
 *  - onForegrounded() — Activity вернулась (onStart): foreground-уведомление
 *    больше не нужно, сервис гасим (не трогая воспроизведение);
 *  - onPlayerReleased() — плеер уничтожен: сбрасываем ссылку, гасим сервис.
 *
 * #VIDEO-BG-KEEP (2026-09-12, жалоба «фоновое видео не работает»): на ROM'ах с
 * агрессивной политикой активити («Не сохранять действия» и т.п.) система
 * УНИЧТОЖАЕТ MainActivity сразу после onStop — композиция видео-экрана
 * умирает, и прежний контракт «экран всегда релизит плеер» убивал
 * воспроизведение через ~200 мс после ухода в фон (logcat 2026-09-12 20:04:43:
 * onBackgrounded → VideoPlaybackService onCreate → dispose композиции →
 * onPlayerReleased → ExoPlayer Release → сервис onDestroy). Теперь у шины
 * ЖИЗНЕННЫЙ ЦИКЛ ВЛАДЕНИЯ:
 *  - экран (пере)присоединился: markScreenAttached + onPlayerReady;
 *  - dispose при активном приложении (back-навигация/смена экрана):
 *    onPlayerReleased — как прежде, полный teardown;
 *  - dispose при 0 активити (система убила активити в фоне):
 *    onScreenDetachedInBackground — плеер ЖИВЁТ и играет дальше, сервис держит
 *    MediaSession/уведомление; при возврате экран переиспользует инстанс
 *    через livePlayerFor(key видео) — бесшовно, без рестарта;
 *  - сервис при STATE_ENDED в фоне / свайпе задачи: stopSelf, а onDestroy
 *    релизит осиротевший плеер (releaseOrphanedPlayer, guard по screenAttached).
 *
 * NULL-ЯВНО: поля nullable, ВСЕ обращения через явные if-проверки локальных val.
 */
object VideoPlaybackBus {

    /** Ссылка на video-ExoPlayer (владение — жизненный цикл шины, см. класс-док). */
    @Volatile
    internal var playerRef: ExoPlayer? = null

    /** Заголовок для медиа-уведомления (название видео). */
    @Volatile
    internal var mediaTitle: String = "Видео"

    /**
     * #VIDEO-BG-KEEP: ключ видео (тот же, что PlaybackPositionStore.videoKey) —
     * идентификация инстанса при переиспользовании после пересоздания активити.
     */
    @Volatile
    internal var videoKey: String = ""

    // #GLOBAL-POSITION (2026-12-04): глобальная позиция воспроизведения —
    // переживает переключение fullscreen ↔ PiP ↔ фон. Оба плеера (VideoPlayerScreen
    // и VideoPipActivity) читают и пишут сюда. При смене режима новый плеер
    // seekTo(sharedPositionMs) вместо передачи через Intent extras.
    @Volatile
    var sharedPositionMs: Long = 0L

    @Volatile
    var sharedDurationMs: Long = 0L

    @Volatile
    var sharedIsPlaying: Boolean = false

    // #GLOBAL-POSITION (2026-12-07) #POS-KEY: ключ видео, которому принадлежит
    // shared*State. Безусловный restore глобальной позиции опасен: если играли
    // видео A (5:00), а открыли B — без ключа B перемотается на позицию A.
    // Restore использует shared* только при совпадении ключей.
    @Volatile
    var sharedPositionKey: String = ""

    @Volatile
    var sharedPositionTs: Long = 0L

    /** Обновить глобальную позицию (вызывается из active player — fullscreen или PiP). */
    fun updatePosition(pos: Long, dur: Long, playing: Boolean, key: String = "") {
        sharedPositionMs = pos
        sharedDurationMs = dur
        sharedIsPlaying = playing
        if (key.isNotBlank()) {
            sharedPositionKey = key
            sharedPositionTs = System.currentTimeMillis()
        }
    }

    /** #FOCUS-GUARD (2026-12-21): видео активно играет (передний план ИЛИ фон через
     *  VideoPlaybackService). Пока true — авто-возобновление музыки
     *  (мини-плеер, lock-screen, гарнитура) блокируется в PlayerConnection и
     *  PlayerService: у обоих плееров handleAudioFocus=true, перманентный
     *  AUDIOFOCUS_LOSS media3 не авторезюмит — музыка перманентно убила бы
     *  фоновое видео. playWhenReady=false (пауза, в т.ч. после фокус-лосса)
     *  → гвард НЕ мешает музыке. */
    fun isVideoActivelyPlaying(): Boolean {
        val p = playerRef
        return p != null && p.playWhenReady &&
            p.playbackState != androidx.media3.common.Player.STATE_IDLE &&
            p.playbackState != androidx.media3.common.Player.STATE_ENDED
    }

    /** #FOCUS-RESUME (2026-12-21): видео встало на паузу из-за ПЕРМАНЕНТНОГО
     *  AUDIOFOCUS_LOSS (audio focus захвачен музыкой/звонком/навигатором).
     *  true → при возврате приложения в foreground (ON_START) экран
     *  авторезюмит видео, если музыка не играет. Сбрасывается: любое
     *  возобновление, пользовательская пауза, пауза по другой причине,
     *  релиз плеера. */
    @Volatile
    var focusLostPaused: Boolean = false

    /** #VIDEO-BG-KEEP: жива ли сейчас композиция видео-экрана (экран-владелец). */
    @Volatile
    internal var screenAttached: Boolean = false

    /** #NOTIFY-PIP (2026-11-24): флаг — deep-link (push-тап) пришёл пока видео
     *  играло в fullscreen. VideoPlayerScreen.onDispose проверяет флаг и вместо
     *  release запускает VideoPipActivity (PiP). Сбрасывается после обработки. */
    @Volatile
    var pendingPipOnNavigate: Boolean = false

    /** #NOTIFY-PIP: URL/title/ownerId/videoId текущего видео — для запуска PiP
     *  из onDispose (когда VideoPlayerScope недоступен). Обновляется при
     *  onPlayerReady и setVideoMeta. */
    @Volatile
    internal var videoUrl: String = ""
    @Volatile
    internal var ownerId: Long = 0L
    @Volatile
    internal var videoId: Long = 0L
    @Volatile
    internal var playbackRate: Float = 1.0f
    // #LONGVIDEO-BUFFER: длительность видео (сек) — для выбора LoadControl в PiP.
    @Volatile
    internal var durationSec: Int = 0

    /** Application context (НЕ activity) — для интентов сервиса. */
    @Volatile
    private var appContext: Context? = null

    /** Сервис сейчас поднят (foreground) — чтобы не стартовать повторно. */
    @Volatile
    private var serviceRunning: Boolean = false

    fun onPlayerReady(context: Context, player: ExoPlayer, title: String, videoKey: String) {
        appContext = context.applicationContext
        // #VIDEO-BG-KEEP: подмена инстанса при живом старом (осиротевший фоновый
        // плеер + пользователь открыл ДРУГОЕ видео) — гасим сервис со старым
        // уведомлением и релизим старый плеер (паттерн onPlayerReleased:
        // stopService → release; media3-сессия переживает release плеера).
        val previous = playerRef
        if (previous != null && previous !== player) {
            val ctx = appContext
            if (serviceRunning && ctx != null) {
                ctx.stopService(Intent(ctx, VideoPlaybackService::class.java))
                serviceRunning = false
                AppLog.d("VideoPlaybackBus", "onPlayerReady: previous video service stopped")
            }
            try {
                previous.release()
                AppLog.i("VideoPlaybackBus", "onPlayerReady: previous player released")
            } catch (e: Exception) {
                AppLog.w("VideoPlaybackBus", "onPlayerReady: previous release failed: ${e.message}")
            }
        }
        // #FOCUS-FIX (2026-12-21): флаг фокус-лосс-паузы привязан к ИНСТАНСУ
        // плеера: подмена на ДРУГОЙ инстанс (или восстановление после
        // clearLivePlayer/release) — сброс, иначе новое видео могло бы
        // авторезюмиться при следующем ON_START, хотя его пауза не была
        // фокус-лоссом. Переиспользование ТОГО ЖЕ инстанса (livePlayerFor,
        // #VIDEO-BG-KEEP) — флаг сохраняется, авто-резюм после AUDIOFOCUS_LOSS
        // переживает пересоздание активити.
        if (previous == null || previous !== player) {
            focusLostPaused = false
        }
        playerRef = player
        mediaTitle = if (title.isBlank()) "Видео" else title
        this.videoKey = videoKey
        screenAttached = true
        AppLog.d("VideoPlaybackBus", "onPlayerReady: $title (key=$videoKey)")
    }

    /**
     * #VIDEO-BG-KEEP: живой плеер с тем же видео — для переиспользования
     * экраном после пересоздания активити. null — нет плеера или это другое
     * видео (тогда экран создаёт свой инстанс как прежде).
     */
    fun livePlayerFor(key: String): ExoPlayer? {
        val player = playerRef
        if (player == null) return null
        if (videoKey != key) return null
        return player
    }

    // P0.31 #VIDEO-BG-KEEP-FIX: очищает live player (при URL mismatch — старый плеер
    // с нерабочим okcdn URL освобождается, создаётся новый с правильным mp4 URL).
    fun clearLivePlayer(key: String) {
        if (videoKey == key) {
            playerRef?.release()
            playerRef = null
            videoKey = ""
        }
    }

    /**
     * #VIDEO-BG-KEEP: экран (пере)присоединился — синхронный вызов из
     * DisposableEffect, раньше любых жизненных событий. Защищает
     * [releaseOrphanedPlayer] от гонок при возврате приложения.
     */
    fun markScreenAttached() {
        screenAttached = true
    }

    /** #NOTIFY-PIP: сохранить метаданные видео для запуска PiP из onDispose. */
    fun setVideoMeta(url: String, title: String, ownerId: Long, videoId: Long, rate: Float, duration: Int = 0) {
        videoUrl = url
        mediaTitle = title
        this.ownerId = ownerId
        this.videoId = videoId
        playbackRate = rate
        durationSec = duration
    }

    /** #NOTIFY-PIP: deep-link пришёл — отметить что VideoPlayerScreen.onDispose
     *  должен запустить VideoPipActivity вместо release. */
    fun triggerPipOnNavigate() {
        val p = playerRef
        if (p != null && p.isPlaying && !re.pinok.ui.videoplayer.VideoPipActivity.isActive) {
            pendingPipOnNavigate = true
            AppLog.i("VideoPlaybackBus", "#NOTIFY-PIP: pendingPipOnNavigate=true (video playing, deep-link received)")
        }
    }

    /** #NOTIFY-PIP: consumes and clears the flag. Returns true if PiP should be launched. */
    fun consumePipOnNavigate(): Boolean {
        val v = pendingPipOnNavigate
        pendingPipOnNavigate = false
        return v
    }

    fun onBackgrounded(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val player = playerRef
        // Уведомление имеет смысл только когда есть ЧТО слушать (играющее видео).
        // #LOCK-PAUSE-STOP (2026-12-15): guard на playWhenReady (не isPlaying) —
        // buffering edge case: playWhenReady=true, isPlaying=false (STATE_BUFFERING)
        // → сервис стартует, MediaSession создаётся, lock-screen UI появляется.
        // Раньше isPlaying=false → сервис НЕ стартовал → звук без UI после добуферизации.
        // #STATE-IDLE-GUARD (2026-12-15): не стартуем сервис для STATE_IDLE —
        // playWhenReady=true но нет media item → сервис без звука без auto-cleanup.
        if (player != null && player.playWhenReady && player.playbackState != androidx.media3.common.Player.STATE_IDLE && !serviceRunning) {
            val intent = Intent(ctx, VideoPlaybackService::class.java)
            try {
                ContextCompat.startForegroundService(ctx, intent)
                serviceRunning = true
                AppLog.i("VideoPlaybackBus", "onBackgrounded: video continues in background (title=$mediaTitle)")
            } catch (e: Exception) {
                // startForegroundService может кинуть на некоторых ROM'ах при
                // запретах фоновых сервисов — честно логируем, не роняем UI.
                serviceRunning = false
                AppLog.w("VideoPlaybackBus", "startForegroundService failed: ${e.message}")
            }
        }
    }

    /**
     * #VIDEO-BG-TOGGLE (волна 39): немедленное применение выключенного тумблера
     * «Фоновое воспроизведение» (Настройки → Видео). Вызывается из SettingsScreen
     * при переводе тумблера в OFF, пока видео играет в фоне: гасим сервис
     * (уведомление/lock-screen плеер исчезают) и ставим плеер на паузу —
     * семантика «фоновое воспроизведение отключено». Плеер НЕ релизим: при
     * возврате в приложение экран переиспользует инстанс через [livePlayerFor].
     */
    fun disableBackgroundNow() {
        val ctx = appContext
        if (serviceRunning && ctx != null) {
            ctx.stopService(Intent(ctx, VideoPlaybackService::class.java))
        }
        serviceRunning = false
        val player = playerRef
        if (player != null) {
            try {
                player.pause()
                AppLog.i("VideoPlaybackBus", "#VIDEO-BG-TOGGLE: background playback disabled — player paused, service stopped")
            } catch (e: Exception) {
                AppLog.w("VideoPlaybackBus", "disableBackgroundNow: pause failed: ${e.message}")
            }
        }
    }

    fun onForegrounded() {
        val ctx = appContext
        if (serviceRunning && ctx != null) {
            ctx.stopService(Intent(ctx, VideoPlaybackService::class.java))
            serviceRunning = false
            AppLog.d("VideoPlaybackBus", "onForegrounded: background service stopped")
        }
    }

    fun onPlayerReleased() {
        val ctx = appContext
        if (serviceRunning && ctx != null) {
            ctx.stopService(Intent(ctx, VideoPlaybackService::class.java))
        }
        serviceRunning = false
        playerRef = null
        screenAttached = false
        focusLostPaused = false // #FOCUS-RESUME (2026-12-21): плеер умер — флаг не должен пережить релиз
        AppLog.d("VideoPlaybackBus", "onPlayerReleased: bus cleared")
    }

    /**
     * #VIDEO-BG-KEEP: экран уничтожен, пока приложение в фоне (система убила
     * активити — «Не сохранять действия»/агрессивный ROM; logcat 2026-09-12).
     * Плеер НЕ релизим: звук продолжается, сервис держит MediaSession и
     * уведомление. При возврате экран переиспользует инстанс через
     * [livePlayerFor] — воспроизведение не прерывается.
     */
    fun onScreenDetachedInBackground() {
        screenAttached = false
        AppLog.i(
            "VideoPlaybackBus",
            "onScreenDetachedInBackground: player keeps playing (title=$mediaTitle, key=$videoKey)",
        )
    }

    /**
     * #VIDEO-BG-KEEP: релиз осиротевшего плеера — сервис завершается
     * (STATE_ENDED в фоне, свайп задачи из recents) и экран не присоединён.
     * Возвращает true, если плеер был освобождён (для лога сервиса).
     */
    internal fun releaseOrphanedPlayer(): Boolean {
        if (screenAttached) return false
        val player = playerRef
        if (player == null) return false
        playerRef = null
        try {
            player.release()
            AppLog.i("VideoPlaybackBus", "releaseOrphanedPlayer: released (key=$videoKey)")
        } catch (e: Exception) {
            AppLog.w("VideoPlaybackBus", "releaseOrphanedPlayer: release failed: ${e.message}")
        }
        return true
    }

    /** Вызывается сервисом при собственном уничтожении (system kill и т.п.). */
    internal fun notifyServiceStopped() {
        serviceRunning = false
    }
}
