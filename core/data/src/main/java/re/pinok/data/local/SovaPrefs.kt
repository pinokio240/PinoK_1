package re.pinok.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import re.pinok.util.AppLog

/**
 * #OFFLINE-TAB: формат сохранения скачанных аудио.
 *
 * - M4A (default) — AAC в MP4-контейнере. Android MediaMuxer собирает нативно,
 *   играет везде (Android/iOS/Windows/macOS), ноль внешних зависимостей.
 *   Метаданные — через MP4 atoms (ilst). Используется для ВСЕХ треков сейчас.
 * - MP3 — opt-in. Универсальнее для экспорта во внешние приложения (рингтоны,
 *   плееры), ID3v2.4 теги. Требует ffmpeg-kit (не подключён в этом билде) +
 *   Siren-транскодер (P0 #2 из VK_IMPORT_API.MD §42). Сейчас при выборе MP3
 *   TrackDownloadManager сохраняет .m4a с предупреждением (fallback), пока
 *   кодек не интегрирован. См. [re.pinok.media.TrackDownloadManager.downloadHlsTrack].
 */
enum class AudioFormat(val prefValue: String, val ext: String, val label: String) {
    M4A("m4a", "m4a", "M4A (AAC)"),
    MP3("mp3", "mp3", "MP3");

    companion object {
        fun fromPref(v: String?): AudioFormat {
            if (v == null) return MP3
            for (fmt in entries) {
                if (fmt.prefValue == v) return fmt
            }
            return M4A
        }
    }
}

/** Качество выходного MP3-файла (битрейт). */
enum class AudioQuality(val prefValue: String, val bitrate: String, val label: String) {
    Q128("128", "128k", "128 kbps"),
    Q192("192", "192k", "192 kbps"),
    Q320("320", "320k", "320 kbps");

    companion object {
        fun fromPref(v: String?): AudioQuality {
            if (v == null) return Q192
            for (q in entries) {
                if (q.prefValue == v) return q
            }
            return Q192
        }
    }
}

private val Context.sovaDataStore by preferencesDataStore(name = "sova_settings")

/**
 * DataStore-backed settings for SOVA 2.0.
 *
 * Covers all 7 categories of the original SOVA V RE preferences:
 *  - news, interface, privacy, messages, music, network, locker
 *
 * Plus a few SOVA_2.0-only extras (selected accent color index).
 */
// #ARCH-DATA (Task 20): дефолт showLogFab раньше читался из BuildConfig.DEBUG
// (:app). С 14.09 (#LOG-FAB-DEFAULT-OFF, запрос юзера) — всегда false: значок
// логирования («Жук») по умолчанию СКРЫТ в любых сборках, включается вручную
// в Настройках. Хост может подать явный debugDefault (SovaApp передаёт false).
class SovaPrefs(context: Context, debugDefault: Boolean = false) {

    private val ds = context.applicationContext.sovaDataStore

