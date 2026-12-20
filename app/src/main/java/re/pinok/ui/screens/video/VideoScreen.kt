// File: ui/screens/video/VideoScreen.kt
package re.pinok.ui.screens.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import re.pinok.ui.components.VideoThumbnail
// W30-1 #VIDEO-ADD-SELF: иконки тумблера «Добавить себе» (оба — core-набор,
// как Download/PlayArrow этого файла).
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import re.pinok.SovaApp
import re.pinok.data.model.DownloadState
import re.pinok.data.model.DownloadStatus
import re.pinok.data.model.Video
import re.pinok.media.VideoDownloadManager
// #CLIP-DL (2026-12-20): клип из каталога — в ClipVideoDownloadManager (вкладка «Клипы»).
import re.pinok.media.ClipVideoDownloadManager
import re.pinok.ui.components.ScrollToTopFab
import re.pinok.ui.navigation.ScreenTopBar
import re.pinok.util.AppLog
import re.pinok.util.toCountString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import android.widget.Toast
import re.pinok.data.model.VideoAlbum
import re.pinok.ui.components.CreateVideoAlbumCard
import re.pinok.ui.components.CreateVideoAlbumDialog
import re.pinok.ui.components.RenameVideoAlbumDialog
import re.pinok.ui.components.DeleteVideoAlbumConfirmDialog
import re.pinok.ui.components.AddVideoToAlbumDialog
import re.pinok.ui.components.AddVideoToAlbumSearchDialog
import re.pinok.ui.components.DeleteVideoConfirmDialog
import re.pinok.ui.components.AlbumContextMenuDropdown
import re.pinok.ui.components.VideoContextMenuDropdown
// 3-C #VIDEO-CARD-QUALITY-SHEET: шторка выбора качества (общая с VideoPlayerScreen).
import re.pinok.ui.screens.videoplayer.VideoDownloadSheet

