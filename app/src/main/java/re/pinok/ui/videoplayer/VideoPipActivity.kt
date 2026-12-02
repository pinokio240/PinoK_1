// File: ui/videoplayer/VideoPipActivity.kt
package re.pinok.ui.videoplayer

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
// #PIP-TEXTUREVIEW (2026-12-02): явный TextureView для рендера в PiP —
// PlayerView не даёт публичного setSurfaceType в media3 1.8.0.
import android.view.TextureView
import re.pinok.SovaApp
import re.pinok.media.PlaybackPositionStore
import re.pinok.media.PlayerConnection
import re.pinok.media.VideoPlayerConfig
import re.pinok.util.AppLog
import re.pinok.util.VkUserAgent

/**
 * #PIP-VIDEO-ONLY: отдельная активность, которая уходит в Picture-in-Picture.
 *
 * Раньше PiP вызывался на MainActivity (`VideoPipController.requestPip`) —
 * из-за этого в PiP-окно сворачивалось ВСЁ приложение (навигация, чаты, лента),
 * а пользователь не мог продолжать листать контент. Теперь PiP-окно содержит
 * ТОЛЬКО видео: MainActivity остаётся полноэкранной и browsable, а поверх неё
 * плавает PiP-окно этой активности.
 *
 * Поток: кнопка PiP в VideoPlayerScreen → стартует VideoPipActivity с текущим
 * URL + позицией → активность сразу уходит в PiP → пользователь листает приложение.
 * Тап по PiP-окну разворачивает её в полноэкранный плеер (тот же ExoPlayer).
 */
class VideoPipActivity : ComponentActivity() {

    companion object {
        private const val TAG = "VideoPipActivity"
        private const val ACTION_TOGGLE = "re.pinok.VIDEO_PIP_TOGGLE"
        private const val ACTION_CLOSE = "re.pinok.VIDEO_PIP_CLOSE"
        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_POSITION = "extra_position"
        const val EXTRA_OWNER_ID = "extra_owner_id"
        const val EXTRA_VIDEO_ID = "extra_video_id"
        const val EXTRA_PLAYBACK_RATE = "extra_playback_rate"

        fun intent(
            context: Context,
            url: String,
            title: String,
            positionMs: Long,
            ownerId: Long,
            videoId: Long,
            playbackRate: Float = 1f,
        ): Intent = Intent(context, VideoPipActivity::class.java)
            .putExtra(EXTRA_URL, url)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_POSITION, positionMs)
            .putExtra(EXTRA_OWNER_ID, ownerId)
            .putExtra(EXTRA_VIDEO_ID, videoId)
            .putExtra(EXTRA_PLAYBACK_RATE, playbackRate)

        // #PIP-PAUSE-ON-NEW-VIDEO: держим ссылку на плеер активного PiP-окна,
        // чтобы при открытии нового видео приостановить уже плавающее.
        @Volatile
        private var activePlayer: ExoPlayer? = null

        // #PIP-AUDIO-PAUSE: активен ли PiP сейчас (для координации с VideoPlayerScreen,
        // чтобы он не возобновил аудио, пока PiP играет).
        @Volatile
        var isActive = false
            private set

        // #PIP-AUDIO-PAUSE: нужно ли возобновить аудио при закрытии PiP.
        @Volatile
        var resumeAudioOnClose = false

        /**
         * Поставить активный PiP-плеер на паузу. Вызывается из VideoPlayerScreen
         * (и из onCreate самой активности) при открытии нового видео.
         */
        fun pauseActivePip() {
            try {
                activePlayer?.pause()
                AppLog.d(TAG, "pauseActivePip: paused active PiP player")
            } catch (e: Exception) {
                AppLog.w(TAG, "pauseActivePip failed: ${e.message}")
            }
        }