    val data: Flow<Snapshot> = ds.data.map { p ->
        // DL-EXPLICIT: явное вычисление default-значений для новых полей
        // (storyVideoDownloadPath / clipDownloadPath) — без `?:` в аргументах
        // конструктора Snapshot. Прочие 100+ полей оставлены как есть (сложившийся
        // паттерн DataStore-default-маппинга); при глобальном рефакторинге SovaPrefs
        // применить тот же приём ко всем.
        val rawStoryPath = p[Keys.STORY_VIDEO_DOWNLOAD_PATH]
        val storyVideoDownloadPath = if (rawStoryPath != null) rawStoryPath else "/Movies/PinoK/Stories/"
        val rawClipPath = p[Keys.CLIP_DOWNLOAD_PATH]
        val clipDownloadPath = if (rawClipPath != null) rawClipPath else "/Movies/PinoK/Clips/"
        Snapshot(
            // News
            newsAdsBlocked     = p[Keys.NEWS_ADS_BLOCKED]     ?: true,
            newsRepostsHidden  = p[Keys.NEWS_REPOSTS_HIDDEN]  ?: false,
            newsPromoHidden    = p[Keys.NEWS_PROMO_HIDDEN]    ?: true,
            // NEWS-COLLAPSE: сворачивание текста поста в ленте до 10 строк
            // с кнопкой «Показать всё». Default false — текст полностью.
            // Влияет ТОЛЬКО на отображение, не на содержимое.
            newsCollapsePostText = p[Keys.NEWS_COLLAPSE_POST_TEXT] ?: NEWS_COLLAPSE_POST_TEXT_DEFAULT,
            // NEWS-TIMER (2026-10-16): интервал фонового опроса newsfeed.get (CommunityPostsPoller)
            // в секундах. Дефолт 180 = 3 мин. Минимум 120 (coerceAtLeast в poller). Слайдер в
            // настройках округляет до минут. Не влияет на ручное обновление ленты.
            newsPollIntervalSec = p[Keys.NEWS_POLL_INTERVAL_SEC]     ?: NEWS_POLL_INTERVAL_SEC_DEFAULT,
            // NEWS-AUTO-OFF (2026-10-16): тумблер «Не обновлять новости автоматически».
            // При true полностью отключает фоновый опрос newsfeed.get И фоновые уведомления
            // о постах сообществ (источник один — CommunityPostsPoller). Новости запрашиваются
            // только лентой по действиям пользователя. Дефолт false (автообновление включено).
            newsAutoRefreshOff = p[Keys.NEWS_AUTO_REFRESH_OFF]       ?: NEWS_AUTO_REFRESH_OFF_DEFAULT,

            // Interface
            themeDark          = p[Keys.THEME_DARK]            ?: true,
            // P0.21 #VK-ACCENTS: default 0 = VK Modern (#0077FF). Раньше 6 (Cyan),
            // но после добавления VK-акцентов в начало SovaColors.accents (indices 0-2)
            // VK Modern стал первым — логичный default для VK-мода.
            themeAccentIndex   = p[Keys.THEME_ACCENT_INDEX]    ?: 0,
            themeDynamic       = p[Keys.THEME_DYNAMIC]         ?: false,
            // #MONET-HYBRID: гибридный режим — при включённом Material You
            //   primary/secondary/tertiary = accent (пользовательский),
            //   а surface/background/surfaceVariant = из обоев (dynamic).
            //   Без этого Monet полностью перекрашивает accent-роли под обои.
            themeMonetHybrid   = p[Keys.THEME_MONET_HYBRID]     ?: true,
            fontScale          = p[Keys.FONT_SCALE]            ?: 100,
            // Fix #UISCALE (2026-10-02): масштаб всего интерфейса (кнопки/панели/
            // текст). Базовый дефолт 0.85 (−15%) — интерфейс «мельче» при стандартной
            // настройке. Используется в Theme/SOVATheme через LocalUiScale + Density,
            // где применяется ко ВСЕМ sp-текстам и к явным dp-размерам ключевых панелей
            // (TopAppBar, панель ввода чата, лента, уведомления). Варианты:
            // 0.75 / 0.85 / 1.0 / 1.15 / 1.3. Растёт с настройкой (не «замерзает»).
            uiScale           = p[Keys.UI_SCALE]            ?: UI_SCALE_DEFAULT,
            // Fix #224: скорость анимаций интерфейса (0..100%). 100 — норма,
            // 50 — вдвое быстрее, 0 — анимации выключены (мгновенные переходы).
            // Применяется к NavHost-переходам, swipe-reply spring, AnimatedVisibility.
            interfaceAnimSpeed = p[Keys.INTERFACE_ANIM_SPEED]  ?: 100,
            // BOTTOMBAR-FIX: фиксация нижней панели (true = панель не скрывается
            // скроллом при просмотре контента, false = скрывается как раньше).
            uiFixBottomBar      = p[Keys.UI_FIX_BOTTOM_BAR]        ?: UI_FIX_BOTTOM_BAR_DEFAULT,
            // #DRAWER-RIGHT-SIDE (2026-12-13): боковое меню справа (default false — слева, как раньше).
            uiDrawerOnRight     = p[Keys.UI_DRAWER_ON_RIGHT]       ?: UI_DRAWER_ON_RIGHT_DEFAULT,
            // HOME-SCREEN: выбор «Главного экрана» (домашнего раздела). uiHomeEnabled —
            // тумблер включения настройки (default false = прежнее поведение: дом = Лента).
            // uiHomeRoute — PanelItem.key выбранного раздела (пусто = не выбран, значит Лента).
            uiHomeEnabled       = p[Keys.UI_HOME_ENABLED]         ?: UI_HOME_ENABLED_DEFAULT,
            uiHomeRoute         = p[Keys.UI_HOME_ROUTE]           ?: UI_HOME_ROUTE_DEFAULT,

            // Fix #228: масштаб стикер-фото в чате (0..40, в процентах увеличения
            // относительно исходного размера). 0 — исходный размер, 40 — +40% к
            // оригиналу. Применяется в ChatDetailScreen к стикерам, отправленным
            // как картинка (isStickerLike).
            stickerPhotoScale  = p[Keys.STICKER_PHOTO_SCALE]  ?: 0,

            // Fix #237: показ плавающего значка логирования (DraggableLogFab).
            // #LOG-FAB-DEFAULT-OFF (14.09, запрос юзера): default = false — значок
            // («Жук») скрыт по умолчанию В ЛЮБЫХ сборках (debug включительно;
            // раньше в debug подставлялся BuildConfig.DEBUG и значок мозолил глаза
            // тестерам). Включается в настройках (SettingsScreen → Логирование →
            // «Показывать значок»); у тех, кто тумблер уже трогал, выбор сохранён.
            showLogFab         = p[Keys.SHOW_LOG_FAB]           ?: debugDefault,
            // CHAN-PREFS: показ блока «Рекомендации в каналах» в разделе каналов.
            channelRecEnabled  = p[Keys.CHANNEL_REC_ENABLED]      ?: false,
            // CHAN-PREFS: показ кнопки «Найти канал» в разделе каналов.
            channelFindEnabled = p[Keys.CHANNEL_FIND_ENABLED]     ?: false,
            // #LOG-CATEGORIES: множество имён отключенных категорий логов.
            // #LOG-CATEGORIES-DEFAULT-CRITICAL (2026-08-05): default =
            // NON_CRITICAL_CATEGORY_NAMES — включены только AUTH+SYSTEM+NETWORK,
            // остальные 8 категорий выключены (шум). Пользователь: «по умолчанию
            // только критические источники». Читается в SovaApp.onCreate и
            // применяется через AppLog.applyDisabledCategories().
            logCategoriesDisabled = p[Keys.LOG_CATEGORIES_DISABLED]
                ?: AppLog.NON_CRITICAL_CATEGORY_NAMES,
            // #LOG-SECTIONS (волна 31-f): CSV выключенных секций логов
            // ("" = все секции логируются — дефолт по требованию юзера
            // «в logcat по умолчанию всё»). Читается в SovaApp.onCreate →
            // парсинг CSV в app-слое → AppLog.setDisabledSections().
            // Исключение NULL-ЯВНО — DataStore-дефолт-маппинг (соседи выше).
            logSectionsOff = p[Keys.LOG_SECTIONS_OFF] ?: "",
            logErrorsOnly = p[Keys.LOG_ERRORS_ONLY] ?: true,
            // #LOG-CONFIG (2026-10-01): конфигурация хранения логов.
            logMaxSizeBytes     = p[Keys.LOG_MAX_SIZE_BYTES] ?: (2L * 1024 * 1024),
            logRetentionDays    = p[Keys.LOG_RETENTION_DAYS] ?: 0,
            logAutoClean        = p[Keys.LOG_AUTO_CLEAN] ?: false,
            logBufferCapacity   = p[Keys.LOG_BUFFER_CAPACITY] ?: 4000,
            // #238: показ FAB «подняться в верх ленты» при прокрутке вниз.
            // Default = true — FAB виден по умолчанию, пользователь может скрыть
            // в настройках (SettingsScreen → Интерфейс → «Кнопка наверх в ленте»).
            feedShowScrollFab  = p[Keys.FEED_SHOW_SCROLL_FAB]   ?: true,
            // #FEED-FILTER-TOGGLE: показывать панель разделов ленты (FeedFilterBar).
            feedShowFilter      = p[Keys.FEED_SHOW_FILTER]       ?: false,
            // #FEED-CAROUSEL (19-A, волна 18-γ): карусель фото в ленте.
            // Default = true — как в VK web (photo_page_carousel). NULL-ЯВНО:
            // отсутствие ключа DataStore — тривиальный фолбэк на дефолт
            // (паттерн всего Snapshot-конструктора выше).
            feedCarouselEnabled = p[Keys.FEED_CAROUSEL_ENABLED] ?: true,
            // #NET-SWITCH-POPUP (2026-08-04, реверс 2026-09-14 #NET-POPUP-DEFAULT-ON):
            // popup при переключении сети. Default = true — popup ВИДЕН по умолчанию
            // (юзер 14.09: «всплывающее уведомление о подключении к сети — включённым
            // по умолчанию»; единственный видимый сигнал того, что приложение живо
            // и работает с сетью при resume после Doze/silent refresh). Логика
            // переключения и silent refresh работают и без popup; выключается
            // в Настройках → Интерфейс → «Окно переключения сети».
            netSwitchPopupEnabled = p[Keys.NET_SWITCH_POPUP_ENABLED] ?: true,

            // Privacy
            privacyOfflineMode  = p[Keys.PRIVACY_OFFLINE]       ?: false,
            // Fix #DEFAULTS-OFF (2026-08-04): default true → false.
            // Пользователь хочет чтобы маскировка устройства по умолчанию
            // была выключена. Сама функция рабочая (VKApiClient подменяет
            // device_model/os_version/build/manufacturer на Pixel 9 Pro).
            privacyDeviceMask   = p[Keys.PRIVACY_DEVICE_MASK]  ?: false,
            privacyAntiTelemetry= p[Keys.PRIVACY_ANTI_TELEMETRY] ?: true,
            // Fix #HIDE-LAST-SEEN-DEAD (2026-08-04): default true → false.
            // ВАЖНО: настройка НЕ РАБОТАЕТ — accountSetOnline() не вызывается
            // нигде в проекте (0 callers), filterUsersFields() удалён в #30i.
            // Toggle сохраняется в DataStore, но эффекта 0 (placebo).
            // Default=false чтобы не вводить пользователя в заблуждение.
            // Починка — отдельная задача (нужен periodic account.setOnline
            // ping через WorkManager, либо возврат filterUsersFields).
            privacyHideLastSeen = p[Keys.PRIVACY_HIDE_LAST_SEEN] ?: false,
            // Fix #360 #PROFILE-SUGGEST-TOGGLE: показ блока «Возможно, вы знакомы»
            // в профиле (вкладка «Стена», friends.getRecommendations).
            // Default = FALSE — юзер: «включатель для отключения раздела
            // (по умолчанию выкл)», т.е. секция по умолчанию СКРЫТА.
            profileFriendSuggestions = p[Keys.PROFILE_FRIEND_SUGGESTIONS] ?: false,

            // Messages
            msgDnr             = p[Keys.MSG_DNR]                ?: false,
            msgDnt             = p[Keys.MSG_DNT]                ?: false,
            msgUndelete        = p[Keys.MSG_UNDELETE]           ?: true,
            msgUnedit          = p[Keys.MSG_UNEDIT]             ?: true,
            // P0.1: typing indicator in ChatDetailScreen (LongPoll codes 61/62).
            msgTypingIndicator = p[Keys.MSG_TYPING_INDICATOR]   ?: true,
            // P0.3: pinned message bar + pin/unpin in context menu.
            msgPinBar          = p[Keys.MSG_PIN_BAR]              ?: true,
            msgShowFavorites   = p[Keys.MSG_SHOW_FAVORITES]     ?: false,
            // P1.3: message grouping — объединение последовательных сообщений
            // от одного отправителя в пределах 5 минут (hide avatar/name, плоские углы).
            msgGrouping        = p[Keys.MSG_GROUPING]              ?: true,
            // P1.1: date separators («Сегодня», «Вчера», «12 июля») между сообщениями
            // разных дней. Sticky header в LazyColumn.
            msgDateSeparators  = p[Keys.MSG_DATE_SEPARATORS]      ?: true,
            // P1.1: unread divider («Непрочитанные сообщения») перед первым непрочитанным.
            msgUnreadDivider   = p[Keys.MSG_UNREAD_DIVIDER]       ?: true,
            // P1.1: scroll-to-bottom FAB — появляется при прокрутке вверх, тап → вниз.
            msgScrollFab       = p[Keys.MSG_SCROLL_FAB]            ?: true,
            // P1.2: reply via swipe — свайп вправо на входящем / влево на исходящем
            // активирует reply mode (тот же callback что в context menu).
            msgSwipeReply      = p[Keys.MSG_SWIPE_REPLY]           ?: true,
            // P2.6: read receipts (✓/✓✓) — статус прочтения исходящих сообщений.
            // #READ-RECEIPTS-DEFAULT (волна 34, 2026-09-10): требование пользователя —
            // «по умолчанию включена должна быть». Default = true и был true с initial
            // commit, но на устройствах, где тумблер переключали при тестах, в DataStore
            // осталось false — одноразовый откат в migrateReadReceiptsDefaultOn().
            msgReadReceipts    = p[Keys.MSG_READ_RECEIPTS]         ?: true,
            // P1.4: search bar + tabs (Все/Каналы/Непрочитанные) в MessagesScreen.
            msgSearch          = p[Keys.MSG_SEARCH]                ?: true,
            // #MSG-TAB-TOGGLES (2026-10-16): полное включение/выключение вкладок
            // «Чаты» и «Каналы» в MessagesScreen. Default true (вкладки видны).
            msgShowChatsTab    = p[Keys.MSG_SHOW_CHATS_TAB]        ?: true,
            msgShowChannelsTab = p[Keys.MSG_SHOW_CHANNELS_TAB]     ?: true,
            // P2.5: multi-select mode — long-press → «Выбрать» → выделение нескольких
            // сообщений для массового Delete/Forward. P0.29: default true (включено по умолчанию).
            msgMultiSelect     = p[Keys.MSG_MULTI_SELECT]          ?: true,
            // P3.5: multi-file upload — выбор до 10 фото за раз (PickMultipleVisualMedia).
            msgMultiFile       = p[Keys.MSG_MULTI_FILE]            ?: true,
            // P3.6: dual send/mic button — state machine (EDIT/LOADING/LIMIT/MIC/SUBMIT).
            // Opt-in (default false).
            msgDualButton      = p[Keys.MSG_DUAL_BUTTON]           ?: false,
            // P3.2: mute/unmute chat — toggle уведомлений (default true).
            msgMute            = p[Keys.MSG_MUTE]                 ?: true,
            // P3.1: ChatInfo screen — отдельный экран с members/media/actions (default true).
            msgChatInfo        = p[Keys.MSG_CHAT_INFO]            ?: true,
            // P3.4: channel mode — отдельный UX для каналов (broadcast-сообщества):
            // скрытие composer, footer «Вы подписаны», mute/leave в одно действие.
            // Default true — каналы определяются автоматически по can_write.allowed=false.
            msgChannelMode     = p[Keys.MSG_CHANNEL_MODE]         ?: true,
            // P3.3: folders system — пользовательские папки диалогов.
            // Default false (opt-in, экспериментально) — API messages.getChatFolders
            // недокументирован, поэтому папки хранятся клиентски в msgFoldersData (JSON).
            msgFolders         = p[Keys.MSG_FOLDERS]              ?: false,
            // P3.3: JSON-сериализованный список ChatFolder (source of truth для UI).
            // Пустая строка = нет папок. Десериализация в FoldersRepository.
            msgFoldersData     = p[Keys.MSG_FOLDERS_DATA]         ?: "",
            // Fix #276: JSON-массив peer_id закреплённых диалогов (в порядке закрепления,
            // 0-й элемент — самый верхний). Source of truth для UI списка диалогов.
            // VK API messages.markAsImportantConversation требует special-scope
            // token (выдаётся только по запросу в support), недоступен нашему web-token,
            // поэтому закрепление хранится локально + sync-попытка API best-effort.
            pinnedConvsData    = p[Keys.PINNED_CONVS_DATA]        ?: "",
            // Fix #356 #MSG-ARCHIVE: JSON-массив peer_id архивных диалогов.
            // messages.archiveConversation/unarchiveConversation для web-токена
            // вероятен err=8/15 → локальный source of truth (паттерн pin #276);
            // серверный вызов — best-effort.
            archivedConvsData  = p[Keys.ARCHIVED_CONVS_DATA]       ?: "", // NULL-ЯВНО
            // Fix #392 #IM-LOCAL-PIN: локальный закреп диалога — JSON-массив peer_id
            // в порядке закрепления (0-й элемент — верх списка), парсится НА УРОВНЕ
            // Snapshot в List<Long> (битый/пустой JSON → пустой список, см.
            // parseImPinnedDialogs). Заменяет legacy pinned_convs_data (Fix #274/#276)
            // как source of truth UI — одноразовая миграция:
            // migrateLegacyPinnedDialogsIfNeeded().
            imPinnedDialogs    = parseImPinnedDialogs(p[Keys.IM_PINNED_DIALOGS] ?: ""),
            // #PIN-ALL-TABS (2026-11-24): кастомный порядок НЕзакреплённых диалогов
            // для свободного перетаскивания (drag&drop непиннутых карточек).
            imUnpinnedOrder    = parseImPinnedDialogs(p[Keys.IM_UNPINNED_ORDER] ?: ""),
            // #IM-FREE-REORDER (2026-12-01): тумблер «Свободное перемещение диалогов».
            // false (default) = «заморожено»: порядок по дате (как VK), новые
            // сообщения поднимают диалог наверх, drag-handle выключен.
            // true = ручной порядок через drag&drop (localUnpinnedOrder/Pinned).
            imFreeReorder      = p[Keys.IM_FREE_REORDER]                ?: true,
            // #IM-CHANNEL-FIX (56-b-5): кэш «уведомления канала включены» — CSV peer_id.
            // Каналы в VK молчат по умолчанию (снапшот 55: апселл «Включить уведомления»);
            // пуш-конвейер (SovaApp) не может получить флаг канала через
            // getConversationsById (push_settings у канала=null) → источник — этот
            // кэш: пишут MessagesScreen (первичный merge, сервер отдал is_enabled=true)
            // и ChannelFooterBar/toggle (явное действие юзера). Парс в Snapshot —
            // чтобы гейт в startMessageNotifier читал готовое Set<Long> без CSV-логики.
            channelNotifEnabledIds = parseChannelNotifIds(p[Keys.CHANNEL_NOTIF_ENABLED] ?: ""),
            // P3.7: bubble-less дизайн — flat layout сообщений (без Card/bubble).
            // Аналог m.vk.ru: ConvoMessageWithoutBubble. Default false (opt-in, экспериментально).
            msgBubbleless      = p[Keys.MSG_BUBBLELESS]           ?: false,
            // #CHAT-APPEARANCE (2026-10-16): независимый шрифт и фон диалога.
            // Цвета хранятся как точный ARGB Int (0 = не выбран → системный/тема).
            chatFontOverride   = p[Keys.CHAT_FONT_OVERRIDE]         ?: CHAT_FONT_OVERRIDE_DEFAULT,
            chatFontSizeIndex  = p[Keys.CHAT_FONT_SIZE_INDEX]      ?: CHAT_FONT_SIZE_INDEX_DEFAULT,
            chatTextColorArgb  = p[Keys.CHAT_TEXT_COLOR_ARGB]      ?: CHAT_TEXT_COLOR_ARGB_DEFAULT,
            chatBgOverride     = p[Keys.CHAT_BG_OVERRIDE]          ?: CHAT_BG_OVERRIDE_DEFAULT,
            chatBgColorArgb    = p[Keys.CHAT_BG_COLOR_ARGB]        ?: CHAT_BG_COLOR_ARGB_DEFAULT,
            // #MSG-BUBBLE-COLOR (2026-11): независимый цвет пузыря (рамки сообщения).
            // msgBubbleColorOverride — тумблер; msgBubbleColorArgb — точный ARGB Int
            // (0 = не выбран → системный primary/surfaceVariant). Красит ОБА пузыря.
            msgBubbleColorOverride = p[Keys.MSG_BUBBLE_COLOR_OVERRIDE] ?: MSG_BUBBLE_COLOR_OVERRIDE_DEFAULT,
            msgBubbleColorArgb    = p[Keys.MSG_BUBBLE_COLOR_ARGB]     ?: MSG_BUBBLE_COLOR_ARGB_DEFAULT,
            // P4.2: LongPoll backfill — восстановление пропущенных между сессиями
            // событий через messages.getLongPollHistory(pts, ts). Fix #339: default true —
            // без backfill'а накопленные за время Doze сообщения теряются и юзер не видит
            // пропущенные push-уведомления (FCM нет, LongPoll — единственный канал).
            msgLpBackfill      = p[Keys.MSG_LP_BACKFILL]          ?: true,
            // P4.1: LongPoll v14 — lp_version=14, mode=1226 (расширенные поля в ответе:
            // attachments, random_id, peer_id, message_id, platform). Default false (opt-in,
            // экспериментально — парсер v3 совместим с v14 обратно, но v14 возвращает
            // больше данных, потенциально больше трафика).
            msgLpV14           = p[Keys.MSG_LP_V14]              ?: false,
            // §52.5 Sprint A (P0): Modern Sync API — messages.getDiff (lp_version=21).
            // LongPoll-credentials (key/ts/server_lp), folders и counters одним запросом
            // вместо getLongPollServer. Default false (opt-in) — legacy getLongPollServer
            // остаётся fallback'ом. Парсер LP-событий v21 совместим с базовыми кодами v3.
            msgModernSync      = p[Keys.MSG_MODERN_SYNC]          ?: false,
            // P4.4: execute batching — группировка нескольких API-вызовов в один
            // HTTP round-trip через execute.VKscript. Default false (opt-in, экспериментально).
            // Ограничения: photos.saveMessagesPhoto, docs.save и другие из
            // executeUnsupportedMethods НЕ могут быть batch'ены — только get/send/... .
            msgExecuteBatch    = p[Keys.MSG_EXECUTE_BATCH]        ?: false,
            // P4.3: WebSocket transport для каналов — VK переводит каналы на WS
            // (frontend.vkm_new_channels_ws_engine:1). Default false (opt-in).
            // ⚠️ Protocol недокументирован, может измениться без notice.
            // P3.2 (2026-10-22): ChannelWebSocketClient.kt УДАЛЁН (dead-code stub —
            // все методы TODO, 0 instantiation, KDoc-пример использовал неверную
            // сигнатуру конструктора). Поле msgWsChannels остаётся в Snapshot
            // только ради компиляции FeedScreen.kt:359 (вне зоны P3.2 — хардкод
            // msgWsChannels=false в Snapshot constructor). Setter setMsgWsChannels
            // также оставлен — 0 callers, но в зоне P3.2 не трогаем ради
            // минимального diff (поле нельзя удалить, setter часть того же API).
            msgWsChannels      = p[Keys.MSG_WS_CHANNELS]          ?: false,
            // P4.2: последний сохранённый ts (для backfill при следующем старте).
            lpLastTs           = p[Keys.LP_LAST_TS]              ?: 0L,
            // P4.2: последний сохранённый pts (для backfill при следующем старте).
            lpLastPts          = p[Keys.LP_LAST_PTS]             ?: 0L,
            // P5.1: открытие ссылок из чата во внутреннем браузере (WebView).
            // Default: false — внешний браузер (текущее поведение, Fix #51-A).
            openLinksInInternalBrowser = p[Keys.OPEN_LINKS_INTERNAL] ?: false,

            // Cache
            cacheSizeMb        = p[Keys.CACHE_SIZE_MB]         ?: 0L,  // 0 = без ограничений
            cacheCustomPath    = p[Keys.CACHE_CUSTOM_PATH]     ?: "",

            // Music
            musicDownloadPath  = p[Keys.MUSIC_DOWNLOAD_PATH]   ?: "/Music/PinoK/",
            videoDownloadPath  = p[Keys.VIDEO_DOWNLOAD_PATH]   ?: "/Movies/PinoK/",
            // DL-EXTERNAL-ONLY: stories и clips тоже пишем в external по умолчанию.
            // Подпапки в /Movies/PinoK/ чтобы не смешивались с полноразмерными видео.
            // DL-EXPLICIT: значение вычислено выше (rawStoryPath / rawClipPath).
            storyVideoDownloadPath = storyVideoDownloadPath,
            clipDownloadPath   = clipDownloadPath,
            musicHighQuality   = p[Keys.MUSIC_HQ]              ?: true,
            musicHqOnMobile    = p[Keys.MUSIC_HQ_MOBILE]       ?: true,
            musicBackgroundPlay= p[Keys.MUSIC_BG_PLAY]         ?: true,
            // #OFFLINE-TAB: формат сохранения скачанных аудио. Default: M4A.
            audioFormat        = AudioFormat.fromPref(p[Keys.AUDIO_FORMAT]),
            audioQuality       = AudioQuality.fromPref(p[Keys.AUDIO_QUALITY]),
            // §42.12 P1 #3: писать MP4 metadata теги (©nam/©ART/©alb/©too). Default true.
            writeId3Tags       = p[Keys.WRITE_ID3_TAGS]       ?: true,
            // §42.12 P2 #8: добавлять тексты из Genius в ©lyr. Default false (opt-in,
            // требует доп. сетевой запрос + парсинг HTML).
            writeGeniusLyrics  = p[Keys.WRITE_GENIUS_LYRICS]  ?: false,
            // §42.12 P2 #9: промо-комментарий «Downloaded by PinoK» в cmt. Default false.
            writePromoComment  = p[Keys.WRITE_PROMO_COMMENT]  ?: false,
            // §42.12 P3 #11: метод конвертации siren-треков. "siren_transcoder"
            // (ffmpeg-kit, default) или "hls_native" (только AAC, siren→.ts fallback).
            audioConvertMethod = p[Keys.AUDIO_CONVERT_METHOD] ?: "siren_transcoder",
            // §42.12 P1 #5: добавлять "NN. " префикс к имени файла (номер трека
            // в плейлисте). Default true — как в VKNext. Для одиночных треков
            // не используется (index=null).
            numTracksInPlaylist = p[Keys.NUM_TRACKS_IN_PLAYLIST] ?: true,
            // Fix #334: предпочтительное качество видео для плеера и клипов.
            // Значения: "auto" (макс доступное) | "2160" | "1440" | "1080" |
            // "720" | "480" | "360" | "240" | "144". Видео-плеер выбирает ближайшее
            // доступное ≤ предпочтённого (fallback на макс если preferred выше всех).
            videoPreferredQuality = p[Keys.VIDEO_PREFERRED_QUALITY] ?: "auto",
            // Fix #387: предел качества видео на МОБИЛЬНОЙ сети (экономия трафика).
            // Значения те же: "auto" (без лимита на мобильной = вести себя как
            // videoPreferredQuality) | "2160" | "1440" | "1080" | "720" | "480" |
            // "360" | "240" | "144". Default "480" — разумный компромисс при
            // воспроизведении по мобильной сети. Применяется ТОЛЬКО к начальному
            // выбору качества, если сеть не Wi-Fi/Ethernet. Ручное переключение
            // качества пользователем его не трогает.
            mobileVideoQualityLimit = p[Keys.MOBILE_VIDEO_QUALITY_LIMIT] ?: "480",
            // #VIDEO-AUTOPLAY: автовоспроизведение видео при открытии VideoPlayerScreen.
            // Default true — пользователь запросил «по умолчанию включено».
            // При выключении ExoPlayer создаётся с playWhenReady=false и LifecycleStartEffect
            // не форсирует play — пользователь жмёт кнопку play сам.
            videoAutoplay = p[Keys.VIDEO_AUTOPLAY] ?: true,
            // Fix #VIDEO-BLOCK-ADS: блокировка рекламных видео в плеере.
            // Default true — рекламные ролики (is_ad / is_promoted) по умолчанию
            // НЕ воспроизводятся в VideoPlayerScreen, показывается заглушка.
            videoBlockAds = p[Keys.VIDEO_BLOCK_ADS] ?: true,
            // #PIP-SIZE-DIRECT (2026-12-02): размер PiP-окна в процентах от экрана.
            // 100 = системный размер по умолчанию, <100 меньше, >100 больше.
            // Диапазон 40..160, шаг 5. Читается в VideoPipActivity.buildPipParams().
            pipSizePercent = p[Keys.PIP_SIZE_PERCENT] ?: PIP_SIZE_PERCENT_DEFAULT,
            // OK-IMPL-1 (Stage 7) + FEED-FIX-4 (#349): включение встраивания
            // внешних видео (YouTube, OK.ru iframe, иные iframe-источники) И
            // нативного OK-воспроизведения в VideoPlatformRouter.
            // Default true — пользователь явно запросил «Включить тумблер
            // Воспроизводить из OK / YouTube в Настройках по умолчанию должен
            // быть включён». VK-видео играет нативно всегда (ExoPlayer) —
            // этот флаг на VK НЕ влияет. При выключении OK/YouTube/external
            // показывается placeholder «Внешние видео отключены» с кнопкой
            // «Открыть в браузере».
            // (FEED-FIX-1 #346 временно ставил default=false из-за подозрения
            // что OkWebViewPlayer ломает авторизацию; но OkVideoRepository
            // нативный path НЕ использует WebView вообще → не влияет на auth.
            // FEED-FIX-2 #347 пофиксил detectPlatform → OK теперь правильно
            // определяется и идёт в нативный path. WebView включается только
            // для YouTube/EXTERNAL_IFRAME.)
            externalVideosEnabled = p[Keys.EXTERNAL_VIDEOS_ENABLED] ?: true,
            // Fix #337: редактор панелей. JSON-массивы маршрутов (Screen.route)
            // в порядке отображения. Скрытые пункты хранятся в *_hidden
            // (JSON-массив route). Боковая панель: 3 фикс. кнопки в низу
            // (Офлайн, Настройки, Выйти) — они НЕ входят в sidebarItemsOrder
            // и не редактируются. Только "dynamic" пункты (Friends/Groups/...).
            sidebarItemsOrder = p[Keys.SIDEBAR_ITEMS_ORDER] ?: SIDEBAR_DEFAULT_ORDER,
            sidebarItemsHidden = p[Keys.SIDEBAR_ITEMS_HIDDEN] ?: SIDEBAR_DEFAULT_HIDDEN,
            // #BOTTOM-DEFAULT-4 (2026-08-01): пользователь просил, чтобы по умолчанию
            // на нижней панели было 4 кнопки: Профиль, Сообщения, Музыка, Видео.
            // Раньше дефолт был 5 (feed + 4) и hidden=[] → после #SIDEBAR-BOTTOM-UNION
            // visible раздувался до всех 17 пунктов (normalizeRouteOrder добавлял
            // недостающие из canonical). Теперь hidden по умолчанию скрывает все,
            // кроме 4 дефолтных. Миграция PANEL_DEFAULTS_V2 в SovaApp.onCreate
            // перезаписывает order/hidden для существующих пользователей.
            bottomBarItemsOrder = p[Keys.BOTTOMBAR_ITEMS_ORDER] ?: BOTTOMBAR_DEFAULT_ORDER,
            bottomBarItemsHidden = p[Keys.BOTTOMBAR_ITEMS_HIDDEN] ?: BOTTOMBAR_DEFAULT_HIDDEN,

            // Stories (Fix #100)
            // Fix #AUTOCACHE-STORIES-OFF (2026-08-04): default = false.
            // Пользователь решил что авто-кэш историй по умолчанию выключен
            // (тратит трафик + место; вручную включается через Настройки→Видео).
            autoCacheStories   = p[Keys.AUTO_CACHE_STORIES]    ?: false,
            storyCacheLimitMb  = p[Keys.STORY_CACHE_LIMIT_MB]  ?: 200,
            storiesShown       = p[Keys.STORIES_SHOWN]         ?: true,
            storiesSwipeHints  = p[Keys.STORIES_SWIPE_HINTS]   ?: true,

            // Audio auto-cache (Fix #110)
            // Fix #AUTOCACHE-AUDIO-OFF (2026-08-05): default = false.
            // Пользователь решил что авто-загрузка аудио по умолчанию выключена
            // (тратит трафик + место; вручную включается через Настройки→Авто-загрузка).
            // Аналогично Fix #AUTOCACHE-STORIES-OFF для stories.
            autoCacheAudio     = p[Keys.AUTO_CACHE_AUDIO]      ?: false,

            // Network
            netSslPinning      = p[Keys.NET_SSL_PINNING]       ?: false,
            netAwayBypass      = p[Keys.NET_AWAY_BYPASS]       ?: true,
            netAdBlock         = p[Keys.NET_AD_BLOCK]          ?: true,
            // m.vk.ru mobile-web API gateway (web.api.vk.ru). See VKEndpoints.WEB_API_HOST.
            // Default: false — current api.vk.com Android gateway is the default.
            netUseWebApiGateway= p[Keys.NET_USE_WEB_API_GATEWAY] ?: false,
            // #AUDIO-WRITE-ANDROID-GW (2026-10-27): тумблер для Fenrir-подхода —
            // audio-WRITE методы (savePlaylistAsCopy/createPlaylist/addToPlaylist/...)
            // идут на api.vk.ru (НЕ web.api.vk.ru), с основным токеном Android-class
            // (2274003), БЕЗ browser headers. Default: false (текущее поведение web-шлюз).
            // Если включить — должно убрать err=3 «Unknown method passed» (по аналогии
            // с Fenrir-for-VK, где все audio-WRITE работают через api.vk.ru).
            audioWriteUseAndroidGateway = p[Keys.AUDIO_WRITE_USE_ANDROID_GATEWAY] ?: false,
            // P1.1c #URL-LOG (Вариант C): по умолчанию OFF — 0 шума в обычном режиме.
            // Включается из NETWORK-вкладки SettingsScreen для диагностики err=3/15/5.
            netLogApiUrls     = p[Keys.NET_LOG_API_URLS] ?: false,
            netProxyEnabled    = p[Keys.NET_PROXY_ENABLED]     ?: false,
            netProxyHost       = p[Keys.NET_PROXY_HOST]        ?: "",
            netProxyPort       = p[Keys.NET_PROXY_PORT]        ?: 8080,

            // Locker
            // Fix #DEFAULTS-OFF (2026-08-04): lockerOnBackground default true → false.
            // Fix #380 (2026-09-09): старый комментарий («подсистема ЧАСТИЧНО
            // МЁРТВАЯ, Починка PIN-setup диалога — отдельная задача») устарел и
            // переписан. История:
            // ранее setLockerPinHash() действительно никем не вызывался, но с
            // #SETTINGS-FIX (PinSetupDialog, SecurityTab «Настройки → Защита») PIN
            // создаётся/меняется через UI, и вся цепочка жива. Волна 26 (Fix #380)
            // починила runtime-дефекты триггеров: #LOCKER-BOOT-SKIP (boot-guard
            // скипал локер после silent re-login/process death), #LOCKER-RELOCK-LOOP
            // (бесконечный перезапуск локера после успешного ввода PIN при
            // включённой блокировке из фона), #LOCKER-UX (создание PIN автоматически
            // включает lockerOnBackground=true — иначе включённый PIN не блокировал
            // сворачивание и выглядел нерабочим).
            lockerEnabled      = p[Keys.LOCKER_ENABLED]        ?: false,
            lockerPinHash      = p[Keys.LOCKER_PIN_HASH]       ?: "",
            lockerBiometric    = p[Keys.LOCKER_BIOMETRIC]      ?: false,
            lockerOnBackground = p[Keys.LOCKER_ON_BACKGROUND]  ?: false,

            // Navigation
            lastRoute          = p[Keys.LAST_ROUTE]            ?: "feed",
            // #NAV-GROUP-VIDEO-RESTORE (Fix #344): контекст сообщества для
            // восстановления после смерти процесса (0 = нет контекста).
            // NULL-ЯВНО: DataStore возвращает null при отсутствии ключа — дефолт
            // обязателен; паттерн идентичен всему Snapshot-конструктору выше.
            lastCommunityId     = p[Keys.LAST_COMMUNITY_ID]     ?: 0L, // NULL-ЯВНО
            lastCommunityScroll = p[Keys.LAST_COMMUNITY_SCROLL] ?: 0,  // NULL-ЯВНО

            // Fix #189: Auth Domains Config — настраиваемые VK домены (.com/.ru)
            // Доступны ДО авторизации через шестерёнку на LandingScreen.
            authOauthHost      = p[Keys.AUTH_OAUTH_HOST]        ?: AUTH_OAUTH_HOST_DEFAULT,
            authIdHost         = p[Keys.AUTH_ID_HOST]          ?: AUTH_ID_HOST_DEFAULT,
            authLoginHost      = p[Keys.AUTH_LOGIN_HOST]       ?: AUTH_LOGIN_HOST_DEFAULT,
            authMobileWebHost  = p[Keys.AUTH_MOBILE_WEB_HOST]  ?: AUTH_MOBILE_WEB_HOST_DEFAULT,
            authApiHost        = p[Keys.AUTH_API_HOST]         ?: AUTH_API_HOST_DEFAULT,
            authWebClientId    = p[Keys.AUTH_WEB_CLIENT_ID]    ?: AUTH_WEB_CLIENT_ID_DEFAULT,
            authForceRevoke    = p[Keys.AUTH_FORCE_REVOKE]     ?: false,
            // #SETTINGS-DOMAINS (2026-10-14): доп. домены.
            authWebApiHost    = p[Keys.AUTH_WEB_API_HOST]    ?: AUTH_WEB_API_HOST_DEFAULT,
            authUserapiHost   = p[Keys.AUTH_USERAPI_HOST]    ?: AUTH_USERAPI_HOST_DEFAULT,
            authMediaCdnHost  = p[Keys.AUTH_MEDIA_CDN_HOST]  ?: AUTH_MEDIA_CDN_HOST_DEFAULT,
            authOkCdnHost     = p[Keys.AUTH_OK_CDN_HOST]     ?: AUTH_OK_CDN_HOST_DEFAULT,
            authMyCdnHost     = p[Keys.AUTH_MY_CDN_HOST]     ?: AUTH_MY_CDN_HOST_DEFAULT,
            authQueuev4Host   = p[Keys.AUTH_QUEUEV4_HOST]    ?: AUTH_QUEUEV4_HOST_DEFAULT,
            authEhHost        = p[Keys.AUTH_EH_HOST]         ?: AUTH_EH_HOST_DEFAULT,
            authVkDomain      = p[Keys.AUTH_VK_DOMAIN]       ?: AUTH_VK_DOMAIN_DEFAULT,

            // Fix #302 (Task 2-b): JSON-кэш состояний sn_* toggles из
            // settingsGeneral.getNotifySettings(page="notify"). Структура:
            // {"sn_messages":true,"sn_chats":false,...}. Используется для
            // мгновенного отображения состояния при повторном входе на вкладку
            // «Уведомления», без ожидания API-ответа. Пустая строка = нет кэша.
            notifyCacheJson    = p[Keys.NOTIFY_CACHE_JSON]      ?: "",
            // P3.1: emailNotifyFreq удалён — DEAD STORE (UI не читал, SettingsScreen.kt:8564
            // переведён на серверный BFF page=email). FeedScreen.kt больше не передаёт в Snapshot.

            // §42 #PUSH-NOTIFICATIONS: локальные push-уведомления.
            pushEnabled            = p[Keys.PUSH_ENABLED]            ?: true,
            pushLikes              = p[Keys.PUSH_LIKES]              ?: true,
            pushComments           = p[Keys.PUSH_COMMENTS]           ?: true,
            pushReplies            = p[Keys.PUSH_REPLIES]            ?: true,
            pushFollows            = p[Keys.PUSH_FOLLOWS]            ?: true,
            pushMentions           = p[Keys.PUSH_MENTIONS]           ?: true,
            pushReposts            = p[Keys.PUSH_REPOSTS]            ?: true,
            pushWall               = p[Keys.PUSH_WALL]               ?: true,
            pushGifts              = p[Keys.PUSH_GIFTS]              ?: true,
            pushOther              = p[Keys.PUSH_OTHER]              ?: true,
            pushPollingIntervalSec = p[Keys.PUSH_POLLING_INTERVAL]   ?: 120,
            pushLastSeenKeys       = p[Keys.PUSH_LAST_SEEN_KEYS]     ?: "",
            // #COMMUNITY-POSTS: тумблер и seenKeys постов сообществ.
            communityPostPushEnabled = p[Keys.COMMUNITY_POST_PUSH_ENABLED] ?: true,
            communityPostsSeenKeys   = p[Keys.COMMUNITY_POSTS_SEEN_KEYS] ?: "",
            // #COMMUNITY-POSTS: цвет уведомлений постов сообществ (ARGB int,
            // default серый 0x9E9E9E; НЕ 0 — чтобы не спутать с «системный»).
            communityPostColor       = p[Keys.COMMUNITY_POST_COLOR]     ?: 0x9E9E9E,
            // #DOZE-RELIABILITY: время последнего показа battery-exemption запроса.
            batteryExemptionAskedAt  = p[Keys.BATTERY_EXEMPTION_ASKED_AT] ?: 0L,

            // §42.2 #PUSH-ENHANCED: расширенные настройки отображения/группировки.
            // Авто-скрытие (0 = никогда, иначе ms до auto-cancel).
            pushAutoDismissMs      = p[Keys.PUSH_AUTO_DISMISS_MS]     ?: 0L,
            // Режим превью: "full" / "sender_only" / "hidden".
            pushPreviewMode        = p[Keys.PUSH_PREVIEW_MODE]        ?: "full",
            // Длина превью текста (0/40/80/160 символов).
            pushPreviewLength      = p[Keys.PUSH_PREVIEW_LENGTH]      ?: 80,
            // Quiet hours (не беспокоить).
            pushQuietHoursEnabled  = p[Keys.PUSH_QUIET_HOURS_ENABLED] ?: false,
            pushQuietHoursStart    = p[Keys.PUSH_QUIET_HOURS_START]   ?: 1320,  // 22:00
            pushQuietHoursEnd      = p[Keys.PUSH_QUIET_HOURS_END]     ?: 480,   // 08:00
            // Визуальные опции.
            pushShowAvatar         = p[Keys.PUSH_SHOW_AVATAR]         ?: true,
            pushShowBigPicture     = p[Keys.PUSH_SHOW_BIG_PICTURE]    ?: true,
            pushSoundEnabled       = p[Keys.PUSH_SOUND_ENABLED]       ?: true,
            pushVibrationEnabled   = p[Keys.PUSH_VIBRATION_ENABLED]   ?: true,
            pushLedColor           = p[Keys.PUSH_LED_COLOR]           ?: 0,     // 0=system
            // Группировка.
            // §42.6 #PUSH-NO-GROUP-DEFAULT: default изменён с "category" на "none".
            // При "category" 3+ уведомления сворачиваются в стопку "N новых лайков" —
            // чтобы увидеть отдельные посты, нужен pinch-out (жест двумя пальцами),
            // который почти никто не знает. Тап по стопке открывает экран уведомлений,
            // а не отдельные посты. Default "none" = каждое уведомление отдельно,
            // каждое напрямую тапаемое со своим deep-link.
            pushGroupingMode       = p[Keys.PUSH_GROUPING_MODE]       ?: "none",
            pushGroupThreshold     = p[Keys.PUSH_GROUP_THRESHOLD]     ?: 3,
            // Кнопки действий в уведомлении.
            pushActionButtons      = p[Keys.PUSH_ACTION_BUTTONS]      ?: true,
            // §46 #REMOTE-INPUT: кнопка «Ответить» с RemoteInput (прямой ответ
            // из шторки для comment/reply уведомлений). Default true.
            pushReplyButton        = p[Keys.PUSH_REPLY_BUTTON]        ?: true,
            // Список заглушённых пользователей (CSV).
            pushPerUserMuted       = p[Keys.PUSH_PER_USER_MUTED]      ?: "",
            // Задержка перед показом (grace period, 0 = сразу).
            pushShowDelayMs        = p[Keys.PUSH_SHOW_DELAY_MS]       ?: 0L,
            // §42.3 #PUSH-SOURCE-FILTER: фильтр по источнику (кто/что).
            pushFromCommunities    = p[Keys.PUSH_FROM_COMMUNITIES]    ?: true,
            pushFromUsers          = p[Keys.PUSH_FROM_USERS]          ?: true,
            // §49.5.1 #SAFETY-NET-ALERTS (2026-08-04): alerts о подозрительных
            // входах (новое устройство/город). Poller дергает accountPersonal.
            // getSecurityAlerts каждые 10 мин. Default true — proactive security.
            // Связано с Fix #340 LongPollKeepAliveService (poller работает в фоне).
            pushSafetyNetAlerts    = p[Keys.PUSH_SAFETY_NET_ALERTS]   ?: true,
            // §49.5.1: интервал polling SecurityAlerts (минуты, default 10).
            safetyNetPollIntervalMin = p[Keys.SAFETY_NET_POLL_INTERVAL] ?: 10,
            // Fix #390 #NOTIFY-MODES (волна 29): режим уведомлений — какие всплывающие
            // показывать. Константы companion: NOTIFY_MODE_MESSAGES_ONLY (0) /
            // NOTIFY_MODE_ALL (1) / NOTIFY_MODE_COMMUNITIES_ONLY (2) / NOTIFY_MODE_SILENT (3).
            // Default 1 (ALL) = прежнее поведение (показывать всё, со звуком).
            notifyMode = p[Keys.NOTIFY_MODE] ?: NOTIFY_MODE_ALL,
            // Fix #390 #NOTIFY-MODES: звук/вибрация УВЕДОМЛЕНИЙ ОТ СООБЩЕСТВ
            // (и новостных parentOwnerId<0, и канальных peerId<0) в режимах,
            // где они показываются (1/2). Default true — как у сообщений.
            notifyCommunitiesSound = p[Keys.NOTIFY_COMMUNITIES_SOUND] ?: true,
            notifyCommunitiesVibration = p[Keys.NOTIFY_COMMUNITIES_VIBRATION] ?: true,
            // #MSG-PRIORITY: личные сообщения обходят DND (высокий приоритет). Default TRUE —
            // юзер хочет, чтобы сообщения всегда всплывали. Выключает → messages вместо
            // messages_priority (подчиняется DND/quiet-hours как раньше).
            messagesHighPriority = p[Keys.MESSAGES_HIGH_PRIORITY] ?: true,
            // P0.3 #SERVER-DND: кэш server-side silent_until. 0 = DND выключен
            // (или ещё не опрошен). Обновляется NotificationsPoller каждые ~2 мин.
            silentUntil = p[Keys.SILENT_UNTIL] ?: 0L,
            // W30-3 #VIDEO-BG-PLAYER: шаг прокрутки фонового видео-плеера
            // (кнопки «±N сек» на lock-screen/в уведомлении). Секунды, default 10.
            videoSeekStepSec = p[Keys.VIDEO_SEEK_STEP_SEC] ?: 10,
            // #VIDEO-BG-TOGGLE (волна 39): включение/отключение фонового
            // воспроизведения видео. Default true — прежнее поведение (видео
            // продолжает играть при сворачивании). При false ON_STOP ставит
            // видео на паузу и foreground-сервис не поднимается.
            videoBackgroundPlay = p[Keys.VIDEO_BG_PLAY] ?: true,
            // #PLYR-PATTERNS: сохранённая скорость воспроизведения видео
            // (0.25..4.0, default 1.0). Читается в VideoPlayerScreen при открытии,
            // пишется при смене скорости в VKSettingsPopup. Default 1.0 —
            // прежнее поведение (1x) для новых/мигрировавших установок.
            videoPlaybackRate = p[Keys.VIDEO_PLAYBACK_RATE] ?: 1.0f,
            // #CTRL-COLOR (2026-12-21): цвет элементов управления видео-плеера
            // (значки/полоса прокрутки/время). Ключ пресета из VideoControlsTheme.
            // #CTRL-GREEN (2026-12-22): дефолт сменён "auto" → "green" (запрос
            // пользователя — зелёные контролы); "auto" остался пресетом в настройках.
            videoControlsColor = p[Keys.VIDEO_CONTROLS_COLOR] ?: "green",
            // Волна 31 #AUDIO-BG-PAGER: чекпоинт фоновой пагинации «Моя музыка».
            // Серверный offset последней успешной страницы (0 = не начинали/новая
            // библиотека) — после перезапуска процесса пейджер продолжает с него
            // (не сбрасывается). Исключение DataStore-дефолт-маппинга (?:) —
            // прецедент videoSeekStepSec выше.
            myMusicPagedOffset = p[Keys.MY_MUSIC_PAGED_OFFSET] ?: 0,
            myMusicTotal = p[Keys.MY_MUSIC_TOTAL] ?: 0,
            // Волна 43 #UPDATER-SOURCE (docs/UPDATER-PLAN.md волна A): сменный
            // источник обновлений. Пустой URL = встроенный дефолт (константа
            // UpdaterManager.DEFAULT_MANIFEST_URL) — так старые установки
            // остаются на штатном источнике без миграций.
            updateManifestUrl = p[Keys.UPDATE_MANIFEST_URL] ?: "",
            updateToken = p[Keys.UPDATE_TOKEN] ?: "",
            updateAutostartCheck = p[Keys.UPDATE_AUTOSTART_CHECK] ?: false,
            updateLastCheckMs = p[Keys.UPDATE_LAST_CHECK_MS] ?: 0L,
            updateSkippedCode = p[Keys.UPDATE_SKIPPED_CODE] ?: 0,
            updateEtag = p[Keys.UPDATE_ETAG] ?: "",
            // Волна 45 #UPDATER-ROLLBACK: кэш сырого JSON манифеста (список версий
            // доступен сразу после перезапуска процесса, без сети).
            updateLastManifestJson = p[Keys.UPDATE_LAST_MANIFEST_JSON] ?: "",
            // #CALLS: queuev4 credential (ввод вручную из localStorage).
            callsQueueKey = p[Keys.CALLS_QUEUE_KEY] ?: "",
            callsQueueTs = p[Keys.CALLS_QUEUE_TS] ?: 0L,
            callsSessionKey = p[Keys.CALLS_SESSION_KEY] ?: "",
            callsSessionUid = p[Keys.CALLS_SESSION_UID] ?: 0L,
            callsSessionSecret = p[Keys.CALLS_SESSION_SECRET] ?: "",
            callsCallToken = p[Keys.CALLS_CALL_TOKEN] ?: "",
            callsVideoRx = p[Keys.CALLS_VIDEO_RX] ?: true,
            music2Enabled = p[Keys.MUSIC2_ENABLED] ?: false,
            // #MESSAGES2-TOGGLE (2026-12-01): показ дубля раздела «Сообщения 2» в боковой
            // панели (тот же список диалогов, что и MessagesScreen). Default false —
            // раздел скрыт, пункт появляется только когда тумблер включён (в «Разработке»).
            messages2Enabled = p[Keys.MESSAGES2_ENABLED] ?: false,
            // #SETTINGS-DEVTAB (2026-10-14): глобальный kill-switch звонков (default false).
            callsEnabled = p[Keys.CALLS_ENABLED] ?: false,
            // #AUTH2 (2026-10-17): «Авторизация 2» — альтернативный флоу входа (прямой HTTP).
            // Default true (2026-10-20) — тумблер в «Разработке» включён, пока пользователь
            // явно его не выключил (сохранённое значение приоритетнее). Только ручной вход.
            authV2Enabled = p[Keys.AUTH_V2_ENABLED] ?: true,
            // #AUTH-SWAP: видимость кнопки «Войти через VK» (default false — скрыта;
            // включается тумблером «Авторизация» в Разработка). See LandingScreen.
            authV1Enabled = p[Keys.AUTH_V1_ENABLED] ?: false,
            authV2HintDisabled = p[Keys.AUTH_V2_HINT_DISABLED] ?: false,
            // #CALLS-SYMMETRIC (01.09): видеозаглушка наружу — симметричный звонок.
            // Default true: следующий Wi-Fi-тест решает гипотезу пользователя.
            callsVideoTx = p[Keys.CALLS_VIDEO_TX] ?: false,
            // #CALLS-SWDECODE (01.09): принудительный SW-декодер — диагностика
            // чёрного экрана при доказанном рендере (TextureView, 1354 кадра).
            callsVideoSwDecode = p[Keys.CALLS_VIDEO_SW_DECODE] ?: false,
            // #CALLS-AEC-TOGGLE (2026-09-23): аппаратное эхоподавление (AEC) и
            // шумоподавление (NS) аудиодвижка звонков. Default true — эхо-репорт
            // юзера: у заглушенного абонента было слышно собственное эхо.
            callsEchoCancel = p[Keys.CALLS_ECHO_CANCEL] ?: true,
            // #CALLS-DNS-PIN: ручной IPv4 для пина okcdn-доменов звонков.
            // Пустая строка = авто (встроенный 155.212.204.12). Потребитель —
            // Dns-объект OkHttpClient в SovaApp.onCreate (lookup читает
            // prefsSnapshot на каждое новое соединение — применяется без
            // перезапуска). Оператор-дефолт — file-стиль соседей по маппингу.
            callsDnsPinIp = p[Keys.CALLS_DNS_PIN_IP] ?: "",
            callsApiKeyWarningShown = p[Keys.CALLS_API_KEY_WARNING_SHOWN] ?: false,
            // Волна 45-д #SETTINGS-CRYPTO: шифровать ли файл экспорта настроек
            // (код спрашивается в диалоге при экспорте, НЕ хранится нигде).
            // Импорт всегда умеет оба формата: зашифрованный файл по заголовку
            // формата 2 сам откроет диалог ввода кода, тумблер роли не играет.
            settingsExportEncrypt = p[Keys.SETTINGS_EXPORT_ENCRYPT] ?: false,
            // #PERSIST-LOG (Task 6-LOGGER-INFRA): тумблер «Беспрерывное логирование»
            // (Настройки → Разработка). UI mirror в DataStore — runtime source of truth
            // хранится в PersistentLogger (SharedPreferences "sova_prefs", синхронный read).
            persistLogEnabled = p[Keys.PERSIST_LOG_ENABLED] ?: false,
            // #AUDIO-WEB-HEADERS: читаем из prefs с defaults из HAR #53.
            audioSecChUa = p[Keys.AUDIO_HEADER_SEC_CH_UA] ?: SovaPrefs.AUDIO_SEC_CH_UA_DEFAULT,
            audioSecChUaMobile = p[Keys.AUDIO_HEADER_SEC_CH_UA_MOBILE] ?: SovaPrefs.AUDIO_SEC_CH_UA_MOBILE_DEFAULT,
            audioSecChUaPlatform = p[Keys.AUDIO_HEADER_SEC_CH_UA_PLATFORM] ?: SovaPrefs.AUDIO_SEC_CH_UA_PLATFORM_DEFAULT,
            audioSecGpc = p[Keys.AUDIO_HEADER_SEC_GPC] ?: SovaPrefs.AUDIO_SEC_GPC_DEFAULT,
            audioPriority = p[Keys.AUDIO_HEADER_PRIORITY] ?: SovaPrefs.AUDIO_PRIORITY_DEFAULT,
            // #DEAD-CODE-REMOVAL (2026-10-27): audioAcceptEncoding удалён —
            // WebAcceptEncodingInterceptor хардкодит и всегда overwrite, в HTTP не попадало.
        )
    }

