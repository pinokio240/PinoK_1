// File: screens/feed/PostDetailScreen.kt
package re.pinok.ui.screens.feed

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import re.pinok.SovaApp
import re.pinok.data.model.Comment
import re.pinok.data.model.Post
import re.pinok.data.model.UserProfile
import re.pinok.data.model.Video
import re.pinok.ui.navigation.PostHolder
import re.pinok.ui.navigation.PostDetailScrollHolder
import re.pinok.ui.navigation.PostDetailTarget
import re.pinok.ui.navigation.ScrollPosition
import re.pinok.ui.navigation.StoriesHolder
import re.pinok.ui.components.AttachmentPickerSheet
import re.pinok.ui.components.AttachmentPickerTab
// #POST-CAROUSEL-EVERYWHERE (22-B): общие компоненты волны 22 — карусель фото
// поста и рендер вложений комментария (включая стикеры).
import re.pinok.ui.components.CommentAttachmentsView
import re.pinok.ui.components.PhotoViewer
import re.pinok.ui.components.PlatformDeviceIcon
// PHOTO-SHARE-WIRE: share intent + ShareToChatSheet для PhotoViewer.
import android.content.Intent
import re.pinok.ui.components.ShareToChatSheet
import re.pinok.ui.components.ShareSheet
import re.pinok.ui.components.UnifiedAttachMenu
// #POSTCARD-REFACTOR (этап 3e): единый PostCard для поста; алиас UnifiedPostCard —
// чтобы не конфликтовать с именами в этом файле (как в FeedScreen).
import re.pinok.ui.components.PostCard as UnifiedPostCard
import re.pinok.ui.components.buildVkAttachment
import re.pinok.util.AppLog
import re.pinok.ui.components.PendingPhotosBar
import re.pinok.ui.components.PendingPhoto
import re.pinok.ui.components.nextPendingPhotoId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fix #71: Экран детального просмотра поста.
 *
 * Экран показывает:
 *  — Полный текст поста (без обрезки)
 *  — Все вложения (фото/видео/ссылки)
 *  — Action bar (лайк/комментарий/репост/просмотры)
 *  — Полный список комментариев (с пагинацией)
 *  — Поле ввода нового комментария
 *
 * Пост передаётся через in-memory holder [PostHolder] (как VideoHolder).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostDetailScreen(
    ownerId: Long,
    postId: Long,
    // FIX-BOOKMARKS-COMMENTS: accessKey для приватных постов из закрытых
    // сообществ. Передаётся из route (Bookmarks flow). null для публичных
    // постов (Feed/Profile/Community/Search) — там accessKey уже есть в
    // holder'е (полный Post из API), fallback берётся из holderPost.
    accessKey: String? = null,
    onBack: () -> Unit,
    onVideoClick: (Video) -> Unit = {},
    onGroupClick: (Long) -> Unit = {},
    // #PLAYLIST-OPEN-NOT-PLAY: тап по плейлисту-вложению поста → экран плейлиста.
    onOpenPlaylist: (ownerId: Long, playlistId: Long, accessKey: String?) -> Unit = { _, _, _ -> },
    // FIX-B: клик по имени автора комментария → навигация на профиль (UserProfile).
    // Передаётся из SovaNavHost: nav.navigate(Screen.UserProfile.buildRoute(uid)).
    onUserClick: (Long) -> Unit = {},
) {
    val app = SovaApp.get()
    // #COMMENT-EDIT: текущий userId — чтобы определить «свои» комментарии
    // (comment.fromId == currentUserId) и показать им меню «Редактировать/Удалить».
    val currentUserId = app.tokenStorage.load()?.userId ?: 0L
    // #POST-CAROUSEL-EVERYWHERE (22-B): флаг карусели фото — один общий
    // SovaPrefs.feedCarouselEnabled (управляет лентой/сообществами/профилями/
    // пост-детейлом; настройка «Настройки → Лента → „Карусель фото в постах"»).
    // СКОУП-РЕШЕНИЕ: читается ОДИН раз на уровне экрана (здесь, где уже есть
    // app) — выше и блока фото поста, и CommentRow/ReplyRow. Подъём на общий
    // уровень вместо двух чтений: CommentAttachmentsView карусели НЕ имеет
    // (комментарии — компактная сетка всегда, как в VK web), поэтому флаг
    // нужен только блоку фото поста, но объявлен на уровне экрана — на случай
    // будущих поверхностей внутри этого экрана.
    val prefsSnap by app.prefs.data.collectAsState(initial = null)
    // NULL-ЯВНО: Snapshot-initial до первого эмита; дефолт true = SovaPrefs default.
    val carouselEnabled: Boolean = prefsSnap?.feedCarouselEnabled ?: true
    val scope = rememberCoroutineScope()
    // Fix #233 (Q&A Bug B): post может быть «stub» (text="", нет attachments)
    // когда переход из Ответов/Уведомлений — SovaNavHost создаёт минимальный
    // Post(ownerId, id, text="") и кладёт в PostHolder. holderPost — то что в
    // holder'е; fetchedPost — дозагруженный через wallGetById. val post —
    // computed (fetchedPost ?: holderPost), smart-cast работает после null-check.
    val holderPost = PostHolder.last?.takeIf { it.ownerId == ownerId && it.id == postId }
    var fetchedPost by remember { mutableStateOf<re.pinok.data.model.Post?>(null) }
    val post: re.pinok.data.model.Post? = fetchedPost ?: holderPost
    // Fix #99: берём группы из holder'а для отображения имени сообщества.
    var groups by remember { mutableStateOf(PostHolder.lastGroups ?: emptyMap()) }

    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var profiles by remember { mutableStateOf(emptyMap<Long, UserProfile>()) }
    var loadingComments by remember { mutableStateOf(true) }
    var inputText by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var localComments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var isLiked by remember { mutableStateOf(post?.likes?.userLikes == 1) }
    var likeCount by remember { mutableStateOf(post?.likes?.count ?: 0) }
    // §37.12 #328: развёртывание веток ответов в комментариях.
    // expandedReplies — множество ID комментариев, чья ветка развёрнута.
    // threadReplies — дополнительно загруженные ответы (когда preview из
    // comment.thread.items не покрывает весь thread.count). Ключ — comment.id.
    var expandedReplies by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var threadReplies by remember { mutableStateOf<Map<Long, List<Comment>>>(emptyMap()) }
    var loadingThreadFor by remember { mutableStateOf<Long?>(null) }
    // Вложения в комментариях.
    var uploading by remember { mutableStateOf(false) }
    var attachedFileName by remember { mutableStateOf<String?>(null) }
    var attachmentString by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    // Fix #209: reply на комментарий (threaded replies через wall.createComment
    // с reply_to_comment). replyingToComment — комментарий, на который отвечаем.
    var replyingToComment by remember { mutableStateOf<Comment?>(null) }
    // Fix #234 (multi-photo preview): фото в комментарии. Юзер выбирает одно
    // или несколько фото → миниатюры в PendingPhotosBar над полем ввода →
    // Send отправляет batch через uploadPhotoForComment для каждого.
    // Fix #235: обёрнуты в PendingPhoto(id, uri) — уникальный id для ключа LazyRow.
    var pendingCommentPhotos by remember { mutableStateOf<List<PendingPhoto>>(emptyList()) }
    var previewPhotoIndex by remember { mutableStateOf<Int?>(null) }
    // Fix #237 (multi-file в комментариях): список выбранных файлов (до 10),
    // как в чате. Каждый файл — PendingCommentFile(id, uri, name, size, mime).
    // #UPLOAD-STREAM-UNIFY: uri вместо temp-копии (см. data class).
    var pendingCommentFiles by remember { mutableStateOf<List<PendingCommentFile>>(emptyList()) }
    // Fix #237 (emoji-панель): вставка эмодзи в текст комментария.
    var showEmojiPanel by remember { mutableStateOf(false) }
    // #EMOJI-STICKER-ALL-COMMENTS: пикчер эмодзи+стикеров (shared из ChatDetailScreen).
    // showEmojiPanel теперь управляет EmojiStickerPanel (заменил EmojiGridPanel).
    var emojiStickerTab by remember { mutableIntStateOf(0) }
    var stickerPacks by remember { mutableStateOf<List<re.pinok.data.model.StickerPack>>(emptyList()) }
    var stickerLoading by remember { mutableStateOf(false) }
    var selectedStickerPack by remember { mutableIntStateOf(0) }
    // Расширенный пикер (Музыка/Видео/Фото/Документы) — общий с чатом компонент AttachmentPickerSheet.
    var showAttachmentPicker by remember { mutableStateOf(false) }
    var attachmentPickerTab by remember { mutableStateOf(AttachmentPickerTab.Music) }
    // #COMMENT-EDIT: стейты диалогов «Редактировать»/«Удалить» своих комментариев.
    // editingComment — комментарий, открытый в диалоге редактирования (null = закрыт).
    // editText — текущий текст в TextField диалога (предзаполняется comment.text).
    // deletingComment — комментарий, для которого показан confirm-диалог удаления.
    // editBusy/deleteBusy — защита от двойного нажатия во время сетевого вызова.
    var editingComment by remember { mutableStateOf<Comment?>(null) }
    var editText by remember { mutableStateOf("") }
    var deletingComment by remember { mutableStateOf<Comment?>(null) }
    var editBusy by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    // P0.46-share-comment: комментарий для «Поделиться» (wall_reply{ownerId}_{commentId}).
    var sharingComment by remember { mutableStateOf<Comment?>(null) }
    val ctx = LocalContext.current

    // Лаунчеры для вложений в комментариях.
    // Fix #234 (multi-photo preview): single photo picker → добавляем в
    // pendingCommentPhotos для предпросмотра (не отправляем сразу).
    val commentPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        pendingCommentPhotos = (pendingCommentPhotos + PendingPhoto(nextPendingPhotoId(), uri)).take(10)
    }
    // Fix #234: multi-photo picker — до 10 фото за раз для комментария.
    val commentMultiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val combined = (pendingCommentPhotos + uris.map { PendingPhoto(nextPendingPhotoId(), it) }).take(10)
        pendingCommentPhotos = combined
    }
    // Fix #237 (multi-file): выбор НЕСКОЛЬКИХ файлов за раз (до 10), как в чате.
    // #UPLOAD-STREAM-UNIFY: каждый URI хранится как есть (без temp-копии) —
    // метаданные (имя/размер/MIME) читаются через ContentResolver, файл уходит
    // в сеть стримингом в doSend (uploadPhotoForCommentUri / uploadDocForCommentUri).
    // Раньше был одиночный OpenDocument + немедленная загрузка одного файла в
    // attachmentString — нельзя было прикрепить 2+ файла к комментарию.
    val commentMultiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val newFiles = mutableListOf<PendingCommentFile>()
        for (uri in uris) {
            try {
                var nameFromResolver: String? = null
                var sizeFromResolver: Long = -1L
                try {
                    ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && nameIdx >= 0) {
                            nameFromResolver = cursor.getString(nameIdx)
                        }
                        // #UPLOAD-STREAM-UNIFY: размер из SIZE (раньше был tempFile.length());
                        // -1 → UriStreamRequestBody уйдёт chunked transfer-encoding.
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeFromResolver = cursor.getLong(sizeIdx)
                        }
                    }
                } catch (_: Exception) { }
                val mimeFromResolver = ctx.contentResolver.getType(uri)
                val rawName = nameFromResolver
                    ?: uri.lastPathSegment?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                    ?: "file"
                val displayName = rawName.replace(Regex("[^a-zA-Z0-9._\\- а-яА-ЯёЁ()\\[\\]]"), "_")
                    .ifBlank { "file_${System.currentTimeMillis()}" }
                val isImage = mimeFromResolver?.startsWith("image/") == true
                newFiles += PendingCommentFile(
                    id = nextPendingCommentFileId(),
                    uri = uri,
                    displayName = displayName,
                    sizeBytes = sizeFromResolver,
                    mime = mimeFromResolver,
                    isImage = isImage,
                )
            } catch (e: Exception) {
                AppLog.e("PostDetail", "comment filePicker: read metadata error for $uri", e)
            }
        }
        if (newFiles.isNotEmpty()) {
            // VK wall.createComment принимает до 10 attachments. Лимит — 10 суммарно.
            pendingCommentFiles = (pendingCommentFiles + newFiles).take(10)
            AppLog.i("PostDetail", "comment filePicker: added ${newFiles.size} files, total=${pendingCommentFiles.size}")
        }
    }
    // #ATTACH-UNIFY (P0.2): камера в комментариях — TakePicture + FileProvider,
    // паттерн 1:1 из ChatDetailScreen:1204 (раньше пункт «Фото с камеры» был
    // dead: showCamera=true по дефолту, onCamera={} не передан). Снимок идёт в
    // общий pendingCommentPhotos (превью + отправка через uploadPhotoForComment).
    // rememberSaveable + Saver — переживает process death (Fix #126 чата).
    var cameraImageUri by rememberSaveable(stateSaver = CameraUriSaver) { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { ok ->
        val uri = cameraImageUri
        cameraImageUri = null
        if (!ok || uri == null) return@rememberLauncherForActivityResult
        pendingCommentPhotos = (pendingCommentPhotos + PendingPhoto(nextPendingPhotoId(), uri)).take(10)
        AppLog.i("PostDetail", "camera photo added to pendingCommentPhotos (preview)")
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val uri = createCameraImageUri(ctx)
            if (uri != null) {
                cameraImageUri = uri
                cameraLauncher.launch(uri)
            } else {
                AppLog.w("PostDetail", "createCameraImageUri returned null")
            }
        } else {
            AppLog.w("PostDetail", "CAMERA permission denied")
        }
    }
    // Pull-to-refresh + пагинация комментариев.
    var isRefreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    // #POST-DETAIL-SCROLL: rememberSaveable + LazyListState.Saver — позиция
    // скролла переживает навигацию к Community и возврат. По образцу FeedScreen
    // (Fix #51-B). Дополнительно PostDetailScrollHolder — backup-механизм
    // (singleton, переживает пересоздание composition).
    var postDetailReloadKey by remember { mutableIntStateOf(0) }
    val listState = rememberSaveable(postDetailReloadKey, saver = LazyListState.Saver) {
        LazyListState()
    }
    var scrollRestored by remember { mutableStateOf(false) }

    // #POST-DETAIL-SCROLL: сохранение позиции ПЕРЕД уходом с экрана.
    fun saveScrollPosition() {
        val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
        PostDetailScrollHolder.position = if (first != null) {
            ScrollPosition(first.index, first.offset)
        } else {
            ScrollPosition(0, 0)
        }
    }
    val onVideoClickSavePos: (Video) -> Unit = { v -> saveScrollPosition(); onVideoClick(v) }
    val onGroupClickSavePos: (Long) -> Unit = { g -> saveScrollPosition(); onGroupClick(g) }
    // Полноэкранный просмотр фото из поста.
    val photoViewerState = remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    // PHOTO-SHARE-WIRE: URL для ShareToChatSheet — открывается из пункта «Отправить»
    // в «⋮»-меню PhotoViewer. null → sheet закрыт. Переиспользуется обоими
    // PhotoViewer callsites ниже (основной пост + ветка комментариев).
    var shareToChatUrl by remember { mutableStateOf<String?>(null) }
    // Диалог репоста.
    var showRepostDialog by remember { mutableStateOf(false) }

    // Fix #233 (Q&A Bug B): дозагрузка поста + комментарии в одном эффекте.
    // Если post — stub (text пустой и нет attachments) ИЛИ null — сначала
    // wallGetById подтягивает полный пост + группы, затем грузим комментарии.
    // Ранее stub post (из Ответов/Уведомлений) показывался пустым: нет хедера,
    // нет тела, нет лайков — только список комментариев под ним.
    LaunchedEffect(ownerId, postId) {
        val current = post
        val isStub = current == null ||
            (current.text.isBlank() && current.attachments.isNullOrEmpty())
        // FIX-BOOKMARKS-COMMENTS: accessKey из route (Bookmarks flow) имеет
        // приоритет; fallback на holderPost.accessKey (Feed/Profile/etc.
        // кладут полный Post с accessKey из API в PostHolder.last).
        val effectiveAccessKey: String? = accessKey ?: current?.accessKey
        var p = current
        if (isStub) {
            try {
                val result = app.apiClient.wallGetByIdWithAccessKey(
                    listOf(Triple(ownerId, postId, effectiveAccessKey))
                )
                val fetched = result.posts.firstOrNull { it.ownerId == ownerId && it.id == postId }
                if (fetched != null) {
                    fetchedPost = fetched
                    PostHolder.last = fetched
                    if (result.groups.isNotEmpty()) {
                        groups = result.groups
                        PostHolder.lastGroups = result.groups
                    }
                    isLiked = fetched.likes?.userLikes == 1
                    likeCount = fetched.likes?.count ?: 0
                    p = fetched
                }
            } catch (e: Exception) {
                AppLog.e("PostDetail", "fetch post via wallGetById error", e)
            }
        }
        if (p == null) return@LaunchedEffect
        scope.launch {
            loadingComments = true
            try {
                val result = app.apiClient.wallGetComments(p.ownerId, p.id, count = 50)
                comments = result.comments
                profiles = result.profiles
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Fix #252: корректная отмена (пользователь ушёл со экрана)
                throw e
            } catch (e: Exception) {
                AppLog.e("PostDetail", "load comments error", e)
            } finally {
                loadingComments = false
            }
        }
    }

    // §42.4 #PUSH-DEEPLINK: скролл к целевому комментарию после загрузки.
    //
    // Сценарий: пользователь тапнул по push-уведомлению «ответ на комментарий»
    // или «новый комментарий на посте». SovaNavHost перед nav.navigate(PostDetail)
    // положил commentId в PostDetailTarget. Здесь мы:
    //   1. Ждём пока comments загрузятся (loadingComments=false && comments не пуст).
    //   2. Ищем commentId среди top-level комментариев (allComments).
    //   3. Если не нашли — ищем в thread.items каждого top-level комментария
    //      (ответ на ответ) → разворачиваем ветку (expandedReplies) и скроллим
    //      к родительскому top-level комментарию.
    //   4. Сбрасываем PostDetailTarget.commentId (одноразовое действие).
    //
    // Индекс в LazyColumn = 2 (пост-хедер + «Комментарии» заголовок) + индекс
    // в allComments. См. структуру LazyColumn выше (item пост, item заголовок,
    // items(comments)).
    LaunchedEffect(comments, localComments, loadingComments) {
        val targetCommentId = PostDetailTarget.commentId ?: return@LaunchedEffect
        if (targetCommentId == 0L) return@LaunchedEffect
        // Ждём загрузки комментариев.
        if (loadingComments && comments.isEmpty() && localComments.isEmpty()) return@LaunchedEffect

        // Та же дедупликация что и в LazyColumn (см. allComments выше).
        val seenIds = HashSet<Long>()
        val allComments = (localComments + comments).filter { seenIds.add(it.id) }

        // 1. Ищем среди top-level.
        val topLevelIdx = allComments.indexOfFirst { it.id == targetCommentId }
        if (topLevelIdx >= 0) {
            // 2 (пост + заголовок «Комментарии») + индекс комментария.
            val lazyIdx = 2 + topLevelIdx
            AppLog.i("PostDetail", "DEEPLINK scroll to comment $targetCommentId (top-level idx=$topLevelIdx, lazyIdx=$lazyIdx)")
            listState.animateScrollToItem(lazyIdx)
            PostDetailTarget.commentId = null
            return@LaunchedEffect
        }

        // 2. Ищем в thread.items (ответ на ответ) — разворачиваем ветку.
        for (top in allComments) {
            val thread = top.thread?.items ?: continue
            if (thread.any { it.id == targetCommentId }) {
                // Разворачиваем ветку родителя, чтобы ответ стал виден.
                if (top.id !in expandedReplies) {
                    expandedReplies = expandedReplies + top.id
                }
                val parentIdx = allComments.indexOf(top)
                val lazyIdx = 2 + parentIdx
                AppLog.i("PostDetail", "DEEPLINK scroll to thread reply $targetCommentId (parent top-level idx=$parentIdx, lazyIdx=$lazyIdx)")
                // Небольшая задержка чтобы развёрнутая ветка отрисовалась.
                kotlinx.coroutines.delay(150)
                listState.animateScrollToItem(lazyIdx)
                PostDetailTarget.commentId = null
                return@LaunchedEffect
            }
        }

        // 3. Не нашли (комментарий за пределами первой страницы или удалён) —
        //    активный «догон»: подгружаем следующие страницы, пока не найдём
        //    target или не достигнем конца (#NOTIF-COMMENT-GO-TO). Раньше target
        //    просто висел, а пагинация срабатывала только по ручному скроллу →
        //    «клик по уведомлению не скроллит к комментарию».
        if (targetCommentId != 0L) {
            val endReachedNow = endReached
            val loadingMoreNow = loadingMore
            if (!endReachedNow && !loadingMoreNow) {
                val offset = comments.size
                val result = try {
                    app.apiClient.wallGetComments(
                        post?.ownerId ?: 0L, post?.id ?: 0L,
                        count = 30, offset = offset,
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("PostDetail", "DEEPLINK: load-more for target $targetCommentId failed: ${e.message}")
                    null
                }
                if (result != null && result.comments.isNotEmpty()) {
                    comments = comments + result.comments
                    profiles += result.profiles
                    // Комментарий может быть в новой порции — эффект перезапустится
                    // по изменению comments и найдет его на следующем проходе.
                    AppLog.i("PostDetail", "DEEPLINK: target $targetCommentId not in loaded, fetched +${result.comments.size} (offset=$offset) — will re-check")
                } else {
                    endReached = true
                    AppLog.w("PostDetail", "DEEPLINK: target comment $targetCommentId not found after fetch (endReached)")
                    PostDetailTarget.commentId = null
                }
                return@LaunchedEffect
            }
        }
        AppLog.w("PostDetail", "DEEPLINK: target comment $targetCommentId not found in ${allComments.size} comments (maybe paginated out)")
    }

    // Пагинация: подгружаем ещё при скролле вниз.
    LaunchedEffect(listState) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isEmpty()) return@snapshotFlow false
            val lastVisible = layoutInfo.visibleItemsInfo.last().index
            val totalItems = layoutInfo.totalItemsCount
            lastVisible >= totalItems - 3
        }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                if (post == null || endReached || loadingMore) return@collect
                scope.launch {
                    loadingMore = true
                    try {
                        // Fix #233 (P1-7): pagination offset = только comments.size,
                        // БЕЗ localComments.size. localComments — это optimistic
                        // комментарии, которые уже отображены, но НЕ учтены на
                        // сервере. Сервер возвращает комментарии по offset от
                        // начала списка — localComments не смещают server offset.
                        // Раньше offset = comments.size + localComments.size →
                        // пропускали N реальных комментариев после optimistic send.
                        val offset = comments.size
                        val result = app.apiClient.wallGetComments(
                            post.ownerId, post.id,
                            count = 30, offset = offset,
                        )
                        if (result.comments.isEmpty()) {
                            endReached = true
                        } else {
                            comments = comments + result.comments
                            profiles += result.profiles
                            // Fix #233 (P1-7): если сервер вернул комментарии,
                            // которые уже есть в localComments (по server ID после
                            // замены optimisticId → serverCommentId) — удаляем
                            // их из localComments чтобы избежать дублирования.
                            val serverIds = result.comments.map { it.id }.toHashSet()
                            if (localComments.any { it.id in serverIds }) {
                                localComments = localComments.filterNot { it.id in serverIds }
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        // Fix #252: корректная отмена (пользователь ушёл со экрана)
                        throw e
                    } catch (e: Exception) {
                        AppLog.e("PostDetail", "load more comments error", e)
                    } finally {
                        loadingMore = false
                    }
                }
            }
    }

    // #POST-DETAIL-SCROLL: continuous save — сохраняем позицию в holder при
    // каждом изменении скролла (после восстановления). По образцу FeedScreen.
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            if (first != null) first.index to first.offset else null
        }
            .distinctUntilChanged()
            .collect { pair ->
                if (pair != null && scrollRestored) {
                    PostDetailScrollHolder.position = ScrollPosition(pair.first, pair.second)
                }
            }
    }

    // #POST-DETAIL-SCROLL: restore — при возврате на PostDetail (trigger =
    // StoriesHolder.dirtyKey, SovaNavHost вызывает markDirty на возврате).
    val restoreKey by StoriesHolder.dirtyKey.collectAsState()
    LaunchedEffect(restoreKey) {
        if (PostDetailScrollHolder.position.index > 0) {
            scrollRestored = false
        }
    }
    LaunchedEffect(postDetailReloadKey, comments.isNotEmpty() || post != null, restoreKey) {
        if (PostDetailScrollHolder.position.index > 0) {
            // #FEED-SCROLL-OFFSET-SIGN: visibleItemsInfo.offset и scrollToItem
            // scrollOffset имеют противоположные знаки — negate при restore.
            // См. подробный комментарий в FeedScreen.kt.
            listState.scrollToItem(
                PostDetailScrollHolder.position.index,
                -PostDetailScrollHolder.position.offset,
            )
            AppLog.d("PostDetail", "Scroll restored to index=${PostDetailScrollHolder.position.index} " +
                "offset=${PostDetailScrollHolder.position.offset} (restoreKey=$restoreKey)")
        }
        scrollRestored = true
    }

    // Лайки на постах.
    fun toggleLike() {
        if (post == null) return
        scope.launch {
            try {
                if (isLiked) {
                    app.apiClient.likesDelete(
                        type = "post",
                        ownerId = post.ownerId,
                        itemId = post.id,
                    )
                    isLiked = false
                    likeCount = maxOf(0, likeCount - 1)
                } else {
                    app.apiClient.likesAdd(
                        type = "post",
                        ownerId = post.ownerId,
                        itemId = post.id,
                    )
                    isLiked = true
                    likeCount += 1
                }
            } catch (e: Exception) {
                AppLog.e("PostDetail", "toggle like error", e)
            }
        }
    }

    // Pull-to-refresh.
    fun doRefresh() {
        if (post == null) return
        scope.launch {
            isRefreshing = true
            try {
                val result = app.apiClient.wallGetComments(post.ownerId, post.id, count = 50)
                comments = result.comments
                profiles = result.profiles
            } catch (e: Exception) {
                AppLog.e("PostDetail", "refresh error", e)
            } finally {
                isRefreshing = false
            }
        }
    }

    if (post == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Пост не найден")
        }
        return
    }

    // Полноэкранный просмотр фото.
    val state = photoViewerState.value
    if (state != null) {
        val (photos, startIndex) = state
        // PHOTO-SHARE-WIRE: wired onShare/onSendToChat (раньше были default {}).
        PhotoViewer(
            photos = photos,
            initial = startIndex,
            onDismiss = { photoViewerState.value = null },
            onShare = { url -> re.pinok.ui.components.shareUrl(ctx, url) },
            onSendToChat = { url -> shareToChatUrl = url },
        )
        // PHOTO-SHARE-WIRE: ShareToChatSheet для «Отправить» — рендерим в этом же
        // блоке (после PhotoViewer, но до `return`) чтобы sheet был виден поверх
        // просмотрщика. ctx/LocalContext.current доступен в scope функции.
        shareToChatUrl?.let { url ->
            ShareToChatSheet(
                sharedText = url,
                sharedStreamUri = null,
                sharedMimeType = null,
                onDismiss = { shareToChatUrl = null },
                onSuccess = { shareToChatUrl = null },
            )
        }
        return
    }

    // ShareSheet: расширенный диалог «Поделиться».
    if (showRepostDialog) {
        ShareSheet(
            post = post,
            onDismiss = { showRepostDialog = false },
            onSuccess = {
                showRepostDialog = false
                doRefresh()
            },
        )
        return
    }

    // P0.46-share-comment: ShareSheet для комментария (wall_reply attachment).
    // Comment не имеет ownerId — используем post.ownerId (владелец стены).
    // Формат attachment: wall_reply{post.ownerId}_{comment.id}
    val sComment = sharingComment
    if (sComment != null) {
        ShareSheet(
            attachments = listOf("wall_reply${post.ownerId}_${sComment.id}"),
            onDismiss = { sharingComment = null },
            onSuccess = { sharingComment = null },
        )
        return
    }

    // Определяем фото автора поста из профилей/групп.
    val authorAvatarUrl: String? = if (post.fromId > 0) {
        profiles[post.fromId]?.photo100
    } else {
        groups[-post.fromId]?.photo100
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Пост") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                        )
                    }
                },
            )
        },
        content = { paddingValues ->
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = ::doRefresh,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    state = listState,
                ) {
                    // --- Пост ---
                    // #POSTCARD-REFACTOR (этап 3e): единый PostCard вместо inline-
                    // вёрстки (автор + текст + вложения + action bar). stub-логика,
                    // поиск поста и комментарии не затронуты.
                    item {
                        val authorIsGroup = post.fromId < 0
                        val authorName = if (authorIsGroup) {
                            groups[-post.fromId]?.name ?: "Сообщество"
                        } else {
                            profiles[post.fromId]?.fullName ?: ""
                        }
                        val group = if (authorIsGroup) groups[-post.fromId] else null
                        UnifiedPostCard(
                            post = post,
                            authorName = authorName,
                            authorPhoto = authorAvatarUrl,
                            authorIsGroup = authorIsGroup,
                            signerName = post.signerId?.let { sid -> profiles[sid]?.let { p -> "от ${p.firstName} ${p.lastName}" } },
                            showFullDate = true,
                            verified = group?.verified == 1,
                            // #POST-DETAIL-SCROLL: тап по автору → экран сообщества
                            // (для fromId < 0); для пользователя клика нет.
                            onAuthorClick = { if (authorIsGroup) onGroupClickSavePos(-post.fromId) },
                            onVideoClick = onVideoClickSavePos,
                            onPhotoClick = { urls, idx -> photoViewerState.value = urls to idx },
                            onLikeToggle = { toggleLike() },
                            likesOverride = isLiked to likeCount,
                            onCommentClick = {},
                            onRepostClick = { showRepostDialog = true },
                            showPinnedBadge = false,
                            showAdBadge = false,
                            textMaxLines = Int.MAX_VALUE,
                            carouselEnabled = carouselEnabled,
                            showViews = true,
                            myUserId = currentUserId,
                            // #PLAYLIST-OPEN-NOT-PLAY: проброс колбэка плейлиста.
                            onOpenPlaylist = onOpenPlaylist,
                        )
                    }

                    // --- Комментарии ---
                    item {
                        Text(
                            text = "Комментарии (${post.comments?.count ?: 0})",
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    // Список комментариев.
                    if (comments.isEmpty() && localComments.isEmpty() && !loadingComments) {
                        item {
                            Text(
                                "Пост ещё не прокомментирован.",
                                modifier = Modifier.padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Fix #231: дедупликация по ID. wall.getComments может вернуть
                    // один и тот же комментарий дважды (thread-ответ дублирует
                    // родителя, или пагинация вернула пересекающиеся окна).
                    // localComments (оптимистично добавленные) тоже могут совпасть
                    // с freshly-fetched comments после reload. Без дедупликации
                    // LazyColumn крашит: "Key N was already used".
                    // NB: plain Kotlin (без remember) — мы внутри LazyListScope,
                    // это не @Composable-контекст, remember тут нельзя.
                    val seenIds = HashSet<Long>()
                    val allComments = (localComments + comments).filter { seenIds.add(it.id) }
                    // Fix #237: индекс по id — чтобы в CommentItem показать
                    // цитату-родителя (кого комментируют), а не просто «→ Имя».
                    val commentsById: Map<Long, Comment> = allComments.associateBy { it.id }

                    items(allComments, key = { it.id }) { comment ->
                        CommentItem(
                            comment = comment,
                            profiles = profiles,
                            // Fix #237: родительский комментарий (на который ответили),
                            // если он есть в загруженной выборке. null — VK не вернул
                            // родителя (например, он за пределами страницы) → покажем
                            // только имя автора.
                            parentComment = comment.replyToComment?.let { commentsById[it] },
                            // Fix #209: кнопка «Ответить» внутри комментария.
                            onReply = {
                                replyingToComment = comment
                                // P0.46-comments-reply: VK web паттерн — при reply в начало
                                // message вставляется mention-префикс [id<uid>|<firstName>], .
                                // VK API не имеет reply_to_user_id — сервер выводит его из
                                // from_id родительского комментария, но mention даёт UI-подсказку
                                // (показывается как кликабельная ссылка на пользователя).
                                // Формат: [id{fromId}|{firstName}], (с запятой и пробелом).
                                val replyAuthor = profiles[comment.fromId]
                                val replyFirstName = replyAuthor?.firstName?.takeIf { it.isNotBlank() }
                                    ?: replyAuthor?.fullName?.takeIf { it.isNotBlank() }
                                    ?: "Пользователь"
                                val mentionPrefix = if (comment.fromId > 0L) {
                                    "[id${comment.fromId}|$replyFirstName], "
                                } else {
                                    // Group comment → mention via club{abs(id)}
                                    "[club${-comment.fromId}|$replyFirstName], "
                                }
                                inputText = mentionPrefix
                                // Фокус на поле ввода — пользователь сразу печатает ответ.
                            },
                            // Fix #237: клик по видео/фото в комментарии открывает
                            // просмотрщик. Переиспользуем photoViewerState поста.
                            // #POST-DETAIL-SCROLL: сохраняем позицию перед уходом.
                            onVideoClick = onVideoClickSavePos,
                            onPhotoClick = { urls, idx ->
                                photoViewerState.value = urls to idx
                            },
                            // Fix #237: ownerId стены — для likes.add/delete type=comment.
                            postOwnerId = post.ownerId,
                            // §37.12 #328: развёртывание ветки ответов.
                            isExpanded = comment.id in expandedReplies,
                            isLoadingReplies = loadingThreadFor == comment.id,
                            extraReplies = threadReplies[comment.id] ?: emptyList(),
                            onExpandThread = {
                                if (comment.id in expandedReplies) {
                                    // Сворачиваем.
                                    expandedReplies = expandedReplies - comment.id
                                } else {
                                    // Разворачиваем.
                                    expandedReplies = expandedReplies + comment.id
                                    // Если preview из thread.items не покрывает весь count —
                                    // догружаем через wall.getComments(comment_id=...).
                                    val previewCount = comment.thread?.items?.size ?: 0
                                    val totalCount = comment.thread?.count ?: 0
                                    if (previewCount < totalCount) {
                                        loadingThreadFor = comment.id
                                        scope.launch {
                                            try {
                                                val r = app.apiClient.wallGetComments(
                                                    ownerId = post.ownerId,
                                                    postId = post.id,
                                                    count = 100,
                                                    commentId = comment.id,
                                                )
                                                // Мержим профили авторов ответов.
                                                profiles = profiles + r.profiles
                                                threadReplies = threadReplies + (comment.id to r.comments)
                                            } catch (e: Exception) {
                                                AppLog.e("PostDetailScreen", "fetch thread replies error", e)
                                            } finally {
                                                loadingThreadFor = null
                                            }
                                        }
                                    }
                                }
                            },
                            // #COMMENT-EDIT: «свои» комментарии получают
                            // контекст-меню (⋮) с «Редактировать»/«Удалить».
                            currentUserId = currentUserId,
                            onEditComment = { c ->
                                editingComment = c
                                editText = c.text
                            },
                            onDeleteComment = { c ->
                                deletingComment = c
                            },
                            // P0.46-share-comment: поделиться комментарием.
                            onShareComment = { c ->
                                sharingComment = c
                            },
                            // FIX-B: проброс onUserClick для имени автора комментария.
                            onUserClick = onUserClick,
                        )
                    }

                    // Индикатор загрузки.
                    if (loadingComments || loadingMore) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    // Небольшой отступ перед полем ввода (bottomBar).
                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        },
        bottomBar = {
            Column {
                // Превью прикреплённого файла.
                if (attachedFileName != null) {
                    val fileName = attachedFileName
                    if (fileName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.AttachFile, null, modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = fileName, style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f))
                            IconButton(onClick = { attachedFileName = null; attachmentString = null },
                                modifier = Modifier.size(20.dp)) {
                                Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            }
                        }
                    }
                }
                // Fix #209: превью комментария, на который отвечаем (reply-режим).
                // Показывает имя автора + первые 60 символов текста + кнопку ✕ для отмены.
                val replyTarget = replyingToComment
                if (replyTarget != null) {
                    val replyAuthor = profiles[replyTarget.fromId]
                    val replyAuthorName = replyAuthor?.fullName ?: "Неизвестный"
                    val replyAuthorAvatar = replyAuthor?.photo100
                    val replyPreviewText = replyTarget.text.take(60).ifBlank { "(вложение)" }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Fix #237: аватар автора комментария, на который отвечаем —
                        // нагляднее, чем просто иконка Reply. Пользователь сразу видит
                        // ЧЕЙ это комментарий.
                        AsyncImage(
                            model = replyAuthorAvatar,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape),
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            Icons.AutoMirrored.Outlined.Reply,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ответ $replyAuthorName",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = replyPreviewText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { replyingToComment = null },
                            modifier = Modifier.size(20.dp),
                        ) {
                            Text(
                                "✕",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            // Fix #237: бары вложений (фото/файлы) и emoji-панель — ВЫШЕ поля
            // ввода, как в чате. Раньше PendingPhotosBar был внутри Row с
            // fillMaxWidth() → OutlinedTextField получал 0 ширины при выборе фото.
            if (pendingCommentPhotos.isNotEmpty()) {
                PendingPhotosBar(
                    photos = pendingCommentPhotos,
                    onRemove = { idx ->
                        pendingCommentPhotos = pendingCommentPhotos.toMutableList().also { it.removeAt(idx) }
                    },
                    onPreview = { idx -> previewPhotoIndex = idx },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Fix #237 (multi-file): бар выбранных файлов (до 10).
            if (pendingCommentFiles.isNotEmpty()) {
                CommentFilesBar(
                    files = pendingCommentFiles,
                    onRemove = { idx ->
                        pendingCommentFiles = pendingCommentFiles.toMutableList().also { it.removeAt(idx) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // #EMOJI-STICKER-ALL-COMMENTS: shared пикчер эмодзи+стикеров (из ChatDetailScreen).
            // Заменил EmojiGridPanel — теперь и эмодзи, и стикеры через wall.createComment(sticker_id).
            // Загрузка паков стикеров — ленивая, при первом открытии панели.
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
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLog.e("PostDetail", "loadStickers error", e)
                    } finally {
                        stickerLoading = false
                    }
                }
            }
            // #EMOJI-STICKER-ALL-COMMENTS: отправка стикера как комментарий.
            // wall.createComment(sticker_id=...) — VK поддерживает. message="".
            // Стикер-комментарий тут же подтягивается через wall.getComment (с attachment).
            suspend fun sendStickerForComment(stickerId: Int) {
                var foundPack: re.pinok.data.model.StickerPack? = null
                for (pack in stickerPacks) {
                    if (pack.stickers?.any { it.stickerId == stickerId } == true) {
                        foundPack = pack; break
                    }
                }
                val isPurchased = foundPack?.purchased != false
                if (!isPurchased) {
                    Toast.makeText(ctx, "Платный стикер — купите пак в VK, чтобы отправить", Toast.LENGTH_LONG).show()
                    return
                }
                val replyToCommentId = replyingToComment?.id
                val p = post // #WARN-ELVIS-POST 2026-12-16 убран избыточный elvis (post smart-cast non-null после `if (post == null) return` @666)
                val serverCommentId = app.apiClient.wallCreateComment(
                    ownerId = p.ownerId,
                    postId = p.id,
                    message = "",
                    stickerId = stickerId.toLong(),
                    replyToComment = replyToCommentId,
                )
                if (serverCommentId > 0) {
                    // P0.46-comments-display: тянем реальный объект (с sticker attachment).
                    val fetched = app.apiClient.wallGetComment(
                        ownerId = p.ownerId,
                        commentId = serverCommentId,
                    )
                    if (fetched.comments.isNotEmpty()) {
                        val realComment = fetched.comments.first()
                        profiles = (profiles + fetched.profiles)
                        val parentStack = realComment.replyToComment
                            ?: realComment.parentsStack?.firstOrNull()
                        if (parentStack != null && parentStack > 0L) {
                            val existing = threadReplies[parentStack].orEmpty()
                            threadReplies = threadReplies.toMutableMap().apply {
                                put(parentStack, existing + realComment)
                            }
                        } else {
                            localComments = localComments + realComment
                        }
                        val currentPost = fetchedPost ?: holderPost
                        if (currentPost != null) {
                            fetchedPost = currentPost.copy(comments = currentPost.comments?.copy(
                                count = (currentPost.comments?.count ?: 0) + 1,
                            ))
                        }
                    }
                    inputText = ""
                    replyingToComment = null
                    showEmojiPanel = false
                } else {
                    Toast.makeText(ctx, "Не удалось отправить стикер", Toast.LENGTH_SHORT).show()
                }
            }
            // Панель эмодзи+стикеров над полем ввода.
            if (showEmojiPanel) {
                re.pinok.ui.components.EmojiStickerPanel(
                    tab = emojiStickerTab,
                    onTabChange = { newTab ->
                        emojiStickerTab = newTab
                    },
                    emojis = re.pinok.ui.components.EMOJI_LIST,
                    emojiOnClick = { emoji -> inputText += emoji },
                    stickerPacks = stickerPacks,
                    stickerLoading = stickerLoading,
                    selectedStickerPack = selectedStickerPack,
                    onSelectStickerPack = { selectedStickerPack = it },
                    onStickerClick = { stickerId ->
                        scope.launch {
                            sending = true
                            try {
                                sendStickerForComment(stickerId)
                            } catch (e: Exception) {
                                AppLog.e("PostDetail", "sendSticker error", e)
                                Toast.makeText(ctx, "Не удалось отправить стикер", Toast.LENGTH_SHORT).show()
                            } finally {
                                sending = false
                            }
                        }
                    },
                    onDismiss = { showEmojiPanel = false },
                )
            }
            // Поле ввода комментария.
            // P0.39-IME-UNIFY: windowInsetsPadding(ime.union(navbar)) — самоуправление.
            // IME закрыт → padding = navbar. IME открыт → padding = ime (включает navbar).
            // Раньше .imePadding() давал двойной подъём с NavHost.imePadding (теперь убран).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Кнопка вложения.
                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        enabled = !sending && !uploading,
                    ) {
                        if (uploading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.AttachFile, contentDescription = "Прикрепить")
                        }
                    }
                    // Единое меню «Прикрепить» — тот же компонент, что в чате
                    // и при создании поста. Подарки недоступны в комментариях
                    // (gifts.send работает только для личных сообщений).
                    UnifiedAttachMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                        onPhoto = {
                            // Fix #234 (multi-photo preview): мульти-выбор до 10 фото.
                            commentMultiPhotoLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        // #ATTACH-UNIFY (P0.2): камера честно прокинута (был dead-пункт).
                        onCamera = {
                            val permission = Manifest.permission.CAMERA
                            if (ContextCompat.checkSelfPermission(ctx, permission) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                val uri = createCameraImageUri(ctx)
                                if (uri != null) {
                                    cameraImageUri = uri
                                    cameraLauncher.launch(uri)
                                }
                            } else {
                                cameraPermissionLauncher.launch(permission)
                            }
                        },
                        // #ATTACH-UNIFY (P1.5): фото/файл «Из VK» — табы пикера.
                        showPhotoFromVk = true,
                        onPhotoFromVk = {
                            attachmentPickerTab = AttachmentPickerTab.Photos
                            showAttachmentPicker = true
                        },
                        onVideo = {
                            attachmentPickerTab = AttachmentPickerTab.Video
                            showAttachmentPicker = true
                        },
                        onAudio = {
                            attachmentPickerTab = AttachmentPickerTab.Music
                            showAttachmentPicker = true
                        },
                        onFile = {
                            commentMultiFileLauncher.launch(arrayOf("*/*"))
                        },
                        showFileFromVk = true,
                        onFileFromVk = {
                            attachmentPickerTab = AttachmentPickerTab.Docs
                            showAttachmentPicker = true
                        },
                        // Подарки в комментариях не поддерживаются VK API.
                        showGift = false,
                    )
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Комментарий...") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                // Fix #237 (emoji): кнопка переключения emoji-панели.
                IconButton(onClick = { showEmojiPanel = !showEmojiPanel }) {
                    Icon(
                        Icons.Outlined.EmojiEmotions,
                        contentDescription = "Эмодзи",
                        tint = if (showEmojiPanel) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = {
                    val textToSend = inputText.trim()
                    val photosToSend = pendingCommentPhotos
                    val filesToSend = pendingCommentFiles
                    val hasContent = textToSend.isNotBlank() || attachedFileName != null ||
                        photosToSend.isNotEmpty() || filesToSend.isNotEmpty()
                    if (!hasContent || sending || uploading) return@IconButton
                    // Фиксируем attachmentToSend ДО очистки attachmentString.
                    val attachmentToSend = attachmentString
                    val replyToCommentId = replyingToComment?.id
                    val replyToUserId = replyingToComment?.fromId
                    // Прячем UI сразу — оптимистичный UX.
                    inputText = ""
                    attachedFileName = null
                    attachmentString = null
                    replyingToComment = null
                    pendingCommentPhotos = emptyList()
                    pendingCommentFiles = emptyList()
                    showEmojiPanel = false
                    scope.launch {
                        sending = true
                        try {
                            // Fix #234 (multi-photo preview): загружаем все выбранные
                            // фото через wall-photo pipeline (photos.getWallUploadServer
                            // → upload → saveWallPhoto). Каждое фото → "photo{ownerId}_{id}"
                            // строка, собираем через запятую.
                            val photoAttachments = mutableListOf<String>()
                            if (photosToSend.isNotEmpty()) {
                                uploading = true
                                for (p in photosToSend) {
                                    val uri = p.uri
                                    // #UPLOAD-STREAM-UNIFY: стриминг прямо из Uri —
                                    // копия в temp-файл и inFile.delete() больше не нужны.
                                    val att = app.apiClient.uploadPhotoForCommentUri(uri, "image/*")
                                    if (att != null) {
                                        photoAttachments += att
                                        AppLog.i("PostDetail", "comment photo uploaded: $att")
                                    }
                                }
                                uploading = false
                            }
                            // Fix #237 (multi-file): загружаем все выбранные файлы
                            // через docs.upload (uploadDocForCommentUri). Каждый файл →
                            // "doc{ownerId}_{id}" строка.
                            // #UPLOAD-STREAM-UNIFY: стриминг из Uri, temp-копий нет —
                            // finally-блок с pf.file.delete() удалён (удалять нечего).
                            val fileAttachments = mutableListOf<String>()
                            if (filesToSend.isNotEmpty()) {
                                uploading = true
                                for (pf in filesToSend) {
                                    try {
                                        val att = app.apiClient.uploadDocForCommentUri(
                                            pf.uri, pf.displayName, pf.mime, pf.sizeBytes)
                                        if (att != null) {
                                            fileAttachments += att
                                            AppLog.i("PostDetail", "comment file uploaded: $att")
                                        } else {
                                            AppLog.w("PostDetail", "comment file upload returned null: ${pf.displayName}")
                                        }
                                    } catch (fe: Exception) {
                                        AppLog.e("PostDetail", "comment file upload error: ${pf.displayName}", fe)
                                    }
                                }
                                uploading = false
                            }
                            // Совмещаем photo + file attachments с attachmentString
                            // (аудио/видео, выбранное через AttachmentPickerSheet).
                            val allAttachments = listOfNotNull(attachmentToSend) +
                                photoAttachments + fileAttachments
                            val attachmentsStr = allAttachments
                                .filter { it.isNotBlank() }
                                .joinToString(",")
                                .ifBlank { null }
                            // Fix #233 (P1-7): используем server-returned comment_id.
                            val currentUserId = app.tokenStorage.load()?.userId ?: 0L
                            val optimisticId = -System.currentTimeMillis()
                            localComments = localComments + Comment(
                                id = optimisticId,
                                fromId = currentUserId,
                                date = System.currentTimeMillis() / 1000,
                                text = when {
                                    textToSend.isNotBlank() -> textToSend
                                    photosToSend.isNotEmpty() -> "📷 ${photosToSend.size} фото"
                                    filesToSend.isNotEmpty() -> "📎 ${filesToSend.size} файл(ов)"
                                    else -> "📎 вложение"
                                },
                                // Fix #209: показываем reply-контекст в оптимистичном комментарии.
                                replyToUser = replyToUserId,
                                replyToComment = replyToCommentId,
                            )
                            val serverCommentId = app.apiClient.wallCreateComment(
                                ownerId = post.ownerId,
                                postId = post.id,
                                message = textToSend,
                                attachments = attachmentsStr,
                                replyToComment = replyToCommentId,
                            )
                            if (serverCommentId > 0L) {
                                // P0.46-comments-display: VK web паттерн — после createComment
                                // вызвать wall.getComment для полного объекта (с profiles/groups).
                                // Это даёт корректные can_edit/can_delete/likes/thread И сразу
                                // подтягивает профиль автора (имя/аватар) — раньше optimistic
                                // комментарий показывался без аватара/имени до ручного reload.
                                val fetched = app.apiClient.wallGetComment(
                                    ownerId = post.ownerId,
                                    commentId = serverCommentId,
                                )
                                if (fetched.comments.isNotEmpty()) {
                                    val realComment = fetched.comments.first()
                                    // Сливаем профили в локальный кеш.
                                    profiles = (profiles + fetched.profiles)
                                    // Заменяем optimistic на реальный объект (с replyToUser,
                                    // replyToComment, parents_stack, likes, can_edit, can_delete).
                                    localComments = localComments.map { c ->
                                        if (c.id == optimisticId) realComment else c
                                    }
                                    // Если это ответ (reply) с parents_stack — вставляем в ветку
                                    // родителя, а не в корень списка.
                                    val parentStack = realComment.replyToComment
                                        ?: realComment.parentsStack?.firstOrNull()
                                    if (parentStack != null && parentStack > 0L) {
                                        val existing = threadReplies[parentStack].orEmpty()
                                        threadReplies = threadReplies.toMutableMap().apply {
                                            // Удаляем optimistic из ветки (если был) и добавляем реальный.
                                            put(parentStack, (existing.filterNot { it.id == optimisticId } + realComment))
                                        }
                                        // Из корневого списка убираем (он теперь в ветке).
                                        localComments = localComments.filterNot { it.id == serverCommentId }
                                    }
                                    // Инкремент счётчика комментариев поста.
                                    // post это val (fetchedPost ?: holderPost) — обновляем
                                    // через fetchedPost, если он был задан; иначе holderPost
                                    // остаётся как есть (счётчик обновится при следующем reload).
                                    val currentPost = fetchedPost ?: holderPost
                                    if (currentPost != null) {
                                        fetchedPost = currentPost.copy(comments = currentPost.comments?.copy(
                                            count = (currentPost.comments?.count ?: 0) + 1,
                                        ))
                                    }
                                } else {
                                    // Fallback: wallGetComment не вернул данные — оставляем
                                    // optimistic с заменой ID (старое поведение).
                                    localComments = localComments.map { c ->
                                        if (c.id == optimisticId) c.copy(id = serverCommentId) else c
                                    }
                                }
                            } else {
                                // Fix #233 (P1-7): откатываем optimistic при ошибке.
                                localComments = localComments.filterNot { it.id == optimisticId }
                                AppLog.w("PostDetail", "wallCreateComment failed (serverCommentId=$serverCommentId) — optimistic comment rolled back (Fix #233)")
                                // Fix #234/#236: возвращаем фото/файлы в превью, чтобы юзер не терял выбор.
                                if (photosToSend.isNotEmpty() || filesToSend.isNotEmpty()) {
                                    pendingCommentPhotos = photosToSend
                                    pendingCommentFiles = filesToSend
                                    inputText = textToSend
                                }
                            }
                        } catch (e: Exception) {
                            AppLog.e("PostDetail", "send comment error", e)
                            // Fix #233 (P1-7): откатываем optimistic и при exception.
                            localComments = localComments.filterNot { it.id < 0L }
                            // Fix #234/#236: возвращаем фото/файлы в превью при exception.
                            if (photosToSend.isNotEmpty() || filesToSend.isNotEmpty()) {
                                pendingCommentPhotos = photosToSend
                                pendingCommentFiles = filesToSend
                                inputText = textToSend
                            }
                        } finally {
                            sending = false
                        }
                    }
                }) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Отправить",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            }
        },
    )

    // Индикатор отправки.
    if (sending) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
    }

    // #COMMENT-EDIT: диалог «Редактировать» своих комментариев.
    // TextField предзаполнен comment.text; подтверждение → wallEditComment →
    // при успехе обновляем текст в локальных списках (без перезагрузки).
    val editing = editingComment
    if (editing != null) {
        AlertDialog(
            onDismissRequest = {
                if (!editBusy) {
                    editingComment = null
                    editText = ""
                }
            },
            title = { Text("Редактировать комментарий") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { if (!editBusy) editText = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Текст комментария") },
                    enabled = !editBusy,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editBusy) return@TextButton
                        val target = editing
                        val newText = editText.trim()
                        if (newText.isBlank()) return@TextButton
                        val owner = post.ownerId
                        if (owner == 0L) return@TextButton
                        editBusy = true
                        scope.launch {
                            try {
                                val ok = app.apiClient.wallEditComment(
                                    ownerId = owner,
                                    commentId = target.id,
                                    message = newText,
                                )
                                if (ok) {
                                    // Обновляем текст во всех локальных списках
                                    // (комментарии + optimistic + ответы веток).
                                    comments = comments.map { c ->
                                        if (c.id == target.id) c.copy(text = newText) else c
                                    }
                                    localComments = localComments.map { c ->
                                        if (c.id == target.id) c.copy(text = newText) else c
                                    }
                                    threadReplies = threadReplies.mapValues { (_, reps) ->
                                        reps.map { c ->
                                            if (c.id == target.id) c.copy(text = newText) else c
                                        }
                                    }
                                    editingComment = null
                                    editText = ""
                                } else {
                                    android.widget.Toast.makeText(
                                        ctx,
                                        "Не удалось изменить комментарий",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } catch (e: Exception) {
                                AppLog.e("PostDetail", "edit comment error", e)
                                android.widget.Toast.makeText(
                                    ctx,
                                    "Ошибка изменения комментария",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } finally {
                                editBusy = false
                            }
                        }
                    },
                    enabled = !editBusy,
                ) {
                    Text(if (editBusy) "Сохраняю…" else "Сохранить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!editBusy) {
                            editingComment = null
                            editText = ""
                        }
                    },
                    enabled = !editBusy,
                ) {
                    Text("Отмена")
                }
            },
        )
    }

    // #COMMENT-EDIT: confirm-диалог «Удалить» своих комментариев.
    val deleting = deletingComment
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = {
                if (!deleteBusy) deletingComment = null
            },
            title = { Text("Удалить комментарий?") },
            text = { Text("Это действие нельзя отменить. Комментарий будет удалён без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (deleteBusy) return@TextButton
                        val target = deleting
                        val owner = post.ownerId
                        if (owner == 0L) return@TextButton
                        deleteBusy = true
                        scope.launch {
                            try {
                                val ok = app.apiClient.wallDeleteComment(
                                    ownerId = owner,
                                    commentId = target.id,
                                )
                                if (ok) {
                                    // Убираем из всех локальных списков.
                                    comments = comments.filterNot { it.id == target.id }
                                    localComments = localComments.filterNot { it.id == target.id }
                                    threadReplies = threadReplies.mapValues { (_, reps) ->
                                        reps.filterNot { it.id == target.id }
                                    }
                                    deletingComment = null
                                } else {
                                    android.widget.Toast.makeText(
                                        ctx,
                                        "Не удалось удалить комментарий",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } catch (e: Exception) {
                                AppLog.e("PostDetail", "delete comment error", e)
                                android.widget.Toast.makeText(
                                    ctx,
                                    "Ошибка удаления комментария",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } finally {
                                deleteBusy = false
                            }
                        }
                    },
                    enabled = !deleteBusy,
                ) {
                    Text(if (deleteBusy) "Удаляю…" else "Удалить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!deleteBusy) deletingComment = null },
                    enabled = !deleteBusy,
                ) {
                    Text("Отмена")
                }
            },
        )
    }

    // Единый пикер библиотеки VK — открывается при выборе соответствующего
    // пункта в UnifiedAttachMenu. Видео/аудио прикрепляются к комментарию как
    // "video{ownerId}_{id}" / "audio{ownerId}_{id}" (сборка через buildVkAttachment).
    // #ATTACH-UNIFY (P1.4): + табы «Фото»/«Документы» (attach без upload);
    // таб «Подарки» скрыт — gifts.send в комментариях недоступен (был dead-таб).
    val pvi = previewPhotoIndex
    if (pvi != null && pendingCommentPhotos.isNotEmpty()) {
        // PHOTO-SHARE-WIRE: wired onShare/onSendToChat (раньше были default {}).
        PhotoViewer(
            photos = pendingCommentPhotos.map { it.uri.toString() },
            initial = pvi.coerceIn(0, pendingCommentPhotos.lastIndex),
            onDismiss = { previewPhotoIndex = null },
            onShare = { url -> re.pinok.ui.components.shareUrl(ctx, url) },
            onSendToChat = { url -> shareToChatUrl = url },
        )
    }

    // PHOTO-SHARE-WIRE: ShareToChatSheet для «Отправить» из PhotoViewer
    // (переиспользуется state из первого callsite — previewPhotoIndex ветки).
    shareToChatUrl?.let { url ->
        ShareToChatSheet(
            sharedText = url,
            sharedStreamUri = null,
            sharedMimeType = null,
            onDismiss = { shareToChatUrl = null },
            onSuccess = { shareToChatUrl = null },
        )
    }
    if (showAttachmentPicker) {
        AttachmentPickerSheet(
            onDismiss = { showAttachmentPicker = false },
            initialTab = attachmentPickerTab,
            showGiftTab = false,
            showPhotoTab = true,
            showDocsTab = true,
            onPickAudio = { track ->
                // Формируем attachment-string для wall.createComment.
                val att = buildVkAttachment("audio", track.ownerId, track.id, track.accessKey)
                attachmentString = att
                attachedFileName = "Музыка: ${track.title}"
                showAttachmentPicker = false
            },
            onPickVideo = { video ->
                val att = buildVkAttachment("video", video.ownerId, video.id, video.accessKey)
                attachmentString = att
                attachedFileName = "Видео: ${video.title.ifBlank { "видео" }}"
                showAttachmentPicker = false
            },
            onPickPhotoAttachment = { att, _ ->  // _ = thumb (#COMPOSER-ATTACH-PREVIEW): превью тут не нужно, только attachment-строка
                attachmentString = att
                attachedFileName = "Фото из VK"
                showAttachmentPicker = false
            },
            onPickDocAttachment = { att, title ->
                attachmentString = att
                attachedFileName = "Документ: $title"
                showAttachmentPicker = false
            },
        )
    }
}

/**
 * Компонент для отображения отдельного комментария.
 * Fix #237: теперь рендерит вложения комментария (фото/видео/аудио/документ/
 * ссылка/голосовое) — раньше показывался только текст, вложения терялись.
 * Также добавлен лайк-счётчик и кнопка лайка (likes.add/delete type=comment),
 * чтобы комментарий имел те же функции, что и сообщение.
 */
@Composable
// P0.46-unify-comments: internal — переиспользуется другими экранами
// (FeedScreen, ClipInteractionsSheet, VideoPlayerScreen, AdminCommentsScreen).
// Один общий рендер комментария: аватар, имя, текст, вложения, лайк,
// long-press меню (Ответить/Редактировать/Удалить/Поделиться), ветка ответов.
internal fun CommentItem(
    comment: Comment,
    profiles: Map<Long, UserProfile>,
    // Fix #209: callback кнопки «Ответить».
    onReply: () -> Unit = {},
    // Fix #237: колбэки для вложений.
    onVideoClick: (Video) -> Unit = {},
    onPhotoClick: (List<String>, Int) -> Unit = { _, _ -> },
    // Fix #237: ownerId стены (для likes.add/delete type=comment).
    postOwnerId: Long = 0L,
    // Fix #237: родительский комментарий (на который ответили), если он
    // есть в загруженной выборке. Нужен для компактной цитаты над ответом,
    // чтобы было видно «кто кому отвечает», а не просто «→ Имя».
    parentComment: Comment? = null,
    // §37.12 #328: развёртывание ветки ответов под этим комментарием.
    isExpanded: Boolean = false,
    isLoadingReplies: Boolean = false,
    extraReplies: List<Comment> = emptyList(),
    onExpandThread: () -> Unit = {},
    // #COMMENT-EDIT: id текущего пользователя + колбэки редактирования/удаления
    // своих комментариев. Если от «своего» комментария — показываем ⋮-меню.
    currentUserId: Long = 0L,
    onEditComment: (Comment) -> Unit = {},
    onDeleteComment: (Comment) -> Unit = {},
    // P0.46-share-comment: поделиться комментарием (wall_reply{ownerId}_{commentId}).
    onShareComment: (Comment) -> Unit = {},
    // FIX-B: клик по имени автора комментария → навигация на профиль (UserProfile).
    // Аудит: имя автора было plain Text без .clickable — теперь TextButton.
    onUserClick: (Long) -> Unit = {},
    // #VIDEO-REPLIES (2026-11-23): принудительно показывать переключатель «ответы»
    // даже если VK не вернул comment.thread (video.getComments может не отдавать
    // thread у части комментариев). Известный count при этом может быть 0 —
    // колбэк onExpandThread сам догрузит ответы через getComments(comment_id).
    alwaysShowThreadToggle: Boolean = false,
) {
    val author = profiles[comment.fromId]
    val authorName = author?.fullName ?: "Неизвестный"
    val authorAvatar = author?.photo100
    val commentDate = Date(comment.date * 1000)
    val commentDateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(commentDate)
    // Fix #237: автор комментария-родителя (на который ответили).
    // reply_to_user — это uid автора родителя; parentComment — сам объект,
    // если он попал в выборку. Приоритет у parentComment.fromId, fallback на replyToUser.
    val parentAuthorId = parentComment?.fromId ?: comment.replyToUser
    val parentAuthorName = parentAuthorId?.let { profiles[it]?.fullName }
    // Fix #237: текст-превью родительского комментария (1 строка).
    val parentPreviewText = parentComment?.text?.take(80)
    // Fix #237: есть ли родитель вообще (reply на комментарий)?
    val hasReplyContext = comment.replyToComment != null || comment.replyToUser != null
    // Fix #237: счётчик ответов ВЕТКОЙ под этим комментарием (VK thread).
    val threadCount = comment.thread?.count ?: 0
    // Fix #237: локальный стейт лайка комментария.
    val scope = rememberCoroutineScope()
    val app = SovaApp.get()
    val ctx = LocalContext.current
    var isLiked by remember(comment.id) { mutableStateOf(comment.likes?.userLikes == 1) }
    var likeCount by remember(comment.id) { mutableStateOf(comment.likes?.count ?: 0) }
    var likeBusy by remember(comment.id) { mutableStateOf(false) }
    // #COMMENT-EDIT: меню «Редактировать/Удалить» для своих комментариев.
    // Показываем ⋮ только если комментарий принадлежит текущему пользователю
    // (comment.fromId == currentUserId) и id автора известен (currentUserId != 0).
    val isOwnComment = comment.fromId == currentUserId && currentUserId != 0L
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            // P0.46-comments-menu: long-press → показать контекстное меню (⋯).
            // VK web использует ⋮-кнопку (для desktop) или dropdown; PinoK Android
            // добавляет long-press как альтернативный триггер (стандартный Android
            // паттерн для контекстных меню). Long-press открывает ТОТ ЖЕ DropdownMenu,
            // что и ⋮-кнопка — пункты зависят от isOwnComment (can_edit/can_delete).
            .combinedClickable(
                onClick = {},
                onLongClick = { menuOpen = true },
            )
            // Fix #237: отступ слева для reply-комментариев — визуальная
            // вложенность, как в Telegram/VK. Плюс тонкая вертикальная
            // линия-connector слева, чтобы было видно «это ответ в ветке».
            .padding(
                start = if (hasReplyContext) 20.dp else 8.dp,
                end = 8.dp,
                top = 6.dp,
                bottom = 6.dp,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        // Fix #237: вертикальная линия-connector слева от аватара для
        // reply-комментариев — показывает принадлежность к ветке.
        if (hasReplyContext) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(32.dp)
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            )
        }
        // Аватар.
        AsyncImage(
            model = authorAvatar,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape),
            contentDescription = "Аватар",
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // FIX-B: имя автора — кликабельное (TextButton) → onUserClick(fromId) → UserProfile.
                // Раньше был plain Text без .clickable — нельзя было перейти в профиль автора.
                TextButton(
                    onClick = { onUserClick(comment.fromId) },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        text = authorName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // #PLATFORM-ICON (2026-11-17): иконка устройства автора комментария
                // (Android/iPhone/iPad/Computer) из last_seen.platform, fallback —
                // зелёная точка для online. Глобальная reusable PlatformDeviceIcon.
                if (author != null && (author.lastSeen?.platform != null || author.online == 1)) {
                    Spacer(Modifier.width(3.dp))
                    PlatformDeviceIcon(profile = author)
                }
                Text(
                    text = commentDateStr,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 8.dp),
                )
                if (isOwnComment) {
                    Spacer(modifier = Modifier.weight(1f))
                    // #COMMENT-EDIT: ⋮-меню «Редактировать/Удалить» для своих
                    // комментариев. Для чужих кнопка не выводится (но long-press
                    // на всём Row всё равно открывает меню — там только «Ответить»).
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Действия над комментарием",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            // P0.46-comments-menu: «Ответить» доступно для ВСЕХ
                            // комментариев (свой/чужой) — стандартный паттерн VK web.
                            DropdownMenuItem(
                                text = { Text("Ответить") },
                                onClick = {
                                    menuOpen = false
                                    onReply()
                                },
                            )
                            if (isOwnComment) {
                                DropdownMenuItem(
                                    text = { Text("Редактировать") },
                                    onClick = {
                                        menuOpen = false
                                        onEditComment(comment)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Удалить") },
                                    onClick = {
                                        menuOpen = false
                                        onDeleteComment(comment)
                                    },
                                )
                            }
                            // P0.46-share-comment: «Поделиться» — для ВСЕХ комментариев.
                            DropdownMenuItem(
                                text = { Text("Поделиться") },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onShareComment(comment)
                                },
                            )
                        }
                    }
                } else {
                    // P0.46-comments-menu: для чужих комментариев ⋮-кнопка не видна,
                    // но long-press на Row открывает меню с «Ответить» (через menuOpen).
                    // DropdownMenu привязан к невидимому Box-якорю (size 0dp).
                    Spacer(modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.size(0.dp)) {
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Ответить") },
                                onClick = {
                                    menuOpen = false
                                    onReply()
                                },
                            )
                            // P0.46-share-comment: «Поделиться» — для чужих тоже.
                            DropdownMenuItem(
                                text = { Text("Поделиться") },
                                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onShareComment(comment)
                                },
                            )
                        }
                    }
                }
            }

            // Fix #237: контекст ответа — компактная quote-bar «Ответ для [Имя]:
            // превью текста», если это reply на другой комментарий. Раньше было
            // просто «→ Имя» — было не понятно, что это значит и на какой
            // комментарий отвечают. Теперь: иконка Reply + «Ответ для Имя» +
            // (если родитель в выборке) превью его текста одной строкой.
            if (hasReplyContext && parentAuthorName != null) {
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        buildAnnotatedString {
                            append("Ответ для ")
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                append(parentAuthorName)
                            }
                            if (!parentPreviewText.isNullOrBlank()) {
                                append(": $parentPreviewText")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (hasReplyContext && parentAuthorName == null) {
                // Fix #237: родителя нет в выборке (за пределами страницы),
                // но reply_to_user указывает на uid — покажем хотя бы имя,
                // если профиль загружен; иначе нейтральное «В ответ на комментарий».
                val fallbackName = comment.replyToUser?.let { profiles[it]?.fullName }
                Row(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (fallbackName != null) "Ответ для $fallbackName" else "В ответ на комментарий",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Текст комментария (с парсингом VK inline-ссылок, как у поста).
            if (comment.text.isNotBlank()) {
                // Refactor W0: linkify дорогой (regex) — кэшируем по тексту.
                val commentLinkColor = MaterialTheme.colorScheme.primary
                val commentText = remember(comment.text, commentLinkColor) {
                    re.pinok.util.linkifyVkText(
                        text = comment.text,
                        linkColor = commentLinkColor,
                        onUrlClick = { url -> re.pinok.util.openUrlExternal(ctx, url) },
                    )
                }
                Text(
                    text = commentText,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            // Fix #237 / #COMMENT-ATTACH-EVERYWHERE (22-B): вложения комментария —
            // общий CommentAttachmentsView (фото/видео/аудио/док/голосовое/ссылка
            // + СТИКЕР: у wall-комментариев VK отдаёт {sticker_id, product_id}
            // БЕЗ images → общий компонент строит URL по CDN-паттерну VK web,
            // доказанному дампом). Колбэки прежние (источник — параметры экрана,
            // проброшенные в CommentRow: onVideoClick/onPhotoClick).
            CommentAttachmentsView(
                attachments = comment.attachments ?: emptyList(),
                onVideoClick = onVideoClick,
                onPhotoClick = onPhotoClick,
            )

            // Fix #237: action-row: «Ответить» + лайк (как у сообщений/постов).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Ответить",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                // Лайк комментария (likes.add/delete, type=comment).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (likeBusy || postOwnerId == 0L) return@IconButton
                            scope.launch {
                                likeBusy = true
                                val wasLiked = isLiked
                                // Оптимистично переключаем.
                                isLiked = !wasLiked
                                likeCount = if (wasLiked) maxOf(0, likeCount - 1) else likeCount + 1
                                try {
                                    if (wasLiked) {
                                        app.apiClient.likesDelete(
                                            type = "comment",
                                            ownerId = postOwnerId,
                                            itemId = comment.id,
                                        )
                                    } else {
                                        app.apiClient.likesAdd(
                                            type = "comment",
                                            ownerId = postOwnerId,
                                            itemId = comment.id,
                                        )
                                    }
                                } catch (e: Exception) {
                                    // Откатываем оптимистичное изменение.
                                    isLiked = wasLiked
                                    likeCount = if (wasLiked) likeCount + 1 else maxOf(0, likeCount - 1)
                                    AppLog.e("PostDetail", "comment like error", e)
                                } finally {
                                    likeBusy = false
                                }
                            }
                        },
                        enabled = !likeBusy && postOwnerId != 0L,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Outlined.Favorite
                                          else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Лайк комментария",
                            tint = if (isLiked) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (likeCount > 0) {
                        Text(
                            text = "$likeCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Fix #237 / §37.12 #328: счётчик ответов веткой под этим комментарием.
            // VK возвращает thread.count + thread.items (превью до 10 ответов).
            // По тапу разворачиваем ветку: показываем thread.items + догружаем
            // остальные через wall.getComments(comment_id=...), если preview < count.
            // #VIDEO-REPLIES (2026-11-23): alwaysShowThreadToggle — показывать кнопку
            // даже при threadCount==0 (VK video.getComments может не отдавать thread).
            if (threadCount > 0 || alwaysShowThreadToggle) {
                val word = when {
                    threadCount % 100 in 11..14 -> "ответов"
                    threadCount % 10 == 1 -> "ответ"
                    threadCount % 10 in 2..4 -> "ответа"
                    else -> "ответов"
                }
                val toggleText = when {
                    isExpanded -> "↑ свернуть"
                    threadCount > 0 -> "↓ $threadCount $word"
                    else -> "Показать ответы"
                }
                Row(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onExpandThread() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isLoadingReplies) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = toggleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // §37.12 #328: развёрнутая ветка ответов.
            // Сначала рендерим preview из comment.thread.items (до 10, уже в памяти),
            // затем extraReplies — догруженные через wall.getComments(comment_id).
            if (isExpanded && (threadCount > 0 || alwaysShowThreadToggle)) {
                val previewReplies = comment.thread?.items ?: emptyList()
                val allReplies = previewReplies + extraReplies
                // Дедупликация по id (preview и extra могут пересекаться).
                val seenIds = HashSet<Long>()
                val dedupReplies = allReplies.filter { seenIds.add(it.id) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, top = 4.dp, end = 0.dp, bottom = 4.dp),
                ) {
                    dedupReplies.forEach { reply ->
                        ReplyItem(
                            reply = reply,
                            profiles = profiles,
                            parentComment = comment,
                            onReply = onReply,
                            onVideoClick = onVideoClick,
                            onPhotoClick = onPhotoClick,
                            postOwnerId = postOwnerId,
                            // P0.46-share-reply: те же действия что и CommentItem.
                            currentUserId = currentUserId,
                            onEditComment = onEditComment,
                            onDeleteComment = onDeleteComment,
                            onShareComment = onShareComment,
                            // FIX-B: проброс onUserClick для имени автора ответа.
                            onUserClick = onUserClick,
                        )
                    }
                    if (isLoadingReplies) {
                        Text(
                            text = "Загрузка ответов…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 28.dp, top = 4.dp),
                        )
                    } else if (dedupReplies.isEmpty() && alwaysShowThreadToggle) {
                        // #VIDEO-REPLIES (2026-11-23): VK не отдал thread и догрузка
                        // вернула пусто — не оставляем развёрнутую ветку пустой.
                        Text(
                            text = "Нет ответов",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 28.dp, top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * §37.12 #328: компактный рендер одного ответа в развёрнутой ветке.
 * Похоже на CommentItem, но без аватара (только имя) и с меньшим отступом —
 * чтобы ветка визуально отличалась от корневых комментариев.
 */
@Composable
// P0.46-unify-comments: internal — переиспользуется внешними экранами, где
// нужна компактная ветка ответов (CommentItem рендерит ReplyItem внутри).
internal fun ReplyItem(
    reply: Comment,
    profiles: Map<Long, UserProfile>,
    parentComment: Comment?,
    onReply: () -> Unit = {},
    onVideoClick: (Video) -> Unit = {},
    onPhotoClick: (List<String>, Int) -> Unit = { _, _ -> },
    postOwnerId: Long = 0L,
    // P0.46-share-reply: те же действия что CommentItem.
    currentUserId: Long = 0L,
    onEditComment: (Comment) -> Unit = {},
    onDeleteComment: (Comment) -> Unit = {},
    onShareComment: (Comment) -> Unit = {},
    // FIX-B: клик по имени автора ответа → onUserClick(fromId) → UserProfile.
    onUserClick: (Long) -> Unit = {},
) {
    // P0.46-share-reply: long-press меню для ответов в ветке.
    val isOwnReply = reply.fromId == currentUserId && currentUserId != 0L
    var menuOpen by remember { mutableStateOf(false) }
    val author = profiles[reply.fromId]
    val authorName = author?.fullName ?: "Неизвестный"
    val authorAvatar = author?.photo100
    val replyDate = Date(reply.date * 1000)
    val dateStr = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(replyDate)
    val app = SovaApp.get()
    val scope = rememberCoroutineScope()
    var isLiked by remember(reply.id) { mutableStateOf(reply.likes?.userLikes == 1) }
    var likeCount by remember(reply.id) { mutableStateOf(reply.likes?.count ?: 0) }
    var likeBusy by remember(reply.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {},
                onLongClick = { menuOpen = true },
            )
            .padding(start = 0.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
    ) {
        // Маленький аватар (28dp вместо 36dp).
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (authorAvatar != null) {
                AsyncImage(
                    model = authorAvatar,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            } else {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // FIX-B: имя автора ответа — кликабельное (TextButton) → onUserClick(reply.fromId).
                TextButton(
                    onClick = { onUserClick(reply.fromId) },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(
                        text = authorName,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // #PLATFORM-ICON (2026-11-17): иконка устройства автора ответа в ветке
                // (Android/iPhone/iPad/Computer) из last_seen.platform, fallback —
                // зелёная точка для online. Глобальная reusable PlatformDeviceIcon.
                if (author != null && (author.lastSeen?.platform != null || author.online == 1)) {
                    Spacer(Modifier.width(3.dp))
                    PlatformDeviceIcon(profile = author)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (reply.text.isNotBlank()) {
                // FIX-LINK-CLICK: linkify для ответов в комментариях (как в CommentItem).
                val replyCtx = androidx.compose.ui.platform.LocalContext.current
                // Refactor W0: linkify дорогой (regex) — кэшируем по тексту.
                val replyLinkColor = MaterialTheme.colorScheme.primary
                val replyText = remember(reply.text, replyLinkColor) {
                    re.pinok.util.linkifyVkText(
                        text = reply.text,
                        linkColor = replyLinkColor,
                        onUrlClick = { url -> re.pinok.util.openUrlExternal(replyCtx, url) },
                    )
                }
                Text(
                    text = replyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            // Вложения ответа (если есть).
            // §37.12 #328 fix: attachments nullable — smart-cast через локальную val
            // + isNullOrEmpty() (без non-null assertion и ?. — пользователь явно просил избегать).
            // 22-B: рендер — общий CommentAttachmentsView (был приватный CommentAttachments).
            val replyAttachments = reply.attachments
            if (!replyAttachments.isNullOrEmpty()) {
                CommentAttachmentsView(
                    attachments = replyAttachments,
                    onVideoClick = onVideoClick,
                    onPhotoClick = onPhotoClick,
                )
            }
            // Действия: Ответить · Лайк.
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Ответить",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onReply() },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (likeBusy || postOwnerId == 0L) return@IconButton
                            likeBusy = true
                            val wasLiked = isLiked
                            isLiked = !isLiked
                            likeCount = if (isLiked) likeCount + 1 else maxOf(0, likeCount - 1)
                            scope.launch {
                                try {
                                    if (wasLiked) {
                                        app.apiClient.likesDelete("comment", postOwnerId, reply.id)
                                    } else {
                                        app.apiClient.likesAdd("comment", postOwnerId, reply.id)
                                    }
                                } catch (e: Exception) {
                                    isLiked = wasLiked
                                    likeCount = if (wasLiked) likeCount + 1 else maxOf(0, likeCount - 1)
                                } finally {
                                    likeBusy = false
                                }
                            }
                        },
                        enabled = !likeBusy && postOwnerId != 0L,
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Лайк ответа",
                            tint = if (isLiked) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (likeCount > 0) {
                        Text(
                            text = "$likeCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        // P0.46-share-reply: контекстное меню для ответов в ветке.
        Box(modifier = Modifier.size(0.dp)) {
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Ответить") },
                    onClick = { menuOpen = false; onReply() },
                )
                DropdownMenuItem(
                    text = { Text("Поделиться") },
                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                    onClick = { menuOpen = false; onShareComment(reply) },
                )
                if (isOwnReply) {
                    DropdownMenuItem(
                        text = { Text("Редактировать") },
                        onClick = { menuOpen = false; onEditComment(reply) },
                    )
                    DropdownMenuItem(
                        text = { Text("Удалить") },
                        onClick = { menuOpen = false; onDeleteComment(reply) },
                    )
                }
            }
        }
    }
}

/** Fix #237: форматирование размера файла для чипа документа в комментарии. */
private fun formatFileSize(bytes: Long): String =
    re.pinok.util.formatFileSize(bytes, decimals = true)

// ══════════════════════════════════════════════════════════════════════
// Fix #237: multi-file + emoji для композера комментария (как в чате).
// ══════════════════════════════════════════════════════════════════════

/**
 * Fix #237 (multi-file): данные о выбранном файле, ожидающем отправки в
 * комментарий. Аналог [PendingPhoto] для фото, но для произвольных файлов.
 * id — уникальный стабильный ключ для LazyRow (см. Fix #235).
 * #UPLOAD-STREAM-UNIFY: uri вместо temp-копии — файл уходит в сеть стримингом
 * из ContentResolver (UriStreamRequestBody), cacheDir не задействован.
 * sizeBytes — OpenableColumns.SIZE из пикера; -1 → chunked transfer.
 */
data class PendingCommentFile(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mime: String?,
    val isImage: Boolean,
)

/** Генератор уникальных id для [PendingCommentFile]. */
private val commentFileIdCounter = java.util.concurrent.atomic.AtomicLong(0)
fun nextPendingCommentFileId(): Long = commentFileIdCounter.incrementAndGet()

/**
 * #ATTACH-UNIFY (P0.2): URI для снимка камеры через FileProvider (cache-path
 * заявлен в manifest, authority «<pkg>.fileprovider» — паттерн 1:1 из
 * ChatDetailScreen.createCameraImageUri). null — FileProvider не настроен.
 */
private fun createCameraImageUri(ctx: android.content.Context): Uri? =
    re.pinok.util.createCameraImageUri(ctx)

/**
 * #ATTACH-UNIFY: Saver для Uri — rememberSaveable переживает process death
 * во время съёмки (паттерн ChatDetailScreen Fix #126).
 */
private val CameraUriSaver: Saver<Uri?, String> = Saver(
    save = { it?.toString() ?: "" },
    restore = { saved -> if (saved.isBlank()) null else Uri.parse(saved) },
)

/**
 * Fix #237 (multi-file): бар выбранных файлов над полем ввода комментария.
 * Горизонтальный LazyRow: для каждого файла — чип (миниатюра для картинок или
 * иконка-закрепка, имя, размер, кнопка ×). Счётчик «N файл(ов)» слева.
 */
@Composable
private fun CommentFilesBar(
    files: List<PendingCommentFile>,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "📎 ${files.size} файл(ов)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "× — убрать",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        ) {
            items(
                items = files,
                key = { it.id },
            ) { pf ->
                val index = files.indexOf(pf)
                CommentFileChip(pf = pf, onRemove = { onRemove(index) })
            }
        }
    }
}

/** Fix #237: чип одного файла в [CommentFilesBar]. */
@Composable
private fun CommentFileChip(pf: PendingCommentFile, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pf.isImage) {
            AsyncImage(
                // #UPLOAD-STREAM-UNIFY: model = uri — Coil нативно грузит content://.
                model = pf.uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        } else {
            Icon(
                Icons.Outlined.AttachFile,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pf.displayName,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // #UPLOAD-STREAM-UNIFY: sizeBytes может быть -1 (провайдер не отдал
            // OpenableColumns.SIZE) — тогда строку размера не рисуем, иначе «-1 Б».
            if (pf.sizeBytes > 0) {
                Text(
                    text = formatFileSize(pf.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(20.dp),
        ) {
            Text(
                "✕",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

