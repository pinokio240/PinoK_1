// File: ui/screens/videoplayer/VideoPlayerScreen.kt
package re.pinok.ui.screens.videoplayer

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
// Fix #140 (2026-08-03): WindowInsetsControllerCompat — замена deprecated
// systemUiVisibility / FLAG_FULLSCREEN. На API 30+ (R) и особенно на API 35+
// (Android 15, где enableEdgeToEdge обязателен) — systemUiVisibility игнорируется.
// WindowInsetsControllerCompat работает на всех API и корректно скрывает
// status bar + navigation bar в fullscreen-режиме видео-плеера.
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
// #PLYR-PATTERNS: collectIsDraggedAsState — для seek-tooltip'а при перетаскивании
// VKTimeline (Popup с целевым временем над thumb'ом, как в Plyr).
import androidx.compose.foundation.interaction.collectIsDraggedAsState
// #PLYR-PATTERNS: BoxWithConstraints — измерение ширины VKTimeline для позиционирования
// seek-tooltip Popup'а по горизонтали (над thumb'ом).
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
// W30-2 #VIDEO-ADD-TO-MINE: «Добавить» (data-testid video_page_add_to_my_playlist)
// — AddCircle до добавления, CheckCircle после (базовые иконки).
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
// W30-2 #VIDEO-MORE-MENU: иконка «Убрать из закладки»/«В закладки» меню «Ещё».
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
// W30-2 #VIDEO-MORE-MENU: иконки пунктов меню (удалить копию / жалоба).
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
// Fix #383 #COMMUNITY-VIDEO-PARITY: иконка копирования ссылки в шторке «Поделиться».
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
// #VIDEO-SERIES: иконки next/prev эпизода в плейлисте альбома (базовые Material).
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
// Fix #383 #COMMUNITY-VIDEO-PARITY: иконки действий (комментарии/поделиться).
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Lock
// W33-b: OpenInNew deprecated (иконка зеркалится для RTL) — AutoMirrored-версия.
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BrightnessMedium
// W30-2 #VIDEO-MORE-MENU: контурная закладка (пункт «Убрать из закладки»)
// и «Ещё» (VK more_horizontal_24 — ближайшая Material-иконка MoreHoriz,
// material-icons-extended есть в зависимостях :app).
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.MoreHoriz
// W30-2 #VIDEO-REPORT: confirm-диалог «Пожаловаться» — уровень экрана
// (урок #PIN-DIALOG-OVERLAY: оверлеи не внутри скролл-контейнеров).
import androidx.compose.material3.AlertDialog
// W30-2 #VIDEO-MORE-MENU: DropdownMenu меню «Ещё» (video_page_more_button).
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
// #COMMUNITY-VIDEO-PARITY: дубль импорта ExperimentalMaterial3Api (строки 77 и 90,
// остался от мержа волны 28) — Kotlin K2 даёт "Conflicting import … is ambiguous".
// Оставлен единственный импорт на строке 77.
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
// #PLYR-PATTERNS: keyboard shortcuts (Space/K play-pause, Arrows seek/volume,
// F fullscreen, M mute) — onKeyEvent на верхнеуровневом Box видео-контейнера.
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
// #PLYR-PATTERNS: Popup — seek-tooltip над thumb'ом timeline при перетаскивании.
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import android.net.Uri
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import re.pinok.SovaApp
import re.pinok.realtime.LongPollEvent
import androidx.compose.material.icons.outlined.Notifications
import re.pinok.api.OkVideoRepository
import re.pinok.data.model.Comment
import re.pinok.data.model.DownloadStatus
import re.pinok.data.model.Video
import re.pinok.data.model.VideoPlatform
import re.pinok.data.model.VideoQuality
import re.pinok.data.model.UserProfile
// DL-D (Wave 2) #VIDEO-DOWNLOAD-SHEET: probeSize — размеры mp4-опций в шторке «Скачать».
import re.pinok.media.HlsDownloadSupport
// #CLIP-DL (2026-12-20): клип из плеера качается в ClipVideoDownloadManager (вкладка «Клипы»).
import re.pinok.media.ClipVideoDownloadManager
import re.pinok.media.PlayerConnection
import re.pinok.media.VideoDownloadManager
import re.pinok.media.VideoPlayerConfig
// W30-2 #VIDEO-BACKGROUND (контракт §2.4 плана W30): хуки контроллера фон-режима
// (создаёт W30-3: MediaSessionService + MediaStyle-уведомление без видео).
import re.pinok.service.VideoPlaybackBus
import re.pinok.ui.components.ShareSheet
import re.pinok.ui.screens.feed.CommentItem
import re.pinok.ui.navigation.VideoHolder
// #CTRL-COLOR (2026-12-21): пресеты цвета контролов плеера (иконки/полоса/время).
import re.pinok.ui.videoplayer.VideoControlsTheme
import re.pinok.util.AppLog
import re.pinok.util.HevcSupport
import re.pinok.util.VkUserAgent
import re.pinok.util.linkifyVkText
import re.pinok.util.openUrlExternal
import re.pinok.util.toCountString
import androidx.compose.material.icons.outlined.VerifiedUser

// ── AnimatedVisibility wrapper — обходит ColumnScope ambiguity ──
@Composable
private fun VKOverlayVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = EnterTransition.None,
    exit: ExitTransition = ExitTransition.None,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter,
        exit = exit,
        content = content,
    )
}

// ── Quality options ────────────────────────────────────────────────────
private data class QualityOption(
    val key: String,
    val label: String,
    val url: String,
)

/**
 * VIDEO-FIX (#351): проверяет, является ли URL HTML-страницей (embed/iframe),
 * а не прямым медиа-потоком. ExoPlayer не умеет играть HTML — падает с
 * `UnrecognizedInputFormatException: None of the available extractors could
 * read the stream` (см. лог ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED).
 *
 * Раньше фильтровался только VK `video_ext.php`, но OK embed URL
 * `ok.ru/videoembed/...` и YouTube `youtube.com/embed/...` проходят старый
 * фильтр и попадают в ExoPlayer → краш. Этот helper блокирует ВСЕ известные
 * HTML embed URL, чтобы ExoPlayer не создавался с HTML-страницей.
 *
 * URL, который проходит эту проверку — считается прямым медиа-URL (.mp4/.m3u8/.mpd).
 */
private fun isHtmlEmbedUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("video_ext.php") ||        // VK player HTML
            lower.contains("ok.ru/videoembed") ||    // OK embed HTML
            lower.contains("ok.ru/video/") ||        // OK video page HTML
            lower.contains("youtube.com/embed") ||   // YouTube embed HTML
            lower.contains("youtu.be/") ||           // YouTube short link HTML
            lower.contains("/videoembed/") ||        // generic embed path
            lower.contains("/embed/") ||             // generic iframe embed
            lower.contains("player.vimeo.com") ||    // Vimeo embed
            lower.contains("rutube.ru/play/embed") || // Rutube embed
            lower.contains("dzen.ru/embed") ||       // Dzen embed
            lower.contains("/iframe")                // generic iframe marker
}

/**
 * W30-STABILITY #QUALITY-PIN: пин ABR под выбранное пользователем качество.
 *
 * На адаптивных источниках (HLS «Авто», codec-fallback на HLS) ExoPlayer сам
 * прыгает по вариантам битрейта/высоты — на длинных сессиях это «скачки
 * качества». Ручной выбор конкретного качества (mp4_XXX) пинит трек-селекцию
 * через setMaxVideoSize(∞, высота). Высота честно выводится из ключа VK:
 * VideoQuality.ORDER кодирует высоту в суффиксе (mp4_720 → 720). Ключ без
 * числового суффикса ("hls" = «Авто») или null — пин СНИМАЕТСЯ (дефолтные
 * ограничения ∞×∞), т.к. «Авто» по определению адаптивный выбор.
 *
 * Не влияет на codec-fallback логику: пин фильтрует только rendition-ы
 * адаптивного потока, прогрессивные mp4-источники (один вариант) играют как раньше.
 */
private fun applyQualityPin(player: ExoPlayer, qualityKey: String?) {
    val builder = player.trackSelectionParameters.buildUpon()
    if (qualityKey != null) {
        val height = qualityKey.substringAfter("_").toIntOrNull()
        if (height != null) {
            // Выбрано конкретное качество — не даём ABR уходить от него.
            builder.setMaxVideoSize(Int.MAX_VALUE, height)
        } else {
            // «Авто»/HLS — адаптивный поток, пин снят.
            builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
        }
    } else {
        // Нет ключа (пустой список качеств) — пин снят.
        builder.setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
    }
    player.trackSelectionParameters = builder.build()
}

// #NO-ADAPTIVE-QUALITY 2026-12-17 VK adaptive quality disabled — качество
// фиксируется на одной video-дорожке через TrackSelectionOverride, авто-
// переключение rendition'ов HLS/DASH выключено.
// #AUDIO-DUCKING-FIX 2026-12-17 без авто-переключения кодек не реинитится →
// звук не «проваливается»/не затухает при смене качества (fix audio ducking).
//
// setMaxVideoSize (см. applyQualityPin) только ФИЛЬТРУЕТ дорожки по высоте,
// но НЕ запрещает ABR блуждать между оставшимися rendition'ами. Чтобы убрать
// авто-переключение полностью — пиним ОДНУ дорожку через TrackSelectionOverride
// с единственным trackIndex (Media3 doc: "Constructs an instance to force
// trackIndex in trackGroup to be selected" — fixed selection, no adaptation).
//
// Вызывается из Player.Listener.onTracksChanged ПОСЛЕ применения applyQualityPin:
//  - mp4 (прогрессив, одна дорожка) — override no-op (всё равно один трек);
//  - HLS/DASH (несколько rendition'ов) — override фиксирует ОДНУ дорожку,
//    ближайшую к preferredHeight (или максимальную, если preferredHeight=null
//    — режим «Авто»: пользователь явно выбрал поток, но авто-переключение
//    выключено по требованию юзера «вообще запрещать автоматически менять
//    качество видео»).
//
//  Источник: developer.android.com/reference/androidx/media3/common/
// TrackSelectionParameters.Builder#addOverride(TrackSelectionOverride) +
// TrackSelectionOverride(TrackGroup, int) — "force trackIndex to be selected".
// internal: переиспользуется из VideoPipActivity (PiP тоже пинит дорожку —
// авто-переключение выключено везде по требованию юзера).
internal fun pinVideoTrackNonAdaptive(player: ExoPlayer, tracks: Tracks, preferredHeight: Int?) {
    var bestGroup: TrackGroup? = null
    var bestIndex = -1
    var bestScore = Long.MIN_VALUE
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        val mediaTrackGroup = group.mediaTrackGroup
        for (i in 0 until mediaTrackGroup.length) {
            // isTrackSupported — устройство умеет декодировать этот формат
            // (скрин HEVC-likely rendition'ов на устройствах без HEVC).
            if (!group.isTrackSupported(i)) continue
            val fmt = mediaTrackGroup.getFormat(i)
            val h = if (fmt.height > 0) fmt.height else 0
            // Близость к preferredHeight: ближе = выше score.
            // preferredHeight=null/0 → предпочитаем максимальную высоту
            // (режим «Авто»: поток выбран, но без ABR-блуждания).
            val score = if (preferredHeight != null && preferredHeight > 0) {
                -(kotlin.math.abs(h - preferredHeight).toLong())
            } else {
                h.toLong()
            }
            if (score > bestScore) {
                bestScore = score
                bestGroup = mediaTrackGroup
                bestIndex = i
            }
        }
    }
    if (bestGroup == null || bestIndex < 0) return
    val override = TrackSelectionOverride(bestGroup, bestIndex)
    // setOverrideForType заменяет ВСЕ overrides видео-типа — идемпотентно
    // при повторных onTracksChanged (последний pin выигрывает).
    val params = player.trackSelectionParameters.buildUpon()
        .setOverrideForType(override)
        .build()
    player.trackSelectionParameters = params
    AppLog.i("NO-ADAPTIVE-QUALITY", "video track pinned (idx=$bestIndex, h=${bestGroup.getFormat(bestIndex).height}, prefH=$preferredHeight)")
}

// #NO-ADAPTIVE-AUDIO (2026-12-18): пин ОДНОЙ аудио-дорожки — highest bitrate.
// Причина: 589b79d пинил только C.TRACK_TYPE_VIDEO, аудио-рендишены HLS/DASH
// оставались адаптивными → ExoPlayer переключал их по bandwidthFraction.
// У разных аудио-рендишенов РАЗНАЯ громкость (loudness не нормализована между
// rendition'ами) и битрейт → слышимые скачки громкости и качества звука при
// каждом ABR-переключении. Пин дорожки устраняет оба симптома.
// Язык сохраняется: приоритет — язык дорожки, которую ExoPlayer УЖЕ выбрал
// (isTrackSelected), затем максимальный битрейт внутри этого языка.
// internal: переиспользуется из VideoPipActivity (как pinVideoTrackNonAdaptive).
// setOverrideForType per-type: аудио-override не затрагивает видео-override.
internal fun pinAudioTrackNonAdaptive(player: ExoPlayer, tracks: Tracks) {
    // Шаг A: язык уже выбранной аудио-дорожки (до нашего override)
    var selectedLang: String? = null
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        for (i in 0 until group.mediaTrackGroup.length) {
            if (group.isTrackSelected(i)) {
                selectedLang = group.mediaTrackGroup.getFormat(i).language
            }
        }
    }
    // Шаг B: лучший кандидат — совпадение языка (важнее битрейта), затем макс. битрейт
    var bestGroup: TrackGroup? = null
    var bestIndex = -1
    var bestScore = Long.MIN_VALUE
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO) continue
        val mediaTrackGroup = group.mediaTrackGroup
        for (i in 0 until mediaTrackGroup.length) {
            // isTrackSupported — устройство умеет декодировать этот аудио-кодек
            if (!group.isTrackSupported(i)) continue
            val fmt = mediaTrackGroup.getFormat(i)
            val br = if (fmt.bitrate > 0) fmt.bitrate else 0
            val langMatch = selectedLang != null && fmt.language == selectedLang
            // score: совпадение языка даёт +1e9, битрейт добавляется сверху
            val score = (if (langMatch) 1_000_000_000L else 0L) + br
            if (score > bestScore) {
                bestScore = score
                bestGroup = mediaTrackGroup
                bestIndex = i
            }
        }
    }
    if (bestGroup == null || bestIndex < 0) return
    val override = TrackSelectionOverride(bestGroup, bestIndex)
    val params = player.trackSelectionParameters.buildUpon()
        .setOverrideForType(override)
        .build()
    player.trackSelectionParameters = params
    AppLog.i(
        "NO-ADAPTIVE-AUDIO",
        "audio track pinned (idx=$bestIndex, lang=${bestGroup.getFormat(bestIndex).language ?: '?'}, br=${bestGroup.getFormat(bestIndex).bitrate})"
    )
}

// #VIDEO-DASH-MIMEBYKEY: единый MIME-резолвер для адаптивных потоков. VK присылает
// либо HLS (.m3u8), либо DASH (.mpd / dash_ondemand / dash_sep) без mp4/hls.
// ExoPlayer определяет контейнер по MIME, поэтому для DASH нужно явно выставить
// APPLICATION_MPD (иначе снайфер может не распознать манифест). Возвращает
// APPLICATION_M3U8 / APPLICATION_MPD / null.
//
// Важно: у клипов VK даёт DASH-манифест с URL вида
// «https://vkvd526.okcdn.ru/?…&pr=41&type=5&ct=6&id=…» — в самой строке НЕТ слов
// m3u8/mpd/dash_webm (всё в query). Поэтому MIME определяется в первую очередь по
// КЛЮЧУ files (dash_sep/dash_webm/dash_webm_av1/hls/hls_fmp4), а по URL — только
// как fallback (key == null). Это чинит HTTP 400 у клипов при старте: ExoPlayer
// теперь знает, что манифест — DASH, а не прогрессив.
private fun mimeFor(key: String?, url: String?): String? {
    if (key != null) {
        return when {
            key == "hls_ondemand" || key == "hls" || key == "hls_fmp4" ||
                (url != null && url.contains("m3u8", ignoreCase = true)) ->
                MimeTypes.APPLICATION_M3U8
            key.startsWith("dash") ||
                key == "dash_sep" || key == "dash_webm" || key == "dash_webm_av1" ||
                key == "dash_ondemand" || key == "dash" ||
                (url != null && (url.contains(".mpd", ignoreCase = true) ||
                    url.contains("dash_webm", ignoreCase = true) ||
                    url.contains("dash_ondemand", ignoreCase = true) ||
                    url.contains("dash_sep", ignoreCase = true))) ->
                MimeTypes.APPLICATION_MPD
            else -> null
        }
    }
    val u = url ?: return null
    return when {
        u.contains("m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
        u.contains(".mpd", ignoreCase = true) ||
            u.contains("dash_webm", ignoreCase = true) ||
            u.contains("dash_ondemand", ignoreCase = true) ||
            u.contains("dash_sep", ignoreCase = true) -> MimeTypes.APPLICATION_MPD
        else -> null
    }
}

// #CLIP-HLS-DASH-START: порядок адаптивных (HLS/DASH) ключей VK. У клипов
// (shortVideo) VK обычно НЕ отдаёт рабочий прогрессивный mp4 (ProgressiveMediaPeriod
// отвечает HTTP 400 / ERROR_CODE_IO_BAD_HTTP_STATUS), а рабочие потоки лежат в
// dash_webm / dash_webm_av1 / hls_fmp4. Этот список задаёт порядок стартового
// (и fallback-при-HLS/DASH) выбора: hls_ondemand → hls → hls_fmp4 → dash_sep →
// dash_webm → dash_webm_av1 → dash_ondemand → dash.
// #VK-DASH-PREFERRED (2026-12-02): VK playerConfig androidPreferredFormat="dash",
// webmCodec="av1". Приоритет DASH > HLS, AV1 > VP9 > generic.
// Порядок: dash_webm_av1 (AV1, лучшее качество/битрейт) → dash_webm (VP9) →
// dash_sep (separate audio/video) → dash_ondemand → dash → hls_fmp4 (fMP4,
// iOS preferred) → hls (classic .ts) → hls_ondemand (часто raw URL, проблемный).
private val ADAPTIVE_FALLBACK_KEYS: List<String> = listOf(
    "dash_webm_av1", "dash_webm", "dash_sep", "dash_ondemand", "dash",
    "hls_fmp4", "hls", "hls_ondemand",
)

// #CLIP-HLS-DASH-START: первый доступный адаптивный (HLS/DASH) URL из files по
// [ADAPTIVE_FALLBACK_KEYS]. СНАЧАЛА предпочитаем URL, похожие на настоящий манифест
// (.m3u8 / .mpd / dash_webm) — VK "hls_ondemand" часто возвращает тот же raw URL
// (не плейлист), который у клипов тоже даёт HTTP 400. Если явного манифеста нет —
// берём первый доступный адаптивный ключ. null если адаптивных ключей нет вовсе.
private fun firstAdaptiveUrl(files: Map<String, String>?): String? {
    if (files == null) return null
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank() &&
            (url.contains("m3u8", ignoreCase = true) ||
                url.contains(".mpd", ignoreCase = true) ||
                url.contains("dash_webm", ignoreCase = true))) {
            return url
        }
    }
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank()) return url
    }
    return null
}

// #CLIP-HLS-DASH-MIMEBYKEY: как [firstAdaptiveUrl], но возвращает Pair(key, url)
// (ключ реального files-ключа, напр. "dash_webm_av1"), а не один URL. Нужен, чтобы
// стартовый MediaItem клипа мог вычислить точный MIME через [mimeFor] по КЛЮЧУ,
// а не по URL (у клипов DASH-URL не содержит m3u8/mpd/dash_webm — всё в query).
private fun firstAdaptiveEntry(files: Map<String, String>?): Pair<String, String>? {
    if (files == null) return null
    // #VK-DASH-PREFERRED + #LONGVIDEO-DIAG (2026-12-02):
    // VK playerConfig: androidPreferredFormat="dash", webmCodec="av1".
    // ADAPTIVE_FALLBACK_KEYS уже отсортирован: dash_webm_av1 → dash_webm →
    // dash_sep → ... → hls_fmp4 → hls → hls_ondemand.
    //
    // Трёхпроходная логика:
    // 1. DASH манифест (.mpd / dash_webm) — prefer DASH over HLS для длинных видео
    // 2. HLS манифест (.m3u8) — fallback если DASH нет
    // 3. Любой доступный адаптивный ключ (для клипов где URL в query)
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank() &&
            (url.contains(".mpd", ignoreCase = true) ||
                url.contains("dash_webm", ignoreCase = true))) {
            return key to url
        }
    }
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank() &&
            url.contains("m3u8", ignoreCase = true)) {
            return key to url
        }
    }
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank()) return key to url
    }
    return null
}

// #CLIP-HLS-DASH-START: список форматов для fallback при HTTP 400 у клипов.
// Приоритет: HLS/DASH-адаптивные (по [ADAPTIVE_FALLBACK_KEYS]), затем низкие mp4
// (144→480, обычно AVC). Дубли URL отбрасываются. Пустой список — если files нет.
// #VIDEO-DASH-MIMEBYKEY: возвращает Pair(key, url) — ключ нужен, чтобы fallback
// вычислил точный MIME через [mimeFor] (у клипов DASH-URL не содержит m3u8/mpd).
private fun formatFallbackUrls(files: Map<String, String>?): List<Pair<String, String>> {
    if (files == null) return emptyList()
    val result = mutableListOf<Pair<String, String>>()
    val seen = mutableSetOf<String>()
    // #LONGVIDEO-DIAG (fix 2026-12-02): как в [firstAdaptiveEntry] — сначала
    // адаптивные ключи, чей URL реально похож на манифест (m3u8/.mpd/dash_webm),
    // затем остальные. Иначе в fallback-цепочке длинного видео первым шёл бы
    // raw «hls_ondemand» (не #EXTM3U) → ExoPlayer снова вис бы на нём.
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank() &&
            (url.contains("m3u8", ignoreCase = true) ||
                url.contains(".mpd", ignoreCase = true) ||
                url.contains("dash_webm", ignoreCase = true)) && seen.add(url)) {
            result.add(key to url)
        }
    }
    for (key in ADAPTIVE_FALLBACK_KEYS) {
        val url = files[key]
        if (url != null && url.isNotBlank() && seen.add(url)) result.add(key to url)
    }
    val lowMp4 = arrayOf("mp4_144", "mp4_240", "mp4_360", "mp4_480")
    for (key in lowMp4) {
        val url = files[key]
        if (url != null && url.isNotBlank() && seen.add(url)) result.add(key to url)
    }
    return result
}

private val PLAYBACK_RATES = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

// #VIDEO-SERIES: строит MediaItem для НЕ-стартового эпизода плейлиста по его files.
// В отличие от стартового (где работает полная логика selectedHls/qualityOptions/
// selectedQualityIndex/adaptiveEntry + #VIDEO-HLS-AUTOPROMO + #VIDEO-ADAPTIVE-KEY),
// здесь упрощённый путь — берём высший доступный mp4_* (по VideoQuality.ORDER,
// 2160→1440→…→144), иначе первый адаптивный URL из ADAPTIVE_FALLBACK_KEYS.
// MIME вычисляется по КЛЮЧУ через mimeFor (#VIDEO-DASH-MIMEBYKEY) — точный DASH/HLS
// даже для VK CDN URL с query-only типом. LiveConfiguration для isLive==1 (#VIDEO-LIVE).
// Если files пуст/null → null (вызывающий код использует fallback на стартовый MediaItem,
// тогда переход даст ошибку — юзер жмёт SkipNext, это известная v1-разрядность).
private fun buildEpisodeMediaItem(v: re.pinok.data.model.Video): MediaItem? {
    val files = v.files
    if (files.isNullOrEmpty()) return null
    // Высший доступный mp4_* по VideoQuality.ORDER (2160 → … → 144).
    val mp4Entry = VideoQuality.ORDER.firstNotNullOfOrNull { (key, _) ->
        val url = files[key]
        if (!url.isNullOrBlank()) key to url else null
    }
    // Иначе первый адаптивный (HLS/DASH) — по ADAPTIVE_FALLBACK_KEYS.
    val entry = mp4Entry ?: firstAdaptiveEntry(files) ?: return null
    val (key, url) = entry
    val builder = MediaItem.Builder().setUri(Uri.parse(url))
    // #VIDEO-DASH-MIMEBYKEY: MIME по ключу (точный DASH/HLS), не по URL.
    mimeFor(key, url)?.let { builder.setMimeType(it) }
    // #VIDEO-LIVE: live-эпизодам задаём LiveConfiguration (как стартовому).
    if (v.isLiveClip) {
        builder.setLiveConfiguration(
            MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(3_000L)
                .build()
        )
    }
    return builder.build()
}

// #VIDEO-QUALITY-TEMPLATE: порядок/метки качеств и логика выбора индекса вынесены
// в единый [re.pinok.data.model.VideoQuality] (§52.2.4, «общие паттерны») —
// раньше здесь были private QUALITY_ORDER + computeInitialQualityIndex, которые
// дублировали inline-список в Video.playUrlForQuality.

// ── VK Colors ─────────────────────────────────────────────────────────
private val VK_BLACK = Color(0xFF000000)
private val VK_WHITE = Color(0xFFFFFFFF)
// #VIDEO-TEXT-GRAY: цвет ТЕКСТА на панели управления видео (time display,
// метки seek/quality/brightness). Раньше был VK_WHITE — слишком ярко на тёмном
// видео. Серый читается мягче и не утомляет глаза. Иконки остаются VK_WHITE
// (нужен контраст на тёмном фоне).
private val VK_CONTROL_TEXT = Color(0xFFB8B8BC)
private val VK_RED = Color(0xFFFF3347)
private val VK_TEXT_SECONDARY = Color(0xFFA8A8AA)
private val VK_SETTINGS_BG = Color(0xB8000000) // rgba(0,0,0,.72)
private val VK_SETTINGS_HOVER = Color(0x14FFFFFF) // hsla(0,0%,100%,.08)
private val VK_NOTIFICATION_BG = Color(0xFF2C2D2E)
private val VK_GREEN = Color(0xFF4CAF50)
private val VK_SLIDER_BG = Color(0x66FFFFFF) // hsla(0,0%,100%,.4)