    suspend fun setNewsAdsBlocked(v: Boolean)            = put(Keys.NEWS_ADS_BLOCKED, v)
    suspend fun setNewsRepostsHidden(v: Boolean)         = put(Keys.NEWS_REPOSTS_HIDDEN, v)
    suspend fun setNewsPromoHidden(v: Boolean)           = put(Keys.NEWS_PROMO_HIDDEN, v)
    suspend fun setNewsCollapsePostText(v: Boolean)      = put(Keys.NEWS_COLLAPSE_POST_TEXT, v)
    /** NEWS-TIMER: интервал фонового опроса newsfeed.get (сек). */
    suspend fun setNewsPollIntervalSec(v: Int)         = put(Keys.NEWS_POLL_INTERVAL_SEC, v.coerceAtLeast(120))
    /** NEWS-AUTO-OFF: «Не обновлять новости автоматически». */
    suspend fun setNewsAutoRefreshOff(v: Boolean)      = put(Keys.NEWS_AUTO_REFRESH_OFF, v)

    suspend fun setThemeDark(v: Boolean)                 = put(Keys.THEME_DARK, v)
    suspend fun setThemeAccentIndex(v: Int)              = put(Keys.THEME_ACCENT_INDEX, v)
    suspend fun setThemeDynamic(v: Boolean)              = put(Keys.THEME_DYNAMIC, v)
    /** #MONET-HYBRID: гибридный режим Material You (dynamic surface + accent primary). */
    suspend fun setThemeMonetHybrid(v: Boolean)          = put(Keys.THEME_MONET_HYBRID, v)
    suspend fun setFontScale(v: Int)                     = put(Keys.FONT_SCALE, v)
    /** Fix #UISCALE: масштаб всего интерфейса (кнопки/панели/текст), 0.75..1.3. */
    suspend fun setUiScale(v: Float)                     = put(Keys.UI_SCALE, v)
    /** Fix #224: скорость анимаций интерфейса (0..100). 0 = выключены. */
    suspend fun setInterfaceAnimSpeed(v: Int)            = put(Keys.INTERFACE_ANIM_SPEED, v)
    suspend fun setUiFixBottomBar(v: Boolean)            = put(Keys.UI_FIX_BOTTOM_BAR, v)
    /** #DRAWER-RIGHT-SIDE: боковое меню справа (RTL-якорь ModalNavigationDrawer). */
    suspend fun setUiDrawerOnRight(v: Boolean)           = put(Keys.UI_DRAWER_ON_RIGHT, v)
    suspend fun setUiHomeEnabled(v: Boolean)             = put(Keys.UI_HOME_ENABLED, v)
    suspend fun setUiHomeRoute(v: String)                = put(Keys.UI_HOME_ROUTE, v)
    /** Fix #228: масштаб стикер-фото (0..40, % увеличения от оригинала). */
    suspend fun setStickerPhotoScale(v: Int)             = put(Keys.STICKER_PHOTO_SCALE, v)
    /** Fix #237: показ плавающего значка логирования. */
    suspend fun setShowLogFab(v: Boolean)                = put(Keys.SHOW_LOG_FAB, v)
    /**
     * #PERSIST-LOG (Task 6-LOGGER-INFRA): тумблер «Беспрерывное логирование».
     * UI mirror в DataStore (для Snapshot/SettingsScreen). Runtime source of
     * truth — PersistentLogger (SharedPreferences "sova_prefs", синхронный read
     * при раннем старте SovaApp.onCreate). UI при переключении тумблера обязан
     * писать в ОБА хранилища: [setPersistLogEnabled] + [re.pinok.util.PersistentLogger.setEnabled].
     */
    suspend fun setPersistLogEnabled(v: Boolean)         = put(Keys.PERSIST_LOG_ENABLED, v)

    // #AUDIO-WEB-HEADERS: setters для 5 browser headers (UI «headers»).
    // Accept-Encoding убран (WebAcceptEncodingInterceptor хардкодит).
    suspend fun setAudioSecChUa(v: String)          = put(Keys.AUDIO_HEADER_SEC_CH_UA, v)
    suspend fun setAudioSecChUaMobile(v: String)    = put(Keys.AUDIO_HEADER_SEC_CH_UA_MOBILE, v)
    suspend fun setAudioSecChUaPlatform(v: String) = put(Keys.AUDIO_HEADER_SEC_CH_UA_PLATFORM, v)
    suspend fun setAudioSecGpc(v: String)            = put(Keys.AUDIO_HEADER_SEC_GPC, v)
    suspend fun setAudioPriority(v: String)         = put(Keys.AUDIO_HEADER_PRIORITY, v)
    /** Сбросить все 5 audio headers к defaults (HAR #53). */
    suspend fun resetAudioHeaders() {
        put(Keys.AUDIO_HEADER_SEC_CH_UA, AUDIO_SEC_CH_UA_DEFAULT)
        put(Keys.AUDIO_HEADER_SEC_CH_UA_MOBILE, AUDIO_SEC_CH_UA_MOBILE_DEFAULT)
        put(Keys.AUDIO_HEADER_SEC_CH_UA_PLATFORM, AUDIO_SEC_CH_UA_PLATFORM_DEFAULT)
        put(Keys.AUDIO_HEADER_SEC_GPC, AUDIO_SEC_GPC_DEFAULT)
        put(Keys.AUDIO_HEADER_PRIORITY, AUDIO_PRIORITY_DEFAULT)
    }
    /** CHAN-PREFS: показ блока «Рекомендации в каналах» в разделе каналов. */
    suspend fun setChannelRecEnabled(v: Boolean)         = put(Keys.CHANNEL_REC_ENABLED, v)
    /** CHAN-PREFS: показ кнопки «Найти канал» в разделе каналов. */
    suspend fun setChannelFindEnabled(v: Boolean)        = put(Keys.CHANNEL_FIND_ENABLED, v)
    /**
     * #LOG-CATEGORIES (2026-08-04): множество имён ОТКЛЮЧЕННЫХ категорий логов.
     * Каждое имя — это LogCategory.name (enum).
     * #LOG-CATEGORIES-DEFAULT-CRITICAL (2026-08-05): default =
     * AppLog.NON_CRITICAL_CATEGORY_NAMES — включены только AUTH+SYSTEM+NETWORK.
     * Сохраняется в DataStore, загружается в SovaApp.onCreate и применяется
     * через AppLog.applyDisabledCategories().
     *
     * Внимание: заменяет множество целиком (не merge). UI передаёт полный
     * список отключенных категорий на каждое изменение тумблера.
     */
    suspend fun setLogCategoriesDisabled(v: Set<String>) = put(Keys.LOG_CATEGORIES_DISABLED, v)
    /**
     * #LOG-SECTIONS (волна 31-f): CSV выключенных секций логов
     * ("" = все секции включены). Пишет SettingsScreen LoggingTab;
     * гейт применяется немедленно вызовом AppLog.setDisabledSections()
     * сразу после записи (парсинг CSV — в app-слое, core/data логики
     * не содержит).
     */
    suspend fun setLogSectionsOff(v: String) = put(Keys.LOG_SECTIONS_OFF, v)
    /** #LOG-ERRORS-ONLY: quiet mode - only ERROR is recorded. */
    suspend fun setLogErrorsOnly(v: Boolean) = put(Keys.LOG_ERRORS_ONLY, v)
    /** #LOG-CONFIG (2026-10-01): max размер файла лога в байтах (default 2 MiB). */
    suspend fun setLogMaxSizeBytes(v: Long) = put(Keys.LOG_MAX_SIZE_BYTES, v)
    /** #LOG-CONFIG (2026-10-01): срок хранения логов в днях (0 = выкл). */
    suspend fun setLogRetentionDays(v: Int) = put(Keys.LOG_RETENTION_DAYS, v)
    /** #LOG-CONFIG (2026-10-01): автоочистка логов (default false). */
    suspend fun setLogAutoClean(v: Boolean) = put(Keys.LOG_AUTO_CLEAN, v)
    /** #LOG-CONFIG (2026-10-01): ёмкость буфера логов (default 4000). */
    suspend fun setLogBufferCapacity(v: Int) = put(Keys.LOG_BUFFER_CAPACITY, v)
    /** #238: показ FAB «подняться в верх ленты» в FeedScreen. */
    suspend fun setFeedShowScrollFab(v: Boolean)         = put(Keys.FEED_SHOW_SCROLL_FAB, v)
    /** #FEED-FILTER-TOGGLE: показывать панель разделов ленты. */
    suspend fun setFeedShowFilter(v: Boolean)             = put(Keys.FEED_SHOW_FILTER, v)
    /** #FEED-CAROUSEL (19-A): карусель фото в ленте (default true). */
    suspend fun setFeedCarouselEnabled(v: Boolean)      = put(Keys.FEED_CAROUSEL_ENABLED, v)
    /** Fix #360 #PROFILE-SUGGEST-TOGGLE: показывать блок «Возможно, вы знакомы» в профиле (default false). */
    suspend fun setProfileFriendSuggestions(v: Boolean) = put(Keys.PROFILE_FRIEND_SUGGESTIONS, v)
    /** #NET-SWITCH-POPUP: включить/выключить popup переключения сети. */
    suspend fun setNetSwitchPopupEnabled(v: Boolean)    = put(Keys.NET_SWITCH_POPUP_ENABLED, v)

    suspend fun setPrivacyOfflineMode(v: Boolean)        = put(Keys.PRIVACY_OFFLINE, v)
    suspend fun setPrivacyDeviceMask(v: Boolean)         = put(Keys.PRIVACY_DEVICE_MASK, v)
    suspend fun setPrivacyAntiTelemetry(v: Boolean)      = put(Keys.PRIVACY_ANTI_TELEMETRY, v)
    suspend fun setPrivacyHideLastSeen(v: Boolean)       = put(Keys.PRIVACY_HIDE_LAST_SEEN, v)

    suspend fun setMsgDnr(v: Boolean)                    = put(Keys.MSG_DNR, v)
    suspend fun setMsgDnt(v: Boolean)                    = put(Keys.MSG_DNT, v)
    suspend fun setMsgUndelete(v: Boolean)               = put(Keys.MSG_UNDELETE, v)
    suspend fun setMsgUnedit(v: Boolean)                 = put(Keys.MSG_UNEDIT, v)
    /** P0.1: show «N печатает…» in ChatDetailScreen TopAppBar subtitle. */
    suspend fun setMsgTypingIndicator(v: Boolean)        = put(Keys.MSG_TYPING_INDICATOR, v)
    /** P0.3: pinned message bar + pin/unpin in context menu. */
    suspend fun setMsgPinBar(v: Boolean)                 = put(Keys.MSG_PIN_BAR, v)
    suspend fun setMsgShowFavorites(v: Boolean)          = put(Keys.MSG_SHOW_FAVORITES, v)
    /** P1.3: message grouping — объединение последовательных сообщений. */
    suspend fun setMsgGrouping(v: Boolean)               = put(Keys.MSG_GROUPING, v)
    /** P1.1: date separators между сообщениями разных дней. */
    suspend fun setMsgDateSeparators(v: Boolean)         = put(Keys.MSG_DATE_SEPARATORS, v)
    /** P1.1: unread divider перед первым непрочитанным сообщением. */
    suspend fun setMsgUnreadDivider(v: Boolean)          = put(Keys.MSG_UNREAD_DIVIDER, v)
    /** P1.1: scroll-to-bottom FAB при прокрутке вверх. */
    suspend fun setMsgScrollFab(v: Boolean)              = put(Keys.MSG_SCROLL_FAB, v)
    /** P1.2: reply via swipe — свайп для ответа на сообщение. */
    suspend fun setMsgSwipeReply(v: Boolean)             = put(Keys.MSG_SWIPE_REPLY, v)
    /** P2.6: read receipts (✓/✓✓) — статус прочтения. */
    suspend fun setMsgReadReceipts(v: Boolean)           = put(Keys.MSG_READ_RECEIPTS, v)
    /** P1.4: search + tabs в MessagesScreen. */
    suspend fun setMsgSearch(v: Boolean)                 = put(Keys.MSG_SEARCH, v)
    /** #MSG-TAB-TOGGLES (2026-10-16): вкладка «Чаты» в MessagesScreen. */
    suspend fun setMsgShowChatsTab(v: Boolean)           = put(Keys.MSG_SHOW_CHATS_TAB, v)
    /** #MSG-TAB-TOGGLES (2026-10-16): вкладка «Каналы» в MessagesScreen. */
    suspend fun setMsgShowChannelsTab(v: Boolean)        = put(Keys.MSG_SHOW_CHANNELS_TAB, v)
    /** P2.5: multi-select mode — выделение нескольких сообщений. Opt-in. */
    suspend fun setMsgMultiSelect(v: Boolean)            = put(Keys.MSG_MULTI_SELECT, v)
    /** P3.5: multi-file upload — до 10 фото за раз. */
    suspend fun setMsgMultiFile(v: Boolean)              = put(Keys.MSG_MULTI_FILE, v)
    /** P3.6: dual send/mic button — state machine. Opt-in. */
    suspend fun setMsgDualButton(v: Boolean)             = put(Keys.MSG_DUAL_BUTTON, v)
    /** P3.2: mute/unmute chat — toggle уведомлений. */
    suspend fun setMsgMute(v: Boolean)                   = put(Keys.MSG_MUTE, v)
    /** P3.1: ChatInfo screen — отдельный экран информации о чате. */
    suspend fun setMsgChatInfo(v: Boolean)               = put(Keys.MSG_CHAT_INFO, v)
    /** P3.4: channel mode — отдельный UX для каналов (broadcast). */
    suspend fun setMsgChannelMode(v: Boolean)            = put(Keys.MSG_CHANNEL_MODE, v)
    /** P3.3: folders system — включение папок диалогов. */
    suspend fun setMsgFolders(v: Boolean)                = put(Keys.MSG_FOLDERS, v)
    /** P3.3: JSON-сериализованный список ChatFolder (source of truth). */
    suspend fun setMsgFoldersData(v: String)             = put(Keys.MSG_FOLDERS_DATA, v)
    /** Fix #276: JSON-массив peer_id закреплённых диалогов (в порядке). */
    suspend fun setPinnedConvsData(v: String)            = put(Keys.PINNED_CONVS_DATA, v)
    /** Fix #356 #MSG-ARCHIVE: JSON-массив peer_id архивных диалогов. */
    suspend fun setArchivedConvsData(v: String)          = put(Keys.ARCHIVED_CONVS_DATA, v)
    /** Fix #392 #IM-LOCAL-PIN: персист порядка закреплённых диалогов (List<Long> → JSON, атомарный put). */
    suspend fun setImPinnedDialogs(peerIds: List<Long>)  = put(Keys.IM_PINNED_DIALOGS, imPinnedGson.toJson(peerIds))

    // #PIN-ALL-TABS (2026-11-24): кастомный порядок незакреплённых диалогов.
    suspend fun setImUnpinnedOrder(peerIds: List<Long>) = put(Keys.IM_UNPINNED_ORDER, imPinnedGson.toJson(peerIds))

    // #IM-FREE-REORDER (2026-12-01): тумблер «Свободное перемещение диалогов».
    suspend fun setImFreeReorder(enabled: Boolean) = put(Keys.IM_FREE_REORDER, enabled)

    // ─── #IM-CHANNEL-FIX (56-b-5): кэш «уведомления канала включены» ───
    // Source of truth — ключ Keys.CHANNEL_NOTIF_ENABLED (CSV peer_id каналов,
    // для которых пуш разрешён ЯВНО: тумблером в футере канала или серверным
    // is_enabled=true при первичном merge). Канал ОТСУТСТВУЮЩИЙ в кэше = молчит
    // (дефолт VK web). Читатели: Snapshot.channelNotifEnabledIds (SovaApp),
    // ChatDetailScreen (реактивный стейт футера).

    /**
     * #IM-CHANNEL-FIX (56-b-5): добавить каналы в белый список пуша.
     * Вызывается MessagesScreen после первичного merge каналов (записи Chat с
     * channelNotificationsEnabled==true). No-op если добавлять нечего —
     * без лишней DataStore-записи на каждый refresh.
     */
    suspend fun addChannelNotifEnabledIds(peerIds: List<Long>) {
        if (peerIds.isEmpty()) return
        val raw = ds.data.first()[Keys.CHANNEL_NOTIF_ENABLED]
        val current = parseChannelNotifIds(raw ?: "").toMutableSet()
        val newOnes = peerIds.filter { pid -> !current.contains(pid) }
        if (newOnes.isEmpty()) return
        current.addAll(newOnes)
        put(Keys.CHANNEL_NOTIF_ENABLED, current.joinToString(","))
        AppLog.i("SovaPrefs", "#IM-CHANNEL-FIX: channel notif cache +${newOnes.size} (total ${current.size})")
    }

    /**
     * #IM-CHANNEL-FIX (56-b-5): включить/выключить уведомления ОДНОГО канала
     * (тумблер футера канала в ChatDetailScreen). enabled=false убирает peer
     * из кэша → канал снова молчит. No-op при повторной установке того же стейта.
     */
    suspend fun setChannelNotifEnabled(peerId: Long, enabled: Boolean) {
        val raw = ds.data.first()[Keys.CHANNEL_NOTIF_ENABLED]
        val current = parseChannelNotifIds(raw ?: "").toMutableSet()
        val changed = if (enabled) current.add(peerId) else current.remove(peerId)
        if (!changed) return
        put(Keys.CHANNEL_NOTIF_ENABLED, current.joinToString(","))
        AppLog.i("SovaPrefs", "#IM-CHANNEL-FIX: channel notif cache peer=$peerId enabled=$enabled (total ${current.size})")
    }

    /** #IM-CHANNEL-FIX (56-b-5): безопасный парс CSV peer_id ("-123,-456" → Set<Long>). */
    private fun parseChannelNotifIds(raw: String): Set<Long> {
        if (raw.isBlank()) return emptySet()
        // toLongOrNull — без исключений: битый элемент просто пропускается
        // (NULL-ЯВНО: никаких throw из парсера префов).
        return raw.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
    }

    // ─── Волна 40 #BOOKMARKS-TRACKS: локальные закладки треков ───
    // Отдельный ключ ВНЕ Snapshot (паттерн #CALLS-SNAP ниже: не расширять большой
    // data-класс Snapshot — FeedScreen строит dummy-копию конструктором, урок
    // Fix #276/#356). Читается отдельным флоу, пишется сеттером;
    // source of truth — TrackBookmarksRepository (JSON-массив Track).

    /** Волна 40 #BOOKMARKS-TRACKS: JSON-массив локально заложенных треков ("" = ключа ещё нет). */
    val trackBookmarksData: Flow<String> = ds.data.map { p ->
        // NULL-ЯВНО: отсутствие ключа — тривиальный фолбэк на дефолт
        val raw = p[Keys.TRACK_BOOKMARKS_DATA]
        if (raw == null) "" else raw
    }

    /** Волна 40 #BOOKMARKS-TRACKS: сохранить локальные закладки треков (атомарный put). */
    suspend fun setTrackBookmarksData(v: String) = put(Keys.TRACK_BOOKMARKS_DATA, v)

    // ─── #CALLS-SNAP (2026-09-05): Этап А3 плана «звонки.перенос.план.md» ───
    // Конфигурация сайдбара раздела «Звонки» («Настройка пунктов меню»):
    // CSV "TAB:1,TAB:0" в порядке отображения (TAB — имя CallsTab из
    // :feature:calls); пустая строка = конфигурация по умолчанию.
    // Отдельный ключ ВНЕ Snapshot — чтобы не расширять большой data-класс
    // (FeedScreen передаёт initial-копию целиком, урок themeMonetHybrid):
    // читается отдельным флоу, пишется сеттером.

    /** #CALLS-SNAP: конфигурация сайдбара «Звонков» (CSV, "" = дефолт). */
    val callsSidebarCfg: Flow<String> = ds.data.map { p ->
        // NULL-ЯВНО: отсутствие ключа — тривиальный фолбэк на дефолт
        val raw = p[Keys.CALLS_SIDEBAR_CFG]
        if (raw == null) "" else raw
    }

    /** #CALLS-SNAP: сохранить конфигурацию сайдбара «Звонков». */
    suspend fun setCallsSidebarCfg(v: String)            = put(Keys.CALLS_SIDEBAR_CFG, v)

    // ─── #CALLS-Z (2026-09-05): Этап З плана «звонки.перенос.план.md» — З2 ───
    // Устройства по умолчанию и шумодав по умолчанию для звонков.
    // Потребитель — Этап Ж4 (media-панель активного звонка: выбор устройства
    // Android / AudioDeviceManager / BT-маршрутизация / конфиг WebRTC APM).
    // Отдельные ключи ВНЕ Snapshot-класса (урок themeMonetHybrid, паттерн
    // calls_sidebar_cfg выше: большой data-класс не расширяем, читается
    // отдельным флоу, пишется сеттером).

    /**
     * #CALLS-Z: микрофон по умолчанию. Значение — «type:address» из
     * AudioDeviceInfo (AudioManager.GET_DEVICES_INPUTS; type — числовой тип,
     * address — стабильный идентификатор: «bottom» у встр. микрофонов, MAC у BT).
     * Пустая строка = авто (выбор системой). Выбор и перечисление —
     * Настройки → Звонки (SettingsScreen.CallsDefaultDevicesCards).
     */
    val callsMicDefault: Flow<String> = ds.data.map { p ->
        // NULL-ЯВНО: отсутствие ключа — тривиальный фолбэк на дефолт
        val raw = p[Keys.CALLS_MIC_DEFAULT]
        if (raw == null) "" else raw
    }

    /** #CALLS-Z: сохранить микрофон по умолчанию («type:address», "" = авто). */
    suspend fun setCallsMicDefault(v: String)            = put(Keys.CALLS_MIC_DEFAULT, v)