/**
 * Экран списка видео — нативный интерфейс VK Video mobile.
 *
 * Тёмная тема, single-column список (как в ВК мобильном приложении):
 *  — Шапка с логотипом + вкладками (Видео / Каталоги)
 *  — Поле поиска
 *  — Лента видео-карточек: 16:9 превью + длительность + бейдж "Офлайн"
 *    + заголовок + просмотры/дата + кнопки скачать/меню
 *
 * @param onVideoClick Callback при тапе на карточку — открывает VideoPlayerScreen
 *  (одиночное видео: поиск / discovery / «Мои видео» вне альбома).
 * @param onPlayFromAlbum #VIDEO-SERIES: callback при тапе на видео ВНУТРИ открытого
 *  альбома — передаёт весь список эпизодов + индекс тапнутого, чтобы плеер
 *  построил плейлист (setMediaItems + next/prev UI). null/empty playlist у
 *  вызывающего = одиночное видео (onVideoClick).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, kotlinx.coroutines.FlowPreview::class) // #VIDEO-SEARCH: debounce — FlowPreview API; #OPTIN-FIX: @OptIn не повторяем — параметры объединены в одну аннотацию; VIDEO-SCREEN-CRUD: combinedClickable — ExperimentalFoundationApi
@Composable
fun VideoScreen(
    onVideoClick: (Video) -> Unit = {},
    // #VIDEO-SERIES: отдельный callback для открытия видео ИЗ альбома — несёт
    // контекст серии (весь список эпизодов + стартовый индекс). Параллельный
    // onVideoClick НЕ трогаем (его зовут из поиска/discovery/«Мои видео» — там
    // одиночные видео, без серии). Стандартный паттерн: альбом browsed = серия.
    onPlayFromAlbum: (videos: List<Video>, startIndex: Int) -> Unit = { _, _ -> },
) {
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()
    // W30-1 #VIDEO-ADD-SELF: контекст для Toast результата добавления/удаления.
    val ctx = LocalContext.current
    var videos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var apiErrorMessage by remember { mutableStateOf<String?>(null) }
    // Fix #81: пагинация видео + pull-to-refresh.
    val pageSize = 30
    var isRefreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Fix #389 #SCROLL-TOP-PARITY: отдельные состояния для списков — у каждого
    // lazy-списка своё состояние скролла, FAB «наверх» читает/крутит ТЕМ ЖЕ
    // экземпляром, что в LazyColumn.state. (MERGE-ALBUMS-MY-VIDEOS: albumsListState
    // убран — альбомы теперь в LazyRow вкладки «Видео» без отдельного состояния.)
    val albumVideosListState = rememberLazyListState()
    val sectionsListState = rememberLazyListState()
    val discoverListState = rememberLazyListState()

    // Fix #258: состояние поиска — переносим в глобальный TopAppBar.
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    // #VIDEO-SEARCH: результаты поиска (отдельный список, не клиентский фильтр).
    var searchResults by remember { mutableStateOf<List<Video>>(emptyList()) }
    // VIDEO-SEARCH-PAGINATION: пагинация результатов поиска.
    var searchOffset by remember { mutableStateOf(0) }
    var searchLoadingMore by remember { mutableStateOf(false) }
    var searchEndReached by remember { mutableStateOf(false) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    // W30-1 #VIDEO-ADD-SELF: локальное состояние «добавлено у себя» для результатов
    // поиска — ключ "${ownerId}_${id}" (конвенция дедуп-ключей этого экрана).
    // remember-сессия: персист в SovaPrefs осознанно НЕ делаем (вне скоупа §2.1
    // плана волны 30).
    val searchAddedKeys = remember { mutableStateMapOf<String, Boolean>() }

    // #VIDEO-PORT: вкладки «Видео»(0) / «Каталоги»(1). Альбомы объединены с
    // «Видео» (LazyRow над «Мои видео») — MERGE-ALBUMS-MY-VIDEOS (как в ProfileScreen).
    var selectedTab by remember { mutableStateOf(0) }
    var albums by remember { mutableStateOf<List<re.pinok.data.model.VideoAlbum>>(emptyList()) }
    var albumsLoading by remember { mutableStateOf(false) }
    var catalogSections by remember { mutableStateOf<List<re.pinok.data.model.VideoCatalogSection>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var selectedSection by remember { mutableStateOf<re.pinok.data.model.VideoCatalogSection?>(null) }
    var discoverVideos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var discoverLoading by remember { mutableStateOf(false) }
    // Выбранный альбом (null = список альбомов).
    var selectedAlbum by remember { mutableStateOf<re.pinok.data.model.VideoAlbum?>(null) }
    var albumVideos by remember { mutableStateOf<List<Video>>(emptyList()) }
    var albumVideosLoading by remember { mutableStateOf(false) }

    // VIDEO-SCREEN-CRUD: state для long-press меню + диалогов управления альбомами/видео.
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var albumToRename by remember { mutableStateOf<VideoAlbum?>(null) }
    var albumToDelete by remember { mutableStateOf<VideoAlbum?>(null) }
    // B-INT-VIDEO: альбом-цель для диалога поиска видео (album-centric flow).
    var showAddVideoSearchFor by remember { mutableStateOf<VideoAlbum?>(null) }
    var videoToAddToAlbum by remember { mutableStateOf<Video?>(null) }
    var videoToDelete by remember { mutableStateOf<Video?>(null) }
    var albumMenuTarget by remember { mutableStateOf<VideoAlbum?>(null) }
    var videoMenuTarget by remember { mutableStateOf<Video?>(null) }
    var albumsRefreshTick by remember { mutableStateOf(0) }
    var albumVideosRefreshTick by remember { mutableStateOf(0) }
    // VIDEO-SCREEN-CRUD: текущий юзер — для гейта showDeleteVideo (только свои видео).
    val myUserId = remember { app.exchangeAuthRepository.userId() }

    // #VIDEO-PORT: загрузка альбомов при переключении на вкладку «Видео» (tab 0).
    LaunchedEffect(selectedTab, albumsRefreshTick) {
        if (selectedTab == 0 && albums.isEmpty() && !albumsLoading) {
            albumsLoading = true
            try {
                val (_, list) = app.apiClient.videoGetAlbums(count = 50)
                albums = list
                AppLog.i("VideoScreen", "Loaded ${list.size} albums")
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "videoGetAlbums failed: ${e.message}")
            } finally {
                albumsLoading = false
            }
        }
        if (selectedTab == 1 && catalogSections.isEmpty() && !catalogLoading) {
            catalogLoading = true
            try {
                val list = app.apiClient.videoGetCatalogSections()
                catalogSections = list
                AppLog.i("VideoScreen", "Loaded ${list.size} catalog sections")
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "videoGetCatalogSections failed: ${e.message}")
            } finally {
                catalogLoading = false
            }
        }
    }

    // #VIDEO-PORT: загрузка discovery-видео выбранного раздела каталога.
    LaunchedEffect(selectedSection) {
        val section = selectedSection ?: return@LaunchedEffect
        discoverLoading = true
        discoverVideos = emptyList()
        try {
            val list = app.apiClient.videoGetDiscover(sectionId = section.id, sectionName = section.name, count = 30)
            discoverVideos = list
            AppLog.i("VideoScreen", "Loaded ${list.size} discover videos for ${section.name}")
        } catch (e: Exception) {
            AppLog.w("VideoScreen", "videoGetDiscover failed: ${e.message}")
        } finally {
            discoverLoading = false
        }
    }

    // #VIDEO-PORT: загрузка видео выбранного альбома.
    LaunchedEffect(selectedAlbum, albumVideosRefreshTick) {
        val album = selectedAlbum ?: return@LaunchedEffect
        albumVideosLoading = true
        albumVideos = emptyList()
        try {
            val list = app.apiClient.videoGet(ownerId = album.ownerId, count = 50, albumId = album.id)
                .filter { it.id > 0 && it.ownerId != 0L }
                .distinctBy { "${it.ownerId}_${it.id}" }
            albumVideos = list
            AppLog.i("VideoScreen", "Loaded ${list.size} videos in album ${album.title}")
        } catch (e: Exception) {
            AppLog.w("VideoScreen", "videoGet(album) failed: ${e.message}")
        } finally {
            albumVideosLoading = false
        }
    }

    // VIDEO-SCREEN-CRUD: подгрузить альбомы для пикера AddVideoToAlbumDialog,
    // если юзер long-press на видео в «Мои видео» не заходя во вкладку «Альбомы».
    LaunchedEffect(videoToAddToAlbum) {
        if (videoToAddToAlbum != null && albums.isEmpty() && !albumsLoading) {
            albumsLoading = true
            try {
                val (_, list) = app.apiClient.videoGetAlbums(count = 50)
                albums = list
                AppLog.i("VideoScreen", "Loaded ${list.size} albums (for picker)")
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "videoGetAlbums (picker) failed: ${e.message}")
            } finally {
                albumsLoading = false
            }
        }
    }

    val downloads by VideoDownloadManager.downloads.collectAsState()

    // 3-C #VIDEO-CARD-QUALITY-SHEET: hoisted screen-level state — карточка
    // каталога/альбома не вызывает enqueueDownload напрямую, а открывает шторку
    // выбора качества (как VideoPlayerScreen). qualityVideo = таргет шторки.
    var showQualitySheet by remember { mutableStateOf(false) }
    var qualityVideo by remember { mutableStateOf<Video?>(null) }

    LaunchedEffect(Unit) {
        scope.launch {
            loading = true
            endReached = false
            apiErrorMessage = null
            try {
                val list = app.apiClient.videoGet(count = pageSize)
                    // Fix #53: защитная дедупликация.
                    // Audit #40: порядок ownerId_id (как в остальных экранах).
                    .filter { it.id > 0 && it.ownerId != 0L }
                    .distinctBy { "${it.ownerId}_${it.id}" }
                videos = list
                if (list.size < pageSize) endReached = true
                if (videos.isEmpty()) {
                    val errCode = app.apiClient.lastApiErrorCode
                    val errStr = app.apiClient.lastApiError
                    apiErrorMessage = when (errCode) {
                        5 -> "Токен недействителен или истёк (error 5)."
                        15 -> "Доступ к видео ограничен VK (error 15)."
                        else -> if (errStr != null) "Ошибка: $errStr" else "Нет видео"
                    }
                }
            } catch (e: Exception) {
                AppLog.e("VideoScreen", "Failed to load videos", e)
            } finally {
                loading = false
            }
        }
    }

    // Fix #81: pull-to-refresh — перезагрузка первой страницы.
    fun refreshVideos() {
        scope.launch {
            isRefreshing = true
            try {
                val list = app.apiClient.videoGet(count = pageSize)
                    .filter { it.id > 0 && it.ownerId != 0L }
                    .distinctBy { "${it.id}_${it.ownerId}" }
                videos = list
                endReached = (list.size < pageSize)
                apiErrorMessage = null
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "refreshVideos failed: ${e.message}")
            } finally {
                isRefreshing = false
            }
        }
    }

    // Fix #81: пагинация — подгрузка следующих видео через offset.
    fun loadMoreVideos() {
        if (loadingMore || endReached || videos.isEmpty()) return
        scope.launch {
            loadingMore = true
            try {
                val offset = videos.size
                val page = app.apiClient.videoGet(count = pageSize, offset = offset)
                    .filter { it.id > 0 && it.ownerId != 0L }
                    .filter { np -> videos.none { it.id == np.id && it.ownerId == np.ownerId } }
                if (page.isNotEmpty()) {
                    videos = (videos + page).distinctBy { "${it.id}_${it.ownerId}" }
                }
                // СТОП только если VK вернул 0 (пустой ответ).
                // < pageSize НЕ значит конец — VK может вернуть меньше.
                if (page.isEmpty()) endReached = true
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "loadMoreVideos failed: ${e.message}")
            } finally {
                loadingMore = false
            }
        }
    }

    // VIDEO-SEARCH-PAGINATION: подгрузка следующих результатов поиска.
    fun loadMoreSearch() {
        if (searchLoadingMore || searchEndReached || searchResults.isEmpty()) return
        scope.launch {
            searchLoadingMore = true
            try {
                val rawOffset = searchOffset
                val page = app.apiClient.videoSearch(searchQuery, count = 50, offset = rawOffset)
                if (page.isNotEmpty()) {
                    searchResults = (searchResults + page).distinctBy { "${it.id}_${it.ownerId}" }
                }
                // offset = rawOffset + page.size (после парсинга). Если parseVideoFull
                // пропустил битые — offset будет меньше, но VK вернёт те же битые
                // → следущая страница начнётся с правильной позиции.
                searchOffset = rawOffset + page.size
                if (page.isEmpty()) searchEndReached = true
                AppLog.i("VideoScreen", "loadMoreSearch: offset=$rawOffset+${page.size}=${searchOffset}, total=${searchResults.size}, endReached=$searchEndReached")
            } catch (e: Exception) {
                AppLog.w("VideoScreen", "loadMoreSearch failed: ${e.message}")
            } finally {
                searchLoadingMore = false
            }
        }
    }

    // Fix #81: бесконечная пагинация — триггер при скролле к концу.
    // VIDEO-GRID: chunked(2) → сравниваем lastVisible с количеством СТРОК.
    // При поиске — rowCount из searchResults + loadMoreSearch, иначе videos + loadMoreVideos.
    LaunchedEffect(listState, videos.size, searchResults.size) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val sourceList = if (searchQuery.isNotBlank()) searchResults else videos
            val rowCount = (sourceList.size + 1) / 2
            // За 3 строки до конца — чтобы пагинация срабатывала заранее.
            lastVisible >= rowCount - 3 && sourceList.isNotEmpty()
        }
        .distinctUntilChanged()
        .filter { it }
        .collect {
            if (searchQuery.isNotBlank()) loadMoreSearch()
            else loadMoreVideos()
        }
    }

    // Тёмная тема как в нативном ВК Video — фон почти чёрный.
    val vkBlack = Color(0xFF0F0F10)
    val vkCard = Color(0xFF1C1C1E)
    val vkSurface = Color(0xFF242426)
    val vkTextPrimary = Color(0xFFFFFFFF)
    val vkTextSecondary = Color(0xFFA8A8AA)
    val vkAccent = Color(0xFF3D8BFF)

    // Fix #258: фильтрованный список по поисковому запросу.
    val filteredVideos = remember(videos, searchQuery) {
        if (searchQuery.isBlank()) videos
        else videos.filter { v ->
            v.title.contains(searchQuery, ignoreCase = true) ||
                v.description?.contains(searchQuery, ignoreCase = true) == true
        }
    }

    // #VIDEO-SEARCH: дебаунс поиска через video.search (API).
    LaunchedEffect(searchQuery) {
        snapshotFlow { searchQuery }
            .debounce(500)
            .collect { q ->
                if (q.isBlank()) {
                    searchResults = emptyList()
                    searchError = null
                    searchOffset = 0
                    searchEndReached = false
                    return@collect
                }
                searchLoading = true
                searchError = null
                searchOffset = 0
                searchEndReached = false
                try {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        app.apiClient.videoSearch(q, count = 50)
                    }
                    searchResults = result
                    searchOffset = result.size
                    // НЕ ставим searchEndReached при первом запросе даже если < 50 —
                    // VK может вернуть меньше, но ещё есть результаты.
                    // loadMoreSearch проверит — если следующий запрос вернёт 0 → stop.
                    if (result.isEmpty()) searchEndReached = true
                    if (result.isEmpty()) searchError = "Ничего не найдено"
                } catch (e: Exception) {
                    AppLog.e("VideoScreen", "videoSearch error", e)
                    searchError = "Ошибка поиска: ${e.message}"
                } finally {
                    searchLoading = false
                }
            }
    }

    // W30-1 #VIDEO-ADD-SELF: тумблер «Добавить себе» на карточках результатов поиска.
    //  - Добавление: video.add (W30-API search_global=1 находит чужие видео по всей
    //    VK; access_key обязателен для приватных — Video.accessKey из extended=1).
    //  - Удаление: video.delete удаляет МОЮ копию (owner_id = мой id), а НЕ
    //    исходник, поэтому сначала ищем копию в СВОИХ видео (video.get без
    //    owner_id — возвращает текущего юзера, первая страница count=200 —
    //    максимум VK) по совпадению title+duration, и только потом удаляем
    //    ЕЁ id/owner_id. Мой userId отдельно не нужен: ownerId копии берём
    //    из ответа (тот же источник, что #AUDIO-TOGGLE-OWNING использует
    //    через ownerId == myUserId).
    //  - Не найдена — честный Toast «Копия у себя не найдена» без падения,
    //    иконка остаётся «добавлено» (состояние не менялось — откат в него).
    //  - Оптимистичное переключение иконки; при ошибке API — откат + Toast
    //    с РЕАЛЬНОЙ ошибкой VK (паттерн #AUDIO-TOGGLE-OWNING).
    fun toggleSearchVideoAdded(video: Video) {
        val key = "${video.ownerId}_${video.id}"
        val wasAdded = searchAddedKeys.containsKey(key)
        val nowAdded = !wasAdded
        // Оптимистичное переключение; откат при ошибке — ниже.
        if (nowAdded) {
            searchAddedKeys[key] = true
        } else {
            searchAddedKeys.remove(key)
        }
        scope.launch {
            try {
                if (nowAdded) {
                    val ok = app.apiClient.videoAdd(video.id, video.ownerId, video.accessKey)
                    if (!ok) {
                        searchAddedKeys.remove(key)
                        val err = app.apiClient.lastApiError
                        android.widget.Toast.makeText(
                            ctx,
                            if (err != null) "Не удалось добавить видео: $err" else "Не удалось добавить видео",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                } else {
                    val mine = app.apiClient.videoGet(count = 200)
                    val copy = mine.firstOrNull { it.title == video.title && it.duration == video.duration }
                    if (copy != null) {
                        val ok = app.apiClient.videoDelete(copy.id, copy.ownerId)
                        if (ok) {
                            android.widget.Toast.makeText(ctx, "Удалено из «Моих видео»", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            // Откат иконки в «добавлено» — копия осталась у нас.
                            searchAddedKeys[key] = true
                            val err = app.apiClient.lastApiError
                            android.widget.Toast.makeText(
                                ctx,
                                if (err != null) "Не удалось удалить видео: $err" else "Не удалось удалить видео",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    } else {
                        // Копия не найдена (не в первых 200 / уже удалена) —
                        // удалять нечего, состояние остаётся «добавлено».
                        searchAddedKeys[key] = true
                        android.widget.Toast.makeText(ctx, "Копия у себя не найдена", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                // Откат оптимистичной иконки при сетевом сбое.
                if (nowAdded) {
                    searchAddedKeys.remove(key)
                } else {
                    searchAddedKeys[key] = true
                }
                AppLog.e("VideoScreen", "#VIDEO-ADD-SELF toggle error", e)
                val msg = e.message
                android.widget.Toast.makeText(
                    ctx,
                    if (msg != null) "Ошибка: $msg" else "Ошибка сети",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    // Fix #258: регистрируем search в глобальном TopAppBar.
    // Убираем дублирующий заголовок «Видео» из VideoHeader — глобальный
    // TopAppBar уже показывает «Видео». Поиск переносим в TopAppBar.
    // Fix #260: showSearch в ключе DisposableEffect — иначе configure()
    // вызывается один раз с showSearch=false → titleOverride=null навсегда.
    DisposableEffect(showSearch) {
        val token = ScreenTopBar.configure(
            actions = {
                IconButton(onClick = {
                    showSearch = !showSearch
                    if (!showSearch) searchQuery = ""
                }) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = "Поиск",
                        tint = if (showSearch) vkAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            titleOverride = if (showSearch) {
                {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск видео…", style = MaterialTheme.typography.bodySmall) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedBorderColor = vkAccent,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Очистить",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            } else null,
        )
        onDispose { ScreenTopBar.clear(token) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(vkBlack),
    ) {
        // ─── Шапка: только вкладки (заголовок «Видео» убран — он в TopAppBar) ───
        VideoTabsBar(
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            textColor = vkTextPrimary,
            secondaryColor = vkTextSecondary,
        )

        // ─── Контент по вкладке (#VIDEO-PORT) ───
        // #VIDEO-SEARCH-FIX: результаты видео-поиска показываются НА ЛЮБОЙ ВКЛАДКЕ
        // (0 «Видео», 1 «Каталоги»), а не только во «Видео».
        // Запрос поиска глобальный (LaunchedEffect debounce в шапке) — раньше на
        // Каталогах он выполнялся, но результаты не рендерились. Пока
        // searchQuery непуст — показываем API-результаты; пуст — контент вкладки.
        if (searchQuery.isNotBlank()) {
            val searchErr = searchError
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    if (searchLoading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = vkAccent)
                            }
                        }
                    } else if (searchErr != null) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Text(searchErr, color = vkTextSecondary, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    } else if (searchResults.isNotEmpty()) {
                        item { SectionHeader("РЕЗУЛЬТАТЫ ПОИСКА", vkTextPrimary, vkTextSecondary) }
                        // VIDEO-GRID: сетка 2 колонки для результатов поиска.
                        val searchRows = searchResults.chunked(2)
                        itemsIndexed(searchRows, key = { idx, _ -> "search_row_$idx" }) { _, rowVideos ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                rowVideos.forEach { video ->
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth(0.5f)) {
                                        VideoThumbnail(
                                            video = video,
                                            onClick = onVideoClick,
                                            compact = true,
                                        )
                                    }
                                }
                                repeat(2 - rowVideos.size) {
                                    Spacer(modifier = Modifier.weight(1f).fillMaxWidth(0.5f))
                                }
                            }
                        }
                        // Футер пагинации поиска.
                        if (searchLoadingMore) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = vkAccent)
                                }
                            }
                        } else if (searchEndReached) {
                            item {
                                Text("Это все видео", modifier = Modifier.fillMaxWidth().padding(20.dp), color = vkTextSecondary, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
        } else {
            // MERGE-ALBUMS-MY-VIDEOS: effectiveTab маршрутизирует drill-down (открытый
            // альбом на вкладке «Видео») в ветку 2; иначе — обычные вкладки 0/1.
            // Альбомы и «Мои видео» теперь в одной вкладке «Видео» (tab 0).
            val effectiveTab = if (selectedTab == 0 && selectedAlbum != null) 2 else selectedTab
            when (effectiveTab) {
                2 -> {
                // MERGE-ALBUMS-MY-VIDEOS: drill-down открытого альбома (effectiveTab==2 ⟹
                // selectedAlbum!=null). Альбомы перенесены в tab 0 «Видео» (LazyRow над
                // «Мои видео»). Здесь — только видео выбранного альбома + back-row.
                    // Видео выбранного альбома.
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedAlbum = null; albumVideos = emptyList() }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("← Альбомы", color = vkAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        // B-INT-VIDEO (REVIEWER-6): кнопка «+ Добавить видео» ВЫНЕСЕНА
                        // из LazyColumn в родительский Column — видна ВСЕГДА в drill-down
                        // (вкл. пустой альбом; раньше была в ветке `else` LazyColumn и
                        // скрывалась при albumVideos.isEmpty() → пользователь не мог
                        // добавить видео в пустой альбом). Паритет с ProfileScreen /
                        // CommunityScreen, где кнопка — отдельный item над if/else.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAddVideoSearchFor = selectedAlbum }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = vkAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Добавить видео", color = vkAccent, fontWeight = FontWeight.Medium)
                        }
                        if (albumVideosLoading) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = vkAccent)
                            }
                        } else if (albumVideos.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("Альбом пуст", color = vkTextSecondary, fontSize = 14.sp)
                            }
                        } else {
        // Fix #389 #SCROLL-TOP-PARITY: Box-обёртка — оверлей для FAB «наверх».
        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                state = albumVideosListState,
                                contentPadding = PaddingValues(bottom = 16.dp),
                            ) {
                                items(albumVideos, key = { "${it.ownerId}_${it.id}" }) { video ->
                                    Box {
                                    VKVideoCard(
                                        video = video,
                                        downloadState = downloads[VideoDownloadManager.videoKey(video.ownerId, video.id)],
                                        cardColor = vkCard,
                                        textColor = vkTextPrimary,
                                        secondaryColor = vkTextSecondary,
                                        accentColor = vkAccent,
                                        // #VIDEO-SERIES: видео открыто ИЗ альбома → передаём ВЕСЬ список
                                        // эпизодов + индекс тапнутого, чтобы плеер построил плейлист
                                        // (setMediaItems + next/prev + episode overlay). albumVideos уже
                                        // загружен с with_files=1 (см. videoGet) — у каждого эпизода есть
                                        // files для немедленного старта без догрузки.
                                        // IndexOfFirst (а не indexOf) — сравнение по составному ключу
                                        // (ownerId+id), не по ссылке: VK может вернуть один и тот же Video
                                        // разными инстансами после фильтрации distinctBy выше.
                                        onClick = {
                                            val idx = albumVideos.indexOfFirst {
                                                it.ownerId == video.ownerId && it.id == video.id
                                            }
                                            onPlayFromAlbum(albumVideos, idx.coerceAtLeast(0))
                                        },
                                        onDownloadClick = {
                                            val ds = downloads[VideoDownloadManager.videoKey(video.ownerId, video.id)]
                                            if (ds != null && ds.status != DownloadStatus.FAILED) {
                                                VideoDownloadManager.removeDownload(video.ownerId, video.id)
                                            } else {
                                                qualityVideo = video
                                                showQualitySheet = true
                                            }
                                        },
                                        // VIDEO-SCREEN-CRUD: long-press → контекстное меню.
                                        onLongClick = { videoMenuTarget = video },
                                        // VISIBLE-MENU-VIDEO-SCREEN: видимая ⋮ → то же
                                        // CRUD-меню (expanded = videoMenuTarget == video).
                                        onMenuClick = { videoMenuTarget = video },
                                    )
                                    // VIDEO-SCREEN-CRUD: long-press меню видео в альбоме
                                    // (убрать из альбома / удалить видео / добавить себе).
                                    VideoContextMenuDropdown(
                                        target = video,
                                        state = videoMenuTarget,
                                        onDismiss = { videoMenuTarget = null },
                                        showRemoveFromAlbum = true,
                                        showDeleteVideo = video.ownerId == myUserId,
                                        showAddToSelf = video.ownerId != myUserId,
                                        onRemoveFromAlbum = {
                                            videoMenuTarget = null
                                            scope.launch {
                                                val album = selectedAlbum
                                                if (album == null) {
                                                    Toast.makeText(ctx, "Альбом не открыт", Toast.LENGTH_SHORT).show()
                                                    return@launch
                                                }
                                                try {
                                                    val ok = app.apiClient.videoRemoveFromAlbum(
                                                        albumId = album.id,
                                                        video = video,
                                                        ownerId = null,
                                                    )
                                                    if (ok) {
                                                        // Оптимистично: убираем из списка сразу + обновляем счётчик.
                                                        albumVideos = albumVideos.filter { it.id != video.id || it.ownerId != video.ownerId }
                                                        albums = albums.map {
                                                            if (it.id == album.id && it.ownerId == album.ownerId) it.copy(count = maxOf(0, it.count - 1))
                                                            else it
                                                        }
                                                        Toast.makeText(ctx, "Убрано из альбома", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        val err = app.apiClient.lastApiError ?: "Не удалось убрать из альбома"
                                                        Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                                                    }
                                                } catch (e: Exception) {
                                                    AppLog.e("VideoScreen", "videoRemoveFromAlbum failed", e)
                                                    Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onDeleteVideo = {
                                            videoMenuTarget = null
                                            videoToDelete = video
                                        },
                                        onAddToSelf = {
                                            videoMenuTarget = null
                                            scope.launch {
                                                try {
                                                    val ok = app.apiClient.videoAdd(
                                                        videoId = video.id,
                                                        ownerId = video.ownerId,
                                                        accessKey = video.accessKey,
                                                    )
                                                    val msg = if (ok) "Добавлено вам" else "Не удалось добавить"
                                                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                                                } catch (e: Exception) {
                                                    AppLog.e("VideoScreen", "videoAdd (self) failed", e)
                                                    Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    )
                                    }
                                }
                            }

        // Fix #389 #SCROLL-TOP-PARITY: FAB «наверх» для видео альбома.
        // #SCROLL-TOP-FAB-SCOPE (волна 29-2): Box НЕ закрыт до FAB — FAB обязан лежать
        // в BoxScope (align(Alignment.BottomEnd)); ранее закрывающая скобка else-блока
        // (наследие волны 28) стояла ПЕРЕД FAB, преждевременно закрывала Box → FAB
        // выпадал в ColumnScope, где align требует Alignment.Horizontal → ошибка :508.
        ScrollToTopFab(
            listState = albumVideosListState,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
        )
        }
                        }
                    }
            }
            1 -> {
                // Каталоги: список разделов → discovery-видео раздела.
                if (selectedSection == null) {
                    if (catalogLoading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = vkAccent)
                        }
                    } else if (catalogSections.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Каталог недоступен для вашего аккаунта",
                                color = vkTextSecondary, fontSize = 14.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    } else {
        // Fix #389 #SCROLL-TOP-PARITY: Box-обёртка — оверлей для FAB «наверх».
        Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            state = sectionsListState,
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            items(catalogSections, key = { it.id }) { section ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedSection = section }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        section.name,
                                        color = vkTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("›", color = vkTextSecondary, fontSize = 18.sp)
                                }
                            }
                        }

        // Fix #389 #SCROLL-TOP-PARITY: FAB «наверх» для списка разделов.
        ScrollToTopFab(
            listState = sectionsListState,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
        )
        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedSection = null; discoverVideos = emptyList() }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("← Каталоги", color = vkAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        if (discoverLoading) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = vkAccent)
                            }
                        } else if (discoverVideos.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("Нет видео", color = vkTextSecondary, fontSize = 14.sp)
                            }
                        } else {
        // Fix #389 #SCROLL-TOP-PARITY: Box-обёртка — оверлей для FAB «наверх».
        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                state = discoverListState,
                                contentPadding = PaddingValues(bottom = 16.dp),
                            ) {
                                items(discoverVideos, key = { "${it.ownerId}_${it.id}" }) { video ->
                                    VKVideoCard(
                                        video = video,
                                        downloadState = downloads[VideoDownloadManager.videoKey(video.ownerId, video.id)],
                                        cardColor = vkCard,
                                        textColor = vkTextPrimary,
                                        secondaryColor = vkTextSecondary,
                                        accentColor = vkAccent,
                                        onClick = { onVideoClick(video) },
                                        onDownloadClick = {
                                            val ds = downloads[VideoDownloadManager.videoKey(video.ownerId, video.id)]
                                            if (ds != null && ds.status != DownloadStatus.FAILED) {
                                                VideoDownloadManager.removeDownload(video.ownerId, video.id)
                                            } else {
                                                qualityVideo = video
                                                showQualitySheet = true
                                            }
                                        },
                                    )
                                }
                            }

        // Fix #389 #SCROLL-TOP-PARITY: FAB «наверх» для discovery-видео раздела.
        ScrollToTopFab(
            listState = discoverListState,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
        )
        } // closes Box (Fix #389 #SCROLL-TOP-PARITY)
        } // closes else (обёртка Box добавила один уровень)
                    }
                }
            }
            else -> {
                // MERGE-ALBUMS-MY-VIDEOS: вкладка «Видео» — альбомы (LazyRow) над «Мои видео»
                // (как в ProfileScreen). selectedAlbum==null здесь (drill-down — в ветке 2).
                // Column-обёртка: альбомы сверху + существующий блок «Мои видео» (пагинация не тронута).
                Column(Modifier.fillMaxSize()) {
                    // ─── Альбомы (LazyRow над «Мои видео») ───
                    Text(
                        text = "Альбомы (${albums.size})",
                        color = vkTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (albumsLoading && albums.isEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = vkAccent)
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            item(key = "create_album_card") {
                                CreateVideoAlbumCard(onClick = { showCreateAlbumDialog = true }, widthDp = 120.dp)
                            }
                            items(albums, key = { "${it.ownerId}_${it.id}" }) { album ->
                                Box {
                                    Column(
                                        modifier = Modifier
                                            .width(120.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(vkCard)
                                            .combinedClickable(
                                                onClick = { selectedAlbum = album },
                                                onLongClick = { albumMenuTarget = album },
                                            ),
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(vkCard),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val cover = album.coverUrl
                                            if (!cover.isNullOrBlank()) {
                                                AsyncImage(model = cover, contentDescription = album.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            } else {
                                                Icon(Icons.Outlined.VideoLibrary, null, tint = vkAccent, modifier = Modifier.size(28.dp))
                                            }
                                            // VISIBLE-MENU-VIDEO-SCREEN: видимая кнопка ⋮ (CRUD альбома: переименовать/удалить).
                                            IconButton(onClick = { albumMenuTarget = album }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                                Icon(Icons.Filled.MoreVert, contentDescription = "Меню альбома", tint = Color.White, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.padding(6.dp)) {
                                            Text(album.title.ifBlank { "Без названия" }, color = vkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${album.count} видео", color = vkTextSecondary, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                    // VIDEO-SCREEN-CRUD: контекстное меню альбома (переименовать/удалить).
                                    AlbumContextMenuDropdown(
                                        target = album,
                                        state = albumMenuTarget,
                                        onDismiss = { albumMenuTarget = null },
                                        onRename = { albumMenuTarget = null; albumToRename = album },
                                        onDelete = { albumMenuTarget = null; albumToDelete = album },
                                    )
                                }
                            }
                        }
                    }
                    // ─── Существующий блок «Мои видео» (Box + PullToRefreshBox + LazyColumn + FAB) ───
        // Fix #389 #SCROLL-TOP-PARITY: Box-обёртка — оверлей для FAB «наверх»
        // над списком вкладки «Мои видео» (единственный пагинированный список
        // экрана: loadMoreVideos по offset).
        Box(modifier = Modifier.fillMaxSize()) {
        // ─── Лента видео ───
        // Fix #81: PullToRefreshBox — pull-to-refresh видео.
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { refreshVideos() },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (loading) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = vkAccent)
                        }
                    }
                }

                // #VIDEO-SEARCH-FIX: активный поиск рендерится ВЫШЕ (над when(selectedTab)),
                // на всех вкладках. Здесь — только обычный контент «Мои видео» (searchQuery пуст).
                val errMsg = apiErrorMessage
                if (errMsg != null && filteredVideos.isEmpty() && !loading && searchQuery.isBlank()) {
                    item {
                        Text(
                            text = errMsg,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 14.sp,
                        )
                    }
                }

                if (filteredVideos.isNotEmpty()) {
                    item { SectionHeader("МОИ ВИДЕО", vkTextPrimary, vkTextSecondary) }
                }

                // VIDEO-GRID: сетка 2 колонки (compact режим — как в CommunityScreen).
                // Раньше было по одному большому VKVideoCard на строку.
                val videoRows = filteredVideos.chunked(2)
                itemsIndexed(videoRows, key = { idx, _ -> "video_row_$idx" }) { _, rowVideos ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowVideos.forEach { video ->
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(0.5f)) {
                                VideoThumbnail(
                                    video = video,
                                    onClick = onVideoClick,
                                    compact = true,
                                    // VIDEO-SCREEN-CRUD: long-press → контекстное меню.
                                    onLongClick = { videoMenuTarget = video },
                                    // VISIBLE-MENU-VIDEO-SCREEN: видимая ⋮ → то же
                                    // CRUD-меню (добавить в альбом / удалить видео).
                                    onMenuClick = { videoMenuTarget = video },
                                )
                                // VIDEO-SCREEN-CRUD: long-press меню видео в «Мои видео»
                                // (добавить в альбом / удалить видео).
                                VideoContextMenuDropdown(
                                    target = video,
                                    state = videoMenuTarget,
                                    onDismiss = { videoMenuTarget = null },
                                    showAddToAlbum = true,
                                    showDeleteVideo = video.ownerId == myUserId,
                                    onAddToAlbum = {
                                        videoMenuTarget = null
                                        videoToAddToAlbum = video
                                    },
                                    onDeleteVideo = {
                                        videoMenuTarget = null
                                        videoToDelete = video
                                    },
                                )
                            }
                        }
                        repeat(2 - rowVideos.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Fix #81: футер пагинации.
                item {
                    when {
                        loadingMore -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = vkAccent,
                                )
                            }
                        }
                        endReached && filteredVideos.isNotEmpty() -> {
                            Text(
                                text = "Это все видео",
                                modifier = Modifier.fillMaxWidth().padding(20.dp),
                                color = vkTextSecondary,
                                fontSize = 13.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Fix #389 #SCROLL-TOP-PARITY: FAB «наверх» для ленты «Мои видео».
        ScrollToTopFab(
            listState = listState,
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp),
        )
        } // closes Box (Fix #389 #SCROLL-TOP-PARITY)
                } // closes Column (MERGE-ALBUMS-MY-VIDEOS — альбомы над «Мои видео»)
            } // end else (tab 0 «Видео»)
            } // end when (selectedTab)
        } // end else (searchQuery.isBlank() → обычный контент вкладки)
    }

    // ══ VIDEO-SCREEN-CRUD: 5 диалогов управления альбомами/видео (по образцу
    // CommunityScreen.kt:2609-2785). ownerId=null во всех videoCreate/Edit/DeleteAlbum
    // и videoAddToAlbum/videoRemoveFromAlbum — VideoScreen = «своя библиотека» (текущий юзер). ══

    // B1: создание альбома. После успеха — сбрасываем albums + тик перезагрузки
    // (LaunchedEffect(selectedTab, albumsRefreshTick) перезагрузит список с сервера).
    if (showCreateAlbumDialog) {
        CreateVideoAlbumDialog(
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { title, privacy ->
                showCreateAlbumDialog = false
                scope.launch {
                    try {
                        val albumId = app.apiClient.videoCreateAlbum(
                            title = title,
                            privacy = privacy,
                            ownerId = null,
                        )
                        if (albumId != null && albumId > 0) {
                            Toast.makeText(ctx, "Альбом создан", Toast.LENGTH_SHORT).show()
                            albums = emptyList()
                            albumsRefreshTick++
                        } else {
                            val err = app.apiClient.lastApiError ?: "Не удалось создать альбом"
                            Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        AppLog.e("VideoScreen", "videoCreateAlbum failed", e)
                        Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // B2: переименование альбома — оптимистичный .map + обновление selectedAlbum.
    albumToRename?.let { album ->
        RenameVideoAlbumDialog(
            initialTitle = album.title,
            onDismiss = { albumToRename = null },
            onConfirm = { newTitle ->
                val target = album
                albumToRename = null
                scope.launch {
                    try {
                        val ok = app.apiClient.videoEditAlbum(
                            albumId = target.id,
                            title = newTitle,
                            ownerId = null,
                        )
                        if (ok) {
                            Toast.makeText(ctx, "Переименовано", Toast.LENGTH_SHORT).show()
                            // Оптимистично обновляем локально + выбранный альбом.
                            albums = albums.map {
                                if (it.id == target.id && it.ownerId == target.ownerId) it.copy(title = newTitle)
                                else it
                            }
                            if (selectedAlbum?.id == target.id) {
                                selectedAlbum = selectedAlbum?.copy(title = newTitle)
                            }
                        } else {
                            val err = app.apiClient.lastApiError ?: "Не удалось переименовать"
                            Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        AppLog.e("VideoScreen", "videoEditAlbum failed", e)
                        Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // B2: подтверждение удаления альбома — оптимистичный filterNot + сброс selectedAlbum.
    albumToDelete?.let { album ->
        DeleteVideoAlbumConfirmDialog(
            albumTitle = album.title.ifBlank { "Без названия" },
            onDismiss = { albumToDelete = null },
            onConfirm = {
                val target = album
                albumToDelete = null
                scope.launch {
                    try {
                        val ok = app.apiClient.videoDeleteAlbum(
                            albumId = target.id,
                            ownerId = null,
                        )
                        if (ok) {
                            Toast.makeText(ctx, "Альбом удалён", Toast.LENGTH_SHORT).show()
                            if (selectedAlbum?.id == target.id) {
                                selectedAlbum = null
                                albumVideos = emptyList()
                            }
                            // Оптимистично убираем из списка + тик (на случай если список стал пустым).
                            albums = albums.filterNot { it.id == target.id && it.ownerId == target.ownerId }
                            albumsRefreshTick++
                        } else {
                            val err = app.apiClient.lastApiError ?: "Не удалось удалить альбом"
                            Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        AppLog.e("VideoScreen", "videoDeleteAlbum failed", e)
                        Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // B3: пикер альбома для добавления видео (из «Мои видео» или чужого в альбоме).
    videoToAddToAlbum?.let { video ->
        AddVideoToAlbumDialog(
            albums = albums,
            onDismiss = { videoToAddToAlbum = null },
            onPick = { album ->
                val target = video
                videoToAddToAlbum = null
                scope.launch {
                    try {
                        val ok = app.apiClient.videoAddToAlbum(
                            albumId = album.id,
                            video = target,
                            ownerId = null,
                        )
                        val msg = if (ok) "Добавлено в альбом «${album.title}»" else "Не удалось добавить"
                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        // Если альбом открыт — добавляем видео в его список.
                        if (selectedAlbum?.id == album.id) {
                            albumVideos = albumVideos + target
                        }
                        // Обновляем счётчик альбома (оптимистично).
                        albums = albums.map {
                            if (it.id == album.id && it.ownerId == album.ownerId) it.copy(count = it.count + 1)
                            else it
                        }
                    } catch (e: Exception) {
                        AppLog.e("VideoScreen", "videoAddToAlbum failed", e)
                        Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onCreateAlbum = {
                videoToAddToAlbum = null
                showCreateAlbumDialog = true
            },
        )
    }

    // B4: подтверждение удаления видео (своего/в альбоме) — оптимистичный filterNot.
    videoToDelete?.let { video ->
        DeleteVideoConfirmDialog(
            videoTitle = video.title.ifBlank { "Без названия" },
            onDismiss = { videoToDelete = null },
            onConfirm = {
                val target = video
                videoToDelete = null
                scope.launch {
                    try {
                        val ok = app.apiClient.videoDelete(
                            videoId = target.id,
                            ownerId = target.ownerId,
                        )
                        if (ok) {
                            Toast.makeText(ctx, "Видео удалено", Toast.LENGTH_SHORT).show()
                            // Оптимистично убираем из обоих списков + обновляем счётчик альбома.
                            albumVideos = albumVideos.filterNot { it.id == target.id && it.ownerId == target.ownerId }
                            videos = videos.filterNot { it.id == target.id && it.ownerId == target.ownerId }
                            val album = selectedAlbum
                            if (album != null) {
                                albums = albums.map {
                                    if (it.id == album.id && it.ownerId == album.ownerId) it.copy(count = maxOf(0, it.count - 1))
                                    else it
                                }
                            }
                        } else {
                            val err = app.apiClient.lastApiError ?: "Не удалось удалить видео"
                            Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        AppLog.e("VideoScreen", "videoDelete failed", e)
                        Toast.makeText(ctx, "Ошибка: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    // B-INT-VIDEO: album-centric диалог поиска видео для добавления в открытый альбом.
    // ownerId=null → VideoScreen = свой профиль, глобальный поиск VK-wide.
    val addVideoSearchTarget = showAddVideoSearchFor
    if (addVideoSearchTarget != null) {
        AddVideoToAlbumSearchDialog(
            album = addVideoSearchTarget,
            ownerId = null,
            onDismiss = { showAddVideoSearchFor = null },
            onAdded = { video ->
                // Optimistic update: добавить видео в albumVideos + bump refresh tick
                // (LaunchedEffect(selectedAlbum, albumVideosRefreshTick) не триггерится,
                // т.к. selectedAlbum не менялся — поэтому просто конкатенируем список).
                albumVideos = albumVideos + video
                albumVideosRefreshTick++
                // Обновляем счётчик альбома (оптимистично +1).
                albums = albums.map {
                    if (it.id == addVideoSearchTarget.id && it.ownerId == addVideoSearchTarget.ownerId) {
                        it.copy(count = it.count + 1)
                    } else it
                }
            },
        )
    }

    // 3-C #VIDEO-CARD-QUALITY-SHEET: bottom-sheet выбора качества для карточек
    // каталога/альбомов (как в VideoPlayerScreen). onPick → quality-aware enqueue.
    if (showQualitySheet) {
        val qv = qualityVideo
        if (qv != null) {
            VideoDownloadSheet(
                video = qv,
                onDismiss = { showQualitySheet = false },
                onPick = { fileKey ->
                    // #CLIP-DL (2026-12-20): ветвление как в плеере. Клип (isClip)
                    // → ClipVideoDownloadManager с manual=true (вкладка «Клипы»,
                    // без TTL/LRU-автоочистки); для обычных видео каталога isClip
                    // обычно false — прежний путь в VideoDownloadManager.
                    if (qv.isClip) {
                        ClipVideoDownloadManager.enqueueDownload(video = qv, fileKey = fileKey, manual = true)
                    } else {
                        VideoDownloadManager.enqueueDownload(qv, fileKey)
                    }
                },
            )
        }
    }
}

// ─── Контекстное меню видео (#VIDEO-MORE-MENU) ────────────────────────────
@Composable
private fun VideoMoreMenu(
    video: Video,
    expanded: Boolean,
    onDismiss: () -> Unit,
    accentColor: Color,
) {
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("В избранное") },
            leadingIcon = { Icon(Icons.Filled.PlayArrow, null, tint = accentColor) },
            onClick = {
                onDismiss()
                scope.launch {
                    try {
                        val ok = app.apiClient.faveAdd("video", video.ownerId, video.id, video.accessKey) // #BOOKMARKS-FIX: access_key для чужих видео
                        val msg = if (ok) "Добавлено в избранное" else "Не удалось добавить"
                        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(ctx, "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
        DropdownMenuItem(
            text = { Text("Копировать ссылку") },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = accentColor) },
            onClick = {
                onDismiss()
                re.pinok.util.copyTextToClipboard(ctx, "https://vk.com/video${video.ownerId}_${video.id}", "Ссылка скопирована")
            },
        )
    }
}

// ─── Header ────────────────────────────────────────────────────────────────
// Fix #258: VideoHeader → VideoTabsBar. Заголовок «Видео» с иконкой убран —
// он дублировал глобальный TopAppBar. Поиск «Поиск видео» (нерабочий Text)
// убран — теперь функциональный поиск в TopAppBar. Остались только вкладки.

@Composable
private fun VideoTabsBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    textColor: Color,
    secondaryColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F0F10))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // Вкладки (#VIDEO-PORT: кликабельны — Мои видео / Альбомы / Каталоги).
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            VideoTab(
                "Видео", selectedTab == 0, textColor, secondaryColor,
                onClick = { onTabSelected(0) },
            )
            VideoTab(
                "Каталоги", selectedTab == 1, textColor, secondaryColor,
                onClick = { onTabSelected(1) },
            )
        }
    }
}

@Composable
private fun VideoTab(
    name: String,
    isActive: Boolean,
    textColor: Color,
    secondaryColor: Color,
    onClick: () -> Unit = {},
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = name,
            color = if (isActive) textColor else secondaryColor,
            fontSize = 16.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(if (isActive) 24.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isActive) Color(0xFF3D8BFF) else Color.Transparent),
        )
    }
}

// ─── Section Header ────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(
    title: String,
    textColor: Color,
    secondaryColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = textColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "Показать все",
            color = secondaryColor,
            fontSize = 13.sp,
        )
    }
}

// ─── VK-style Video Card (single column, native mobile) ────────────────────

@OptIn(ExperimentalFoundationApi::class) // VIDEO-SCREEN-CRUD: combinedClickable для long-press меню
@Composable
private fun VKVideoCard(
    video: Video,
    downloadState: DownloadState?,
    cardColor: Color,
    textColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    // W30-1 #VIDEO-ADD-SELF: опциональный тумблер «Добавить себе». Дефолты —
    // существующие вызовы (альбомы/каталоги/«Мои видео») НЕ меняются: кнопка
    // рисуется ТОЛЬКО когда onToggleAdd != null (NULL-ЯВНО: явный if по коллбеку).
    isAdded: Boolean = false,
    onToggleAdd: (() -> Unit)? = null,
    // VIDEO-SCREEN-CRUD: long-press → контекстное меню (убрать из альбома /
    // удалить / добавить себе). null = обычный клик (существующие вызовы не меняются).
    onLongClick: (() -> Unit)? = null,
    // VISIBLE-MENU-VIDEO-SCREEN: видимая кнопка ⋮ поверх превью → то же CRUD-меню
    // (VideoContextMenuDropdown снаружи, expanded = videoMenuTarget == video).
    // null = кнопка не рисуется (существующие вызовы VKVideoCard не меняются).
    onMenuClick: (() -> Unit)? = null,
) {
    var showMenu by remember { mutableStateOf(false) }
    Box {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        // Превью 16:9
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF1A1A1C)),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = video.thumbUrl
            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = video.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                // Placeholder — цветной градиент если превью нет
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.hsl((video.id % 360).toFloat(), 0.4f, 0.3f),
                                    Color.hsl(((video.id * 31) % 360).toFloat(), 0.3f, 0.4f),
                                ),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp),
                    )
                }
            }

            // Центральная кнопка Play (полупрозрачная)
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Воспроизвести",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }

            // Длительность в правом нижнем углу
            if (video.duration > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = formatVideoDuration(video.duration),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }

            // Бейдж "Офлайн" в левом верхнем углу
            if (downloadState?.isCompleted == true) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF4CAF50).copy(alpha = 0.95f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "Офлайн",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            // VISIBLE-MENU-VIDEO-SCREEN: видимая кнопка ⋮ (CRUD-меню) поверх превью
            // в top-right углу. NULL-ЯВНО: рендер только при явном колбеке
            // (существующие вызовы VKVideoCard без onMenuClick не меняются).
            if (onMenuClick != null) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.align(Alignment.TopEnd).size(32.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Меню видео",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Прогресс-бар скачивания под превью
        if (downloadState != null && downloadState.isInProgress) {
            LinearProgressIndicator(
                progress = {
                    if (downloadState.progress >= 0) downloadState.progress / 100f else 0f
                },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = accentColor,
                trackColor = Color.Transparent,
            )
        }

        // Информация о видео: заголовок + просмотры/дата + кнопки
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = textColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = buildString {
                        if (video.views > 0) {
                            append(formatViews(video.views))
                            append(" просмотров")
                        }
                        if (video.commentsCount > 0) {
                            if (isNotEmpty()) append(" • ")
                            append(formatViews(video.commentsCount))
                            append(" комментариев")
                        }
                        if (video.date > 0) {
                            if (isNotEmpty()) append(" • ")
                            append(formatDate(video.date))
                        }
                    },
                    color = secondaryColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))

            // Кнопка скачивания
            VKVideoDownloadButton(state = downloadState, onClick = onDownloadClick, accentColor = accentColor, secondaryColor = secondaryColor)

            // W30-1 #VIDEO-ADD-SELF: тумблер «Добавить себе» — паритет VK web
            // (video_page_add_to_my_playlist): AddCircle → после добавления
            // CheckCircle (зелёный 0xFF4CAF50 — тот же, что у бейджа «Офлайн»
            // этого файла). NULL-ЯВНО: рендер только при явном коллбеке.
            if (onToggleAdd != null) {
                IconButton(onClick = onToggleAdd, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isAdded) Icons.Filled.CheckCircle else Icons.Filled.AddCircle,
                        contentDescription = if (isAdded) "Добавлено" else "Добавить себе",
                        tint = if (isAdded) Color(0xFF4CAF50) else secondaryColor,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Троеточие-меню
            IconButton(onClick = { showMenu = true }, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Ещё",
                    tint = secondaryColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
        // #VIDEO-MORE-MENU
        VideoMoreMenu(
            video = video,
            expanded = showMenu,
            onDismiss = { showMenu = false },
            accentColor = accentColor,
        )
    } // end Box
}

@Composable
private fun VKVideoDownloadButton(
    state: DownloadState?,
    onClick: () -> Unit,
    accentColor: Color,
    secondaryColor: Color,
) {
    when {
        state == null || state.status == DownloadStatus.FAILED -> {
            IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Скачать",
                    tint = secondaryColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        state.isInProgress -> {
            Box(
                modifier = Modifier.size(36.dp).clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { if (state.progress >= 0) state.progress / 100f else 0f },
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = accentColor,
                    trackColor = Color.Transparent,
                )
            }
        }
        state.isCompleted -> {
            IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.DownloadDone,
                    contentDescription = "Скачано (тап чтобы удалить)",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        state.status == DownloadStatus.REMOVING -> {
            IconButton(onClick = {}, modifier = Modifier.size(36.dp), enabled = false) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = secondaryColor,
                )
            }
        }
        else -> {
            IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Скачивание",
                    tint = secondaryColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ─── Helpers ───────────────────────────────────────────────────────────────

private fun formatVideoDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun formatViews(views: Int): String {
    return when {
        views >= 1_000_000 -> "%.1fM".format(views / 1_000_000.0)
        views >= 1_000 -> "%.1fK".format(views / 1_000.0)
        else -> views.toCountString()
    }
}

private fun formatDate(epochSeconds: Long): String {
    return try {
        val sdf = SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("ru"))
        sdf.format(Date(epochSeconds * 1000))
    } catch (e: Exception) {
        ""
    }
}