/**
 * Полноэкранный видеоплеер — VK Video стиль.
 *
 * FIX: useController=false — убран дублирующий Media3 контроллер,
 * который накладывался на кастомные кнопки (баг "два плеера").
 * Теперь все контролы рисуются Compose-оверлеем поверх PlayerView.
 *
 * VK VP классы из VK_VP_API.MD:
 *   vk-vp-root → VideoPlayerScreen (Scaffold)
 *   player-wrapper → Box(fillMaxSize)
 *   video-container → AndroidView(PlayerView)
 *   wrapper-bottom → VKControlsOverlay
 *   controls → VKControlsBar (Row, 40dp)
 *   controls-left → VKControlsLeft
 *   controls-right → VKControlsRight
 *   timeline → VKTimeline (custom slider)
 *   settings-menu → VKSettingsPopup
 *   thumb-timer → VKThumbTimer (PiP)
 *   notification → VKSlowNotification
 *   double-forward-label → VKSeekIndicator
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun VideoPlayerScreen(
    video: Video,
    onBack: () -> Unit,
    // FIX-B: клик по имени автора комментария → UserProfile (из VideoPlatformRouter/SovaNavHost).
    onUserClick: (Long) -> Unit = {},
    // #VIDEO-SERIES: список эпизодов альбома + стартовый индекс. null/empty =
    // одиночное видео (прежнее поведение — setMediaItem на один MediaItem).
    // При непустом списке: ExoPlayer.setMediaItems(playlist, startIndex, 0) →
    // next/prev UI + авто-переход эпизодов + overlay «Эпизод N/M».
    // Стартовый эпизод резолвится через videoGetById как обычно (LaunchedEffect),
    // остальные строятся по их files (with_files=1 в video.get альбома наполнил их).
    playlist: List<Video>? = null,
    startIndex: Int = 0,
) {
    val context = LocalContext.current
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()

    val downloads by VideoDownloadManager.downloads.collectAsState()
    val videoKey = VideoDownloadManager.videoKey(video.ownerId, video.id)
    // #CLIP-DL (2026-12-20): если открыт клип — статус/прогресс берём из
    // ClipVideoDownloadManager (клип качается во вкладку «Клипы»), иначе —
    // из VideoDownloadManager как раньше. Единая точка downloadState — работают
    // прогресс-бар, бейдж «Офлайн», иконка скачивания и тосты меню без правок ниже.
    val clipDownloads by ClipVideoDownloadManager.downloads.collectAsState()
    val clipDownloadState = if (video.isClip) {
        clipDownloads[ClipVideoDownloadManager.clipKey(video.ownerId, video.id)]
    } else {
        null
    }
    val downloadState = clipDownloadState ?: downloads[videoKey]
    val isDownloaded = downloadState?.isCompleted == true

    // ── Player state ───────────────────────────────────────────────
    var isMuted by remember { mutableStateOf(false) }

    // #MSG-OVERLAY (2026-12-04): in-app баннер входящих сообщений поверх видео.
    // Immersive fullscreen подавляет heads-up → пользователь не видит/не слышит
    // уведомление. Баннер показывает отправителя + текст + вибрация.
    var msgBanner by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(Unit) {
        app.longPollClient.events.collect { ev ->
            if (ev is LongPollEvent.NewMessage && ev.peerId != 0L) {
                // Пропускаем исходящие (bit 1 = OUTBOX).
                if (ev.flags and 2 != 0) return@collect
                // Текст для баннера: текст сообщения или описание вложения.
                val text = ev.text.ifBlank {
                    when {
                        ev.attachType != null -> "Вложение"
                        ev.fwdCount > 0 -> "Пересланное сообщение"
                        ev.action != null -> ev.actionText?.ifBlank { null } ?: ev.action
                        else -> "Новое сообщение"
                    }
                }
                msgBanner = (ev.peerId.toString() to text.take(60))
                // Вибрация.
                try {
                    val vib = context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        vib?.vibrate(android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(200)
                    }
                } catch (_: Exception) {}
                // Авто-скрытие через 5 сек.
                kotlinx.coroutines.delay(5000)
                msgBanner = null
            }
        }
    }
    var volume by remember { mutableFloatStateOf(1f) }
    var resolvedVideo by remember(video) { mutableStateOf(video) }
    var isLoadingVideo by remember(video) { mutableStateOf(false) }
    var fetchError by remember(video) { mutableStateOf<String?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var retryCount by remember { mutableIntStateOf(0) }
    // #VIDEO-TRAILER-FALLBACK (Step 4): true когда играем trailer (copyright-
    // restricted видео, VK отдал только files["trailer"]). Показываем бейдж «Трейлер»
    // в заголовке. Ключ `video` (не resolvedVideo) — сбрасывается при открытии
    // нового видео, не переживает пересоздание плеера после fresh-resolve (трейлер
    // — терминальный fallback, после него не ждём обновления files).
    var isPlayingTrailer by remember(video) { mutableStateOf(false) }
    // OK-IMPL-1 (Stage 3b): метаданные OK-видео, извлечённые через OkVideoRepository.
    // null если видео не OK или метаданные не получены (fallback на WebView / video.get).
    var okMetadata by remember(video) { mutableStateOf<OkVideoRepository.OkVideoMetadata?>(null) }
    // P2 #VIDEO-SESSION-HOLD: true когда video.get вернул null при НЕвалидном
    // токене (error 5/1117) — показываем inline «Перезайти» вместо мёртвого экрана.
    var sessionExpired by remember { mutableStateOf(false) }
    // FRESH-RESOLVE (2026-10-05): свежий video.get делаем ОДИН раз на открытие видео.
    // Ключ `video` (оригинальный параметр), а НЕ resolvedVideo — поэтому после
    // `resolvedVideo = fresh` (когда эффект рестартует по ключу resolvedVideo) флаг
    // остаётся true и повторный запрос НЕ происходит (иначе бесконечный цикл
    // video.get → resolvedVideo=fresh → restart → video.get). Сбрасывается только
    // при открытии нового видео (новый `video` → remember() заново).
    var freshResolveAttempted by remember(video) { mutableStateOf(false) }

    // #VIDEO-SERIES: режим альбома — playlist передан из VideoScreen (drill-down
    // альбома). true → ExoPlayer создаётся с setMediaItems (плейлист), видны
    // next/prev кнопки + overlay «Эпизод N/M». false (null/empty playlist) →
    // прежнее поведение: setMediaItem на одно видео.
    val isSeriesMode = !playlist.isNullOrEmpty()
    // #VIDEO-SERIES: индекс текущего эпизода в плейлисте. Стартует со startIndex
    // (видео, по которому тапнули), обновляется в onMediaItemTransition (ExoPlayer
    // авто-переходит на следующий эпизод при STATE_ENDED). Гейтит enabled-состояние
    // кнопок SkipPrevious (index > 0) / SkipNext (index < size-1) и feedит overlay.
    var currentEpisodeIndex by remember(video) {
        mutableIntStateOf(startIndex.coerceIn(0, (playlist?.size ?: 1) - 1))
    }

    // ── Fix #383 #COMMUNITY-VIDEO-PARITY ──
    // Состояние лайка поднято на уровень экрана: ОДИН источник правды для
    // портретного action-row и фуллскрин-стрип (раньше состояние жило внутри
    // VideoActionBar — при появлении второго места действий пришлось бы
    // дублировать). Ключ — resolvedVideo: после videoGetById-обновления
    // состояние честно синхронизируется со свежими likes из API.
    var videoLiked by remember(resolvedVideo) { mutableStateOf(resolvedVideo.isLiked) }
    var videoLikeCount by remember(resolvedVideo) { mutableStateOf(resolvedVideo.likesCount) }
    // Шторки действий — доступны и в портрете, и в fullscreen/landscape.
    var showCommentsSheet by remember { mutableStateOf(false) }
    // #NOTIF-UNIFORM-CARD (2026-11-05): таргет-комментарий из клип/видео-уведомления
    // (опционально). Снимок из VideoHolder на момент входа — потребляется авто-эффектом
    // (открыть шторку) и передаётся в VideoCommentsSheet для скролла к комментарию.
    val pendingCommentId = remember { VideoHolder.commentId.takeIf { it != 0L } }
    var showShareSheet by remember { mutableStateOf(false) }
    // DL-D (Wave 2) #VIDEO-DOWNLOAD-SHEET: шторка выбора качества скачивания.
    // qualityVideo — снапшот Video на момент открытия: опции/размеры шторки
    // стабильны, даже если fresh-resolve обновит resolvedVideo пока шторка открыта.
    var showQualitySheet by remember { mutableStateOf(false) }
    var qualityVideo by remember { mutableStateOf<Video?>(null) }

    // ── W30-2 #VIDEO-ADD-TO-MINE / #VIDEO-MORE-MENU (паритет футера VK web) ──
    // Мой userId — паттерн #AUDIO-TOGGLE-OWNING (AudioPlayerScreen :553):
    // exchangeAuthRepository.userId(), 0 = идентификатор не получен.
    val myUserId = app.exchangeAuthRepository.userId()
    // Состояние «Добавить себе» (video_page_add_to_my_playlist). Начальное
    // значение честное: видео, владелец которого — я сам, уже у меня.
    var addedToMine by remember(resolvedVideo.id) {
        mutableStateOf(myUserId != 0L && resolvedVideo.ownerId == myUserId)
    }
    // «Ещё» → «В закладки»: is_favorite из video.get (extended) — честный
    // начальный стейт, VK возвращает признак закладки вместе с видео.
    var inBookmarks by remember(resolvedVideo.id) {
        mutableStateOf(resolvedVideo.isFavorite == 1)
    }
    // «Ещё» → «Пожаловаться»: confirm-диалог живёт на уровне экрана
    // (урок #PIN-DIALOG-OVERLAY — оверлеи не внутри скролл-контейнеров).
    var showReportConfirm by remember { mutableStateOf(false) }

    // P2 #VIDEO-SESSION-HOLD: видео — долгая сессия. Превентивно освежаем токен
    // при входе (как ChatDetailScreen) и поддерживаем rolling suppress-окно, чтобы
    // тик инвалидации во время просмотра НЕ перекрывал плеер окном авторизации —
    // silent refresh (Path 1.5/5) отработает в фоне, а video.get retry подхватит.
    LaunchedEffect(Unit) {
        try {
            app.exchangeAuthRepository.keepAlive()
        } catch (e: Exception) {
            AppLog.w(TAG, "keepAlive at video start failed: ${e.message}")
        }
        while (isActive) {
            app.suppressAuthRelaunchFor(60_000L)
            delay(45_000L)
        }
    }

    // #NOTIF-UNIFORM-CARD (2026-11-05): авто-открытие шторки комментариев, если из
    // клип/видео-уведомления пришёл commentId (VideoHolder.commentId, deep link
    // reply=). Одноразово: открываем шторку и сбрасываем флаг в VideoHolder —
    // повторное открытие того же видео не будет каждый раз тащить шторку.
    LaunchedEffect(Unit) {
        if (pendingCommentId != null) {
            VideoHolder.commentId = 0L
            showCommentsSheet = true
        }
    }

    // Gesture state (swipe brightness/volume)
    var gestureType by remember { mutableStateOf<String?>(null) } // "brightness" | "volume" | "seek" | "rate2x" | null
    var brightnessLevel by remember { mutableFloatStateOf(-1f) } // -1 = not set (use system)
    var gestureValue by remember { mutableFloatStateOf(0f) } // 0..1 for overlay indicator

    // #GESTURE-SEEK (2026-12-22): превью целевой позиции при горизонтальном
    // свайпе-seek (как activeSeekNote в xgplayer mobile/index.js). null = превью
    // скрыто; Long = целевая позиция в мс. seekPreviewBaseMs — стартовая позиция
    // жеста, по ней считается знак направления в оверлее.
    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var seekPreviewBaseMs by remember { mutableStateOf(0L) }

    // Controls visibility (VK: tap to toggle, auto-hide 3s)
    var controlsVisible by remember { mutableStateOf(true) }
    var hasStarted by remember { mutableStateOf(false) }

    // Fullscreen state
    var isFullscreen by remember { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // #VIDEO-INSETS: immersive = fullscreen ИЛИ landscape. В landscape телефон
    // сам перевернулся — видео тоже должно занять весь экран без системных панелей,
    // иначе «разворачивается под системные панели».
    val immersive = isFullscreen || isLandscape

    // Rotation lock (fullscreen only)
    var rotationLocked by remember { mutableStateOf(false) }

    // Settings menu
    var settingsOpen by remember { mutableStateOf(false) }
    var settingsSubmenu by remember { mutableStateOf<String?>(null) } // "quality" | "speed" | null
    // #PLYR-PATTERNS: начальная скорость читается синхронно из prefsSnapshot
    // (паттерн autoplayEnabled/videoPreferredQuality выше). Ключ resolvedVideo —
    // при смене видео перечитываем сохранённую скорость (пишется в
    // onPlaybackRateSelected через app.prefs.setVideoPlaybackRate). Default 1.0.
    var playbackRate by remember(resolvedVideo) {
        mutableFloatStateOf(app.prefsSnapshot?.videoPlaybackRate ?: 1f)
    }
    // #PLYR-PATTERNS: loop toggle (Repeat) — REPEAT_MODE_ALL/OFF у ExoPlayer.
    // Тумблер в корневом меню VKSettingsPopup «Повтор», чекмарк при активном.
    // Применяется к exoPlayer.repeatMode сразу и reapply'ится при (пере)создании
    // плеера (remember(resolvedVideo, okMetadata) ниже).
    var isLoop by remember { mutableStateOf(false) }

    // Seek indicator (double-tap)
    var seekLabel by remember { mutableStateOf<String?>(null) }

    // Timeline
    var currentPositionMs by remember { mutableFloatStateOf(0f) }
    var bufferedPositionMs by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableFloatStateOf(0f) }
    var isPlaying by remember { mutableStateOf(false) }
    // #MINI-PROGRESS (2026-12-22): playbackState в compose-state — гардь
    // мини-полосы прогресса от STATE_IDLE/STATE_ENDED (мёртвый/завершённый
    // плеер). Обновляется в существующем Player.Listener.onPlaybackStateChanged
    // (без нового polling) — цикл позиций не тронут.
    var playbackState by remember { mutableIntStateOf(Player.STATE_IDLE) }

    // ── Fallback: video.get ────────────────────────────────────────
    // FIX: player URL от VK — это HTML-страница (video_ext.php), а не прямой .mp4.
    // ExoPlayer не может воспроизвести HTML. Поэтому video.get вызывается ВСЕГДА,
    // когда нет прямых файлов (files), даже если player URL присутствует.
    //
    // VIDEO-FIX (#351): для OK-видео fetchMetadata вызывается ВСЕГДА, даже если
    // `files` не пустой. VK возвращает OK-crossposted видео с `files`, где лежит
    // EMBED URL (ok.ru/videoembed/...) как placeholder — это НЕ прямой медиа-URL.
    // Раньше ранний выход `if (hasFiles) return` пропускал fetchMetadata →
    // okMetadata оставался null → ExoPlayer создавался с embed URL →
    // ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED. Теперь OK-видео идёт в
    // fetchMetadata независимо от hasFiles.
    // VIDEO-FIX (#353): LaunchedEffect(resolvedVideo) вместо LaunchedEffect(video).
    // Раньше эффект зависел от оригинального `video`, поэтому после video.get
    // (когда fresh получает platform=OK и externalId из player URL) эффект НЕ
    // перезапускался → fetchMetadata не вызывался → OK-видео не играло в разделах
    // где VK API не вернул player URL в исходном ответе (feed, notifications, etc.).
    // Теперь эффект перезапускается при обновлении resolvedVideo → если fresh стал
    // OK, fetchMetadata вызывается автоматически.
    LaunchedEffect(resolvedVideo) {
        val localFile = VideoDownloadManager.getLocalFile(resolvedVideo.ownerId, resolvedVideo.id)
        val files = resolvedVideo.files
        val hasFiles = files?.isNotEmpty() == true
        // VIDEO-FIX (#351): OK-видео игнорирует hasFiles — VK files для OK это placeholder
        // (VK кладёт embed URL ok.ru/videoembed/... в files, это НЕ прямой медиа-URL).
        // isOkVideo использует явный `extId != null` (не isNullOrBlank) — это даёт
        // compiler smart-cast extId к String внутри `if (isOkVideo)`, без
        // non-null assertion (по #NULL-EXPLICIT она запрещена).
        val extId = resolvedVideo.externalId
        val isOkVideo = extId != null && extId.isNotBlank() &&
                resolvedVideo.videoPlatform == VideoPlatform.OK
        // FRESH-RESOLVE (2026-10-05): внешние embed-видео (YouTube/Instagram/
        // EXTERNAL_IFRAME) — НЕ трогаем: у них свой WebView-путь (VideoPlatformRouter,
        // OkWebViewPlayer), video.get тут не поможет и рискован. Офлайн тоже пропускаем.
        val isExternalEmbed = resolvedVideo.videoPlatform == VideoPlatform.YOUTUBE ||
                resolvedVideo.videoPlatform == VideoPlatform.EXTERNAL_IFRAME ||
                resolvedVideo.videoPlatform == VideoPlatform.INSTAGRAM
        // FRESH-RESOLVE (2026-10-05): заменили прежний ранний выход
        // `hasFiles && !isOkVideo` (он пропускал видео с устаревшими/неподписанными
        // files → HTTP 400 при старте). Теперь для VK/UNKNOWN свежие files
        // ДОЗАПРАШИВАЕМ ВСЕГДА. Пропускаем только: офлайн, внешние embed и OK
        // (у OK ниже свой fetchMetadata). Сам свежий video.get — ниже, за protected OK.
        if (localFile != null || isExternalEmbed) return@LaunchedEffect

        // OK-IMPL-1 (Stage 3b): OK-crossposted видео — пробуем нативный ExoPlayer
        // через парсинг OK метаданных. Если удалось — qualityOptions строятся
        // из metadata.videos[] (без JS/Adman → без рекламы by design).
        // См. OK_PLAYER_REVERSE.md §3213-3305 (Ad SDK analysis), §3150-3160 (metadata).
        // VIDEO-FIX (#351): isOkVideo уже гарантирует extId != null && isNotBlank()
        // (явная проверка выше) — явные проверки в if убраны, smart cast делает
        // extId non-null здесь. fetchMetadata(extId) принимает String.
        // VIDEO-FIX (#353): для OK-видео НЕ делаем video.get fallback после fetchMetadata
        // — это предотвращает зацикливание (resolvedVideo обновляется → эффект
        // перезапускается → снова video.get). Если fetchMetadata упал — показываем
        // ошибку, без повторного video.get.
        if (isOkVideo) {
            if (hasFiles) {
                // files smart-cast к Map<String,String> (non-null) внутри if(hasFiles),
                // т.к. hasFiles = files?.isNotEmpty() == true → files != null.
                AppLog.d(TAG, "OK video has files (keys=${files.keys}) — treating as embed placeholder, calling fetchMetadata")
            }
            AppLog.i(TAG, "OK video — пробуем OkVideoRepository.fetchMetadata(movieId=$extId)")
            isLoadingVideo = true
            fetchError = null
            try {
                val meta = OkVideoRepository.fetchMetadata(extId)
                if (meta != null && (meta.videos.isNotEmpty() || !meta.hlsManifestUrl.isNullOrBlank())) {
                    okMetadata = meta
                    AppLog.i(TAG, "OK metadata: ${meta.videos.size} qualities, hls=${meta.hlsManifestUrl != null}, showAd=${meta.showAd}")
                } else {
                    AppLog.w(TAG, "OK metadata пуста — WebView fallback недоступен, показываем ошибку")
                    fetchError = "OK-видео недоступно, откройте в браузере"
                }
            } catch (e: Exception) {
                AppLog.w(TAG, "OkVideoRepository упал: ${e.message}")
                fetchError = "OK-видео недоступно, откройте в браузере"
            } finally {
                isLoadingVideo = false
            }
            // VIDEO-FIX (#353): return для OK-видео — не делаем video.get fallback.
            // Если fetchMetadata упал, повторный video.get не поможет (VK для OK
            // возвращает только embed URL, не прямые ссылки).
            return@LaunchedEffect
        }

        // UNKNOWN/VK path: свежий video.get для получения прямых URL.
        // VIDEO-FIX (#353): если fresh получает platform=OK (после withDetectedPlatform),
        // resolvedVideo обновляется → LaunchedEffect перезапускается → OK path выше
        // вызовет fetchMetadata. Флаг ниже переживает такой рестарт при смене
        // платформы (OK path выше отрабатывает ДО проверки флага).
        //
        // FRESH-RESOLVE (2026-10-05): вызывается ВСЕГДА при открытии для VK/UNKNOWN
        // (даже если `files` пришли) — mp4/hls URL в files подписаны и могут протухнуть
        // (HTTP 400), особенно у канальных/приватных/4К видео. Свежий fetch даёт
        // актуальные подписанные ссылки → видео играет сразу, без ручной смены качества.
        //
        // #LOOP-PREVENT: свежий запрос — ОДИН раз на открытие. После
        // `resolvedVideo = fresh` эффект рестартует (ключ resolvedVideo), без флага
        // это ушло бы в бесконечный цикл video.get. Флаг `freshResolveAttempted`
        // сбросится только при открытии другого видео.
        if (freshResolveAttempted) return@LaunchedEffect
        freshResolveAttempted = true
        AppLog.i(TAG, "video #${resolvedVideo.id} (platform=${resolvedVideo.videoPlatform}, files=${files?.keys}) — свежий video.get для актуальных files.")
        isLoadingVideo = true
        fetchError = null
        sessionExpired = false
        try {
            // P0.3 #VIDEO-IN-CHANNELS: fallback-chain для VK-native видео из
            // каналов/wall.get. Шаг 1 — текущий videoGetById(ownerId, videoId,
            // accessKey). accessKey мог быть извлечён из player URL (parseVideoFull,
            // P0.2) — тогда VK вернёт полные files. Шаг 2 (ниже) — если шаг 1
            // вернул null И accessKey был пуст (нет hash в player URL — публичное
            // видео) → перегрузка videoGet(listOf("ownerId_videoId")) (без
            // access_key в идентификаторе). Шаг 3 (UI) — если и это не помогло →
            // кнопка «Открыть в браузере» в error-state (см. ниже в when-блоке).
            val hadAccessKey = !resolvedVideo.accessKey.isNullOrBlank()
            // P0.27 #CLIP-VIDEOGET-BUG: для КЛИПОВ (isClip=true) video.get НЕ возвращает
            // files[] (VK API docs). Нужно использовать shortVideo.get — canonical метод
            // для clips, всегда возвращает files[] (mp4/hls/dash). Без этого клипы в
            // каналах падали с "Видео недоступно" — clip терял files при videoGetById.
            val isClip = resolvedVideo.isClip
            val fresh = if (isClip) {
                app.apiClient.shortVideoGet(resolvedVideo.ownerId, resolvedVideo.id)
            } else {
                app.apiClient.videoGetById(
                    resolvedVideo.ownerId,
                    resolvedVideo.id,
                    resolvedVideo.accessKey,
                )
            }
            // P0.27: принимаем fresh ТОЛЬКО если есть files[] — иначе clip с files
            // теряет их при переопределении (clip → videoGetById без files → finalVideo).
            // Для clips shortVideo.get всегда возвращает files[].
            // P0.3 шаг 2: только для НЕ-clips — videoGet(list) fallback при пустом accessKey.
            val finalVideo = if (fresh != null && fresh.files?.isNotEmpty() == true) {
                fresh
            } else if (!isClip && !hadAccessKey) {
                AppLog.i(TAG, "videoGetById null и accessKey пустой — fallback на videoGet(listOf(\"ownerId_videoId\"))")
                val list = app.apiClient.videoGet(listOf("${resolvedVideo.ownerId}_${resolvedVideo.id}"))
                list.firstOrNull {
                    it.id == resolvedVideo.id && it.files?.isNotEmpty() == true
                }
            } else {
                null
            }
            if (finalVideo != null) {
                AppLog.i(TAG, "video.get вернул видео: files=${finalVideo.files?.keys}, platform=${finalVideo.videoPlatform}, externalId=${finalVideo.externalId}, player=${finalVideo.player?.take(60)}")
                resolvedVideo = finalVideo  // перезапускает LaunchedEffect(resolvedVideo)
            } else {
                // P0.30 #CLIP-KEEP-ORIGINAL-FILES: если shortVideo.get/videoGetById
                // вернул null или files=0, но оригинальный Video имеет files[] —
                // НЕ ставим fetchError. Плеер уже создан с оригинальными files[]
                // (mp4_* URLs от VK CDN). Раньше: fetchError скрывал плеер →
                // пользователь видел "Видео недоступно" хотя оригинальные files рабочие.
                val originalHasFiles = resolvedVideo.files?.isNotEmpty() == true
                if (originalHasFiles) {
                    AppLog.i(TAG, "video.get вернул null/empty files — сохраняем оригинальные files (${resolvedVideo.files?.keys?.size} keys)")
                    // Не ставим fetchError — плеер играет с оригинальными files.
                } else {
                    fetchError = "Видео недоступно (нет прямых ссылок)"
                    // P2 #VIDEO-SESSION-HOLD: null + невалидный токен = сессия истекла
                    // (error 5/1117). Показываем inline «Перезайти», а не глобальный popup.
                    sessionExpired = !app.tokenStorage.hasValidToken()
                }
            }
        } catch (e: Exception) {
            fetchError = "Ошибка загрузки: ${e.message}"
            sessionExpired = !app.tokenStorage.hasValidToken()
            AppLog.e(TAG, "video.get fallback ошибка", e)
        } finally {
            isLoadingVideo = false
        }
    }

    // ── Quality options & URL resolution ────────────────────────────
    val localFile = remember(resolvedVideo) {
        VideoDownloadManager.getLocalFile(resolvedVideo.ownerId, resolvedVideo.id)
    }
    val isLocalPlayback = localFile != null

    val qualityOptions = remember(resolvedVideo, okMetadata) {
        // OK-IMPL-1 (Stage 3b): если есть OK metadata — qualityOptions строятся
        // из metadata.videos[] (прогрессивные MP4 от OK CDN). Ключи OK
        // (mobile/lowest/low/sd/hd/full/quad/ultra) маппятся в VK-style
        // (mp4_144/mp4_240/.../mp4_2160) через OkVideoRepository.okKeyToVkKey,
        // чтобы переиспользовать существующий UI (QUALITY_ORDER, VKSettingsPopup).
        val meta = okMetadata
        if (meta != null && meta.videos.isNotEmpty()) {
            val okByVkKey = meta.videos.associateBy { OkVideoRepository.okKeyToVkKey(it.key) }
            val allOptions = VideoQuality.ORDER.mapNotNull { (key, label) ->
                // NULLSAFE-1: replaced okByVkKey[key]?.let { QualityOption(...) } with smart cast
                val q = okByVkKey[key]
                if (q != null) QualityOption(key, label, q.url) else null
            }
            // Fix #341: OK's full/quad/ultra (1080p/1440p/2160p) — обычно HEVC.
            // Фильтруем аналогично VK's mp4_1080/1440/2160.
            val filtered = if (HevcSupport.isSupported()) {
                allOptions
            } else {
                allOptions.filter { it.key !in HevcSupport.HEVC_LIKELY_KEYS }
            }
            if (filtered.isEmpty()) allOptions else filtered
        } else {
            val files = resolvedVideo.files
            if (files == null) {
                emptyList()
            } else {
                // #CLIP-HLS-DASH-START: для КЛИПОВ (shortVideo, isClip) VK обычно
                // НЕ отдаёт рабочий прогрессивный mp4 — ProgressiveMediaPeriod
                // возвращает HTTP 400 (ERROR_CODE_IO_BAD_HTTP_STATUS), и видео не
                // стартует с первого раза. Рабочие потоки — dash_webm/hls_fmp4.
                // Строим qualityOptions из ОДНОГО адаптивного пункта «Авто» (первый
                // доступный HLS/DASH-ключ по [ADAPTIVE_FALLBACK_KEYS]), чтобы
                // авто-старт начинался сразу с манифеста, а не с битого mp4.
                if (resolvedVideo.isClip) {
                    // P0.30 #CLIP-OKCDN-FIX (2026-10): для клипов сначала пробуем mp4_*
                    // URL (VK CDN — работают с cookies). Раньше всегда брали firstAdaptiveEntry
                    // (HLS/DASH), который мог быть с OK CDN (okcdn.ru) → 403.
                    // Лог показал: mp4_360 работает после quality switch, но начальный
                    // HLS URL от OK CDN падал. Теперь: если есть mp4_* → строим qualityOptions
                    // из них (как для обычных видео). Если mp4_* нет → fallback на adaptive.
                    val mp4Options = VideoQuality.ORDER.mapNotNull { (key, label) ->
                        val url = files[key]
                        if (url != null) QualityOption(key, label, url) else null
                    }
                    val filteredMp4 = if (HevcSupport.isSupported()) mp4Options
                        else mp4Options.filter { it.key !in HevcSupport.HEVC_LIKELY_KEYS }
                    if (filteredMp4.isNotEmpty()) {
                        // Есть mp4_* — используем их (VK CDN, работают с cookies).
                        if (filteredMp4.size < mp4Options.size) mp4Options else filteredMp4
                    } else {
                        // Нет mp4_* — fallback на adaptive (HLS/DASH).
                        val adaptiveEntry = firstAdaptiveEntry(files)
                        if (adaptiveEntry != null) {
                            return@remember listOf(QualityOption(adaptiveEntry.first, "Авто", adaptiveEntry.second))
                        }
                        emptyList()
                    }
                } else {
                val allOptions = VideoQuality.ORDER.mapNotNull { (key, label) ->
                    val url = files[key]
                    if (url != null) QualityOption(key, label, url) else null
                }
                // Fix #341: если устройство не поддерживает HEVC — отфильтровываем
                // HEVC-likely качества (mp4_2160/1440/1080) ДО создания ExoPlayer.
                // Раньше на устройствах без HEVC (MediaTek) каждое длинное видео
                // падало с DECODING_FAILED → Fix #338 fallback (1-2 сек чёрного экрана
                // + «Кодек не поддерживается»). Теперь ExoPlayer стартует сразу с AVC.
                // Fallback #338 остаётся как страховка (VK может сменить кодек).
                val filtered = if (HevcSupport.isSupported()) {
                    allOptions
                } else {
                    allOptions.filter { it.key !in HevcSupport.HEVC_LIKELY_KEYS }
                }
                // Edge case: если после фильтрации пусто (видео имеет только HEVC mp4
                // и нет HLS) — возвращаем исходный список. Пусть DECODING_FAILED
                // fallback (#338) попытается, лучше чем "No video URL — ExoPlayer
                // not created". Если есть HLS — ExoPlayer создастся с HLS (строка
                // ниже по коду: qualityOptions.getOrNull(idx)?.url ?: hls_ondemand).
                val baseOptions = if (filtered.isEmpty()) allOptions else filtered
                // #VIDEO-HLS-AUTOPROMO (Step 2b): длинные VK-видео (movies/lectures,
                // >30min) иногда отдаются ТОЛЬКО адаптивным манифестом (hls_ondemand /
                // dash_webm) без прогрессивных mp4_*. Раньше qualityOptions = empty →
                // currentQualityUrl fallback на firstAdaptiveUrl(files) (URL без ключа)
                // → mimeFor(null, url) = null для VK CDN URL (тип манифеста спрятан в
                // query) → ERROR_CODE_PARSING_MANIFEST_MALFORMED. Теперь добавляем
                // единственный пункт «Авто» с реальным ключом из firstAdaptiveEntry,
                // чтобы mimeFor получил точный MIME (M3U8/MPD) по КЛЮЧУ files.
                if (baseOptions.isEmpty()) {
                    val adaptiveEntry = firstAdaptiveEntry(files)
                    if (adaptiveEntry != null) {
                        listOf(QualityOption(adaptiveEntry.first, "Авто", adaptiveEntry.second))
                    } else {
                        emptyList()
                    }
                } else {
                    baseOptions
                }
            }
        }
    }
}

    // Fix #336: читаем preferredQuality СИНХРОННО из кэша SovaApp.prefsSnapshot
    // (раньше был async produceState — ExoPlayer создавался с firstOrNull()=max
    // качества ДО того, как pref загружался, и игнорировал выбор пользователя).
    // remember(resolvedVideo) перечитывает pref при смене видео. Cold-start
    // fallback "auto" = максимальное доступное (прежнее поведение).
    val preferredQuality = remember(resolvedVideo) {
        app.prefsSnapshot?.videoPreferredQuality ?: "auto"
    }
    // Fix #387: предел качества видео на МОБИЛЬНОЙ сети. При воспроизведении по
    // мобильной сети (не Wi-Fi/Ethernet) вместо videoPreferredQuality используем
    // этот лимит для экономии трафика. "auto" = без ограничения на мобильной
    // (вести себя как preferred). Тот же механизм, что в VideoPlayerConfig:
    // app.networkObserver.connectionType() ("Wi-Fi"/"Mobile"/"Ethernet"/"other").
    val mobileQualityLimit = remember(resolvedVideo) {
        app.prefsSnapshot?.mobileVideoQualityLimit ?: "480"
    }
    val isMobileNetwork = remember(resolvedVideo) {
        val type = try {
            app.networkObserver.connectionType()
        } catch (_: Exception) {
            null
        }
        type != null && type != "Wi-Fi" && type != "Ethernet"
    }
    // Effective quality: на мобильной сети применяем предел (если он не "auto"),
    // иначе — обычное предпочтение. Ручное переключение качества пользователем
    // этот выбор НЕ переопределяет (см. #VIDEO-PREFERRED-QUALITY ниже).
    val effectiveQuality = remember(resolvedVideo) {
        if (isMobileNetwork && mobileQualityLimit != "auto") mobileQualityLimit else preferredQuality
    }
    // #VIDEO-AUTOPLAY: читаем синхронно из prefsSnapshot. Default true.
    // При false: ExoPlayer создаётся с playWhenReady=false и LifecycleStartEffect
    // не форсирует play — пользователь жмёт play сам.
    val autoplayEnabled = remember(resolvedVideo) {
        app.prefsSnapshot?.videoAutoplay ?: true
    }
    // Fix #VIDEO-BLOCK-ADS: блокировка рекламных видео. Реклама = is_ad==1
    // ИЛИ is_promoted==1 (оба поля уже есть в Video-модели и парсятся).
    // Default true (см. SovaPrefs) — рекламные ролики не воспроизводим,
    // вместо плеера показываем заглушку «Реклама заблокирована».
    val adBlocked = remember(resolvedVideo) {
        (app.prefsSnapshot?.videoBlockAds ?: true) &&
            (resolvedVideo.isAd == 1 || resolvedVideo.isPromoted == 1)
    }
    // #VIDEO-BG-TOGGLE (волна 39): фоновое воспроизведение видео — синхронно
    // из prefsSnapshot (паттерн autoplayEnabled выше). Default true = прежнее
    // поведение. При false: ON_STOP ставит видео на паузу (сервис не поднимаем),
    // dispose при убитой активити = полный teardown, музыка возобновляется.
    val backgroundPlayEnabled = remember(resolvedVideo) {
        app.prefsSnapshot?.videoBackgroundPlay ?: true
    }
    // #CTRL-COLOR (2026-12-21): цвет элементов управления (значки/полоса/время) —
    // синхронно из prefsSnapshot, паттерн autoplayEnabled выше. "auto" → null →
    // прежний VK_WHITE; пресеты в VideoControlsTheme.
    // #CTRL-GREEN (2026-12-22): дефолт ключа "auto" → "green" (запрос пользователя).
    val controlsColor = remember(resolvedVideo) {
        VideoControlsTheme.colorFor(
            app.prefsSnapshot?.videoControlsColor ?: "green"
        ) ?: VK_WHITE
    }

    // #CTRL-COLOR (2026-12-21): время у полосы («текущее / общее») — пресет
    // перекрашивает и серый дефолт #VIDEO-TEXT-GRAY — VK_CONTROL_TEXT,
    // 0xFFB8B8BC; при «auto» резолвер даёт null → прежний серый сохраняется.
    // #CTRL-GREEN (2026-12-22): дефолт ключа "auto" → "green" (запрос пользователя),
    // теперь время у полосы зелёное по умолчанию.
    val timeTextColor = remember(resolvedVideo) {
        VideoControlsTheme.colorFor(
            app.prefsSnapshot?.videoControlsColor ?: "green"
        ) ?: VK_CONTROL_TEXT
    }

    // Fix #334/#336: начальный индекс = лучшее доступное качество ≤ preferred.
    // Ключ ТОЛЬКО resolvedVideo — ручной выбор пользователя не сбрасывается при
    // доезжании pref (преf теперь синхронный, гонки нет).
    var selectedQualityIndex by remember(resolvedVideo) {
        mutableIntStateOf(VideoQuality.selectIndex(qualityOptions.map { it.key }, effectiveQuality))
    }
    // #CLIP-HLS-DASH-START: у клипа qualityOptions — один адаптивный пункт «Авто»,
    // но меню качества должно открываться, чтобы пользователь видел выбранный
    // формат (и в теории мог вернуться к нему). Для обычных видео — как раньше
    // (нужно ≥2 качества, иначе селектор бессмысленен).
    // #VIDEO-SERIES: в режиме плейлиста qualityOptions построены для СТАРТОВОГО
    // эпизода (по resolvedVideo.files). На НЕ-стартовом эпизоде эти опции НЕ
    // соответствуют текущему видео → прячем селектор, иначе switchQuality
    // подставит URL от чужого видео и сломает воспроизведение. На стартовом
    // эпизоде селектор видим — switchQuality корректно заменит стартовый MediaItem
    // через replaceMediaItem (см. switchQuality ниже — сохраняет плейлист).
    val showQualitySelector =
        (!isLocalPlayback) && (qualityOptions.size >= 2 || (resolvedVideo.isClip && qualityOptions.isNotEmpty())) &&
            !(isSeriesMode && currentEpisodeIndex != startIndex)

    // Fix #337: после DECODING_FAILED fallback selectedQualityIndex оставался на
    // упавшем (HEVC) качестве → меню качества подсвечивало нерабочий пункт, а
    // повторный выбор HEVC-качества снова падал и откатывался к fallback
    // (зацикливание = "невозможно выбрать качество"). Решение:
    //  - failedQualities: mp4-ключи, упавшие с DECODING_FAILED (HEVC не поддерживается
    //    устройством) — блокируем их повторный выбор в меню.
    //  - hlsOption: настоящий HLS (m3u8) как отдельный выбираемый пункт "Авто".
    //  - selectedHls: выбран/играет ли сейчас HLS — синхронизируется после fallback.
    var failedQualities by remember(resolvedVideo) { mutableStateOf(emptySet<String>()) }
    val hlsUrl = remember(resolvedVideo, okMetadata) {
        // OK-IMPL-1 (Stage 3b): OK HLS — это metadata.hlsManifestUrl (signed URL
        // на ok8-8.vkuser.net, 1-6 часов живёт). ExoPlayer играет его через
        // DefaultHttpDataSource с VK UA + Referer.
        val metaHls = okMetadata
        if (metaHls != null) {
            // NULLSAFE-1: replaced metaHls.hlsManifestUrl?.takeIf { ... } with explicit null check
            val hls = metaHls.hlsManifestUrl
            if (hls != null && hls.contains("m3u8", ignoreCase = true)) hls else null
        } else {
            val files = resolvedVideo.files
            if (files == null) null
            else {
                // NULLSAFE-1: replaced firstNotNullOfOrNull { ... }?.takeIf { ... } with explicit null check
                val hlsCandidate = listOf("hls_ondemand", "hls").firstNotNullOfOrNull { files[it] }
                if (hlsCandidate != null && hlsCandidate.contains("m3u8", ignoreCase = true)) hlsCandidate else null
            }
        }
    }
    val hlsOption = hlsUrl?.let { QualityOption("hls", "Авто", it) }
    // #VIDEO-HLS-AUTOPROMO (Step 2a): для длинных VK-видео (movies/lectures, >30min)
    // VK часто отдаёт только низкие прогрессивные mp4 (240/360), а 720/1080 живут
    // ВНУТРИ HLS master-плейлиста. Если пользователь pinned качество выше
    // максимального доступного mp4 И есть настоящий m3u8 — стартуем сразу с HLS:
    // ExoPlayer ABR выберет нужный rendition в мастер-плейлисте. Без этого
    // пользователь с pinned "1080" получал mp4_360 (макс прогрессивный). Решение
    // использует СУЩЕСТВУЮЩИЙ механизм selectedHls/hlsOption («Авто» в меню) —
    // не дублируем пункт в qualityOptions, а просто делаем его выбранным по умолчанию.
    val hlsAutoPromoActive = if (hlsUrl == null ||
        effectiveQuality == "auto" || effectiveQuality.isBlank()) {
        false
    } else {
        val prefInt = effectiveQuality.toIntOrNull() ?: 0
        if (prefInt <= 0) {
            false
        } else {
            // Высшая доступная mp4-высота из qualityOptions (ключи вида mp4_XXX).
            val highestMp4 = qualityOptions.mapNotNull { opt ->
                opt.key.substringAfter("_").toIntOrNull()
            }.maxOrNull() ?: 0
            // Auto-promo только если pinned выше max mp4 — тогда HLS master содержит
            // rendition-ы выше, чем любой прогрессивный mp4. Если pinned ≤ max mp4,
            // VideoQuality.selectIndex выбрал нужный mp4 — HLS не нужен.
            prefInt > highestMp4
        }
    }
    var selectedHls by remember(resolvedVideo) { mutableStateOf(hlsAutoPromoActive) }
    // #CLIP-HLS-DASH-START: счётчик fallback-форматов при HTTP 400 у клипов.
    // Нужен, чтобы при повторном 400 переходить к СЛЕДУЮЩЕМУ формату, а не
    // бесконечно перезагружать один и тот же. Сбрасывается при STATE_READY.
    var fallbackAttempt by remember(resolvedVideo) { mutableIntStateOf(0) }
    // FRESH-RESOLVE (2026-10-05): сколько раз на ТЕКУЩЕЙ ошибке уже делали свежий
    // video.get (retryWithFreshUrl) после HTTP 400. Ключ `video` (не resolvedVideo) —
    // переживает пересоздание плеера после fresh и не сбрасывается на нём,
    // предотвращая зацикливание "400 → fresh → resolvedVideo=fresh → плеер
    // пересоздан → 400 → fresh…". Сбрасывается при STATE_READY.
    var http400FreshAttempts by remember(video) { mutableIntStateOf(0) }

    // #NET-GRACE: счётчик IO-network-error retry для видео. ExoPlayer кидает
    // ERROR_CODE_IO_NETWORK_CONNECTION_FAILED / _TIMEOUT / _UNSPECIFIED при
    // кратковременной потере сети. Вместо немедленного retryWithFreshUrl (sync
    // API call который тоже падает при offline) — короткая задержка + prepare()+
    // seekTo(pos). ExoPlayer сам ретраит сегмент на восстановившемся интерфейсе.
    // 2 retry × 1.5с = 3с (синхрон с grace в NetworkObserver). Сбрасывается при
    // STATE_READY. После 2 неудач → fall through к retryWithFreshUrl / error UI.
    var ioRetryCount by remember(resolvedVideo) { mutableIntStateOf(0) }

    // #NET-RESUME: последний сбой был сетевым — при возврате сети автопродолжаем.
    var netResumePending by remember(resolvedVideo) { mutableStateOf(false) }
    // #NET-RESUME: оффлайн-ожидание — сеть недоступна, плеер не пересоздаём.
    var waitingForNetwork by remember(resolvedVideo) { mutableStateOf(false) }
    // #NET-RESUME: позиция для автопродолжения — -1 значит «снапшота нет».
    var netResumePositionMs by remember(resolvedVideo) { mutableLongStateOf(-1L) }

    // FIX: player URL от VK — это HTML-страница (video_ext.php), а не прямой видеофайл.
    // ExoPlayer не может воспроизвести HTML. Используем player URL ТОЛЬКО как
    // абсолютный last-resort, и только если нет прямой .mp4/.m3u8 ссылки.
    // Пока isLoadingVideo=true (ждём video.get), НЕ используем player URL вообще.
    //
    // VIDEO-FIX (#351): расширенный фильтр [isHtmlEmbedUrl] — блокирует ВСЕ
    // HTML embed URL (VK video_ext.php, OK ok.ru/videoembed, YouTube embed,
    // generic /embed/), а не только VK. Раньше OK embed URL проходил фильтр
    // → ExoPlayer крашился на HTML-странице.
    val playerUrlDirect = resolvedVideo.player?.takeIf { !isHtmlEmbedUrl(it) }
    // NULLSAFE-1: извлекаем OK HLS URL заранее через явный null-check (вместо
    // `okMetadata?.hlsManifestUrl?.takeIf { it.isNotBlank() }` в цепочке `?:`).
    // Используется в currentQualityUrl и exoPlayer (ниже).
    val okHlsForFallback: String? = run {
        val okMeta = okMetadata
        if (okMeta != null) {
            val hls = okMeta.hlsManifestUrl
            if (hls != null && hls.isNotBlank()) hls else null
        } else null
    }
    val currentQualityUrl: String? = if (isLocalPlayback) {
        remember(localFile) { "file://${localFile.absolutePath}" }
    } else if (isLoadingVideo) {
        // Не создаём плеер пока ждём video.get с прямыми URL
        null
    } else {
        // #VIDEO-HLS-AUTOPROMO (Step 2a): selectedHls=true (auto-promo или ручной
        // выбор «Авто» в меню) — играем настоящий HLS m3u8 URL.
        if (selectedHls && hlsUrl != null) {
            hlsUrl
        } else {
            qualityOptions.getOrNull(selectedQualityIndex)?.url
                // OK-IMPL-1 (Stage 3b): fallback на OK HLS если нет прямых mp4.
                ?: okHlsForFallback
                ?: run {
                    val files = resolvedVideo.files
                    // #VIDEO-ADAPTIVE-KEY (Step 3): firstAdaptiveEntry возвращает
                    // Pair(key, url) — ключ нужен mimeFor для точного MIME (M3U8/MPD)
                    // даже для VK CDN URL, где тип манифеста спрятан в query-params.
                    firstAdaptiveEntry(files)?.second
                }
                ?: playerUrlDirect
        }
    }

    var isSwitchingQuality by remember { mutableStateOf(false) }

    LaunchedEffect(video) { retryCount = 0 }

    fun retryWithFreshUrl(player: ExoPlayer? = null) {
        // #VIDEO-SERIES: в режиме плейлиста retryWithFreshUrl ломает серию —
        // `resolvedVideo = fresh` пересоздаёт ExoPlayer (через remember(resolvedVideo))
        // и setMediaItem на один MediaItem вместо setMediaItems → плейлист теряется.
        // Для НЕ-стартового эпизода не делаем свежий video.get — показываем ошибку,
        // юзер жмёт SkipNext/SkipPrevious. Стартовый эпизод обрабатываем как обычно
        // (его fresh files подменяют ТОЛЬКО стартовый MediaItem через пересоздание
        // плеера с тем же startIndex — плейлист rebuild'ится в remember-блоке).
        if (isSeriesMode && player != null && player.currentMediaItemIndex != startIndex) {
            playerError = "Эпизод недоступен — переключитесь на следующий"
            AppLog.w(TAG, "#VIDEO-SERIES: skip retryWithFreshUrl for non-start episode (idx=${player.currentMediaItemIndex}, start=$startIndex) — playlist would be destroyed")
            return
        }
        if (retryCount >= 3) {
            // #VIDEO-TRAILER-FALLBACK (Step 4): retryWithFreshUrl исчерпан (3 попытки
            // свежего video.get). Пробуем trailer URL (copyright-restricted видео, VK
            // отдаёт только 30s files["trailer"]) перед сдачей — пользователь увидит
            // превью вместо чёрного экрана. isPlayingTrailer защищает от повторного
            // входа (если трейлер тоже упадёт — не уходим в цикл «трейлер → ошибка»).
            val trailerUrl = resolvedVideo.files?.get("trailer")
            if (player != null && trailerUrl != null && trailerUrl.isNotBlank() && !isPlayingTrailer) {
                playerError = "Видео недоступно. Воспроизводим трейлер…"
                isPlayingTrailer = true
                AppLog.i(TAG, "#VIDEO-TRAILER-FALLBACK: playing trailer for video #${resolvedVideo.id} (retries exhausted)")
                scope.launch {
                    kotlinx.coroutines.delay(500L)
                    try {
                        val trailerUri = Uri.parse(trailerUrl)
                        val trailerMediaItem = MediaItem.Builder()
                            .setUri(trailerUri)
                            .apply { mimeFor(null, trailerUrl)?.let { setMimeType(it) } }
                            .build()
                        player.setMediaItem(trailerMediaItem)
                        player.prepare()
                        player.playWhenReady = true
                    } catch (e: Exception) {
                        AppLog.w(TAG, "#VIDEO-TRAILER-FALLBACK: trailer playback failed: ${e.message}")
                        playerError = "Не удалось воспроизвести видео"
                    }
                }
            } else {
                playerError = "Не удалось воспроизвести видео после 3 попыток"
            }
            return
        }
        retryCount++
        playerError = null
        isLoadingVideo = true
        fetchError = null
        sessionExpired = false
        scope.launch {
            try {
                val fresh = app.apiClient.videoGetById(
                    resolvedVideo.ownerId, resolvedVideo.id, resolvedVideo.accessKey
                )
                if (fresh != null && (fresh.files?.isNotEmpty() == true || !fresh.player.isNullOrBlank())) {
                    resolvedVideo = fresh
                } else {
                    playerError = "Видео недоступно (нет прямых ссылок)"
                    sessionExpired = !app.tokenStorage.hasValidToken()
                }
            } catch (e: Exception) {
                playerError = "Ошибка: ${e.message}"
                sessionExpired = !app.tokenStorage.hasValidToken()
                AppLog.e(TAG, "Retry video.get ошибка", e)
            } finally {
                isLoadingVideo = false
            }
        }
    }

    // ── #STALL-JUMP (2026-12-22): состояние анти-зависания ──────────────
    // Объявлено ДО remember-блока плеера, чтобы Player.Listener (внутри remember)
    // и tick-цикл ниже писали в одни и те же compose-переменные:
    // stallBufferTicks — непрерывные секунды в STATE_BUFFERING (waitingTime
    // xgplayer waitingTimeoutJump: 15s), stallAttempts — счётчик эскалаций
    // seek 2/4/6/8с (jumpCnt, максимум jumpCntMax: 4), stallGapJumped — флаг
    // «gapJump уже сделан за этот эпизод буферизации» (аналог hasGap в
    // xgplayer gapJump), lastUserSeekAtMs — отметка последнего пользовательского
    // seek для гарди скраба (условие 5 задачи #STALL-JUMP).
    var stallBufferTicks by remember { mutableIntStateOf(0) }
    var stallAttempts by remember { mutableIntStateOf(0) }
    var stallGapJumped by remember { mutableStateOf(false) }
    var lastUserSeekAtMs by remember { mutableLongStateOf(0L) }

    // #39 C2 + #NET-RESUME: ключ позиции видео поднят ВЫШЕ remember-блока
    // плеера — listener onPlayerError сохраняет позицию через
    // PlaybackPositionStore сразу при сетевом сбое, поэтому ключ нужен
    // до создания ExoPlayer. Ключи remember прежние (resolvedVideo, okMetadata).
    val videoPosKey = remember(resolvedVideo, okMetadata) {
        // OK-IMPL-1 (Stage 3b): для OK-видео ключ позиции — "ok_<movieId>",
        // т.к. ownerId/videoId из VK не соответствуют реальному OK movie.
        val metaPos = okMetadata
        if (metaPos != null) "ok_${metaPos.movieId}"
        else re.pinok.media.PlaybackPositionStore.videoKey(resolvedVideo.ownerId, resolvedVideo.id)
    }

    // ── ExoPlayer ──────────────────────────────────────────────────
    // Fix #336: создаём плеер с URL из selectedQualityIndex (учитывает pref
    // пользователя), а НЕ с firstOrNull() (всегда максимальное качество).
    // selectedQualityIndex синхронно вычислен выше из prefsSnapshot, поэтому
    // к моменту remember(resolvedVideo) индекс уже корректен. Ручное переключение
    // качества идёт через switchQuality() (setMediaItem), а не через пересоздание
    // плеера — поэтому ключ только resolvedVideo.
    val exoPlayer = remember(resolvedVideo, okMetadata) {
        // Fix #VIDEO-BLOCK-ADS: рекламное видео заблокировано — НЕ создаём плеер
        // вовсе (не грузим медиа/не скачиваем). UI покажет заглушку вместо
        // воспроизведения. `video` по-прежнему открыт — просто не играет.
        if (adBlocked) {
            AppLog.i(TAG, "#VIDEO-BLOCK-ADS: ad video #${resolvedVideo.id} blocked (isAd=${resolvedVideo.isAd}, isPromoted=${resolvedVideo.isPromoted})")
            null
        } else {
        // #PIP-PAUSE-ON-NEW-VIDEO: открываем новое видео — приостанавливаем
        // активный PiP-плеер, чтобы не шли два потока одновременно.
        re.pinok.ui.videoplayer.VideoPipActivity.pauseActivePip()
        // #VIDEO-BG-KEEP (2026-09-12): после пересоздания активити в фоне
        // («Не сохранять действия»/агрессивный ROM) шина может держать ЖИВОЙ
        // плеер с этим же видео — переиспользуем его (воспроизведение не
        // прерывается, картинка вернётся через PlayerView.update), вместо
        // создания второго инстанса поверх играющего.
        val metaForBgKey = okMetadata
        val bgReuseKey = if (metaForBgKey != null) {
            "ok_${metaForBgKey.movieId}"
        } else {
            re.pinok.media.PlaybackPositionStore.videoKey(resolvedVideo.ownerId, resolvedVideo.id)
        }
        val bgLivePlayer = VideoPlaybackBus.livePlayerFor(bgReuseKey)
        if (bgLivePlayer != null) {
            // P0.31 #VIDEO-BG-KEEP-FIX: проверяем что URL живого плеера совпадает с
            // currentQualityUrl. Если resolvedVideo обновился (video.get вернул свежие
            // files), но bgLivePlayer играет старый URL (okcdn) → НЕ переиспользуем,
            // создаём новый плеер с правильным mp4 URL.
            val bgCurrentUrl = try { bgLivePlayer.currentMediaItem?.localConfiguration?.uri?.toString() } catch (_: Exception) { null }
            val newUrl = qualityOptions.getOrNull(selectedQualityIndex)?.url
            if (bgCurrentUrl != null && newUrl != null && bgCurrentUrl == newUrl) {
                AppLog.i(TAG, "#VIDEO-BG-KEEP: reusing live background player (key=$bgReuseKey, url match)")
                return@remember bgLivePlayer
            } else {
                AppLog.i(TAG, "#VIDEO-BG-KEEP: URL mismatch (bg=${bgCurrentUrl?.take(60)}, new=${newUrl?.take(60)}) — creating new player")
                // #POS-SUBSTITUTE (2026-12-07): перед release фиксируем позицию
                // устаревшего фонового плеера (он продолжал играть на блокировке;
                // наш while-loop уже не пишет в store). Иначе restore возьмёт
                // sharedPositionMs, замороженный на моменте блокировки → прыжок назад.
                try {
                    val bgPos = bgLivePlayer.currentPosition
                    val bgDur = bgLivePlayer.duration
                    if (bgPos > 3000L) {
                        re.pinok.media.PlaybackPositionStore.savePosition(bgReuseKey, bgPos)
                        re.pinok.media.PlaybackPositionStore.flush()
                        VideoPlaybackBus.updatePosition(bgPos, bgDur.coerceAtLeast(0L), false, bgReuseKey)
                        AppLog.i(TAG, "#POS-SUBSTITUTE: saved live bg position ${bgPos}ms (key=$bgReuseKey) before release")
                    }
                } catch (e: Exception) {
                    AppLog.w(TAG, "#POS-SUBSTITUTE: failed to read bg position: ${e.message}")
                }
                bgLivePlayer.release()
                VideoPlaybackBus.clearLivePlayer(bgReuseKey)
            }
        }
        // #VIDEO-ADAPTIVE-KEY (Step 3): кэшируем firstAdaptiveEntry один раз —
        // используется и для URL fallback, и для MIME-ключа (mimeFor по реальному
        // ключу dash_webm/hls_ondemand/... для VK CDN URL с query-only типом).
        val adaptiveEntry = firstAdaptiveEntry(resolvedVideo.files)
        val url = if (isLocalPlayback) {
            "file://${localFile.absolutePath}"
        } else if (selectedHls && hlsUrl != null) {
            // #VIDEO-HLS-AUTOPROMO (Step 2a): selectedHls=true (auto-promo для
            // длинных видео или ручной выбор «Авто») — стартуем с настоящего HLS
            // m3u8. MIME будет APPLICATION_M3U8 (mimeFor("hls", url) ниже).
            hlsUrl
        } else {
            // P0.31 #VIDEO-NO-PLAYER-URL (2026-10): убран resolvedVideo.player из
            // fallback chain. VK player URL (okcdn.ru/video_ext.php) НЕ playable
            // напрямую ExoPlayer'ом — всегда 403/HTML. Раньше: qualityOptions пустой
            // → firstAdaptiveUrl null → брался resolvedVideo.player (okcdn) → 403.
            // Теперь: если qualityOptions/adaptive пусты → url=null → ExoPlayer не
            // создаётся → ждём video.get/shortVideo.get → resolvedVideo обновится →
            // qualityOptions заполнятся mp4_* → ExoPlayer создастся с рабочим URL.
            qualityOptions.getOrNull(selectedQualityIndex)?.url
                ?: okHlsForFallback
                ?: adaptiveEntry?.second
            // P0.31: убран ?: resolvedVideo.player?.takeIf { !isHtmlEmbedUrl(it) }
            // VK player URL (okcdn) проходит isHtmlEmbedUrl=false, но всё равно 403.
        }
        if (url == null) {
            AppLog.w(TAG, "No video URL — ExoPlayer not created (platform=${resolvedVideo.videoPlatform}, player=${resolvedVideo.player?.take(60)})")
            null
        } else {
            // #LONGVIDEO-DIAG (fix 2026-12-02): для длинных видео (>30 мин, только
            // адаптивные ключи) логируем полную цепочку выбора источника, чтобы по
            // logcat понять, какой URL/mime уходит в ExoPlayer и не виснет ли он.
            val diagFiles = resolvedVideo.files
            val diagDurationSec = resolvedVideo.duration
            val diagIsLong = diagDurationSec > 30 * 60
            val diagOnlyAdaptive = diagFiles != null && diagFiles.none { it.key.startsWith("mp4_") }
            if (diagIsLong || diagOnlyAdaptive) {
                val diagAdaptiveKey = adaptiveEntry?.first
                val diagAdaptiveIsManifest = adaptiveEntry?.second?.let {
                    it.contains("m3u8", ignoreCase = true) || it.contains(".mpd", ignoreCase = true) ||
                        it.contains("dash_webm", ignoreCase = true)
                } ?: false
                // МИМИК: повторяем mimeKey-логику из блока ниже (без побочных эффектов),
                // чтобы в логе был точный mime, с которым ExoPlayer создаёт источник.
                val diagMimeKey: String? = when {
                    isLocalPlayback -> null
                    selectedHls && hlsUrl != null -> "hls"
                    else -> qualityOptions.getOrNull(selectedQualityIndex)?.key ?: adaptiveEntry?.first
                }
                AppLog.i(
                    TAG,
                    "#LONGVIDEO-DIAG url-select video#${resolvedVideo.id} dur=${diagDurationSec}s long=$diagIsLong " +
                        "onlyAdaptive=$diagOnlyAdaptive selectedHls=$selectedHls hlsUrl=${hlsUrl?.take(40) ?: "null"} " +
                        "qualityIdx=$selectedQualityIndex opt=${qualityOptions.getOrNull(selectedQualityIndex)?.key ?: "null"} " +
                        "adaptiveKey=$diagAdaptiveKey adaptiveIsManifest=$diagAdaptiveIsManifest " +
                        "mimeKey=$diagMimeKey mime=${mimeFor(diagMimeKey, url)} files=${diagFiles?.keys} url=${url.take(60)}"
                )
            }
            val uri = Uri.parse(url)
            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            // #VIDEO-DASH-MIMEBYKEY: MIME по КЛЮЧУ выбранной опции (клипы → точный
            // DASH/HLS тип), а не только по URL. mp4_* → null (прогрессив без MIME).
            // #VIDEO-HLS-AUTOPROMO: при selectedHls → ключ "hls" → APPLICATION_M3U8.
            // #VIDEO-ADAPTIVE-KEY (Step 3): при fallback на firstAdaptiveEntry →
            // реальный ключ (dash_webm/hls_ondemand/...) → точный MIME даже для VK
            // CDN URL, где тип манифеста спрятан в query-params (не в pathname).
            val mimeKey: String? = when {
                isLocalPlayback -> null
                selectedHls && hlsUrl != null -> "hls"
                else -> qualityOptions.getOrNull(selectedQualityIndex)?.key ?: adaptiveEntry?.first
            }
            mimeFor(mimeKey, url)?.let { mediaItemBuilder.setMimeType(it) }
            // #VIDEO-LIVE (Step 5): для live-стримов задаём LiveConfiguration —
            // ExoPlayer корректно обрабатывает sliding window и target offset.
            // VK live = isLive==1 (Video.isLiveClip). Без этого ExoPlayer может
            // стартовать с начала окна вместо live-edge.
            if (resolvedVideo.isLiveClip) {
                mediaItemBuilder.setLiveConfiguration(
                    MediaItem.LiveConfiguration.Builder()
                        .setTargetOffsetMs(3_000L)
                        .build()
                )
            }
            val vkUa = VkUserAgent.get(context.applicationContext as android.app.Application)
            // #37: DefaultHttpDataSource.Factory() умеет ТОЛЬКО http:// и https://.
            // Для локальных file:// URI (скачанные видео) нужен DefaultDataSource.Factory
            // — он делегирует FileDataSource для file://, ContentDataSource для content://
            // и DefaultHttpDataSource для http(s)://. Без этого скачанные видео падали с
            // "FileURLConnection cannot be cast to java.net.HttpURLConnection".
            // OK-IMPL-1 (Stage 3b): OK CDN (ok8-8.vkuser.net) может принимать любой Referer,
            // а VK CDN (vk.ru) ТРЕБУЕТ Referer: https://m.vk.ru/ (иначе 400). m.vk.com →
            // m.vk.ru (VK давно переехал на m.vk.ru; m.vk.com редиректит туда же).
            //
            // P0.10 (Task 20, 2026-10-XX): DefaultHttpDataSource НЕ отправляет cookies
            // автоматически — VK CDN для приватных/канальных видео требует remixsid/
            // remixstid/remixstlid (антифрод-куки), без них mp4-URL видео из каналов
            // возвращает HTTP 400 (ERROR_CODE_IO_BAD_HTTP_STATUS). Перешли на
            // #MEDIA-NET (2026-12-21): OkHttpDataSource.Factory(SovaApp.mediaHttpClient) — OkHttpClient содержит
            // VkCookieJar, который подставляет живой VK cookie-set (из WebView
            // CookieManager) в исходящие запросы на vk.com/vk.ru. Образец:
            // PlayerService.kt:371-400 (audio-плеер). Fallback на DefaultHttpDataSource
            // если SovaApp ещё не инициализирован или OkHttp setup упал (ранние устройства).
            // CDN требует правильный Origin: https://vk.ru (см. HAR:
            // access-control-allow-origin) и Referer: m.vk.ru — без Origin CDN
            // отвечает HTTP 400 / HTML-страницей вместо медиа.
            val refererProps = mapOf("Referer" to "https://m.vk.ru/", "Origin" to "https://vk.ru")
            // #MEDIA-NET (2026-12-21): изолированный клиент — cancelAll общего httpClient больше не рвёт видео-стрим.
            val app = context.applicationContext as? SovaApp
            val httpFactory = if (app != null && app.isMediaHttpClientInitialized()) {
                try {
                    OkHttpDataSource.Factory(app.mediaHttpClient)
                        .setUserAgent(vkUa)
                        .setDefaultRequestProperties(refererProps)
                } catch (e: Exception) {
                    AppLog.w(TAG, "OkHttpDataSource setup failed, fallback to DefaultHttpDataSource: ${e.message}")
                    DefaultHttpDataSource.Factory()
                        .setUserAgent(vkUa)
                        .setDefaultRequestProperties(refererProps)
                }
            } else {
                AppLog.w(TAG, "SovaApp not initialized, fallback to DefaultHttpDataSource (no cookies)")
                DefaultHttpDataSource.Factory()
                    .setUserAgent(vkUa)
                    .setDefaultRequestProperties(refererProps)
            }
            val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
            // #VIDEO-SERIES: в режиме плейлиста строим List<MediaItem> для всех
            // эпизодов альбома. Стартовый (idx==startIndex) использует уже построенный
            // mediaItemBuilder (со всей логикой selectedHls/qualityOptions/mimeFor/
            // LiveConfig — #VIDEO-ADAPTIVE-KEY, #VIDEO-HLS-AUTOPROMO, #VIDEO-LIVE).
            // Остальные — через buildEpisodeMediaItem (упрощённый билд из files).
            // В режиме одиночного видео — listOf(один MediaItem) (прежнее поведение).
            // #VIDEO-SERIES: isSeriesMode = !playlist.isNullOrEmpty() → внутри
            // if (isSeriesMode) playlist смарт-кастится к non-null List<Video>
            // (контракт isNullOrEmpty { returns(false) implies (this != null) }).
            // Лишний seriesPlaylist-копия и `!= null`-чек убраны (были always-true).
            val mediaItems: List<MediaItem> = if (isSeriesMode) {
                val startItem = mediaItemBuilder.build()
                playlist.mapIndexed { idx, v ->
                    if (idx == startIndex) startItem
                    else buildEpisodeMediaItem(v) ?: startItem
                }
            } else {
                listOf(mediaItemBuilder.build())
            }
            ExoPlayer.Builder(context)
                // #VK-CHUNKLESS-PREP (2026-12-02): DefaultMediaSourceFactory в
                // ExoPlayer/Media3 уже использует setAllowChunklessPreparation(true)
                // по умолчанию для HLS и DASH — воспроизведение начинается БЕЗ
                // загрузки первого сегмента, только по манифесту. VK playerConfig:
                // sourceOpenTimeout=3000ms, useManagedMediaSource=true.
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                // #VIDEO-JITTER-DIAG (2026-12-04): ГЛАВНЫЙ плеер раньше НЕ задавал
                // TrackSelector/AdaptiveTrackSelection и BandwidthMeter — ExoPlayer
                // использовал дефолтный DefaultTrackSelector с агрессивным дефолтным
                // ABR, а каждый пересозданный плеер получал СВЕЖИЙ DefaultBandwidthMeter
                // (~1 Мбит/с). Отсюда «постоянные скачки качества/скорости даже на
                // Wi-Fi». Теперь: кастомный DefaultTrackSelector с AdaptiveTrackSelection
                // (гистерезис — медленно повышаем, ещё медленнее понижаем) + ОБЩИЙ
                // BandwidthMeter, который переживает пересоздания плеера.
                .setTrackSelector(
                    DefaultTrackSelector(
                        context,
                        AdaptiveTrackSelection.Factory(
                            /* minDurationForQualityIncreaseMs = */ 12_000,
                            /* maxDurationForQualityDecreaseMs = */ 25_000,
                            /* minTimeBetweenBufferReevaluationMs = */ 3_000,
                            /* bandwidthFraction = */ 0.9f,
                        ),
                    )
                )
                .setBandwidthMeter(VideoPlayerConfig.sharedVideoBandwidthMeter())
                // #VIDEO-NET + #LONGVIDEO-BUFFER: для видео >30мин — увеличенный
                // maxBuffer (90s Wi-Fi / 120s mobile), меньше ребуферингов на 1-5ч.
                .setLoadControl(
                    if (resolvedVideo.duration > 30 * 60) VideoPlayerConfig.defaultLoadControlLongContent()
                    else VideoPlayerConfig.defaultLoadControl()
                )
                .build().apply {
                    val self = this // non-null ref for lambdas inside apply
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .setUsage(C.USAGE_MEDIA)
                            .build(),
                        true
                    )
                    // #VIDEO-BG (2026-10-02): фоновое видео (lock-screen через
                    // VideoPlaybackService) не должно останавливаться из-за
                    // смены audio-роутинга, а при погашенном экране нужно не дать
                    // CPU уснуть для докачки сетевого потока.
                    setHandleAudioBecomingNoisy(false)
                    setWakeMode(VideoPlayerConfig.WAKE_MODE_NETWORK)
                    // #VIDEO-SERIES: setMediaItems для плейлиста (старт с startIndex,
                    // позиция 0 — позицию восстановит LaunchedEffect ниже из
                    // PlaybackPositionStore), setMediaItem для одиночного видео.
                    if (mediaItems.size > 1) {
                        setMediaItems(mediaItems, startIndex.coerceIn(0, mediaItems.lastIndex), 0L)
                    } else {
                        setMediaItem(mediaItems[0])
                    }
                    prepare()
                    // #VIDEO-AUTOPLAY: по умолчанию true (автостарт при открытии).
                    // При false — плеер готов, но ждёт нажатия play.
                    playWhenReady = autoplayEnabled
                    // W30-STABILITY: (пере)создание плеера — reapplied сохранённый
                    // rate. remember(resolvedVideo, okMetadata) пересоздаёт ExoPlayer
                    // после video.get-обновления/прихода OK-метаданных, и без этого
                    // скорость сбрасывалась в 1.0 («скачки скорости»).
                    setPlaybackSpeed(playbackRate)
                    // #PLYR-PATTERNS: reapply loop state при (пере)создании плеера —
                    // repeatMode у нового ExoPlayer дефолтный (REPEAT_MODE_OFF),
                    // поэтому если isLoop=true (пользователь включал «Повтор»),
                    // восстанавливаем REPEAT_MODE_ALL. Иначе остаётся OFF.
                    repeatMode = if (isLoop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                    // W30-STABILITY #QUALITY-PIN: начальное качество выбрано по pref
                    // пользователя — пиним ABR к его высоте (явный if по #NULL-ЯВНО).
                    val initOption = qualityOptions.getOrNull(selectedQualityIndex)
                    if (initOption != null) {
                        applyQualityPin(this, initOption.key)
                    } else {
                        applyQualityPin(this, null)
                    }
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            AppLog.e(TAG, "ExoPlayer error: ${error.errorCodeName}", error)
                            val isDecodingFailed = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                            // #CLIP-HLS-DASH-START: HTTP 400 (ProgressiveMediaPeriod на mp4)
                            // — типичная ошибка клипов VK. Обрабатываем отдельно от
                            // DECODING_FAILED и прочих ошибок (см. ниже).
                            val isHttpBadStatus = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                            // #HLS-MALFORMED (2026-10-06): CDN отдал HLS/DASH-URL как НЕ-манифест
                            // (HTML-страницу) — ExoPlayer: "Input does not start with #EXTM3U".
                            // Обрабатываем как HTTP 400: свежий video.get → перебор formatFallbackUrls.
                            val isMalformedManifest = error.errorCode ==
                                PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                            // #NET-GRACE: IO network error (TCP reset / connect failed / timeout)
                            // — кратковременная потеря сети. Обрабатываем grace-retry (prepare+seekTo),
                            // НЕ retryWithFreshUrl (который делает sync API call и падает при offline).
                            val isIoNetworkErrorVideo = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                            // #NET-RESUME: снапшот позиции при ошибке — плеер может уйти
                            // в STATE_IDLE, а позиция нужна для сохранения и автопродолжения.
                            val errPositionMs = self.currentPosition.coerceAtLeast(0L)
                            if (retryCount >= 5) {
                                // #VIDEO-TRAILER-FALLBACK (Step 4): copyright-restricted
                                // видео — VK отдаёт только 30s trailer URL в files["trailer"].
                                // После исчерпания всех retry (свежий video.get × 3 в
                                // retryWithFreshUrl + fallback форматы × N в onPlayerError)
                                // — играем трейлер, чтобы пользователь увидел хотя бы
                                // превью вместо чёрного экрана. isPlayingTrailer защищает
                                // от повторного входа (если трейлер тоже упадёт с ошибкой,
                                // не уходим в цикл «трейлер → ошибка → трейлер»).
                                val trailerUrl = resolvedVideo.files?.get("trailer")
                                if (trailerUrl != null && trailerUrl.isNotBlank() && !isPlayingTrailer) {
                                    playerError = "Видео недоступно. Воспроизводим трейлер…"
                                    isPlayingTrailer = true
                                    AppLog.i(TAG, "#VIDEO-TRAILER-FALLBACK: playing trailer for video #${resolvedVideo.id}")
                                    scope.launch {
                                        kotlinx.coroutines.delay(500L)
                                        try {
                                            // #VIDEO-TRAILER-FALLBACK: trailer URL от VK — обычно
                                            // прогрессивный mp4, но на всякий случай вычисляем MIME по
                                            // URL (m3u8/mpd), иначе ExoPlayer sniffer справится сам.
                                            val trailerUri = Uri.parse(trailerUrl)
                                            val trailerMediaItem = MediaItem.Builder()
                                                .setUri(trailerUri)
                                                .apply { mimeFor(null, trailerUrl)?.let { setMimeType(it) } }
                                                .build()
                                            self.setMediaItem(trailerMediaItem)
                                            self.prepare()
                                            self.playWhenReady = true
                                        } catch (e: Exception) {
                                            AppLog.w(TAG, "#VIDEO-TRAILER-FALLBACK: trailer playback failed: ${e.message}")
                                            playerError = "Не удалось воспроизвести видео"
                                        }
                                    }
                                } else {
                                    playerError = "Не удалось воспроизвести видео (кодек не поддерживается)"
                                }
                            } else if (isDecodingFailed) {
                                playerError = "Кодек не поддерживается. Пробую другой формат…"
                                val files = resolvedVideo.files
                                // Fix #337: отмечаем упавшее mp4-качество (HEVC не
                                // поддерживается устройством) — блокируем его повторный
                                // выбор в меню. Если падал сам HLS — mp4 не отмечаем.
                                if (!selectedHls) {
                                    val failedKey = qualityOptions.getOrNull(selectedQualityIndex)?.key
                                    if (failedKey != null) {
                                        failedQualities = failedQualities + failedKey
                                        AppLog.w(TAG, "Marked quality '$failedKey' as failed (codec unsupported)")
                                    }
                                }
                                // Сбрасываем индикатор переключения — дальше идёт
                                // fallback, он не должен висеть в "switching".
                                isSwitchingQuality = false
                                // FIX: VK "hls_ondemand" часто возвращает тот же raw URL (не .m3u8),
                                // а не настоящий HLS-плейлист. Поэтому на DECODING_FAILED пробуем:
                                // 1) Настоящий HLS (m3u8 URL)
                                // 2) Самое низкое mp4_ качество (обычно AVC, не HEVC 10-bit)
                                val realHlsEntry = files?.entries?.firstOrNull { (key, url) ->
                                    key in listOf("hls_ondemand", "hls") && url.contains("m3u8", ignoreCase = true)
                                }
                                val realHlsUrl = realHlsEntry?.value
                                if (realHlsUrl != null) {
                                    // MIME по ключу HLS-формата: URL содержит m3u8, но ключ точнее.
                                    // Локальная переменная — kotlin smart-cast уже знает entry non-null здесь.
                                    val hlsKey = realHlsEntry.key
                                    val savedPosition = self.currentPosition
                                    // W30-STABILITY: скорость читаем ДО перезагрузки
                                    // источника (инстанс тот же, но reapplied явно).
                                    val savedSpeed = self.playbackParameters.speed
                                    val mediaItem = MediaItem.Builder()
                                        .setUri(Uri.parse(realHlsUrl))
                                        // #VIDEO-DASH-MIMEBYKEY: MIME по ключу HLS-подобного
                                        // формата (URL содержит m3u8, но ключ точнее).
                                        .apply { mimeFor(hlsKey, realHlsUrl)?.let { setMimeType(it) } }
                                        .build()
                                    self.setMediaItem(mediaItem)
                                    self.prepare()
                                    self.seekTo(savedPosition)
                                    // W30-STABILITY: скорость выживает fallback —
                                    // «скачки скорости» при DECODING_FAILED недопустимы.
                                    self.setPlaybackSpeed(savedSpeed)
                                    // W30-STABILITY #QUALITY-PIN: пин пользователя
                                    // сохраняем — HLS адаптируется в пределах выбранной
                                    // высоты, а не по всему диапазону.
                                    val pinnedKey = qualityOptions.getOrNull(selectedQualityIndex)
                                    if (pinnedKey != null) {
                                        applyQualityPin(self, pinnedKey.key)
                                    } else {
                                        applyQualityPin(self, null)
                                    }
                                    retryCount++
                                    // Fix #337: синхронизируем выбор — теперь играет HLS.
                                    selectedHls = true
                                    AppLog.i(TAG, "DECODING_FAILED → real HLS: ${realHlsUrl.take(80)}")
                                } else {
                                    // Пробуем mp4 качества от самого низкого к самому высокому.
                                    // Низкие качества (240p, 360p) обычно используют AVC (H.264),
                                    // который поддерживается на всех устройствах, включая MediaTek.
                                    val fallbackEntry = files?.entries
                                        ?.filter { (key, _) -> key.startsWith("mp4_") }
                                        ?.sortedByDescending { (key, _) ->
                                            // Сортируем от самого низкого качества к высокому
                                            VideoQuality.KEYS.indexOf(key).takeIf { it >= 0 }
                                                ?: Int.MAX_VALUE
                                        }
                                        ?.firstOrNull()
                                    if (fallbackEntry != null) {
                                        val fallbackUrl = fallbackEntry.value
                                        val savedPosition = self.currentPosition
                                        // W30-STABILITY: скорость читаем ДО перезагрузки
                                        // источника — reapplied после prepare (см. ниже).
                                        val savedSpeed = self.playbackParameters.speed
                                        val mediaItem = MediaItem.Builder()
                                            .setUri(Uri.parse(fallbackUrl))
                                            .build()
                                        self.setMediaItem(mediaItem)
                                        self.prepare()
                                        self.seekTo(savedPosition)
                                        // W30-STABILITY: reapplied после fallback на mp4.
                                        self.setPlaybackSpeed(savedSpeed)
                                        retryCount++
                                        // Fix #337: синхронизируем индекс с играющим
                                        // fallback, чтобы меню показывало реальное качество.
                                        val fbIdx = qualityOptions.indexOfFirst { it.key == fallbackEntry.key }
                                        if (fbIdx >= 0) {
                                            selectedQualityIndex = fbIdx
                                            selectedHls = false
                                        }
                                        AppLog.i(TAG, "DECODING_FAILED → mp4 fallback: ${fallbackUrl.take(80)}")
                                    } else {
                                        retryWithFreshUrl(self)
                                    }
                                }
                            } else if (isHttpBadStatus) {
                                // FRESH-RESOLVE (2026-10-05): при ПЕРВОМ 400 идёт именно
                                // videoGetById (retryWithFreshUrl) — mp4/hls URL подписаны
                                // и истекают, свежий fetch даёт рабочие файлы. Раньше сразу
                                // перебирали СТАРЫЕ форматы (formatFallbackUrls) — они тоже
                                // протухшие, без толку. Вторая ступень (http400FreshAttempts>0):
                                // если свежий fetch всё равно 400 → перебор форматов.
                                // http400FreshAttempts ключён на `video` (не resolvedVideo),
                                // поэтому переживает пересоздание плеера и не даёт
                                // зациклиться "400 → fresh → плеер пересоздан → 400 → fresh…".
                                if (http400FreshAttempts < 1) {
                                    http400FreshAttempts += 1
                                    playerError = "Ошибка сети (HTTP 400). Запрашиваю свежие ссылки…"
                                    isSwitchingQuality = false
                                    retryWithFreshUrl(self)
                                } else {
                                    // #CLIP-HLS-DASH-START: VK-клипы не отдают прогрессивный
                                    // mp4 (ProgressiveMediaPeriod → HTTP 400) даже со свежими
                                    // files. Переключаемся на следующий формат по приоритету
                                    // HLS/DASH-адаптивные → низкий mp4 (formatFallbackUrls).
                                    // fallbackAttempt двигает индекс, чтобы не перезагружать
                                    // один и тот же URL в цикле; сбрасывается при STATE_READY.
                                    playerError = "Ошибка сети (HTTP 400). Пробую другой формат…"
                                    isSwitchingQuality = false
                                    val candidates = formatFallbackUrls(resolvedVideo.files)
                                    val failingUrl = self.currentMediaItem?.localConfiguration?.uri?.toString()
                                    val remaining = candidates.filter { (_, url) -> url != failingUrl }
                                    if (remaining.isNotEmpty()) {
                                        val nextIdx = fallbackAttempt.coerceAtMost(remaining.lastIndex)
                                        val nextEntry = remaining.getOrNull(nextIdx)
                                        if (nextEntry != null) {
                                            val (nextKey, nextUrl) = nextEntry
                                            fallbackAttempt += 1
                                            val savedPosition = self.currentPosition
                                            val savedSpeed = self.playbackParameters.speed
                                            val mediaItem = MediaItem.Builder()
                                                .setUri(Uri.parse(nextUrl))
                                                // #VIDEO-DASH-MIMEBYKEY: MIME по ключу формата.
                                                .apply { mimeFor(nextKey, nextUrl)?.let { setMimeType(it) } }
                                                .build()
                                            self.setMediaItem(mediaItem)
                                            self.prepare()
                                            self.seekTo(savedPosition)
                                            // W30-STABILITY: скорость выживает fallback по формату.
                                            self.setPlaybackSpeed(savedSpeed)
                                            // Качество пока не выбрано пользователем — ABR свободен.
                                            applyQualityPin(self, null)
                                            retryCount++
                                            selectedHls = false
                                            AppLog.i(TAG, "HTTP 400 → fallback format: ${nextUrl.take(80)}")
                                        } else {
                                            retryWithFreshUrl(self)
                                        }
                                    } else {
                                        retryWithFreshUrl(self)
                                    }
                                }
                            } else if (isMalformedManifest) {
                                // #HLS-MALFORMED (2026-10-06): сервер отдал HLS/DASH-URL как
                                // HTML/не-#EXTM3U. Как и при HTTP 400: сначала один свежий
                                // video.get (URL подписаны и истекают), затем перебор
                                // formatFallbackUrls — чтобы не висло на битом манифесте.
                                // Переиспользуем http400FreshAttempts (сбрасывается на
                                // STATE_READY), чтобы не зациклиться "malformed → fresh → плеер
                                // пересоздан → malformed → fresh…".
                                if (http400FreshAttempts < 1) {
                                    http400FreshAttempts += 1
                                    playerError = "Некорректный плейлист. Запрашиваю свежие ссылки…"
                                    isSwitchingQuality = false
                                    retryWithFreshUrl(self)
                                } else {
                                    playerError = "Некорректный плейлист. Пробую другой формат…"
                                    isSwitchingQuality = false
                                    val candidates = formatFallbackUrls(resolvedVideo.files)
                                    val failingUrl = self.currentMediaItem?.localConfiguration?.uri?.toString()
                                    val remaining = candidates.filter { (_, url) -> url != failingUrl }
                                    if (remaining.isNotEmpty()) {
                                        val nextIdx = fallbackAttempt.coerceAtMost(remaining.lastIndex)
                                        val nextEntry = remaining.getOrNull(nextIdx)
                                        if (nextEntry != null) {
                                            val (nextKey, nextUrl) = nextEntry
                                            fallbackAttempt += 1
                                            val savedPosition = self.currentPosition
                                            val savedSpeed = self.playbackParameters.speed
                                            val mediaItem = MediaItem.Builder()
                                                .setUri(Uri.parse(nextUrl))
                                                .apply { mimeFor(nextKey, nextUrl)?.let { setMimeType(it) } }
                                                .build()
                                            self.setMediaItem(mediaItem)
                                            self.prepare()
                                            self.seekTo(savedPosition)
                                            self.setPlaybackSpeed(savedSpeed)
                                            applyQualityPin(self, null)
                                            retryCount++
                                            selectedHls = false
                                            AppLog.i(TAG, "Malformed manifest → fallback format: ${nextUrl.take(80)}")
                                        } else {
                                            retryWithFreshUrl(self)
                                        }
                                    } else {
                                        retryWithFreshUrl(self)
                                    }
                                }
                            } else if (isIoNetworkErrorVideo && ioRetryCount < 2) {
                                // #NET-GRACE: IO network error (TCP/reset/timeout) → grace retry
                                // через prepare()+seekTo(pos), НЕ retryWithFreshUrl (sync API call
                                // падает при offline и блокирует UI). ExoPlayer сам ретраит сегмент
                                // на восстановившемся интерфейсе. 2 retry × 1.5с = 3с (синхрон с
                                // grace в NetworkObserver). После 2 неудач → fall through к else
                                // (retryWithFreshUrl / error UI).
                                ioRetryCount += 1
                                val attempt = ioRetryCount
                                // #NET-RESUME: позиция берётся из снапшота errPositionMs —
                                // тот же мгновенный срез, без повторного чтения у плеера.
                                val savedPosition = errPositionMs
                                val savedSpeed = self.playbackParameters.speed
                                // #NET-RESUME: помечаем сетевой сбой для автопродолжения —
                                // если grace-retry не спасёт, продолжим после возврата сети.
                                netResumePending = true
                                netResumePositionMs = errPositionMs
                                // #NET-RESUME: фиксируем позицию немедленно (savePosition +
                                // flush), чтобы не потерять её в STATE_IDLE при уходе с экрана.
                                re.pinok.media.PlaybackPositionStore.savePosition(videoPosKey, errPositionMs)
                                re.pinok.media.PlaybackPositionStore.flush()
                                AppLog.w(TAG, "#NET-GRACE: video IO network error (code=${error.errorCode} ${error.errorCodeName}) — retry $attempt/2 after 1.5s (no fresh fetch, pos=$savedPosition)")
                                playerError = "Сетевая ошибка — восстановление…"
                                isSwitchingQuality = false
                                scope.launch {
                                    try {
                                        kotlinx.coroutines.delay(1_500L)
                                        self.prepare()
                                        if (savedPosition > 1_000L) {
                                            try { self.seekTo(savedPosition) } catch (_: Exception) {}
                                        }
                                        self.setPlaybackSpeed(savedSpeed)
                                        AppLog.i(TAG, "#NET-GRACE: video retry $attempt/2 applied — prepare()+seekTo($savedPosition)")
                                    } catch (ce: kotlinx.coroutines.CancellationException) {
                                        // Compose scope cancelled (user navigated away / video changed) —
                                        // не логируем как failure, просто выходим.
                                        throw ce
                                    } catch (e: Exception) {
                                        AppLog.w(TAG, "#NET-GRACE: video retry $attempt/2 failed: ${e.message}")
                                    }
                                }
                            } else if (app?.networkObserver?.isOnline() == false) { // #NET-RESUME: сеть недоступна — ждём восстановления вместо тупика
                                waitingForNetwork = true
                                playerError = null
                            } else {
                                playerError = "Ошибка видео: ${error.errorCodeName}. Повторная попытка…"
                                retryWithFreshUrl(self)
                            }
                        }

                        // #VIDEO-JITTER-DIAG (2026-12-04): логируем КАЖДУЮ смену
                        // дорожки/качества (срабатывает, когда ABR переключается между
                        // rendition'ами HLS/DASH). По этому логу видно, «прыгает» ли
                        // качество и как часто. Раньше в logcat вообще не было видно
                        // смен качества — только состояние READY/BUFFERING.
                        override fun onTracksChanged(tracks: Tracks) {
                            var label = "none"
                            run outer@{
                                tracks.groups.forEach { group ->
                                    for (i in 0 until group.length) {
                                        val fmt = group.getTrackFormat(i)
                                        if (group.isTrackSelected(i) &&
                                            fmt.sampleMimeType?.startsWith("video/") == true
                                        ) {
                                            val h = fmt.height
                                            val w = fmt.width
                                            val br = fmt.bitrate
                                            label = if (h > 0 && w > 0) {
                                                if (br > 0) "${w}x$h @${br / 1000}k" else "${w}x$h"
                                            } else if (br > 0) {
                                                "@${br / 1000}k"
                                            } else {
                                                "(video)"
                                            }
                                            return@outer
                                        }
                                    }
                                }
                            }
                            AppLog.i(
                                TAG,
                                "#VIDEO-JITTER-DIAG tracks video#${resolvedVideo.id} sel=$label " +
                                    "pos=${self.currentPosition / 1000}s " +
                                    "url=${self.currentMediaItem?.localConfiguration?.uri?.toString()?.take(50)}"
                            )
                            // #NO-ADAPTIVE-QUALITY 2026-12-17: пиним ОДНУ video-дорожку
                            // через TrackSelectionOverride → ABR не переключает rendition'ы
                            // HLS/DASH автоматически (fix audio ducking on quality switch).
                            // preferredHeight: при selectedHls (Авто) — null → выбираем
                            // максимальную поддерживаемую дорожку; иначе высота из ключа
                            // выбранного качества (mp4_720 → 720).
                            val pinKey = if (selectedHls) null else qualityOptions.getOrNull(selectedQualityIndex)?.key
                            val pinHeight = pinKey?.substringAfter("_")?.toIntOrNull()
                            pinVideoTrackNonAdaptive(self, tracks, pinHeight)
                            // #NO-ADAPTIVE-AUDIO 2026-12-18: пин аудио-дорожки
                            // (highest bitrate, язык сохранён) — устраняет
                            // авто-изменение качества звука и скачки громкости
                            // между rendition'ами HLS/DASH.
                            pinAudioTrackNonAdaptive(self, tracks)
                        }

                        override fun onPlaybackStateChanged(state: Int) {
                            // #MINI-PROGRESS (2026-12-22): фиксируем состояние плеера в
                            // compose-state (гардь мини-полосы: IDLE/ENDED — полоса скрыта).
                            playbackState = state
                            // #VIDEO-JITTER-DIAG (2026-12-04): теперь логируем переходы
                            // READY/BUFFERING для ВСЕХ видео, а не только длинных.
                            // Частые BUFFERING на фоне смен качества = «скачки скорости».
                            if (state == Player.STATE_BUFFERING || state == Player.STATE_READY) {
                                AppLog.i(
                                    TAG,
                                    "#VIDEO-JITTER-DIAG state video#${resolvedVideo.id} " +
                                        "stName=${if (state == Player.STATE_READY) "READY" else "BUFFERING"} " +
                                        "pos=${self.currentPosition / 1000}s buf=${self.bufferedPosition / 1000}s " +
                                        "url=${self.currentMediaItem?.localConfiguration?.uri?.toString()?.take(50)}"
                                )
                            }
                            // #STALL-JUMP (2026-12-22): gapJump на ВХОДЕ в буферизацию —
                            // порт xgplayer gapJump (packages/xgplayer/src/plugins/gapJump/
                            // index.js): буфер упёрся в playhead (bufferedPosition -
                            // currentPosition не больше 0.3с — gapDetectionThreshold), а
                            // впереди есть контент (bufferedPosition < duration - 0.5с) —
                            // ОДИН микропрыжок bufferedPosition + 0.1с за эпизод
                            // буферизации, не дожидаясь 15с waitingTimeoutJump. Повторный
                            // вход в буферизацию без READY — только эскалация из tick-цикла
                            // ниже (одна попытка на эпизод). Гардь: автостарт (hasStarted —
                            // на prepare буфера ещё нет и прыгать некуда), скраб (1с после
                            // пользовательского seek), isLoadingVideo/isSwitchingQuality
                            // (плеер пересоздаётся/переготавливается своими механизмами).
                            if (state == Player.STATE_BUFFERING && self.playWhenReady &&
                                !isLoadingVideo && !isSwitchingQuality && hasStarted &&
                                !stallGapJumped &&
                                android.os.SystemClock.elapsedRealtime() - lastUserSeekAtMs >= STALL_USER_SEEK_GUARD_MS
                            ) {
                                val gapCur = self.currentPosition
                                val gapBuffered = self.bufferedPosition
                                val gapDuration = self.duration
                                if (gapCur > 0L && gapDuration != C.TIME_UNSET && gapDuration > 0L &&
                                    gapBuffered >= gapCur && gapBuffered - gapCur <= STALL_GAP_MAX_MS &&
                                    gapBuffered < gapDuration - STALL_GAP_TAIL_GUARD_MS
                                ) {
                                    AppLog.i(TAG, "#STALL-JUMP: gap jump to buffered edge ${gapBuffered}ms (pos=$gapCur, ahead=${gapBuffered - gapCur}ms)")
                                    self.seekTo(gapBuffered + STALL_GAP_SEEK_EXTRA_MS)
                                    stallGapJumped = true
                                    stallBufferTicks = 0
                                }
                            }
                            if (state == Player.STATE_READY) {
                                // #STALL-JUMP (2026-12-22): READY — полный сброс анти-
                                // зависания: аналог PLAYING/CANPLAY в xgplayer, отменяющих
                                // waiting-таймер и gap-флаг (jumpCnt = 0).
                                stallAttempts = 0
                                stallGapJumped = false
                                stallBufferTicks = 0
                                playerError = null
                                hasStarted = true
                                // #VOL-SYNC (2026-12-08): при смене качества ABR audio
                                // renderer пересоздаётся → volume может сброситься на
                                // некоторых устройствах. Явно применяем текущий volume
                                // (учитывая mute) при каждом STATE_READY.
                                self.volume = if (isMuted) 0f else volume
                                // #CLIP-HLS-DASH-START: успешное воспроизведение — сбрасываем
                                // счётчик fallback-форматов (HTTP 400), чтобы следующая
                                // ошибка снова начинала перебор с первого формата.
                                fallbackAttempt = 0
                                // FRESH-RESOLVE: воспроизведение пошло — сбрасываем лимит
                                // свежих video.get на ошибку. Следующий 400 в этой сессии
                                // снова получит один свежий fetch, а не уйдёт сразу в fallback.
                                http400FreshAttempts = 0
                                // #NET-GRACE: успешное воспроизведение — сбрасываем счётчик
                                // IO-network retry. Следующая транзиентная ошибка снова получит
                                // 2 grace-попытки.
                                ioRetryCount = 0
                                // #NET-RESUME: воспроизведение восстановилось — снимаем
                                // оффлайн-ожидание и пометку автопродолжения (иначе оверлей
                                // «Нет сети» останется висеть после самовосстановления плеера).
                                waitingForNetwork = false
                                netResumePending = false
                                netResumePositionMs = -1L
                            }
                        }

                        // #VIDEO-SERIES: при авто-переходе на следующий эпизод
                        // (STATE_ENDED → ExoPlayer сам двигает currentMediaItemIndex
                        // при REPEAT_MODE_OFF) обновляем currentEpisodeIndex — он
                        // фидит overlay «Эпизод N/M» и enabled-состояние next/prev.
                        // reason: TRANSITION_REASON_AUTO/SEEK/REPEAT/REMOVE — нам
                        // неважно, во всех случаях индекс обновляется.
                        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                            // #STALL-JUMP (2026-12-22): смена item — новый эпизод
                            // воспроизведения, счётчики с чистого листа.
                            stallAttempts = 0
                            stallGapJumped = false
                            stallBufferTicks = 0
                            if (isSeriesMode) {
                                currentEpisodeIndex = self.currentMediaItemIndex
                                AppLog.d(TAG, "#VIDEO-SERIES: episode transition → idx=${self.currentMediaItemIndex} (reason=$reason)")
                            }
                        }

                        override fun onIsPlayingChanged(playing: Boolean) {
                            isPlaying = playing
                            if (playing) hasStarted = true
                        }
                    })
                    // #FOCUS-RESUME (2026-12-21): отслеживаем паузу из-за перманентного
                    // AUDIOFOCUS_LOSS. Перманентный лосс media3 обрабатывает как
                    // playWhenReady=false с причиной PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
                    // и НЕ авторезюмит — вот почему видео умирало до конца сессии.
                    // Однострочная семантика: флаг true ТОЛЬКО для фокус-лосс-паузы;
                    // любая другая пауза (пользователь, гарнитура, код) или любое
                    // возобновление сбрасывают флаг.
                    addListener(object : Player.Listener {
                        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                            // #STALL-JUMP (2026-12-22): новый эпизод воспроизведения
                            // (playWhenReady -> true после паузы) — сброс попыток и
                            // gap-флага, как PLAYING в xgplayer waitingTimeoutJump.
                            if (playWhenReady) {
                                stallAttempts = 0
                                stallGapJumped = false
                                stallBufferTicks = 0
                            }
                            VideoPlaybackBus.focusLostPaused =
                                !playWhenReady &&
                                    reason == androidx.media3.common.Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
                            if (VideoPlaybackBus.focusLostPaused) {
                                AppLog.i(TAG, "#FOCUS-RESUME: paused by AUDIOFOCUS_LOSS — auto-resume scheduled on ON_START")
                            }
                        }
                    })
                    AppLog.i(TAG, "ExoPlayer created for video #${resolvedVideo.id} url=$url")
                }
            }
        }
    }

    // #39 C2: restore + save playback position for video.
    var positionRestored by remember(resolvedVideo) { mutableStateOf(false) }
    // #LOCK-RESUME-FIX (2026-12-13): запоминаем playWhenReady на момент ON_STOP
    // (до возможного pause). На ON_START resume только если ИГРАЛО до блокировки,
    // а не по autoplayEnabled (настройка автозапуска при открытии — не пауз-память).
    var wasPlayingBeforeStop by remember { mutableStateOf(false) }
    var lastVideoSaveTs by remember { mutableLongStateOf(0L) }

    // Update position/state for custom controls + save/restore playback position (#39 C2)
    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) return@LaunchedEffect
        // W30-2 #VIDEO-BACKGROUND (контракт §2.4): плеер создан и настроен —
        // регистрируем его в VideoPlaybackBus (W30-3 строит MediaSession +
        // lock-screen уведомление поверх этого инстанса). Заголовок — title
        // видео или честный дефолт «Видео».
        VideoPlaybackBus.onPlayerReady(
            context,
            exoPlayer,
            if (resolvedVideo.title.isBlank()) "Видео" else resolvedVideo.title,
            videoPosKey,
        )
        // #NOTIFY-PIP: сохраняем метаданные для запуска PiP из onDispose
        // (когда deep-link навигирует прочь — VideoPlayerScope недоступен).
        // URL берём из ExoPlayer's currentMediaItem (val url из line 1243 вне scope).
        val pipUrl = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString()
        if (!pipUrl.isNullOrBlank()) {
            VideoPlaybackBus.setVideoMeta(
                pipUrl,
                if (resolvedVideo.title.isBlank()) "Видео" else resolvedVideo.title,
                resolvedVideo.ownerId,
                resolvedVideo.id,
                playbackRate,
                resolvedVideo.duration,
            )
        }
        while (true) {
            if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                currentPositionMs = exoPlayer.currentPosition.toFloat()
                bufferedPositionMs = exoPlayer.bufferedPosition.toFloat()
                durationMs = exoPlayer.duration.toFloat()
                isPlaying = exoPlayer.isPlaying
                // #GLOBAL-POSITION: пишем актуальную позицию в VideoPlaybackBus —
                // PiP и фоновый сервис читают отсюда при переключении режима.
                // #POS-KEY: вместе с позицией фиксируем ключ видео, чтобы restore
                // чужого видео не перемотал на эту позицию.
                VideoPlaybackBus.updatePosition(
                    exoPlayer.currentPosition.coerceAtLeast(0L),
                    exoPlayer.duration.coerceAtLeast(0L),
                    exoPlayer.isPlaying,
                    videoPosKey,
                )

// #39 C2 + #GLOBAL-POSITION + #POS-LOCK-FIX: restore once after STATE_READY.
                // Приоритет:
                //   1) живой/переиспользованный плеер (продолжал играть в фоне на
                //      блокировке) — его позиция актуальна, НЕ трогаем: seekTo
                //      отбросил бы видео НАЗАД к моменту блокировки (#POS-LOCK-FIX);
                //   2) глобальная позиция из VideoPlaybackBus (PiP/фон играл);
                //   3) сохранённая позиция из PlaybackPositionStore;
                //   4) 0.
                if (!positionRestored && exoPlayer.playbackState == Player.STATE_READY && durationMs > 0) {
                    val livePos = exoPlayer.currentPosition
                    val globalPos = VideoPlaybackBus.sharedPositionMs
                    // #POS-KEY (2026-12-07): глобальная позиция принадлежит ключу
                    // videoPosKey — иначе видео B перемотается на позицию видео A.
                    val globalKeyMatches = VideoPlaybackBus.sharedPositionKey == videoPosKey
                    val saved = re.pinok.media.PlaybackPositionStore.getPosition(videoPosKey)
                    if (livePos > 1000L) {
                        AppLog.i(TAG, "#POS-LOCK-FIX: skip restore — live player at ${livePos}ms (global=${globalPos}ms saved=${saved}ms)")
                    } else {
                        val restorePos = when {
                            globalKeyMatches && globalPos > 3000L && globalPos < (durationMs * 0.95f).toLong() -> {
                                AppLog.i(TAG, "#GLOBAL-POSITION: restoring from VideoPlaybackBus: ${globalPos}ms")
                                globalPos
                            }
                            saved > 3000L && saved < (durationMs * 0.95f).toLong() -> {
                                AppLog.i(TAG, "Restored video position: ${saved}ms")
                                saved
                            }
                            else -> 0L
                        }
                        if (restorePos > 0L) {
                            // #STALL-JUMP (2026-12-22): программный seek восстановления
                            // позиции — отметка для гарди скраба, gapJump на старте не нужен.
                            lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                            exoPlayer.seekTo(restorePos)
                        }
                    }
                    positionRestored = true
                }

                // #39 C2: save position every 5s while playing.
                val now = System.currentTimeMillis()
                if (isPlaying && now - lastVideoSaveTs > 5000L && currentPositionMs > 3000f) {
                    re.pinok.media.PlaybackPositionStore.savePosition(videoPosKey, currentPositionMs.toLong())
                    lastVideoSaveTs = now
                }
            }
            delay(200)
        }
    }

    // #NET-RESUME: автопродолжение воспроизведения после восстановления сети.
    // Коллектим СУЩЕСТВУЮЩИЙ isOnlineFlow из SovaApp.networkObserver (свой
    // ConnectivityManager НЕ регистрируем — паттерн как в SovaApp keepAliveScope).
    // При возврате сети и плеере в STATE_IDLE (упал после сетевой ошибки) —
    // prepare + seekTo на сохранённую позицию + play. VK-стиль: без тупика
    // «Повторить», оверлей «Нет сети» уходит сам.
    LaunchedEffect(exoPlayer) {
        app.networkObserver.isOnlineFlow.collect { online ->
            if (!online) return@collect
            val p = exoPlayer ?: return@collect
            val idle = p.playbackState == Player.STATE_IDLE
            if (waitingForNetwork || (netResumePending && idle)) {
                val resumePos = if (netResumePositionMs > 1_000L) netResumePositionMs
                else re.pinok.media.PlaybackPositionStore.getPosition(videoPosKey) // #NET-RESUME: fallback на сохранённую позицию
                if (idle) {
                    try {
                        val savedSpeed = p.playbackParameters.speed
                        p.prepare()
                        if (resumePos > 1_000L) p.seekTo(resumePos)
                        p.setPlaybackSpeed(savedSpeed)
                        p.playWhenReady = true
                    } catch (_: Exception) {
                        // #NET-RESUME: плеер мог быть освобождён — молча выходим
                    }
                }
                ioRetryCount = 0
                stallBufferTicks = 0
                stallAttempts = 0
                stallGapJumped = false
                playerError = null
                waitingForNetwork = false
                netResumePending = false
                netResumePositionMs = -1L
            }
        }
    }

    // ── #STALL-JUMP (2026-12-22): анти-зависание плеера ───────────────────────
    // Порт механики xgplayer waitingTimeoutJump (packages/xgplayer/src/plugins/
    // waitingTimeoutJump/index.js). При непрерывной буферизации ExoPlayer иногда
    // замораживает докачку: currentPosition стоит, bufferedPosition не растёт
    // (застрявший сегмент, мёртвый CDN-коннект). seek вперёд заставляет
    // ExoPlayer заново открыть соединение и запросить данные с новой позиции —
    // докачка перезапускается. Микропрыжок по краю буфера (gapJump) делается
    // сразу при входе в буферизацию — см. Player.Listener в блоке создания
    // плеера. Здесь только эскалация: STATE_BUFFERING непрерывно не меньше
    // STALL_WAIT_MS (15s, waitingTime) → seek currentPosition + jumpSize *
    // (попытка): 2/4/6/8с (jumpSize: 2s, максимум jumpCntMax: 4 попытки).
    // После исчерпания попыток эстафета передаётся СУЩЕСТВУЮЩЕМУ
    // retryWithFreshUrl — тому же триггеру, что используют пути ошибок и
    // #NET-GRACE (fresh video.get x3 → trailer-fallback → error UI); свой
    // механизм поверх не придумываем.
    LaunchedEffect(exoPlayer) {
        val player = exoPlayer ?: return@LaunchedEffect
        // Новый или пересозданный плеер — счётчики с чистого листа.
        stallBufferTicks = 0
        stallAttempts = 0
        stallGapJumped = false
        while (isActive) {
            delay(1000L)
            try {
                val state = player.playbackState
                // STATE_IDLE (reset/пересоздание источника) и STATE_ENDED (конец
                // плейлиста) — не прыгаем, счётчик непрерывной буферизации в ноль.
                if (state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
                    stallBufferTicks = 0
                    continue
                }
                // retryWithFreshUrl в процессе (isLoadingVideo) или смена качества
                // (isSwitchingQuality) — плеер будет пересоздан/переготовлен, счётчик
                // непрерывной буферизации не имеет смысла.
                if (isLoadingVideo || isSwitchingQuality) {
                    stallBufferTicks = 0
                    continue
                }
                // Гардь скраба (условие 5): 1с после пользовательского seek
                // буферизацию «зависанием» не считаем.
                val scrubbing = android.os.SystemClock.elapsedRealtime() - lastUserSeekAtMs < STALL_USER_SEEK_GUARD_MS
                if (state == Player.STATE_BUFFERING && player.playWhenReady && !scrubbing) {
                    // Непрерывная буферизация — тик 1с (waitingTime xgplayer).
                    stallBufferTicks++
                } else {
                    // Буферизация прервалась (или пауза) — непрерывность нарушена.
                    stallBufferTicks = 0
                }
                if (state == Player.STATE_BUFFERING && player.playWhenReady &&
                    stallBufferTicks >= STALL_WAIT_MS / 1000L
                ) {
                    val duration = player.duration
                    // duration <= 0 или TIME_UNSET — live или неизвестная
                    // длительность: прыгать некуда, не вмешиваемся.
                    if (duration == C.TIME_UNSET || duration <= 0L) continue
                    if (stallAttempts < STALL_MAX_ATTEMPTS) {
                        // waitingTimeoutJump: эскалация размера прыжка,
                        // в xgplayer jumpSize * (jumpCnt + 1) даёт 2/4/6/8с.
                        val delta = STALL_JUMP_BASE_MS * (stallAttempts + 1)
                        val target = minOf(player.currentPosition + delta, duration - 1000L)
                        if (target > player.currentPosition) {
                            AppLog.i(TAG, "#STALL-JUMP: stall jump +${delta}ms to ${target}ms (pos=${player.currentPosition}, attempt=${stallAttempts + 1} of $STALL_MAX_ATTEMPTS)")
                            player.seekTo(target)
                            stallAttempts++
                            stallBufferTicks = 0
                        }
                    } else if (playerError == null) {
                        // 4 попытки (jumpCntMax) исчерпаны, буферизация продолжается —
                        // эстафета существующему retryWithFreshUrl (тот же триггер, что
                        // у путей ошибок и #NET-GRACE). Повторный вызов подавлен:
                        // isLoadingVideo поднимается внутри retryWithFreshUrl, а
                        // терминальный playerError (x3 + трейлер исчерпаны) гардится.
                        stallBufferTicks = 0
                        if (!app.networkObserver.isOnline()) { // #NET-RESUME: при обрыве сети не бьём в API — переходим в ожидание
                            waitingForNetwork = true
                            netResumePending = true
                            netResumePositionMs = player.currentPosition.coerceAtLeast(0L)
                            playerError = null
                        } else {
                            AppLog.i(TAG, "#STALL-JUMP: $STALL_MAX_ATTEMPTS jumps did not help — hand off to retryWithFreshUrl")
                            retryWithFreshUrl(player)
                        }
                    }
                }
            } catch (_: IllegalStateException) {
                // Плеер released во время монитора (пересоздание, уход с экрана)
                // — выходим: LaunchedEffect перезапустится с новым плеером.
                break
            }
        }
    }

    fun switchQuality(newIndex: Int) {
        val player = exoPlayer ?: return
        val option = qualityOptions.getOrNull(newIndex) ?: return
        // Fix #337: не пытаемся переключиться на качество, которое уже упало
        // с DECODING_FAILED (HEVC не поддерживается устройством) — иначе
        // зацикливание: setMediaItem → fail → fallback → снова. Пункт в меню
        // тоже залочен (disabled), но это защита на случай прямого вызова.
        if (option.key in failedQualities) {
            AppLog.w(TAG, "Skip switch to ${option.key} — already failed (codec unsupported)")
            return
        }
        // Сначала фиксируем выбор (даже если URL совпадает — подсветка должна
        // соответствовать нажатому пункту), затем сбрасываем HLS-флаг.
        selectedQualityIndex = newIndex
        selectedHls = false
        val newUrl = option.url
        val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
        if (currentUri == newUrl) return

        AppLog.i(TAG, "Switching quality → ${option.label}")
        val savedPosition = player.currentPosition
        val wasPlaying = player.playWhenReady
        isSwitchingQuality = true

        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(newUrl))
        // #VIDEO-DASH-MIMEBYKEY: MIME по ключу выбранного качества (клипы → точный
        // DASH/HLS тип; mp4_* → null = прогрессив без явного MIME).
        mimeFor(option.key, newUrl)?.let { mediaItemBuilder.setMimeType(it) }
        // #VIDEO-SERIES: в режиме плейлиста setMediaItem заменил бы ВЕСЬ плейлист
        // на один MediaItem → серия сломалась. Используем replaceMediaItem — он
        // подменяет ТОЛЬКО текущий MediaItem (на startIndex), сохраняя остальные
        // эпизоды. Позицию восстанавливаем seekTo(savedPosition) в onPlaybackStateChanged.
        // Вне серии — прежнее поведение (setMediaItem, плеер на одно видео).
        if (isSeriesMode) {
            player.replaceMediaItem(player.currentMediaItemIndex, mediaItemBuilder.build())
        } else {
            player.setMediaItem(mediaItemBuilder.build())
        }
        player.prepare()

        // W30-STABILITY: перезагрузка источника — reapplied сохранённый rate,
        // иначе скорость сбрасывается в 1.0 при каждой смене качества.
        // #SPEED-HANDOFF 2026-12-17 скорость reapplied после prepare() на живом
        // плеере — audio session stable, без recreate (fix audio ducking).
        player.setPlaybackSpeed(playbackRate)
        // W30-STABILITY #QUALITY-PIN: ручной выбор конкретного качества пинит
        // ABR — между ручными сменами плеер не должен сам прыгать по вариантам.
        // #NO-ADAPTIVE-QUALITY 2026-12-17: setMaxVideoSize фильтрует по высоте,
        // финальный пин одной дорожки делает onTracksChanged (см. listener выше).
        applyQualityPin(player, option.key)
        // #QUALITY-PERSIST 2026-12-17: выбранное пользователем качество
        // персистится в SovaPrefs → при следующем открытии ЭТОГО или другого
        // видео стартует с ним (videoPreferredQuality, VideoQuality.selectIndex).
        scope.launch { app.prefs.setVideoPreferredQuality(option.key.substringAfter("_")) }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    player.seekTo(savedPosition)
                    player.playWhenReady = wasPlaying
                    player.removeListener(this)
                    isSwitchingQuality = false
                    AppLog.i(TAG, "Quality switch complete → ${option.label}")
                }
            }
        })
    }

    // Fix #337: явное переключение на HLS-адаптивный поток ("Авто"). Даёт
    // пользователю рабочий выбор после DECODING_FAILED fallback — раньше HLS
    // был только внутренним fallback и его нельзя было выбрать вручную.
    fun switchToHls() {
        val player = exoPlayer ?: return
        val url = hlsUrl ?: return
        val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
        if (currentUri == url) {
            // Уже играет HLS — просто синхронизируем подсветку.
            selectedHls = true
            return
        }
        AppLog.i(TAG, "Switching → HLS (auto)")
        val savedPosition = player.currentPosition
        val wasPlaying = player.playWhenReady
        isSwitchingQuality = true
        selectedHls = true

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { mimeFor("hls", url)?.let { setMimeType(it) } }
            .build()
        // #VIDEO-SERIES: в режиме плейлиста — replaceMediaItem (сохраняет серию),
        // иначе — setMediaItem (одиночное видео, прежнее поведение). См. switchQuality.
        if (isSeriesMode) {
            player.replaceMediaItem(player.currentMediaItemIndex, mediaItem)
        } else {
            player.setMediaItem(mediaItem)
        }
        player.prepare()

        // W30-STABILITY: reapplied сохранённый rate и при смене на HLS.
        // #SPEED-HANDOFF 2026-12-17 скорость reapplied после prepare() на живом
        // плеере — audio session stable, без recreate (fix audio ducking).
        player.setPlaybackSpeed(playbackRate)
        // W30-STABILITY #QUALITY-PIN: «Авто» (HLS) — пользователь явно выбрал
        // адаптивный поток, пин ABR по высоте снимается (дефолтные ограничения).
        // #NO-ADAPTIVE-QUALITY 2026-12-17: тем не менее ОДНУ дорожку пиним через
        // onTracksChanged (preferredHeight=null → максимальную поддерживаемую) —
        // авто-переключение rendition'ов выключено полностью по требованию юзера.
        applyQualityPin(player, null)
        // #QUALITY-PERSIST 2026-12-17: «Авто» тоже персистится — при следующем
        // открытии видео стартует с adaptive ключа (videoPreferredQuality="auto").
        scope.launch { app.prefs.setVideoPreferredQuality("auto") }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    player.seekTo(savedPosition)
                    player.playWhenReady = wasPlaying
                    player.removeListener(this)
                    isSwitchingQuality = false
                    AppLog.i(TAG, "HLS switch complete")
                }
            }
        })
    }

    DisposableEffect(exoPlayer) {
        // #VIDEO-BG-KEEP: экран (пере)присоединён к шине — синхронно, до любых
        // жизненных событий активити (защита releaseOrphanedPlayer от гонок).
        VideoPlaybackBus.markScreenAttached()
        onDispose {
            // #39 C2: save final video position before release.
            exoPlayer?.let { player ->
                // #NET-RESUME: сохраняем позицию и в STATE_IDLE (оффлайн-ожидание,
                // currentPosition > 0) — прежний gate только с STATE_READY терял
                // позицию при уходе с экрана в режиме ожидания сети.
                if (player.playbackState == Player.STATE_READY ||
                    (player.playbackState == Player.STATE_IDLE && player.currentPosition > 0L)
                ) {
                    val pos = player.currentPosition
                    val dur = player.duration
                    if (dur > 0 && pos >= dur * 0.95) {
                        // Видео досмотрено — очищаем позицию.
                        re.pinok.media.PlaybackPositionStore.clearPosition(videoPosKey)
                        AppLog.i(TAG, "Video finished — cleared position")
                    } else if (pos > 3000L) {
                        re.pinok.media.PlaybackPositionStore.savePosition(videoPosKey, pos)
                        re.pinok.media.PlaybackPositionStore.flush()
                        AppLog.i(TAG, "Saved final video position: ${pos}ms")
                    }
                }
            }
            // W30-2 #VIDEO-BACKGROUND (контракт §2.4) + #VIDEO-BG-KEEP (2026-09-12):
            // релиз плеера — ТОЛЬКО когда приложение живо (back-навигация/смена
            // экрана). Если активити в этот момент 0 (система убила MainActivity
            // в фоне — «Не сохранять действия»/агрессивный ROM, logcat 20:04:43:
            // onBackgrounded → через 160 мс dispose → ExoPlayer Release → сервис
            // умер), плеер ЖИВЁТ: звук продолжается, сервис держит MediaSession
            // и уведомление; при возврате remember переиспользует инстанс.
            //
            // #NOTIFY-PIP (2026-11-24): если deep-link (push-тап) пришёл пока видео
            // играло в fullscreen — запускаем VideoPipActivity (PiP) вместо release.
            // Видео переходит в PiP окно, пользователь переходит к сообщению.
            if (VideoPlaybackBus.consumePipOnNavigate() && app.isAnyActivityForeground()) {
                val p = exoPlayer
                val pipUrl = VideoPlaybackBus.videoUrl
                if (p != null && p.isPlaying && pipUrl.isNotBlank()) {
                    p.playWhenReady = false
                    val act = context as? android.app.Activity
                    if (act != null) {
                        try {
                            act.startActivity(
                                re.pinok.ui.videoplayer.VideoPipActivity.intent(
                                    act,
                                    pipUrl,
                                    VideoPlaybackBus.mediaTitle,
                                    p.currentPosition,
                                    VideoPlaybackBus.ownerId,
                                    VideoPlaybackBus.videoId,
                                    VideoPlaybackBus.playbackRate,
                                    VideoPlaybackBus.durationSec,
                                )
                            )
                            AppLog.i(TAG, "#NOTIFY-PIP: launched VideoPipActivity from onDispose (deep-link navigation)")
                        } catch (e: Exception) {
                            AppLog.w(TAG, "#NOTIFY-PIP: failed to launch PiP: ${e.message}")
                            // Fallback: release normally
                            VideoPlaybackBus.onPlayerReleased()
                            // #WARN-FIX (2026-12-02): здесь exoPlayer non-null (внутри
                            // p != null ветки) — убираем лишний safe call.
                            exoPlayer.release()
                        }
                    } else {
                        VideoPlaybackBus.onPlayerReleased()
                        exoPlayer.release()
                    }
                } else {
                    VideoPlaybackBus.onPlayerReleased()
                    if (exoPlayer != null) exoPlayer.release()
                }
            } else if (app.isAnyActivityForeground()) {
                // W30-2 #VIDEO-BACKGROUND (контракт §2.4): плеер релизится —
                // сначала отцепляем MediaSession/сервис (stopSelf + release session),
                // затем release самого инстанса.
                VideoPlaybackBus.onPlayerReleased()
                // NULL-ЯВНО: явная проверка вместо ?. (строка переносилась в ветку).
                if (exoPlayer != null) {
                    exoPlayer.release()
                    AppLog.i(TAG, "ExoPlayer освобождён")
                }
            } else if (backgroundPlayEnabled) {
                VideoPlaybackBus.onScreenDetachedInBackground()
                AppLog.i(TAG, "#VIDEO-BG-KEEP: dispose в фоне — ExoPlayer продолжает играть")
            } else {
                // #VIDEO-BG-TOGGLE: фоновое воспроизведение выключено настройкой —
                // полный teardown и в фоне (плеер не переживает убитую активити).
                VideoPlaybackBus.onPlayerReleased()
                if (exoPlayer != null) {
                    exoPlayer.release()
                    AppLog.i(TAG, "#VIDEO-BG-TOGGLE: dispose в фоне — плеер освобождён (фоновое воспроизведение выключено)")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        val wasAudioPlaying = PlayerConnection.pauseIfPlaying()
        if (wasAudioPlaying) AppLog.i(TAG, "Аудиоплеер поставлен на паузу")
        onDispose {
            if (wasAudioPlaying) {
                // #PIP-AUDIO-PAUSE: если PiP активен (пользователь свернул видео в PiP
                // и ушёл с экрана плеера) — не возобновляем аудио здесь; PiP сам
                // возобновит при закрытии (resumeAudioOnClose).
                if (re.pinok.ui.videoplayer.VideoPipActivity.isActive) {
                    re.pinok.ui.videoplayer.VideoPipActivity.resumeAudioOnClose = true
                    AppLog.i(TAG, "Аудио остаётся на паузе — активен PiP, возобновим после закрытия PiP")
                } else if (app.isAnyActivityForeground()) {
                    PlayerConnection.resumeIfWasPlaying()
                    AppLog.i(TAG, "Аудиоплеер возобновлён")
                } else if (backgroundPlayEnabled) {
                    // #VIDEO-BG-KEEP: dispose в фоне — видео продолжает играть,
                    // музыку НЕ возобновляем (иначе два звука одновременно).
                    AppLog.i(TAG, "#VIDEO-BG-KEEP: аудио остаётся на паузе — видео играет в фоне")
                } else {
                    // #VIDEO-BG-TOGGLE: фоновое видео выключено настройкой — видео
                    // не играет, музыку возобновляем как при обычном выходе.
                    PlayerConnection.resumeIfWasPlaying()
                    AppLog.i(TAG, "#VIDEO-BG-TOGGLE: аудио возобновлено — фоновое видео выключено")
                }
            }
        }
    }

    if (exoPlayer != null) {
        // W30-2 #VIDEO-BACKGROUND (контракт §2.4): возврат на экран — снимаем
        // foreground-режим сервиса (НЕ убивая воспроизведение).
        // FIX #VIDEO-FG-TIME-CALLSITE (краш 2026-09-10, logcat 12.465→12.589):
        // раньше был LifecycleStartEffect + onStopOrDispose — ВЕТКА DISPOSE
        // стартовала foreground-сервис при уходе С ЭКРАНА (back-навигация):
        // onBackgrounded → startForegroundService, и через ~120мс onPlayerReleased
        // → stopService — сервис умирал БЕЗ startForeground → системный FATAL
        // ForegroundServiceDidNotStartInTimeException. Теперь onBackgrounded
        // срабатывает ТОЛЬКО на реальный ON_STOP активити (Home/сворачивание),
        // где экран жив и плеер продолжает играть; dispose (выход с экрана)
        // сервис не стартует вовсе — релиз плеера (onPlayerReleased) сам погасит
        // живущий сервис. #VIDEO-AUTOPLAY и восстановление скорости — как прежде,
        // на реальном ON_START.
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, exoPlayer) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                when (event) {
                    androidx.lifecycle.Lifecycle.Event.ON_START -> {
                        // #POS-SYNC (2026-12-04): синхронизация позиции после возврата
                        // из фона/блокировки. while(true) loop мог быть throttled во
                        // время ON_STOP → currentPositionMs устарел. ExoPlayer продолжал
                        // играть в фоне (VideoPlaybackService) → реальная позиция ушла
                        // вперёд. Немедленно читаем актуальную позицию из ExoPlayer.
                        // #WARN-FIX (2026-12-06): внутри observer kotlin смарт-кастит exoPlayer к non-null,
                        // `?.let` избыточен — компилятор сам гарантирует доступность.
                        exoPlayer.let { p ->
                            currentPositionMs = p.currentPosition.toFloat()
                            bufferedPositionMs = p.bufferedPosition.toFloat()
                            durationMs = p.duration.toFloat()
                            isPlaying = p.isPlaying
                            // #POS-SYNC-BUS (2026-12-15): синхронизируем и VideoPlaybackBus —
                            // иначе sharedPositionMs устаревает на ~200ms до следующего polling-tick.
                            VideoPlaybackBus.updatePosition(p.currentPosition, p.duration.coerceAtLeast(0L), p.isPlaying, videoPosKey)
                            AppLog.i(TAG, "#POS-SYNC: position synced after ON_START — pos=${currentPositionMs}ms dur=${durationMs}ms playing=${p.isPlaying}")
                        }
                        VideoPlaybackBus.onForegrounded()
                        // #LOCK-RESUME-FIX (2026-12-13): resume на ON_START только если видео ИГРАЛО
                        // до блокировки (wasPlayingBeforeStop). Раньше gated по autoplayEnabled —
                        // настройке автозапуска при открытии, не пауз-памяти → самовоспроизведение
                        // после разблокировки хотя пользователь ставил паузу.
                        // #LOCK-RESUME-FIX2 (2026-12-15): читаем АКТУАЛЬНОЕ playWhenReady из живого
                        // плеера, не stale wasPlayingBeforeStop. Сценарий: play → lock (ON_STOP captures
                        // wasPlayingBeforeStop=true, service starts, video plays in bg) → user PAUSES
                        // from lock-screen (player.playWhenReady=false) → unlock (ON_START). Раньше
                        // wasPlayingBeforeStop=true → resume несмотря на паузу. Теперь: если плеер жив
                        // (playerRef === exoPlayer) → читаем его playWhenReady; если новый плеер →
                        // wasPlayingBeforeStop (как было).
                        val livePlayWhenReady = if (VideoPlaybackBus.playerRef === exoPlayer) {
                            exoPlayer.playWhenReady
                        } else {
                            wasPlayingBeforeStop
                        }
                        if (autoplayEnabled && livePlayWhenReady) {
                            exoPlayer.playWhenReady = true
                        } else if (
                            VideoPlaybackBus.focusLostPaused &&
                            VideoPlaybackBus.playerRef === exoPlayer &&
                            !PlayerConnection.isMusicPlaying()
                        ) {
                            // #FOCUS-RESUME (2026-12-21): пауза была только из-за
                            // перманентного AUDIOFOCUS_LOSS. Возврат в foreground —
                            // перезапрашиваем фокус через playWhenReady=true (media3
                            // AudioFocusManager сам делает re-request при
                            // handleAudioFocus=true). Если пользователь успел сознательно
                            // запустить музыку, пока видео стояло — НЕ отбираем фокус:
                            // видео остаётся на паузе, флаг снимается при ручном play.
                            VideoPlaybackBus.focusLostPaused = false
                            exoPlayer.playWhenReady = true
                            AppLog.i(TAG, "#FOCUS-RESUME: video auto-resumed after AUDIOFOCUS_LOSS (music not playing)")
                        }
                        // W30-STABILITY: восстановление после STOP — reapplied
                        // сохранённый rate (на некоторых устройствах пересборка
                        // источника после onStop сбрасывала скорость в 1.0).
                        exoPlayer.setPlaybackSpeed(playbackRate)
                    }
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                        // #POS-LOCK-FIX (2026-12-06): фиксируем позицию перед уходом
                        // в фон/блокировку — если активити будет пересоздана, а плеер
                        // НЕ переиспользуется (URL mismatch), восстановление пойдёт
                        // с актуальной позиции, а не с устаревшего чекпоинта.
                        exoPlayer.let { p ->
                            wasPlayingBeforeStop = p.playWhenReady   // #LOCK-RESUME-FIX: capture BEFORE pause branch
                            val pos = p.currentPosition
                            if (pos > 3000L) {
                                re.pinok.media.PlaybackPositionStore.savePosition(videoPosKey, pos)
                                re.pinok.media.PlaybackPositionStore.flush()
                                AppLog.i(TAG, "#POS-LOCK-FIX: saved position on ON_STOP — ${pos}ms")
                            }
                        }
                        // W30-2 #VIDEO-BACKGROUND: при уходе из активности НЕ ПАУЗИМ
                        // — звук продолжается, W30-3 запускает foreground-сервис с
                        // MediaStyle-уведомлением (lock-screen плеер).
                        // #VIDEO-BG-TOGGLE (волна 39): при выключенном тумблере
                        // «Фоновое воспроизведение» (Настройки → Видео) видео
                        // ставится на паузу и сервис НЕ поднимается.
                        if (backgroundPlayEnabled) {
                            VideoPlaybackBus.onBackgrounded(context)
                        } else {
                            exoPlayer.pause()
                            AppLog.i(TAG, "#VIDEO-BG-TOGGLE: ON_STOP — видео на паузе (фоновое воспроизведение выключено)")
                        }
                    }
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    // #PIP-VIDEO-ONLY: PiP ушёл в отдельную VideoPipActivity (кнопка в контролах
    // запускает её). Здесь осталась только очистка яркости при выходе с экрана.
    DisposableEffect(Unit) {
        onDispose {
            // Restore system brightness
            val act = context as? android.app.Activity
            if (act != null) {
                act.window.attributes = act.window.attributes.also {
                    it.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    // #61: Prevent screen from turning off while video is playing.
    // Uses Window.addFlags(FLAG_KEEP_SCREEN_ON) — removed when paused or
    // when the composable leaves the composition (DisposableEffect).
    val activity = context as? android.app.Activity
    DisposableEffect(isPlaying) {
        val window = activity?.window
        if (isPlaying && window != null) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            AppLog.d(TAG, "FLAG_KEEP_SCREEN_ON added — screen will stay on while playing")
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            AppLog.d(TAG, "FLAG_KEEP_SCREEN_ON cleared")
        }
    }

    // Auto-hide controls after 2s
    // #PLYR-PATTERNS: 3s → 2s — Plyr-style quicker fade. Контролы пропадают на
    // секунду раньше; тап по видео возвращает их мгновенно (controlsVisible toggle).
    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(2000)
            controlsVisible = false
        }
    }

    // Format time
    fun formatTime(ms: Float): String {
        if (ms <= 0) return "0:00"
        val totalSec = (ms / 1000).toLong()
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) {
            String.format("%d:%02d:%02d", h, m, s)
        } else {
            String.format("%d:%02d", m, s)
        }
    }

    // Fullscreen toggle helper
    fun toggleFullscreen() {
        val act = (context as? android.app.Activity)
        if (act != null) {
            isFullscreen = !isFullscreen
            if (isFullscreen && !rotationLocked) {
                act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
            } else if (!isFullscreen) {
                act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Fix #383 #COMMUNITY-VIDEO-PARITY: лайк видео через likes.add/likes.delete
    // (type=video, реальные ownerId/videoId из video.get). Оптимистичный апдейт
    // UI + честный откат, если API вернул ошибку (новое количество < 0).
    // access_key пробрасываем — приватные видео без него дают ошибку likes.add.
    fun toggleVideoLike() {
        val v = resolvedVideo
        if (v.id <= 0L || v.ownerId == 0L) return
        val newLiked = !videoLiked
        videoLiked = newLiked
        videoLikeCount = (videoLikeCount + (if (newLiked) 1 else -1)).coerceAtLeast(0)
        scope.launch {
            try {
                val newCount = if (newLiked) {
                    app.apiClient.likesAdd("video", v.ownerId, v.id, accessKey = v.accessKey)
                } else {
                    app.apiClient.likesDelete("video", v.ownerId, v.id, accessKey = v.accessKey)
                }
                if (newCount >= 0) {
                    videoLikeCount = newCount
                } else {
                    // Ошибка API — откат оптимистичного состояния (честное UI).
                    videoLiked = !newLiked
                    videoLikeCount = (videoLikeCount + (if (newLiked) -1 else 1)).coerceAtLeast(0)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Refactor W1 (2026-11-13): сеть не должна ронять плеер — откат и тост.
                AppLog.w(TAG, "toggleLike неудался: ${e.message}")
                videoLiked = !newLiked
                videoLikeCount = (videoLikeCount + (if (newLiked) -1 else 1)).coerceAtLeast(0)
            }
        }
    }

    // ── W30-2: действия «Добавить» и меню «Ещё» (паритет data-testid VK web) ──
    // Локальный helper Toast — единый стиль уведомлений новых действий.
    fun toast(msg: String) {
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    // #VIDEO-ADD-TO-MINE: «Добавить себе» — video.add создаёт МОЮ копию видео
    // (VK: video_id + owner_id исходника + access_key для приватных; сверь
    // VKApiClient.videoAdd :4122 — сигнатура (videoId, ownerId, accessKey?)).
    // Optimistic-иконка AddCircle→CheckCircle; при ошибке — откат + Toast.
    // Обратное действие — ТОЛЬКО «Ещё» → «Удалить у себя» (removeMineCopy):
    // video.delete удаляет копию с ЕЁ собственным video_id.
    fun addToMine() {
        val v = resolvedVideo
        if (v.id <= 0L || v.ownerId == 0L) return
        if (addedToMine) return // уже у себя; снятие — через меню «Ещё»
        addedToMine = true
        scope.launch {
            try {
                val ok = app.apiClient.videoAdd(v.id, v.ownerId, v.accessKey)
                if (ok) {
                    toast("Добавлено к себе")
                } else {
                    addedToMine = false
                    toast("Не удалось добавить")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Refactor W1: сеть не должна ронять плеер.
                AppLog.w(TAG, "addToMine неудался: ${e.message}")
                addedToMine = false
            }
        }
    }

    // #VIDEO-REMOVE-MINE: «Ещё» → «Удалить у себя». Честная реализация:
    // 1. video.get БЕЗ owner_id — VK берёт owner из токена и возвращает МОЮ
    //    библиотеку (тот же вызов, что VideoScreen :208 для «Мои видео»);
    // 2. ищем копию по title (равенство или startsWith) и длительности ±2с,
    //    предпочитая явную копию под моим id (паттерн #AUDIO-TOGGLE-OWNING);
    // 3. videoDelete(copy.id, copy.ownerId) — у копии СВОИ id/ownerId.
    // Для собственного видео (ownerId == мой id) матчем будет оно само —
    // удалится честно, как «Удалить» в VK web.
    fun removeMineCopy() {
        val v = resolvedVideo
        if (v.id <= 0L || v.ownerId == 0L) return
        scope.launch {
            val mine = try {
                app.apiClient.videoGet(count = 200)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w(TAG, "videoGet(mine) для поиска копии упал: ${e.message}")
                null
            }
            if (mine == null) {
                toast("Не удалось получить ваши видео")
                return@launch
            }
            var exact: Video? = null
            var anyMatch: Video? = null
            for (c in mine) {
                // Пустой title исходника не матчится через startsWith("") —
                // иначе ложные срабатывания на «безымянных» видео.
                val sameTitle = if (v.title.isBlank()) {
                    c.title.isBlank()
                } else {
                    c.title == v.title || c.title.startsWith(v.title)
                }
                if (!sameTitle) continue
                if (kotlin.math.abs(c.duration - v.duration) > 2) continue
                if (myUserId != 0L && c.ownerId == myUserId) {
                    exact = c
                    break
                }
                if (anyMatch == null) anyMatch = c
            }
            // NULL-ЯВНО: явный выбор цели без elvis.
            val exactFound = exact
            val anyFound = anyMatch
            val target: Video?
            if (exactFound != null) {
                target = exactFound
            } else {
                target = anyFound
            }
            if (target == null) {
                toast("Копия у себя не найдена")
                return@launch
            }
            var ok: Boolean
            try {
                ok = app.apiClient.videoDelete(target.id, target.ownerId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Refactor W1: сеть не должна ронять плеер.
                AppLog.w(TAG, "videoDelete неудался: ${e.message}")
                ok = false
            }
            if (ok) {
                addedToMine = false
                toast("Удалено у себя")
            } else {
                toast("Не удалось удалить")
            }
        }
    }

    // #VIDEO-BOOKMARK: «Ещё» → «В закладки / Убрать из закладки».
    // faveAdd("video", ownerId, itemId) / faveRemove("video", ownerId, itemId)
    // — VKApiClient сам маппит в fave.addVideo/fave.removeVideo для web-токена
    // (см. #FAVE-WEB-TOKEN :6062). Optimistic + откат + Toast.
    fun toggleVideoBookmark() {
        val v = resolvedVideo
        if (v.id <= 0L || v.ownerId == 0L) return
        val newFav = !inBookmarks
        inBookmarks = newFav
        scope.launch {
            try {
                val v = resolvedVideo
                // #BOOKMARKS-CLIPS: клипы кладём в закладки как "clip" (fave.addClip /
                // fave.removeClip), иначе из fave.get они придут с type="video" и
                // попадут в раздел «Видео», а не «Клипы». Обычные видео — "video".
                val bmType = if (v.isClip) "clip" else "video"
                val ok = if (newFav) {
                    // #BOOKMARKS-FIX: access_key для чужих видео (лента/поиск) —
                    // без него VK отвечает ошибкой доступа, «закладки не работают».
                    app.apiClient.faveAdd(bmType, v.ownerId, v.id, v.accessKey)
                } else {
                    app.apiClient.faveRemove(bmType, v.ownerId, v.id, v.accessKey)
                }
                if (ok) {
                    if (newFav) toast("Добавлено в закладки") else toast("Удалено из закладок")
                } else {
                    inBookmarks = !newFav
                    toast("Не удалось обновить закладки")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Refactor W1: сеть не должна ронять плеер.
                AppLog.w(TAG, "toggleVideoBookmark неудался: ${e.message}")
                inBookmarks = !newFav
            }
        }
    }

    // #VIDEO-MORE-DOWNLOAD (DL-D, Wave 2): «Ещё» → «Скачать» — НЕ немедленная
    // закачка top-качества (старое VideoDownloadManager.enqueueDownload(video)),
    // а шторка выбора качества VideoDownloadSheet (порт списка кандидатов
    // VK-Video-Downloader-4.js). Честные предупреждения остаются: уже скачано /
    // идёт загрузка; без скачиваемых файлов (mp4_* / hls*) — прежний тост.
    // YouTube/OK/EXTERNAL_IFRAME (files пуст, URL достаётся через WebView /
    // enqueueUrlDownload в OkWebViewPlayer) — прежний тост, ничего не ломаем.
    fun hasDownloadableFiles(): Boolean {
        val files = resolvedVideo.files ?: return false
        return files.entries.any { (key, url) ->
            !url.isNullOrBlank() &&
                (key.startsWith("mp4_") || key in HLS_FILE_KEYS)
        }
    }

    // Общая точка входа TopAppBar и меню «Ещё»: открыть шторку качеств.
    fun openDownloadSheet() {
        if (!hasDownloadableFiles()) {
            toast("Нет прямой ссылки — скачивание недоступно")
            return
        }
        qualityVideo = resolvedVideo
        showQualitySheet = true
    }

    fun downloadFromMenu() {
        val ds = downloadState
        if (ds != null && ds.isCompleted) {
            toast("Уже скачано — доступно офлайн")
            return
        }
        if (ds != null && ds.isInProgress) {
            toast("Загрузка уже идёт")
            return
        }
        openDownloadSheet()
    }

    // #VIDEO-REPORT: «Ещё» → «Пожаловаться» — video.report (W30-API),
    // reason=5 — дефолт метода (единственное честно известное значение,
    // список причин не показываем). Вызывается из confirm-диалога.
    fun sendVideoReport() {
        val v = resolvedVideo
        if (v.id <= 0L || v.ownerId == 0L) return
        scope.launch {
            try {
                val ok = app.apiClient.videoReport(v.id, v.ownerId)
                if (ok) toast("Жалоба отправлена") else toast("Не удалось отправить")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Refactor W1: сеть не должна ронять плеер.
                AppLog.w(TAG, "videoReport неудался: ${e.message}")
            }
        }
    }

    // #VIDEO-COPY-LINK: «Ещё» → «Копировать ссылку» — паттерн VideoShareSheet
    // (ClipboardManager + Toast). Ссылка: страница видео из video.get (player),
    // fallback — канонический формат https://vk.ru/video{ownerId}_{id}.
    fun copyVideoLink() {
        val rawPlayer = resolvedVideo.player
        val link: String = if (rawPlayer != null && rawPlayer.isNotBlank()) {
            rawPlayer
        } else {
            "https://vk.ru/video${resolvedVideo.ownerId}_${resolvedVideo.id}"
        }
        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
        if (cm != null) {
            re.pinok.util.copyTextToClipboard(context, link, "Ссылка скопирована")
        } else {
            toast("Не удалось скопировать ссылку")
        }
    }

    // #VIDEO-INSETS: единая точка управления системными панелями. Раньше логика
    // hide/show была размазана по toggleFullscreen + DisposableEffect и не учитывала
    // landscape (видео уходило под status/navigation bar при автоповороте телефона).
    // Теперь: immersive (fullscreen ИЛИ landscape) → прячем панели; иначе — показываем.
    LaunchedEffect(immersive) {
        val act = (context as? android.app.Activity) ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (immersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Выйти из fullscreen + unlock rotation при уходе
    DisposableEffect(Unit) {
        onDispose {
            val act = (context as? android.app.Activity)
            if (act != null) {
                // #VIDEO-INSETS: показываем system bars обратно при уходе с экрана.
                val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // #PIP-BACK-MINIMIZE (2026-11-17): back-стрелка И системный back во время
    // воспроизведения → минимизация в PiP (как PiP-кнопка), НЕ закрытие. На
    // паузе/остановке → onBack (закрыть). Раньше back всегда закрывал видео →
    // пользователь терял просмотр. Теперь: back → PiP → второй back из fullscreen
    // PiP возвращает в пост (VideoPipActivity.returnToApp).
    // BackHandler здесь перехватывает системный back ПРЕЖДЕ overlay-BackHandler'а
    // в SovaNavHost (VideoPlayerScreen composed позже → приоритет).
    // #BACK-NO-AUTOPIP (2026-12-04): back = просто закрыть экран видео.
    // PiP запускается ТОЛЬКО через явную кнопку PiP в контролах.
    // Если videoBackgroundPlay включён — видео продолжит играть в фоне через
    // VideoPlaybackService (ON_STOP → onBackgrounded). Если выключен — пауза.
    val minimizeToPipOrClose: () -> Unit = {
        val p = exoPlayer
        if (p != null && !backgroundPlayEnabled) {
            p.pause()
        }
        onBack()
    }
    BackHandler(enabled = true) { minimizeToPipOrClose() }

    Scaffold(
        containerColor = VK_BLACK,
        topBar = {
            if (!immersive) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isDownloaded) {
                            Box(
                                modifier = Modifier
                                    .background(VK_GREEN, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("Офлайн", color = VK_WHITE, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        // #VIDEO-LIVE (Step 5): LIVE-бейдж для live-стримов (VK isLive==1).
                        if (resolvedVideo.isLiveClip) {
                            Box(
                                modifier = Modifier
                                    .background(VK_RED, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("LIVE", color = VK_WHITE, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        // #VIDEO-TRAILER-FALLBACK (Step 4): бейдж «Трейлер» когда играем
                        // trailer (copyright-restricted видео, все retry исчерпаны).
                        if (isPlayingTrailer) {
                            Box(
                                modifier = Modifier
                                    .background(VK_RED, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text("Трейлер", color = VK_WHITE, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        // #VIDEO-SERIES: бейдж «Эпизод N/M» для плейлиста альбома.
                        // currentEpisodeIndex обновляется в onMediaItemTransition
                        // (STATE_ENDED → авто-переход). Показываем ВСЕГДА в серии,
                        // даже на старте (до первого transition) — индекс уже стартовый.
                        if (isSeriesMode) {
                            Box(
                                modifier = Modifier
                                    .background(VK_SETTINGS_HOVER, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    "Эпизод ${currentEpisodeIndex + 1} / ${playlist.size}",
                                    color = VK_WHITE, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = resolvedVideo.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = VK_WHITE,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    // #PIP-BACK-MINIMIZE: back-стрелка → minimizeToPipOrClose
                    // (PiP если играет, иначе закрыть). См. лямбду выше Scaffold.
                    IconButton(onClick = minimizeToPipOrClose) {
                        // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = controlsColor)
                    }
                },
                actions = {
                    if (currentQualityUrl != null) {
                        IconButton(onClick = {
                            if (downloadState != null && downloadState.status != DownloadStatus.FAILED) {
                                // #CLIP-DL (2026-12-20): удаление — в менеджер-источник
                                // записи (клип → ClipVideoDownloadManager.removeDownload).
                                if (video.isClip) {
                                    ClipVideoDownloadManager.removeDownload(resolvedVideo.ownerId, resolvedVideo.id)
                                } else {
                                    VideoDownloadManager.removeDownload(resolvedVideo.ownerId, resolvedVideo.id)
                                }
                            } else {
                                // DL-D (Wave 2): шторка выбора качества вместо
                                // немедленной закачки top-качества.
                                openDownloadSheet()
                            }
                        }) {
                            when {
                                downloadState == null || downloadState.status == DownloadStatus.FAILED ->
                                    // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                                    Icon(Icons.Filled.Download, "Скачать", tint = controlsColor)
                                downloadState.isCompleted ->
                                    Icon(Icons.Filled.DownloadDone, "Удалить", tint = VK_GREEN)
                                else ->
                                    // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                                    Icon(Icons.Filled.Download, "Загрузка…", tint = controlsColor.copy(alpha = 0.5f))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = VK_BLACK),
            )
            }
        },
    ) { innerPadding ->
        val contentPadding = if (immersive) androidx.compose.foundation.layout.PaddingValues(0.dp) else innerPadding
        // #MSG-OVERLAY (2026-12-04): баннер входящего сообщения поверх видео.
        // Показывается вверху экрана когда приходит новое сообщение во время
        // воспроизведения видео (immersive fullscreen подавляет heads-up).
        if (msgBanner != null) {
            val bannerText = msgBanner!!
            androidx.compose.animation.AnimatedVisibility(
                visible = true,
                enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = bannerText.second,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Fix #VIDEO-INSETS: в immersive режиме (fullscreen/landscape) видео рисуется
        // edge-to-edge (contentPadding=0), и системные панели могут быть прозрачными
        // ПОВЕРХ контента. Overlay-элементы (бейдж сверху, панель управления снизу)
        // должны иметь явные insets, чтобы не уходить под status/navigation bar.
        // В non-immersive инсеты уже даёт Scaffold innerPadding.
        val overlayTopInset = if (immersive) Modifier.statusBarsPadding() else Modifier
        val overlayBottomInset = if (immersive) Modifier.navigationBarsPadding() else Modifier
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(VK_BLACK)
                .padding(contentPadding),
        ) {
            // #VIDEO-DL-PROGRESS (2026-12-02): живой прогресс-бар скачивания видео.
            // Раньше загрузка показывалась только тусклой иконкой скачивания в top-bar
            // (без процентов) — юзер не видел, идёт ли она и насколько. Теперь, пока
            // enqueueDownload/DOWNLOADING активен, под top-bar тонкой полосой рисуется
            // LinearProgressIndicator с процентами (прогресс приходит из
            // VideoDownloadManager.downloads → DownloadState.progress, обновляется
            // через emitProgress/downloadWithResume каждые ~500мс или +2%).
            val dlState = downloadState
            if (dlState != null && dlState.isInProgress) {
                val dlProgress = dlState.progress.coerceIn(0, 100)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(VK_BLACK)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Скачивание…",
                            color = VK_TEXT_SECONDARY,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (dlProgress >= 0) "$dlProgress%" else "…",
                            color = VK_WHITE,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    if (dlProgress > 0) {
                        LinearProgressIndicator(
                            progress = { dlProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = VK_GREEN,
                            trackColor = VK_TEXT_SECONDARY.copy(alpha = 0.3f),
                        )
                    } else {
                        // Прогресс ещё не известен (0 = старт / HLS-сборка) — indeterminate.
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp),
                            color = VK_GREEN,
                            trackColor = VK_TEXT_SECONDARY.copy(alpha = 0.3f),
                        )
                    }
                }
            }

            // ── Video container (video-container.s-e + wrapper-bottom.s-18) ─
            val useFillMax = immersive
            Box(
                modifier = Modifier
                    .then(if (useFillMax) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    .background(VK_BLACK)
                    // #PLYR-PATTERNS: keyboard shortcuts (Plyr-style). onKeyEvent на
                    // верхнеуровневом Box видео-контейнера — перехватывает до того,
                    // как события уйдут в дочерние AndroidView (PlayerView). Только
                    // KeyUp — обрабатываем отпускание (не повтор при удержании).
                    // exoPlayer может быть null (adBlocked/нет URL) — guard.
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyUp || exoPlayer == null) return@onKeyEvent false
                        // #WARN-FIX (2026-12-06): exoPlayer уже смарт-кастнут выше
                        // (guard `== null`), elvis избыточен — присваиваем напрямую.
                        val p = exoPlayer
                        when (e.key) {
                            // Space / K — play/pause toggle
                            Key.Spacebar, Key.K -> {
                                if (p.isPlaying) p.pause() else p.play()
                                true
                            }
                            // ArrowLeft → seek -10s
                            Key.DirectionLeft -> {
                                // #STALL-JUMP (2026-12-22): гардь скраба.
                                lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0))
                                true
                            }
                            // ArrowRight → seek +10s
                            Key.DirectionRight -> {
                                val dur = p.duration.coerceAtLeast(0)
                                val target = if (dur > 0) (p.currentPosition + 10_000).coerceAtMost(dur)
                                else p.currentPosition + 10_000
                                // #STALL-JUMP (2026-12-22): гардь скраба.
                                lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                p.seekTo(target)
                                true
                            }
                            // ArrowUp → volume +0.1
                            Key.DirectionUp -> {
                                volume = (volume + 0.1f).coerceAtMost(1f)
                                isMuted = false
                                p.volume = volume
                                true
                            }
                            // ArrowDown → volume -0.1
                            Key.DirectionDown -> {
                                volume = (volume - 0.1f).coerceAtLeast(0f)
                                isMuted = volume < 0.01f
                                p.volume = volume
                                true
                            }
                            // F → toggle fullscreen
                            Key.F -> {
                                toggleFullscreen()
                                true
                            }
                            // M → toggle mute
                            Key.M -> {
                                isMuted = !isMuted
                                p.volume = if (isMuted) 0f else volume
                                true
                            }
                            else -> false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    // Fix #VIDEO-BLOCK-ADS: рекламное видео заблокировано — вместо
                    // плеера показываем заглушку. Не даём инициализировать/воспроизводить.
                    adBlocked -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.Block, null,
                                tint = VK_TEXT_SECONDARY, modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Реклама заблокирована",
                                color = VK_WHITE, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Воспроизведение рекламных роликов отключено в настройках.",
                                color = VK_TEXT_SECONDARY, fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Box(
                                modifier = Modifier
                                    .background(VK_RED, RoundedCornerShape(8.dp))
                                    .clickable { onBack() }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Text("Закрыть", color = VK_WHITE, fontSize = 13.sp)
                            }
                        }
                    }
                    isLoadingVideo -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = VK_WHITE)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Загрузка видео…", color = VK_TEXT_SECONDARY, fontSize = 14.sp)
                        }
                    }
                    waitingForNetwork -> {
                        // #NET-RESUME: оффлайн-ожидание без тупика — VK-стиль (без
                        // кнопки «Повторить»: продолжится автоматически при возврате сети)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.CloudOff, null, tint = VK_TEXT_SECONDARY, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Нет сети — воспроизведение продолжится автоматически", color = VK_WHITE, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            CircularProgressIndicator(color = VK_WHITE, modifier = Modifier.size(22.dp))
                        }
                    }
                    currentQualityUrl == null || exoPlayer == null -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.CloudOff, null, tint = VK_TEXT_SECONDARY, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = fetchError ?: "Видео недоступно для воспроизведения",
                                color = VK_WHITE, fontSize = 14.sp,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            // P2 #VIDEO-SESSION-HOLD: сессия истекла во время просмотра.
                            // Даём inline «Перезайти» — вместо глобального окна авторизации,
                            // которое было подавлено suppress-окном плеера.
                            if (sessionExpired) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .background(VK_RED, RoundedCornerShape(8.dp))
                                        .clickable {
                                            app.clearSuppressAuthRelaunch()
                                            app.notifyTokenInvalidated()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text("Перезайти", color = VK_WHITE, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Сессия истекла — после входа видео откроется заново",
                                    color = VK_TEXT_SECONDARY, fontSize = 12.sp,
                                )
                            }
                            // OK-IMPL-1 (Stage 3b): OK-видео недоступно нативно
                            // (metadata fetch failed) — даём пользователю кнопку
                            // «Открыть в браузере» (откроет ok.ru/videoembed/...).
                            //
                            // P0.3 #VIDEO-IN-CHANNELS: кнопку теперь показываем ТАКЖЕ
                            // для VK/UNKNOWN — это last-resort для канальных видео, где
                            // videoGetById + videoGet fallback-chain (см. LaunchedEffect
                            // выше) ничего не дали. Не блокирует навигацию (кнопка «Назад»
                            // в top-bar остаётся), но даёт юзеру выход — открыть видео
                            // в системном браузере по player URL (video_ext.php умеет
                            // играть как главная страница, в отличие от iframe-встраивания
                            // в OkWebViewPlayer, которое и было причиной чёрного экрана).
                            val openInBrowserUrl = video.player?.takeIf { it.isNotBlank() }
                            if (openInBrowserUrl != null) {
                                Text(
                                    if (video.videoPlatform == VideoPlatform.OK)
                                        "OK-видео не удалось разобрать. Попробуйте открыть в браузере."
                                    else
                                        "Видео не удалось загрузить. Попробуйте открыть в браузере.",
                                    color = VK_TEXT_SECONDARY, fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .background(VK_RED, RoundedCornerShape(8.dp))
                                        .clickable {
                                            val intent = android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(openInBrowserUrl),
                                            )
                                            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            try {
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                AppLog.w(TAG, "No browser available: ${e.message}")
                                            }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text("Открыть в браузере", color = VK_WHITE, fontSize = 13.sp)
                                }
                            } else {
                                Text("VK не вернул прямой URL файла", color = VK_TEXT_SECONDARY, fontSize = 12.sp)
                            }
                        }
                    }
                    playerError != null -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (isLoadingVideo) {
                                CircularProgressIndicator(color = VK_WHITE)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text("Повторная попытка…", color = VK_TEXT_SECONDARY, fontSize = 14.sp)
                            } else {
                                Icon(Icons.Filled.CloudOff, null, tint = Color(0xFFEF5350), modifier = Modifier.size(48.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(playerError ?: "Ошибка", color = VK_WHITE, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                IconButton(onClick = { retryWithFreshUrl(exoPlayer) }) {
                                    Icon(Icons.Filled.Refresh, "Повторить", tint = VK_WHITE)
                                }
                            }
                        }
                    }
                    else -> {
                        // ── Player view (useController=false!) ──
                        Box(modifier = Modifier.fillMaxSize()) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        useController = false // FIX: убираем дублирующий контроллер
                                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                        player = exoPlayer
                                    }
                                },
                                update = { view ->
                                    // Fix #233 (P1-9): factory вызывается только при первом
                                    // создании view. При смене resolvedVideo (video.get
                                    // fallback) remember(resolvedVideo) создаёт НОВЫЙ
                                    // ExoPlayer, но PlayerView держал СТАРЫЙ уже released
                                    // → чёрный экран/краш. update перевязывает актуальный
                                    // player на каждой recomposition.
                                    view.player = exoPlayer
                                },
                                modifier = Modifier.fillMaxSize(),
                            )

                            // OK-IMPL-1 (Stage 7): бейдж «Без рекламы» для VK и OK видео.
                            // ExoPlayer не грузит Adman JS (только iframe/WebView его грузит)
                            // → реклама отсутствует by design. Зелёный щит в правом верхнем
                            // углу, виден только когда controlsVisible (иначе перекрывает тач-зону).
                            if (controlsVisible && hasStarted && (
                                resolvedVideo.videoPlatform == VideoPlatform.VK ||
                                resolvedVideo.videoPlatform == VideoPlatform.OK ||
                                okMetadata != null)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .then(overlayTopInset)
                                        .padding(8.dp)
                                        .background(Color(0xCC1B5E20), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.VerifiedUser,
                                        contentDescription = "Без рекламы",
                                        tint = VK_GREEN,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        "Без рекламы",
                                        color = Color(0xFFA5D6A7),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            // ── Тап/свайп зона: ПЕРВЫЙ слой в Box (ниже по z-order). ──
                            // Обрабатывает: тап (toggle controls), двойной тап (seek ±10с),
                            // вертикальный свайп (лево=яркость, право=громкость),
                            // горизонтальный свайп (seek с превью — #GESTURE-SEEK, 2026-12-22),
                            // long-press 600мс — временное ускорение 2x (#GESTURE-2X, 2026-12-22).
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        var lastTapTime = 0L
                                        val touchSlop = viewConfiguration.touchSlop
                                        // #GESTURE-2X (2026-12-22): время удержания до ускорения 2x —
                                        // pressDelay: 600 (xgplayer mobile/touch.js:36).
                                        val rate2xLongPressMs = 600L

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val startPos = down.position
                                            var isDragging = false
                                            var settledGestureType: String? = null
                                            // #GESTURE-SEEK (2026-12-22): старт и цель горизонтального
                                            // свайпа-seek (мс). Локальные переменные жеста — пересоздаются
                                            // на каждый проход awaitEachGesture.
                                            var seekStartMs = 0L
                                            var seekTargetMs = 0L
                                            var startBrightness = brightnessLevel
                                                .takeIf { it >= 0 }
                                                ?: run {
                                                    val act = context as? android.app.Activity
                                                    val win = act?.window
                                                    val cur = win?.attributes?.screenBrightness
                                                    if (cur != null && cur >= 0) cur else 0.5f
                                                }
                                            var startVolume = if (isMuted) 0f else volume

                                            // #GESTURE-2X (2026-12-22): long-press ускорение 2x — pressDelay: 600
                                            // и pressRate: 2 (xgplayer mobile/touch.js:34-43, mobile/index.js:66).
                                            // Локальные переменные жеста — пересоздаются на каждый проход
                                            // awaitEachGesture, как и seek-переменные #GESTURE-SEEK выше.
                                            // Движение до дедлайна допустимо в пределах touchSlop: порог
                                            // согласован с осевой логикой #GESTURE-SEEK (у xgplayer вместо
                                            // touchSlop miniStep: 2px, mobile/touch.js:40).
                                            var rate2xActive = false
                                            var prevPlaybackSpeed = 1f
                                            var lastEventUptimeMs = down.uptimeMillis
                                            val pressDeadlineMs = down.uptimeMillis + rate2xLongPressMs

                                            // #GESTURE-SEEK (2026-12-22): отмена жеста (уход композиции
                                            // плеера, перехват ввода) — сброс превью без seek. Нормальное
                                            // отпускание обрабатывается после цикла.
                                            try {
                                                do {
                                                    // #GESTURE-2X (2026-12-22): пока ось не зафиксирована и 2x не
                                                    // активирован, ожидание события гонится с таймером long-press
                                                    // (как __setPress в xgplayer mobile/touch.js:75-85). Если за
                                                    // 600 мс не пришло ни одного события — палец неподвижен и
                                                    // touch-поток молчит — активируем 2x. Без гонки с таймером
                                                    // активация была бы возможна только по следующему событию,
                                                    // а неподвижный палец событий не шлёт вовсе.
                                                    val event = if (!isDragging && !rate2xActive) {
                                                        val remainingMs = pressDeadlineMs - lastEventUptimeMs
                                                        if (remainingMs > 0L) {
                                                            withTimeoutOrNull(remainingMs) { awaitPointerEvent() }
                                                        } else {
                                                            null
                                                        }
                                                    } else {
                                                        awaitPointerEvent()
                                                    }
                                                    if (event == null) {
                                                        // #GESTURE-2X (2026-12-22): активация — по onPress
                                                        // (xgplayer mobile/index.js:578-591): запоминаем прежнюю
                                                        // скорость и включаем 2x. Некорректная прежняя скорость
                                                        // (<= 0 или NaN) заменяется на 1f — так её же вернём
                                                        // на отпускании и отмене.
                                                        prevPlaybackSpeed = exoPlayer.playbackParameters.speed
                                                            .takeIf { !it.isNaN() && it > 0f } ?: 1f
                                                        exoPlayer.setPlaybackSpeed(2f)
                                                        gestureType = "rate2x"
                                                        rate2xActive = true
                                                        continue
                                                    }
                                                    val change = event.changes.firstOrNull() ?: break
                                                    lastEventUptimeMs = change.uptimeMillis
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    if (rate2xActive) {
                                                        // #GESTURE-2X (2026-12-22): после активации все move-события
                                                        // поглощаются — осевая логика (#GESTURE-SEEK) и вертикальные
                                                        // жесты не должны срабатывать одновременно с ускорением.
                                                        // Отличие от xgplayer: там движение >= miniStep (2px) после
                                                        // press отменяет ускорение (touch.js:183-198); здесь 2x живёт
                                                        // до отпускания.
                                                        change.consume()
                                                        continue
                                                    }

                                                    val dx = change.position.x - startPos.x
                                                    val dy = change.position.y - startPos.y

                                                    if (!isDragging) {
                                                        // #GESTURE-SEEK (2026-12-22): фиксация оси ОДНИМ решением за
                                                        // жест — пороги из checkScope (xgplayer mobile/index.js,
                                                        // packages/xgplayer/src/plugins/mobile/index.js:317-330):
                                                        // ratio = |dx|*100/|dy| (INF при |dy| == 0). ratio >= 173
                                                        // (|dx|/|dy| >= 1.73) -> горизонталь (seek); ratio <= 57
                                                        // (|dx|/|dy| <= 0.57) -> вертикаль (яркость/громкость, триггер
                                                        // не менялся); иначе ось ещё не решена и ждём дальнейших
                                                        // движений. Решение принимается один раз и не меняется до
                                                        // конца жеста — иначе жест дрожит между осями: диагональные
                                                        // движения попеременно переключали бы seek и яркость/громкость.
                                                        val absDx = kotlin.math.abs(dx)
                                                        val absDy = kotlin.math.abs(dy)
                                                        if (absDx > touchSlop || absDy > touchSlop) {
                                                            val axisRatio = if (absDy > 0f) absDx * 100f / absDy else Float.MAX_VALUE
                                                            when {
                                                                axisRatio >= 173f -> {
                                                                    // Горизонталь -> seek. При duration <= 0 (live или
                                                                    // неизвестная длительность) жест игнорируем — ось
                                                                    // остаётся нерешённой (как onTouchStart в xgplayer,
                                                                    // mobile/index.js:393 — жест не стартует без duration).
                                                                    if (exoPlayer.duration > 0L) {
                                                                        isDragging = true
                                                                        settledGestureType = "seek"
                                                                        gestureType = "seek"
                                                                        seekStartMs = exoPlayer.currentPosition
                                                                        seekPreviewBaseMs = seekStartMs
                                                                        seekTargetMs = seekStartMs
                                                                        seekPreviewMs = seekStartMs
                                                                        change.consume()
                                                                    }
                                                                }
                                                                axisRatio <= 57f -> {
                                                                    // Вертикаль — яркость/громкость, как раньше.
                                                                    isDragging = true
                                                                    settledGestureType = if (startPos.x < size.width / 2f) "brightness" else "volume"
                                                                    gestureType = settledGestureType
                                                                    change.consume()
                                                                }
                                                                // Иначе (57 < ratio < 173) — ось не решена, ждём.
                                                            }
                                                        }
                                                    } else if (settledGestureType == "seek") {
                                                        change.consume()
                                                        // #GESTURE-SEEK: формула времени из xgplayer (mobile/index.js:
                                                        // executeMove:343 и updateTime:604-619, scopeM = 0.9,
                                                        // moveDuration = 360000): targetMs = start + dx/ширина * 0.9 * 360000.
                                                        // Ширина — контейнера жеста (size.width), не экрана. Во время
                                                        // драга только превью (как isTouchingSeek = false в xgplayer);
                                                        // сам seek — один раз на отпускании.
                                                        val widthPx = size.width.coerceAtLeast(1)
                                                        val durMs = exoPlayer.duration
                                                        val rawMs = seekStartMs + (dx / widthPx * 0.9f * 360_000f).toLong()
                                                        seekTargetMs = if (durMs > 0L) {
                                                            rawMs.coerceIn(0L, (durMs - 500L).coerceAtLeast(0L))
                                                        } else {
                                                            rawMs
                                                        }
                                                        seekPreviewMs = seekTargetMs
                                                    } else {
                                                        change.consume()
                                                        val totalDy = change.position.y - startPos.y
                                                        val fraction = (totalDy / size.height).coerceIn(-1f, 1f)

                                                        if (settledGestureType == "brightness") {
                                                            val newBrightness = (startBrightness - fraction).coerceIn(0f, 1f)
                                                            brightnessLevel = newBrightness
                                                            gestureValue = newBrightness
                                                            val act = context as? android.app.Activity
                                                            if (act != null) {
                                                                act.window.attributes = act.window.attributes.also {
                                                                    it.screenBrightness = newBrightness
                                                                }
                                                            }
                                                        } else {
                                                            val newVolume = (startVolume - fraction).coerceIn(0f, 1f)
                                                            volume = newVolume
                                                            gestureValue = newVolume
                                                            isMuted = newVolume < 0.01f
                                                            exoPlayer.volume = newVolume
                                                        }
                                                    }
                                                } while (true)
                                            } catch (ce: kotlin.coroutines.cancellation.CancellationException) {
                                                // #GESTURE-SEEK: превью сбрасывается, seek НЕ выполняется.
                                                if (settledGestureType == "seek") seekPreviewMs = null
                                                // #GESTURE-2X (2026-12-22): отмена жеста — тоже восстановление
                                                // скорости и сброс плашки, иначе 2x «залипнет» после ухода
                                                // композиции плеера или перехвата ввода.
                                                if (rate2xActive) {
                                                    exoPlayer.setPlaybackSpeed(prevPlaybackSpeed)
                                                    gestureType = null
                                                }
                                                throw ce
                                            }

                                            // #GESTURE-2X (2026-12-22): отпускание после ускорения —
                                            // восстановление прежней скорости и сброс плашки. По onPressEnd
                                            // (xgplayer mobile/index.js:593-602): player.playbackRate = pos.rate.
                                            // Тап-логика после long-press не выполняется (touch.js:177 —
                                            // click/dbclick только при !_pos.press && !_pos.moving); lastTapTime
                                            // не трогаем, чтобы следующий короткий тап не сработал как двойной.
                                            if (rate2xActive) {
                                                exoPlayer.setPlaybackSpeed(prevPlaybackSpeed)
                                                gestureType = null
                                            }

                                            // Если не был свайп — это тап
                                            if (!isDragging && !rate2xActive) {
                                                val now = System.currentTimeMillis()
                                                if (now - lastTapTime < 300) {
                                                    // Двойной тап: лево = -10с, право = +10с
                                                    val isLeft = startPos.x < size.width / 2f
                                                    val maxPos = if (exoPlayer.duration > 0) exoPlayer.duration else 0L
                                                    if (isLeft) {
                                                        // #STALL-JUMP (2026-12-22): гардь скраба.
                                                        lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000).coerceAtLeast(0))
                                                        seekLabel = "-10 сек"
                                                    } else {
                                                        // #STALL-JUMP (2026-12-22): гардь скраба.
                                                        lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                                        exoPlayer.seekTo((exoPlayer.currentPosition + 10_000).coerceAtMost(maxPos))
                                                        seekLabel = "+10 сек"
                                                    }
                                                    scope.launch {
                                                        delay(600)
                                                        seekLabel = null
                                                    }
                                                } else {
                                                    controlsVisible = !controlsVisible
                                                }
                                                lastTapTime = now
                                            }

                                            // #GESTURE-SEEK (2026-12-22): commit seek на отпускании —
                                            // player.seekTo(цель) один раз, превью сбрасывается. Семантика
                                            // endLastMove (xgplayer mobile/index.js:363-374): seek по
                                            // накопленной цели pos.time на touchEnd.
                                            if (isDragging && settledGestureType == "seek") {
                                                // #STALL-JUMP (2026-12-22): гардь скраба.
                                                lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                                exoPlayer.seekTo(seekTargetMs)
                                                seekPreviewMs = null
                                            }

                                            // Скрыть индикатор жеста
                                            if (isDragging) {
                                                scope.launch {
                                                    delay(400)
                                                    gestureType = null
                                                }
                                            }
                                        }
                                    },
                            )

                            // ── Big play button (playButton.s-a) — visible before start ──
                            // #VIDEO-PLAY-BUTTON: по центру и больше по размеру.
                            // Раньше: size(96.dp), icon 38.dp, БЕЗ .align() → TopStart.
                            // Теперь: size(120.dp), icon 56.dp, .align(Alignment.Center).
                            if (!hasStarted) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(120.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x80000000))
                                        .clickable {
                                            hasStarted = true
                                            exoPlayer.playWhenReady = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow, "Смотреть",
                                        // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                                        tint = controlsColor, modifier = Modifier.size(56.dp),
                                    )
                                }
                            }

                            // ── Seek indicator (double-tap circle like YouTube) ──
                            VKOverlayVisibility(
                                visible = seekLabel != null,
                                enter = fadeIn(tween(150)),
                                exit = fadeOut(tween(300)),
                                modifier = Modifier.align(Alignment.Center).offset(y = (-60).dp),
                            ) {
                                val isSeekForward = seekLabel?.startsWith("+") == true
                                Box(
                                    modifier = Modifier.size(64.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Background circle
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x99333333)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (isSeekForward) Icons.Filled.PlayArrow else Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = null,
                                            // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                                            tint = controlsColor,
                                            modifier = Modifier.size(28.dp),
                                        )
                                    }
                                }
                                Text(
                                    seekLabel ?: "",
                                    color = VK_CONTROL_TEXT,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.align(Alignment.BottomCenter).offset(y = 28.dp),
                                )
                            }

                            // ── Gesture overlay (brightness/volume swipe) ──
                            // #GESTURE-SEEK (2026-12-22): виден только для вертикальных жестов
                            // ("brightness"/"volume") — "seek" рисует свой оверлей ниже.
                            VKOverlayVisibility(
                                visible = gestureType == "brightness" || gestureType == "volume",
                                enter = fadeIn(tween(100)),
                                exit = fadeOut(tween(300)),
                                modifier = Modifier.align(
                                    if (gestureType == "brightness") Alignment.CenterStart else Alignment.CenterEnd,
                                ).padding(horizontal = 20.dp),
                            ) {
                                val isBrightness = gestureType == "brightness"
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        if (isBrightness) Icons.Outlined.BrightnessMedium
                                        else if (gestureValue < 0.01f) Icons.AutoMirrored.Outlined.VolumeOff
                                        else Icons.AutoMirrored.Outlined.VolumeUp,
                                        contentDescription = null,
                                        // #CTRL-COLOR (2026-12-21): иконка управления → controlsColor.
                                        tint = controlsColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color(0x4DFFFFFF)),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(gestureValue.coerceIn(0f, 1f))
                                                // #CTRL-COLOR (2026-12-21): заполнение полосы
                                                // громкости/яркости — как played-бокс таймлайна.
                                                .background(controlsColor),
                                        )
                                    }
                                    Text(
                                        text = "${(gestureValue * 100).toInt()}%",
                                        color = VK_CONTROL_TEXT, fontSize = 11.sp,
                                    )
                                }
                            }

                            // ── #GESTURE-SEEK (2026-12-22): превью времени при горизонтальном
                            // свайпе-seek — по центру снизу, над панелью управления. Стиль как
                            // у «Quality switch indicator»: тёмная плашка Color(0xB8000000),
                            // скругление 8dp, текст VK_CONTROL_TEXT (без синего/индиго).
                            VKOverlayVisibility(
                                visible = seekPreviewMs != null,
                                enter = fadeIn(tween(100)),
                                exit = fadeOut(tween(300)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(overlayBottomInset)
                                    .padding(bottom = 84.dp),
                            ) {
                                val previewTarget = seekPreviewMs
                                val previewText = if (previewTarget == null) {
                                    ""
                                } else {
                                    // Знак — направление свайпа от стартовой позиции жеста.
                                    val sign = if (previewTarget >= seekPreviewBaseMs) "+" else "-"
                                    sign + formatTime(previewTarget.toFloat()) + " / " + formatTime(durationMs)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xB8000000), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = previewText,
                                        color = VK_CONTROL_TEXT,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            // ── #GESTURE-2X (2026-12-22): плашка «2X» при long-press ускорении —
                            // по аналогии с xg-top-note в xgplayer (mobile/index.js:750-752).
                            // Тот же стиль, что у seek-превью #GESTURE-SEEK: тёмная плашка
                            // Color(0xB8000000), скругление 8dp, текст VK_CONTROL_TEXT.
                            VKOverlayVisibility(
                                visible = gestureType == "rate2x",
                                enter = fadeIn(tween(100)),
                                exit = fadeOut(tween(300)),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .then(overlayTopInset)
                                    .padding(top = 48.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xB8000000), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = "2X",
                                        color = VK_CONTROL_TEXT,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            // ── Quality switch indicator ──
                            if (isSwitchingQuality) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .background(Color(0x99000000), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = VK_WHITE, strokeWidth = 2.dp,
                                    )
                                    Text(
                                        // Fix #337: при переключении на HLS показываем "Авто".
                                        if (selectedHls) "Авто"
                                        else qualityOptions.getOrNull(selectedQualityIndex)?.label ?: "",
                                        color = VK_CONTROL_TEXT, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            // ── VK Controls overlay (wrapper-bottom.s-18) ──
                            // Находится ПОСЛЕ pointerInput Box → ВЫШЕ по z-order → получает тапы.
                            VKOverlayVisibility(
                                visible = controlsVisible && hasStarted,
                                enter = fadeIn(tween(250)),
                                exit = fadeOut(tween(250)),
                                modifier = Modifier.align(Alignment.BottomCenter).then(overlayBottomInset),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // ── Timeline (timeline.s-b + timeline-slider.s-1m) ──
                                    VKTimeline(
                                        controlsColor = controlsColor,
                                        currentPositionMs = currentPositionMs,
                                        bufferedPositionMs = bufferedPositionMs,
                                        durationMs = durationMs,
                                        onSeek = { fraction ->
                                            val targetMs = (fraction * durationMs).toLong()
                                            // #STALL-JUMP (2026-12-22): гардь скраба — drag слайдера
                                            // шлёт seek на каждый onValueChange, автопрыжки подавлены.
                                            lastUserSeekAtMs = android.os.SystemClock.elapsedRealtime()
                                            exoPlayer.seekTo(targetMs)
                                        },
                                    )

                                    // ── Controls bar (controls.s-18) ──
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        // controls-left.s-18
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            // #VIDEO-SERIES: SkipPrevious — только в режиме
                                            // плейлиста (видео открыто из альбома). На idx==0
                                            // disabled (предыдущего эпизода нет). seekToPrevious()
                                            // у ExoPlayer с плейлистом переходит на предыдущий
                                            // MediaItem (при REPEAT_MODE_OFF — на границе остаётся).
                                            if (isSeriesMode) {
                                                VKControlButton(
                                                    controlsColor = controlsColor,
                                                    icon = Icons.Filled.SkipPrevious,
                                                    contentDescription = "Предыдущий эпизод",
                                                    enabled = currentEpisodeIndex > 0,
                                                    onClick = { exoPlayer.seekToPrevious() },
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            // Play/Pause
                                            VKControlButton(
                                                controlsColor = controlsColor,
                                                icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = if (isPlaying) "Пауза" else "Смотреть",
                                                onClick = {
                                                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                                },
                                            )

                                            Spacer(modifier = Modifier.width(4.dp))

                                            // Time display (time.s-1n)
                                            // #VIDEO-TEXT-GRAY: серый вместо белого.
                                            // #CTRL-COLOR (2026-12-21): выбран пресет → время тоже перекрашено
                                            // (timeTextColor); «auto» → прежний серый VK_CONTROL_TEXT.
                                            Text(
                                                text = "${formatTime(currentPositionMs)} / ${formatTime(durationMs)}",
                                                color = timeTextColor,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(horizontal = 4.dp),
                                            )

                                            // #VIDEO-SERIES: SkipNext — только в режиме плейлиста.
                                            // На последнем эпизоде disabled. seekToNext() переходит
                                            // на следующий MediaItem; STATE_ENDED последнего эпизода
                                            // завершает воспроизведение (REPEAT_MODE_OFF по умолчанию).
                                            if (isSeriesMode) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                VKControlButton(
                                                    controlsColor = controlsColor,
                                                    icon = Icons.Filled.SkipNext,
                                                    contentDescription = "Следующий эпизод",
                                                    enabled = currentEpisodeIndex < playlist.size - 1,
                                                    onClick = { exoPlayer.seekToNext() },
                                                )
                                            }
                                        }

                                        // controls-right.s-18
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            // Mute/Volume
                                            VKControlButton(
                                                controlsColor = controlsColor,
                                                icon = if (isMuted || volume < 0.01f) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                                contentDescription = if (isMuted) "Включить звук" else "Выключить звук",
                                                onClick = {
                                                    isMuted = !isMuted
                                                    exoPlayer.volume = if (isMuted) 0f else volume
                                                },
                                            )

                                            Spacer(modifier = Modifier.width(4.dp))

                                            // Speed
                                            VKControlButton(
                                                controlsColor = controlsColor,
                                                icon = Icons.Outlined.Speed,
                                                contentDescription = "Скорость",
                                                onClick = {
                                                    settingsSubmenu = "speed"
                                                    settingsOpen = true
                                                },
                                            )

                                            Spacer(modifier = Modifier.width(4.dp))

                                            // Settings (gear) — opens quality/speed menu
                                            VKControlButton(
                                                controlsColor = controlsColor,
                                                icon = Icons.Filled.Settings,
                                                contentDescription = "Настройки",
                                                onClick = {
                                                    settingsSubmenu = "quality"
                                                    settingsOpen = true
                                                },
                                            )

                                            Spacer(modifier = Modifier.width(4.dp))

                                            // Fullscreen
                                            VKControlButton(
                                                controlsColor = controlsColor,
                                                icon = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                                contentDescription = if (isFullscreen) "Выйти из полноэкранного" else "На весь экран",
                                                onClick = { toggleFullscreen() },
                                            )

                                            Spacer(modifier = Modifier.width(4.dp))

                                            // PiP
                                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                                VKControlButton(
                                                    controlsColor = controlsColor,
                                                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                                    contentDescription = "Картинка в картинке",
                                                    onClick = {
                                                        // #PIP-VIDEO-ONLY: запускаем отдельную PiP-активность
                                                        // с текущим URL + позицией; основной плеер на паузе,
                                                        // чтобы не шли два потока одновременно.
                                                        val p = exoPlayer
                                                        val url = p.currentMediaItem?.localConfiguration?.uri?.toString()
                                                        if (url != null) {
                                                            p.playWhenReady = false
                                                            val act = context as? android.app.Activity
                                                            if (act != null) {
                                                                act.startActivity(
                                                                    re.pinok.ui.videoplayer.VideoPipActivity.intent(
                                                                        act,
                                                                        url,
                                                                        resolvedVideo.title,
                                                                        p.currentPosition,
                                                                        resolvedVideo.ownerId,
                                                                        resolvedVideo.id,
                                                                        // #PIP-INHERIT-SETTINGS: скорость наследуется от видеоплеера.
                                                                        playbackRate,
                                                                        resolvedVideo.duration,
                                                                    )
                                                                )
                                                                // #PIP-RETURN-POST (2026-11-17): после старта VideoPipActivity
                                                                // закрываем overlay видеоплеера — пользователь возвращается к
                                                                // посту, PiP плавает поверх. Раньше overlay оставался открытым →
                                                                // после разворачивания PiP и back пользователь не попадал на пост.
                                                                // Задержка 400мс: VideoPipActivity входит в PiP через ~200мс
                                                                // (onResume + postDelayed); закрываем overlay после входа в PiP,
                                                                // иначе мелькание fullscreen VideoPipActivity.
                                                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                                    onBack()
                                                                }, 400L)
                                                            }
                                                        }
                                                    },
                                                )
                                            }

                                            // Rotation lock (fullscreen only)
                                            if (isFullscreen) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                VKControlButton(
                                                    controlsColor = controlsColor,
                                                    icon = Icons.Outlined.Lock,
                                                    contentDescription = if (rotationLocked) "Разблокировать поворот" else "Заблокировать поворот",
                                                    onClick = {
                                                        rotationLocked = !rotationLocked
                                                        val act = context as? android.app.Activity
                                                        if (act != null) {
                                                            act.requestedOrientation = if (rotationLocked) {
                                                                if (isLandscape) {
                                                                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                                                } else {
                                                                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                                                }
                                                            } else {
                                                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
                                                            }
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // ── Settings menu popup (settings-menu.s-p) ──
                            if (settingsOpen && hasStarted) {
                                VKSettingsPopup(
                                    showQualitySelector = showQualitySelector,
                                    qualityOptions = qualityOptions,
                                    selectedQualityIndex = selectedQualityIndex,
                                    hlsOption = hlsOption,
                                    selectedHls = selectedHls,
                                    failedQualities = failedQualities,
                                    playbackRates = PLAYBACK_RATES,
                                    currentPlaybackRate = playbackRate,
                                    submenu = settingsSubmenu,
                                    onDismiss = {
                                        settingsOpen = false
                                        settingsSubmenu = null
                                    },
                                    onQualitySelected = { idx ->
                                        // Fix #337: switchQuality сам валидирует (failed-качества
                                        // заблокированы) и устанавливает selectedQualityIndex/
                                        // selectedHls — не делаем этого здесь, чтобы подсветка
                                        // не съезжала на заблокированный пункт.
                                        switchQuality(idx)
                                        settingsOpen = false
                                        settingsSubmenu = null
                                    },
                                    onHlsSelected = {
                                        switchToHls()
                                        settingsOpen = false
                                        settingsSubmenu = null
                                    },
                                    onPlaybackRateSelected = { rate ->
                                        playbackRate = rate
                                        // #SPEED-HANDOFF 2026-12-17: setPlaybackSpeed =
                                        // PlaybackParameters(speed, /*pitch=*/1.0f) — Media3
                                        // Sonic time-stretch с preserved pitch (без «беличьего»
                                        // голоса). Reapply после handoff (PiP/background).
                                        exoPlayer.setPlaybackSpeed(rate)
                                        // #PLYR-PATTERNS + #SPEED-PERSIST 2026-12-17: персист
                                        // скорости в SovaPrefs — при следующем открытии любого
                                        // видео ExoPlayer стартует с этой скоростью (см.
                                        // remember(resolvedVideo) инициализация playbackRate
                                        // выше). coerceIn — защита от значений вне 0.25..4.0.
                                        // Скорость переживает foreground→background→PiP handoff
                                        // (VideoPlaybackBus.playerRef = общий инстанс плеера;
                                        // PiP читает EXTRA_PLAYBACK_RATE из VideoPlaybackBus).
                                        scope.launch { app.prefs.setVideoPlaybackRate(rate) }
                                    },
                                    isLoop = isLoop,
                                    onLoopToggle = {
                                        // #PLYR-PATTERNS: toggle ExoPlayer.repeatMode между
                                        // REPEAT_MODE_OFF и REPEAT_MODE_ALL. isLoop хранится
                                        // локально (remember) — reapply'ится при пересоздании
                                        // плеера в remember(resolvedVideo, okMetadata).
                                        isLoop = !isLoop
                                        exoPlayer.repeatMode = if (isLoop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
                                    },
                                    onSubmenuOpen = { menu ->
                                        settingsSubmenu = menu
                                    },
                                )
                            }

                            // ── Fix #383 #COMMUNITY-VIDEO-PARITY: фуллскрин-стрип действий ──
                            // В immersive (fullscreen/landscape) портретный блок под
                            // плеером скрыт (useFillMax) — именно из-за этого при просмотре
                            // видео сообществ «пропадали» ВСЕ действия: лайк, комментарии,
                            // поделиться, просмотры. Теперь вертикальный VK-стиль стрип
                            // справа виден вместе с контролами (controlsVisible && hasStarted),
                            // тач-таргеты ≥44dp. Для внешних видео без ownerId/id
                            // (YouTube/iframe) VK-действия неприменимы — стрип не показываем.
                            if (resolvedVideo.id > 0L && resolvedVideo.ownerId != 0L) {
                                VKOverlayVisibility(
                                    visible = controlsVisible && hasStarted,
                                    enter = fadeIn(tween(250)),
                                    exit = fadeOut(tween(250)),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 4.dp, bottom = 72.dp),
                                ) {
                                    ImmersiveVideoActionsColumn(
                                        controlsColor = controlsColor,
                                        video = resolvedVideo,
                                        isLiked = videoLiked,
                                        likeCount = videoLikeCount,
                                        // W30-2: паритет «Добавить»/«Ещё» в immersive-стрипе.
                                        addedToMine = addedToMine,
                                        inBookmarks = inBookmarks,
                                        onToggleLike = { toggleVideoLike() },
                                        onOpenComments = { showCommentsSheet = true },
                                        onShare = { showShareSheet = true },
                                        onAddToMine = { addToMine() },
                                        onToggleBookmark = { toggleVideoBookmark() },
                                        onDownload = { downloadFromMenu() },
                                        onReport = { showReportConfirm = true },
                                        onCopyLink = { copyVideoLink() },
                                        onRemoveMine = { removeMineCopy() },
                                    )
                                }
                            }
                        }

                        // ── #MINI-PROGRESS (2026-12-22): мини-полоса прогресса при скрытых контролах ──
                        // Порт xgplayer MiniProgress (packages/xgplayer/src/plugins/progress/
                        // miniProgress.js): полоса высотой 2px (defaultConfig.height: 2,
                        // miniProgress.js:15), внизу плеера (bottom: 0 — index.scss:262),
                        // видна когда контролы неактивны (mode: 'auto' → .xgplayer-inactive,
                        // index.scss:295-299), pointer-events: none — жесты проходят насквозь
                        // (index.scss:263). Пока контролы видимы — рисуется полноценный
                        // VKTimeline, полоса скрыта. Гардь live/unknown: duration <= 0 не
                        // показываем (у live ExoPlayer.duration = TIME_UNSET < 0); IDLE/ENDED
                        // тоже скрывают. Полоса без clickable/pointerInput — НЕ потребляет
                        // события жестового слоя (#GESTURE-SEEK/#GESTURE-2X).
                        VKOverlayVisibility(
                            visible = !controlsVisible && durationMs > 0f &&
                                playbackState != Player.STATE_IDLE &&
                                playbackState != Player.STATE_ENDED,
                            enter = fadeIn(tween(250)),
                            exit = fadeOut(tween(250)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .then(overlayBottomInset),
                        ) {
                            MiniProgressBar(
                                positionMs = currentPositionMs,
                                bufferedMs = bufferedPositionMs,
                                durationMs = durationMs,
                                controlsColor = controlsColor,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (!useFillMax) {
            /**
             * #VIDEO-TEXT-EXPAND (волна 18-η): пагинация текста под открытым видео
             * (портретный режим, useFillMax == false). Паттерн Fix #345
             * (CommunityScreen): свёрнутый текст с maxLines + Ellipsis, детект
             * РЕАЛЬНОГО переполнения через TextLayoutResult.hasVisualOverflow
             * (onTextLayout), разворот по тапу. Задокументированные решения:
             * 1. Заголовок — maxLines 2; тап по переполненному разворачивает,
             *    повторный тап по развёрнутому СВОРАЧИВАЕТ (VK web не возвращает,
             *    но честный toggle удобнее — разрешено ТЗ; без overflow текст
             *    некликабелен — нет ложной клик-зоны).
             * 2. Описание — maxLines 4; текстовая кнопка «Показать ещё»/«Свернуть»
             *    (акцентный синий Fix #345, 14sp) + тап по самому тексту тоже
             *    разворачивает/сворачивает.
             * 3. Состояния разворота — rememberSaveable (переживают recreation
             *    и process death), ключ resolvedVideo.id — смена видео сбрасывает.
             * 4. Флаг overflow синхронизируется с фактическим лэйаутом на каждой
             *    перекомпоновке (свёрнуто — hasVisualOverflow, развёрнуто — false):
             *    кнопка появляется только когда текст реально не влез, и исчезает,
             *    если текст обновился на короткий.
             * 5. Fix #350 (20-A, скрин юзера 08.09.2026 16:45 «нет пагинации»):
             *    инфо-блок занимает ОСТАТОК экрана (weight(1f) внутри внешнего
             *    Column, плеер — выше с aspectRatio 16:9) и ПРОКРУЧИВАЕТСЯ
             *    (verticalScroll). До фикса колонка росла вниз без скролла:
             *    развёрнутый текст (тап «Показать ещё») обрезался нижней
             *    границей экрана, «Свернуть» оставалась за вьюпортом — текст
             *    дальше был недостижим. Та же обрезка грозила и свёрнутому
             *    состоянию на малых экранах (2 строки титула + 4 описания +
             *    действия > остаток экрана).
             * 6. Порядок — как в приложении VK на странице видео: заголовок →
             *    просмотры → строка действий (VideoActionBar) → описание.
             *    VideoActionBar поднят НАД описанием: лайк/шеринг/скачивание
             *    доступны сразу, без прокрутки через развёрнутый текст (раньше
             *    стоял под ним и уезжал за экран вместе с ним).
             * 7. Клик-зоны не пересекаются: clickable висит ТОЛЬКО на своём
             *    тексте/кнопке. Просмотры — без изменений. Immersive/
             *    landscape-ветку (useFillMax == true) не трогаем.
             */
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                // ── Заголовок: свёрнут до 2 строк, тап-toggle при переполнении ──
                var titleExpanded by rememberSaveable(resolvedVideo.id) { mutableStateOf(false) }
                var titleOverflowed by rememberSaveable(resolvedVideo.id) { mutableStateOf(false) }
                Text(
                    text = resolvedVideo.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = VK_WHITE,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    modifier = if (titleOverflowed || titleExpanded) {
                        Modifier.clickable { titleExpanded = !titleExpanded }
                    } else {
                        Modifier
                    },
                    onTextLayout = { result ->
                        titleOverflowed = !titleExpanded && result.hasVisualOverflow
                    },
                    maxLines = if (titleExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (resolvedVideo.views > 0) "${resolvedVideo.views.toCountString()} просмотров" else "Нет просмотров",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VK_TEXT_SECONDARY,
                    fontSize = 14.sp,
                )
                Spacer(modifier = Modifier.height(12.dp))
                // 20-A: строка действий ПЕРЕД описанием (порядок VK; была под ним
                // и уезжала за экран вместе с развёрнутым текстом — см. KDoc п.6).
                // Fix #383 #COMMUNITY-VIDEO-PARITY: VideoActionBar → VideoActionsRow
                // (лайк + комментарии + поделиться + просмотры; состояние и API —
                // toggleVideoLike/videoLiked/videoLikeCount, шторки Comments/Share).
                VideoActionsRow(
                    video = resolvedVideo,
                    subTextColor = VK_TEXT_SECONDARY,
                    isLiked = videoLiked,
                    likeCount = videoLikeCount,
                    // W30-2: паритет «Добавить»/«Ещё» (data-testid
                    // video_page_add_to_my_playlist / video_page_more_button).
                    addedToMine = addedToMine,
                    inBookmarks = inBookmarks,
                    onToggleLike = { toggleVideoLike() },
                    onOpenComments = { showCommentsSheet = true },
                    onShare = { showShareSheet = true },
                    onAddToMine = { addToMine() },
                    onToggleBookmark = { toggleVideoBookmark() },
                    onDownload = { downloadFromMenu() },
                    onReport = { showReportConfirm = true },
                    onCopyLink = { copyVideoLink() },
                    onRemoveMine = { removeMineCopy() },
                )
                val desc = resolvedVideo.description
                if (!desc.isNullOrBlank()) {
                    // ── Описание: свёрнуто до 4 строк, тап-toggle + кнопка-текст ──
                    var descExpanded by rememberSaveable(resolvedVideo.id) { mutableStateOf(false) }
                    var descOverflowed by rememberSaveable(resolvedVideo.id) { mutableStateOf(false) }
                    Spacer(modifier = Modifier.height(12.dp))
                    // Refactor W0: linkify дорогой (regex) — кэшируем по описанию.
                    val descText = remember(desc) {
                        linkifyVkText(
                            desc,
                            Color(0xFF1976D2),
                            onUrlClick = { url -> openUrlExternal(context, url) },
                        )
                    }
                    Text(
                        text = descText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = VK_WHITE.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        modifier = if (descOverflowed || descExpanded) {
                            Modifier.clickable { descExpanded = !descExpanded }
                        } else {
                            Modifier
                        },
                        onTextLayout = { result ->
                            descOverflowed = !descExpanded && result.hasVisualOverflow
                        },
                        maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // «Показать ещё»/«Свернуть» — только при реальном hasVisualOverflow
                    // (Fix #345: акцентный цвет, bodyMedium = 14sp).
                    if (descOverflowed || descExpanded) {
                        Text(
                            text = if (descExpanded) "Свернуть" else "Показать ещё",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF1976D2),
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clickable { descExpanded = !descExpanded },
                        )
                    }
                }
            }
            }
        }
    }

    // ── Fix #383 #COMMUNITY-VIDEO-PARITY: шторки действий плеера ──
    // ModalBottomSheet рендерится в собственном окне — расположение в композиции
    // не влияет на вид; держим рядом с плеером для единого состояния. Сами шторки
    // работают на реальном API (video.getComments/video.createComment,
    // messages.send/wall.post с video-attachment) — см. реализации ниже.
    if (showCommentsSheet) {
        VideoCommentsSheet(
            video = resolvedVideo,
            onDismiss = { showCommentsSheet = false },
            onUserClick = onUserClick,
            // #NOTIF-UNIFORM-CARD (2026-11-05): скролл к целевому комментарию
            // при входе через clip/видео-уведомление с reply=.
            scrollToCommentId = pendingCommentId,
        )
    }
    if (showShareSheet) {
        VideoShareSheet(
            video = resolvedVideo,
            onDismiss = { showShareSheet = false },
        )
    }
    // DL-D (Wave 2) #VIDEO-DOWNLOAD-SHEET: шторка выбора качества скачивания
    // (рядом с прочими шторками плеера — ModalBottomSheet рендерится в своём окне,
    // расположение в композиции не влияет, см. комментарий выше).
    if (showQualitySheet) {
        val qv = qualityVideo
        if (qv != null) {
            VideoDownloadSheet(
                video = qv,
                onDismiss = { showQualitySheet = false },
                onPick = { fileKey ->
                    // #CLIP-DL (2026-12-20): клип из плеера → ClipVideoDownloadManager
                    // (manual=true — запись в .meta с manual=true, TTL/LRU её не удаляют,
                    // попадает во вкладку «Клипы»); обычное видео — как раньше
                    // в VideoDownloadManager. Выбор качества (fileKey) сохранён.
                    if (qv.isClip) {
                        ClipVideoDownloadManager.enqueueDownload(
                            video = qv,
                            fileKey = fileKey,
                            manual = true,
                        )
                    } else {
                        VideoDownloadManager.enqueueDownload(qv, fileKey)
                    }
                },
            )
        }
    }

    // W30-2 #VIDEO-REPORT: confirm-диалог «Пожаловаться» — на уровне композабла
    // экрана, не внутри скролл-контейнеров/меню (урок #PIN-DIALOG-OVERLAY).
    // Причина НЕ выбирается (не знаем честно): video.report с reason=5 —
    // дефолт метода («прочее»), см. VKApiClient :4148.
    if (showReportConfirm) {
        re.pinok.ui.components.ConfirmDialog(
            title = "Пожаловаться",
            text = "Отправить жалобу на видео?",
            confirmLabel = "Отправить",
            danger = false,
            onConfirm = {
                showReportConfirm = false
                sendVideoReport()
            },
            onDismiss = { showReportConfirm = false },
        )
    }
}

// ── VK-style timeline slider (timeline-slider.s-1m) ──────────────────
// #PLYR-PATTERNS: seek-tooltip helper. formatTime в VideoPlayerScreen scope
// (local fun) недоступен из private composable, поэтому дублируем логику
// тут (m:ss или h:mm:ss). Используется Popup'ом при перетаскивании slider'а.
private fun formatTimelineTime(ms: Float): String {
    if (ms <= 0) return "0:00"
    val totalSec = (ms / 1000).toLong()
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%d:%02d", m, s)
    }
}

@Composable
private fun VKTimeline(
    // #CTRL-COLOR (2026-12-21): цвет played-бокса, буфера и тултипа таймлайна.
    controlsColor: Color,
    currentPositionMs: Float,
    bufferedPositionMs: Float,
    durationMs: Float,
    onSeek: (Float) -> Unit,
) {
    val progress = if (durationMs > 0) currentPositionMs / durationMs else 0f
    val buffered = if (durationMs > 0) bufferedPositionMs / durationMs else 0f
    // #PLYR-PATTERNS: seek-tooltip — Popup с целевым временем над thumb'ом при
    // перетаскивании (как в Plyr). interactionSource + collectIsDraggedAsState
    // дают активное состояние drag'а; dragFraction — последняя fraction от
    // onValueChange (целевая позиция, не currentPositionMs — иначе tooltip
    // отставал бы на кадр). BoxWithConstraints даёт ширину в Dp для позиционирования
    // Popup'а по горизонтали над thumb'ом.
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    var dragFraction by remember { mutableFloatStateOf(progress) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(0.dp)),
            ) {
                // Background bar (bars.s-1m)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .background(VK_SLIDER_BG),
                )
                // Buffered (loaded.s-1m)
                // #CTRL-COLOR (2026-12-21): буфер — controlsColor с прежней альфой 0.4
                // (эквивалент VK_SLIDER_BG в белом пресете); фон-трек остаётся VK_SLIDER_BG.
                Box(
                    modifier = Modifier
                        .fillMaxWidth(buffered)
                        .fillMaxHeight()
                        .background(controlsColor.copy(alpha = 0.4f)),
                )
                // Played (filled.s-1m)
                // #CTRL-COLOR (2026-12-21): played-бокс — controlsColor (пресет пользователя).
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(controlsColor),
                )
            }

            // Invisible slider for interaction
            Slider(
                value = progress.coerceIn(0f, 1f),
                onValueChange = {
                    // #PLYR-PATTERNS: запоминаем целевую fraction для tooltip'а
                    // ДО вызова onSeek (onSeek → exoPlayer.seekTo, позиция
                    // обновится в следующем кадре — tooltip должен быть мгновенным).
                    dragFraction = it
                    onSeek(it)
                },
                interactionSource = interactionSource,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .offset(y = (-14).dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
            )
        }

        // #PLYR-PATTERNS: seek tooltip Popup — показывается только в активном
        // drag'е (isDragged) и когда известна длительность. alignment=TopCenter
        // → popup по центру-сверху timeline; offset сдвигает по X к thumb'у
        // ((dragFraction - 0.5) * width) и по Y над timeline (~-44dp).
        if (isDragged && durationMs > 0) {
            val targetMs = dragFraction * durationMs
            Popup(
                alignment = Alignment.TopCenter,
                offset = with(density) {
                    IntOffset(
                        x = (maxWidth * (dragFraction - 0.5f)).roundToPx(),
                        y = (-44).dp.roundToPx(),
                    )
                },
            ) {
                Box(
                    modifier = Modifier
                        .background(Color(0xE6000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = formatTimelineTime(targetMs),
                        // #CTRL-COLOR (2026-12-21): время в тултипе — controlsColor
                        // (фон тултипа Color(0xE6000000) не меняем).
                        color = controlsColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// ── #MINI-PROGRESS (2026-12-22): мини-полоса прогресса (xgplayer miniProgress) ──
// Два слоя поверх тусклого фона: buffered (приглушённый) под played (акцентный) —
// аналог xg-mini-progress-cache/xg-mini-progress-played
// (packages/xgplayer/src/plugins/progress/index.scss:276-281). Высота 2dp
// (miniProgress.js:15 — defaultConfig.height: 2). Палитра — как в VKTimeline:
// фон VK_SLIDER_BG, buffered = controlsColor с альфой 0.4 (xgplayer cached —
// rgba(255,255,255,.50), style/variable.scss:8), played = controlsColor.
// Без clickable/pointerInput — события не потребляются (pointer-events: none
// в xgplayer, index.scss:263): жесты #GESTURE-SEEK/#GESTURE-2X работают поверх.
@Composable
private fun MiniProgressBar(
    positionMs: Float,
    bufferedMs: Float,
    durationMs: Float,
    // #CTRL-COLOR: единая палитра с VKTimeline — played-слой и буфер того же
    // пресетного цвета, что и основная полоса при видимых контролах.
    controlsColor: Color,
    modifier: Modifier = Modifier,
) {
    // Защита деления: duration <= 0 (live/unknown/нет метаданных) — fractions 0,
    // слои пустые (в xgplayer update() при !duration — early return,
    // miniProgress.js:51-53).
    val playedFraction = if (durationMs > 0f) (positionMs / durationMs).coerceIn(0f, 1f) else 0f
    val bufferedFraction = if (durationMs > 0f) (bufferedMs / durationMs).coerceIn(0f, 1f) else 0f
    Box(modifier = modifier.height(2.dp)) {
        // Фоновый трек — тусклый (как VKTimeline background, bars.s-1m).
        Box(modifier = Modifier.fillMaxSize().background(VK_SLIDER_BG))
        // Buffered-слой — приглушённый controlsColor 0.4 (xgplayer cached:
        // rgba(255,255,255,.50) — variable.scss:8; альфа 0.4 — палитра VKTimeline).
        Box(
            modifier = Modifier
                .fillMaxWidth(bufferedFraction)
                .fillMaxHeight()
                .background(controlsColor.copy(alpha = 0.4f)),
        )
        // Played-слой — акцентный controlsColor (как VKTimeline played-бокс).
        Box(
            modifier = Modifier
                .fillMaxWidth(playedFraction)
                .fillMaxHeight()
                .background(controlsColor),
        )
    }
}

// ── VK control button (btn-container.s-1p > btn.s-27) ────────────────
@Composable
private fun VKControlButton(
    // #CTRL-COLOR (2026-12-21): цвет иконки управления (пресет пользователя).
    controlsColor: Color,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    // #VIDEO-SERIES: enabled=false — кнопка next/prev эпизода на границе плейлиста
    // (idx==0 для SkipPrevious, idx==last для SkipNext). Material3 IconButton с
    // enabled=false сам затемняет иконку и не зовёт onClick — отдельный tint не нужен.
    enabled: Boolean = true,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(40.dp),
    ) {
        Icon(
            icon, contentDescription,
            // #CTRL-COLOR (2026-12-21): tint иконки — controlsColor;
            // disabled-альфа 0.3 прежняя.
            tint = if (enabled) controlsColor else controlsColor.copy(alpha = 0.3f),
            modifier = Modifier.size(24.dp),
        )
    }
}

// ── VK Settings popup (settings-menu-container.s-p) ──────────────────
@Composable
private fun VKSettingsPopup(
    showQualitySelector: Boolean,
    qualityOptions: List<QualityOption>,
    selectedQualityIndex: Int,
    hlsOption: QualityOption?,
    selectedHls: Boolean,
    failedQualities: Set<String>,
    playbackRates: List<Float>,
    currentPlaybackRate: Float,
    submenu: String?,
    // #PLYR-PATTERNS: loop toggle — «Повтор» в корневом меню. isLoop=false →
    // REPEAT_MODE_OFF, true → REPEAT_MODE_ALL. Чекмарк (selected) при активном.
    isLoop: Boolean,
    onDismiss: () -> Unit,
    onQualitySelected: (Int) -> Unit,
    onHlsSelected: () -> Unit,
    onPlaybackRateSelected: (Float) -> Unit,
    onLoopToggle: () -> Unit,
    onSubmenuOpen: (String?) -> Unit,
) {
    // Simple popup overlay
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.BottomEnd,
    ) {
        // Menu container
        Column(
            modifier = Modifier
                .padding(end = 62.dp, bottom = 57.dp) // Смещено левее чтобы не перекрывать fullscreen кнопку
                .widthIn(max = 300.dp)
                .heightIn(max = 350.dp) // Ограничение высоты — ниже пойдёт скролл
                .clip(RoundedCornerShape(8.dp))
                .background(VK_SETTINGS_BG)
                .verticalScroll(rememberScrollState())
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}, // consume click
                ),
        ) {
            if (submenu == null || submenu == "quality") {
                if (submenu == "quality") {
                    VKSettingsHeader(
                        title = "Качество",
                        onBack = { onSubmenuOpen(null) },
                        onClose = onDismiss,
                    )
                    // Quality items (only in quality sub-menu)
                    if (showQualitySelector && qualityOptions.isNotEmpty()) {
                        // Fix #337: HLS-адаптивный поток ("Авто") — рабочий выбор
                        // для устройств, не поддерживающих HEVC. Показываем первым,
                        // если VK отдал настоящий m3u8-плейлист.
                        if (hlsOption != null) {
                            VKSettingsItem(
                                label = hlsOption.label,
                                sublabel = "адаптивное",
                                selected = selectedHls,
                                onClick = onHlsSelected,
                            )
                            VKSettingsDivider()
                        }
                        qualityOptions.forEachIndexed { index, option ->
                            val isFailed = option.key in failedQualities
                            VKSettingsItem(
                                label = option.label,
                                // Fix #337: упавшие (HEVC) качества — disabled,
                                // подсветка только если выбрано и не failed.
                                selected = !selectedHls && index == selectedQualityIndex && !isFailed,
                                enabled = !isFailed,
                                sublabel = if (isFailed) "недоступно" else null,
                                onClick = { onQualitySelected(index) },
                            )
                        }
                    }
                } else {
                    VKSettingsHeader(
                        title = "Настройки",
                        onClose = onDismiss,
                    )
                }

                if (submenu == null) {
                    // Speed
                    VKSettingsItem(
                        label = "Скорость",
                        sublabel = formatPlaybackRate(currentPlaybackRate),
                        onClick = { onSubmenuOpen("speed") },
                    )
                    // #PLYR-PATTERNS: loop toggle («Повтор») — третий пункт корневого
                    // меню. Не открывает подменю — мгновенно toggles ExoPlayer.repeatMode
                    // между REPEAT_MODE_OFF и REPEAT_MODE_ALL. Чекмарк (selected=isLoop)
                    // показывается VKSettingsItem'ом когда цикл активен. Sublabel —
                    // статус для визуальной обратной связи (Вкл/Выкл).
                    VKSettingsDivider()
                    VKSettingsItem(
                        label = "Повтор",
                        sublabel = if (isLoop) "вкл" else null,
                        selected = isLoop,
                        onClick = onLoopToggle,
                    )
                }
            }

            if (submenu == "speed") {
                VKSettingsHeader(
                    title = "Скорость",
                    onBack = { onSubmenuOpen(null) },
                    onClose = onDismiss,
                )
                playbackRates.forEach { rate ->
                    VKSettingsItem(
                        label = if (rate == 1f) "Обычная" else "${rate}x",
                        selected = rate == currentPlaybackRate,
                        onClick = { onPlaybackRateSelected(rate) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VKSettingsHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Text(
                "← ",
                color = VK_WHITE,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onBack),
            )
        }
        Text(
            title,
            color = VK_WHITE,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            "✕",
            color = VK_WHITE,
            fontSize = 13.sp,
            modifier = Modifier
                .size(28.dp)
                .clickable(onClick = onClose),
            textAlign = TextAlign.Center,
        )
    }
    VKSettingsDivider()
}

@Composable
private fun VKSettingsItem(
    label: String,
    sublabel: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    // Fix #337: disabled-пункты (упавшие HEVC-качества) — серый текст и
    // отсутствие кликабельности, чтобы пользователь видел, что качество
    // недоступно на устройстве, а не пытался его выбрать вхолостую.
    val labelColor = if (enabled) VK_WHITE else VK_WHITE.copy(alpha = 0.35f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Spacer(modifier = Modifier.width(28.dp)) // space for check icon
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                color = labelColor,
                fontSize = 13.sp,
            )
            if (sublabel != null) {
                Text(
                    sublabel,
                    color = VK_WHITE.copy(alpha = if (enabled) 0.5f else 0.3f),
                    fontSize = 12.sp,
                )
            }
        }
        if (selected) {
            Icon(
                Icons.Filled.Check, "Выбрано",
                tint = VK_GREEN,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VKSettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(1.dp)
            .background(Color(0x3DFFFFFF)), // white-alpha-24
    )
}

private fun formatPlaybackRate(rate: Float): String {
    return if (rate == 1f) "Обычная" else "${rate}x"
}

/**
 * Sprint 2, P1-2 (#89): Action bar для видео — лайк (кликабельный) + просмотры.
 *
 * Fix #383 #COMMUNITY-VIDEO-PARITY: добавлены «Комментарии» (шторка со списком
 * из video.getComments) и «Поделиться» (шторка: чат / своя стена / ссылка).
 * Состояние лайка поднято на уровень VideoPlayerScreen — портретный row и
 * фуллскрин-стрип используют одно состояние и не расходятся. Тач-таргеты ≥44dp
 * (heightIn(min = 44.dp) на кликабельных группах).
 *
 * W30-2 (паритет футера страницы видео VK web): добавлены
 *  - «Добавить» (data-testid video_page_add_to_my_playlist): video.add копию
 *    себе; после успеха — CheckCircle, снятие только через меню «Ещё»;
 *  - «Ещё» (data-testid video_page_more_button): DropdownMenu с закладками
 *    (fave.add/removeVideo), скачиванием (VideoDownloadManager), жалобой
 *    (video.report, confirm-диалог на уровне экрана), копированием ссылки и
 *    «Удалить у себя» (videoDelete моей копии) — общий набор VideoMoreMenuItems.
 */
@Composable
private fun VideoActionsRow(
    video: Video,
    subTextColor: Color,
    isLiked: Boolean,
    likeCount: Int,
    addedToMine: Boolean,
    inBookmarks: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onAddToMine: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownload: () -> Unit,
    onReport: () -> Unit,
    onCopyLink: () -> Unit,
    onRemoveMine: () -> Unit,
) {
    // W30-2: локальный флаг раскрытия меню «Ещё» (DropdownMenu — popup,
    // не диспоузится скроллом: урок #PIN-DIALOG-OVERLAY здесь не применим,
    // но confirm-диалог жалобы всё равно живёт на уровне экрана).
    var moreOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Лайк — реальный API likes.add/likes.delete (type=video), см. toggleVideoLike.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clickable(onClick = onToggleLike)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        ) {
            Icon(
                if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                "Лайк",
                modifier = Modifier.size(20.dp),
                tint = if (isLiked) Color(0xFFE53935) else subTextColor,
            )
            if (likeCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = likeCount.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isLiked) Color(0xFFE53935) else subTextColor,
                    fontSize = 14.sp,
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        // Комментарии — video.getComments/video.createComment (Fix #383). Счётчик
        // из video.get (extended): если VK не вернул счётчик — показываем иконку
        // без числа (честно: список всё равно откроется и покажет реальное).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clickable(onClick = onOpenComments)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        ) {
            Icon(
                Icons.Outlined.ChatBubbleOutline,
                "Комментарии",
                modifier = Modifier.size(20.dp),
                tint = subTextColor,
            )
            if (video.commentsCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = video.commentsCount.toCountString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = subTextColor,
                    fontSize = 14.sp,
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        // Поделиться — шторка: отправить в чат (video-attachment) / на свою стену /
        // скопировать ссылку (Fix #383).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clickable(onClick = onShare)
                .padding(vertical = 6.dp, horizontal = 4.dp),
        ) {
            Icon(
                Icons.Filled.Share,
                "Поделиться",
                modifier = Modifier.size(20.dp),
                tint = subTextColor,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        // W30-2 #VIDEO-ADD-TO-MINE: «Добавить» (data-testid
        // video_page_add_to_my_playlist) — video.add копию себе; после успеха
        // CheckCircle (+VK_GREEN), снятие — только через меню «Ещё» →
        // «Удалить у себя». Явный if вместо elvis/!! по #NULL-ЯВНО.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .then(if (addedToMine) Modifier else Modifier.clickable(onClick = onAddToMine))
                .padding(vertical = 6.dp, horizontal = 4.dp),
        ) {
            Icon(
                if (addedToMine) Icons.Filled.CheckCircle else Icons.Filled.AddCircle,
                if (addedToMine) "Добавлено" else "Добавить себе",
                modifier = Modifier.size(20.dp),
                tint = if (addedToMine) VK_GREEN else subTextColor,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        // W30-2 #VIDEO-MORE-MENU: «Ещё» (data-testid video_page_more_button) —
        // DropdownMenu (popup, поверх скролл-контейнера) с общим набором
        // VideoMoreMenuItems: закладки / скачать / пожаловаться / ссылка /
        // удалить у себя.
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable { moreOpen = true }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
            ) {
                Icon(
                    Icons.Outlined.MoreHoriz,
                    "Ещё",
                    modifier = Modifier.size(20.dp),
                    tint = subTextColor,
                )
            }
            DropdownMenu(
                expanded = moreOpen,
                onDismissRequest = { moreOpen = false },
            ) {
                VideoMoreMenuItems(
                    inBookmarks = inBookmarks,
                    onToggleBookmark = onToggleBookmark,
                    onDownload = onDownload,
                    onReport = onReport,
                    onCopyLink = onCopyLink,
                    onRemoveMine = onRemoveMine,
                    onDismiss = { moreOpen = false },
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        // Просмотры — поле views из video.get (extended), только счётчик.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Visibility,
                null,
                modifier = Modifier.size(20.dp),
                tint = subTextColor,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = video.views.toCountString(),
                style = MaterialTheme.typography.bodyMedium,
                color = subTextColor,
                fontSize = 14.sp,
            )
        }
    }
}

/**
 * Fix #383 #COMMUNITY-VIDEO-PARITY: вертикальный VK-стиль стрип действий справа
 * для immersive-режима плеера (fullscreen/landscape). Лайк — кликабельный,
 * комментарии и «Поделиться» открывают шторки, просмотры — счётчик без клика.
 *
 * W30-2: паритет футера VK web в immersive — «Добавить»
 * (video_page_add_to_my_playlist) и «Ещё» (video_page_more_button) с тем же
 * набором VideoMoreMenuItems, что и в портретном VideoActionsRow (единое
 * состояние на уровне экрана — addedToMine/inBookmarks).
 */
@Composable
private fun ImmersiveVideoActionsColumn(
    // #CTRL-COLOR (2026-12-21): цвет иконок стрипа действий (значки управления).
    controlsColor: Color,
    video: Video,
    isLiked: Boolean,
    likeCount: Int,
    addedToMine: Boolean,
    inBookmarks: Boolean,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onAddToMine: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownload: () -> Unit,
    onReport: () -> Unit,
    onCopyLink: () -> Unit,
    onRemoveMine: () -> Unit,
) {
    // W30-2: локальный флаг раскрытия меню «Ещё» стрипа.
    var stripMoreOpen by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x66000000))
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        VideoStripAction(
            icon = if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
            label = if (likeCount > 0) likeCount.toString() else "",
            // #CTRL-COLOR (2026-12-21): обычное состояние — controlsColor;
            // красный лайк Color(0xFFE53935) НЕ трогаем.
            tint = if (isLiked) Color(0xFFE53935) else controlsColor,
            contentDescription = "Лайк",
            onClick = onToggleLike,
        )
        // Счётчик комментариев — из video.get; 0/отсутствие = иконка без числа.
        VideoStripAction(
            icon = Icons.Outlined.ChatBubbleOutline,
            label = if (video.commentsCount > 0) video.commentsCount.toCountString() else "",
            tint = controlsColor, // #CTRL-COLOR (2026-12-21): значок управления.
            contentDescription = "Комментарии",
            onClick = onOpenComments,
        )
        VideoStripAction(
            icon = Icons.Filled.Share,
            label = "",
            tint = controlsColor, // #CTRL-COLOR (2026-12-21): значок управления.
            contentDescription = "Поделиться",
            onClick = onShare,
        )
        // W30-2 #VIDEO-ADD-TO-MINE: «Добавить» — тот же стейт, что в портретном
        // row. После успеха CheckCircle/VK_GREEN и БЕЗ клика (снятие — через
        // «Ещё» → «Удалить у себя»); кликабельность честно отключается.
        VideoStripAction(
            icon = if (addedToMine) Icons.Filled.CheckCircle else Icons.Filled.AddCircle,
            label = "",
            // #CTRL-COLOR (2026-12-21): обычное состояние — controlsColor;
            // VK_GREEN (состояние «добавлено») НЕ трогаем.
            tint = if (addedToMine) VK_GREEN else controlsColor,
            contentDescription = if (addedToMine) "Добавлено" else "Добавить себе",
            onClick = if (addedToMine) null else onAddToMine,
        )
        // W30-2 #VIDEO-MORE-MENU: «Ещё» открывает тот же набор, что и в
        // портретном row (DropdownMenu — popup, якорится на Box стрипа).
        Box {
            VideoStripAction(
                icon = Icons.Outlined.MoreHoriz,
                label = "",
                tint = controlsColor, // #CTRL-COLOR (2026-12-21): значок управления.
                contentDescription = "Ещё",
                onClick = { stripMoreOpen = true },
            )
            DropdownMenu(
                expanded = stripMoreOpen,
                onDismissRequest = { stripMoreOpen = false },
            ) {
                VideoMoreMenuItems(
                    inBookmarks = inBookmarks,
                    onToggleBookmark = onToggleBookmark,
                    onDownload = onDownload,
                    onReport = onReport,
                    onCopyLink = onCopyLink,
                    onRemoveMine = onRemoveMine,
                    onDismiss = { stripMoreOpen = false },
                )
            }
        }
        VideoStripAction(
            icon = Icons.Outlined.Visibility,
            label = video.views.toCountString(),
            tint = controlsColor, // #CTRL-COLOR (2026-12-21): значок управления.
            contentDescription = "Просмотры",
            onClick = null,
        )
    }
}

/**
 * Fix #383 #COMMUNITY-VIDEO-PARITY: одна кнопка фуллскрин-стрипа — 44dp тач-таргет
 * + подпись-счётчик под иконкой. onClick == null → только счётчик (просмотры),
 * кликабельность не имитируем.
 */
@Composable
private fun VideoStripAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    contentDescription: String,
    onClick: (() -> Unit)?,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Явная проверка вместо elvis: кликабельность — отдельный modifier.
        val clickMod = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        } else {
            Modifier
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(clickMod),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(22.dp))
        }
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = VK_WHITE.copy(alpha = 0.85f),
                fontSize = 11.sp,
                modifier = Modifier.padding(bottom = 2.dp),
            )
        }
    }
}

/**
 * W30-2 #VIDEO-MORE-MENU: содержимое меню «Ещё» (data-testid
 * video_page_more_button) — общий набор для портретного VideoActionsRow и
 * immersive-стрипа. Все действия — реальный API без заглушек:
 *  - «В закладки / Убрать из закладки»: faveAdd/faveRemove type="video"
 *    (VKApiClient маппит в fave.addVideo/fave.removeVideo — #FAVE-WEB-TOKEN);
 *  - «Скачать»: DL-D (Wave 2) — шторка выбора качества VideoDownloadSheet
 *    (downloadFromMenu → openDownloadSheet); раньше было немедленное
 *    VideoDownloadManager.enqueueDownload(video) топ-качества;
 *  - «Пожаловаться»: confirm-диалог на уровне экрана → video.report (W30-API);
 *  - «Копировать ссылку»: ClipboardManager (паттерн VideoShareSheet);
 *  - «Удалить у себя»: videoDelete моей копии (removeMineCopy).
 * Каждый пункт закрывает меню перед действием (onDismiss), чтобы шторки/диалоги
 * не открывались из-под открытого popup.
 */
@Composable
private fun VideoMoreMenuItems(
    inBookmarks: Boolean,
    onToggleBookmark: () -> Unit,
    onDownload: () -> Unit,
    onReport: () -> Unit,
    onCopyLink: () -> Unit,
    onRemoveMine: () -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(if (inBookmarks) "Убрать из закладки" else "В закладки") },
        leadingIcon = {
            Icon(
                if (inBookmarks) Icons.Outlined.BookmarkBorder else Icons.Filled.Bookmark,
                contentDescription = null,
            )
        },
        onClick = {
            onDismiss()
            onToggleBookmark()
        },
    )
    DropdownMenuItem(
        text = { Text("Скачать") },
        leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
        onClick = {
            onDismiss()
            onDownload()
        },
    )
    DropdownMenuItem(
        text = { Text("Пожаловаться") },
        leadingIcon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        onClick = {
            onDismiss()
            onReport()
        },
    )
    DropdownMenuItem(
        text = { Text("Копировать ссылку") },
        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
        onClick = {
            onDismiss()
            onCopyLink()
        },
    )
    DropdownMenuItem(
        text = { Text("Удалить у себя") },
        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        onClick = {
            onDismiss()
            onRemoveMine()
        },
    )
}

/**
 * Fix #383 #COMMUNITY-VIDEO-PARITY: шторка комментариев видео.
 *
 * Реальный API, без заглушек:
 *  - video.getComments (extended=1) — список + авторы (юзеры из profiles[],
 *    сообщества из groups[]);
 *  - video.createComment — отправка нового комментария;
 *  - ошибка API → честный текст ошибки + кнопка «Повторить» (никаких крашей);
 *  - can_comment == 0 (автор отключил комментарии) → поле ввода скрыто с
 *    пояснением; список при этом всё равно показывается.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoCommentsSheet(
    video: Video,
    onDismiss: () -> Unit,
    onUserClick: (Long) -> Unit = {},
    // #NOTIF-UNIFORM-CARD (2026-11-05): целевой комментарий для автопрокрутки
    // при входе из клип/видео-уведомления. null = никакого скролла.
    scrollToCommentId: Long? = null,
) {
    val context = LocalContext.current
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // #NOTIF-UNIFORM-CARD (2026-11-05): состояние списка для скролла к целевому
    // комментарию (из клип/видео-уведомления).
    val listState = rememberLazyListState()

    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var authors by remember { mutableStateOf<Map<Long, UserProfile>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var newComment by remember { mutableStateOf("") }
    // #EMOJI-STICKER-ALL-COMMENTS: пикчер эмодзи+стикеров для комментариев видео.
    // Стикеры через video.createComment(sticker_id) — VK поддерживает.
    var showEmojiPanel by remember { mutableStateOf(false) }
    var emojiStickerTab by remember { mutableIntStateOf(0) }
    var stickerPacks by remember { mutableStateOf<List<re.pinok.data.model.StickerPack>>(emptyList()) }
    var stickerLoading by remember { mutableStateOf(false) }
    var selectedStickerPack by remember { mutableIntStateOf(0) }
    // P0.46-unify-comments: шаринг комментария (wall_reply{video.ownerId}_{cid})
    // и id текущего юзера (для isOwnComment в CommentItem).
    var sharingComment by remember { mutableStateOf<Comment?>(null) }
    val currentUserId = remember { app.tokenStorage.load()?.userId ?: 0L }

    // #VIDEO-REPLIES (2026-11-17): развёртывание веток ответов в комментариях видео.
    // Паритет с PostDetailScreen. thread preview приходит из video.getComments
    // (thread_items_count=10); если preview < totalCount — догружаем через
    // video.getComments(comment_id=...).
    var expandedReplies by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var threadReplies by remember { mutableStateOf<Map<Long, List<Comment>>>(emptyMap()) }
    var loadingThreadFor by remember { mutableStateOf<Long?>(null) }

    // #NOTIF-UNIFORM-CARD (2026-11-05): запомненный статус — уже ли проматывали
    // к целевому комментарию (чтобы не скроллить заново после createComment/refresh).
    var hasScrolledToTarget by remember { mutableStateOf(false) }

    // #COMMENT-LENIENT (2026-12-08): canComment == 0 больше НЕ блокирует ввод.
    // VK API возвращает can_comment=0 для части видео где комментарии работают.
    // Ввод всегда разрешён — если VK реально отключил комментарии, createComment
    // вернёт ошибку, покажем её честно. Раньше canComment==0 блокировал ввод →
    // пользователь не мог комментировать видео из постов.
    val commentsDisabled = false

    fun loadComments() {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                val r = app.apiClient.videoGetComments(video.ownerId, video.id, count = 50)
                comments = r.comments
                authors = r.profiles
                // #NOTIF-UNIFORM-CARD (2026-11-05): если пришли из уведомления с
                // commentId и комментарий в списке — проматываем к нему один раз.
                val target = scrollToCommentId
                if (target != null && !hasScrolledToTarget) {
                    val idx = comments.indexOfFirst { it.id == target }
                    if (idx >= 0) {
                        hasScrolledToTarget = true
                        listState.scrollToItem(index = idx)
                    }
                }
            } catch (e: CancellationException) {
                // #NOTIF-COMMENT-GO-TO (2026-11-06): отмена корутины при закрытии
                // шторки/плеера — НЕ ошибка. Compose бросает ForgottenCoroutineScopeException
                // (подтип CancellationException), когда rememberCoroutineScope уже покинул
                // композицию; глотать её нельзя — иначе ложный лог и фиктивный errorMsg.
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "videoGetComments error for ${video.ownerId}_${video.id}", e)
                errorMsg = "Не удалось загрузить комментарии: ${e.message}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(video.ownerId, video.id) { loadComments() }

    // #EMOJI-STICKER-ALL-COMMENTS: ленивая загрузка паков стикеров при первом
    // открытии панели. Купленные + каталог (как в ChatDetailScreen.loadStickers).
    LaunchedEffect(showEmojiPanel) {
        if (showEmojiPanel && stickerPacks.isEmpty() && !stickerLoading) {
            stickerLoading = true
            try {
                val purchased = app.apiClient.storeGetStickerPacks()
                val purchasedIds = purchased.map { it.id }.toHashSet()
                val catalog = app.apiClient.storeGetStickerCatalog()
                val unpurchased = catalog.filter { it.id !in purchasedIds }
                stickerPacks = purchased + unpurchased
                re.pinok.ui.components.StickerAnimationCache.populate(stickerPacks)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e(TAG, "loadStickers error", e)
            } finally {
                stickerLoading = false
            }
        }
    }

    // #EMOJI-STICKER-ALL-COMMENTS: отправка стикера как комментарий к видео.
    // video.createComment(sticker_id=...) — VK поддерживает. message="".
    fun sendStickerForVideoComment(stickerId: Int) {
        var foundPack: re.pinok.data.model.StickerPack? = null
        for (pack in stickerPacks) {
            if (pack.stickers?.any { it.stickerId == stickerId } == true) {
                foundPack = pack; break
            }
        }
        val isPurchased = foundPack?.purchased != false
        if (!isPurchased) {
            android.widget.Toast.makeText(
                context, "Платный стикер — купите пак в VK, чтобы отправить",
                android.widget.Toast.LENGTH_LONG,
            ).show()
            return
        }
        scope.launch {
            sending = true
            try {
                val cid = app.apiClient.videoCreateComment(
                    ownerId = video.ownerId,
                    videoId = video.id,
                    message = "",
                    stickerId = stickerId.toLong(),
                )
                if (cid > 0) {
                    newComment = ""
                    showEmojiPanel = false
                    loadComments() // перезагружаем список с сервера (стикер придёт как attachment)
                } else {
                    android.widget.Toast.makeText(
                        context, "Не удалось отправить стикер",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            } catch (e: Exception) {
                AppLog.e(TAG, "sendStickerForVideoComment error", e)
                android.widget.Toast.makeText(
                    context, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT,
                ).show()
            } finally {
                sending = false
            }
        }
    }

    // P0.46-unify-comments: ShareSheet для комментария видео.
    val sComment = sharingComment
    if (sComment != null) {
        ShareSheet(
            attachments = listOf("wall_reply${video.ownerId}_${sComment.id}"),
            onDismiss = { sharingComment = null },
            onSuccess = { sharingComment = null },
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Заголовок шторки (паттерн ClipCommentsSheet).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Комментарии · ${video.commentsCount.toCountString()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }
            HorizontalDivider()
            // Честные состояния: загрузка / ошибка / пусто / список.
            val err = errorMsg
            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                }
                err != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            TextButton(onClick = { loadComments() }) { Text("Повторить") }
                        }
                    }
                }
                comments.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Пока нет комментариев. Будьте первым!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        items(comments, key = { c -> c.id }) { comment ->
                            // P0.46-unify-comments: общий CommentItem из PostDetailScreen
                            // (раньше был локальный VideoCommentItem — только аватар+имя+
                            // текст, без лайка, ответов, вложений и long-press меню).
                            CommentItem(
                                comment = comment,
                                profiles = authors,
                                postOwnerId = video.ownerId,
                                currentUserId = currentUserId,
                                onShareComment = { sharingComment = it },
                                // FIX-B: проброс onUserClick → UserProfile.
                                onUserClick = onUserClick,
                                // #VIDEO-REPLIES: развёртывание ветки ответов.
                                isExpanded = comment.id in expandedReplies,
                                isLoadingReplies = loadingThreadFor == comment.id,
                                extraReplies = threadReplies[comment.id] ?: emptyList(),
                                // #VIDEO-REPLIES (2026-11-23): показывать кнопку «ответы»
                                // всегда — видео VK может не отдавать thread у части
                                // комментариев (тогда threadCount==0), но ответы есть.
                                alwaysShowThreadToggle = true,
                                onExpandThread = {
                                    if (comment.id in expandedReplies) {
                                        expandedReplies = expandedReplies - comment.id
                                    } else {
                                        expandedReplies = expandedReplies + comment.id
                                        val previewCount = comment.thread?.items?.size ?: 0
                                        val totalCount = comment.thread?.count ?: 0
                                        // #VIDEO-REPLIES (2026-11-23): догружаем ответы
                                        // не только когда preview < total, но и когда
                                        // thread отсутствует вовсе (previewCount==0) —
                                        // иначе с alwaysShowThreadToggle кнопка есть,
                                        // но данные не приходят.
                                        if (previewCount < totalCount || (threadReplies[comment.id].isNullOrEmpty() && previewCount == 0)) {
                                            loadingThreadFor = comment.id
                                            scope.launch {
                                                try {
                                                    val r = app.apiClient.videoGetComments(
                                                        ownerId = video.ownerId,
                                                        videoId = video.id,
                                                        count = 100,
                                                        commentId = comment.id,
                                                    )
                                                    authors = authors + r.profiles
                                                    threadReplies = threadReplies + (comment.id to r.comments)
                                                } catch (e: Exception) {
                                                    AppLog.e(TAG, "video thread replies error", e)
                                                } finally {
                                                    loadingThreadFor = null
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
            HorizontalDivider()
            // Поле ввода — если автор не отключил комментарии.
            if (commentsDisabled) {
                Text(
                    text = "Автор отключил комментарии к этому видео.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                )
            } else {
                // #EMOJI-STICKER-ALL-COMMENTS: панель эмодзи+стикеров над полем ввода.
                if (showEmojiPanel) {
                    re.pinok.ui.components.EmojiStickerPanel(
                        tab = emojiStickerTab,
                        onTabChange = { emojiStickerTab = it },
                        emojis = re.pinok.ui.components.EMOJI_LIST,
                        emojiOnClick = { emoji -> newComment += emoji },
                        stickerPacks = stickerPacks,
                        stickerLoading = stickerLoading,
                        selectedStickerPack = selectedStickerPack,
                        onSelectStickerPack = { selectedStickerPack = it },
                        onStickerClick = { sendStickerForVideoComment(it) },
                        onDismiss = { showEmojiPanel = false },
                    )
                }
                // P0.39-IME-UNIFY: ModalBottomSheet не наследует внешние insets,
                // поэтому windowInsetsPadding(ime.union(navbar)) — самоуправление.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newComment,
                        onValueChange = { newComment = it },
                        placeholder = { Text("Ваш комментарий…", fontSize = 14.sp) },
                        modifier = Modifier.weight(1f),
                        enabled = !sending,
                        maxLines = 3,
                    )
                    // #EMOJI-STICKER-ALL-COMMENTS: кнопка-переключатель пикера.
                    IconButton(onClick = { showEmojiPanel = !showEmojiPanel }) {
                        Icon(
                            Icons.Outlined.EmojiEmotions,
                            contentDescription = "Эмодзи и стикеры",
                            tint = if (showEmojiPanel) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val text = newComment.trim()
                            if (text.isBlank() || sending) return@IconButton
                            scope.launch {
                                sending = true
                                try {
                                    // Реальный video.createComment (ownerId может быть
                                    // отрицательным — видео сообщества).
                                    val cid = app.apiClient.videoCreateComment(
                                        ownerId = video.ownerId,
                                        videoId = video.id,
                                        message = text,
                                    )
                                    if (cid > 0) {
                                        newComment = ""
                                        loadComments() // перезагружаем список с сервера
                                        android.widget.Toast.makeText(
                                            context, "Комментарий добавлен", android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        android.widget.Toast.makeText(
                                            context, "Не удалось добавить комментарий", android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                } catch (e: Exception) {
                                    AppLog.e(TAG, "videoCreateComment error", e)
                                    android.widget.Toast.makeText(
                                        context, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                } finally {
                                    sending = false
                                }
                            }
                        },
                        enabled = newComment.isNotBlank() && !sending,
                    ) {
                        if (sending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = "Отпр.",
                                color = if (newComment.isNotBlank() && !sending) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

// P0.46-unify-comments: локальный VideoCommentItem удалён — используется общий
// re.pinok.ui.screens.feed.CommentItem из PostDetailScreen (с лайком,
// вложениями, long-press меню, веткой ответов и шарингом wall_reply).


/**
 * Fix #383 #COMMUNITY-VIDEO-PARITY: шторка «Поделиться» для видео.
 *
 * Реальные механизмы (переиспользованы существующие API-хелперы):
 *  - «В чат» — messages.send с attachment "video{ownerId}_{id}[_accessKey]"
 *    (sendVideoToChat);
 *  - «На свою стену» — wall.post с video-attachment (wallPostWithAttachments),
 *    тот же путь, что и для клипов;
 *  - «Ссылка» — реальный URL: player из video.get (страница видео VK), fallback
 *    на канонический vk.com/video{ownerId}_{id}; копируется в буфер обмена.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoShareSheet(
    video: Video,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var chats by remember { mutableStateOf<List<re.pinok.data.model.Chat>>(emptyList()) }
    var groups by remember { mutableStateOf<List<re.pinok.data.model.Group>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    // video-attachment для messages.send / wall.post — с access_key для
    // приватных видео (тот же формат, что и для клипов в SovaNavHost).
    val videoAttachment = buildString {
        append("video").append(video.ownerId).append("_").append(video.id)
        val ak = video.accessKey
        if (!ak.isNullOrBlank()) {
            append("_").append(ak)
        }
    }
    // Реальная ссылка на видео: player-URL из video.get — страница видео VK
    // (всегда есть у VK-видео); для прочих — канонический формат ссылки.
    val videoLink = if (!video.player.isNullOrBlank()) {
        video.player
    } else {
        "https://vk.com/video${video.ownerId}_${video.id}"
    }

    LaunchedEffect(video.ownerId, video.id) {
        loading = true
        try {
            chats = app.apiClient.messagesGetConversations(count = 20)
            // #SHARE-18B (паттерн ShareSheet.kt): сообщества, где могу публиковать.
            val managed = try {
                app.apiClient.groupsGet(count = 100, filter = "admin,editor,moder")
            } catch (e: Exception) {
                AppLog.e(TAG, "VideoShareSheet loadGroups(managed) error", e)
                emptyList()
            }
            val memberGroups = try {
                app.apiClient.groupsGet(userId = null, count = 100)
            } catch (e: Exception) {
                AppLog.e(TAG, "VideoShareSheet loadGroups(member) error", e)
                emptyList()
            }
            val merged = LinkedHashMap<Long, re.pinok.data.model.Group>()
            for (g in managed) merged[g.id] = g
            for (g in memberGroups) merged.putIfAbsent(g.id, g)
            groups = merged.values.filter { it.canPost == 1 }
        } catch (e: Exception) {
            AppLog.e(TAG, "messagesGetConversations error", e)
        } finally {
            loading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = "Поделиться видео",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            HorizontalDivider()
            // Быстрые действия.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VideoQuickShareButton(
                    icon = Icons.Filled.Share,
                    label = "На стену",
                    modifier = Modifier.weight(1f),
                ) {
                    scope.launch {
                        try {
                            // wall.post с video-attachment — как у клипов (#37.12 #322).
                            val postId = app.apiClient.wallPostWithAttachments(
                                attachments = videoAttachment,
                                message = "",
                            )
                            android.widget.Toast.makeText(
                                context,
                                if (postId > 0) "Опубликовано на стене" else "Не удалось опубликовать",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        } catch (e: Exception) {
                            AppLog.e(TAG, "wallPostWithAttachments error", e)
                            android.widget.Toast.makeText(
                                context, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                        onDismiss()
                    }
                }
                VideoQuickShareButton(
                    icon = Icons.Filled.ContentCopy,
                    label = "Ссылка",
                    modifier = Modifier.weight(1f),
                ) {
                    // Реальная ссылка на видео — в буфер обмена.
                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                    if (cm != null) {
                        re.pinok.util.copyTextToClipboard(context, videoLink.orEmpty(), "Ссылка скопирована")
                    } else {
                        android.widget.Toast.makeText(
                            context, "Не удалось скопировать ссылку", android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                    onDismiss()
                }
            }
            HorizontalDivider()
            Text(
                text = "Отправить в чат",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            } else if (chats.isEmpty()) {
                Text(
                    text = "Нет чатов",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    items(chats, key = { c -> c.peer.id }) { chat ->
                        // NULL-ЯВНО: chat.peer.title — String? из другого модуля, smart-cast
                        // по свойству чужого класса невозможен (ошибки :2946/:2954).
                        // Локальный val с явной проверкой даёт не-null String вниз по коду.
                        val peerTitle: String? = chat.peer.title
                        val title: String = if (peerTitle != null && peerTitle.isNotBlank()) {
                            peerTitle
                        } else {
                            "id${chat.peer.id}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable {
                                    scope.launch {
                                        try {
                                            // Реальная отправка video-attachment в диалог.
                                            val mid = app.apiClient.sendVideoToChat(chat.peer.id, video)
                                            if (mid > 0) {
                                                android.widget.Toast.makeText(
                                                    context, "Отправлено в «$title»", android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context, "Не удалось отправить", android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        } catch (e: Exception) {
                                            AppLog.e(TAG, "sendVideoToChat error", e)
                                            android.widget.Toast.makeText(
                                                context, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                val peerPhoto = chat.peer.photo
                                if (peerPhoto != null) {
                                    AsyncImage(
                                        model = peerPhoto,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Text(
                                        text = title.take(1).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            // #SHARE-COMMUNITY (2026-11-13): «Отправить в сообщество» — паттерн ShareSheet.kt.
            if (groups.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Отправить в сообщество",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    items(groups, key = { it.id }) { group ->
                        val gTitle = group.name
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable {
                                    scope.launch {
                                        try {
                                            val newPostId = app.apiClient.wallPostWithAttachments(
                                                message = "",
                                                attachments = videoAttachment,
                                                ownerId = -group.id,
                                            )
                                            android.widget.Toast.makeText(
                                                context,
                                                if (newPostId > 0) "Опубликовано в сообщество «$gTitle»" else "Не удалось опубликовать",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        } catch (e: Exception) {
                                            AppLog.e(TAG, "wallPostWithAttachments(group) error", e)
                                            android.widget.Toast.makeText(
                                                context, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                val photoUrl = group.photo200
                                if (photoUrl != null) {
                                    AsyncImage(
                                        model = photoUrl,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                    )
                                } else {
                                    Text(
                                        text = gTitle.take(1).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = gTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Сообщество",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Fix #383 #COMMUNITY-VIDEO-PARITY: кнопка быстрого действия шторки «Поделиться». */
@Composable
private fun VideoQuickShareButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ── DL-D (Wave 2) #VIDEO-DOWNLOAD-SHEET ─────────────────────────────────────
// Шторка выбора качества скачивания — порт списка кандидатов из
// VK-Video-Downloader-4.js (меню качеств с размерами файлов). Вместо
// немедленной закачки top-качества юзер выбирает вариант; тап →
// VideoDownloadManager.enqueueDownload(video, fileKey) — контракт DL-B.

/** Вид кандидата в шторке скачивания. */
private data class VideoDownloadOption(
    val fileKey: String, // ключ из Video.files: «mp4_1080», «hls_ondemand», …
    val kind: Kind,
    val label: String,   // «1080p» / «HLS (поток)»
    val url: String,
    // Первый (высший) mp4 — визуальная метка «рекоменд.» (умолчание совпадает со
    // старым enqueueDownload(video), который брал высшее доступное mp4_).
    val recommended: Boolean = false,
) {
    enum class Kind { MP4, HLS }
}

// HLS-ключи в приоритете; в шторку попадает только ПЕРВЫЙ найденный (один пункт).
private val HLS_FILE_KEYS = listOf("hls_ondemand", "hls_fmp4", "hls")

// Порядок mp4-качеств по убыванию (VK отдаёт mp4_144…mp4_2160).
private val MP4_HEIGHT_ORDER = listOf("2160", "1440", "1080", "720", "480", "360", "240", "144")

/**
 * Список скачиваемых кандидатов из [Video.files]: mp4_* по убыванию качества +
 * один пункт для первого найденного HLS-ключа. dash* и прочее — пропущены:
 * DASH-сборка в VideoDownloadManager НЕ реализована (вернул бы FAIL) — честно
 * не показываем dash как скачиваемый. Пустой/null files → пустой список.
 */
private fun buildVideoDownloadOptions(files: Map<String, String>?): List<VideoDownloadOption> {
    if (files.isNullOrEmpty()) return emptyList()
    val options = ArrayList<VideoDownloadOption>()
    var firstMp4 = true
    for (h in MP4_HEIGHT_ORDER) {
        val key = "mp4_$h"
        val url = files[key]
        if (!url.isNullOrBlank()) {
            options += VideoDownloadOption(
                fileKey = key,
                kind = VideoDownloadOption.Kind.MP4,
                label = "${h}p",
                url = url,
                recommended = firstMp4,
            )
            firstMp4 = false
        }
    }
    val hlsKey = HLS_FILE_KEYS.firstOrNull { !files[it].isNullOrBlank() }
    if (hlsKey != null) {
        val hlsUrl = files[hlsKey]
        if (hlsUrl != null) {
            options += VideoDownloadOption(
                fileKey = hlsKey,
                kind = VideoDownloadOption.Kind.HLS,
                label = if (hlsKey == "hls_fmp4") "HLS fMP4 (поток)" else "HLS (поток)",
                url = hlsUrl,
            )
        }
    }
    return options
}

/**
 * Форматирование размера: «466,3 МБ» / «1,23 ГБ» (ГБ — 2 знака, МБ — 1 знак,
 * разделитель-запятая); < 1 МБ — целые КБ; null при ошибке/0 → в шторке «—».
 */
private fun fmtBytes(bytes: Long): String? {
    if (bytes <= 0L) return null
    val mb = bytes / (1024.0 * 1024.0)
    // Locale.US → десятичная точка; заменяем на запятую — формат не зависит
    // от локали устройства.
    fun us(pattern: String, value: Double): String =
        String.format(java.util.Locale.US, pattern, value).replace('.', ',')
    return when {
        mb >= 1024.0 -> us("%.2f", mb / 1024.0) + " ГБ"
        mb >= 1.0 -> us("%.1f", mb) + " МБ"
        else -> us("%.0f", bytes / 1024.0) + " КБ"
    }
}

/**
 * DL-D (Wave 2) #VIDEO-DOWNLOAD-SHEET: шторка «Скачать видео» — список качеств
 * с размерами (порт VK-Video-Downloader-4.js). Паттерн шторки — VideoShareSheet /
 * VideoCommentsSheet (ModalBottomSheet, surface, заголовок + HorizontalDivider).
 *
 * Размеры mp4 — HlsDownloadSupport.probeSize (GET Range: bytes=0-0 →
 * Content-Range/Content-Length), запуск ТОЛЬКО из LaunchedEffect (не в
 * composition), последовательно — каждый запрос «копеечный» (Range 1 байт).
 * Для hls размер неизвестен до сборки — статичный subtitle «сборка в один файл».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDownloadSheet(
    video: Video,
    onDismiss: () -> Unit,
    title: String = "Скачать видео",
    onPick: (fileKey: String) -> Unit,
) {
    val context = LocalContext.current
    val app = SovaApp.get()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val options = remember(video.files) { buildVideoDownloadOptions(video.files) }

    // Async-размеры mp4-опций: fileKey → bytes. Ошибка/0 → ключ не появляется («—»).
    var sizeByKey by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(video.files) {
        val client = app.httpClient
        for (opt in options) {
            if (opt.kind != VideoDownloadOption.Kind.MP4) continue // hls: до сборки неизвестен
            val size = HlsDownloadSupport.probeSize(opt.url, client)
            if (size > 0L) sizeByKey = sizeByKey + (opt.fileKey to size)
        }
    }

    // Защитный путь: после фильтра пусто (например, только dash*) → честный
    // тост, шторку не оставляем пустой.
    LaunchedEffect(options) {
        if (options.isEmpty()) {
            android.widget.Toast.makeText(
                context,
                "Нет доступных форматов для скачивания",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(bottom = 12.dp)) {
            // Заголовок — паттерн VideoShareSheet.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("Закрыть") }
            }
            HorizontalDivider()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(options, key = { it.fileKey }) { opt ->
                    val subtitle = when (opt.kind) {
                        VideoDownloadOption.Kind.HLS -> "сборка в один файл"
                        VideoDownloadOption.Kind.MP4 -> {
                            val size = sizeByKey[opt.fileKey]
                            // DL-EXPLICIT: двойной явный if вместо каскада `?:`.
                            if (size != null && size > 0L) {
                                val formatted = fmtBytes(size)
                                if (formatted != null) formatted else "—"
                            } else {
                                "—"
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // DL-QP: качество выбирает юзер в шторке; сам
                                // запуск закачки делегирован в onPick (catalog
                                // video → VideoDownloadManager, story/clip → свои
                                // менеджеры с перегрузкой fileKey).
                                onPick(opt.fileKey)
                                android.widget.Toast.makeText(
                                    context,
                                    "Загрузка начата",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                onDismiss()
                            }
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            tint = if (opt.recommended) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (opt.recommended) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        RoundedCornerShape(6.dp),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "рекоменд.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// #STALL-JUMP (2026-12-22): константы анти-зависания портированы из xgplayer.
// STALL_WAIT_MS — waitingTime: 15s (packages/xgplayer/src/plugins/waitingTimeoutJump/index.js:11).
// STALL_JUMP_BASE_MS — jumpSize: 2s (там же, строка 12); эскалация jumpSize * (jumpCnt + 1) даёт 2/4/6/8с.
// STALL_MAX_ATTEMPTS — jumpCntMax: 4 (там же, строка 13).
// STALL_GAP_MAX_MS — порог малого буфера, gapDetectionThreshold: 0.3s (packages/xgplayer/src/plugins/gapJump/index.js:12).
// STALL_GAP_SEEK_EXTRA_MS — прыжок за край буфера, как buffered.start(idx) + 0.1 (gapJump/index.js:59).
private const val STALL_WAIT_MS = 15_000L
private const val STALL_JUMP_BASE_MS = 2_000L
private const val STALL_MAX_ATTEMPTS = 4
private const val STALL_GAP_MAX_MS = 300L
private const val STALL_GAP_SEEK_EXTRA_MS = 100L
// STALL_GAP_TAIL_GUARD_MS — гардь «впереди есть контент»: bufferedPosition <
// duration - 0.5с (условие gapJump задачи #STALL-JUMP, 2026-12-22).
private const val STALL_GAP_TAIL_GUARD_MS = 500L
// STALL_USER_SEEK_GUARD_MS — окно гарди скраба: в течение 1с после
// пользовательского seek автопрыжки #STALL-JUMP подавлены.
private const val STALL_USER_SEEK_GUARD_MS = 1000L

private const val TAG = "VideoPlayerScreen"