    /**
     * #CALLS-Z: маршрут звука по умолчанию — «auto» | «speaker» | «earpiece» | «bt».
     * (Speakerphone/Earpiece/BT — из AudioManager; потребитель — Ж4.)
     */
    val callsRouteDefault: Flow<String> = ds.data.map { p ->
        val raw = p[Keys.CALLS_ROUTE_DEFAULT]
        if (raw == null) "auto" else raw
    }

    /** #CALLS-Z: сохранить маршрут звука по умолчанию. */
    suspend fun setCallsRouteDefault(v: String)          = put(Keys.CALLS_ROUTE_DEFAULT, v)

    /** #CALLS-Z: камера по умолчанию — «front» | «back» (CameraManager, LENS_FACING). */
    val callsCameraDefault: Flow<String> = ds.data.map { p ->
        val raw = p[Keys.CALLS_CAMERA_DEFAULT]
        if (raw == null) "front" else raw
    }

    /** #CALLS-Z: сохранить камеру по умолчанию. */
    suspend fun setCallsCameraDefault(v: String)         = put(Keys.CALLS_CAMERA_DEFAULT, v)

    /**
     * #CALLS-Z: шумодав по умолчанию — «AUTO» | «SIMPLE» | «NEURAL» (значения
     * web-бридга; в localStorage-дампе calls_video_options
     * noise_cancellation_mode = «NEURAL» — ui-срезы §9.4). Default «NEURAL».
     */
    val callsNoiseCancelDefault: Flow<String> = ds.data.map { p ->
        val raw = p[Keys.CALLS_NOISE_CANCEL_DEFAULT]
        if (raw == null) "NEURAL" else raw
    }

    /** #CALLS-Z: сохранить шумодав по умолчанию. */
    suspend fun setCallsNoiseCancelDefault(v: String)    = put(Keys.CALLS_NOISE_CANCEL_DEFAULT, v)
    /** P3.7: bubble-less дизайн — flat layout сообщений. */
    suspend fun setMsgBubbleless(v: Boolean)              = put(Keys.MSG_BUBBLELESS, v)
    /** #CHAT-APPEARANCE: независимый шрифт диалога. */
    suspend fun setChatFontOverride(v: Boolean)           = put(Keys.CHAT_FONT_OVERRIDE, v)
    suspend fun setChatFontSizeIndex(v: Int)              = put(Keys.CHAT_FONT_SIZE_INDEX, v)
    suspend fun setChatTextColorArgb(v: Int)              = put(Keys.CHAT_TEXT_COLOR_ARGB, v)
    /** #CHAT-BACKGROUND: независимый фон диалога. */
    suspend fun setChatBgOverride(v: Boolean)             = put(Keys.CHAT_BG_OVERRIDE, v)
    suspend fun setChatBgColorArgb(v: Int)                = put(Keys.CHAT_BG_COLOR_ARGB, v)
    /** #MSG-BUBBLE-COLOR: независимый цвет пузыря (рамки сообщения). */
    suspend fun setMsgBubbleColorOverride(v: Boolean)     = put(Keys.MSG_BUBBLE_COLOR_OVERRIDE, v)
    suspend fun setMsgBubbleColorArgb(v: Int)             = put(Keys.MSG_BUBBLE_COLOR_ARGB, v)
    /** P4.2: LongPoll backfill — восстановление пропущенных между сессиями событий. */
    suspend fun setMsgLpBackfill(v: Boolean)              = put(Keys.MSG_LP_BACKFILL, v)
    /** P4.1: LongPoll v14 — lp_version=14, mode=1226 (расширенные поля). */
    suspend fun setMsgLpV14(v: Boolean)                   = put(Keys.MSG_LP_V14, v)
    /** §52.5 Sprint A (P0): Modern Sync API — messages.getDiff (lp_version=21). */
    suspend fun setMsgModernSync(v: Boolean)              = put(Keys.MSG_MODERN_SYNC, v)
    /** P4.4: execute batching — группировка API-вызовов через VKScript. */
    suspend fun setMsgExecuteBatch(v: Boolean)            = put(Keys.MSG_EXECUTE_BATCH, v)
    /** P4.3: WebSocket transport для каналов (stub, недокументировано). */
    suspend fun setMsgWsChannels(v: Boolean)              = put(Keys.MSG_WS_CHANNELS, v)
    /** P4.2: сохранить последний ts LongPoll (для backfill). */
    suspend fun setLpLastTs(v: Long)                      = put(Keys.LP_LAST_TS, v)
    /** P4.2: сохранить последний pts LongPoll (для backfill). */
    suspend fun setLpLastPts(v: Long)                     = put(Keys.LP_LAST_PTS, v)
    /** P5.1: открывать ссылки из чата во внутреннем браузере (WebView). */
    suspend fun setOpenLinksInInternalBrowser(v: Boolean) = put(Keys.OPEN_LINKS_INTERNAL, v)

    suspend fun setCacheSizeMb(v: Long)                     = put(Keys.CACHE_SIZE_MB, v)
    suspend fun setCacheCustomPath(v: String)                = put(Keys.CACHE_CUSTOM_PATH, v)

    suspend fun setMusicDownloadPath(v: String)          = put(Keys.MUSIC_DOWNLOAD_PATH, v)
    suspend fun setVideoDownloadPath(v: String)          = put(Keys.VIDEO_DOWNLOAD_PATH, v)
    /** DL-EXTERNAL-ONLY: сеттер пути скачивания видео-историй. */
    suspend fun setStoryVideoDownloadPath(v: String)    = put(Keys.STORY_VIDEO_DOWNLOAD_PATH, v)
    /** DL-EXTERNAL-ONLY: сеттер пути скачивания clips. */
    suspend fun setClipDownloadPath(v: String)           = put(Keys.CLIP_DOWNLOAD_PATH, v)
    suspend fun setMusicHighQuality(v: Boolean)          = put(Keys.MUSIC_HQ, v)
    /** #AUD-NET: разрешение HQ на мобильной сети. */
    suspend fun setMusicHqOnMobile(v: Boolean)           = put(Keys.MUSIC_HQ_MOBILE, v)
    suspend fun setMusicBackgroundPlay(v: Boolean)       = put(Keys.MUSIC_BG_PLAY, v)
    /** #OFFLINE-TAB: установить формат сохранения аудио (M4A/MP3). */
    suspend fun setAudioFormat(v: AudioFormat)           = put(Keys.AUDIO_FORMAT, v.prefValue)
    suspend fun setAudioQuality(v: AudioQuality)          = put(Keys.AUDIO_QUALITY, v.prefValue)

    // ─── #AUDIO-BG (2026-12-19): «последний аудиотрек» для onPlaybackResumption ───
    // Восстановление воспроизведения по уведомлению/медиакнопке после убийства
    // процесса. Пишется атомарно одной ds.edit транзакцией (не 6 × put —
    // паттерн bulk-записей этого файла). Snapshot НЕ расширялся намеренно:
    // данные нужны только PlayerService — узкий reader audioLastTrack ниже.
    /** Снимок «последнего трека» — семантика полей см. PlayerService.persistLastTrack. */
    data class AudioLastTrack(
        val mediaId: String,
        val title: String,
        val artist: String,
        val source: String,
        val positionMs: Long,
        val updatedAt: Long,
    )

    /** #AUDIO-BG: сохранить «последний трек» целиком (смена трека). */
    suspend fun setAudioLastTrack(mediaId: String, title: String, artist: String, source: String, positionMs: Long, updatedAt: Long) {
        ds.edit { p ->
            p[Keys.AUDIO_LAST_MEDIA_ID] = mediaId
            p[Keys.AUDIO_LAST_TITLE] = title
            p[Keys.AUDIO_LAST_ARTIST] = artist
            p[Keys.AUDIO_LAST_SOURCE] = source
            p[Keys.AUDIO_LAST_POSITION_MS] = positionMs
            p[Keys.AUDIO_LAST_UPDATED_AT] = updatedAt
        }
    }

    /** #AUDIO-BG: обновить только позицию/время (пауза или остановка трека). */
    suspend fun setAudioLastPosition(positionMs: Long, updatedAt: Long) {
        ds.edit { p ->
            p[Keys.AUDIO_LAST_POSITION_MS] = positionMs
            p[Keys.AUDIO_LAST_UPDATED_AT] = updatedAt
        }
    }

    /** #AUDIO-BG: null — записи нет (восстановление уходит в дефолт «открыть приложение»). */
    suspend fun audioLastTrack(): AudioLastTrack? {
        val p = ds.data.first()
        val mediaId = p[Keys.AUDIO_LAST_MEDIA_ID] ?: return null
        return AudioLastTrack(
            mediaId = mediaId,
            title = p[Keys.AUDIO_LAST_TITLE] ?: "",
            artist = p[Keys.AUDIO_LAST_ARTIST] ?: "",
            source = p[Keys.AUDIO_LAST_SOURCE] ?: "",
            positionMs = p[Keys.AUDIO_LAST_POSITION_MS] ?: 0L,
            updatedAt = p[Keys.AUDIO_LAST_UPDATED_AT] ?: 0L,
        )
    }

    // ─── #SESSION-INTENT (2026-12-21): «последнее видео» для onPlaybackResumption ───
    // Видео-зеркало #AUDIO-BG выше: восстановление последнего видео по
    // медиакнопке/уведомлению, если сервис жив, а у плеера из VideoPlaybackBus
    // нет текущего item. Пишет VideoPlaybackService.saveLastVideoIfNeeded
    // (onDestroy/onTaskRemoved), читает VideoPlaybackService.onPlaybackResumption.
    // source — URI MediaItem (локальный файл или HLS URL) для повторной сборки;
    // key — ключ PlaybackPositionStore (позиция восстановится и оттуда).
    /** Снимок «последнего видео» — семантика полей см. VideoPlaybackService.saveLastVideoIfNeeded. */
    data class VideoLastTrack(
        val source: String,
        val title: String,
        val positionMs: Long,
        val key: String,
    )

    /** #SESSION-INTENT: сохранить «последнее видео» одной атомарной ds.edit транзакцией. */
    suspend fun saveVideoLastTrack(source: String, title: String, positionMs: Long, key: String) {
        ds.edit { p ->
            p[Keys.VIDEO_LAST_SOURCE] = source
            p[Keys.VIDEO_LAST_TITLE] = title
            p[Keys.VIDEO_LAST_POSITION_MS] = positionMs
            p[Keys.VIDEO_LAST_KEY] = key
        }
    }

    /** #SESSION-INTENT: null — записи нет (восстановление уходит в дефолт «открыть приложение»). */
    suspend fun videoLastTrack(): VideoLastTrack? {
        val p = ds.data.first()
        val source = p[Keys.VIDEO_LAST_SOURCE] ?: return null
        return VideoLastTrack(
            source = source,
            title = p[Keys.VIDEO_LAST_TITLE] ?: "",
            positionMs = p[Keys.VIDEO_LAST_POSITION_MS] ?: 0L,
            key = p[Keys.VIDEO_LAST_KEY] ?: "",
        )
    }

    /** §42.12 P1 #3: писать MP4 metadata теги. */
    suspend fun setWriteId3Tags(v: Boolean)             = put(Keys.WRITE_ID3_TAGS, v)
    /** §42.12 P2 #8: добавлять тексты из Genius в ©lyr. */
    suspend fun setWriteGeniusLyrics(v: Boolean)        = put(Keys.WRITE_GENIUS_LYRICS, v)
    /** §42.12 P2 #9: промо-комментарий в cmt. */
    suspend fun setWritePromoComment(v: Boolean)        = put(Keys.WRITE_PROMO_COMMENT, v)
    /** §42.12 P3 #11: метод конвертации siren (siren_transcoder/hls_native). */
    suspend fun setAudioConvertMethod(v: String)        = put(Keys.AUDIO_CONVERT_METHOD, v)
    /** §42.12 P1 #5: добавлять "NN. " префикс к имени файла в плейлисте. */
    suspend fun setNumTracksInPlaylist(v: Boolean)      = put(Keys.NUM_TRACKS_IN_PLAYLIST, v)
    suspend fun setVideoPreferredQuality(v: String)      = put(Keys.VIDEO_PREFERRED_QUALITY, v)
    /** Fix #387: предел качества видео на мобильной сети ("auto"/"480"/...). */
    suspend fun setMobileVideoQualityLimit(v: String)     = put(Keys.MOBILE_VIDEO_QUALITY_LIMIT, v)
    /** #VIDEO-AUTOPLAY: вкл/выкл автовоспроизведения видео при открытии. */
    suspend fun setVideoAutoplay(v: Boolean)            = put(Keys.VIDEO_AUTOPLAY, v)
    /** Fix #VIDEO-BLOCK-ADS: вкл/выкл блокировки рекламных видео (is_ad / is_promoted). */
    suspend fun setVideoBlockAds(v: Boolean)            = put(Keys.VIDEO_BLOCK_ADS, v)
    /** #PIP-SIZE-DIRECT: размер PiP-окна в % от экрана (40..160, шаг 5, дефолт 100). */
    suspend fun setPipSizePercent(v: Int)               = put(Keys.PIP_SIZE_PERCENT, v.coerceIn(40, 160))
    /** OK-IMPL-1 (Stage 7): включить/выключить встраивание внешних видео (YouTube/iframe). */
    suspend fun setExternalVideosEnabled(v: Boolean)     = put(Keys.EXTERNAL_VIDEOS_ENABLED, v)
    // Fix #337: редактор панелей — порядок и видимость кнопок.
    suspend fun setSidebarItemsOrder(v: String)           = put(Keys.SIDEBAR_ITEMS_ORDER, v)
    suspend fun setSidebarItemsHidden(v: String)          = put(Keys.SIDEBAR_ITEMS_HIDDEN, v)
    suspend fun setBottomBarItemsOrder(v: String)         = put(Keys.BOTTOMBAR_ITEMS_ORDER, v)
    suspend fun setBottomBarItemsHidden(v: String)        = put(Keys.BOTTOMBAR_ITEMS_HIDDEN, v)
    // #BOTTOM-DEFAULT-4: миграция на новый дефолт нижней панели.
    suspend fun setPanelDefaultsV2(v: Int)                = put(Keys.PANEL_DEFAULTS_V2, v)
    suspend fun setPanelDefaultsV3(v: Int)                = put(Keys.PANEL_DEFAULTS_V3, v)

