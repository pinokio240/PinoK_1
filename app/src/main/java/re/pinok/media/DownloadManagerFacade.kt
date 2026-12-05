/*
 * #DL-DISPATCHER (2026-12-04)
 *
 * ЕДИНЫЙ ФАСАД над четырьмя менеджерами загрузок:
 *   - VideoDownloadManager       (видео)
 *   - TrackDownloadManager       (музыка)
 *   - StoryVideoDownloadManager  (сторис)
 *   - ClipVideoDownloadManager   (клипы)
 *
 * Склеивает их StateFlow в один `entries: StateFlow<List<DownloadEntry>>`,
 * нормализует в единую модель для UI и даёт единый API:
 *   pause / resume / remove / retry.
 *
 * АРХИТЕКТУРНЫЕ РЕШЕНИЯ:
 *   1) DownloadStatus НЕ расширялся — PAUSED реализован через локальный
 *      `pausedIds` в фасаде (маппинг при нормализации), чтобы не сломать
 *      exhaustive `when` по enum в остальном коде (#DL-DISPATCHER-PAUSED-NOENUM).
 *   2) Реализации четырёх менеджеров НЕ менялись. Добавлены ТОЛЬКО минимальные
 *      публичные хелперы `cancelActive(...)` (видео/сторис/клип) для отмены
 *      активного job'а БЕЗ удаления tmp/файлов — сама загрузочная логика не тронута.
 *   3) Настоящая пауза = отмена активного job. Менеджеры rethrow-ят
 *      CancellationException и НЕ ставят FAILED (состояние остаётся
 *      QUEUED/DOWNLOADING с progress>0) — фасад маппит такие записи в PAUSED.
 *   4) Resume/retry для видео/музыки/клипов пере-резолвят payload через
 *      SovaApp.get().apiClient (как это делает SettingsScreen для треков) и
 *      зовут enqueueDownload — менеджер докачает через Range/.hls.tmp sidecar.
 *
 * NOTA: totalBytes/downloadedBytes не доступны наружу (DownloadState хранит
 * только progress:Int), поэтому в DownloadEntry они по умолчанию 0 — UI должен
 * опираться на progress (0..100).
 */
package re.pinok.media

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import re.pinok.SovaApp
import re.pinok.data.model.DownloadState
import re.pinok.data.model.DownloadStatus

/**
 * Тип загрузки — источник записи (производная от того, чей StateFlow).
 */
enum class DownloadKind { VIDEO, MUSIC, STORY, CLIP }

/**
 * Фасадный статус для UI. Отличается от [DownloadStatus] наличием PAUSED —
 * маппится в фасаде без изменения enum.
 */
enum class DownloadEntryStatus { QUEUED, DOWNLOADING, PAUSED, FAILED, COMPLETED, REMOVING }

/**
 * Единая модель загрузки для UI (LazyColumn).
 *
 * @param id стабильный ключ, напр. "video:111:-5", "music:12345", "story:111:7", "clip:2:99".
 */
data class DownloadEntry(
    val id: String,
    val kind: DownloadKind,
    val title: String,
    val status: DownloadEntryStatus,
    val progress: Int,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
)

/**
 * #DL-DISPATCHER: единый фасад над 4 менеджерами загрузок.
 *
 * object-синглтон (как и сами менеджеры). Публичные методы:
 *   - [entries]        StateFlow<List<DownloadEntry>> для UI
 *   - [pause]          настоящая пауза (отмена активного job, файлы НЕ удаляются)
 *   - [resume]         продолжить с места обрыва (Range/.hls.tmp sidecar / setPaused(false))
 *   - [remove]         удалить (cancel + удаление файлов)
 *   - [retry]          повторить (re-enqueue через API-резолв)
 */