        private fun registerActivePlayer(player: ExoPlayer?) {
            activePlayer = player
        }
    }

    private var player: ExoPlayer? = null
    private var posKey: String? = null
    private var title: String = ""
    private var pipEnteredOnce = false
    // #PIP-TEXTUREVIEW-REBIND: живёт ссылка на текущий TextureView. AndroidView-фабрика
    // выполняется ТОЛЬКО при первом создании view, поэтому при onNewIntent (новое видео)
    // новый ExoPlayer обязан явно перепривязаться к существующему TextureView через
    // setVideoTextureView — иначе кадр остаётся чёрным (рендериться некому).
    private var textureView: TextureView? = null
    private val isInPipState = mutableStateOf(false)
    // #PIP-TEXTUREVIEW-FIX (2026-12-02): состояния, восстановленные после замены
    // PlayerView на TextureView (см. ниже). PlayerView давал media3-контролы
    // (useController) и RESIZE_MODE_FIT (letterbox); голый TextureView — нет.
    // isPlayingState — для Compose play/pause в развёрнутом состоянии; videoSizeState
    // — для принудительного aspect ratio, чтобы кадр не обрезался/не растягивался.
    private val isPlayingState = mutableStateOf(false)
    private val videoSizeState = mutableStateOf<androidx.media3.common.VideoSize?>(null)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_TOGGLE -> togglePlayPause()
                ACTION_CLOSE -> {
                    savePosition()
                    player?.release()
                    player = null
                    finishAndRemoveTask()
                }
            }
        }
    }

    // #PIP-ON-NEW-INTENT: singleTask launchMode — если пользователь открыл
    // новое видео через PiP пока старая активность ещё в стеке, startActivity
    // вызовет onNewIntent (а не onCreate). Без этого ExoPlayer продолжает
    // играть старый клип вместо нового видео.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppLog.i(TAG, "onNewIntent — switching to new video")
        savePosition()
        val url = intent.getStringExtra(EXTRA_URL)
        val position = intent.getLongExtra(EXTRA_POSITION, 0L)
        val ownerId = intent.getLongExtra(EXTRA_OWNER_ID, 0L)
        val videoId = intent.getLongExtra(EXTRA_VIDEO_ID, 0L)
        val playbackRate = intent.getFloatExtra(EXTRA_PLAYBACK_RATE, 1f).coerceIn(0.25f, 2f)
        title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        if (url.isNullOrBlank()) return
        posKey = PlaybackPositionStore.videoKey(ownerId, videoId)
        player?.release()
        player = buildPlayer(url, position, playbackRate)
        registerActivePlayer(player)
        // #PIP-TEXTUREVIEW-REBIND: AndroidView-фабрика НЕ пере-выполняется при
        // onNewIntent (та же Compose-позиция → тот же TextureView-инстанс), а
        // buildPlayer() создал НОВЫЙ ExoPlayer. Без явной перепривязки новый плеер
        // не связан ни с каким TextureView → картинка чёрная при переключении видео.
        textureView?.let { tv ->
            try {
                player?.setVideoTextureView(tv)
            } catch (e: Exception) {
                AppLog.w(TAG, "rebind TextureView on new video failed: ${e.message}")
            }
        }
        // #PIP-AUDIO-PAUSE: новое видео → аудио на паузе.
        resumeAudioOnClose = PlayerConnection.pauseIfPlaying()
        isActive = true
        setContent {
            val inPip by isInPipState
            Box(
                // #PIP-TEXTUREVIEW-FIX: центрируем letterbox-кадр (aspectRatio фаер).
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                // #PIP-TEXTUREVIEW-FIX: aspect ratio из player.videoSize применяем
                // ВСЕГДА (и в развёрнутом состоянии, и в PiP-окне). Голый TextureView не
                // letterbox'ит сам (PlayerView раньше давал RESIZE_MODE_FIT); без этого
                // кадр растягивается/обрезается на произвольный размер PiP-окна.
                // Чёрные поля по краям допустимы, растяжение — нет.
                val vs = videoSizeState.value
                val ar = if (vs != null && vs.width > 0 && vs.height > 0) {
                    Modifier.aspectRatio(vs.width.toFloat() / vs.height.toFloat())
                } else {
                    Modifier.fillMaxSize()
                }
                AndroidView(
                    factory = { ctx ->
                        // #PIP-TEXTUREVIEW (2026-12-02): PlayerView в media3 1.8.0 НЕ
                        // даёт публичного setSurfaceType (константы приватные), и по
                        // умолчанию рендерит через SurfaceView (отдельное окно) —
                        // при входе в PiP окно пересоздаётся, SurfaceView теряет
                        // Surface, ExoPlayer не перепривязывается → звук идёт,
                        // картинка чёрная. Используем явный TextureView + публичный
                        // Player.setVideoTextureView(TextureView): текстура живёт в
                        // обычной иерархии views и надёжно переносится в PiP-окно.
                        TextureView(ctx).apply {
                            // #PIP-TEXTUREVIEW-REBIND: сохраняем view для onNewIntent.
                            textureView = this
                            // player — непустой на момент setContent (присвоен выше).
                            player!!.setVideoTextureView(this)
                        }
                    },
                    modifier = ar,
                )
                if (!inPip) {
                    Row(
                        modifier = Modifier
                            // #PIP-TEXTUREVIEW-FIX: явно прижимаем к верху (Box центрирует).
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .statusBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            // #PIP-RETURN-POST: возвращаем в приложение (на пост),
                            // не на home screen. returnToApp сохранит позицию и
                            // поднимет task MainActivity.
                            returnToApp()
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Закрыть",
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // #PIP-TEXTUREVIEW-FIX: play/pause (вместо PlayerView useController).
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = { togglePlayPause() },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f)),
                        ) {
                            Icon(
                                if (isPlayingState.value) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription =
                                    if (isPlayingState.value) "Пауза" else "Играть",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
        pipEnteredOnce = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.i(TAG, "onCreate")

        // #PIP-RETURN-POST: системный back (не ArrowBack иконка) тоже возвращает
        // в приложение, а не на home screen. Без этого default finish() на
        // singleTask + excludeFromRecents Activity возвращал на launcher.
        onBackPressedDispatcher.addCallback(this) {
            returnToApp()
        }

        val url = intent.getStringExtra(EXTRA_URL)
        val position = intent.getLongExtra(EXTRA_POSITION, 0L)
        val ownerId = intent.getLongExtra(EXTRA_OWNER_ID, 0L)
        val videoId = intent.getLongExtra(EXTRA_VIDEO_ID, 0L)
        val playbackRate = intent.getFloatExtra(EXTRA_PLAYBACK_RATE, 1f).coerceIn(0.25f, 2f)
        title = intent.getStringExtra(EXTRA_TITLE) ?: ""
        if (url.isNullOrBlank()) {
            AppLog.w(TAG, "empty URL — finishing")
            finish()
            return
        }
        posKey = PlaybackPositionStore.videoKey(ownerId, videoId)

        // #PIP-AUDIO-PAUSE: пока PiP играет — аудио на паузе. Если аудио ещё играло
        // (краевой случай, когда PiP стартует без предварительной паузы из видеоплеера),
        // запоминаем и возобновим при закрытии.
        resumeAudioOnClose = PlayerConnection.pauseIfPlaying()
        isActive = true

        // #PIP-PAUSE-ON-NEW-VIDEO: перед созданием нового плеера приостанавливаем
        // предыдущий PiP (если пользователь запустил второй PiP поверх первого).
        pauseActivePip()

        player = buildPlayer(url, position, playbackRate)
        registerActivePlayer(player)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val filter = IntentFilter().apply {
                addAction(ACTION_TOGGLE)
                addAction(ACTION_CLOSE)
            }
            // P3.7 (2026-10): ContextCompat.registerReceiver с RECEIVER_NOT_EXPORTED.
            // Раньше на API 31-32 (S/S_V2) вызывался 2-arg registerReceiver(pipReceiver,
            // filter) — на этих API receiver по умолчанию EXPORTED, т.е. внешние
            // приложения могли слать ACTION_TOGGLE/ACTION_CLOSE broadcast и управлять
            // PiP-плеером. Только API 33+ (TIRAMISU) явно ставил RECEIVER_NOT_EXPORTED.
            // ContextCompat.registerReceiver одинакового использует флаг на всех API:
            // на 33+ передаёт как есть, на 26+ эмулирует (registerReceiver с флагом
            // появился в API 26, но требует Context.RECEIVER_NOT_EXPORTED который
            // compile-time доступен через androidx.core). Action'ы ACTION_TOGGLE /
            // ACTION_CLOSE — package-private (PendingIntent.getBroadcast с
            // setPackage(packageName)), но receiver-registry всё равно явно not-exported.
            ContextCompat.registerReceiver(
                this,
                pipReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        setContent {
            val inPip by isInPipState
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                // #PIP-TEXTUREVIEW-FIX: центрируем letterbox-кадр (aspectRatio фаер).
                contentAlignment = Alignment.Center,
            ) {
                // #PIP-TEXTUREVIEW-FIX: aspect ratio из player.videoSize применяем
                // ВСЕГДА (и в развёрнутом состоянии, и в PiP-окне). Голый TextureView не
                // letterbox'ит сам (PlayerView раньше давал RESIZE_MODE_FIT); без этого
                // кадр растягивается/обрезается на произвольный размер PiP-окна.
                // Чёрные поля по краям допустимы, растяжение — нет.
                val vs = videoSizeState.value
                val ar = if (vs != null && vs.width > 0 && vs.height > 0) {
                    Modifier.aspectRatio(vs.width.toFloat() / vs.height.toFloat())
                } else {
                    Modifier.fillMaxSize()
                }
                AndroidView(
                    factory = { ctx ->
                        // #PIP-TEXTUREVIEW (2026-12-02): см. onCreate — TextureView +
                        // Player.setVideoTextureView вместо дефолтного SurfaceView.
                        TextureView(ctx).apply {
                            // #PIP-TEXTUREVIEW-REBIND: сохраняем view для onNewIntent.
                            textureView = this
                            // player — непустой на момент setContent (присвоен выше).
                            player!!.setVideoTextureView(this)
                        }
                    },
                    modifier = ar,
                )
                if (!inPip) {
                    Row(
                        modifier = Modifier
                            // #PIP-TEXTUREVIEW-FIX: явно прижимаем к верху (Box центрирует).
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .statusBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            // #PIP-RETURN-POST: возвращаем в приложение (на пост).
                            returnToApp()
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Закрыть",
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // #PIP-TEXTUREVIEW-FIX: раньше play/pause давал media3 PlayerView
                    // (useController = !inPip). Голый TextureView контролы не рисует —
                    // возвращаем центрированную кнопку play/pause в развёрнутом режиме.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = { togglePlayPause() },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f)),
                        ) {
                            Icon(
                                if (isPlayingState.value) {
                                    Icons.Filled.Pause
                                } else {
                                    Icons.Filled.PlayArrow
                                },
                                contentDescription =
                                    if (isPlayingState.value) "Пауза" else "Играть",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun buildPlayer(url: String, position: Long, playbackRate: Float = 1f): ExoPlayer {
        // #PIP-TEXTUREVIEW-FIX: сбрасываем размер/статус на новое видео, чтобы при
        // onNewIntent не висели старые значения до первого onVideoSizeChanged.
        videoSizeState.value = null
        isPlayingState.value = false
        val ua = VkUserAgent.get(application)
        // P0.10 (Task 20): DefaultHttpDataSource НЕ отправляет cookies автоматически —
        // VK CDN для приватных/канальных видео требует remixsid/remixstid/remixstlid
        // (антифрод-куки), без них mp4-URL возвращает HTTP 400. Перешли на
        // OkHttpDataSource.Factory(SovaApp.httpClient) — OkHttpClient содержит
        // VkCookieJar, подставляющий живой VK cookie-set в исходящие запросы.
        // Образец: PlayerService.kt:371-400 (audio), VideoPlayerScreen.kt:802 (video).
        // Fallback на DefaultHttpDataSource если SovaApp ещё не инициализирован.
        // Referer https://m.vk.ru/ — VK CDN требует (иначе 400): m.vk.com → m.vk.ru.
        // CDN требует правильный Origin: https://vk.ru (см. HAR: access-control-allow-origin)
        // и Referer: m.vk.ru — без Origin CDN отвечает HTTP 400 / HTML-страницей.
        // OK CDN может принимать любой Referer.
        val refererProps = mapOf("Referer" to "https://m.vk.ru/", "Origin" to "https://vk.ru")
        val app = applicationContext as? SovaApp
        val httpFactory = if (app != null) {
            try {
                OkHttpDataSource.Factory(app.httpClient)
                    .setUserAgent(ua)
                    .setDefaultRequestProperties(refererProps)
            } catch (e: Exception) {
                AppLog.w(TAG, "OkHttpDataSource setup failed, fallback to DefaultHttpDataSource: ${e.message}")
                DefaultHttpDataSource.Factory()
                    .setUserAgent(ua)
                    .setDefaultRequestProperties(refererProps)
            }
        } else {
            AppLog.w(TAG, "SovaApp not initialized, fallback to DefaultHttpDataSource (no cookies)")
            DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setDefaultRequestProperties(refererProps)
        }
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(url))
        if (url.contains("m3u8", ignoreCase = true)) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        } else if (url.contains(".mpd", ignoreCase = true) ||
            url.contains("dash_webm", ignoreCase = true) ||
            url.contains("dash_ondemand", ignoreCase = true) ||
            url.contains("dash_sep", ignoreCase = true)) {
            // P0.19 #PIP-DASH-MIME: DASH-манифест для PiP-видео.
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            // #VIDEO-NET (2026-10-02): PiP-видео играет на слабой сети (часто с
            // оверлеем других приложений в трее) — увеличенный буфер под сеть.
            .setLoadControl(VideoPlayerConfig.defaultLoadControl())
            .build()
        // #PIP-AUDIO-BG (2026-11-24): AudioAttributes + handleAudioFocus —
        // без этого аудио PiP останавливается при выключенном экране или когда
        // другое приложение перехватывает фокус. USAGE_MEDIA + CONTENT_TYPE_MOVIE
        // — система трактует как медиа-воспроизведение, продолжает в фоне.
        exo.setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            /* handleAudioFocus = */ true,
        )
        exo.setHandleAudioBecomingNoisy(true)
        exo.setMediaItem(mediaItemBuilder.build())
        exo.prepare()
        exo.seekTo(position)
        // #PIP-INHERIT-SETTINGS: скорость воспроизведения наследуется от видеоплеера.
        exo.setPlaybackSpeed(playbackRate)
        exo.playWhenReady = true
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                // #PIP-TEXTUREVIEW-FIX: синхронизируем Compose-play/pause (развёрнутый
                // режим — больше нет media3 PlayerView-контролов).
                isPlayingState.value = playing
                refreshPipParams()
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                // #PIP-TEXTUREVIEW-FIX: голый TextureView не letterbox'ит кадр сам —
                // PlayerView по умолчанию (RESIZE_MODE_FIT) это делал. Храним размеры
                // видео, чтобы в развёрнутом состоянии применить Modifier.aspectRatio.
                videoSizeState.value = videoSize
            }

            override fun onPlayerError(error: PlaybackException) {
                AppLog.e(TAG, "ExoPlayer error: ${error.errorCodeName}", error)
            }
        })
        return exo
    }

    private fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    private fun savePosition() {
        val key = posKey ?: return
        val p = player ?: return
        try {
            if (p.playbackState == Player.STATE_READY) {
                val pos = p.currentPosition
                val dur = p.duration
                if (dur > 0 && pos >= dur * 0.95) {
                    PlaybackPositionStore.clearPosition(key)
                } else if (pos > 3000L) {
                    PlaybackPositionStore.savePosition(key, pos)
                }
            }
            PlaybackPositionStore.flush()
        } catch (e: Exception) {
            AppLog.w(TAG, "savePosition failed: ${e.message}")
        }
    }

    override fun onResume() {
        super.onResume()
        if (!pipEnteredOnce && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pipEnteredOnce = true
            Handler(Looper.getMainLooper()).postDelayed({
                enterPip()
            }, 200L)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (player?.isPlaying == true) {
            enterPip()
        }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (isInPictureInPictureMode) return
        try {
            enterPictureInPictureMode(buildPipParams())
            AppLog.i(TAG, "enterPictureInPictureMode")
        } catch (e: Exception) {
            AppLog.e(TAG, "enterPip failed: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun refreshPipParams() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!isInPictureInPictureMode) return
        try {
            setPictureInPictureParams(buildPipParams())
        } catch (e: Exception) {
            AppLog.w(TAG, "refreshPipParams failed: ${e.message}")
        }
    }

    /**
     * #PIP-RETURN-POST (2026-11-17): возврат в приложение (на пост) из fullscreen
     * VideoPipActivity (развёрнутой из PiP). Раньше finishAndRemoveTask() на
     * singleTask + excludeFromRecents Activity возвращал на HOME screen, а не в
     * приложение — пользователь не мог вернуться к посту. Теперь: сохраняем
     * позицию, освобождаем плеер, поднимаем task MainActivity на передний план,
     * затем finish. VideoPlayerScreen overlay закрывается при старте PiP (см.
     * VideoPlayerScreen PiP-кнопку) → пользователь видит пост.
     */
    private fun returnToApp() {
        savePosition()
        player?.release()
        player = null
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                )
                startActivity(launchIntent)
                AppLog.i(TAG, "returnToApp: brought app task to foreground")
            } else {
                AppLog.w(TAG, "returnToApp: launchIntent is null")
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "returnToApp: launch failed: ${e.message}")
        }
        finishAndRemoveTask()
    }

    private fun buildPipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        // #PIP-SIZE (2026-12-02): размер PiP-окна из настроек (30..150%).
        // Вызывается и при отрисовке параметров перед входом в PiP, и при
        // refreshPipParams() — поэтому настройка реально влияет на окно.
        applyPipSize(builder)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                builder.setAutoEnterEnabled(true)
            } catch (e: Exception) {
                AppLog.w(TAG, "setAutoEnterEnabled failed: ${e.message}")
            }
        }
        val playing = player?.isPlaying == true
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val actions = mutableListOf<RemoteAction>()
        actions.add(
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                ),
                if (playing) "Пауза" else "Играть",
                if (playing) "Пауза" else "Играть",
                PendingIntent.getBroadcast(
                    this,
                    0,
                    Intent(ACTION_TOGGLE).setPackage(packageName),
                    flags,
                ),
            )
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "Закрыть",
                "Закрыть",
                PendingIntent.getBroadcast(
                    this,
                    1,
                    Intent(ACTION_CLOSE).setPackage(packageName),
                    flags,
                ),
            )
        )
        builder.setActions(actions)
        return builder.build()
    }

    // #PIP-SIZE (2026-12-02): «Размер PiP» 30..150%. Читается из синхронного кэша
    // SovaPrefs (prefsSnapshot, Fix #336), т.к. buildPipParams() вызывается на
    // main-потоке и не может suspend'ить.
    //
    // #PIP-SIZE-PLATFORM-LIMITS — честные границы Android (см. AOSP
    // PictureInPictureParams.java и wm/shell/pip/PipSizeSpecHandler.java):
    //   - public API НЕ содержит PictureInPictureParams.Builder.setSize(...) на
    //     любом API. Абсолютный размер PiP-окна приложению задать нельзя.
    //   - Размер окна Android выводит САМ из setAspectRatio(): max ширина = короткая
    //     грань экрана (short edge), высота = maxWidth/ratio (обе оси связаны ratio).
    //     Поэтому «растянуть» обе оси сколь угодно нельзя — ширина упирается в кап.
    //   - setSourceRectHint() управляет ТОЛЬКО анимацией входа/выхода (кроп-регион),
    //     а не размером постоянного окна. На API 26-30 постоянный размер вообще не
    //     меняется приложением; на 31+ единственный входной параметр размера — ratio.
    //
    // БАГ-ФИКС (причина жалобы «меняется только высота»): раньше w и h масштабиро-
    // вались ОДНИМ множителем sqrt(percent/100), поэтому w/h ВСЕГДА равнялся
    // экранному соотношению — setAspectRatio каждую сессию получал одну и ту же
    // константу (no-op), и система считала одинаковый размер окна при любом проценте;
    // реагировал лишь sourceRectHint (переход), что читалось как «высота меняется,
    // ширина нет».
    private fun applyPipSize(builder: PictureInPictureParams.Builder) {
        val percent = ((applicationContext as? SovaApp)?.prefsSnapshot
            ?.pipSizePercent ?: 100).coerceIn(30, 150)
        // 100% НЕ выходим рано: на 31+ всё равно надо передать реальные пиксели
        // видео в setAspectRatio, чтобы окно было ровно под контент (без системных
        // letterbox-полос) — это официальный рекомендованный паттерн.
        val wm = getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
        val widthPx: Int
        val heightPx: Int
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            widthPx = bounds.width()
            heightPx = bounds.height()
        } else {
            val size = android.graphics.Point()
            wm.defaultDisplay.getRealSize(size)
            widthPx = size.x
            heightPx = size.y
        }
        try {
            // #PIP-SIZE-SOURCE-RECT: область входа/выхода масштабируем от ЦЕНТРА
            // экрана (а не от (0,0)) на sqrt(percent/100) — обе оси перехода
            // участвуют симметрично. Работает на всех O+; на API 26-30 это
            // ЕДИНСТВЕННЫЙ видимый эффект настройки (персистентный размер там
            // не меняется приложением в принципе).
            val scale = kotlin.math.sqrt(percent / 100.0)
            val sw = (widthPx * scale).toInt().coerceAtLeast(1)
            val sh = (heightPx * scale).toInt().coerceAtLeast(1)
            val left = ((widthPx - sw) / 2).coerceAtLeast(0)
            val top = ((heightPx - sh) / 2).coerceAtLeast(0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setSourceRectHint(Rect(left, top, left + sw, top + sh))
            }

            // #PIP-SIZE-ASPECT (только API 31+): размер окна система выводит
            // ИЗ setAspectRatio. Процент отображаем в СООТНОШЕНИЕ окна, чтобы обе
            // оси пересчитывались вместе:
            //   100% -> реальные пиксели видео (окно точно под контент, кадр не
            //          искажается и не letterbox'ится системой);
            //   >100% -> ratio стремится к 1:1 («квадратнее» => окно выше/крупнее
            //          в пределах капа, короткая грань), высота растёт сильнее;
            //   <100% -> ratio шире/площе (окно мельче по обеим осям).
            // Вне bounds [1:2.39..2.39:1] система может выбросить исключение
            // (isValidPictureInPictureAspectRatio) — поэтому clamp'им на границы.
            val video = player?.videoSize
            val baseW = (video?.width ?: 0).toDouble().coerceAtLeast(1.0)
            val baseH = (video?.height ?: 0).toDouble().coerceAtLeast(1.0)
            val baseRatio = if (video != null && video.width > 0 && video.height > 0) {
                baseW / baseH
            } else {
                widthPx.toDouble() / heightPx.toDouble()
            }
            val t = percent / 100.0
            val maxRatio = 2.39
            var ratio = baseRatio * (1.0 / t)
            ratio = ratio.coerceIn(1.0 / maxRatio, maxRatio)
            // Rational нормализует дробь сам, поэтому достаточно взять удобный
            // масштаб (shortest side = 100) — итоговое w:h будет равно ratio.
            if (ratio < 1.0) {
                builder.setAspectRatio(android.util.Rational(100, (100.0 / ratio).toInt().coerceAtLeast(1)))
            } else {
                builder.setAspectRatio(android.util.Rational((100.0 * ratio).toInt().coerceAtLeast(1), 100))
            }
            AppLog.i(TAG, "applyPipSize: $percent% ratio=$ratio srcRect=${left},$top ${left + sw}x${top + sh}")
        } catch (e: Exception) {
            AppLog.w(TAG, "applyPipSize failed: ${e.message}")
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
        AppLog.i(TAG, "PiP mode changed: $isInPictureInPictureMode")
        if (!isInPictureInPictureMode) {
            refreshPipParams()
        }
    }

    override fun onStop() {
        savePosition()
        super.onStop()
    }

    override fun onDestroy() {
        savePosition()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                unregisterReceiver(pipReceiver)
            } catch (e: Exception) {
                AppLog.w(TAG, "unregisterReceiver: ${e.message}")
            }
        }
        player?.release()
        player = null
        registerActivePlayer(null)
        // #PIP-AUDIO-PAUSE: возобновляем аудио при закрытии PiP, если оно было
        // приостановлено (непосредственно PiP'ом или видеоплеером, который ушёл
        // с экрана пока PiP играл).
        if (resumeAudioOnClose) {
            PlayerConnection.resumeIfWasPlaying()
            resumeAudioOnClose = false
        }
        isActive = false
        super.onDestroy()
        AppLog.i(TAG, "onDestroy")
    }
}