    /**
     * #BOTTOM-DEFAULT-4: одноразовая миграция дефолта нижней панели.
     *
     * Старый дефолт: order=["feed","messages","music","video","profile"], hidden=[]
     * → после #SIDEBAR-BOTTOM-UNION visible раздувался до 17 кнопок (normalize
     * добавлял недостающие из canonical).
     *
     * Новый дефолт: order=["profile","messages","music","video"], hidden=[все
     * остальные 13 route].
     *
     * Миграция применяется ТОЛЬКО если пользователь НЕ настраивал панель
     * (ключ BOTTOMBAR_ITEMS_ORDER отсутствует в storage). Если пользователь
     * уже менял порядок/видимость — его настройки сохраняются, просто
     * помечаем PANEL_DEFAULTS_V2=1 чтобы не проверять снова.
     *
     * @return true если миграция применила новые дефолты, false если уже применена
     *         или пользователь настраивал панель сам.
     */
    suspend fun migratePanelDefaultsV2(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.PANEL_DEFAULTS_V2] ?: 0
        if (cur >= 1) return false
        val userOrder = snap[Keys.BOTTOMBAR_ITEMS_ORDER]
        val userHidden = snap[Keys.BOTTOMBAR_ITEMS_HIDDEN]
        // null = ключа нет = пользователь не открывал редактор панелей.
        // Если пользователь менял order ИЛИ hidden — не трогаем.
        val userTouched = userOrder != null || (userHidden != null && userHidden != "[]")
        ds.edit { p ->
            if (!userTouched) {
                p[Keys.BOTTOMBAR_ITEMS_ORDER] = BOTTOMBAR_DEFAULT_ORDER
                p[Keys.BOTTOMBAR_ITEMS_HIDDEN] = BOTTOMBAR_DEFAULT_HIDDEN
            }
            p[Keys.PANEL_DEFAULTS_V2] = 1
        }
        return !userTouched
    }

    /**
     * #PANELEDIT (2026-10-02): одноразовая миграция панелей под НОВЫЙ набор
     * пунктов (PanelItems.key вместо Screen.route).
     *
     * Старый набор хранил route-строки ("feed","messages","friends","photos",
     * "calls_history",...) — они не входят в новый канон PanelItems. Без
     * миграции normalize добавил бы ВСЕ новые ключи (включая спец-пункт
     * «реакции» и дубли «мессенджер»), и нижняя панель стала бы 14-кнопочной.
     *
     * Миграция ВСЕГДА перезаписывает order/hidden НОВЫМИ дефолтами: старые
     * route-значения не входят в канон PanelItems, иначе bottom-панель стала бы
     * 14-кнопочной. Применяется однократно (PANEL_DEFAULTS_V3=1).
     *
     * @return true если миграция применила новые дефолты.
     */
    suspend fun migratePanelDefaultsV3(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.PANEL_DEFAULTS_V3] ?: 0
        if (cur >= 1) return false
        ds.edit { p ->
            // Перезаписываем оба набора панелей новыми дефолтами в любом случае:
            // старые route-значения не имеют смысла в новой системе иначе.
            p[Keys.SIDEBAR_ITEMS_ORDER] = SIDEBAR_DEFAULT_ORDER
            p[Keys.SIDEBAR_ITEMS_HIDDEN] = SIDEBAR_DEFAULT_HIDDEN
            p[Keys.BOTTOMBAR_ITEMS_ORDER] = BOTTOMBAR_DEFAULT_ORDER
            p[Keys.BOTTOMBAR_ITEMS_HIDDEN] = BOTTOMBAR_DEFAULT_HIDDEN
            p[Keys.PANEL_DEFAULTS_V3] = 1
        }
        return true
    }

    /**
     * §42.6 #PUSH-NO-GROUP-DEFAULT: миграция default-режима группировки пушей.
     *
     * До §42.6 default был "category" — 3+ уведомления сворачивались в стопку
     * "N новых лайков". Чтобы увидеть отдельные посты, нужен pinch-out (жест
     * двумя пальцами), который почти никто не знает. Тап по стопке открывал
     * экран уведомлений, а не отдельные посты → пользователь не мог выбрать
     * конкретный пост из группы.
     *
     * Теперь default = "none" — каждое уведомление отдельно, каждое напрямую
     * тапаемое со своим deep-link.
     *
     * Миграция сбрасывает pushGroupingMode на "none" для существующих пользователей,
     * у которых значение было установлено старым default'ом ("category") и они
     * явно не меняли его через UI. Если пользователь сам выбрал "community" или
     * "user" — не трогаем (осознанный выбор).
     *
     * Вызывается из SovaApp.onCreate (как migratePanelDefaultsV2).
     */
    suspend fun migratePushGroupingDefault(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.PUSH_GROUPING_MIGRATED] ?: 0
        if (cur >= 1) return false
        val currentMode = snap[Keys.PUSH_GROUPING_MODE]
        // null = ключа нет = новый пользователь (получит "none" из default).
        // "category" = старый default → сбрасываем на "none".
        // "community"/"user" = явный выбор пользователя → не трогаем.
        val shouldReset = currentMode == null || currentMode == "category"
        ds.edit { p ->
            if (shouldReset) {
                p[Keys.PUSH_GROUPING_MODE] = "none"
            }
            p[Keys.PUSH_GROUPING_MIGRATED] = 1
        }
        return shouldReset
    }

    /**
     * #READ-RECEIPTS-DEFAULT (волна 34, 2026-09-10): одноразовый откат тумблера
     * «Статус прочтения (✓/✓✓)» к default ON.
     *
     * Требование пользователя: «[тумблер статус прочтения] по умолчанию включена
     * должна быть». Default в коде = true с initial commit, НО на устройствах,
     * где тумблер переключали в ходе тестов (P2.6/#296), в DataStore persistится
     * false — и дефолт повторно никогда не применяется (единственный писатель
     * ключа — сам тумблер, программных записей нет: проверено rg по app/core).
     *
     * Миграция: после обновления msg_read_receipts принудительно = true ОДИН раз;
     * флаг READ_RECEIPTS_MIGRATED не даёт перетирать последующий ОСОЗНАННЫЙ
     * выбор пользователя «выкл».
     *
     * Вызывается из SovaApp.onCreate (рядом с migratePushGroupingDefault).
     */
    suspend fun migrateReadReceiptsDefaultOn(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.READ_RECEIPTS_MIGRATED] ?: 0
        if (cur >= 1) return false
        val stored = snap[Keys.MSG_READ_RECEIPTS]
        // null = ключа нет = новый пользователь — default true и так применится;
        // false = persist от старых тестов → откат к ON один раз.
        // true = уже включён — писать нечего, только ставим флаг.
        val shouldReset = stored == false
        ds.edit { p ->
            if (shouldReset) {
                p[Keys.MSG_READ_RECEIPTS] = true
            }
            p[Keys.READ_RECEIPTS_MIGRATED] = 1
        }
        return shouldReset
    }

    /**
     * #IM-FREE-REORDER-MIGRATION (2026-12-01): одноразовое включение тумблера
     * «Свободное перемещение диалогов» для существующих установок.
     *
     * Тумблер добавлен с default=false (вкладка «Разработка»), затем перенесён
     * в Настройки → Сообщения с default=true. У пользователей, которые уже
     * обновлялись до версии с тумблером (или просто открывали предпочтения),
     * в DataStore могло персиститься false (ключ создался со значением по
     * умолчанию). Чтобы после переноса не остаться «замороженным» — включаем
     * ОДИН раз при отсутствии явного выбора true.
     *
     * Вызывается из SovaApp.onCreate (рядом с migrateReadReceiptsDefaultOn).
     */
    suspend fun migrateImFreeReorderDefaultOn(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.IM_FREE_REORDER_MIGRATED] ?: 0
        if (cur >= 1) return false
        val stored = snap[Keys.IM_FREE_REORDER]
        // null = ключа нет = новый пользователь — default true применится сам;
        // false = от старых версий → включаем один раз (свободное перемещение — базовая фича).
        // true = уже включён — писать нечего, только ставим флаг.
        val shouldReset = stored == false
        ds.edit { p ->
            if (shouldReset) {
                p[Keys.IM_FREE_REORDER] = true
            }
            p[Keys.IM_FREE_REORDER_MIGRATED] = 1
        }
        return shouldReset
    }

    /**
     * #LOCKER-BG-MIGRATION (волна 36, 2026-09-10): одноразовое включение тумблера
     * «Блокировка при возврате из фона» для устройств с УЖЕ установленным PIN.
     *
     * Жалоба пользователя: «Блокировка приложения пин кодом при разворачивании
     * приложения из фона не срабатывает». Root-cause: #DEFAULTS-OFF (2026-08-04)
     * поставил дефолт lockerOnBackground=false, а авто-включение при установке
     * PIN (#LOCKER-UX, Fix #380 от 2026-09-09) появилось ПОЗЖЕ — у всех, кто
     * задал PIN до этого фикса, в DataStore персистится false: PIN работает
     * при холодном старте, но НЕ при возврате из фона (resume-чек в
     * MainActivity корректен — проверено статически — но фильтруется
     * lockerOnBackground=false), и фича выглядит мёртвой.
     *
     * Миграция: если PIN установлен (lockerEnabled && pinHash не пуст) и
     * lockerOnBackground персистится false — включаем его ОДИН раз. Флаг
     * LOCKER_BG_MIGRATED не даёт перетирать последующий ОСОЗНАННЫЙ выбор
     * «выкл» (как в migrateReadReceiptsDefaultOn). Пользователи БЕЗ PIN не
     * затрагиваются (блокировать нечего — флаг всё равно ставим, чтобы не
     * проверять повторно).
     *
     * Вызывается из SovaApp.onCreate (рядом с migrateReadReceiptsDefaultOn).
     */
    suspend fun migrateLockerOnBackgroundOn(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.LOCKER_BG_MIGRATED] ?: 0
        if (cur >= 1) return false
        val pinSet = (snap[Keys.LOCKER_ENABLED] == true) &&
            !(snap[Keys.LOCKER_PIN_HASH].isNullOrBlank())
        // false = persist «до #LOCKER-UX» → включаем один раз; true/null — писать
        // нечего (true = уже включён; null = PIN отсутствует, блокировать нечего).
        val shouldEnable = pinSet && snap[Keys.LOCKER_ON_BACKGROUND] == false
        ds.edit { p ->
            if (shouldEnable) {
                p[Keys.LOCKER_ON_BACKGROUND] = true
            }
            p[Keys.LOCKER_BG_MIGRATED] = 1
        }
        return shouldEnable
    }

    /**
     * #LOCKER-UX-3 (волна 36, 2026-09-11): одноразовый сброс зависимых от PIN
     * пунктов локера после удаления тумблера «Биометрия (требует PIN)» и
     * введения каскада «выключение PIN гасит зависимые пункты».
     *
     * Запрос пользователя: «При отключении пин кода, "Блокировка при возврате
     * из фона" тоже должна отключиться. "Биометрия (требует PIN)" - удалить».
     *
     * Что делает ОДИН раз:
     *  1) lockerBiometric → false ВСЕГДА: единственным писателем был удалённый
     *     тумблер; оставшийся true оставлял бы «зомби»-кнопку «Войти по
     *     отпечатку» на PIN-паде (LockerActivity EXTRA_BIOMETRIC), которую
     *     больше нечем выключить из UI. Инфраструктура биометрии в
     *     LockerActivity сохранена — revert миграции + тумблера возвращает фичу.
     *  2) lockerOnBackground → false, если PIN НЕ установлен (hash blank):
     *     чистит сломанное состояние юзера «onBackground=true + пустой хэш»
     *     (честное предупреждение #LOCKER-UX-2 в UI больше не нужно — состояние
     *     отныне недостижимо: включение без PIN ведёт через PinSetupDialog,
     *     выключение PIN гасит пункт каскадом в SettingsScreen).
     *
     * Пользователи С установленным PIN: onBackground НЕ трогаем (осознанный
     * выбор, миграция #LOCKER-BG-MIGRATION могла его только что включить).
     *
     * Вызывается из SovaApp.onCreate (рядом с migrateLockerOnBackgroundOn).
     */
    suspend fun migrateLockerDependentsOff(): Boolean {
        val snap = ds.data.first()
        val cur = snap[Keys.LOCKER_DEP_MIGRATED] ?: 0
        if (cur >= 1) return false
        val bioWasOn = snap[Keys.LOCKER_BIOMETRIC] == true
        val pinNotSet = snap[Keys.LOCKER_PIN_HASH].isNullOrBlank()
        val bgWasOnWithoutPin = pinNotSet && snap[Keys.LOCKER_ON_BACKGROUND] == true
        ds.edit { p ->
            if (bioWasOn) p[Keys.LOCKER_BIOMETRIC] = false
            if (bgWasOnWithoutPin) p[Keys.LOCKER_ON_BACKGROUND] = false
            p[Keys.LOCKER_DEP_MIGRATED] = 1
        }
        if (bioWasOn || bgWasOnWithoutPin) {
            AppLog.i("SovaPrefs", "#LOCKER-UX-3: dependents off migration applied " +
                "(biometric=$bioWasOn→false, onBackgroundWithoutPin=$bgWasOnWithoutPin→false)")
        }
        return bioWasOn || bgWasOnWithoutPin
    }

    // Fix #100: Stories settings
    suspend fun setAutoCacheStories(v: Boolean)          = put(Keys.AUTO_CACHE_STORIES, v)
    suspend fun setStoryCacheLimitMb(v: Int)             = put(Keys.STORY_CACHE_LIMIT_MB, v)
    suspend fun setStoriesShown(v: Boolean)              = put(Keys.STORIES_SHOWN, v)
    // P0.18: стрелки-подсказки свайпа.
    suspend fun setStoriesSwipeHints(v: Boolean)         = put(Keys.STORIES_SWIPE_HINTS, v)

    // Fix #110: Audio auto-cache setting
    suspend fun setAutoCacheAudio(v: Boolean)            = put(Keys.AUTO_CACHE_AUDIO, v)

    suspend fun setNetSslPinning(v: Boolean)             = put(Keys.NET_SSL_PINNING, v)
    suspend fun setNetAwayBypass(v: Boolean)             = put(Keys.NET_AWAY_BYPASS, v)
    suspend fun setNetAdBlock(v: Boolean)                = put(Keys.NET_AD_BLOCK, v)
    /** Mobile-web API gateway toggle (web.api.vk.ru). Default: false (api.vk.com). */
    suspend fun setNetUseWebApiGateway(v: Boolean)       = put(Keys.NET_USE_WEB_API_GATEWAY, v)
    /** #AUDIO-WRITE-ANDROID-GW: audio-WRITE через api.vk.ru (Fenrir-подход). Default: false. */
    suspend fun setAudioWriteUseAndroidGateway(v: Boolean) = put(Keys.AUDIO_WRITE_USE_ANDROID_GATEWAY, v)
    // P1.1c #URL-LOG: setter для toggle логирования URL (default false).
    suspend fun setNetLogApiUrls(v: Boolean)            = put(Keys.NET_LOG_API_URLS, v)
    suspend fun setNetProxyEnabled(v: Boolean)           = put(Keys.NET_PROXY_ENABLED, v)
    suspend fun setNetProxyHost(v: String)               = put(Keys.NET_PROXY_HOST, v)
    suspend fun setNetProxyPort(v: Int)                  = put(Keys.NET_PROXY_PORT, v)

    suspend fun setLockerEnabled(v: Boolean)             = put(Keys.LOCKER_ENABLED, v)
    suspend fun setLockerPinHash(v: String)              = put(Keys.LOCKER_PIN_HASH, v)
    suspend fun setLockerBiometric(v: Boolean)           = put(Keys.LOCKER_BIOMETRIC, v)
    suspend fun setLockerOnBackground(v: Boolean)        = put(Keys.LOCKER_ON_BACKGROUND, v)

    suspend fun setLastRoute(v: String)                     = put(Keys.LAST_ROUTE, v)

    // #NAV-GROUP-VIDEO-RESTORE (Fix #344): контекст сообщества для восстановления
    // после смерти процесса. Стирание — в SovaNavHost при уходе с экрана Community.
    suspend fun setLastCommunityId(v: Long)    = put(Keys.LAST_COMMUNITY_ID, v)
    suspend fun setLastCommunityScroll(v: Int) = put(Keys.LAST_COMMUNITY_SCROLL, v)

    // Fix #189: Auth Domains Config setters — настраиваемые VK домены.
    suspend fun setAuthOauthHost(v: String)            = put(Keys.AUTH_OAUTH_HOST, v.trim())
    suspend fun setAuthIdHost(v: String)               = put(Keys.AUTH_ID_HOST, v.trim())
    suspend fun setAuthLoginHost(v: String)            = put(Keys.AUTH_LOGIN_HOST, v.trim())
    suspend fun setAuthMobileWebHost(v: String)        = put(Keys.AUTH_MOBILE_WEB_HOST, v.trim())
    suspend fun setAuthApiHost(v: String)              = put(Keys.AUTH_API_HOST, v.trim())
    suspend fun setAuthWebClientId(v: String)          = put(Keys.AUTH_WEB_CLIENT_ID, v.trim())
    suspend fun setAuthForceRevoke(v: Boolean)         = put(Keys.AUTH_FORCE_REVOKE, v)
    // #SETTINGS-DOMAINS (2026-10-14): доп. домены.
    suspend fun setAuthWebApiHost(v: String)           = put(Keys.AUTH_WEB_API_HOST, v.trim())
    suspend fun setAuthUserapiHost(v: String)          = put(Keys.AUTH_USERAPI_HOST, v.trim())
    suspend fun setAuthMediaCdnHost(v: String)         = put(Keys.AUTH_MEDIA_CDN_HOST, v.trim())
    suspend fun setAuthOkCdnHost(v: String)            = put(Keys.AUTH_OK_CDN_HOST, v.trim())
    suspend fun setAuthMyCdnHost(v: String)            = put(Keys.AUTH_MY_CDN_HOST, v.trim())
    suspend fun setAuthQueuev4Host(v: String)          = put(Keys.AUTH_QUEUEV4_HOST, v.trim())
    suspend fun setAuthEhHost(v: String)               = put(Keys.AUTH_EH_HOST, v.trim())
    suspend fun setAuthVkDomain(v: String)             = put(Keys.AUTH_VK_DOMAIN, v.trim())

    /**
     * Fix #302 (Task 2-b): persist cached notification toggle states
     * (JSON map of sn_* keys → booleans). Stored after a successful
     * settingsGeneral.getNotifySettings fetch or after a successful
     * per-key toggle. Read on NotificationsTab re-entry for instant UI.
     */
    suspend fun setNotifyCacheJson(v: String)           = put(Keys.NOTIFY_CACHE_JSON, v)

    // §42 #PUSH-NOTIFICATIONS: setters для push-prefs.
    suspend fun setPushEnabled(v: Boolean)              = put(Keys.PUSH_ENABLED, v)
    suspend fun setPushLikes(v: Boolean)                = put(Keys.PUSH_LIKES, v)
    suspend fun setPushComments(v: Boolean)             = put(Keys.PUSH_COMMENTS, v)
    suspend fun setPushReplies(v: Boolean)              = put(Keys.PUSH_REPLIES, v)
    suspend fun setPushFollows(v: Boolean)              = put(Keys.PUSH_FOLLOWS, v)
    suspend fun setPushMentions(v: Boolean)             = put(Keys.PUSH_MENTIONS, v)
    suspend fun setPushReposts(v: Boolean)              = put(Keys.PUSH_REPOSTS, v)
    suspend fun setPushWall(v: Boolean)                 = put(Keys.PUSH_WALL, v)
    suspend fun setPushGifts(v: Boolean)                = put(Keys.PUSH_GIFTS, v)
    suspend fun setPushOther(v: Boolean)                = put(Keys.PUSH_OTHER, v)
    suspend fun setPushPollingIntervalSec(v: Int)       = put(Keys.PUSH_POLLING_INTERVAL, v)
    suspend fun setPushLastSeenKeys(v: String)          = put(Keys.PUSH_LAST_SEEN_KEYS, v)
    // #COMMUNITY-POSTS: setters для push-уведомлений о постах сообществ.
    suspend fun setCommunityPostPushEnabled(v: Boolean) = put(Keys.COMMUNITY_POST_PUSH_ENABLED, v)
    suspend fun setCommunityPostsSeenKeys(v: String)    = put(Keys.COMMUNITY_POSTS_SEEN_KEYS, v)
    // #COMMUNITY-POSTS: цвет уведомлений постов сообществ (ARGB int, default серый).
    suspend fun setCommunityPostColor(v: Int)           = put(Keys.COMMUNITY_POST_COLOR, v)
    // #DOZE-RELIABILITY: время последнего показа battery-exemption запроса (мс epoch).
    suspend fun setBatteryExemptionAskedAt(v: Long)     = put(Keys.BATTERY_EXEMPTION_ASKED_AT, v)

    // §42.2 #PUSH-ENHANCED: setters для расширенных настроек.
    suspend fun setPushAutoDismissMs(v: Long)           = put(Keys.PUSH_AUTO_DISMISS_MS, v)
    suspend fun setPushPreviewMode(v: String)           = put(Keys.PUSH_PREVIEW_MODE, v)
    suspend fun setPushPreviewLength(v: Int)            = put(Keys.PUSH_PREVIEW_LENGTH, v)
    suspend fun setPushQuietHoursEnabled(v: Boolean)    = put(Keys.PUSH_QUIET_HOURS_ENABLED, v)
    suspend fun setPushQuietHoursStart(v: Int)          = put(Keys.PUSH_QUIET_HOURS_START, v)
    suspend fun setPushQuietHoursEnd(v: Int)            = put(Keys.PUSH_QUIET_HOURS_END, v)
    suspend fun setPushShowAvatar(v: Boolean)           = put(Keys.PUSH_SHOW_AVATAR, v)
    suspend fun setPushShowBigPicture(v: Boolean)       = put(Keys.PUSH_SHOW_BIG_PICTURE, v)
    suspend fun setPushSoundEnabled(v: Boolean)         = put(Keys.PUSH_SOUND_ENABLED, v)
    suspend fun setPushVibrationEnabled(v: Boolean)     = put(Keys.PUSH_VIBRATION_ENABLED, v)
    suspend fun setPushLedColor(v: Int)                = put(Keys.PUSH_LED_COLOR, v)
    suspend fun setPushGroupingMode(v: String)          = put(Keys.PUSH_GROUPING_MODE, v)
    suspend fun setPushGroupThreshold(v: Int)           = put(Keys.PUSH_GROUP_THRESHOLD, v)
    suspend fun setPushActionButtons(v: Boolean)        = put(Keys.PUSH_ACTION_BUTTONS, v)
    /** §46 #REMOTE-INPUT: setter для кнопки «Ответить». */
    suspend fun setPushReplyButton(v: Boolean)          = put(Keys.PUSH_REPLY_BUTTON, v)
    suspend fun setPushPerUserMuted(v: String)          = put(Keys.PUSH_PER_USER_MUTED, v)
    suspend fun setPushShowDelayMs(v: Long)             = put(Keys.PUSH_SHOW_DELAY_MS, v)
    // §42.3 #PUSH-SOURCE-FILTER: setters для source-фильтра.
    suspend fun setPushFromCommunities(v: Boolean)      = put(Keys.PUSH_FROM_COMMUNITIES, v)
    suspend fun setPushFromUsers(v: Boolean)            = put(Keys.PUSH_FROM_USERS, v)
    // §49.5.1 #SAFETY-NET-ALERTS
    suspend fun setPushSafetyNetAlerts(v: Boolean)      = put(Keys.PUSH_SAFETY_NET_ALERTS, v)
    suspend fun setSafetyNetPollIntervalMin(v: Int)    = put(Keys.SAFETY_NET_POLL_INTERVAL, v)
    // Fix #390 #NOTIFY-MODES: setters режима уведомлений и звука/вибрации сообществ.
    // P5 #NOTIFY-MODE-VALIDATE: coerceIn(0,3) обрезает мусор/легаси-ключ из другой
    // версии (NOTIFY_MODE_MESSAGES_ONLY..SILENT), чтобы в снапшот не попало
    // значение, которое ломает ветки выбора канала.
    suspend fun setNotifyMode(v: Int) = put(Keys.NOTIFY_MODE, v.coerceIn(
        NOTIFY_MODE_MESSAGES_ONLY, NOTIFY_MODE_SILENT
    ))
    suspend fun setNotifyCommunitiesSound(v: Boolean)   = put(Keys.NOTIFY_COMMUNITIES_SOUND, v)
    suspend fun setNotifyCommunitiesVibration(v: Boolean) = put(Keys.NOTIFY_COMMUNITIES_VIBRATION, v)
    // #MSG-PRIORITY: личные сообщения — высокий приоритет (обход DND). Default true.
    // SovaApp.startMessageNotifier по этому флагу выбирает messages_priority
    // (setBypassDnd) вместо messages для прямых DM и НЕ применяет silent-downgrade
    // при quiet-hours/server-DND. См. MessageNotifier.CHANNEL_MESSAGES_PRIORITY.
    suspend fun setMessagesHighPriority(v: Boolean) = put(Keys.MESSAGES_HIGH_PRIORITY, v)
    // P0.3 #SERVER-DND: кэш server-side silent_until. Пишет NotificationsPoller.
    suspend fun setSilentUntil(v: Long) = put(Keys.SILENT_UNTIL, v)

    /** W30-3 #VIDEO-BG-PLAYER: шаг прокрутки фонового видео-плеера (секунды). */
    suspend fun setVideoSeekStepSec(v: Int) = put(Keys.VIDEO_SEEK_STEP_SEC, v)

    /** #VIDEO-BG-TOGGLE (волна 39): фоновое воспроизведение видео вкл/выкл. */
    suspend fun setVideoBackgroundPlay(v: Boolean) = put(Keys.VIDEO_BG_PLAY, v)

    /** #PLYR-PATTERNS: сохранённая скорость воспроизведения видео (0.25..4.0). */
    suspend fun setVideoPlaybackRate(v: Float) = put(Keys.VIDEO_PLAYBACK_RATE, v.coerceIn(0.25f, 4.0f))
    /** #CTRL-COLOR (2026-12-21): ключ пресета цвета контролов плеера (пишет UI настроек). */
    suspend fun setVideoControlsColor(v: String) = put(Keys.VIDEO_CONTROLS_COLOR, v)
    // Волна 31 #AUDIO-BG-PAGER: персист чекпоинта фоновой пагинации «Моя музыка»
    // (пишет AudioLibraryPager после каждой успешной страницы).
    suspend fun setMyMusicPagedOffset(v: Int)         = put(Keys.MY_MUSIC_PAGED_OFFSET, v)
    suspend fun setMyMusicTotal(v: Int)               = put(Keys.MY_MUSIC_TOTAL, v)
    // Волна 43 #UPDATER-SOURCE: сменный источник обновлений + автопроверка
    // (пишет UpdaterManager/UpdateTab; пустой URL = встроенный дефолт).
    suspend fun setUpdateManifestUrl(v: String)       = put(Keys.UPDATE_MANIFEST_URL, v)
    /** Локальный секрет (маскируется в UI); уходит ТОЛЬКО по https Bearer-заголовком. */
    suspend fun setUpdateToken(v: String)             = put(Keys.UPDATE_TOKEN, v)
    suspend fun setUpdateAutostartCheck(v: Boolean)   = put(Keys.UPDATE_AUTOSTART_CHECK, v)
    suspend fun setUpdateLastCheckMs(v: Long)         = put(Keys.UPDATE_LAST_CHECK_MS, v)
    suspend fun setUpdateSkippedCode(v: Int)          = put(Keys.UPDATE_SKIPPED_CODE, v)
    suspend fun setUpdateEtag(v: String)              = put(Keys.UPDATE_ETAG, v)
    /** Волна 45 #UPDATER-ROLLBACK: кэш сырого JSON манифеста (пишет UpdaterManager
     *  после успешной проверки; сбрасывается при смене источника). */
    suspend fun setUpdateLastManifestJson(v: String)  = put(Keys.UPDATE_LAST_MANIFEST_JSON, v)
    /** Волна 45-д #SETTINGS-CRYPTO: тумблер шифрования файла экспорта настроек
     *  (SettingsScreen → Данные; код шифрования хранению не подлежит). */
    suspend fun setSettingsExportEncrypt(v: Boolean) = put(Keys.SETTINGS_EXPORT_ENCRYPT, v)
    // #CALLS: queuev4 credential для звонков (ввод вручную из localStorage).
    suspend fun setCallsQueueKey(v: String)            = put(Keys.CALLS_QUEUE_KEY, v)
    suspend fun setCallsQueueTs(v: Long)               = put(Keys.CALLS_QUEUE_TS, v)
    suspend fun setCallsSessionKey(v: String)          = put(Keys.CALLS_SESSION_KEY, v)
    /** #CALLS: okcdn uid из _okcls_anonymLogin (для userId в WS-URL сигналинга). */
    suspend fun setCallsSessionUid(v: Long)            = put(Keys.CALLS_SESSION_UID, v)
    /** P0.43-CALLS-FIX: session_secret_key из auth.anonymLogin — для calls.subscribeToQueue. */
    suspend fun setCallsSessionSecret(v: String)       = put(Keys.CALLS_SESSION_SECRET, v)
    /** #CALLS: $Ksd-токен (calls_token_with_url) — auth_token для auth.anonymLogin v3. */
    suspend fun setCallsCallToken(v: String)           = put(Keys.CALLS_CALL_TOKEN, v)
    /** #CALLS-VIDEO-RX (Этап 1): kill-switch приёма видео собеседника (default true). */
    suspend fun setCallsVideoRx(v: Boolean)            = put(Keys.CALLS_VIDEO_RX, v)
    suspend fun setMusic2Enabled(v: Boolean)           = put(Keys.MUSIC2_ENABLED, v)
    /** #MESSAGES2-TOGGLE (2026-12-01): показ «Сообщения 2» в боковой панели (default false). */
    suspend fun setMessages2Enabled(v: Boolean)        = put(Keys.MESSAGES2_ENABLED, v)
    // #SETTINGS-DEVTAB (2026-10-14): глобальный kill-switch звонков.
    suspend fun setCallsEnabled(v: Boolean)          = put(Keys.CALLS_ENABLED, v)
    /** #AUTH2: включить «Авторизацию 2» (альтернативный флоу входа, default false). */
    suspend fun setAuthV2Enabled(v: Boolean)         = put(Keys.AUTH_V2_ENABLED, v)
    // #AUTH-SWAP: видимость кнопки «Войти через VK» на LandingScreen (default false — скрыта).
    suspend fun setAuthV1Enabled(v: Boolean)         = put(Keys.AUTH_V1_ENABLED, v)
    suspend fun setAuthV2HintDisabled(v: Boolean)    = put(Keys.AUTH_V2_HINT_DISABLED, v)
    // #CALLS-SYMMETRIC: видеозаглушка наружу (sendrecv без камеры).
    suspend fun setCallsVideoTx(v: Boolean)            = put(Keys.CALLS_VIDEO_TX, v)
    // #CALLS-SWDECODE: принудительный программный декодер видео.
    suspend fun setCallsVideoSwDecode(v: Boolean)      = put(Keys.CALLS_VIDEO_SW_DECODE, v)
    /** #CALLS-AEC-TOGGLE: аппаратное эхоподавление/шумоподавление звонков (default true). */
    suspend fun setCallsEchoCancel(v: Boolean)         = put(Keys.CALLS_ECHO_CANCEL, v)

    /**
     * #CALLS-DNS-PIN: ручной IPv4 для пина okcdn-доменов звонков
     * (calls.okcdn.ru / calls-test.okcdn.ru / api.mycdn.me — сигналинг и
     * vchat API). Пустая строка = авто (встроенный 155.212.204.12).
     * Обрезает пробелы по краям (вставка из буфера); валидность формата
     * проверяет UI (isValidIpv4 в SettingsScreen) и сам Dns.lookup в SovaApp
     * — невалидное значение игнорируется в пользу авто.
     */
    suspend fun setCallsDnsPinIp(v: String)            = put(Keys.CALLS_DNS_PIN_IP, v.trim())
    suspend fun setCallsApiKeyWarningShown(v: Boolean)  = put(Keys.CALLS_API_KEY_WARNING_SHOWN, v)
    // P3.1: setEmailNotifyFreq удалён — DEAD STORE (UI не вызывал, поле в Snapshot тоже удалено).

    /**
     * Волна 45 #SETTINGS-EXPORT: сырой снимок ВСЕХ ключей DataStore — полный дамп
     * для экспорта настроек (SovaPrefsBackup в :app сериализует в JSON).
     * Тип каждого значения определяется Key-объектом (boolean/int/long/string/
     * stringSet), поэтому новые ключи подхватываются без правок этого метода:
     * Snapshot — подмножество ключей (часть живёт вне него), а экспорт обязан
     * быть ПОЛНЫМ, иначе восстановление на новом устройстве потеряет сессию.
     */
    suspend fun rawSnapshot(): Map<androidx.datastore.preferences.core.Preferences.Key<*>, Any> {
        return ds.data.first().asMap()
    }

    /**
     * Волна 45-в #RESTORE-SAFETY: честный результат восстановления сырых
     * ключей — сколько записано и сколько отклонено guard'ом конфликта типов
     * (для тоста без лжи: молчаливый пропуск выглядел бы как «Применено N»
     * при фактической потере части файла).
     */
    data class RawRestore(val written: Int, val skipped: Int)

    /**
     * Волна 45 #SETTINGS-EXPORT, восстановление сырых ключей из экспорта —
     * ОДНА транзакция ds.edit (атомарно: либо все записи, либо ни одной;
     * исключение в transform/IO не оставляет частичной записи — DataStore
     * подменяет файл атомарно). Ключи, которых не было в этой установке,
     * создаются на лету (DataStore хранит произвольные Preferences); тип
     * задаёт Key-объект, построенный парсером SovaPrefsBackup.
     *
     * Волна 45-в #RESTORE-SAFETY — guard конфликта типов: Preferences.Key
     * сравнивается ТОЛЬКО по имени (equals/hashCode = name; тип — дженерик-
     * параметр без рантайм-роли), поэтому запись значения чужого типа под
     * имя живого ключа порождала бы ClassCastException при КАЖДОМ чтении
     * этой настройки — краш-луп без возможности вернуться во вкладку
     * импорта (и к страховочной копии). Теперь конфликтный ключ ПРОПУСКАЕТСЯ
     * со счётчиком (living value сохраняется), а не затирает тип. Повторы
     * одного имени внутри entries запрещены контрактом — parse дедуплицирует
     * (last-wins), а current-снимок делается ДО цикла и более поздние записи
     * цикла не видит.
     *
     * Счётчики обнуляются в начале transform: DataStore вправе перезапустить
     * transform при конкурентной модификации — без сброса они задваивались.
     */
    suspend fun restoreRaw(entries: List<Pair<androidx.datastore.preferences.core.Preferences.Key<*>, Any>>): RawRestore {
        if (entries.isEmpty()) return RawRestore(0, 0)
        var written = 0
        var skipped = 0
        ds.edit { p ->
            written = 0
            skipped = 0
            val current = p.asMap()
            for ((key, value) in entries) {
                // Guard: имя уже живёт в хранилище с ДРУГИМ типом значения.
                val existing = current.entries.firstOrNull { it.key.name == key.name }?.value
                if (existing != null && !sameValueType(existing, value)) {
                    skipped++
                    continue
                }
                // Key<T> типизирован парсером по полю "type" — каст безопасен.
                @Suppress("UNCHECKED_CAST")
                val typed = key as androidx.datastore.preferences.core.Preferences.Key<Any>
                p[typed] = value
                written++
            }
        }
        return RawRestore(written, skipped)
    }

    /**
     * Волна 45-в #RESTORE-SAFETY: сравнение типов значений по семантическим
     * веткам, а не по ::class — рантайм-классы Set'ов (LinkedHashSet у
     * восстановленного, иной у живого) законно различаются, семантика
     * stringSet — одна. Ветки зеркалят полный набор типов DataStore.
     */
    private fun sameValueType(a: Any, b: Any): Boolean = when (a) {
        is String -> b is String
        is Boolean -> b is Boolean
        is Int -> b is Int
        is Long -> b is Long
        is Float -> b is Float
        is Double -> b is Double
        is Set<*> -> b is Set<*>
        is ByteArray -> b is ByteArray
        else -> a::class == b::class
    }

    private suspend fun <T> put(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T) {
        ds.edit { it[key] = value }
    }

    // ─── Fix #392 #IM-LOCAL-PIN: локальный закреп диалогов ───
    // Source of truth — ключ Keys.IM_PINNED_DIALOGS (JSON-массив peer_id в порядке
    // закрепления, 0-й элемент — верх списка). Snapshot (imPinnedDialogs) несёт
    // УЖЕ распарсенный List<Long>, поэтому UI-список реактивен:
    // setImPinnedDialogs() → DataStore emit → recomposition — перестановка мгновенная.
    // Формат/семантика унаследованы от legacy pinned_convs_data (Fix #274/#276);
    // пустая строка / битый JSON = пустой список (без исключений наверх).
    private val imPinnedGson = Gson()

    /** Fix #392 #IM-LOCAL-PIN: безопасный парс JSON-массива peer_id ("[2000000062,152094335]" → List<Long>). */
    private fun parseImPinnedDialogs(raw: String): List<Long> {
        if (raw.isBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<Long>>() {}.type
            val parsed: List<Long>? = imPinnedGson.fromJson(raw, type)
            // NULL-ЯВНО: Gson может вернуть null (например raw == "null") — явная ветка.
            if (parsed == null) emptyList() else parsed
        } catch (e: Exception) {
            AppLog.w("SovaPrefs", "#IM-LOCAL-PIN: failed to parse im_pinned_dialogs: ${e.message}")
            emptyList()
        }
    }

    /**
     * Fix #392 #IM-LOCAL-PIN: одноразовая миграция legacy pinned_convs_data
     * (Fix #274/#276, волна 24) → im_pinned_dialogs. Вызывается MessagesScreen'ом
     * при входе на список диалогов. Guard-ы:
     *  - im_pinned_dialogs уже содержит непустую строку ("[…]", в т.ч. "[]" — юзер
     *    уже пользовался новым ключом / сознательно открепил всё) → no-op, чтобы
     *    миграция не «воскрешала» откреплённые диалоги;
     *  - legacy пуст/битый → no-op.
     */
    suspend fun migrateLegacyPinnedDialogsIfNeeded() {
        try {
            val prefs0 = ds.data.first()
            val currentRaw = prefs0[Keys.IM_PINNED_DIALOGS]
            if (currentRaw != null && currentRaw.isNotBlank()) return
            val legacyRaw = prefs0[Keys.PINNED_CONVS_DATA]
            if (legacyRaw == null || legacyRaw.isBlank()) return
            val legacy = parseImPinnedDialogs(legacyRaw)
            if (legacy.isEmpty()) return
            put(Keys.IM_PINNED_DIALOGS, imPinnedGson.toJson(legacy))
            AppLog.i("SovaPrefs", "#IM-LOCAL-PIN: migrated ${legacy.size} pinned dialog(s) from pinned_convs_data")
        } catch (e: Exception) {
            AppLog.w("SovaPrefs", "#IM-LOCAL-PIN: legacy pinned migration skipped: ${e.message}")
        }
    }

    /** Immutable snapshot of all settings. Collected once on UI start. */
    data class Snapshot(
        // News
        val newsAdsBlocked: Boolean,
        val newsRepostsHidden: Boolean,
        val newsPromoHidden: Boolean,
        val newsCollapsePostText: Boolean,
        val newsPollIntervalSec: Int,
        val newsAutoRefreshOff: Boolean,
        // Interface
        val themeDark: Boolean,
        val themeAccentIndex: Int,
        val themeDynamic: Boolean,
        /** #MONET-HYBRID: при true и включённом Material You — accent перекрывает primary/secondary/tertiary. */
        val themeMonetHybrid: Boolean,
        val fontScale: Int,
        /** Fix #UISCALE: масштаб всего интерфейса (0.75..1.3, дефолт 0.85 = −15%). */
        val uiScale: Float,
        /** Fix #224: скорость анимаций интерфейса (0..100%). 0 = выключены (snap). */
        val interfaceAnimSpeed: Int,
    val uiFixBottomBar: Boolean,
        // #DRAWER-RIGHT-SIDE (2026-12-13): боковое меню справа (RTL-якорь ModalNavigationDrawer).
        val uiDrawerOnRight: Boolean,
        val uiHomeEnabled: Boolean,
        val uiHomeRoute: String,
        /** Fix #228: масштаб стикер-фото (0..40, % увеличения от оригинала). */
        val stickerPhotoScale: Int,
        /** Fix #237: показ плавающего значка логирования (DraggableLogFab). */
        val showLogFab: Boolean,
        /** CHAN-PREFS: показ блока «Рекомендации в каналах» в разделе каналов. */
        val channelRecEnabled: Boolean = false,
        /** CHAN-PREFS: показ кнопки «Найти канал» в разделе каналов. */
        val channelFindEnabled: Boolean = false,
        /**
         * #LOG-CATEGORIES (2026-08-04): множество имён ОТКЛЮЧЕННЫХ категорий
         * логов (LogCategory.name).
         * #LOG-CATEGORIES-DEFAULT-CRITICAL (2026-08-05): default =
         * AppLog.NON_CRITICAL_CATEGORY_NAMES (только AUTH+SYSTEM+NETWORK включены).
         * Читается в SovaApp.onCreate → AppLog.applyDisabledCategories().
         */
        val logCategoriesDisabled: Set<String>,
        /** #238: показ FAB «подняться в верх ленты» в FeedScreen (default true). */
        val feedShowScrollFab: Boolean,
        /** #FEED-FILTER-TOGGLE: показывать панель разделов ленты (default true). */
        val feedShowFilter: Boolean,
        /** #FEED-CAROUSEL (19-A): карусель фото в ленте для ЛЮБОГО числа фото >1 (default true). */
        val feedCarouselEnabled: Boolean,
        /** Fix #360 #PROFILE-SUGGEST-TOGGLE: блок «Возможно, вы знакомы» в профиле (default false — скрыт). */
        val profileFriendSuggestions: Boolean,
        /** #NET-SWITCH-POPUP: popup при переключении сети (default true). */
        val netSwitchPopupEnabled: Boolean,
        // Privacy
        val privacyOfflineMode: Boolean,
        val privacyDeviceMask: Boolean,
        val privacyAntiTelemetry: Boolean,
        val privacyHideLastSeen: Boolean,
        // Messages
        val msgDnr: Boolean,
        val msgDnt: Boolean,
        val msgUndelete: Boolean,
        val msgUnedit: Boolean,
        /** P0.1: typing indicator in ChatDetailScreen (LongPoll codes 61/62). */
        val msgTypingIndicator: Boolean,
        /** P0.3: pinned message bar + pin/unpin in context menu. */
        val msgPinBar: Boolean,
        /** #MSG-FAVORITES-TOGGLE: показывать «Избранное» в чатах и шеринг. */
        val msgShowFavorites: Boolean,
        /** P1.3: message grouping — объединение последовательных сообщений. */
        val msgGrouping: Boolean,
        /** P1.1: date separators между сообщениями разных дней. */
        val msgDateSeparators: Boolean,
        /** P1.1: unread divider перед первым непрочитанным. */
        val msgUnreadDivider: Boolean,
        /** P1.1: scroll-to-bottom FAB при прокрутке вверх. */
        val msgScrollFab: Boolean,
        /** P1.2: reply via swipe — свайп для ответа. */
        val msgSwipeReply: Boolean,
        /** P2.6: read receipts (✓/✓✓) — статус прочтения. */
        val msgReadReceipts: Boolean,
        /** P1.4: search + tabs в MessagesScreen. */
        val msgSearch: Boolean,
        /** #MSG-TAB-TOGGLES (2026-10-16): вкладка «Чаты» в MessagesScreen (default true). */
        val msgShowChatsTab: Boolean,
        /** #MSG-TAB-TOGGLES (2026-10-16): вкладка «Каналы» в MessagesScreen (default true). */
        val msgShowChannelsTab: Boolean,
        /** P2.5: multi-select mode (long-press → «Выбрать»). P0.29: default true. */
        val msgMultiSelect: Boolean,
        /** P3.5: multi-file upload — до 10 фото за раз (default true). */
        val msgMultiFile: Boolean,
        /** P3.6: dual send/mic button — state machine (EDIT/LOADING/LIMIT/MIC/SUBMIT). Opt-in. */
        val msgDualButton: Boolean,
        /** P3.2: mute/unmute chat — toggle уведомлений (default true). */
        val msgMute: Boolean,
        /** P3.1: ChatInfo screen — отдельный экран с members/media/actions (default true). */
        val msgChatInfo: Boolean,
        /** P3.4: channel mode — отдельный UX для каналов (default true). */
        val msgChannelMode: Boolean,
        /** P3.3: folders system — включение папок диалогов (default false, opt-in). */
        val msgFolders: Boolean,
        /** P3.3: JSON-сериализованный список ChatFolder (source of truth для UI). */
        val msgFoldersData: String,
        /** Fix #276: JSON-массив peer_id закреплённых диалогов (в порядке, source of truth). */
        val pinnedConvsData: String,
        /** Fix #356 #MSG-ARCHIVE: JSON-массив peer_id архивных диалогов (source of truth). */
        val archivedConvsData: String,
        /** Fix #392 #IM-LOCAL-PIN: peer_id локально закреплённых диалогов в ПОРЯДКЕ ЗАКРЕПЛЕНИЯ (0-й — верх списка; уже распарсен из JSON). Дефолт обязателен: FeedScreen:234 строит dummy-Snapshot named-параметрами (класс бага Fix #276/#356 — без дефолта компиляция падает). */
        val imPinnedDialogs: List<Long> = emptyList(),
        // #PIN-ALL-TABS: кастомный порядок незакреплённых — для drag&drop.
        val imUnpinnedOrder: List<Long> = emptyList(),
        // #IM-FREE-REORDER (2026-12-01): тумблер «Свободное перемещение диалогов».
        val imFreeReorder: Boolean = true,
        /** #IM-CHANNEL-FIX (56-b-5): peer_id каналов с ЯВНО включёнными уведомлениями (уже распарсен из CSV). Дефолт обязателен: конструкторы Snapshot строятся named-параметрами (класс бага Fix #276/#356). */
        val channelNotifEnabledIds: Set<Long> = emptySet(),
        /** P3.7: bubble-less дизайн — flat layout (без Card/bubble), default false. */
        val msgBubbleless: Boolean,
        /** P4.2: LongPoll backfill — восстановление пропущенных между сессиями событий (default false). */
        val msgLpBackfill: Boolean,
        /** P4.1: LongPoll v14 — lp_version=14, mode=1226 (default false, opt-in). */
        val msgLpV14: Boolean,
        /** §52.5 Sprint A (P0): Modern Sync API — messages.getDiff lp_version=21 (default false). */
        val msgModernSync: Boolean,
        /** P4.4: execute batching — группировка API-вызовов через VKScript (default false).
         *  #SETTINGS-FIX (P3-9, Task 3-b): @Deprecated — мёртвое поле: UI-тумблер удалён
         *  (Fix #REMOVE-DEAD-TOGGLES), потребителей НЕТ (проверено rg по app/core/feature —
         *  единственное вхождение вне SovaPrefs — конструктор Snapshot в FeedScreen:298,
         *  хардкод false; потребителем НЕ является). Поле НЕ удалено только ради этого
         *  конструктора (FeedScreen вне зоны волны 3-b). */
        val msgExecuteBatch: Boolean,
        /** P4.3: WebSocket transport для каналов (stub, недокументировано, default false).
         *  #SETTINGS-FIX (P3-9, Task 3-b): @Deprecated — мёртвое поле: UI-тумблер удалён
         *  (Fix #REMOVE-DEAD-TOGGLES), потребителей НЕТ. Раньше единственными упоминаниями
         *  были KDoc-комментарии ChannelWebSocketClient.kt:57/74 (не чтения) и конструктор
         *  Snapshot в FeedScreen:359 (хардкод false).
         *  P3.2 (2026-10-22): класс ChannelWebSocketClient.kt УДАЛЁН полностью (dead-code
         *  stub, 0 instantiation, все методы TODO). Поле msgWsChannels остаётся в Snapshot
         *  ТОЛЬКО ради компиляции FeedScreen.kt:359 (FeedScreen вне зоны P3.2 — трогать
         *  нельзя). Setter setMsgWsChannels тоже оставлен (часть того же API, 0 callers).
         *  Если FeedScreen когда-либо будет переработан — поле+setter+MSG_WS_CHANNELS
         *  key можно удалить всё разом (см. также AppLog.ws() orphan в core/common). */
        val msgWsChannels: Boolean,
        /** P4.2: последний сохранённый ts LongPoll (для backfill при старте). */
        val lpLastTs: Long,
        /** P4.2: последний сохранённый pts LongPoll (для backfill при старте). */
        val lpLastPts: Long,
        /** P5.1: открывать ссылки из чата во внутреннем браузере (WebView). Default: false. */
        val openLinksInInternalBrowser: Boolean,
        // Cache
        val cacheSizeMb: Long,
        val cacheCustomPath: String,
        // Music
        val musicDownloadPath: String,
        val videoDownloadPath: String,
        /** DL-EXTERNAL-ONLY: путь скачивания видео-историй (default /Movies/PinoK/Stories/). */
        val storyVideoDownloadPath: String = "/Movies/PinoK/Stories/",
        /** DL-EXTERNAL-ONLY: путь скачивания clips (default /Movies/PinoK/Clips/). */
        val clipDownloadPath: String = "/Movies/PinoK/Clips/",
        val musicHighQuality: Boolean,
        /** #AUD-NET: HQ (quality=hq) на мобильной сети. Default false. */
        val musicHqOnMobile: Boolean = true,
        val musicBackgroundPlay: Boolean,
        /** #OFFLINE-TAB: формат сохранения (M4A по умолчанию, MP3 opt-in через ffmpeg-kit). */
        val audioFormat: AudioFormat,
        val audioQuality: AudioQuality,
        /** §42.12 P1 #3: писать MP4 metadata теги (default true). */
        val writeId3Tags: Boolean,
        /** §42.12 P2 #8: добавлять тексты из Genius в ©lyr (default false, opt-in). */
        val writeGeniusLyrics: Boolean,
        /** §42.12 P2 #9: промо-комментарий «Downloaded by PinoK» в cmt (default false). */
        val writePromoComment: Boolean,
        /** §42.12 P3 #11: метод конвертации siren (siren_transcoder/hls_native). */
        val audioConvertMethod: String,
        /** §42.12 P1 #5: добавлять "NN. " префикс к имени файла в плейлисте (default true). */
        val numTracksInPlaylist: Boolean,
        /** Fix #334: предпочтительное качество видео ("auto"/"1080"/"720"/...). */
        val videoPreferredQuality: String,
        /** Fix #387: предел качества видео на мобильной сети ("auto"/"480"/...). */
        val mobileVideoQualityLimit: String,
        /** #VIDEO-AUTOPLAY: автовоспроизведение при открытии (default true). */
        val videoAutoplay: Boolean,
        /** Fix #VIDEO-BLOCK-ADS: блокировать рекламные видео (is_ad / is_promoted, default true). */
        val videoBlockAds: Boolean,
        /** #PIP-SIZE-DIRECT (2026-12-02): размер PiP-окна в % от экрана (40..160, дефолт 100). */
        val pipSizePercent: Int,
        /**
         * OK-IMPL-1 (Stage 7) + FEED-FIX-4 (#349): включение внешних видео
         * (YouTube/OK iframe/...) И нативного OK-воспроизведения.
         * Default true — пользователь запросил «тумблер включён по умолчанию».
         * VK-видео играет нативно всегда — этот флаг на VK НЕ влияет.
         * При false VideoPlatformRouter показывает placeholder
         * «Внешние видео отключены» вместо OkWebViewPlayer/нативного OK.
         */
        val externalVideosEnabled: Boolean,
        /**
         * Fix #337: редактор панелей. JSON-массив route-строк в порядке отображения.
         *  - sidebarItemsOrder: dynamic-пункты боковой панели (без фикс. Офлайн/Настройки/Выйти).
         *  - bottomBarItemsOrder: все пункты нижней панели.
         * sidebarItemsHidden / bottomBarItemsHidden — JSON-массив скрытых route.
         */
        val sidebarItemsOrder: String,
        val sidebarItemsHidden: String,
        val bottomBarItemsOrder: String,
        val bottomBarItemsHidden: String,
        // Stories (Fix #100)
        val autoCacheStories: Boolean,
        val storyCacheLimitMb: Int,
        val storiesShown: Boolean,
        // P0.18 #STORY-SWIPE-HINTS: показ стрелок-подсказок свайпа в StoryViewer.
        // Default: true. Исчезают после первого свайпа. Выключается в настройках.
        val storiesSwipeHints: Boolean,
        // Audio auto-cache (Fix #110)
        val autoCacheAudio: Boolean,
        // Network
        val netSslPinning: Boolean,
        val netAwayBypass: Boolean,
        val netAdBlock: Boolean,
        /** Mobile-web API gateway (web.api.vk.ru). See VKEndpoints.WEB_API_HOST. */
        val netUseWebApiGateway: Boolean,
        /** #AUDIO-WRITE-ANDROID-GW: audio-WRITE через api.vk.ru (Fenrir-подход). */
        val audioWriteUseAndroidGateway: Boolean,
        /**
         * P1.1c #URL-LOG: логировать полный URL каждого VK API-запроса (host + method).
         * Default false — добавляет ~500 строк/час при включении.
         * Включается из NETWORK-вкладки SettingsScreen для диагностики:
         *  - err=3 'Unknown method' — какой host вернул?
         *  - подозрение на misconfigured apiHost (api.vk.com vs api.vk.ru)
         *  - проверка forceWebGateway routing
         */
        val netLogApiUrls: Boolean,
        val netProxyEnabled: Boolean,
        val netProxyHost: String,
        val netProxyPort: Int,
        // Locker
        val lockerEnabled: Boolean,
        val lockerPinHash: String,
        val lockerBiometric: Boolean,
        val lockerOnBackground: Boolean,
        // Navigation
        val lastRoute: String,
        // #NAV-GROUP-VIDEO-RESTORE (Fix #344): сообщество для восстановления
        // после смерти процесса (долгий просмотр видео).
        val lastCommunityId: Long = 0L,
        val lastCommunityScroll: Int = 0,
        // Fix #189: Auth Domains Config — настраиваемые VK домены.
        // Хосты без scheme (например "oauth.vk.com" или "oauth.vk.ru").
        // Scheme добавляется в AuthDomainsConfig при формировании URL.
        val authOauthHost: String,
        val authIdHost: String,
        val authLoginHost: String,
        val authMobileWebHost: String,
        val authApiHost: String,
        val authWebClientId: String,
        val authForceRevoke: Boolean,
        // #SETTINGS-DOMAINS (2026-10-14): доп. домены.
        val authWebApiHost: String,     // web.api.vk.ru / web.api.vk.com
        val authUserapiHost: String,    // userapi.com / userapi.ru (аватарки/фото)
        val authMediaCdnHost: String,   // vkuserphoto.ru / vkuserphoto.com
        val authOkCdnHost: String,      // okcdn.ru / okcdn.com
        val authMyCdnHost: String,      // mycdn.me / mycdn.men
        val authQueuev4Host: String,    // queuev4.vk.ru / queuev4.vk.com
        val authEhHost: String,         // eh.vk.ru / eh.vk.com
        val authVkDomain: String,       // vk.ru / vk.com (основной домен)
        // #AUDIO-WEB-HEADERS: 5 browser headers для web.api.vk.ru (настраиваются из UI «headers»).
        val audioSecChUa: String,
        val audioSecChUaMobile: String,
        val audioSecChUaPlatform: String,
        val audioSecGpc: String,
        val audioPriority: String,
        // #DEAD-CODE-REMOVAL (2026-10-27): audioAcceptEncoding field removed
        // (WebAcceptEncodingInterceptor хардкодит, в HTTP не попадало).
        /**
         * Fix #302 (Task 2-b): JSON-кэш состояний sn_* notification toggles
         * из settingsGeneral.getNotifySettings(page="notify"). Формат:
         * `{"sn_messages":true,"sn_chats":false,...}`. Пустая строка = нет
         * кэша (используются defaults из NOTIFY_DEFAULTS в SettingsScreen).
         */
        val notifyCacheJson: String,
        // P3.1: emailNotifyFreq field удалён — DEAD STORE. EmailNotifyCard (SettingsScreen.kt:8564)
        // переведён на серверный BFF page=email (settingsGeneralGetNotifySettings). Поле было
        // @Deprecated, единственный consumer — Snapshot constructor в FeedScreen.kt:256 (initial).
        // Реальных readers в app/ — 0.

        /**
         * §42 #PUSH-NOTIFICATIONS: локальные push-уведомления для VK-событий
         * (лайки/комментарии/репосты/ответы/подписки/упоминания/подарки/стена).
         *
         * В отличие от sn_* toggles (server-side, управляют что VK шлёт через FCM),
         * эти — client-side: управляют показывает ли PinoK system notification
         * когда NotificationsPoller находит новые элементы в notifications.getRedesign.
         *
         * pushEnabled — глобальный master toggle. Если false — poller не запускается.
         * Per-category toggles — проверяются при показе каждого уведомления.
         * pushPollingIntervalSec — интервал fallback-опроса (60-600с, default 120).
         * pushLastSeenKeys — CSV последних увиденных uniqueKey (для diff, max 100).
         */
        val pushEnabled: Boolean,
        val pushLikes: Boolean,
        val pushComments: Boolean,
        val pushReplies: Boolean,
        val pushFollows: Boolean,
        val pushMentions: Boolean,
        val pushReposts: Boolean,
        val pushWall: Boolean,
        val pushGifts: Boolean,
        val pushOther: Boolean,
        val pushPollingIntervalSec: Int,
        val pushLastSeenKeys: String,

        /**
         * #COMMUNITY-POSTS: push-уведомления о новых постах из подписанных сообществ.
         * communityPostPushEnabled — тумблер фичи (client-side, default true).
         * communityPostsSeenKeys — CSV последних увиденных ключей постов
         *   ("ownerId_id", для diff, max 100). Поля с дефолтами (прецедент
         *   callsDnsPinIp ниже): существующие именованные конструкторы Snapshot
         *   (FeedScreen.kt) собираются без правок.
         */
        val communityPostPushEnabled: Boolean = true,
        val communityPostsSeenKeys: String = "",
        /**
         * #COMMUNITY-POSTS: цвет уведомлений о новых постах сообществ.
         * ARGB int (default серый 0x9E9E9E — НЕ 0, чтобы не спутать с «системный»).
         * Потребитель — CommunityPostsPoller.showPostNotification (setColor).
         */
        val communityPostColor: Int = 0x9E9E9E,
        /**
         * #DOZE-RELIABILITY: время (мс epoch) последнего показа диалога-предложения
         * отключить оптимизацию батареи. 0 = никогда. Нужен, чтобы не спамить
         * запросом (показываем не чаще раза в 7 дней, пока пользователь не разрешит).
         */
        val batteryExemptionAskedAt: Long = 0L,

        /**
         * §42.2 #PUSH-ENHANCED: расширенные настройки отображения и группировки.
         *
         * Проблема (скриншот 20260802_221731): 25 уведомлений «Новое уведомление (N)»
         * заливают шторку — нет группировки, нет summary, не сворачиваются.
         *
         * Решение: configurable grouping + group summary (InboxStyle) + privacy
         * preview modes + auto-dismiss + quiet hours + avatar + action buttons.
         */
        /** Авто-скрытие: 0 = никогда, иначе ms до auto-cancel (5000/10000/30000/60000/1800000). */
        val pushAutoDismissMs: Long,
        /** Режим превью: "full" (отправитель+текст) / "sender_only" (только отправитель) / "hidden" (скрыть всё). */
        val pushPreviewMode: String,
        /** Длина превью текста (0/40/80/160 символов). */
        val pushPreviewLength: Int,
        /** Quiet hours: не показывать push в заданное окно (default false). */
        val pushQuietHoursEnabled: Boolean,
        /** Начало quiet hours в минутах от полуночи (default 1320 = 22:00). */
        val pushQuietHoursStart: Int,
        /** Конец quiet hours в минутах от полуночи (default 480 = 08:00). */
        val pushQuietHoursEnd: Int,
        /** Показывать аватар отправителя как large icon (default true). */
        val pushShowAvatar: Boolean,
        /** Показывать BigPicture для фото-уведомлений (default true). */
        val pushShowBigPicture: Boolean,
        /** Звук уведомления (default true; false = silent channel). */
        val pushSoundEnabled: Boolean,
        /** Вибрация (default true). */
        val pushVibrationEnabled: Boolean,
        /** Цвет LED: 0 = системный, иначе ARGB int. */
        val pushLedColor: Int,
        /**
         * Режим группировки:
         * - "none": каждое уведомление отдельно (старое поведение).
         * - "category": по типу (лайки вместе, комментарии вместе) — default.
         * - "community": по сообществу/владельцу родительского объекта.
         * - "user": по отправителю (feedbackIds.first()).
         */
        val pushGroupingMode: String,
        /** Порог сворачивания: при >= N уведомлений в группе — показываем summary (InboxStyle). */
        val pushGroupThreshold: Int,
        /** Показывать кнопку «Прочитать» в уведомлении (default true). */
        val pushActionButtons: Boolean,
        /** §46 #REMOTE-INPUT: показывать кнопку «Ответить» с RemoteInput (default true). */
        val pushReplyButton: Boolean,
        /** CSV заглушённых user IDs (push от них не показываются). */
        val pushPerUserMuted: String,
        /** Задержка перед показом (grace period ms, 0 = сразу). */
        val pushShowDelayMs: Long,
        /**
         * §42.3 #PUSH-SOURCE-FILTER: фильтр по источнику уведомления.
         *
         * pushFromCommunities — показывать уведомления где parentOwnerId < 0
         *   (события на контенте сообществ: посты групп, фото групп, ...).
         * pushFromUsers — показывать где parentOwnerId > 0 (контент пользователей).
         *
         * Оба default true. Если выключить pushFromCommunities — не будут
         * показываться лайки/комментарии на постах сообществ и т.п.
         */
        val pushFromCommunities: Boolean,
        val pushFromUsers: Boolean,
        /** §49.5.1 #SAFETY-NET-ALERTS: показывать уведомления о подозрительных входах. */
        val pushSafetyNetAlerts: Boolean,
        /** §49.5.1: интервал polling SecurityAlerts (минуты, default 10). */
        val safetyNetPollIntervalMin: Int,
        // Fix #390 #NOTIFY-MODES: режим уведомлений (значения — companion
        // NOTIFY_MODE_*: 0=только Сообщения, 1=Сообщения+Сообщества, 2=только
        // Сообщества, 3=Тихий — только Сообщения без звука/вибрации).
        // Default = NOTIFY_MODE_ALL — прежнее поведение. Поля с дефолтами
        // (прецедент callsDnsPinIp ниже): существующие вызовы конструктора
        // Snapshot с именованными аргументами (например dummy-снапшот
        // FeedScreen:234) остаются компилируемыми без правок.
        val notifyMode: Int = NOTIFY_MODE_ALL,
        /** Fix #390 #NOTIFY-MODES: звук уведомлений от сообществ (default true). */
        val notifyCommunitiesSound: Boolean = true,
        /** Fix #390 #NOTIFY-MODES: вибрация уведомлений от сообществ (default true). */
        val notifyCommunitiesVibration: Boolean = true,
        /**
         * #MSG-PRIORITY: личные сообщения — высокий приоритет (обход DND). Default true.
         * Вкл → DM идут в [re.pinok.realtime.MessageNotifier.CHANNEL_MESSAGES_PRIORITY]
         * (setBypassDnd=true) и НЕ сапрессаются quiet-hours/server-DND. Выкл → прежний
         * канал `messages` + silent-downgrade (как раньше). Сообщества этот флаг не
         * касается. Поле с дефолтом — прецедент notifyCommunitiesSound выше: existing
         * именованные конструкторы Snapshot остаются компилируемыми без правок.
         */
        val messagesHighPriority: Boolean = true,
        /**
         * P0.3 #SERVER-DND: cached server-side silent_until (Unix seconds).
         * 0 = DND выключен или ещё не опрошен. Пишется NotificationsPoller.pollOnce
         * (~2 мин), читается SovaApp.startMessageNotifier чтобы локально подавлять
         * звук push'ей во время server-side DND (PinoK не использует FCM, поэтому
         * VK-side mute сам по себе ничего не глушит).
         *
         * Дефолт 0L задан явно — прецедент notifyMode: существующие именованные
         * конструкторы Snapshot в чужих файлах (FeedScreen collectAsState initial)
         * продолжают собираться без правок.
         */
        val silentUntil: Long = 0L,
        /** W30-3 #VIDEO-BG-PLAYER: шаг прокрутки фонового видео-плеера в секундах (default 10). */
        val videoSeekStepSec: Int = 10,
        /** #VIDEO-BG-TOGGLE (волна 39): фоновое воспроизведение видео (default true). */
        val videoBackgroundPlay: Boolean = true,
        /**
         * #PLYR-PATTERNS: сохранённая скорость воспроизведения видео (default 1.0).
         * Читается в VideoPlayerScreen при открытии (ExoPlayer.setPlaybackSpeed
         * в remember(resolvedVideo) блоке). Пишется при выборе скорости в
         * VKSettingsPopup.onPlaybackRateSelected. Range 0.25..4.0.
         */
        val videoPlaybackRate: Float = 1.0f,
        /** #CTRL-COLOR (2026-12-21): цвет контролов плеера — ключ пресета. #CTRL-GREEN (2026-12-22): default "green" (запрос пользователя). */
        val videoControlsColor: String = "green",
        // Волна 31 #AUDIO-BG-PAGER: чекпоинт фоновой пагинации «Моя музыка».
        // Поля с дефолтом (прецедент callsDnsPinIp ниже) — существующие
        // именованные конструкторы Snapshot в чужих файлах собираются без правок.
        /** Серверный offset последней успешной страницы пейджера (default 0). */
        val myMusicPagedOffset: Int = 0,
        /** VK total, сохранённый вместе с чекпоинтом (0 = неизвестен). */
        val myMusicTotal: Int = 0,
        // Волна 43 #UPDATER-SOURCE: сменный источник обновлений (docs/UPDATER-PLAN.md §4).
        /** Кастомный URL манифеста (пусто = встроенный дефолт updater'а). */
        val updateManifestUrl: String = "",
        /** Bearer-токен приватного репозитория (пусто = без заголовка). Локальный секрет. */
        val updateToken: String = "",
        /** #UPDATER-AUTOCHECK: проверка обновлений при запуске приложения (default false — ноль фонового трафика без ведома юзера). */
        val updateAutostartCheck: Boolean = false,
        /** Время последней успешной проверки (троттлинг автопроверок; 0 = никогда). */
        val updateLastCheckMs: Long = 0L,
        /** «Пропустить эту версию» — versionCode, скрытый из баннера (0 = нет). */
        val updateSkippedCode: Int = 0,
        /** ETag последнего ответа для условного GET (If-None-Match → 304 без тела). */
        val updateEtag: String = "",
        /** Волна 45 #UPDATER-ROLLBACK: сырой JSON последнего успешно загруженного манифеста
         *  (список «Версии из манифеста» переживает перезапуск процесса; пусто = не было проверки). */
        val updateLastManifestJson: String = "",
        // #CALLS: queuev4 credential для звонков (можно ввести вручную из localStorage).
        val callsQueueKey: String,
        val callsQueueTs: Long,
        /** #CALLS: vchat session_key (из localStorage _okcls_anonymLogin). Fallback для vchat API. */
        val callsSessionKey: String,
        /** #CALLS: okcdn uid (из _okcls_anonymLogin) — userId в WS URL сигналинга. */
        val callsSessionUid: Long,
        /** P0.43-CALLS-FIX: session_secret_key из auth.anonymLogin — нужен для calls.subscribeToQueue. */
        val callsSessionSecret: String = "",
        /** #CALLS: $Ksd-токен (calls_token_with_url) — auth_token для auth.anonymLogin v3. */
        val callsCallToken: String,
        /** #CALLS-VIDEO-RX (Этап 1, CALLS_MAP §11.2.5): приём видео собеседника
         *  во входящем видео-звонке (recvonly). Kill-switch: при нативном краше
         *  декодера на конкретном устройстве выключается в Настройки → Звонки
         *  БЕЗ пересборки (fallback — прежнее поведение a=inactive). Default true. */
        val callsVideoRx: Boolean,
        val music2Enabled: Boolean,
        /** #MESSAGES2-TOGGLE (2026-12-01): показ дубля «Сообщения 2» в боковой панели (default false). */
        val messages2Enabled: Boolean,
        // #SETTINGS-DEVTAB (2026-10-14): глобальный kill-switch звонков (default false).
        val callsEnabled: Boolean,
        // #AUTH2 (2026-10-17): «Авторизация 2» — альтернативный флоу входа (прямой HTTP).
        val authV2Enabled: Boolean,
        // #AUTH-SWAP: видимость кнопки «Войти через VK» на LandingScreen (default false — скрыта).
        val authV1Enabled: Boolean = false,
        /** AUTH2-HINT-DISMISS: «больше не показывать» инструкцию V2. */
        val authV2HintDisabled: Boolean = false,
        /** #CALLS-SYMMETRIC (01.09, Этап 2-заготовка): отправлять чёрную видеозаглушку
         *  (320×180@10fps, БЕЗ камеры и разрешения CAMERA) — answer m=video становится
         *  sendrecv, звонок симметричен как у офиц. клиента. Гипотеза: официальный
         *  клиент в same-NAT Wi-Fi не начинает ICE-проверки против recvonly-ответа.
         *  Default true (первый шаг Этапа 2; при включении камеры заменится на неё). */
        val callsVideoTx: Boolean,
        /** #CALLS-SWDECODE (01.09): принудительный SoftwareVideoDecoderFactory вместо
         *  DefaultVideoDecoderFactory — решающая диагностика чёрного экрана при
         *  декодирующемся видео (HW-текстуры MTK vs композиция). Вступает после
         *  перезапуска приложения (фабрика создаётся один раз на процесс).
         *  Default false. */
        val callsVideoSwDecode: Boolean,
        /** #CALLS-AEC-TOGGLE: hardware AEC/NS движка звонков (default true).
         *  Потребитель — WebRtcEngine.initialize (JavaAudioDeviceModule).
         *  Применяется при СЛЕДУЮЩЕМ звонке (модуль создаётся на звонок). */
        val callsEchoCancel: Boolean,
        /**
         * #CALLS-DNS-PIN: ручной IPv4 для пина okcdn-доменов звонков
         * (calls.okcdn.ru / calls-test.okcdn.ru / api.mycdn.me — сигналинг
         * и vchat API). Пустая строка = авто (встроенный 155.212.204.12).
         * Читается Dns.lookup() из @Volatile prefsSnapshot на каждое НОВОЕ
         * соединение — смена применяется без перезапуска приложения.
         *
         * Дефолт "" задан явно (единственное поле с дефолтом в Snapshot):
         * все конструкторы именованные, но initial-конструкция в
         * FeedScreen (collectAsState) живёт в чужом файле — с дефолтом она
         * продолжает собираться без правок.
         */
        val callsDnsPinIp: String = "",
        // P0.42-CALLS: флаг "не показывать предупреждение об ошибке 101".
        val callsApiKeyWarningShown: Boolean = false,
        /**
         * #LOG-SECTIONS (волна 31-f): CSV выключенных секций логов
         * ("#IM,#AUDIO,…"; "" = все секции логируются). Дефолт задан явно —
         * прецедент callsDnsPinIp выше: именованные конструкторы Snapshot
         * в чужих файлах (FeedScreen) собираются без правок.
         */
        val logSectionsOff: String = "",
        /**
         * #LOG-ERRORS-ONLY (2026-09-30): only ERROR entries are recorded.
         * Default = true. Applied in SovaApp.onCreate via AppLog.setErrorsOnly().
         */
        val logErrorsOnly: Boolean = true,
        /**
         * #LOG-CONFIG (2026-10-01): max размер файла лога в байтах.
         * Default = 2 MiB (2L * 1024 * 1024). Дефолт задан явно — прецедент
         * logSectionsOff выше.
         */
        val logMaxSizeBytes: Long = 2L * 1024 * 1024,
        /**
         * #LOG-CONFIG (2026-10-01): срок хранения логов в днях.
         * Default = 0 (выкл). Дефолт задан явно — прецедент logSectionsOff выше.
         */
        val logRetentionDays: Int = 0,
        /**
         * #LOG-CONFIG (2026-10-01): автоочистка логов. Default = false.
         * Дефолт задан явно — прецедент logSectionsOff выше.
         */
        val logAutoClean: Boolean = false,
        /**
         * #LOG-CONFIG (2026-10-01): ёмкость буфера логов. Default = 4000.
         * Дефолт задан явно — прецедент logSectionsOff выше.
         */
        val logBufferCapacity: Int = 4000,
        /**
         * Волна 45-д #SETTINGS-CRYPTO: шифровать файл экспорта настроек.
         * Дефолт false задан явно — прецедент logSectionsOff выше: именованные
         * конструкторы Snapshot в чужих файлах собираются без правок.
         * Код шифрования в настройках НЕ хранится (вводится в диалоге экспорта
         * и заново при импорте на другой установке — см. SovaPrefsCrypto).
         */
        val settingsExportEncrypt: Boolean = false,
        /**
         * #CHAT-APPEARANCE (2026-10-16): независимый шрифт диалога. chatFontOverride —
         * тумблер включения; chatFontSizeIndex — индекс размера текста (список FontSpec,
         * см. CHAT_FONT_SIZES_SP); chatTextColorIndex — индекс цвета текста в
         * SovaColors.accents (0 = системный по умолчанию). Не зависят от глобального
         * fontScale/uiScale — применяются только в диалогах (чаты/каналы).
         * Дефолты заданы явно — прецедент logSectionsOff выше.
         */
        val chatFontOverride: Boolean = false,
        val chatFontSizeIndex: Int = 0,
        // ARGB Int цвет текста диалога (0 = не выбран → системный/тема). Задан явно —
        // прецедент logSectionsOff выше.
        val chatTextColorArgb: Int = 0,
        /**
         * #CHAT-BACKGROUND (2026-10-16): независимый фон диалога. chatBgOverride — тумблер
         * включения; chatBgColorArgb — точный ARGB Int цвета фона диалога (0 = не выбран →
         * системная тема). Влияет только на фон списка сообщений в чатах/каналах.
         * Дефолт задан явно — прецедент logSectionsOff выше.
         */
        val chatBgOverride: Boolean = false,
        val chatBgColorArgb: Int = 0,
        /**
         * #MSG-BUBBLE-COLOR (2026-11): независимый цвет пузыря (рамки сообщения).
         * msgBubbleColorOverride — тумблер включения; msgBubbleColorArgb — точный
         * ARGB Int цвета (0 = не выбран → системный primary/surfaceVariant).
         * Влияет на фон bubble исходящих И входящих сообщений (обоих). В bubble-less
         * режиме применяется с alpha=0.08 для outgoing, incoming — Transparent.
         * Дефолт задан явно — прецедент chatBgOverride выше.
         */
        val msgBubbleColorOverride: Boolean = false,
        val msgBubbleColorArgb: Int = 0,
        /**
         * #PERSIST-LOG (Task 6-LOGGER-INFRA): тумблер «Беспрерывное логирование»
         * (Настройки → Разработка). Default false. При true — PersistentLogger
         * пишет полный лог всего в filesDir/persistent_log.txt, переживает краш
         * (UncaughtExceptionHandler пишет crash-стек в файл ПЕРЕД падением процесса).
         *
         * ВНИМАНИЕ UI-субагенту (Task 7-LOGGER-UI): это поле — UI mirror в DataStore.
         * Runtime source of truth = [re.pinok.util.PersistentLogger.isEnabled]
         * (читает SharedPreferences "sova_prefs" синхронно при старте).
         * При toggle вызывай ОБА:
         *   1) [setPersistLogEnabled] (DataStore mirror — для Snapshot)
         *   2) [re.pinok.util.PersistentLogger.setEnabled] (runtime + SharedPreferences)
         */
        val persistLogEnabled: Boolean = false,
    )

    private object Keys {
        // News
        val NEWS_ADS_BLOCKED    = booleanPreferencesKey("news_ads_blocked")
        val NEWS_REPOSTS_HIDDEN = booleanPreferencesKey("news_reposts_hidden")
        val NEWS_PROMO_HIDDEN   = booleanPreferencesKey("news_promo_hidden")
        val NEWS_COLLAPSE_POST_TEXT = booleanPreferencesKey("news_collapse_post_text")
        val NEWS_POLL_INTERVAL_SEC  = intPreferencesKey("news_poll_interval_sec")
        val NEWS_AUTO_REFRESH_OFF   = booleanPreferencesKey("news_auto_refresh_off")
        // Interface
        val THEME_DARK          = booleanPreferencesKey("theme_dark")
        val THEME_ACCENT_INDEX  = intPreferencesKey("theme_accent_index")
        val THEME_DYNAMIC       = booleanPreferencesKey("theme_dynamic")
        val THEME_MONET_HYBRID  = booleanPreferencesKey("theme_monet_hybrid")
        val FONT_SCALE          = intPreferencesKey("font_scale")
        // Fix #UISCALE: масштаб всего интерфейса (float, дефолт 0.85 = −15%).
        val UI_SCALE             = floatPreferencesKey("ui_scale")
        val INTERFACE_ANIM_SPEED= intPreferencesKey("interface_anim_speed")
    val UI_FIX_BOTTOM_BAR           = booleanPreferencesKey("ui_fix_bottom_bar")
        // #DRAWER-RIGHT-SIDE (2026-12-13): боковое меню справа.
        val UI_DRAWER_ON_RIGHT           = booleanPreferencesKey("ui_drawer_on_right")
        val UI_HOME_ENABLED              = booleanPreferencesKey("ui_home_enabled")
        val UI_HOME_ROUTE                = stringPreferencesKey("ui_home_route")
        val STICKER_PHOTO_SCALE = intPreferencesKey("sticker_photo_scale")
        // Fix #237: показ плавающего значка логирования.
        val SHOW_LOG_FAB        = booleanPreferencesKey("show_log_fab")
        // CHAN-PREFS: блок «Рекомендации в каналах» в разделе каналов (default false).
        val CHANNEL_REC_ENABLED = booleanPreferencesKey("channel_rec_enabled")
        // CHAN-PREFS: кнопка «Найти канал» в разделе каналов (default false).
        val CHANNEL_FIND_ENABLED = booleanPreferencesKey("channel_find_enabled")
        // #LOG-CATEGORIES (2026-08-04): множество имён категорий логов
        // (LogCategory.name), которые пользователь ОТКЛЮЧИЛ в Settings → Log.
        // #LOG-CATEGORIES-DEFAULT-CRITICAL (2026-08-05): default =
        // AppLog.NON_CRITICAL_CATEGORY_NAMES — включены только AUTH+SYSTEM+NETWORK.
        val LOG_CATEGORIES_DISABLED = stringSetPreferencesKey("log_categories_disabled")
        // #LOG-SECTIONS (волна 31-f): CSV выключенных секций логов по маркерам
        // ("#IM,#AUDIO,…"; "" = все секции логируются — дефолт). Парсинг CSV →
        // Set — в app-слое (SovaApp.parseLogSectionsOff), не в core/data.
        val LOG_SECTIONS_OFF = stringPreferencesKey("log_sections_off")
        // #LOG-ERRORS-ONLY (2026-09-30): quiet mode - only ERROR recorded.
        val LOG_ERRORS_ONLY = booleanPreferencesKey("log_errors_only")
        // #LOG-CONFIG (2026-10-01): конфигурация хранения логов.
        val LOG_MAX_SIZE_BYTES = longPreferencesKey("log_max_size_bytes")
        val LOG_RETENTION_DAYS = intPreferencesKey("log_retention_days")
        val LOG_AUTO_CLEAN = booleanPreferencesKey("log_auto_clean")
        val LOG_BUFFER_CAPACITY = intPreferencesKey("log_buffer_capacity")
        // #PERSIST-LOG (Task 6-LOGGER-INFRA): тумблер «Беспрерывное логирование»
        // (Настройки → Разработка). Default false. DataStore mirror — runtime
        // source of truth в PersistentLogger (SharedPreferences "sova_prefs",
        // синхронный read в SovaApp.onCreate до инициализации DataStore).
        val PERSIST_LOG_ENABLED = booleanPreferencesKey("persist_log_enabled")
        // #238: показ FAB «подняться в верх ленты» в FeedScreen.
        val FEED_SHOW_SCROLL_FAB = booleanPreferencesKey("feed_show_scroll_fab")
        // #FEED-FILTER-TOGGLE: показывать панель разделов ленты.
        val FEED_SHOW_FILTER = booleanPreferencesKey("feed_show_filter")
        // #FEED-CAROUSEL (19-A): карусель фото в ленте (default true).
        val FEED_CAROUSEL_ENABLED = booleanPreferencesKey("feed_carousel_enabled")
        /** Fix #360 #PROFILE-SUGGEST-TOGGLE: блок «Возможно, вы знакомы» в профиле (default false). */
        val PROFILE_FRIEND_SUGGESTIONS = booleanPreferencesKey("profile_friend_suggestions")
        // #NET-SWITCH-POPUP: popup при переключении сети (default true).
        val NET_SWITCH_POPUP_ENABLED = booleanPreferencesKey("net_switch_popup_enabled")
        // Privacy
        val PRIVACY_OFFLINE       = booleanPreferencesKey("privacy_offline")
        val PRIVACY_DEVICE_MASK   = booleanPreferencesKey("privacy_device_mask")
        val PRIVACY_ANTI_TELEMETRY= booleanPreferencesKey("privacy_anti_telemetry")
        val PRIVACY_HIDE_LAST_SEEN= booleanPreferencesKey("privacy_hide_last_seen")
        // Messages
        val MSG_DNR          = booleanPreferencesKey("msg_dnr")
        val MSG_DNT          = booleanPreferencesKey("msg_dnt")
        val MSG_UNDELETE     = booleanPreferencesKey("msg_undelete")
        val MSG_UNEDIT       = booleanPreferencesKey("msg_unedit")
        val MSG_TYPING_INDICATOR = booleanPreferencesKey("msg_typing_indicator")
        val MSG_PIN_BAR          = booleanPreferencesKey("msg_pin_bar")
        val MSG_SHOW_FAVORITES  = booleanPreferencesKey("msg_show_favorites")
        val MSG_GROUPING         = booleanPreferencesKey("msg_grouping")
        val MSG_DATE_SEPARATORS  = booleanPreferencesKey("msg_date_separators")
        val MSG_UNREAD_DIVIDER   = booleanPreferencesKey("msg_unread_divider")
        val MSG_SCROLL_FAB       = booleanPreferencesKey("msg_scroll_fab")
        val MSG_SWIPE_REPLY      = booleanPreferencesKey("msg_swipe_reply")
        val MSG_READ_RECEIPTS    = booleanPreferencesKey("msg_read_receipts")
        val MSG_SEARCH            = booleanPreferencesKey("msg_search")
        val MSG_SHOW_CHATS_TAB    = booleanPreferencesKey("msg_show_chats_tab")
        val MSG_SHOW_CHANNELS_TAB = booleanPreferencesKey("msg_show_channels_tab")
        val MSG_MULTI_SELECT      = booleanPreferencesKey("msg_multi_select")
        val MSG_MULTI_FILE        = booleanPreferencesKey("msg_multi_file")
        val MSG_DUAL_BUTTON       = booleanPreferencesKey("msg_dual_button")
        val MSG_MUTE              = booleanPreferencesKey("msg_mute")
        val MSG_CHAT_INFO         = booleanPreferencesKey("msg_chat_info")
        val MSG_CHANNEL_MODE      = booleanPreferencesKey("msg_channel_mode")
        val MSG_FOLDERS           = booleanPreferencesKey("msg_folders")
        val MSG_FOLDERS_DATA      = stringPreferencesKey("msg_folders_data")
        // Fix #276: локальное хранилище закреплённых диалогов (JSON array of peer_id).
        val PINNED_CONVS_DATA     = stringPreferencesKey("pinned_convs_data")
        // Fix #356 #MSG-ARCHIVE: локальное хранилище архивных диалогов (JSON array of peer_id).
        val ARCHIVED_CONVS_DATA   = stringPreferencesKey("archived_convs_data")
        // Fix #392 #IM-LOCAL-PIN: локальный закреп диалогов (JSON array of peer_id в порядке
        // закрепления; "" = ключ ещё не создавался, "[]" = список сознательно пуст).
        val IM_PINNED_DIALOGS     = stringPreferencesKey("im_pinned_dialogs")
        // #PIN-ALL-TABS (2026-11-24): порядок незакреплённых диалогов (drag&drop).
        val IM_UNPINNED_ORDER    = stringPreferencesKey("im_unpinned_order")
        // #IM-FREE-REORDER (2026-12-01): тумблер «Свободное перемещение диалогов».
        val IM_FREE_REORDER      = booleanPreferencesKey("im_free_reorder")
        val IM_FREE_REORDER_MIGRATED = intPreferencesKey("im_free_reorder_migrated")
        // #IM-CHANNEL-FIX (56-b-5): кэш «уведомления канала включены» (CSV peer_id;
        // "" = ключ не создавался → все каналы молчат по умолчанию, как в VK web).
        val CHANNEL_NOTIF_ENABLED = stringPreferencesKey("channel_notif_enabled")
        // Волна 40 #BOOKMARKS-TRACKS: локальные закладки треков (JSON array of Track).
        val TRACK_BOOKMARKS_DATA  = stringPreferencesKey("track_bookmarks_data")
        // #AUDIO-BG (2026-12-19): «последний аудиотрек» для onPlaybackResumption —
        // восстановление воспроизведения по уведомлению/медиакнопке после убийства
        // процесса (пишут PlayerService.persistLastTrack / persistLastPosition,
        // читает PlayerService.onPlaybackResumption). source — playback URI
        // MediaItem (локальный файл или VK HLS URL) для повторной сборки item.
        val AUDIO_LAST_MEDIA_ID      = stringPreferencesKey("audio_last_media_id")
        val AUDIO_LAST_TITLE         = stringPreferencesKey("audio_last_title")
        val AUDIO_LAST_ARTIST        = stringPreferencesKey("audio_last_artist")
        val AUDIO_LAST_SOURCE        = stringPreferencesKey("audio_last_source")
        val AUDIO_LAST_POSITION_MS   = longPreferencesKey("audio_last_position_ms")
        val AUDIO_LAST_UPDATED_AT    = longPreferencesKey("audio_last_updated_at")
        // #SESSION-INTENT (2026-12-21): «последнее видео» для onPlaybackResumption
        // видео-сессии — зеркало #AUDIO-BG-ключей выше. Пишет/читает
        // VideoPlaybackService: saveLastVideoIfNeeded (onDestroy/onTaskRemoved)
        // и onPlaybackResumption (восстановление последнего видео).
        val VIDEO_LAST_SOURCE        = stringPreferencesKey("video_last_source")
        val VIDEO_LAST_TITLE         = stringPreferencesKey("video_last_title")
        val VIDEO_LAST_POSITION_MS   = longPreferencesKey("video_last_position_ms")
        val VIDEO_LAST_KEY           = stringPreferencesKey("video_last_key")
        // #CALLS-SNAP (2026-09-05): конфигурация сайдбара «Звонков» (Этап А3)
        val CALLS_SIDEBAR_CFG     = stringPreferencesKey("calls_sidebar_cfg")
        // #CALLS-Z (2026-09-05): Этап З2 — дефолты устройств/шумодава звонков
        // (потребитель — Этап Ж4). Форматы значений — см. Flow-свойства выше.
        val CALLS_MIC_DEFAULT     = stringPreferencesKey("calls_mic_default")
        val CALLS_ROUTE_DEFAULT   = stringPreferencesKey("calls_route_default")
        val CALLS_CAMERA_DEFAULT  = stringPreferencesKey("calls_camera_default")
        val CALLS_NOISE_CANCEL_DEFAULT = stringPreferencesKey("calls_noise_cancel_default")
        val MSG_BUBBLELESS        = booleanPreferencesKey("msg_bubbleless")
        // P4.2: LongPoll backfill — persistence ts/pts между сессиями
        val MSG_LP_BACKFILL        = booleanPreferencesKey("msg_lp_backfill")
        // #CHAT-APPEARANCE (2026-10-16): независимый шрифт и фон диалога.
        val CHAT_FONT_OVERRIDE     = booleanPreferencesKey("chat_font_override")
        val CHAT_FONT_SIZE_INDEX   = intPreferencesKey("chat_font_size_index")
        val CHAT_TEXT_COLOR_ARGB   = intPreferencesKey("chat_text_color_argb")
        val CHAT_BG_OVERRIDE       = booleanPreferencesKey("chat_bg_override")
        val CHAT_BG_COLOR_ARGB     = intPreferencesKey("chat_bg_color_argb")
        // #MSG-BUBBLE-COLOR (2026-11): независимый цвет пузыря (рамки сообщения).
        val MSG_BUBBLE_COLOR_OVERRIDE = booleanPreferencesKey("msg_bubble_color_override")
        val MSG_BUBBLE_COLOR_ARGB     = intPreferencesKey("msg_bubble_color_argb")
        // P4.1: LongPoll v14 — lp_version=14, mode=1226
        val MSG_LP_V14             = booleanPreferencesKey("msg_lp_v14")
        // §52.5 Sprint A (P0): Modern Sync API — messages.getDiff (lp_version=21)
        val MSG_MODERN_SYNC        = booleanPreferencesKey("msg_modern_sync")
        // P4.4: execute batching — группировка API-вызовов
        val MSG_EXECUTE_BATCH      = booleanPreferencesKey("msg_execute_batch")
        // P4.3: WebSocket transport для каналов (stub)
        val MSG_WS_CHANNELS        = booleanPreferencesKey("msg_ws_channels")
        val LP_LAST_TS             = longPreferencesKey("lp_last_ts")
        val LP_LAST_PTS            = longPreferencesKey("lp_last_pts")
        // P5.1: открытие ссылок из чата во внутреннем браузере (WebView).
        val OPEN_LINKS_INTERNAL    = booleanPreferencesKey("open_links_internal_browser")
        // Cache
        val CACHE_SIZE_MB     = longPreferencesKey("cache_size_mb")
        val CACHE_CUSTOM_PATH = stringPreferencesKey("cache_custom_path")
        // Music
        val MUSIC_DOWNLOAD_PATH = stringPreferencesKey("music_download_path")
        val VIDEO_DOWNLOAD_PATH = stringPreferencesKey("video_download_path")
        /** DL-EXTERNAL-ONLY: путь скачивания видео-историй (default "/Movies/PinoK/Stories/"). */
        val STORY_VIDEO_DOWNLOAD_PATH = stringPreferencesKey("story_video_download_path")
        /** DL-EXTERNAL-ONLY: путь скачивания clips (default "/Movies/PinoK/Clips/"). */
        val CLIP_DOWNLOAD_PATH  = stringPreferencesKey("clip_download_path")
        val MUSIC_HQ            = booleanPreferencesKey("music_hq")
        /** #AUD-NET: HQ на мобильной сети (default false). */
        val MUSIC_HQ_MOBILE     = booleanPreferencesKey("music_hq_mobile")
        val MUSIC_BG_PLAY       = booleanPreferencesKey("music_bg_play")
        // #OFFLINE-TAB: формат сохранения аудио ("m4a" | "mp3"). Default: "m4a".
        val AUDIO_FORMAT        = stringPreferencesKey("audio_format")
        val AUDIO_QUALITY       = stringPreferencesKey("audio_quality")
        // §42.12 P1 #3: писать MP4 metadata теги (©nam/©ART/©alb/©too). Default: true.
        val WRITE_ID3_TAGS      = booleanPreferencesKey("write_id3_tags")
        // §42.12 P2 #8: добавлять тексты из Genius в ©lyr. Default: false (opt-in).
        val WRITE_GENIUS_LYRICS = booleanPreferencesKey("write_genius_lyrics")
        // §42.12 P2 #9: промо-комментарий в cmt. Default: false.
        val WRITE_PROMO_COMMENT = booleanPreferencesKey("write_promo_comment")
        // §42.12 P3 #11: метод конвертации siren ("siren_transcoder" | "hls_native").
        val AUDIO_CONVERT_METHOD = stringPreferencesKey("audio_convert_method")
        // §42.12 P1 #5: добавлять "NN. " префикс к имени файла в плейлисте. Default: true.
        val NUM_TRACKS_IN_PLAYLIST = booleanPreferencesKey("num_tracks_in_playlist")
        val VIDEO_PREFERRED_QUALITY = stringPreferencesKey("video_preferred_quality")
        // Fix #387: предел качества на мобильной сети. Default "480".
        val MOBILE_VIDEO_QUALITY_LIMIT = stringPreferencesKey("mobile_video_quality_limit")
        // #VIDEO-AUTOPLAY: автовоспроизведение видео при открытии плеера.
        val VIDEO_AUTOPLAY         = booleanPreferencesKey("video_autoplay")
        // Fix #VIDEO-BLOCK-ADS: блокировка рекламных видео (is_ad / is_promoted).
        val VIDEO_BLOCK_ADS        = booleanPreferencesKey("video_block_ads")
        // #PIP-SIZE-DIRECT (2026-12-02): размер PiP-окна в % (40..160, дефолт 100).
        val PIP_SIZE_PERCENT       = intPreferencesKey("pip_size_percent")
        // OK-IMPL-1 (Stage 7): включение внешних видео (YouTube/OK iframe).
        val EXTERNAL_VIDEOS_ENABLED = booleanPreferencesKey("external_videos_enabled")
        // Fix #337: редактор панелей — порядок и видимость кнопок.
        val SIDEBAR_ITEMS_ORDER   = stringPreferencesKey("sidebar_items_order")
        val SIDEBAR_ITEMS_HIDDEN  = stringPreferencesKey("sidebar_items_hidden")
        val BOTTOMBAR_ITEMS_ORDER = stringPreferencesKey("bottombar_items_order")
        val BOTTOMBAR_ITEMS_HIDDEN = stringPreferencesKey("bottombar_items_hidden")
        // #BOTTOM-DEFAULT-4: миграция на новый дефолт (4 кнопки: Профиль,
        // Сообщения, Музыка, Видео). 0 = не применена, 1 = применена.
        val PANEL_DEFAULTS_V2 = intPreferencesKey("panel_defaults_v2")
        val PANEL_DEFAULTS_V3 = intPreferencesKey("panel_defaults_v3")

        // Stories (Fix #100)
        val AUTO_CACHE_STORIES   = booleanPreferencesKey("auto_cache_stories")
        val STORY_CACHE_LIMIT_MB = intPreferencesKey("story_cache_limit_mb")
        val STORIES_SHOWN        = booleanPreferencesKey("stories_shown")
        // P0.18: стрелки-подсказки свайпа в StoryViewer (default true, выключается в настройках).
        val STORIES_SWIPE_HINTS = booleanPreferencesKey("stories_swipe_hints")
        // Audio auto-cache (Fix #110)
        val AUTO_CACHE_AUDIO     = booleanPreferencesKey("auto_cache_audio")
        // Network
        val NET_SSL_PINNING   = booleanPreferencesKey("net_ssl_pinning")
        val NET_AWAY_BYPASS   = booleanPreferencesKey("net_away_bypass")
        val NET_AD_BLOCK      = booleanPreferencesKey("net_ad_block")
        val NET_USE_WEB_API_GATEWAY = booleanPreferencesKey("net_use_web_api_gateway")
        // #AUDIO-WRITE-ANDROID-GW: тумблер Fenrir-подхода (audio-WRITE через api.vk.ru).
        val AUDIO_WRITE_USE_ANDROID_GATEWAY = booleanPreferencesKey("audio_write_use_android_gw")
        // P1.1c #URL-LOG (Вариант C): toggle для логирования URL каждого API-запроса.
        // Default false — 0 шума. Включается из NETWORK-вкладки SettingsScreen.
        val NET_LOG_API_URLS        = booleanPreferencesKey("net_log_api_urls")
        val NET_PROXY_ENABLED = booleanPreferencesKey("net_proxy_enabled")
        val NET_PROXY_HOST    = stringPreferencesKey("net_proxy_host")
        val NET_PROXY_PORT    = intPreferencesKey("net_proxy_port")
        // Locker
        val LOCKER_ENABLED      = booleanPreferencesKey("locker_enabled")
        val LOCKER_PIN_HASH     = stringPreferencesKey("locker_pin_hash")
        val LOCKER_BIOMETRIC    = booleanPreferencesKey("locker_biometric")
        val LOCKER_ON_BACKGROUND= booleanPreferencesKey("locker_on_background")
        // #LOCKER-BG-MIGRATION (волна 36): одноразовый флаг миграции тумблера
        // «Блокировка при возврате из фона» для устройств с PIN до #LOCKER-UX.
        val LOCKER_BG_MIGRATED  = intPreferencesKey("locker_bg_migrated")
        // #LOCKER-UX-3: одноразовый сброс зависимых пунктов локера
        // (migrateLockerDependentsOff: биометрия off всегда, onBackground off
        // без PIN).
        val LOCKER_DEP_MIGRATED = intPreferencesKey("locker_dep_migrated")
        // Navigation
        val LAST_ROUTE           = stringPreferencesKey("last_route")
        // #NAV-GROUP-VIDEO-RESTORE (Fix #344): контекст сообщества.
        val LAST_COMMUNITY_ID    = longPreferencesKey("last_community_id")
        val LAST_COMMUNITY_SCROLL = intPreferencesKey("last_community_scroll")
        // Fix #189: Auth Domains Config — настраиваемые VK домены.
        val AUTH_OAUTH_HOST      = stringPreferencesKey("auth_oauth_host")
        val AUTH_ID_HOST         = stringPreferencesKey("auth_id_host")
        val AUTH_LOGIN_HOST      = stringPreferencesKey("auth_login_host")
        val AUTH_MOBILE_WEB_HOST = stringPreferencesKey("auth_mobile_web_host")
        val AUTH_API_HOST        = stringPreferencesKey("auth_api_host")
        val AUTH_WEB_CLIENT_ID   = stringPreferencesKey("auth_web_client_id")
        val AUTH_FORCE_REVOKE    = booleanPreferencesKey("auth_force_revoke")
        // #SETTINGS-DOMAINS (2026-10-14): дополнительные настраиваемые VK-домены.
        val AUTH_WEB_API_HOST    = stringPreferencesKey("auth_web_api_host")     // web.api.vk.ru
        val AUTH_USERAPI_HOST    = stringPreferencesKey("auth_userapi_host")     // *.userapi.com (аватарки/фото)
        val AUTH_MEDIA_CDN_HOST  = stringPreferencesKey("auth_media_cdn_host")   // *.vkuserphoto.ru
        val AUTH_OK_CDN_HOST     = stringPreferencesKey("auth_okcdn_host")       // calls/video: *.okcdn.ru
        val AUTH_MY_CDN_HOST     = stringPreferencesKey("auth_mycdn_host")       // видео/аудио: mycdn.me
        val AUTH_QUEUEV4_HOST    = stringPreferencesKey("auth_queuev4_host")     // queuev4.vk.ru / .com
        val AUTH_EH_HOST         = stringPreferencesKey("auth_eh_host")          // EventHub: eh.vk.ru / .com
        val AUTH_VK_DOMAIN       = stringPreferencesKey("auth_vk_domain")        // основной домен: vk.ru / vk.com
        // #AUDIO-WEB-HEADERS (настройка из UI «Аудио»): 6 browser headers для web.api.vk.ru.
        // VK WAF проверяет их наличие, без них отдаёт decoy err=3 'Unknown method'.
        // Defaults — из HAR #53 (audio.createPlaylist 200 OK). Пользователь может
        // менять в Настройки → Аудио (например Chrome 157 если обновился).
        val AUDIO_HEADER_SEC_CH_UA          = stringPreferencesKey("audio_hdr_sec_ch_ua")
        val AUDIO_HEADER_SEC_CH_UA_MOBILE   = stringPreferencesKey("audio_hdr_sec_ch_ua_mobile")
        val AUDIO_HEADER_SEC_CH_UA_PLATFORM = stringPreferencesKey("audio_hdr_sec_ch_ua_platform")
        val AUDIO_HEADER_SEC_GPC            = stringPreferencesKey("audio_hdr_sec_gpc")
        val AUDIO_HEADER_PRIORITY            = stringPreferencesKey("audio_hdr_priority")
        // #DEAD-CODE-REMOVAL (2026-10-27): AUDIO_HEADER_ACCEPT_ENCODING removed
        // (WebAcceptEncodingInterceptor хардкодит, поле не использовалось).
        // Fix #302 (Task 2-b): кэш sn_* notification toggles (JSON map).
        val NOTIFY_CACHE_JSON    = stringPreferencesKey("notify_cache_json")
        // P3.1: EMAIL_NOTIFY_FREQ key удалён — DEAD STORE (поле emailNotifyFreq удалено из Snapshot).

        // §42 #PUSH-NOTIFICATIONS: локальные push-уведомления.
        val PUSH_ENABLED            = booleanPreferencesKey("push_enabled")
        val PUSH_LIKES              = booleanPreferencesKey("push_likes")
        val PUSH_COMMENTS           = booleanPreferencesKey("push_comments")
        val PUSH_REPLIES            = booleanPreferencesKey("push_replies")
        val PUSH_FOLLOWS            = booleanPreferencesKey("push_follows")
        val PUSH_MENTIONS           = booleanPreferencesKey("push_mentions")
        val PUSH_REPOSTS            = booleanPreferencesKey("push_reposts")
        val PUSH_WALL               = booleanPreferencesKey("push_wall")
        val PUSH_GIFTS              = booleanPreferencesKey("push_gifts")
        val PUSH_OTHER              = booleanPreferencesKey("push_other")
        val PUSH_POLLING_INTERVAL   = intPreferencesKey("push_polling_interval_sec")
        val PUSH_LAST_SEEN_KEYS     = stringPreferencesKey("push_last_seen_keys")

        // §42.2 #PUSH-ENHANCED: расширенные настройки.
        val PUSH_AUTO_DISMISS_MS     = longPreferencesKey("push_auto_dismiss_ms")
        val PUSH_PREVIEW_MODE       = stringPreferencesKey("push_preview_mode")
        val PUSH_PREVIEW_LENGTH     = intPreferencesKey("push_preview_length")
        val PUSH_QUIET_HOURS_ENABLED= booleanPreferencesKey("push_quiet_hours_enabled")
        val PUSH_QUIET_HOURS_START  = intPreferencesKey("push_quiet_hours_start")
        val PUSH_QUIET_HOURS_END    = intPreferencesKey("push_quiet_hours_end")
        // P0.3 #SERVER-DND: кэш server-side silent_until (account.getSilentModeStatus).
        // Пишется NotificationsPoller.pollOnce каждые ~2 мин; читается
        // SovaApp.startMessageNotifier чтобы локально подавлять звук push'ей
        // (PinoK не использует FCM, поэтому VK-side mute ничего не глушит).
        val SILENT_UNTIL            = longPreferencesKey("silent_until")
        val PUSH_SHOW_AVATAR        = booleanPreferencesKey("push_show_avatar")
        val PUSH_SHOW_BIG_PICTURE   = booleanPreferencesKey("push_show_big_picture")
        val PUSH_SOUND_ENABLED      = booleanPreferencesKey("push_sound_enabled")
        val PUSH_VIBRATION_ENABLED  = booleanPreferencesKey("push_vibration_enabled")
        val PUSH_LED_COLOR          = intPreferencesKey("push_led_color")
        val PUSH_GROUPING_MODE      = stringPreferencesKey("push_grouping_mode")
        val PUSH_GROUP_THRESHOLD    = intPreferencesKey("push_group_threshold")
        // §42.6 #PUSH-NO-GROUP-DEFAULT: флаг one-time миграции (0→1).
        val PUSH_GROUPING_MIGRATED  = intPreferencesKey("push_grouping_migrated")
        // #READ-RECEIPTS-DEFAULT (волна 34): флаг one-time миграции (0→1).
        val READ_RECEIPTS_MIGRATED  = intPreferencesKey("read_receipts_migrated")
        val PUSH_ACTION_BUTTONS     = booleanPreferencesKey("push_action_buttons")
        // §46 #REMOTE-INPUT: кнопка «Ответить» с RemoteInput.
        val PUSH_REPLY_BUTTON       = booleanPreferencesKey("push_reply_button")
        val PUSH_PER_USER_MUTED     = stringPreferencesKey("push_per_user_muted")
        val PUSH_SHOW_DELAY_MS      = longPreferencesKey("push_show_delay_ms")
        // §42.3 #PUSH-SOURCE-FILTER: фильтр по источнику.
        val PUSH_FROM_COMMUNITIES   = booleanPreferencesKey("push_from_communities")
        // §49.5.1 #SAFETY-NET-ALERTS (2026-08-04)
        val PUSH_SAFETY_NET_ALERTS  = booleanPreferencesKey("push_safety_net_alerts")
        val SAFETY_NET_POLL_INTERVAL = intPreferencesKey("safety_net_poll_interval_min")
        val PUSH_FROM_USERS         = booleanPreferencesKey("push_from_users")
        // Fix #390 #NOTIFY-MODES: режим уведомлений + звук/вибрация от сообществ.
        val NOTIFY_MODE             = intPreferencesKey("notify_mode")
        val NOTIFY_COMMUNITIES_SOUND = booleanPreferencesKey("notify_communities_sound")
        val NOTIFY_COMMUNITIES_VIBRATION = booleanPreferencesKey("notify_communities_vibration")
        // #MSG-PRIORITY: личные сообщения — высокий приоритет (обход DND).
        val MESSAGES_HIGH_PRIORITY = booleanPreferencesKey("messages_high_priority")
        // W30-3 #VIDEO-BG-PLAYER: шаг прокрутки фонового видео-плеера (секунды).
        val VIDEO_SEEK_STEP_SEC = intPreferencesKey("video_seek_step_sec")
        // #VIDEO-BG-TOGGLE (волна 39): фоновое воспроизведение видео вкл/выкл.
        val VIDEO_BG_PLAY = booleanPreferencesKey("video_bg_play")
        // #PLYR-PATTERNS: сохранённая скорость воспроизведения видео (0.25..4.0).
        val VIDEO_PLAYBACK_RATE = floatPreferencesKey("video_playback_rate")
        // #CTRL-COLOR (2026-12-21): цвет элементов управления видео-плеера (строковый ключ пресета).
        val VIDEO_CONTROLS_COLOR = stringPreferencesKey("video_controls_color")
        // Волна 31 #AUDIO-BG-PAGER: чекпоинт фоновой пагинации «Моя музыка».
        val MY_MUSIC_PAGED_OFFSET = intPreferencesKey("my_music_paged_offset")
        val MY_MUSIC_TOTAL = intPreferencesKey("my_music_total")
        // Волна 43 #UPDATER-SOURCE: сменный источник обновлений + автопроверка.
        val UPDATE_MANIFEST_URL   = stringPreferencesKey("update_manifest_url")
        val UPDATE_TOKEN          = stringPreferencesKey("update_token")
        val UPDATE_AUTOSTART_CHECK = booleanPreferencesKey("update_autostart_check")
        val UPDATE_LAST_CHECK_MS  = longPreferencesKey("update_last_check_ms")
        val UPDATE_SKIPPED_CODE   = intPreferencesKey("update_skipped_code")
        val UPDATE_ETAG           = stringPreferencesKey("update_etag")
        // Волна 45 #UPDATER-ROLLBACK: кэш сырого JSON манифеста (переживает процесс).
        val UPDATE_LAST_MANIFEST_JSON = stringPreferencesKey("update_last_manifest_json")
        // #CALLS: queuev4 credential для звонков.
        val CALLS_QUEUE_KEY         = stringPreferencesKey("calls_queue_key")
        val CALLS_QUEUE_TS          = longPreferencesKey("calls_queue_ts")
        val CALLS_SESSION_KEY       = stringPreferencesKey("calls_session_key")
        val CALLS_SESSION_UID       = longPreferencesKey("calls_session_uid")
        // P0.43-CALLS-FIX: session_secret_key из auth.anonymLogin — нужен для
        // calls.subscribeToQueue(anonym_auth_user_id, secret, device_id).
        val CALLS_SESSION_SECRET    = stringPreferencesKey("calls_session_secret")
        val CALLS_CALL_TOKEN        = stringPreferencesKey("calls_call_token")
        /** #CALLS-VIDEO-RX (Этап 1): приём видео собеседника (kill-switch краша декодера). */
        val CALLS_VIDEO_RX          = booleanPreferencesKey("calls_video_rx")
        val MUSIC2_ENABLED          = booleanPreferencesKey("music2_enabled")
        // #MESSAGES2-TOGGLE (2026-12-01): показ дубля «Сообщения 2» в боковой панели (default false).
        val MESSAGES2_ENABLED       = booleanPreferencesKey("messages2_enabled")
        // #SETTINGS-DEVTAB (2026-10-14): глобальный kill-switch звонков. По умолчанию
        // ВЫКЛЮЧЕН (false). Когда выключен — весь функционал звонков скрыт (кнопки
        // аудио/видео в чатах, раздел «Звонки» в настройках/меню, incoming-оверлей).
        val CALLS_ENABLED           = booleanPreferencesKey("calls_enabled")
        // #AUTH2 (2026-10-17): экспериментальный флоу входа «Авторизация 2» (прямой HTTP OAuth).
        val AUTH_V2_ENABLED          = booleanPreferencesKey("auth_v2_enabled")
        // #AUTH-SWAP: видимость кнопки «Войти через VK» (default false — скрыта; тумблер «Авторизация»).
        val AUTH_V1_ENABLED          = booleanPreferencesKey("auth_v1_enabled")
        // AUTH2-HINT-DISMISS: «больше не показывать» для инструкции V2
        val AUTH_V2_HINT_DISABLED    = booleanPreferencesKey("auth_v2_hint_disabled")
        val CALLS_VIDEO_TX          = booleanPreferencesKey("calls_video_tx")
        val CALLS_VIDEO_SW_DECODE   = booleanPreferencesKey("calls_video_sw_decode")
        /** #CALLS-AEC-TOGGLE: hardware AEC/NS аудиодвижка звонков. */
        val CALLS_ECHO_CANCEL       = booleanPreferencesKey("calls_echo_cancel")
        // #CALLS-DNS-PIN: ручной IPv4 для пина okcdn-доменов звонков
        // (пустая строка = авто — встроенный 155.212.204.12).
        val CALLS_DNS_PIN_IP        = stringPreferencesKey("calls_dns_pin_ip")
        // P0.42-CALLS: флаг "не показывать больше" для предупреждения об ошибке 101 (application_key).
        val CALLS_API_KEY_WARNING_SHOWN = booleanPreferencesKey("calls_api_key_warning_shown")
        // Волна 45-д #SETTINGS-CRYPTO: тумблер шифрования файла экспорта
        // (сам код шифрования НЕ хранится в контейнере — только тумблер).
        val SETTINGS_EXPORT_ENCRYPT = booleanPreferencesKey("settings_export_encrypt")
        // #COMMUNITY-POSTS: push-уведомления о новых постах сообществ.
        val COMMUNITY_POST_PUSH_ENABLED = booleanPreferencesKey("community_post_push_enabled")
        val COMMUNITY_POSTS_SEEN_KEYS   = stringPreferencesKey("community_posts_seen_keys")
        // #COMMUNITY-POSTS: цвет уведомлений постов сообществ (ARGB int, default серый).
        val COMMUNITY_POST_COLOR        = intPreferencesKey("community_post_color")
        // #DOZE-RELIABILITY: время последнего показа предложения battery-exemption
        // (мс epoch). Нужен, чтобы не спамить пользователя запросом.
        val BATTERY_EXEMPTION_ASKED_AT  = longPreferencesKey("battery_exemption_asked_at")
    }

    // Fix #189: defaults для Auth Domains Config.
    // Вынесены в companion чтобы быть доступными из AuthDomainsConfig без ссылки на Snapshot.
    companion object {
        // Fix #UISCALE: базовый масштаб интерфейса по умолчанию — 0.85 (−15%).
        // Кнопки/панели/текст уменьшаются при стандартной настройке. Рост
        // предложения задаётся пользователем: 0.75 / 0.85 / 1.0 / 1.15 / 1.3.
        const val UI_SCALE_DEFAULT = 0.85f
        const val UI_FIX_BOTTOM_BAR_DEFAULT = true
        // #DRAWER-RIGHT-SIDE (2026-12-13): default false — боковое меню слева (как раньше).
        const val UI_DRAWER_ON_RIGHT_DEFAULT = false
        // HOME-SCREEN: default — настройка выключена (дом = Лента), выбранный раздел пуст.
        const val UI_HOME_ENABLED_DEFAULT = false
        const val UI_HOME_ROUTE_DEFAULT = ""
        // NEWS-COLLAPSE: сворачивание текста поста в ленте до 10 строк (default: off).
        const val NEWS_COLLAPSE_POST_TEXT_DEFAULT = false
        // NEWS-TIMER: интервал фонового опроса newsfeed.get (сек). 180 = 3 мин.
        const val NEWS_POLL_INTERVAL_SEC_DEFAULT = 180
        // NEWS-AUTO-OFF: тумблер «Не обновлять новости автоматически» (default: автообновление вкл).
        const val NEWS_AUTO_REFRESH_OFF_DEFAULT = false
        // #PIP-SIZE-DIRECT (2026-12-02): размер PiP-окна в % от экрана. 100 = системный дефолт.
        const val PIP_SIZE_PERCENT_DEFAULT = 100
        // #CHAT-APPEARANCE (2026-10-16): дефолты независимого шрифта/фона диалога.
        const val CHAT_FONT_OVERRIDE_DEFAULT = false
        const val CHAT_FONT_SIZE_INDEX_DEFAULT = 0
        // ARGB-цвета (0 = не выбран → системный/тема). Дефолт 0 = «не переопределять».
        const val CHAT_TEXT_COLOR_ARGB_DEFAULT = 0
        const val CHAT_BG_OVERRIDE_DEFAULT = false
        const val CHAT_BG_COLOR_ARGB_DEFAULT = 0
        // #MSG-BUBBLE-COLOR (2026-11): дефолты цвета пузыря. 0 = «не переопределять».
        const val MSG_BUBBLE_COLOR_OVERRIDE_DEFAULT = false
        const val MSG_BUBBLE_COLOR_ARGB_DEFAULT = 0
        // Размеры шрифта текста диалога (в sp), индекс = CHAT_FONT_SIZE_INDEX.
        val CHAT_FONT_SIZES_SP: List<Int> = listOf(12, 13, 14, 15, 16, 17, 18, 20, 22, 24)
        const val AUTH_OAUTH_HOST_DEFAULT      = "oauth.vk.ru"
        const val AUTH_ID_HOST_DEFAULT         = "id.vk.ru"
        const val AUTH_LOGIN_HOST_DEFAULT      = "login.vk.ru"
        const val AUTH_MOBILE_WEB_HOST_DEFAULT = "m.vk.ru"
        const val AUTH_API_HOST_DEFAULT        = "api.vk.ru"
        const val AUTH_WEB_CLIENT_ID_DEFAULT   = "6287487"  // vk.com desktop web
        // #SETTINGS-DOMAINS (2026-10-14): дефолты доп. доменов. Проект реально ходит
        // на .ru для web-gateway/queuev4/eh/api/oauth и на .com для userapi/части CDN.
        // VK мигрирует вход и API на .ru (Fix #189): oauth/id/login/api — по умолчанию .ru.
        const val AUTH_WEB_API_HOST_DEFAULT    = "web.api.vk.ru"
        const val AUTH_USERAPI_HOST_DEFAULT    = "userapi.com"
        const val AUTH_MEDIA_CDN_HOST_DEFAULT  = "vkuserphoto.ru"
        const val AUTH_OK_CDN_HOST_DEFAULT     = "okcdn.ru"
        const val AUTH_MY_CDN_HOST_DEFAULT     = "mycdn.me"
        const val AUTH_QUEUEV4_HOST_DEFAULT    = "queuev4.vk.ru"
        const val AUTH_EH_HOST_DEFAULT         = "eh.vk.ru"
        const val AUTH_VK_DOMAIN_DEFAULT       = "vk.ru"
        // #AUDIO-WEB-HEADERS defaults — из HAR #53 (audio.createPlaylist 200 OK).
        // VK WAF проверяет эти 5 browser-default headers для web.api.vk.ru.
        // Accept-Encoding исключён (WebAcceptEncodingInterceptor хардкодит).
        const val AUDIO_SEC_CH_UA_DEFAULT          = "\"Not:A-Brand\";v=\"8\", \"Chromium\";v=\"156\", \"Google Chrome\";v=\"156\""
        const val AUDIO_SEC_CH_UA_MOBILE_DEFAULT   = "?0"
        const val AUDIO_SEC_CH_UA_PLATFORM_DEFAULT = "\"Windows\""
        const val AUDIO_SEC_GPC_DEFAULT            = "1"
        const val AUDIO_PRIORITY_DEFAULT           = "u=1, i"
        // #DEAD-CODE-REMOVAL (2026-10-27): AUDIO_ACCEPT_ENCODING_DEFAULT removed
        // (WebAcceptEncodingInterceptor хардкодит "gzip, deflate, br", поле не использовалось).

        // Fix #337 / #PANELEDIT (2026-10-02): дефолтный порядок пунктов панелей
        // (JSON-массивы KEY пунктов — PanelItems.key, а НЕ Screen.route, т.к.
        // требуются соседние экраны «мессенджер»/«сообщества» и спец-пункт «реакции»).
        // Боковая и нижняя панели используют ОДИН набор (PanelItems.all).
        // Боковая: только dynamic-пункты (без фикс. хвоста Outlined/Настройки/Выйти).
        // Список пользователя: Уведомления, Мессенджер, Сообщества, Фотографии,
        // Друзья, Видео, Клипы, Музыка, Закладки, Файлы, Поиск, Реакции, Сервисы, Логи.
        const val SIDEBAR_DEFAULT_ORDER =
            """["notifications","messenger","groups","photos","friends","video","profile","clips","music","bookmarks","files","search","reactions","services","logs"]"""
        // PANEL-EDIT-FEED: «Лента» добавлена в канон PanelItems.all, но по умолчанию скрыта
        // в обеих панелях (не меняем дефолтную панель) — доступна в «Редакторе панелей».
        const val SIDEBAR_DEFAULT_HIDDEN = """["feed","equalizer"]"""
        // Нижняя панель по умолчанию: те же пункты, но visible только первые 4
        // (Уведомления, Мессенджер, Сообщества, Фотографии) — остальные скрыты.
        const val BOTTOMBAR_DEFAULT_ORDER =
            """["notifications","messenger","groups","photos","friends","video","profile","clips","music","bookmarks","files","search","reactions","services","logs"]"""
        // #BOTTOM-DEFAULT-4: все, кроме первых 4, скрыты по умолчанию.
        // Пользователь может включить их через «Редактор панелей» — тогда
        // нижняя панель станет прокручиваемой (см. #BOTTOM-SCROLL в SovaNavHost).
        const val BOTTOMBAR_DEFAULT_HIDDEN =
            """["feed","equalizer","friends","video","clips","music","bookmarks","files","search","reactions","services","logs"]"""

        // Fix #390 #NOTIFY-MODES: константы режима уведомлений.
        // 0 — «Уведомления Сообщений»: всплывающие только от Сообщений (звук+вибрация
        //     только от них); уведомления сообществ ЗАГЛУШЕНЫ и НЕ отображаются.
        // 1 — «Уведомления Сообщений и Сообществ»: всплывающие от Сообщений + Сообществ
        //     (default = прежнее поведение).
        // 2 — «Уведомления Сообществ»: всплывающие только от Сообществ; остальные
        //     заглушены и не отображаются.
        // 3 — «Тихий режим»: всплывающие только от Сообщений, но без звука и вибрации.
        const val NOTIFY_MODE_MESSAGES_ONLY = 0
        const val NOTIFY_MODE_ALL = 1
        const val NOTIFY_MODE_COMMUNITIES_ONLY = 2
        const val NOTIFY_MODE_SILENT = 3
    }
}