object DownloadManagerFacade {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** id записей, которые пользователь «поставил на паузу» через [pause]. */
    private val _pausedIds = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Объединённый список загрузок всех четырёх менеджеров.
     *
     * Сортировка: DOWNLOADING → PAUSED → QUEUED → FAILED → COMPLETED (комплиты внизу).
     * Отдаёт ВСЕ записи; финальный фильтр по статусу делает UI.
     */
    val entries: StateFlow<List<DownloadEntry>> =
        combine(
            VideoDownloadManager.downloads,
            TrackDownloadManager.downloads,
            StoryVideoDownloadManager.downloads,
            ClipVideoDownloadManager.downloads,
            _pausedIds,
        ) { videoMap, musicMap, storyMap, clipMap, paused ->
            buildList {
                videoMap.forEach { (key, st) -> add(normalizeVideo(key, st, paused)) }
                musicMap.forEach { (trackId, st) -> add(normalizeMusic(trackId, st)) }
                storyMap.forEach { (key, st) -> add(normalizeStory(key, st, paused)) }
                clipMap.forEach { (key, st) -> add(normalizeClip(key, st, paused)) }
            }.sortedWith(compareBy<DownloadEntry>(
                // порядке: DOWNLOADING(0) → PAUSED(1) → QUEUED(2) → FAILED(3) → COMPLETED(4)
                { runStatusRank(it.status) },
            ))
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    // ── ПУБЛИЧНЫЕ ОПЕРАЦИИ ───────────────────────────────────────────────

    /** Настоящая пауза. Для видео/сторис/клипов — отменяет активный job (tmp живёт).
     *  Для музыки — мягкая пауза очереди ([TrackDownloadManager.setPaused]). */
    fun pause(entry: DownloadEntry) {
        when (entry.kind) {
            DownloadKind.MUSIC -> TrackDownloadManager.setPaused(true)

            DownloadKind.VIDEO -> {
                val (o, v) = parseVideoOwnerId(entry.id) ?: return
                VideoDownloadManager.cancelActive(o, v)
            }
            DownloadKind.STORY -> {
                val (o, s) = parseStoryOwnerId(entry.id) ?: return
                StoryVideoDownloadManager.cancelActive(o, s)
            }
            DownloadKind.CLIP -> {
                val (o, c) = parseClipOwnerId(entry.id) ?: return
                ClipVideoDownloadManager.cancelActive(o, c)
            }
        }
        _pausedIds.value = _pausedIds.value + entry.id
    }

    /** Продолжить с места обрыва (пере-резолв payload + re-enqueue; музыке — setPaused(false)). */
    fun resume(entry: DownloadEntry) {
        _pausedIds.value = _pausedIds.value - entry.id
        scope.launch {
            reEnqueue(entry)
        }
    }

    /** Удалить (cancel + удаление файлов). Возврат к исходному состоянию после pause. */
    fun remove(entry: DownloadEntry) {
        _pausedIds.value = _pausedIds.value - entry.id
        when (entry.kind) {
            DownloadKind.MUSIC -> {
                val trackId = parseMusicTrackId(entry.id) ?: return
                TrackDownloadManager.removeDownload(trackId)
            }
            DownloadKind.VIDEO -> {
                val (o, v) = parseVideoOwnerId(entry.id) ?: return
                VideoDownloadManager.removeDownload(o, v)
            }
            DownloadKind.STORY -> {
                val (o, s) = parseStoryOwnerId(entry.id) ?: return
                StoryVideoDownloadManager.removeDownload(o, s)
            }
            DownloadKind.CLIP -> {
                val (o, c) = parseClipOwnerId(entry.id) ?: return
                ClipVideoDownloadManager.removeDownload(o, c)
            }
        }
    }

    /** Повторить (re-enqueue через API-резолв). */
    fun retry(entry: DownloadEntry) {
        _pausedIds.value = _pausedIds.value - entry.id
        scope.launch {
            reEnqueue(entry)
        }
    }

    // ── НОРМАЛИЗАЦИЯ ───────────────────────────────────────────────────

    private fun normalizeVideo(key: String, st: DownloadState, paused: Set<String>): DownloadEntry {
        val (ownerId, videoId) = keyKeyParse(key) ?: return DownloadEntry(
            id = "video:$key", kind = DownloadKind.VIDEO, title = st.title,
            status = mapStatus(st.status, paused, "video:$key"),
            progress = st.progress,
        )
        return DownloadEntry(
            id = "video:$ownerId:$videoId",
            kind = DownloadKind.VIDEO,
            title = st.title,
            status = mapStatus(st.status, paused, "video:$ownerId:$videoId"),
            progress = st.progress,
        )
    }

    private fun normalizeMusic(trackId: Long, st: DownloadState): DownloadEntry {
        val title = buildString {
            if (st.artist.isNotBlank()) append(st.artist).append(" — ")
            append(st.title.ifBlank { "#$trackId" })
        }
        // Мягкая пауза очереди: если очередь приостановлена — стоящие в очереди
        // треки показываем как PAUSED (активно качающийся как DOWNLOADING).
        val qPaused = TrackDownloadManager.isPaused() && st.status == DownloadStatus.QUEUED
        val status = when {
            st.isCompleted -> DownloadEntryStatus.COMPLETED
            st.status == DownloadStatus.FAILED -> DownloadEntryStatus.FAILED
            st.status == DownloadStatus.REMOVING -> DownloadEntryStatus.REMOVING
            qPaused -> DownloadEntryStatus.PAUSED
            st.status == DownloadStatus.QUEUED -> DownloadEntryStatus.QUEUED
            st.status == DownloadStatus.DOWNLOADING -> DownloadEntryStatus.DOWNLOADING
            else -> DownloadEntryStatus.FAILED
        }
        return DownloadEntry(
            id = "music:$trackId",
            kind = DownloadKind.MUSIC,
            title = title,
            status = status,
            progress = st.progress,
        )
    }

    private fun normalizeStory(key: String, st: DownloadState, paused: Set<String>): DownloadEntry {
        val known = key.startsWith("s_") && key.length > 2
        val title = st.title.ifBlank { "История" }
        return if (known) {
            // "s_{ownerId}_{storyId}"
            val parts = key.split("_", limit = 3)
            val id = if (parts.size == 3) "story:${parts[1]}:${parts[2]}" else "story:$key"
            DownloadEntry(
                id = id, kind = DownloadKind.STORY, title = title,
                status = mapStatus(st.status, paused, id),
                progress = st.progress,
            )
        } else {
            DownloadEntry(
                id = "story:$key", kind = DownloadKind.STORY, title = title,
                status = mapStatus(st.status, paused, "story:$key"),
                progress = st.progress,
            )
        }
    }

    private fun normalizeClip(key: String, st: DownloadState, paused: Set<String>): DownloadEntry {
        val known = key.startsWith("c_") && key.length > 2
        val title = st.title.ifBlank { "Клип" }
        return if (known) {
            val parts = key.split("_", limit = 3)
            val id = if (parts.size == 3) "clip:${parts[1]}:${parts[2]}" else "clip:$key"
            DownloadEntry(
                id = id, kind = DownloadKind.CLIP, title = title,
                status = mapStatus(st.status, paused, id),
                progress = st.progress,
            )
        } else {
            DownloadEntry(
                id = "clip:$key", kind = DownloadKind.CLIP, title = title,
                status = mapStatus(st.status, paused, "clip:$key"),
                progress = st.progress,
            )
        }
    }

    /**
     * Маппит [DownloadStatus] менеджера в фасадный [DownloadEntryStatus].
     *
     * #DL-DISPATCHER-PAUSED-NOENUM: PAUSED не добавляем в enum DownloadStatus.
     * Настоящая пауза = отмена job → менеджер оставляет QUEUED/DOWNLOADING
     * (CancellationException rethrow-ится, FAILED НЕ ставится), tmp/прогресс живут.
     * Если id в [paused] — такой «незавершённый, но неактивный» кейс показываем как PAUSED.
     */
    private fun mapStatus(
        raw: DownloadStatus,
        paused: Set<String>,
        id: String,
    ): DownloadEntryStatus {
        if (id in paused) {
            // Пользователь явно поставил паузу; показываем PAUSED пока raw не COMPLETED/FAILED.
            if (raw != DownloadStatus.COMPLETED) return DownloadEntryStatus.PAUSED
        }
        return when (raw) {
            DownloadStatus.COMPLETED -> DownloadEntryStatus.COMPLETED
            DownloadStatus.FAILED -> DownloadEntryStatus.FAILED
            DownloadStatus.QUEUED -> DownloadEntryStatus.QUEUED
            DownloadStatus.DOWNLOADING -> DownloadEntryStatus.DOWNLOADING
            DownloadStatus.REMOVING -> DownloadEntryStatus.REMOVING
        }
    }

    private fun runStatusRank(s: DownloadEntryStatus): Int = when (s) {
        DownloadEntryStatus.DOWNLOADING -> 0
        DownloadEntryStatus.PAUSED -> 1
        DownloadEntryStatus.QUEUED -> 2
        DownloadEntryStatus.FAILED -> 3
        DownloadEntryStatus.REMOVING -> 4
        DownloadEntryStatus.COMPLETED -> 5
    }

    // ── ПОДГОТОВКА PAYLOAD ДЛЯ RE-ENQUEUE ─────────────────────────────

    /**
     * Re-enqueue записи. Для видео/клипов/музыки резолвим свежий payload через
     * API (URL'ы короткоживущие) — менеджер докачает с места обрыва (Range/.hls.tmp).
     * Для сторис резолвим через stories.get (нет single-by-id геттера).
     */
    private suspend fun reEnqueue(entry: DownloadEntry) {
        when (entry.kind) {
            DownloadKind.MUSIC -> {
                val trackId = parseMusicTrackId(entry.id) ?: return
                val st = TrackDownloadManager.getDownloadState(trackId) ?: return
                val app = SovaApp.getOrNull() ?: return
                val minimal = re.pinok.data.model.Track(
                    id = trackId,
                    ownerId = st.ownerId,
                    artist = st.artist,
                    title = st.title,
                    duration = 0,
                    accessKey = null,
                )
                TrackDownloadManager.setPaused(false)
                val resolved = app.apiClient.audioGetById(minimal)
                if (resolved != null && resolved.url != null) {
                    TrackDownloadManager.enqueueDownload(resolved)
                }
            }

            DownloadKind.VIDEO -> {
                val (o, v) = parseVideoOwnerId(entry.id) ?: return
                val app = SovaApp.getOrNull() ?: return
                val video = app.apiClient.videoGetById(o, v)
                if (video != null) {
                    VideoDownloadManager.enqueueDownload(video)
                }
            }

            DownloadKind.CLIP -> {
                val (o, c) = parseClipOwnerId(entry.id) ?: return
                val app = SovaApp.getOrNull() ?: return
                val video = app.apiClient.videoGetClipById(o, c)
                if (video != null) {
                    // Параметр по умолчанию (authorName) — просто re-enqueue по best-key.
                    ClipVideoDownloadManager.enqueueDownload(video)
                }
            }

            DownloadKind.STORY -> {
                val (o, s) = parseStoryOwnerId(entry.id) ?: return
                val app = SovaApp.getOrNull() ?: return
                val groups = app.apiClient.storiesGet(200)
                val story = groups.asSequence()
                    .flatMap { g -> g.stories.asSequence() }
                    .firstOrNull { it.ownerId == o && it.id == s }
                if (story != null) {
                    StoryVideoDownloadManager.enqueueDownload(story, ownerName = story.ownerId.toString())
                }
            }
        }
    }

    // ── РАЗБОР id ──────────────────────────────────────────────────────

    private fun parseMusicTrackId(id: String): Long? = id.removePrefix("music:").toLongOrNull()

    /** "video:{ownerId}:{videoId}" — минусы ownerId поддерживаются. */
    private fun parseVideoOwnerId(id: String): Pair<Long, Long>? {
        val rest = id.removePrefix("video:")
        val idx = rest.lastIndexOf(':')
        if (idx <= 0) return null
        val owner = rest.substring(0, idx).toLongOrNull() ?: return null
        val video = rest.substring(idx + 1).toLongOrNull() ?: return null
        return owner to video
    }

    private fun parseClipOwnerId(id: String): Pair<Long, Long>? = parseVideoOwnerId(id.replaceFirst("clip:", "video:"))

    /** "story:{ownerId}:{storyId}" — storyId это Int. */
    private fun parseStoryOwnerId(id: String): Pair<Long, Int>? {
        val rest = id.removePrefix("story:")
        val idx = rest.lastIndexOf(':')
        if (idx <= 0) return null
        val owner = rest.substring(0, idx).toLongOrNull() ?: return null
        val s = rest.substring(idx + 1).toIntOrNull() ?: return null
        return owner to s
    }

    /** Универсальный парсер "ownerId_videoId" → owner to id (для видео-ключей менеджеров). */
    private fun keyKeyParse(key: String): Pair<Long, Long>? {
        val idx = key.indexOf('_')
        if (idx <= 0) return null
        val owner = key.substring(0, idx).toLongOrNull() ?: return null
        val id = key.substring(idx + 1).toLongOrNull() ?: return null
        return owner to id
    }
}
