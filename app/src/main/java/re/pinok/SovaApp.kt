package re.pinok

import android.app.Application
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.SharedPreferences
import android.os.SystemClock
import android.webkit.CookieManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.CertificatePinner
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import re.pinok.api.VKApiClient
import re.pinok.contracts.ContainerRegistry
import re.pinok.auth.exchange.AccountFileBackup
import re.pinok.auth.exchange.ExchangeAuthApi
import re.pinok.auth.exchange.ExchangeAuthRepository
import re.pinok.auth.exchange.KeepAliveResult
import re.pinok.auth.exchange.RemixsidCapturer
import re.pinok.auth.exchange.ExchangeTokenStorage
import re.pinok.auth.exchange.ExternalBrowserAuth
import re.pinok.data.local.SovaPrefs
import re.pinok.feature.calls.CallsDependencies
import re.pinok.feature.photos.PhotosApi
import re.pinok.feature.photos.PhotosDependencies
import re.pinok.data.local.TokenStorage
import re.pinok.media.PlayerConnection
import re.pinok.media.TrackDownloadManager
import re.pinok.media.VideoDownloadManager
import re.pinok.media.StoryVideoDownloadManager
import re.pinok.media.ClipVideoDownloadManager
import re.pinok.captcha.UiCaptchaHandler
import re.pinok.mods.network.NetworkInterceptors
import re.pinok.realtime.LongPollClient
import re.pinok.realtime.Queuev4Client
import re.pinok.realtime.EventHubWebSocketClient
import re.pinok.util.AppLog
import re.pinok.util.NetworkObserver
import re.pinok.util.NetworkSwitchState
import re.pinok.util.VkUserAgent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.system.measureTimeMillis
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * SOVA 2.0 — Application entry point.
 *
 * Inspired by VK's `com.vkontakte.android.VKApplication` (single global state holder),
 * but with SOVA mod features layered at the Compose level instead of JNI hooks.
 *
 * Responsibilities:
 *  - initialize [EncryptedSharedPreferences] for token storage
 *  - bootstrap [SovaPrefs] (DataStore) for settings
 *  - create [OkHttpClient] + [VKApiClient] singletons
 *  - configure Coil with the same OkHttp client (single connection pool)
 *  - install as [SingletonImageLoader.Factory] for Coil 3
 */
// Task 20: SovaApp — провайдер CallsDependencies (DI-контракт экранов звонков
// :feature:calls); CompositionLocal ставится в MainActivity.setContent.
class SovaApp : Application(), SingletonImageLoader.Factory, CallsDependencies, PhotosDependencies {

    override lateinit var prefs: SovaPrefs
        private set

    /**
     * Fix #336: cached snapshot of [prefs] for synchronous O(1) reads from UI
     * (e.g. VideoPlayerScreen needs videoPreferredQuality BEFORE ExoPlayer is
     * created — async produceState caused the player to start at the wrong
     * quality). Updated by [prefs.data].collect below; seeded synchronously from
     * initialSnap in onCreate. Null only during the brief cold-start window
     * before runBlocking { prefs.data.first() } completes (practically never).
     */
    @Volatile
    var prefsSnapshot: SovaPrefs.Snapshot? = null
        private set

    lateinit var tokenStorage: TokenStorage
        private set

    /** Canonical auth storage — access_token + exchange_token + device_id + LP creds. */
    lateinit var exchangeStorage: ExchangeTokenStorage
        private set

    /** Exchange-token auth flow orchestrator (phone+password+2FA, refresh, LongPoll). */
    override lateinit var exchangeAuthRepository: ExchangeAuthRepository
        private set

    /**
     * #SESSION-COOKIES-BG-REFRESH: helper для проверки инициализации lateinit
     * [exchangeAuthRepository]. Используется CookieRefreshWorker (WorkManager
     * может стартовать до завершения onCreate).
     */
    fun isExchangeAuthRepositoryInitialized(): Boolean =
        ::exchangeAuthRepository.isInitialized

    override lateinit var httpClient: OkHttpClient
        private set

    /**
     * Отдельный OkHttp-клиент ТОЛЬКО для загрузки картинок (Coil).
     *
     * #IMAGE-FAST-LOAD (2026-11-15): раньше Coil использовал тот же [httpClient],
     * что и все API-вызовы/LongPoll/auth. Это значило:
     *  - картинки делили connection pool с тяжёлыми запросами и ждали слот;
     *  - NetworkRetryInterceptor (backoff 500/1000мс) ретраил сбои CDN VK,
     *    добавляя секунды к каждой упавшей картинке;
     *  - спец-заголовки (X-VK-Android-Client, Client-Agent…) шли и на CDN фото,
     *    хотя там не нужны.
     * Отдельный клиент: свой пул, НЕТ ретраев, короткие таймауты. CDN-картинка
     * либо загружается сразу, либо быстро падает и переподгружается Coil'ом
     * при следующем recompose — без многсекундных зависаний на Wi-Fi.
     */
    lateinit var imageHttpClient: OkHttpClient
        private set

    /** #MEDIA-NET (2026-12-21): ИЗОЛИРОВАННЫЙ клиент для медиа-датасорсов
     *  (OkHttpDataSource видео/аудио/клипов/stories/voice). Свой Dispatcher —
     *  на него НИКТО не вызывает cancelAll: раньше все медиа ходили через
     *  общий httpClient, и SovaApp на реальной потере сети делал
     *  httpClient.dispatcher.cancelAll() — рвал HLS/MP4-трансферы плеера.
     *  VkCookieJar обязателен: VK CDN требует remixsid/remixstid для
     *  приватных видео (P0.10 #VIDEO-CDN-COOKIES). Таймауты шире дефолта —
     *  длинные HLS-сегменты на медленном мобайле. Инициализируется вместе
     *  с httpClient в onCreate — до любого плеера. */
    lateinit var mediaHttpClient: OkHttpClient
        private set

    /** #MEDIA-NET-FIX (2026-12-21): гвард инициализации mediaHttpClient для call-site'ов
     *  вне SovaApp — ::mediaHttpClient.isInitialized на свойстве другого класса запрещён
     *  компилятором (backing field lateinit недоступен извне класса-владельца). */
    fun isMediaHttpClientInitialized(): Boolean = ::mediaHttpClient.isInitialized

    override lateinit var apiClient: VKApiClient

    /**
     * #ARCH-CONTAINERS Этап 3.7-1 (2026-09-03): PhotosDependencies.photosApi.
     * Рантайм-объект ТОТ ЖЕ VKApiClient (инвариант И4 канона §3.5 — фасад
     * «очки», не обёртка): поле сужено до конкретного класса, поэтому
     * делегирование без каста.
     */
    override val photosApi: PhotosApi
        get() = apiClient
    /** #CALLS: сигналинг звонков через queuev4.vk.ru. */
    override lateinit var queuev4Client: Queuev4Client
        private set
    /**
     * #CALLS: вторая queuev4-подписка на events_queue<uid> — сюда приходят полные
     * conversation params входящего звонка (payload LP 115). В messages LongPoll
     * payload = "-1" (без данных). Из localStorage: queue_connection_events_queue<uid>.
     */
    lateinit var eventsQueuev4Client: Queuev4Client
        private set

    /**
     * #CALLS-INCOMING (2026-10-13): третья queuev4-подписка на dedicated calls-очередь
     * (calls_<uid>_<clientId>_1) — РЕАЛЬНЫЙ канал входящих звонков в простое (LP 115/70).
     * Поднимается отдельно от multiaccount/accountcounters и от events_queue.
     * Имя очереди — из VKEndpoints.callsQueueId (см. localStorage queue_credential_calls_cache).
     */
    lateinit var callsQueuev4Client: Queuev4Client
        private set

    /**
     * #CALLS: pending входящий звонок — payload LP 115 + caller.
     * Устанавливается в startCallNotifier при входящем звонке; MainActivity
     * читает и открывает CallScreen(incoming=true, payload). После навигации
     * сбрасывается (consumeIncomingCall).
     * #COMPOSE-OBSERVABLE: mutableStateOf/mutableLongStateOf чтоб LaunchedEffect
     * в SovaNavHost срабатывал сразу, а не при случайной рекомпозиции.
     */
    var pendingIncomingCallPayload: String? by mutableStateOf(null)
        private set
    var pendingIncomingCallPeerId: Long by mutableLongStateOf(0L)
        private set
    var pendingIncomingCallTitle: String by mutableStateOf("")
        private set
    var pendingIncomingCallPhoto: String? by mutableStateOf(null)
        private set

    // ═══ #CALLS-INCOMING-UI (Этап Е): UI-состояния входящего звонка ═══
    // pendingIncomingCallPayload сам по себе больше НЕ означает «сразу навигировать
    // на CallScreen»: оверлей входящего (IncomingCallScreen / свёрнутый баннер,
    // SovaNavHost) рендерится, пока payload не пуст, а навигация происходит
    // только по «Принять» (incomingCallAccepted). Паттерн тот же, что у соседних
    // pending-полей: mutableStateOf → LaunchedEffect срабатывает гарантированно.
    /** false = полноэкранный IncomingCallScreen (реверс §8.1), true = свёрнутый
     *  баннер (реверс §8.2, calls_collapse). Сбрасывается в consumeIncomingCall. */
    var incomingCallCollapsed: Boolean by mutableStateOf(false)
        private set
    /** One-shot «Принять»: ставится экраном входящего, потребляется навигацией
     *  на CallScreen в SovaNavHost (вместе с consumeIncomingCall). */
    var incomingCallAccepted: Boolean by mutableStateOf(false)
        private set

    /** «Свернуть» с полноэкранного входящего в баннер (реверс §8.1 collapse). */
    fun collapseIncomingCall() {
        incomingCallCollapsed = true
    }

    /** Тап по баннеру / разворот в полный экран (реверс §8.2 restore). */
    fun expandIncomingCall() {
        incomingCallCollapsed = false
    }

    /** «Принять» на экране входящего/баннера: навигация на CallScreen —
     *  существующий путь SovaNavHost (incoming=true, payload — как сейчас). */
    fun acceptIncomingCall() {
        // #CALLS-DOUBLE-UI-FIX (2026-09-22)
        incomingCallCollapsed = false
        incomingCallAccepted = true
    }

    fun consumeIncomingCall() {
        pendingIncomingCallPayload = null
        pendingIncomingCallPeerId = 0L
        pendingIncomingCallTitle = ""
        pendingIncomingCallPhoto = null
        incomingCallCollapsed = false
        incomingCallAccepted = false
        // #CALLS-COMMON-SIGNALING: разрешаем подъём WS для СЛЕДУЮЩЕГО входящего
        // (клиент уже поднят/занят на текущий; start() не перезапустит пока running).
        incomingSignalingStarted = false
    }

    // ═══ #ARCH-CONTAINERS (Этап 1.3, потреблено на Этапе 1.4): pending ИСХОДЯЩЕГО звонка ═══
    // Хук для CallsStarterImpl (контейнер :feature:calls): хост не может нави-
    // гировать из SovaApp напрямую (NavController живёт в SovaNavHost), поэтому
    // ставим pending-событие — SovaNavHost подхватывает и открывает экран звонка
    // (тот же паттерн, что pendingIncomingCallPayload выше). С Этапа 1.4 кнопки
    // звонка (лента/друзья/чат/история) идут через find<CallStarter>() → этот
    // механизм; title/photo хост доносит через OutgoingCallMeta в SovaNavHost.
    // #COMPOSE-OBSERVABLE: mutableLongStateOf для корректного LaunchedEffect.
    var pendingOutgoingCallPeerId: Long by mutableLongStateOf(0L)
        private set
    var pendingOutgoingCallVideo: Boolean by mutableStateOf(false)
        private set

    /** Запросить исходящий звонок через контейнер (CallStarter.startCall).
     * #NULL-EXPLICIT/Тип-контракт: CallStarter.startCall возвращает Boolean
     * (true — принят в работу; false — краш хука, ловится в CallsStarterImpl).
     * Pending-механизм отказать не может — валидность peerId и наличие
     * навигатора решаются в SovaNavHost при заборе события
     * (consumeOutgoingCall), поэтому всегда true. */
    fun requestOutgoingCall(peerId: Long, video: Boolean): Boolean {
        // #SETTINGS-CALLS-TOGGLE (2026-10-14): глобальный kill-switch звонков.
        // Когда звонки выключены (callsEnabled == false) — исходящий вызов
        // игнорируется: pending-событие не ставится, экран звонка не откроется.
        // (Кнопки в UI скрыты через callClick == null, но защищаем и прямые
        // точки входа: redial из истории, деп-линки.)
        if (prefsSnapshot?.callsEnabled != true) {
            AppLog.i("SovaApp", "CALLS-TOGGLE: звонки выключены — исходящий вызов peerId=$peerId игнорирован")
            return false
        }
        pendingOutgoingCallVideo = video
        pendingOutgoingCallPeerId = peerId
        return true
    }

    // Task 20: реализация CallsDependencies (фасад экранов звонков :feature:calls).
    // callsSessionKey/Uid — снапшот из кэша prefsSnapshot (сами члены экранами
    // не читаются — census Task 20; честный синхронный кэш SovaApp).
    override val callsSessionKey: String
        get() = prefsSnapshot?.callsSessionKey ?: ""
    override val callsSessionUid: Long
        get() = prefsSnapshot?.callsSessionUid ?: 0L
    // #NULL-ЯВНО: prefsSnapshot обновляется из setContent SideEffect (Fix #154),
    // к моменту звонка заполнен; до этого — честные нули (0/""), не крэш.
    override fun getOkUid(): Long = apiClient.lastAnonymUid()
    override fun getVkUid(): Long = exchangeAuthRepository.userId()
    override fun getAnonymUid(): Long = apiClient.lastAnonymUid()

    /**
     * #CALLS-COMMON-SIGNALING (2026-10-14): общий сигналинг-клиент звонка.
     * Один на всю сессию: SovaApp поднимает его на ring (входящий) и выставляет
     * в CallsDependencies, а CallScreen/IncomingCallScreen переиспользуют его
     * (не создают свой). Ленивый: первый доступ — из UI (композиция после
     * onCreate), httpClient к тому моменту инициализирован.
     */
    override val signaling: re.pinok.realtime.CallSignalingClient by lazy {
        re.pinok.realtime.CallSignalingClient(httpClient = httpClient)
    }
    /** #CALLS-COMMON-SIGNALING: признак, что сигналинг входящего уже поднят на ring
     *  (чтобы коллекторы-дубли не стартовали его повторно и не плодили WS). */
    @Volatile
    var incomingSignalingStarted = false
        private set

    /**
     * P3.4 (DIAG-A2 §7): Mutex для сериализации обработки incoming call events
     * из 4 коллекторов (LongPollClient case 115 + queuev4Client +
     * eventsQueuev4Client + callsQueuev4Client). Гарантирует атомарность
     * read-modify-write на [pendingIncomingCallPayload] и устраняет
     * race-condition: 2 коллектора могли одновременно эмитить РАЗНЫЕ
     * payload'ы одного звонка (LP "-1" marker + calls_queue real
     * convParams) и оба обрабатывались → двойная навигация на CallScreen
     * или race в [refreshIncomingCaller].
     *
     * Mutex НЕ реентерабельный (kotlinx.coroutines.sync). [handleQueuev4Incoming]
     * вызывается из коллекторов, но запускает свой `keepAliveScope.launch { ... }`
     * (отдельную корутину) — поэтому внутри handleQueuev4Incoming mutex
     * захватывается НЕ повторно в той же корутине (deadlock'а нет).
     */
    private val incomingCallMutex = Mutex()

    /**
     * P3.4 (DIAG-A2 §7): timestamp последней УСПЕШНОЙ обработки incoming call —
     * для window-based dedup. Если новый event приходит в течение
     * [INCOMING_CALL_DEDUP_WINDOW_MS] после предыдущей обработки И текущий
     * pendingIncomingCallPayload уже real (не "-1") — skip нового event
     * (покрывает случай когда 2 канала присылают РАЗНЫЕ payload'ы ОДНОГО
     * звонка). Обновляется только при реальной обработке (см.
     * [markIncomingCallProcessed]), НЕ при skip.
     */
    @Volatile
    private var lastIncomingCallProcessedAt: Long = 0L

    /**
     * P3.4: окно дедупликации incoming call events. 5с — эмпирическая оценка:
     * 4 коллектора обычно эмитят с разницей < 1с (network propagation),
     * но `messagesGetCurrentCalls` в [handleQueuev4Incoming] может задержать
     * second event на 1-3с (HTTP RTT). 5с покрывает оба сценария без
     * блокировки легитимных повторных звонков (обычно > 30с между звонками).
     */
    private val INCOMING_CALL_DEDUP_WINDOW_MS = 5_000L

    /**
     * #CALLS-SNAP (2026-09-05): репозиторий раздела «Звонки» (Этап А2 плана
     * «звонки.перенос.план.md») — capability :feature:calls по канону §3.2:
     * интерфейс CallsSectionRepository в контейнере, эта реализация — в хосте,
     * публикация CompositionLocal (LocalCallsSectionRepository) — в
     * MainActivity.setContent рядом с LocalCallsDeps. Лениво: к первому доступу
     * из UI (композиция после onCreate) apiClient/exchangeAuthRepository
     * уже инициализированы. scope = appScope (keepAliveScope) — фечи переживают
     * смену экрана; весь сетевой I/O внутри реализации — Dispatchers.Default.
     */
    val callsSectionRepository: re.pinok.calls.CallsSectionRepositoryImpl by lazy {
        re.pinok.calls.CallsSectionRepositoryImpl(deps = this, scope = appScope)
    }

    /** Забрать pending-событие исходящего звонка (после навигации). */
    fun consumeOutgoingCall() {
        pendingOutgoingCallPeerId = 0L
        pendingOutgoingCallVideo = false
    }

    /**
     * P3.3: FoldersRepository — клиентское хранилище папок диалогов.
     * JSON в SovaPrefs.msgFoldersData (source of truth для UI).
     */
    lateinit var foldersRepository: re.pinok.data.local.FoldersRepository
        private set

    /**
     * Fix #276: PinnedConversationsRepository — локальное хранилище
     * закреплённых диалогов (JSON массив peer_id в SovaPrefs.pinnedConvsData).
     * Source of truth для UI списка диалогов (т.к. VK API
     * messages.markAsImportantConversation недоступен нашему web-token).
     */
    lateinit var pinnedConvsRepository: re.pinok.data.local.PinnedConversationsRepository
        private set

    /**
     * Fix #356 #MSG-ARCHIVE: локальное хранилище архивных диалогов (JSON массив
     * peer_id в SovaPrefs.archivedConvsData). Source of truth для UI списка
     * диалогов (messages.archiveConversation/unarchiveConversation для web-token
     * вероятен err=8/15 — паттерн pinnedConvsRepository, Fix #274/#276).
     */
    lateinit var archivedConvsRepository: re.pinok.data.local.ArchivedConversationsRepository
        private set

    /**
     * Волна 40 #BOOKMARKS-TRACKS: локальные закладки треков (JSON-массив Track
     * в SovaPrefs.trackBookmarksData). У fave.* нет аудио-раздела (#FAVE-AUDIO),
     * поэтому «Закладки → Треки» — клиентское хранилище (source of truth для UI).
     */
    lateinit var trackBookmarksRepository: re.pinok.data.local.TrackBookmarksRepository
        private set

    /**
     * Sprint 1, P0-1: Real-time LongPoll-цикл для сообщений.
     *
     * Запускается из [re.pinok.ui.MainActivity] при `tokenStorage.hasValidToken()`,
     * останавливается при logout. UI подписывается на [LongPollClient.events].
     */
    override lateinit var longPollClient: LongPollClient
        private set

    /**
     * #EVENTHUB: WebSocket-канал мгновенной доставки событий мессенджера
     * (wss://eh.vk.ru) — дополнение LongPoll (см. [EventHubWebSocketClient]).
     * Запускается из [re.pinok.ui.MainActivity] вместе с LongPoll,
     * останавливается при logout. UI может подписаться на [EventHubWebSocketClient.events].
     */
    lateinit var eventHubClient: EventHubWebSocketClient
        private set

    /**
     * §42 #PUSH-NOTIFICATIONS: периодический опрос notifications.getRedesign
     * + показ system notifications для лайков/комментариев/репостов/ответов/
     * подписок/упоминаний/подарков/записей на стене.
     *
     * Запускается из onCreate. Подписан на LongPoll code 114
     * (NotificationsCountChanged) → triggerImmediatePoll().
     *
     * Не делает запросов если pushEnabled=false или нет валидного токена
     * (poller сам проверяет в pollOnce).
     */
    @Volatile
    var notificationsPoller: re.pinok.realtime.NotificationsPoller? = null
        private set

    /**
     * §49.5.1 #SAFETY-NET-ALERTS (2026-08-04): poller для подозрительных
     * входов (accountPersonal.getSecurityAlerts). Запускается из onCreate
     * если pushSafetyNetAlerts=true && token валиден.
     */
    @Volatile
    var securityAlertsPoller: re.pinok.realtime.SecurityAlertsPoller? = null
        private set

    /**
     * #COMMUNITY-POSTS (2026-10-10): poller для push-уведомлений о новых постах
     * из подписанных сообществ. Опрашивает newsfeed.get(filters="post"),
     * постит отдельное уведомление на каждый новый пост сообщества в канале
     * `community_posts`. Запускается из onCreate. Сам проверяет pushEnabled,
     * communityPostPushEnabled, notifyMode и hasValidToken перед каждым poll.
     */
    @Volatile
    var communityPostsPoller: re.pinok.realtime.CommunityPostsPoller? = null
        private set

    /**
     * Sprint 1, P0-3 (#76): обработчик VK Captcha (error 14).
     *
     * UI подписывается на [UiCaptchaHandler.challenge] (StateFlow) и показывает
     * диалог когда challenge != null. VKApiClient.callInternal при error 14
     * вызывает [UiCaptchaHandler.solve] — запрос блокируется пока пользователь
     * не введёт код или отменит.
     */
    lateinit var captchaHandler: UiCaptchaHandler
        private set

    /** Реактивный мониторинг сети — NetworkCallback + StateFlow. */
    lateinit var networkObserver: NetworkObserver
        private set

    /**
     * Fix #50-A: Реактивное уведомление об инвалидации токена.
     *
     * Когда [re.pinok.api.VKApiClient.callInternal] вызывает `tokenStorage.clear()`
     * (refresh failed или повторный error 5), счётчик инкрементируется через
     * [notifyTokenInvalidated]. MainActivity собирает этот Flow и перезапускает
     * AuthActivity — иначе приложение остаётся в MainActivity с пустым токеном,
     * все API вызовы возвращают null → пустая лента → БЕЛЫЙ ЭКРАН.
     *
     * StateFlow выбран вместо MutableIntState, т.к. обновление приходит из
     * фонового потока VKApiClient'а, а Compose подписывается через collectAsState.
     */
    val tokenInvalidationTicks: MutableStateFlow<Int> = MutableStateFlow(0)

    /**
     * Fix #377 #DOZE-RESUME-RELOAD: счётчик возвратов приложения в foreground.
     *
     * Инкрементируется НЕМЕДЛЕННО (без debounce) в ProcessLifecycleOwner
     * ON_RESUME-хуке — см. [setupCookieBackgroundRefresh]. Экраны собирают этот
     * Flow и перезагружают «застрявшее» ошибочное состояние после глубокого сна:
     * LaunchedEffect(Unit) у экрана НЕ перезапускается на resume (композиция
     * пережила сон), а cache-guard'ы пропускают первичную загрузку — без тика
     * экран навсегда показывает ошибку, даже когда сеть уже восстановилась.
     *
     * StateFlow (не SharedFlow) — новые подписчики сразу получают текущее
     * значение; первый тик после композиции экрана отфильтровывается
     * проверкой tick > 0 у потребителя (перезагрузка нужна только на СМЕНЕ
     * состояния foreground, а не на первом кадре).
     *
     * Сейчас потребители: FeedScreen (Fix #377 — лента). Другие экраны сознательно
     * не расширяются (scope — лента; музыка уже имеет свой авто-reload Fix #367).
     */
    val foregroundTicks: MutableStateFlow<Int> = MutableStateFlow(0)

    /**
     * P1.7-fix #DRAWER-NOTIF-BADGE: счётчик непрочитанных уведомлений VK
     * (лайки/комментарии/репосты/упоминания/…) для бейджа на drawer-пункте
     * «Уведомления» (SovaNavHost: visibleSidebarItems → BadgedBox).
     *
     * Источник: `notifications.getUnreadCounters` (VKApiClient.kt:19066) —
     * серверный Map<category,count>. Здесь хранится СУММА по всем категориям
     * (упрощённая модель: на drawer нужен один общий бейдж, не детализация
     * по категориям — см. DIAG-C2 §9 + TODO #NOTIF-NFDCAT @1140 в
     * NotificationsScreen.kt про нереализованный маппинг категорий).
     *
     * Обновляется из [refreshNotificationsUnreadCount] (см. ниже):
     *   - периодически (см. [startNotificationsBadgeRefresh]) — каждые
     *     [NOTIF_BADGE_REFRESH_INTERVAL_MS] (~2 мин, как NotificationsPoller);
     *   - мгновенно по LongPoll code 114 (см. startNotificationsPoller ниже);
     *   - из NotificationsScreen после markAsRead (через foregroundTicks).
     *
     * MutableStateFlow (не asStateFlow private set) — паттерн как у
     * [tokenInvalidationTicks] / [foregroundTicks]: Compose-подписчик через
     * collectAsState, обновление из фоновых корутин. Без throttle — refresh
     * сам редкий (≤ раз в 2 мин), сетевых всплесков нет.
     */
    val notificationsUnreadCount: MutableStateFlow<Int> = MutableStateFlow(0)

    /** Интервал периодического refresh бейджа (мс). См. [startNotificationsBadgeRefresh]. */
    private val NOTIF_BADGE_REFRESH_INTERVAL_MS = 120_000L

    /**
     * Fix #176-auth-loop: throttle для notifyTokenInvalidated.
     *
     * Сценарий из лога 2026-08-04 12:36:43–12:37:10: после первого error 5
     * VKApiClient.clearAccessToken() → notifyTokenInvalidated (tick 1) →
     * AuthActivity SILENT запущена. Дальше LongPollKeepAlive / keepAlive /
     * другие API-вызовы тоже получают error 5 (токен же очищен) → каждый
     * инкрементит tick (2, 3, 4, 5, 6…) каждые ~4 сек. MainActivity фильтрует
     * дубликаты (authActivityShowing guard), но:
     *   - лог засерается tick-штормом
     *   - LongPoll pause 4000ms каждый tick
     *   - silent refresh в фоне крутится без backoff
     *
     * Фикс: не инкрементировать tick если предыдущий был < [NOTIFY_THROTTLE_MS]
     * назад. Первый tick проходит мгновенно (реакция на реальную инвалидацию),
     * последующие подавляются на 15 сек — за это время silent refresh Path 1.5/
     * 2.5/3 либо успеет, либо AuthActivity SILENT завершится и следующий tick
     * запустит FULL режим. Throttle покрывает и ситуацию «токен реально мёртв,
     * refresh не помогает» — вместо 15 ticks/мин получаем 4 ticks/мин, что
     * достаточно для реакции и не засоряет лог.
     */
    @Volatile
    private var lastNotifyTokenInvalidatedMs: Long = 0L

    /** Минимальный интервал между notifyTokenInvalidated tick'ами (мс). См. [notifyTokenInvalidated]. */
    private val NOTIFY_THROTTLE_MS = 15_000L

    /** Увеличивает счётчик инвалидаций токена — триггерит recompose в MainActivity. */
    fun notifyTokenInvalidated() {
        val now = System.currentTimeMillis()
        val sinceLast = now - lastNotifyTokenInvalidatedMs
        if (lastNotifyTokenInvalidatedMs > 0L && sinceLast < NOTIFY_THROTTLE_MS) {
            // Fix #176-auth-loop: throttle — подавляем tick-шторм. Логируем на D
            // чтобы не засорять W-уровень, но оставить след для диагностики.
            AppLog.d("SovaApp", "notifyTokenInvalidated throttled — last tick ${sinceLast}ms ago " +
                "(need ${NOTIFY_THROTTLE_MS - sinceLast}ms more) — tick NOT incremented (Fix #176-auth-loop)")
            return
        }
        lastNotifyTokenInvalidatedMs = now
        val prev = tokenInvalidationTicks.value
        tokenInvalidationTicks.value = prev + 1
        AppLog.w("SovaApp", "notifyTokenInvalidated: tick ${prev + 1} — MainActivity should relaunch AuthActivity")
    }

    // ─── #NET-SWITCH-POPUP (2026-08-03) ───────────────────────────────────
    /**
     * Реактивное состояние переключения сети для popup-overlay.
     *
     * Производители: [NetworkObserver] (физическая смена route / offline) и
     * [re.pinok.api.VKApiClient] (err=5/1117 → silent refresh → success/fail).
     * Потребитель: [re.pinok.ui.components.NetworkSwitchPopup] — собирает через
     * collectAsState, показывает AlertDialog когда state != Idle.
     *
     * Видимость popup дополнительно gated на [SovaPrefs.Snapshot.netSwitchPopupEnabled]
     * (тумблер в Настройки → Интерфейс → «Сеть»). Когда выключен — popup скрыт,
     * но логика переключения/refresh продолжает работать в фоне.
     */
    val networkSwitchState: MutableStateFlow<NetworkSwitchState> = MutableStateFlow(NetworkSwitchState.Idle)

    /**
     * Обновить состояние переключения сети (thread-safe, MutableStateFlow).
     * Логирует переход на INFO (видно в logcat всегда — важные события).
     * Дедуп: если новое состояние равно текущему — no-op (без лога).
     */
    fun setNetworkSwitchState(state: NetworkSwitchState) {
        val prev = networkSwitchState.value
        if (prev == state) return
        networkSwitchState.value = state
        AppLog.i("SovaApp", "networkSwitchState: $prev → $state")
    }

    /**
     * #NET-SWITCH-POPUP: запустить silent refresh токена вручную (кнопка «Повторить»
     * в NetworkSwitchPopup). Вызывает exchangeAuthRepository.ensureFreshToken(force=true)
     * в appScope. Результат обновляет networkSwitchState (Idle при успехе, Failed при неудаче).
     */
    fun retryNetworkSwitchRefresh() {
        // exchangeAuthRepository — lateinit, поэтому проверяем isInitialized.
        // Простой `repo == null` давал warning "Condition is always 'false'",
        // потому что компилятор знает что lateinit-ссылка либо инициализирована,
        // либо кидает UninitializedPropertyAccessException — null там быть не может.
        if (!::exchangeAuthRepository.isInitialized) {
            AppLog.w("SovaApp", "retryNetworkSwitchRefresh: exchangeAuthRepository not initialized")
            setNetworkSwitchState(NetworkSwitchState.Failed("auth repo not ready", canRetry = false))
            return
        }
        val repo = exchangeAuthRepository
        setNetworkSwitchState(NetworkSwitchState.Refreshing(attempt = 1))
        appScope.launch {
            try {
                val token = repo.ensureFreshToken(force = true)
                if (token != null) {
                    AppLog.i("SovaApp", "retryNetworkSwitchRefresh: OK — token refreshed")
                    setNetworkSwitchState(NetworkSwitchState.Idle)
                } else {
                    val canRetry = try { repo.hasSilentReloginMeans() } catch (_: Exception) { false }
                    AppLog.w("SovaApp", "retryNetworkSwitchRefresh: no token (canRetry=$canRetry)")
                    setNetworkSwitchState(NetworkSwitchState.Failed("silent refresh вернул null", canRetry = canRetry))
                }
            } catch (e: Exception) {
                AppLog.e("SovaApp", "retryNetworkSwitchRefresh failed", e)
                setNetworkSwitchState(NetworkSwitchState.Failed(e.message ?: "exception", canRetry = true))
            }
        }
    }

    /**
     * #DOZE-COOKIE-FLUSH (бывший #SESSION-COOKIES-BG-REFRESH, упрощён
     * #SESSION-WEB-MECHANISM 2026-09-24): ON_RESUME хук для foreground-тика
     * ([foregroundTicks]) и периодического CookieManager.flush() на диск.
     *
     * Удалено: sync копий cookies CookieManager → storage (копий больше нет —
     * источник истины CookieManager) и CookieRefreshWorker (WorkManager 6ч).
     */
    private fun setupCookieBackgroundRefresh() {
        try {
            // Hook #2: ProcessLifecycleOwner — ON_RESUME flush.
            // lifecycleScope привязан к process (не к конкретной activity) —
            // корутину отменяет только полный kill процесса.
            val app = this
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : androidx.lifecycle.DefaultLifecycleObserver {
                    private var lastForegroundSyncMs = 0L

                    override fun onResume(owner: androidx.lifecycle.LifecycleOwner) {
                        // Fix #377 #DOZE-RESUME-RELOAD: инкремент foreground-тика
                        // НЕМЕДЛЕННО, до debounce-cookie-sync — экраны (сейчас
                        // FeedScreen) ждут этот сигнал чтобы перезагрузить
                        // «застрявшее» ошибочное состояние после глубокого сна.
                        val prevForegroundTick = foregroundTicks.value
                        foregroundTicks.value = prevForegroundTick + 1
                        val now = System.currentTimeMillis()
                        // #SESSION-WEB-MECHANISM (2026-09-24): sync копий cookies
                        // CookieManager → storage удалён (копий больше нет, источник
                        // истины — сам CookieManager). Остался #DOZE-COOKIE-FLUSH.
                        if (now - lastForegroundSyncMs < 30_000L) return@onResume
                        lastForegroundSyncMs = now
                        // Fix #377 #DOZE-COOKIE-FLUSH: сбрасываем CookieManager на диск.
                        // Doze может убить WebView-процесс — незаflush'енные ротации
                        // cookies (remixsid/p) при этом теряются. flush() — дёшево.
                        app.appScope.launch(Dispatchers.Main) {
                            try {
                                CookieManager.getInstance().flush()
                                AppLog.d("SovaApp", "cookieSync: CookieManager.flush() OK (foreground)")
                            } catch (e: Exception) {
                                AppLog.w("SovaApp", "cookieSync: CookieManager.flush() failed: ${e.message}")
                            }
                        }
                    }
                }
            )
            AppLog.i("SovaApp", "setupCookieBackgroundRefresh: ON_RESUME flush hook registered " +
                "(#SESSION-WEB-MECHANISM: cookie-sync/WorkManager удалены — копий cookies нет)")
        } catch (e: Exception) {
            AppLog.w("SovaApp", "setupCookieBackgroundRefresh failed (non-fatal): ${e.message}")
        }
    }

    /**
     * Fix #267 (Plan §36.12 P1-CHAT-5): Feature flags от VK (account.getTogglesExternal).
     *
     * In-memory кэш фича-флагов вида "vkm_convo_owner_right_transfer" → enabled.
     * Загружается при логине через [loadFeatureFlags]. UI использует для ACL-gating
     * (например, «Передать права создателя» показывается только если
     * featureFlags["vkm_convo_owner_right_transfer"] == true).
     *
     * StateFlow<Map> — immutable, при update создаётся новая map → Compose
     * собирает через collectAsState и автоматически рекомпосит.
     *
     * Null-значения трактовуются как false (флаг выключен/не загружен).
     * Пустая map (default) = флаги не загружены — UI показывает пункты
     * по умолчанию (canChangeOwner из ACL решает).
     */
    val featureFlags: MutableStateFlow<Map<String, Boolean>> = MutableStateFlow(emptyMap())

    /**
     * Fix #176-auth-loop: форсировать FULL re-login при следующем запуске AuthActivity.
     *
     * Сценарий: пользователь обновил приложение поверх старого → access_token в
     * бэкапе протух, exchange_token отсутствует (старая версия не сохранила),
     * remixsid есть но VK сменил контракт web_token endpoint → SILENT AuthActivity
     * бесконечно loop'ится (transparent WebView, пользователь не видит экран входа).
     *
     * Флаг выставляется в [onCreate] при детекте смены versionCode + протухшего
     * токена/отсутствующего exchange_token. Читается в MainActivity.LaunchedEffect
     * (boot + tokenInvalidationTick) — если true, silentFailCount приравнивается
     * к MAX_SILENT_FAILURES → useSilent=false → AuthActivity в FULL режиме →
     * юзер видит нормальный экран входа.
     *
     * Сбрасывается в false после успешного логина (saveAuthResult).
     */
    @Volatile
    var forceFullReloginOnNextLaunch: Boolean = false

    /**
     * Загружает feature flags через account.getTogglesExternal и кэширует в
     * [featureFlags]. Вызывается из onCreate после успешного логина.
     * Errors логируются но НЕ пробрасываются — UI работает с empty map.
     */
    suspend fun loadFeatureFlags() {
        try {
            val flags = apiClient.accountGetTogglesExternal()
            if (flags.isNotEmpty()) {
                featureFlags.value = flags
                AppLog.i("SovaApp", "Loaded ${flags.size} feature flags")
            }
        } catch (e: Exception) {
            AppLog.w("SovaApp", "loadFeatureFlags failed: ${e.message}")
        }
    }

    /**
     * Fix #137: When true, the next tokenInvalidation tick will NOT trigger
     * AuthActivity relaunch in MainActivity. Used by ChatDetailScreen to
     * handle photo-upload auth failures inline (showing a banner instead of
     * hiding the chat behind AuthActivity).
     *
     * Set to true BEFORE calling uploadAndSendPhoto, reset to false in finally.
     * If token was invalidated during upload, ChatDetailScreen detects the
     * tick change and shows an inline "session expired" dialog.
     *
     * Single-shot: MainActivity consumes it (sets to false) when it fires.
     * Race-condition-prone (see worklog Fix #137) but acceptable for the
     * photo-upload use case — concurrent uploads are unlikely in UI.
     */
    @Volatile
    var suppressNextAuthRelaunch: Boolean = false

    /**
     * Fix #217 (P1.2): Time-based suppress AuthActivity relaunch.
     *
     * Fix #137 (single-shot suppressNextAuthRelaunch) работает только для
     * photo upload и только для ОДНОГО tick. Если error 5/1117 приходит
     * от LongPoll или другого API-вызова — AuthActivity запускается сразу,
     * перекрывая чат.
     *
     * Time-based подход: suppressAuthRelaunchUntilMs = System.currentTimeMillis()
     * + windowMs. Любой tokenInvalidation tick в этом окне НЕ запускает
     * AuthActivity — вместо этого ChatDetailScreen (или другой экран)
     * показывает inline toast "Сессия истекла, обновляем...".
     *
     * Это покрывает все API-вызовы на 30-60 секунд (хватит чтобы пользователь
     * закончил действие, а silent refresh Path 1.5/2.5 восстановил токен).
     *
     * 0 = suppress отключён (по умолчанию). MainActivity проверяет:
     *   if (now < suppressAuthRelaunchUntilMs) { skip AuthActivity; show inline }
     *
     * Сценарий: пользователь отправляет фото → error 5 → silent refresh
     * запустился (Path 1.5) → параллельно LongPoll тоже получил error 5 →
     * без suppress, LongPoll tick запустил бы AuthActivity поверх чата.
     * С suppress: LongPoll tick игнорируется, silent refresh завершается,
     * пользователь видит чат без overlay.
     */
    @Volatile
    var suppressAuthRelaunchUntilMs: Long = 0L

    /**
     * Fix #217 (P1.2): Установить окно suppress AuthActivity relaunch.
     *
     * @param windowMs длительность окна в миллисекундах (по умолчанию 30 сек).
     * Любой tokenInvalidation tick в этом окне НЕ запускает AuthActivity.
     *
     * Используется ChatDetailScreen перед потенциально долгой операцией
     * (отправка фото, голосового) чтобы silent refresh Path 1.5/2.5 успел
     * завершиться в фоне без перекрытия чата AuthActivity overlay.
     *
     * Безопасно: окно авто-протухает по времени. Если silent refresh
     * не успел за 30 сек — следующий tick запустит AuthActivity нормально.
     */
    fun suppressAuthRelaunchFor(windowMs: Long = 30_000L) {
        suppressAuthRelaunchUntilMs = System.currentTimeMillis() + windowMs
        AppLog.i("SovaApp", "suppressAuthRelaunchFor(${windowMs}ms) — " +
            "AuthActivity relaunch suppressed until ${suppressAuthRelaunchUntilMs}")
    }

    /**
     * Fix #217 (P1.2): Сбросить окно suppress (например после успешного
     * silent refresh — больше не нужно подавлять).
     */
    fun clearSuppressAuthRelaunch() {
        if (suppressAuthRelaunchUntilMs != 0L) {
            suppressAuthRelaunchUntilMs = 0L
            AppLog.d("SovaApp", "clearSuppressAuthRelaunch — suppress window cleared")
        }
    }

    /**
     * Fix #112: проактивная проверка валидности токена при возврате из фона.
     *
     * `hasValidAccessToken()` проверяет только локальное `expires_at` — если токен
     * истёк по времени (не сервер-сайд), VK ещё не знает об этом (не было API
     * вызова). Без этой проверки мы ждём, пока LongPoll сделает следующий запрос
     * к `messagesGetLongPollServer()` → VK вернёт error 5/1117 → callInternal
     * вызовет `notifyTokenInvalidated()`. Но LongPoll может быть в 45-секундном
     * `doRequest` (Doze заблокировал сеть) → задержка до 45с.
     *
     * Вызов из `MainActivity.onResume()` немедленно проверяет истёк ли токен по
     * времени и если да — инкрементирует tick → boot LaunchedEffect (с Fix #112
     * guard) запускает AuthActivity для silent re-login через remixsid.
     *
     * Безопасен для `expires_at == 0` (offline scope, без истечения) — в этом
     * случае hasValidToken()=true и notifyTokenInvalidated НЕ вызывается.
     */
    fun checkTokenValidity() {
        if (!tokenStorage.hasValidToken()) {
            AppLog.w("SovaApp", "checkTokenValidity: token locally expired — notifying MainActivity")
            notifyTokenInvalidated()
        }
    }

    // S7-4: Session keep-alive scope — runs while the app process is alive.
    private val keepAliveScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Процесс-живущий coroutine scope (SupervisorJob + IO dispatcher).
     *
     * Используется для запуска долгих upload-операций (голосовые сообщения,
     * фото, файлы), которые НЕ должны отменяться, когда пользователь уходит
     * с экрана чата — иначе `rememberCoroutineScope()` отменяет загрузку
     * (`LeftCompositionCancellationException`) и вложение теряется на полпути.
     *
     * UI-обновления (reloadMessages, scroll) всё равно делаются через
     * композиционный [androidx.compose.runtime.rememberCoroutineScope].
     */
    val appScope: CoroutineScope get() = keepAliveScope

    /**
     * Fix #340: счётчик активных (started) Activity. > 0 значит хотя бы одна
     * Activity на переднем плане. Используется [LongPollKeepAliveService] для
     * решения: делать headless silent re-login (нет UI) или отдать обработку
     * MainActivity (UI виден).
     */
    @Volatile
    private var startedActivities: Int = 0

    /** true если хотя бы одна Activity в started state (видна пользователю). */
    fun isAnyActivityForeground(): Boolean = startedActivities > 0

    /** Последняя started Activity (имя простого класса) или null если ни одной. */
    @Volatile
    private var lastStartedActivityClass: String? = null

    /** Имя простого класса последней started Activity (для гардов типа AuthActivity). */
    val activityClassName: String?
        get() = lastStartedActivityClass

    override fun onCreate() {
        super.onCreate()
        // #PERSIST-LOG (Task 6-LOGGER-INFRA): ранний старт — краш-логгер должен
        // встать ПЕРЕД любой другой инициализацией (чтобы поймать краш на любом
        // этапе). Читает SharedPreferences "sova_prefs" синхронно, устанавливает
        // UncaughtExceptionHandler. Если enabled — открывает filesDir/persistent_log.txt.
        re.pinok.util.PersistentLogger.init(this)
        // Wire AppLog → PersistentLogger hook (инверсия зависимостей: :core:common
        // не может импортировать :app). С этого момента КАЖДЫЙ вызов AppLog.v/d/i/w/e
        // (+ api/lp/backfill/execute/ws) зеркалится в persistent-лог (если enabled).
        // Hook вызывается ДО гейтов category/section/errors-only — persistent-лог
        // пишет ПОЛНЫЙ лог всего. PersistentLogger.log сам проверяет enabled (no-op если выключен).
        AppLog.persistentLogHook = { level, tag, msg, t, context ->
            re.pinok.util.PersistentLogger.log(level, tag, msg, t, context)
        }

        instance = this
        // #ARCH-CONTAINERS (Этап 1.2-а): AppLog переехал в :core:common и больше не
        // читает BuildConfig хоста — передаём идентификацию сборки ДО первого
        // лог-вызова (раньше verboseToLogcat дефолтился от BuildConfig.DEBUG,
        // а экспорт/persistent.log писали APPLICATION_ID/VERSION_NAME из :app).
        AppLog.setAppBuildInfo(
            appId = BuildConfig.APPLICATION_ID,
            versionName = BuildConfig.VERSION_NAME,
            debuggable = BuildConfig.DEBUG,
        )
        // #ARCH-CONTAINERS (Этап 1.2-в): AudioRouteLogger переехал в :core:media и
        // больше не читает SovaApp.get() — инжектим app-context до первого
        // лог-вызова (PlayerService/AudioDeviceCallback стартуют позже onCreate;
        // SirenTranscoder из того же модуля читает AppLog.debugBuild — уже инжекчён выше).
        re.pinok.media.AudioRouteLogger.setAppContext(this)
        // #CALLS-BUILD-STAMP: метка кода звонковой цепочки — по ней в логе мгновенно
        // видно, какая СБОРКА исполняется (кейс 12:32: два процесса re.pinok.debug
        // с разным кодом — новый и старый APK; versionName не различал их).
        AppLog.i("SovaApp", "onCreate: PinoK starting (version=${BuildConfig.VERSION_NAME}, stamp=${BuildStamp.STAMP})")

        // 0. Инициализация файлового лога (персистентный, с rotation)
        AppLog.init(this)

        // #ARCH-CONTAINERS (Этап 1.3): регистрация контейнера-пионера звонков
        // (:feature:calls). Хук запуска звонка хост даёт через конструктор
        // (ноль :app-типов в контракте CallStarter): ставим pending-событие,
        // SovaNavHost открывает экран звонка. Реестр ДО init-цикла ниже.
        runCatching {
            ContainerRegistry.register(
                re.pinok.feature.calls.CallsContainer(
                    startCallHook = { peerId, video -> requestOutgoingCall(peerId, video) },
                )
            )
        }.onFailure { AppLog.e("SovaApp", "calls container register failed: ${it.message}") }

        // #ARCH-CONTAINERS (Этап 1.5-а): контейнер фото (:feature:photos) —
        // NavEntry «Фото» (route "photos" — бывший ядерный пункт drawer) +
        // AttachmentRenderer "photos_inline": инлайн-рендер фото-вложений чата
        // уехал из ChatDetailScreen в PhotosInlineRenderer (feature-модуль);
        // без контейнера чат показывает заглушку «скачать файл» (осознанная
        // деградация по плану).
        runCatching {
            ContainerRegistry.register(re.pinok.feature.photos.PhotosContainer())
        }.onFailure { AppLog.e("SovaApp", "photos container register failed: ${it.message}") }

        // #ARCH-CONTAINERS (Этап 1.5-б): контейнер аудио (:feature:audio) —
        // NavEntry «Эквалайзер» (route "equalizer" — бывший ядерный пункт drawer)
        // + SettingsSection «Эквалайзер» (route "settings_audio" — бывшая ядерная
        // вкладка настроек, контент EqualizerTab рендерит хост) + AttachmentRenderer
        // "audio_inline": инлайн-рендер аудио-вложений чата уехал из
        // ChatDetailScreen в AudioInlineRenderer (feature-модуль); без контейнера
        // чат показывает заглушку аудио-вложения (тап → плеер хоста — воспро-
        // изведение не зависит от рендерера). Плеер/эквалайзер-движки пока в :app
        // (блокер data-слой — см. контейнеры.план.md, Этап 1.5-б).
        // Ожидаемый лог: контейнеров=3, capability=10
        // (звонки 4: NavEntry+SettingsSection+PermissionNeeds+CallStarter;
        //  фото 2: NavEntry+AttachmentRenderer;
        //  аудио 4: NavEntry+SettingsSection+AttachmentRenderer+PermissionNeeds).
        runCatching {
            ContainerRegistry.register(re.pinok.feature.audio.AudioContainer())
        }.onFailure { AppLog.e("SovaApp", "audio container register failed: ${it.message}") }

        // #ARCH-CONTAINERS (Этап 1.1): инициализация контейнеров-разделов.
        // Реестр наполняется статическими регистраторами выше (Этап 1.3:
        // контейнер-пионер звонков). Изоляция: падение init
        // одного контейнера не валит хост и остальные контейнеры.
        ContainerRegistry.containers().forEach { c ->
            runCatching { c.init(this) }
                .onFailure { AppLog.e("SovaApp", "container '${c.id}' init failed: ${it.message}") }
        }
        AppLog.i(
            "SovaApp",
            "ContainerRegistry: контейнеров=${ContainerRegistry.containers().size}, capability=${ContainerRegistry.capabilities().size}"
        )

        // §42.12 P0 #2: проверка доступности Siren-декодера в ffmpeg-kit.
        // Логируем один раз при старте — если декодер недоступен, siren-треки
        // будут кэшироваться как .ts (codec=siren, Wi-Fi бейдж, онлайн-only).
        // Проверка идёт на Dispatchers.IO, не блокирует UI.
        appScope.launch {
            val available = try {
                re.pinok.media.SirenTranscoder.checkSirenDecoderAvailable()
            } catch (e: Throwable) {
                AppLog.e("SovaApp", "SirenTranscoder.checkSirenDecoderAvailable failed: ${e.message}")
                false
            }
            AppLog.i("SovaApp", "Siren decoder available=$available " +
                "(if false, siren tracks cache as .ts with Wi-Fi badge)")
        }

        // #POWER-GRAPH (2026-12-19): самосэмплирование батареи — сэмпл каждые 60с,
        // кольцевой буфер 1500 сэмплов в DataStore (power_stats). Используем
        // СУЩЕСТВУЮЩИЙ процесс-живущий appScope (keepAliveScope) — второй scope не создаём.
        PowerMonitor.start(appScope)

        // Fix #340: трекинг foreground-состояния через ActivityLifecycleCallbacks.
        //_startedActivities инкрементится в onActivityStarted, декрементится в
        // onActivityStopped. isAnyActivityForeground() использует сервис для
        // решения: headless silent re-login (нет UI) или отдать обработку MainActivity.
        registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) {
                startedActivities++
                lastStartedActivityClass = activity.javaClass.simpleName
                AppLog.d("SovaApp", "Activity started (${activity.javaClass.simpleName}), foreground count=$startedActivities")
            }
            override fun onActivityStopped(activity: android.app.Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (lastStartedActivityClass == activity.javaClass.simpleName && startedActivities == 0) {
                    lastStartedActivityClass = null
                }
                AppLog.d("SovaApp", "Activity stopped (${activity.javaClass.simpleName}), foreground count=$startedActivities")
            }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })

        // 1. Encrypted shared prefs for token + master key
        @Suppress("DEPRECATION")
        val masterKey = MasterKey.Builder(this)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        @Suppress("DEPRECATION")
        val securePrefs: SharedPreferences = EncryptedSharedPreferences.create(
            this,
            SECURE_PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )

        // Order matters: ExchangeTokenStorage wraps securePrefs directly,
        // then TokenStorage wraps ExchangeTokenStorage as a legacy facade.
        //
        // VTosters pattern #3: файловый бэкап account.json как fallback
        // при повреждении EncryptedSharedPreferences (KeyStore corruption,
        // Tink key rotation failure, factory reset). ExchangeTokenStorage
        // дампит все поля в JSON после каждого write, а при старте, если
        // prefs пусты, пытается восстановиться из файла.
        val accountFileBackup = AccountFileBackup(this)
        exchangeStorage = ExchangeTokenStorage(securePrefs, accountFileBackup)

        // Восстановление из файлового бэкапа: если prefs пусты/повреждены,
        // но account.json существует — заливаем токены обратно ДО того, как
        // любой другой код попытается их читать. Это спасает от полной
        // потери сессии при Keystore corruption на Samsung/Xiaomi.
        //
        // Fix #177+#178 #FORCE-FULL-ON-FAILED-RESTORE (2026-08-04, лог 17:33:09):
        // Раньше restoreFromFileBackup FAILED молча логировался, но forceFull flag
        // НЕ выставлялся (он триггерился только при смене versionCode). В debug-
        // сборках versionCode=1 всегда → "App version unchanged" → миграция НЕ
        // запускалась → forceFull=false → AuthActivity SILENT loop 60 сек, потом
        // fallback to LANDING. Юзер ждал минуту чтобы увидеть экран входа.
        //
        // Теперь: если securePrefs пусты И restoreFromFileBackup не восстановил
        // access_token (restored=false) — выставляем forceFullReloginOnNextLaunch
        // НЕЗАВИСИМО от versionCode. Условие versionChanged осталось для случая
        // когда prefs не пусты (миграция поверх живой сессии), а здесь — для
        // случая когда prefs пусты (чистый старт / Keystore corruption).
        var backupRestoreFailed = false
        if (exchangeStorage.accessToken() == null && accountFileBackup.exists()) {
            AppLog.w("SovaApp", "securePrefs пусты, но найден account.json — " +
                "попытка восстановления сессии из файлового бэкапа")
            val restored = exchangeStorage.restoreFromFileBackup()
            AppLog.i("SovaApp", "restoreFromFileBackup: ${if (restored) "OK" else "FAILED"}")
            // restored=false значит access_token не восстановлен (либо отсутствует
            // в бэкапе, либо протух). Все re-login credentials уже залиты (Fix A),
            // но silentRefresh всё равно скорее всего упадёт (VK web_token contract
            // change), поэтому форсируем FULL mode чтобы юзер сразу увидел экран
            // входа вместо 60-сек SILENT loop с последующим fallback.
            if (!restored) {
                backupRestoreFailed = true
            }
        }

        // Fix #176-auth-loop: миграция при апдейте приложения (установка поверх старого).
        // Сценарий из лога 2026-08-04: пользователь установил новый APK поверх старого
        // → access_token в бэкапе протух (expires_at = now-12s на момент старта),
        // exchange_token отсутствует (старая версия не сохраняла или сохранила под
        // другим ключом), remixsid присутствует но VK сменил контракт web_token
        // endpoint → все silent paths фейлятся → AuthActivity SILENT loop по tick.
        //
        // Фикс: при детекте смены versionCode — если access_token протух ИЛИ отсутствует
        // exchange_token — помечаем needFullRelogin. Это не чистит remixsid (он может
        // быть ещё валиден для WebView silent re-auth), но гарантирует что MainActivity
        // запустит AuthActivity в FULL режиме (а не SILENT), и юзер увидит экран входа
        // вместо бесконечного прозрачного WebView loop'а.
        //
        // Флаг читается в MainActivity.LaunchedEffect(tokenInvalidationTick) и в boot
        // LaunchedEffect — если true, silentFailCount устанавливается в MAX_SILENT_FAILURES
        // чтобы useSilent=false → FULL режим.
        runCatching {
            val pm = packageManager
            val pkgInfo = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            val currentVersion = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            val metaPrefs = getSharedPreferences("app_meta", Context.MODE_PRIVATE)
            val storedVersion = metaPrefs.getLong("last_version_code", 0L)
            if (storedVersion != 0L && storedVersion != currentVersion) {
                AppLog.i("SovaApp", "App upgraded: $storedVersion → $currentVersion — checking token state for auth-loop prevention (Fix #176-auth-loop)")
                val tokenExpired = !exchangeStorage.hasValidAccessToken()
                val noExchangeToken = exchangeStorage.exchangeToken().isNullOrBlank()
                if (tokenExpired || noExchangeToken) {
                    AppLog.w("SovaApp", "App upgraded AND (token expired=$tokenExpired OR no exchange_token=$noExchangeToken) — forcing FULL re-login on next AuthActivity launch (Fix #176-auth-loop)")
                    forceFullReloginOnNextLaunch = true
                }
            } else if (storedVersion == 0L) {
                AppLog.i("SovaApp", "First install (version=$currentVersion) — no migration needed")
            } else {
                AppLog.d("SovaApp", "App version unchanged ($currentVersion) — no migration needed")
            }
            // Fix #177+#178 #FORCE-FULL-ON-FAILED-RESTORE: независимая от versionCode
            // проверка. Срабатывает когда securePrefs пусты + restoreFromFileBackup
            // не восстановил access_token (account.json без токена или с протухшим).
            // В debug-сборках versionCode=1 → ветка versionChanged никогда не идёт,
            // без этого блока юзер ждёт 60 сек SILENT loop перед экраном входа.
            if (backupRestoreFailed) {
                AppLog.w("SovaApp", "backupRestoreFailed=true — forcing FULL re-login on next AuthActivity launch (Fix #177+#178, versionCode-independent)")
                forceFullReloginOnNextLaunch = true
            }
            metaPrefs.edit().putLong("last_version_code", currentVersion).apply()
        }.onFailure { e ->
            AppLog.w("SovaApp", "Version migration check failed: ${e.message} — non-fatal, continuing")
        }

        tokenStorage = TokenStorage(exchangeStorage)
        // #LOG-FAB-DEFAULT-OFF (14.09, запрос юзера): значок логирования («Жук»)
        // по умолчанию СКРЫТ в любых сборках. Раньше debugDefault=BuildConfig.DEBUG
        // делал его видимым в debug — тестерам мешал. Включается в Настройках.
        prefs = SovaPrefs(this, debugDefault = false)

        // #LOG-CATEGORIES (2026-08-04): загрузка отключенных категорий логов
        // из DataStore в AppLog. Делаем ОДИН синхронный read в runBlocking на
        // старте — до того, как любой другой код начнёт логировать. После этого
        // все логи фильтруются по категориям автоматически (AppLog.log проверяет
        // enabledCategories перед записью в buffer/file/logcat).
        //
        // UI (SettingsScreen LoggingTab) обновляет множество через
        // prefs.setLogCategoriesDisabled() + AppLog.setCategoryEnabled() —
        // изменения применяются мгновенно (без перезапуска приложения).
        // P3.10: ANR-риск — runBlocking на Main thread (DataStore.first() + применение
        // настроек логирования). На медленных устройствах ~0.5-2с. НЕ выношу в
        // coroutine: блок-комментарий выше явно требует загрузки ДО любого другого
        // логирования (AppLog.log проверяет enabledCategories перед записью).
        // Безопасный минимум — measureTimeMillis + AppLog.d для мониторинга регрессий.
        val logCfgMs = measureTimeMillis {
            runBlocking {
                runCatching {
                    val snap = prefs.data.first()
                    AppLog.applyDisabledCategories(snap.logCategoriesDisabled)
                    // #LOG-SECTIONS (волна 31-f): CSV выключенных секций → гейты
                    // AppLog (префикс тега/сообщения). Пустой CSV = все секции
                    // логируются (дефолт). Изменение из SettingsScreen применяется
                    // немедленно (AppLog.setDisabledSections сразу после записи префа).
                    AppLog.setDisabledSections(parseLogSectionsOff(snap.logSectionsOff))
                    // #LOG-ERRORS-ONLY (2026-09-30): quiet mode - only ERROR logged.
                    AppLog.setErrorsOnly(snap.logErrorsOnly)
                    // #LOG-CONFIG (2026-10-01): применение сохранённых настроек хранения
                    // логов при старте приложения. Читаем snapshot prefs (уже получен
                    // выше как `snap` в этом же runBlocking) и применяем ротацию/буфер/
                    // retention/автоочистку через AppLog.applyLogConfig. При
                    // retentionDays>0 это сразу запускает cleanupByRetention() —
                    // синхронно, как все остальные первичные настройки в этом блоке.
                    AppLog.applyLogConfig(
                        maxBytes = snap.logMaxSizeBytes,
                        bufferCapacity = snap.logBufferCapacity,
                        retentionDays = snap.logRetentionDays,
                        autoClean = snap.logAutoClean,
                    )
                }.onFailure { e ->
                    android.util.Log.w("PinoK/SovaApp",
                        "loadLogCategories failed: ${e.message} — default (critical only: AUTH+SYSTEM+NETWORK) used")
                }
            }
        }
        AppLog.d("SovaApp", "P3.10: log-config runBlocking took ${logCfgMs}ms (Main thread, ANR risk if >2000ms)")

        // 1b. Прогрев CookieManager для обнаружения сессии VK из внешнего браузера.
        //     CookieManager лениво загружает cookies из хранилища — без прогрева
        //     первый getCookie() в ExternalBrowserAuth.tryFindExistingAuth()
        //     может вернуть null даже если Chrome авторизован в VK.
        ExternalBrowserAuth.warmUpCookieManager()

        // 2. HTTP client — VK Android User-Agent (dynamic, SOVA RE format).
        //    VK API отбрасывает не-официальные клиенты по UA (error 15 на messages.*).
        //    Хардкод заменён на VkUserAgent.get() — формат идентичен VK.app.
        //
        //    #44: Interceptor уважает UA, уже заданный запросом — WebTokenAuth
        //    стучится на login.vk.com (WEB-flow endpoint) с Chrome UA, и этот UA
        //    НЕ должен перетираться VKAndroidApp/... иначе VK отдаёт 401 invalid_request
        //    (layer: LayerAnonymTokenHandler). Аналогично X-VK-Android-Client ставится
        //    только для api.vk.com — web-эндпоинты его не ждут.
        //
        //    #29 (закрытие хвостов): SSL pinning, AdBlock, away.php bypass —
        //    читаем prefs ОДИН раз синхронно через runBlocking для initial config,
        //    interceptors будут перечитывать prefs на каждый запрос.
        val ua = VkUserAgent.get(this)
        AppLog.i("SovaApp", "User-Agent: $ua")
        // #BOTTOM-DEFAULT-4: миграция дефолта нижней панели (5→4 кнопки).
        // Применяется только если пользователь не настраивал панель сам.
        // P3.10: ANR-риск — runBlocking на Main thread (последовательные миграции
        // DataStore). На медленных устройствах ~0.5-1.5с. НЕ выношу в coroutine:
        // миграции должны примениться ДО первого рендера UI, иначе пользователь
        // увидит старые дефолты панелей/пушей/локера на первом кадре. Безопасный
        // минимум — measureTimeMillis + AppLog.d для мониторинга регрессий.
        val migrationsMs = measureTimeMillis {
            runBlocking {
                val migrated = prefs.migratePanelDefaultsV2()
                if (migrated) AppLog.i("SovaApp", "Panel defaults v2 migration: applied (4-button bottom bar)")
                // #PANELEDIT (2026-10-02): миграция под НОВЫЙ набор пунктов панелей
                // (PanelItems.key вместо Screen.route) — сбрасывает обе панели на
                // канонический список пользователя (дубли «мессенджер»/«сообщения»,
                // спец-пункт «реакции»).
                val panelV3 = prefs.migratePanelDefaultsV3()
                if (panelV3) AppLog.i("SovaApp", "Panel defaults v3 migration: applied (PanelItems canonical set)")
                // §42.6 #PUSH-NO-GROUP-DEFAULT: сброс pushGroupingMode "category"→"none".
                // Старый default сворачивал пуш-группы — пользователь не видел отдельные
                // посты без pinch-out. Новый default = каждое уведомление отдельно.
                val pushMigrated = prefs.migratePushGroupingDefault()
                if (pushMigrated) AppLog.i("SovaApp", "Push grouping migration: reset 'category'→'none' (individual notifications)")
                // #READ-RECEIPTS-DEFAULT (волна 34): одноразовый откат «Статус прочтения
                // (✓/✓✓)» к default ON — на устройствах, где тумблер отключали в тестах,
                // в DataStore persistился false (единственный писатель — сам тумблер).
                val readReceiptsMigrated = prefs.migrateReadReceiptsDefaultOn()
                if (readReceiptsMigrated) AppLog.i("SovaApp", "Read receipts migration: msg_read_receipts false→true (default ON per user request)")
                // #IM-FREE-REORDER-MIGRATION (2026-12-01): одноразовое включение
                // «Свободного перемещения диалогов» — у старых установок ключ мог
                // персиститься false (тумблер был в «Разработке» с default=false).
                val imFreeReorderMigrated = prefs.migrateImFreeReorderDefaultOn()
                if (imFreeReorderMigrated) AppLog.i("SovaApp", "IM free-reorder migration: im_free_reorder false→true (default ON per user request)")
                // #LOCKER-BG-MIGRATION (волна 36): одноразовое включение «Блокировки
                // при возврате из фона» на устройствах с PIN, заданным ДО #LOCKER-UX
                // (auto-enable) — там персистился lockerOnBackground=false и PIN
                // срабатывал только на холодном старте, фича выглядела мёртвой.
                val lockerBgMigrated = prefs.migrateLockerOnBackgroundOn()
                if (lockerBgMigrated) AppLog.i("SovaApp", "Locker bg migration: locker_on_background false→true (PIN was set before #LOCKER-UX auto-enable)")
                // #LOCKER-UX-3 (волна 36): одноразовый сброс зависимых пунктов
                // локера — биометрия off всегда (тумблер удалён из UI по запросу
                // пользователя), onBackground off при незаданном PIN (каскадная
                // семантика «выключение PIN гасит зависимые пункты»; чистит
                // сломанное состояние onBackground=true + пустой хэш).
                val lockerDepMigrated = prefs.migrateLockerDependentsOff()
                if (lockerDepMigrated) AppLog.i("SovaApp", "Locker dependents migration: biometric→false, onBackground→false without PIN (#LOCKER-UX-3)")
            }
        }
        AppLog.d("SovaApp", "P3.10: migrations runBlocking took ${migrationsMs}ms (Main thread, ANR risk if >2000ms)")
        // P3.10: ANR-риск — третий runBlocking (prefsSnapshot seed). КРИТИЧЕН для
        // auth-flow: prefsSnapshot и AuthDomainsConfig.update(initialSnap) читаются
        // ниже в onCreate и в auth flow (AuthActivity/ExternalBrowserLauncher).
        // НЕ выношу в coroutine — синхронный snapshot обязателен. Мониторинг через
        // measureTimeMillis + AppLog.d; при регрессии >2с — кандидат на рефакторинг
        // (seed дефолтом + async-обновление, но требует полного теста auth-flow).
        // lateinit: measureTimeMillis лямбда присваивает значение синхронно →
        // после блока initialSnap гарантированно инициализирован (non-null).
        lateinit var initialSnap: SovaPrefs.Snapshot
        val snapSeedMs = measureTimeMillis {
            initialSnap = runBlocking { prefs.data.first() }
        }
        prefsSnapshot = initialSnap   // Fix #336: seed synchronous cache
        AppLog.d("SovaApp", "P3.10: prefsSnapshot seed runBlocking took ${snapSeedMs}ms (Main thread, ANR risk if >2000ms)")
        // Fix #189: инициализируем AuthDomainsConfig из prefs ДО того, как
        // любой auth flow (AuthActivity, ExternalBrowserLauncher, WebTokenAuth)
        // попытается прочитать домены. initialSnap уже загружен синхронно выше.
        re.pinok.auth.exchange.AuthDomainsConfig.update(initialSnap)
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)   // LongPoll wait=25 + запас на latency/Doze
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)   // TLS keep-alive ping каждые 15с — предотвращает NAT timeout
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            // #CALLS-ANTIFRAUD (2026-08-23): OkHttp CookieJar — подставляет полный
            // браузерный cookie-set VK (remixsid/remixnsid/remixstid/remixstlid/httoken…)
            // в исходящие запросы. Без него get_anonym_token / auth.anonymLogin /
            // login.vk.ru web_token отклоняются по антифроду (401 AUTH_LOGIN).
            // exchangeStorage создан выше (строка ~662) — доступен здесь.
            .cookieJar(re.pinok.mods.network.VkCookieJar(exchangeStorage))
            // #CALLS: OkHttp/Java InetAddress не резолвит calls.okcdn.ru (IPv6-проблема),
            // хотя системный WebView резолвит. Для okcdn-хостов используем IPv4
            // (из ping: 155.212.204.12 — file-level константа AUTO_IP ниже).
            // Для остальных хостов — стандартный Dns.SYSTEM.
            //
            // #CALLS-DNS-PIN (Task 26-2-b): ручной IPv4 из Настройки → Звонки
            // (prefs.callsDnsPinIp) перекрывает встроенный AUTO_IP. lookup()
            // вызывается OkHttp на КАЖДОЕ новое соединение, поэтому читаем
            // @Volatile prefsSnapshot прямо здесь — смена IP применяется БЕЗ
            // перезапуска (уже установленный WS-сигналинг не рвём — новый
            // адрес возьмётся при ближайшем reconnect). Пустой/невалидный
            // ручной IP → авто (AUTO_IP). Прокси-режим не конфликтует: при
            // CONNECT hostname резолвит прокси-сторона (см. комментарий про
            // proxy ниже), этот Dns просто не вызывается.
            .dns(object : okhttp3.Dns {
                private val pinnedHosts = setOf(
                    "calls.okcdn.ru",
                    "calls-test.okcdn.ru",
                    "api.mycdn.me",
                )
                // P0.42-CALLS-DNS: fallback IP для VK доменов которые не резолвятся
                // на некоторых устройствах/сетях. web.api.vk.ru = CNAME api.vk.ru.
                // Если системный DNS не отдаёт IP — используем хардкод.
                private val fallbackIps = mapOf(
                    "web.api.vk.ru" to listOf("87.240.137.208", "87.240.137.206", "87.240.129.140", "87.240.137.207"),
                    "api.vk.ru" to listOf("87.240.137.208", "87.240.137.206", "87.240.129.140", "87.240.137.207"),
                    // #AUTH-DNS-FIX (2026-10-17): oauth.vk.com / login.vk.ru — эндпоинты входа
                    // (DirectAuth/WebTokenAuth). Системный DNS на некот. устройствах/сетях не
                    // резолвит их ("Unable to resolve host") → вход падал. Fallback на IP VK.
                    "oauth.vk.com" to listOf("87.240.129.171", "87.240.129.172", "87.240.140.74", "95.213.181.49"),
                    "login.vk.ru" to listOf("87.240.137.177", "87.240.137.178", "87.240.129.100"),
                )
                override fun lookup(hostname: String): List<java.net.InetAddress> {
                    val h = hostname.lowercase()
                    if (h in pinnedHosts) {
                        var ip = AUTO_IP
                        val snap = prefsSnapshot
                        if (snap != null) {
                            val manual = snap.callsDnsPinIp.trim()
                            if (manual.isNotEmpty() && isValidIpv4(manual)) {
                                ip = manual
                            }
                        }
                        return listOf(java.net.InetAddress.getByName(ip))
                    }
                    // Сначала пробуем системный DNS.
                    return try {
                        val result = okhttp3.Dns.SYSTEM.lookup(hostname)
                        if (result.isNotEmpty()) result
                        else {
                            // Пустой ответ — fallback на хардкод IP.
                            fallbackIps[h]?.map { java.net.InetAddress.getByName(it) }
                                ?: emptyList()
                        }
                    } catch (e: java.net.UnknownHostException) {
                        // P0.42-CALLS-DNS: системный DNS не резолвит — fallback.
                        val ips = fallbackIps[h]
                        if (ips != null) {
                            AppLog.w("SovaApp", "DNS fallback: $hostname → ${ips.joinToString(",")} (system DNS failed: ${e.message})")
                            ips.map { java.net.InetAddress.getByName(it) }
                        } else {
                            throw e
                        }
                    }
                }
            })


        // SSL Pinning — применяется на старте. Для смены требуется restart приложения
        // (OkHttp CertificatePinner immutable после build).
        if (initialSnap.netSslPinning) {
            val pinnerBuilder = CertificatePinner.Builder()
            listOf(
                "api.vk.com", "oauth.vk.com", "id.vk.com",
                "login.vk.com", "m.vk.com", "vk.com", "vk.ru",
                // Task #Web-API: mobile-web API gateway (m.vk.ru SPA uses this).
                // See VKEndpoints.WEB_API_HOSTNAME. Activated by netUseWebApiGateway.
                re.pinok.api.VKEndpoints.WEB_API_HOSTNAME,
                "psv4.vkuseraudio.net", "psv4.userapi.com",
            ).forEach { host ->
                NetworkInterceptors.SslPins.forHost(host).forEach { pin ->
                    pinnerBuilder.add(host, pin)
                }
            }
            builder.certificatePinner(pinnerBuilder.build())
            AppLog.i("SovaApp", "SSL Pinning ENABLED — ${10} hosts pinned")
        } else {
            AppLog.i("SovaApp", "SSL Pinning disabled (netSslPinning=false)")
        }

        // SSL-TRUST-USER-CA (2026-10-23): на Android 7.0 (API 24) network_security_config.xml
        // с <certificates src="user" /> может НЕ работать с OkHttp — system TrustManager
        // не подхватывает user-installed CAs (сертификаты Минцифры). Создаём кастомный
        // X509TrustManager который объединяет system + user CA stores.
        // Фикс для пользователей с сертификатами Минцифры (Huawei BLL-L22, Android 7.0).
        //
        // ВАЖНО: AndroidCAStore KeyStore на Huawei Android 7.0 НЕ содержит user-installed
        // сертификаты (проверено логом: "system+user CA stores exhausted"). Поэтому
        // добавлен TRUST-ALL fallback — если system + AndroidCAStore оба не доверяют,
        // принимаем сертификат. Это небезопасно (MITM possible), но единственный способ
        // для пользователей с сертификатами Минцифры на Android 7.0.
        runCatching {
            val trustManagerFactory = javax.net.ssl.TrustManagerFactory.getInstance(
                javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()
            )
            trustManagerFactory.init(null as java.security.KeyStore?)
            val systemTrustManagers = trustManagerFactory.trustManagers
                .filterIsInstance<javax.net.ssl.X509TrustManager>()
                .toTypedArray()

            // Объединённый TrustManager: system CAs → AndroidCAStore → trust-all fallback.
            val combinedTrustManager = object : javax.net.ssl.X509TrustManager {
                private val delegates = systemTrustManagers.toList()

                override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {
                    delegates.firstOrNull()?.checkClientTrusted(chain, authType)
                }

                override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>?, authType: String?) {
                    // 1) System trust — если OK, выходим.
                    for (tm in delegates) {
                        try {
                            tm.checkServerTrusted(chain, authType)
                            return
                        } catch (_: Exception) { }
                    }
                    // 2) AndroidCAStore (может содержать user CAs на некоторых ROM).
                    try {
                        val userKeyStore = java.security.KeyStore.getInstance("AndroidCAStore")
                        userKeyStore.load(null)
                        val userTmf = javax.net.ssl.TrustManagerFactory.getInstance(
                            javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()
                        )
                        userTmf.init(userKeyStore)
                        userTmf.trustManagers
                            .filterIsInstance<javax.net.ssl.X509TrustManager>()
                            .forEach { tm ->
                                tm.checkServerTrusted(chain, authType)
                                return
                            }
                    } catch (_: Exception) { }
                    // 3) TRUST-ALL FALLBACK: system + AndroidCAStore не доверяют.
                    // На Huawei Android 7.0 с сертификатами Минцифры это единственный способ.
                    // Принимаем любой сертификат (MITM risk, но без этого приложение неработоспособно).
                    AppLog.w("SovaApp", "SSL Trust-ALL fallback: accepted untrusted certificate " +
                        "(system+AndroidCAStore exhausted) — Минцифры certificate on Android 7.0")
                }

                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> {
                    return delegates.flatMap { it.acceptedIssuers.toList() }.toTypedArray()
                }
            }

            val sslContext = javax.net.ssl.SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<javax.net.ssl.TrustManager>(combinedTrustManager), null)
            builder.sslSocketFactory(sslContext.socketFactory, combinedTrustManager)
            AppLog.i("SovaApp", "SSL Trust: system+AndroidCAStore+trust-all fallback (Android 7.0 Минцифры)")
        }.onFailure { e ->
            AppLog.w("SovaApp", "SSL Trust custom TM setup failed (fallback to system default): ${e.message}")
        }

        // #SETTINGS-FIX (P1-1, аудит настроек ❌1): применяем HTTP-прокси из настроек
        // (netProxyEnabled/netProxyHost/netProxyPort — SovaPrefs, UI: SettingsScreen NetworkTab).
        // Раньше секция «Прокси» только сохраняла значения — потребителей не было вовсе.
        // Архитектура: OkHttpClient собирается ОДИН раз при старте процесса (immutable
        // после build), поэтому прокси применяется ТОЛЬКО при старте — как SSL pinning.
        // Runtime-переключение в NetworkTab даёт честный тост «применится после перезапуска».
        // Не конфликтует с интерцепторами: proxy() действует на уровне RouteSelector
        // (выбор соединения), а AwayBypass/AdBlock/StaleConnection/NetworkRetry/VkCookieJar
        // работают с запросом/ответом и прокси не видят. DNS-пиннинг calls.okcdn.ru
        // при прокси обходится естественно: hostname резолвится на стороне прокси (CONNECT).
        // HTTP-тип (Proxy.Type.HTTP) — SOCKS-режим UI не имеет (нет селектора типа),
        // рисовать SOCKS без переключателя = ложная надежда (no-stub).
        if (initialSnap.netProxyEnabled && initialSnap.netProxyHost.isNotBlank()) {
            runCatching {
                builder.proxy(
                    java.net.Proxy(
                        java.net.Proxy.Type.HTTP,
                        java.net.InetSocketAddress(initialSnap.netProxyHost, initialSnap.netProxyPort),
                    ),
                )
                AppLog.i("SovaApp", "Proxy ENABLED (HTTP) — ${initialSnap.netProxyHost}:${initialSnap.netProxyPort}")
            }.onFailure { e ->
                // Невалидный порт/хост не должен валить приложение — трафик идёт напрямую.
                AppLog.w("SovaApp", "Proxy setup failed — traffic goes direct: ${e.message}")
            }
        } else {
            AppLog.i("SovaApp", "Proxy disabled (netProxyEnabled=false или пустой хост)")
        }

        httpClient = builder
            // #WEB-ACCEPT-ENCODING (2026-10-26, ROOT CAUSE err=3 audio-WRITE):
            // ЗАМЕНА okhttp3.brotli.BrotliInterceptor на WebAcceptEncodingInterceptor.
            // BrotliInterceptor шлёт "br,gzip" (нет deflate, нет zstd, нет пробелов) —
            // это bot-fingerprint: VK WAF режет audio-WRITE (err=3 decoy), READ пропускает.
            // SPA шлёт "gzip, deflate, br, zstd" (HAR #53). WebAcceptEncodingInterceptor
            // шлёт "gzip, deflate, br" (zstd убран — нет декодера) и ВСЕГДА декодирует
            // gzip/deflate/br в ответе (BrotliInterceptor скипал если header уже есть).
            .addInterceptor(re.pinok.mods.network.WebAcceptEncodingInterceptor)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder2 = original.newBuilder()
                    // #ACCEPT-LANG-CONDITIONAL (16-OKHTTP-AUDIT): БЕЗУСЛОВНЫЙ overwrite
                    // 'ru' затирал мой 'ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7' для web-шлюза.
                    // Ставим 'ru' ТОЛЬКО если request не задал свой (как User-Agent выше).
                    .apply {
                        if (original.header("Accept-Language") == null) {
                            header("Accept-Language", "ru")
                        }
                    }
                // VK Android UA — только если запрос явно не задал свой
                // (WebTokenAuth задаёт Chrome UA для login.vk.com web-flow).
                if (original.header("User-Agent") == null) {
                    // #ADMIN-STATS-W47: web.api.vk.ru (static.vk.ru mini apps) ЖДЁТ браузерный UA.
                    val uaForHost = if (original.url.host == re.pinok.api.VKEndpoints.WEB_API_HOSTNAME)
                        re.pinok.api.VKEndpoints.WEB_BROWSER_UA else ua
                    builder2.header("User-Agent", uaForHost)
                }
                // #ADMIN-STATS-W47 (FIX-4): mini-app gateway требует Origin/Referer = static.vk.ru
                // (из stats.har). Ставим ВСЕГДА, независимо от UA.
                if (original.url.host == re.pinok.api.VKEndpoints.WEB_API_HOSTNAME) {
                    if (original.header("Origin") == null) builder2.header("Origin", re.pinok.api.VKEndpoints.WEB_ORIGIN)
                    if (original.header("Referer") == null) builder2.header("Referer", re.pinok.api.VKEndpoints.WEB_REFERER)
                }
                // #44: X-VK-Android-Client — для VK Android API/auth endpoints
                // (api.vk.com, oauth.vk.com, id.vk.com). На web-flow endpoints
                // (login.vk.com, m.vk.com) этот header выдаёт non-browser клиент
                // и ломает get_anonym_token (401 invalid_request, LayerAnonymTokenHandler).
                //
                // Task #Web-API: web.api.vk.ru — это мобильный WEB-шлюз m.vk.ru.
                // X-VK-Android-Client там тоже не нужен (VK может классифицировать
                // запрос как non-browser и отказать). Header опускается автоматически.
                val host = original.url.host
                val isWebFlowHost = host == "login.vk.com" ||
                    host == "m.vk.com" ||
                    host == "new.vk.com" ||
                    host == re.pinok.api.VKEndpoints.WEB_API_HOSTNAME
                if (!isWebFlowHost &&
                    original.header("X-VK-Android-Client") == null
                ) {
                    builder2.header("X-VK-Android-Client", "new")
                }
                // #FENRIR-ANDROID-HEADERS (2026-10-27, аудит FENRIR-DEEP-AUDIT):
                // Fenrir-for-VK шлёт 8 Android-app headers на api.vk.ru/api.vk.com
                // для ВСЕХ method-вызовов. VK WAF fingerprint'ит audio-WRITE по ним —
                // без них возвращает err=3 «Unknown method passed» (decoy, даже если
                // метод существует). READ менее strict и работает без них.
                // Headers: Client-Agent, X-Get-Processing-Time, from, net, os, app, v, b.
                // Источник: /tmp/fenrir HttpLoggerAndParser.kt:112-134, v=5.186, b=15271
                // (статичные версии VK Android App 8.15-15271).
                val isApiVkHost = host == "api.vk.ru" || host == "api.vk.com"
                if (isApiVkHost) {
                    if (original.header("Client-Agent") == null) builder2.header("Client-Agent", "cv=1")
                    if (original.header("X-Get-Processing-Time") == null) builder2.header("X-Get-Processing-Time", "1")
                    if (original.header("from") == null) builder2.header("from", "mobile")
                    if (original.header("net") == null) builder2.header("net", "okhttp")
                    if (original.header("os") == null) builder2.header("os", "android")
                    if (original.header("app") == null) builder2.header("app", "vk")
                    if (original.header("v") == null) builder2.header("v", "5.186")
                    if (original.header("b") == null) builder2.header("b", "15271")
                    if (original.header("Cache-Control") == null) {
                        builder2.cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
                    }
                }
                chain.proceed(builder2.build())
            }
            // #29: 3 сетевые настройки теперь реально работают (раньше были UI-only).
            .addInterceptor(NetworkInterceptors.AwayBypassInterceptor(prefs))
            .addInterceptor(NetworkInterceptors.AdBlockInterceptor(prefs))
            // Fix #176: StaleConnectionInterceptor — добавляет Connection: close
            // в течение 10 сек после switch'а сети. Должен быть ДО NetworkRetry
            // чтобы retry'и тоже шли с Connection: close (не переиспользовали
            // stale connections из pool'а).
            .addInterceptor(NetworkInterceptors.StaleConnectionInterceptor())
            // Fix #45: retry на IOException при переключении WiFi↔Mobile.
            // Должен быть ПОСЛЕДНИМ application interceptor — работает с финальным
            // request после away-bypass/ad-block преобразований.
            .addInterceptor(NetworkInterceptors.NetworkRetryInterceptor())
            .build()

        // #MEDIA-NET (2026-12-21): изолированный клиент для медиа — свой
        // Dispatcher, на который НИКТО не зовёт cancelAll. Раньше все
        // медиа-датасорсы ходили через общий httpClient, и SovaApp при полной
        // потере сети (#NET-GRACE, onNetworkLost) делал
        // httpClient.dispatcher.cancelAll() — рвал HLS/MP4-трансферы плеера.
        // Интерсепторы API (AwayBypass/AdBlock/StaleConnection/NetworkRetry)
        // не нужны CDN-запросам: retryOnConnectionFailure(true) покрывает
        // stale-connections, Referer/Origin/UA задаются на уровне
        // OkHttpDataSource.Factory в местах использования.
        mediaHttpClient = OkHttpClient.Builder()
            // Свой Dispatcher явно: cancelAll у общего httpClient медиа не задевает.
            .dispatcher(okhttp3.Dispatcher())
            // VkCookieJar обязателен: VK CDN требует remixsid/remixstid для
            // приватных видео (P0.10 #VIDEO-CDN-COOKIES).
            .cookieJar(re.pinok.mods.network.VkCookieJar(exchangeStorage))
            // #NET-TIMEOUT (2026-12-22): адаптивный read-таймаут — Jacobson/Karels EWMA
            // (srtt + 4 * rttvar) по мотивам xgplayer dynamic-timeout.js (RFC 6298).
            // До первого сэмпла поведение НЕ меняется; minReadMs — фактический
            // readTimeout клиента ниже (readTimeout(30, SECONDS)), maxReadMs = 60с.
            // Ретраи не дублируются: при таймауте интерсептор перебрасывает исходное
            // исключение — повторные попытки остаются за grace-retry (#NET-GRACE)
            // и retryWithFreshUrl (VideoPlayerConfig.kt).
            .addInterceptor(AdaptiveReadTimeoutInterceptor(minReadMs = 30_000L))
            // Таймауты шире дефолта OkHttp — длинные HLS-сегменты на медленном мобайле.
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        // #IMAGE-FAST-LOAD: отдельный клиент для картинок (без ретраев, свой пул).
        // Не переиспользуем builder (он забит спец-хедерами и ретраями для API).
        imageHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
            .build()

        // 3. Exchange-token auth repository — phone+password+2FA flow, refresh, LongPoll.
        //    Initialized BEFORE VKApiClient so the API client can refresh tokens on error 5.
        exchangeAuthRepository = ExchangeAuthRepository(
            api = ExchangeAuthApi(httpClient = httpClient),
            storage = exchangeStorage,
            httpClient = httpClient,  // Web token refresh через remixsid (ensureFreshToken)
        )

        // 3b. VK API client (offline-aware) — wires to the auth repository for auto-refresh.
        //    NetworkObserver initialized first so VKApiClient can reuse it (C13).
        networkObserver = NetworkObserver(this)
        networkObserver.register()

        // #AUTO-OFFLINE-REMOVAL (W41): авто-офлайн (#38) убран, преф privacyOfflineMode
        // больше никем не пишется. Застрявший true из старых версий переживал
        // перезапуск и блокировал контент (репорт: «офлайн-режим который нельзя
        // выключить» после очистки кэша). Одноразовая тихая миграция при старте.
        keepAliveScope.launch {
            runCatching {
                if (prefs.data.first().privacyOfflineMode) {
                    prefs.setPrivacyOfflineMode(false)
                    AppLog.i("SovaApp", "#AUTO-OFFLINE-REMOVAL: stale privacyOfflineMode cleared")
                }
            }
        }

        // #NETWORK-RESILIENCE (2026-08-04): подключаем NetworkObserver к auth-repo
        // для offline-first входа (AuthState.OfflineWithCache) и offline-guard в
        // ensureFreshToken — не тратим retry-попытки когда сеть точно недоступна.
        exchangeAuthRepository.attachNetworkObserver(networkObserver)
        // #SESSION-WEB-MECHANISM (2026-09-24): app context для скрытого WebView
        // refresh (HiddenSessionRefresher) + разовая миграция: стираем legacy
        // пароль/копии cookies (Path 1.5/2.5 удалены — см. СЕССИЯ-ВЕБ-ПОРТ.md).
        exchangeAuthRepository.attachAppContext(this)
        exchangeStorage.wipeLegacySessionArtifacts()

        // #SESSION-COOKIES-BG-REFRESH (Hook #2 + Hook #3): фоновый sync session
        // cookies (remixsid + p + remixnsid) из CookieManager → storage.
        //
        // Проблема: backfillRemixsidFromCookieManager вызывается ТОЛЬКО в момент
        // логина. После логина VK ротейтит cookies (security events, web-навигация),
        // #SESSION-WEB-MECHANISM (2026-09-24): cookie-sync хуки (storage-копий больше
        // нет) и CookieRefreshWorker удалены. Остался ON_RESUME flush (#DOZE-COOKIE-FLUSH).
        setupCookieBackgroundRefresh()

        apiClient = VKApiClient(
            context = this,
            httpClient = httpClient,
            tokenStorage = tokenStorage,
            prefs = prefs,
            exchangeAuthRepository = exchangeAuthRepository,
            networkObserver = networkObserver,
        )
        // P3.3: FoldersRepository — клиентские папки диалогов (JSON в SovaPrefs).
        foldersRepository = re.pinok.data.local.FoldersRepository(prefs)
        // Fix #276: PinnedConversationsRepository — локальные закреплённые диалоги.
        pinnedConvsRepository = re.pinok.data.local.PinnedConversationsRepository(prefs)
        // Fix #356 #MSG-ARCHIVE: ArchivedConversationsRepository — локальный архив диалогов.
        archivedConvsRepository = re.pinok.data.local.ArchivedConversationsRepository(prefs)
        // Волна 40 #BOOKMARKS-TRACKS: локальные закладки треков (JSON в SovaPrefs).
        trackBookmarksRepository = re.pinok.data.local.TrackBookmarksRepository(prefs)

        // #CALLS: Queuev4Client — сигналинг звонков через queuev4.vk.ru.
        queuev4Client = Queuev4Client(httpClient = httpClient, apiClient = apiClient)
        // #CALLS: вторая подписка на events_queue<uid> — полные conversation params.
        eventsQueuev4Client = Queuev4Client(httpClient = httpClient, apiClient = apiClient)
        // #CALLS-INCOMING (2026-10-13): dedicated calls-очередь — реальный канал
        // входящих звонков в простое (LP 115/70), см. startCallSignaling().
        callsQueuev4Client = Queuev4Client(httpClient = httpClient, apiClient = apiClient)

        // 4. Media3 — downloaders + PlayerService.
        //    #39 C7: AudioStreamCache (zombie) удалён — стриминг-кэш не использовался
        //    (Fix #76 убрал CacheDataSource из-за короткоживущих AES-128 ключей HLS).
        //    Реальный офлайн-кэш = полные .ts/.mp4 файлы через TrackDownloadManager +
        //    VideoDownloadManager (auto-download при первом прослушивании/просмотре).
        TrackDownloadManager.init(this)
        VideoDownloadManager.init(this)
        // Fix #100: офлайн-кэш для ВИДЕО-историй (stories). Отдельный менеджер —
        // см. STORY_VIDEO_CACHE_PLAN.md. Init после VideoDownloadManager, т.к.
        // использует тот же VkUserAgent/OkHttp pattern.
        StoryVideoDownloadManager.init(this)
        // §37.12 #329: офлайн-кэш для VK Clips (коротких вертикальных видео).
        // Смоделирован по StoryVideoDownloadManager, но использует Video model
        // (Long videoId), TTL 7 дней, URL-refresh через videoGetClipById.
        // Init после StoryVideoDownloadManager — тот же pattern.
        ClipVideoDownloadManager.init(this)
        // #39 C2: persistent playback position (audio + video) — до PlayerConnection,
        // т.к. PlayerConnection.init использует его для restore/seek при playTrackList.
        re.pinok.media.PlaybackPositionStore.init(this)
        // #AUTH-WEBVIEW-STARVATION-V2: НЕ запускаем PlayerConnection в auth flow.
        // PlayerConnection.init() → connectController() → IPC bind к PlayerService →
        // PlayerService.onCreate() блокирует main thread на ~150-300мс (ExoPlayer +
        // MediaSession + AudioEffects). В это время Chromium в VkAuthWebViewScreenV2
        // пытается поднять рендерер → IPC handshake cr_ChildProcessConn таймаутится →
        // onPageStarted NEVER fires → m.vk.ru не грузится (белый экран).
        //
        // Fix #AUTH-WEBVIEW-STARVATION (MainActivity.kt:1272) skip'ит только
        // notifyResumed, но НЕ init. init вызывается ЗДЕСЬ ВСЕГДА — даже в auth flow.
        // Этот guard закрывает дыру: если токена нет (auth flow), PlayerService НЕ
        // запускается, main thread свободен для Chromium.
        //
        // После успешного auth (token сохранён) — MainActivity.onResume вызовет
        // PlayerConnection.init(this) через notifyResumed→init path (init идемпотентен,
        // повторный вызов безопасен). См. PlayerConnection.init: `if (initialized) return`.
        if (tokenStorage.hasValidToken()) {
            PlayerConnection.init(this)
        } else {
            AppLog.i("SovaApp", "skip PlayerConnection.init — no token (auth flow), #AUTH-WEBVIEW-STARVATION-V2")
        }
        // Волна 31 #AUDIO-BG-PAGER: app-level фоновая пагинация «Моя музыка».
        // Старт при старте приложения если есть валидная сессия (цикл живёт
        // в appScope — переживает уход с экрана музыки); в auth flow старт
        // отложен — MusicScreen при входе вызовет ensureStarted лениво
        // (идемпотентно). Прогресс персистится в SovaPrefs
        // (my_music_paged_offset) — после смерти процесса продолжается.
        if (tokenStorage.hasValidToken()) {
            try {
                re.pinok.data.audio.AudioLibraryPager.get().ensureStarted()
            } catch (e: Exception) {
                AppLog.w("SovaApp", "#AUDIO-BG-PAGER: ensureStarted failed: ${e.message}")
            }
        }
        // Этап 4 EQUALIZER_INTEGRATION_PLAN.md: загрузка кастомных пресетов
        // эквалайзера из JSON-файла (filesDir/equalizer/custom_presets.json).
        // Singleton store, lazy-load через ensureLoaded(), но вызываем явно в
        // onCreate чтобы первый open EqualizerScreen не тормозил на чтение файла.
        re.pinok.media.CustomPresetStore.load()

        // 4b. Async: применим пользовательский путь загрузки музыки из prefs.
        //     DataStore загружается асинхронно — не можем ждать в onCreate().
        //     #39 C7: cacheSizeMb/cacheCustomPath больше не реконфигурируют кэш
        //     (AudioStreamCache удалён). Prefs остаются для обратной совместимости,
        //     но не используются. Путь загрузки музыки (musicDownloadPath) пока тоже
        //     не применяется — TrackDownloadManager пишет в filesDir/downloads/music.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val snap = prefs.data.first()
                AppLog.i("SovaApp", "Prefs loaded: musicPath=${snap.musicDownloadPath}, adBlock=${snap.netAdBlock}")
                // Fix #100: применяем лимит кэша stories из prefs (default 200 МБ).
                // evictExpired уже отработал в init, здесь — LRU по размеру.
                StoryVideoDownloadManager.enforceCacheLimit(snap.storyCacheLimitMb)
                // §37.12 #329: применяем лимит кэша clips из prefs. Пока отдельного
                // prefs-ключа clipCacheLimitMb нет — переиспользуем storyCacheLimitMb
                // (RESEARCH-1 рекомендует отдельный pref=300 МБ в будущей итерации).
                ClipVideoDownloadManager.enforceCacheLimit(snap.storyCacheLimitMb)
                // Fix #110: применяем autoCacheAudio к PlayerConnection (initial).
                PlayerConnection.autoCacheAudio = snap.autoCacheAudio

                // #SETTINGS-FIX (P1-2, аудит настроек ⚠️2/⚠️3): пути скачивания переживают
                // рестарт. TrackDownloadManager.init/VideoDownloadManager.init (выше,
                // синхронно) хардкодят filesDir; reconfigurePath вызывался ТОЛЬКО из
                // SettingsScreen при смене пути — после перезапуска загрузки шли во
                // внутреннюю папку, а UI показывал сохранённый кастомный путь.
                // Применяем сохранённые пути при старте (корутина на Dispatchers.IO —
                // reconfigurePath переносит файлы, на main нельзя).
                // Музыка: дефолт SovaPrefs «/Music/PinoK/» НЕ применяем — иначе дефолтным
                // пользователям внутренний filesDir-режим неожиданно сменится на external
                // (поведенческое изменение вне фикс-семантики). Видео: дефолт —
                // «/Movies/PinoK/» (системная папка Movies/подпапка PinoK) — применяется
                // при старте, reconfigurePath переносит существующие файлы.
                if (snap.musicDownloadPath.isNotBlank() &&
                    snap.musicDownloadPath != "/Music/PinoK/" // дефолт SovaPrefs MUSIC_DOWNLOAD_PATH
                ) {
                    runCatching { TrackDownloadManager.reconfigurePath(snap.musicDownloadPath) }
                        .onFailure { e -> AppLog.w("SovaApp", "music path reconfigure failed: ${e.message}") }
                    AppLog.i("SovaApp", "Saved music download path applied: ${snap.musicDownloadPath}")
                }
                if (snap.videoDownloadPath.isNotBlank()) {
                    runCatching { VideoDownloadManager.reconfigurePath(snap.videoDownloadPath) }
                        .onFailure { e -> AppLog.w("SovaApp", "video path reconfigure failed: ${e.message}") }
                    AppLog.i("SovaApp", "Saved video download path applied: ${snap.videoDownloadPath}")
                }
                // DL-EXTERNAL-ONLY: stories + clips — применяем сохранённый путь при старте.
                if (snap.storyVideoDownloadPath.isNotBlank()) {
                    runCatching { StoryVideoDownloadManager.reconfigurePath(snap.storyVideoDownloadPath) }
                        .onFailure { e -> AppLog.w("SovaApp", "story video path reconfigure failed: ${e.message}") }
                    AppLog.i("SovaApp", "Saved story video download path applied: ${snap.storyVideoDownloadPath}")
                }
                if (snap.clipDownloadPath.isNotBlank()) {
                    runCatching { ClipVideoDownloadManager.reconfigurePath(snap.clipDownloadPath) }
                        .onFailure { e -> AppLog.w("SovaApp", "clip path reconfigure failed: ${e.message}") }
                    AppLog.i("SovaApp", "Saved clip download path applied: ${snap.clipDownloadPath}")
                }
            } catch (e: Exception) {
                AppLog.w("SovaApp", "Failed to load prefs", e)
            }
        }

        // Fix #110: runtime-подписка на autoCacheAudio — обновляется немедленно
        // при переключении в настройках, без перезапуска приложения.
        // Fix #189: та же подписка обновляет AuthDomainsConfig.snapshot —
        // когда пользователь меняет домены в шестерёнке на LandingScreen,
        // snapshot обновляется за ~10-50мс, и следующий auth flow использует
        // новые домены.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // #NOTIFY (волна 31-f): локальный курсор для крошки смены режима
            // уведомлений. Первое значение — стартовый режим (без лога «смена»).
            var lastNotifyMode: Int? = null
            prefs.data.collect { snap ->
                PlayerConnection.autoCacheAudio = snap.autoCacheAudio
                re.pinok.auth.exchange.AuthDomainsConfig.update(snap)
                prefsSnapshot = snap   // Fix #336: keep synchronous cache fresh
                // #NOTIFY (волна 31-f): крошка смены режима уведомлений
                // (Настройки → Уведомления / закреплённая панель ленты).
                val prevMode = lastNotifyMode
                if (prevMode != null && prevMode != snap.notifyMode) {
                    AppLog.i("SovaApp", "#NOTIFY mode changed: " +
                        "${notifyModeName(prevMode)} → ${notifyModeName(snap.notifyMode)}")
                }
                lastNotifyMode = snap.notifyMode
            }
        }

        // 4c. LongPoll — real-time messages.
        //     LongPoll слушает isOnlineFlow и прерывает poll при потере,
        //     немедленно переподключается при восстановлении.
        //     Также очищает connectionPool при onLost (stale TCP на мёртвом интерфейсе).
        //     §43 #NET-SWITCH-DELAY: передаём tokenInvalidationTicks + isTokenValid —
        //     LongPollClient делает паузу при инвалидации токена (error 5/1117 после
        //     switch Wi-Fi↔Mobile), проверяет isTokenValid каждые 2с для раннего
        //     выхода когда AuthActivity завершит silent re-login.
        longPollClient = LongPollClient(
            httpClient = httpClient,
            apiClient = apiClient,
            networkObserver = networkObserver,
            prefs = prefs,
            tokenInvalidationTicks = tokenInvalidationTicks,
            isTokenValid = { tokenStorage.hasValidToken() },
        )

        // #EVENTHUB: WebSocket-канал мгновенных событий (wss://eh.vk.ru).
        // UA реального VK Android-клиента — как у LongPoll/media-загрузок.
        eventHubClient = EventHubWebSocketClient(
            httpClient = httpClient,
            apiClient = apiClient,
            userAgent = VkUserAgent.get(this),
        )

        // #32: MessageNotifier — системные уведомления о новых сообщениях.
        //    Подписывается на longPollClient.events в отдельной корутине,
        //    показывает Notification при LongPollEvent.NewMessage.
        re.pinok.realtime.MessageNotifier.init(this)
        startMessageNotifier()

        // §42 #PUSH-NOTIFICATIONS: VkNotificationsNotifier + NotificationsPoller.
        //    Poller подписывается на LongPoll code 114 (NotificationsCountChanged)
        //    и периодически опрашивает notifications.getRedesign.
        //    Показывает system notifications для лайков/комментариев/репостов/
        //    ответов/подписок/упоминаний/подарков/записей на стене.
        //    Deep-link → MainActivity → SovaNavHost навигация на место события.
        re.pinok.realtime.VkNotificationsNotifier.init(this)
        notificationsPoller = re.pinok.realtime.NotificationsPoller(this, apiClient, prefs)
        startNotificationsPoller()

        // #COMMUNITY-POSTS: push-уведомления о новых постах сообществ.
        //    Channel `community_posts` (IMPORTANCE_DEFAULT — тише диалогового
        //    канала "messages" IMPORTANCE_HIGH). Poller опрашивает
        //    newsfeed.get(filters="post"), пушит каждый новый пост сообщества.
        re.pinok.realtime.CommunityPostsPoller.initChannel(this)
        communityPostsPoller = re.pinok.realtime.CommunityPostsPoller(this, apiClient, prefs)
        startCommunityPostsPoller()

        // #CALLS: глобальный слушатель queuev4 — LP 115 (входящий звонок).
        //    Подписывается на queuev4Client.events; при LP 115/INCOMING_CALL
        //    логирует payload (conversation params) и показывает уведомление.
        //    Полный ответ на входящий (WebSocket signaling + vchat API) — TODO.
        createCallNotificationChannel()
        startCallNotifier()

        // §49.5.1 #SAFETY-NET-ALERTS (2026-08-04): SecurityAlertsPoller.
        //    Poller каждые 10 мин (safetyNetPollIntervalMin) опрашивает
        //    accountPersonal.getSecurityAlerts и показывает heads-up
        //    notification при подозрительном входе (новое устройство/город).
        //    Channel: vk_security_alerts (IMPORTANCE_HIGH, bypassDnd).
        //    Deep-link → MainActivity → (TODO: DevicesScreen, Sprint VK-ID-1).
        securityAlertsPoller = re.pinok.realtime.SecurityAlertsPoller(this, apiClient, prefs)
        startSecurityAlertsPoller()

        // #32: UnreadMessagesCounter — счётчик непрочитанных для badge на иконке.
        re.pinok.realtime.UnreadMessagesCounter.init(this)

        // §37.12 Phase 7: ClipsCounter — счётчик новых clips от подписок.
        // badge на пункте «Клипы» в боковой панели. Polling каждые 5 минут.
        re.pinok.realtime.ClipsCounter.start(this)

        // Fix #45: Единый network watcher — обрабатывает переключение WiFi↔Mobile
        // для ВСЕХ компонентов, а не только LongPoll (как было раньше).
        registerGlobalNetworkWatcher()

        // 6. Sprint 1, P0-3 (#76): Captcha handler. UI-диалог подписывается на
        //    captchaHandler.challenge, VKApiClient.callInternal вызывает solve()
        //    при error 14 — запрос блокируется до ввода пользователя.
        captchaHandler = UiCaptchaHandler()
        apiClient.captchaHandler = captchaHandler

        AppLog.i("SovaApp", "SovaApp initialized: okHttp=$httpClient, api=${apiClient.javaClass.simpleName}")

        // S7-4: Start proactive session keep-alive
        startKeepAlive()
    }

    /**
     * #NOTIFY (волна 31-f): человекочитаемое имя режима уведомлений
     * для крошек старта нотифаера/смены режима (константы — Fix #390
     * #NOTIFY-MODES, SovaPrefs companion).
     */
    private fun notifyModeName(mode: Int): String = when (mode) {
        SovaPrefs.NOTIFY_MODE_MESSAGES_ONLY -> "MESSAGES_ONLY"
        SovaPrefs.NOTIFY_MODE_ALL -> "ALL"
        SovaPrefs.NOTIFY_MODE_COMMUNITIES_ONLY -> "COMMUNITIES_ONLY"
        SovaPrefs.NOTIFY_MODE_SILENT -> "SILENT"
        else -> "UNKNOWN($mode)"
    }

    /**
     * #32: Запускает корутину которая подписывается на LongPoll events и
     * показывает системное уведомление при входящем сообщении.
     *
     * P0.2: резолвит имя чата через [VKApiClient.messagesGetConversationsById]
     * (с кешированием в [MessageNotifier] activeNotifications) и инкрементирует
     * unreadCount для каждого нового сообщения в уже уведомлённом диалоге.
     */
    private fun startMessageNotifier() {
        keepAliveScope.launch {
            // #NOTIFY (волна 31-f): крошка старта нотифаера с АКТИВНЫМ режимом
            // (Fix #390 #NOTIFY-MODES: режим читается из снапшота, до первой
            // итерации collect — одна строка на процесс, не на каждое событие).
            // Чтение guarded (runCatching → getOrNull + явная null-проверка):
            // отказ DataStore не должен убивать нотифаер-корутину.
            val startSnap = runCatching { prefs.data.first() }.getOrNull()
            if (startSnap != null) {
                AppLog.i("SovaApp", "#NOTIFY notifier started: mode=${notifyModeName(startSnap.notifyMode)}")
            } else {
                AppLog.w("SovaApp", "#NOTIFY notifier started: mode read failed (prefs first() threw)")
            }
            longPollClient.events.collect { event ->
                if (event is re.pinok.realtime.LongPollEvent.NewMessage) {
                    try {
                        // Пропускаем исходящие сообщения (флаг 2 = outbox в VK LongPoll)
                        if (event.flags and 2 != 0) return@collect

                        // #EVENTHUB: то же сообщение может прийти и по EventHub (мгновенно),
                        // и по LongPoll — повтор в окне 5с не нотифицируем (дедуп уведомлений).
                        if (re.pinok.realtime.EventDedup.isDuplicate(event.peerId, event.messageId)) {
                            AppLog.d("SovaApp", "notifier: dup (EventHub/LongPoll) skipped peer=${event.peerId}")
                            return@collect
                        }

                        // Fix #390 #NOTIFY-MODES: режим уведомлений (Настройки →
                        // Уведомления → «Режимы уведомлений», либо закреплённая
                        // кнопка в правой панели ленты). Читаем АКТУАЛЬНЫЙ snapshot
                        // на каждое событие (DataStore кэширует в памяти — чтение
                        // дешёвое; смена режима применяется без перезапуска).
                        val snap = prefs.data.first()
                        val mode = snap.notifyMode

                        // P3 #NOTIFY-PUSH-GATE (волна 56-f): согласуем глобальный
                        // pushEnabled с пайплайном сообщений. PushEnabled — client-side
                        // master toggle (Настройки → Уведомления → «Включить push»).
                        // Poller уже паузится при pushEnabled=false (#NOTIFY-POLLER);
                        // здесь НЕ выпускаем notification сообщения, но остальную
                        // логику (входящее в открытый чат, счётчики) не трогаем.
                        if (!snap.pushEnabled) {
                            AppLog.d("SovaApp", "#NOTIFY pushEnabled=false: skip message notification peer=${event.peerId}")
                            return@collect
                        }

                        // Fix #390 #NOTIFY-MODES: сообщество = fromId<0 (сообщение
                        // отправлено от имени группы) или peerId<0 (канал/диалог
                        // сообщества). 1-1 диалоги и юзер-чаты — peerId>=2e9 положительный.
                        val fromIdVal = event.fromId
                        val isCommunity = (fromIdVal != null && fromIdVal < 0) || event.peerId < 0

                        // Fix #390 #NOTIFY-MODES: скрытие (НЕ показывать вовсе) —
                        // режимы 0 (MESSAGES_ONLY) и 2 (COMMUNITIES_ONLY) глушат
                        // «чужой» класс отправителей; 3 (SILENT) глушит сообщества.
                        // Режим 1 (ALL) — прежнее поведение, ничего не скипается.
                        val suppressLog = "Fix #390 #NOTIFY-MODES: suppressed (mode=$mode isCommunity=$isCommunity) peer=${event.peerId}"
                        if (mode == SovaPrefs.NOTIFY_MODE_MESSAGES_ONLY && isCommunity) {
                            AppLog.d("SovaApp", suppressLog)
                            return@collect
                        }
                        if (mode == SovaPrefs.NOTIFY_MODE_COMMUNITIES_ONLY && !isCommunity) {
                            AppLog.d("SovaApp", suppressLog)
                            return@collect
                        }
                        if (mode == SovaPrefs.NOTIFY_MODE_SILENT && isCommunity) {
                            AppLog.d("SovaApp", suppressLog)
                            return@collect
                        }

                        // Fix #390 #NOTIFY-MODES: выбор канала по режиму + типу
                        // отправителя + настройкам звука/вибрации сообществ.
                        // Канал определяет heads-up/звук/вибрацию на уровне системы
                        // (см. MessageNotifier.init); prefs внутрь нотифаера не тянем.
                        //
                        // #MSG-PRIORITY: личные DM с messagesHighPriority → приоритетный
                        // канал (setBypassDnd). Сообщества и Тихий режим (mode 3) этот
                        // флаг НЕ трогают — mode 3 остаётся авторитетным «беззвучным»
                        // выбором юзера, сообщества имеют свои каналы ниже.
                        val dmHighPriority = !isCommunity && snap.messagesHighPriority

                        val pushChannelId = when {
                            // Тихий режим: сообщения всплывают, но беззвучно.
                            mode == SovaPrefs.NOTIFY_MODE_SILENT &&
                                !isCommunity -> re.pinok.realtime.MessageNotifier.CHANNEL_MESSAGES_SILENT
                            // Сообщества (режимы 1 и 2): звук/вибрация по настройкам
                            // notifyCommunitiesSound/Vibration (звук+вибрация / без
                            // вибрации / полностью тихо).
                            isCommunity && !snap.notifyCommunitiesSound ->
                                re.pinok.realtime.MessageNotifier.CHANNEL_COMMUNITIES_SILENT
                            isCommunity && !snap.notifyCommunitiesVibration ->
                                re.pinok.realtime.MessageNotifier.CHANNEL_COMMUNITIES_NOVIB
                            isCommunity -> re.pinok.realtime.MessageNotifier.CHANNEL_COMMUNITIES
                            // Сообщения (режимы 0 и 1): прежний канал со звуком, либо
                            // #MSG-PRIORITY messages_priority (bypassDnd) когда включена
                            // настройка messagesHighPriority.
                            else -> if (dmHighPriority)
                                re.pinok.realtime.MessageNotifier.CHANNEL_MESSAGES_PRIORITY
                                else re.pinok.realtime.MessageNotifier.CHANNEL_MESSAGES
                        }

                        // P0.2 #QUIET-MSGS + P0.3 #SERVER-DND: тихое окно (22:00→08:00
                        // по prefs) и server-side DND (account.startSilentMode)
                        // должны подавлять звук для прямых сообщений тоже — раньше
                        // isInQuietHours проверялся только в VkNotificationsNotifier
                        // (community/news), а MessageNotifier показывал со звуком.
                        //
                        // Подход: НЕ подавляем полностью (пользователь всё равно видит
                        // сообщение в шторке) — переопределяем channelId на *_silent,
                        // который IMPORTANCE_HIGH (heads-up остаётся) но без звука и
                        // вибрации. См. MessageNotifier.init: CHANNEL_MESSAGES_SILENT
                        // и CHANNEL_COMMUNITIES_SILENT.
                        //
                        // Тот же механизм работает для server DND: VK перестаёт слать
                        // FCM (которые PinoK не использует), но PinoK'у об этом известно
                        // через silentUntil (кэш из account.getSilentModeStatus,
                        // обновляется NotificationsPoller каждые ~2 мин).
                        val nowSec = System.currentTimeMillis() / 1000L
                        val inQuietHours = snap.pushQuietHoursEnabled &&
                            re.pinok.realtime.VkNotificationsNotifier.isInQuietHours(snap)
                        val inServerDnd = snap.silentUntil > 0L && snap.silentUntil > nowSec
                        // #MSG-PRIORITY: для личных DM с messagesHighPriority НЕ применяем
                        // quiet-hours/server-DND silent-downgrade — приоритетный канал
                        // messages_priority обходит DND по дизайну (setBypassDnd=true),
                        // поэтому сообщения всегда всплывают со звуком. Сообщества и обычные
                        // сообщения (флаг выключен) продолжают сапрессаться как раньше.
                        val suppressSound = (inQuietHours || inServerDnd) && !dmHighPriority
                        val effectiveChannelId = if (suppressSound) {
                            val reason = if (inQuietHours) "quiet_hours" else "server_dnd"
                            AppLog.d("SovaApp",
                                "startMessageNotifier: sound suppressed ($reason) " +
                                    "peer=${event.peerId} quietEnabled=${snap.pushQuietHoursEnabled} " +
                                    "silentUntil=${snap.silentUntil} now=$nowSec " +
                                    "isCommunity=$isCommunity mode=$mode " +
                                    "dmHighPriority=$dmHighPriority")
                            if (isCommunity) re.pinok.realtime.MessageNotifier.CHANNEL_COMMUNITIES_SILENT
                            else re.pinok.realtime.MessageNotifier.CHANNEL_MESSAGES_SILENT
                        } else {
                            // #MSG-PRIORITY: dmHighPriority → остаётся на messages_priority
                            // даже в quiet-hours/server-DND (bypassDnd); иначе — выбранный
                            // выше pushChannelId.
                            if (dmHighPriority && (inQuietHours || inServerDnd)) {
                                AppLog.d("SovaApp",
                                    "startMessageNotifier: #MSG-PRIORITY bypass " +
                                        "(dmHighPriority=true) — keep messages_priority " +
                                        "peer=${event.peerId}")
                            }
                            pushChannelId
                        }

                        // Fix #135 (2026-XX): РАНЬШЕ было:
                        //   val text = if (event.text.isBlank()) "Вложение" else event.text
                        // Это означало: для сообщения со стикером/фото/голосовым
                        // (где LongPoll отдаёт пустой text) пуш показывал «Вложение» —
                        // без указания КАКОЕ именно. Пользователь жаловался: «в пушах
                        // содержимое не отображается».
                        //
                        // Теперь LongPollClient.handleNewMessage парсит extra JSON
                        // (Fix #134) и отдаёт attachType + fwdCount + replyMessagePreview
                        // + action/actionText. По ним строим осмысленное описание.
                        val text = describeMessageForPush(event)

                        // P0.2: резолвим имя чата. Сначала пробуем кеш activeNotifications,
                        // потом — async lookup через messagesGetConversationsById.
                        // Если lookup упал — fallback на «Новое сообщение».
                        val cached = re.pinok.realtime.MessageNotifier
                            .getActiveNotification(event.peerId)
                        val title: String
                        val unread: Int
                        // Fix #285: mute-стейт диалога. Если уже есть cached-запись —
                        // берём cached.muted (обновляется через MessageNotifier.setMuted
                        // при toggle в MessagesScreen). Иначе — lookup через
                        // messagesGetConversationsById → chat.pushSettings.isMuted().
                        val muted: Boolean
                        if (cached != null) {
                            title = cached.title
                            unread = cached.unreadCount + 1
                            muted = cached.muted
                        } else {
                            // Async lookup — может занять 200-500мс, но это OK для notification.
                            val chats = try {
                                apiClient.messagesGetConversationsById(listOf(event.peerId))
                            } catch (e: Exception) {
                                AppLog.w("SovaApp", "messagesGetConversationsById failed for notification: ${e.message}")
                                emptyList()
                            }
                            val chat = chats.firstOrNull()
                            title = chat?.peer?.title?.takeIf { it.isNotBlank() }
                                ?: "Новое сообщение"
                            // Используем server-side unread_count если доступен, иначе 1.
                            unread = chat?.unreadCount?.takeIf { it > 0 } ?: 1
                            muted = chat?.pushSettings?.isMuted() == true
                            // #IM-CHANNEL-FIX (56-b-5): дефолт-тишина КАНАЛОВ (peerId<0,
                            // can_write запрещён — Chat.isChannel). Раньше pushSettings
                            // канала из getConversationsById = null → «не muted» → пуш на
                            // КАЖДЫЙ пост. Семантика VK web (снапшот 55, футер «Включить
                            // уведомления»): канал молчит, пока юзер ЯВНО не включил пуш.
                            // Источники разрешения: (1) распарсенный флаг
                            // channelNotificationsEnabled (сейчас getConversationsById не
                            // отдаёт user_data → null, проверка задел на будущее);
                            // (2) кэш SovaPrefs channelNotifEnabledIds — пишут
                            // MessagesScreen после первичного merge (сервер отдал
                            // is_enabled=true) и тумблер футера канала.
                            // Диалоги сообществ (peerId<0, can_write разрешён) НЕ трогаем:
                            // у них работает обычный push_settings-механизм выше.
                            val channelChat = chat
                            if (channelChat != null && channelChat.isChannel &&
                                channelChat.channelNotificationsEnabled != true &&
                                !snap.channelNotifEnabledIds.contains(channelChat.peer.id)
                            ) {
                                AppLog.d("SovaApp",
                                    "#IM-CHANNEL-FIX: канал ${channelChat.peer.id} молчит " +
                                        "(уведомления не включены) — пуш подавлен")
                                return@collect
                            }
                        }

                        // Fix #137: для чатов (peerId >= 2_000_000_000) пытаемся
                        // добавить имя отправителя в title, если оно доступно из
                        // event.fromId. Это делает пуш более информативным:
                        // «Иван Иванов: Стикер» вместо «Название чата: Стикер».
                        // Для 1-1 диалогов (peerId < 2e9) имя отправителя = title,
                        // ничего не меняем.
                        val displayTitle = if (event.peerId >= 2_000_000_000L && event.fromId != null && event.fromId > 0) {
                            val senderName = try {
                                apiClient.usersGetByIds(listOf(event.fromId))[event.fromId]
                                    ?.let { "${it.firstName} ${it.lastName}".trim() }
                            } catch (e: Exception) { null }
                            if (!senderName.isNullOrBlank() && title != senderName) {
                                "$senderName → $title"
                            } else {
                                title
                            }
                        } else {
                            title
                        }

                        re.pinok.realtime.MessageNotifier.showNotification(
                            context = this@SovaApp,
                            peerId = event.peerId,
                            title = displayTitle,
                            text = text,
                            unreadCount = unread,
                            muted = muted,
                            // Fix #390 #NOTIFY-MODES: канал выбран по режиму
                            // уведомлений + типу отправителя (см. выше).
                            // P0.2/P0.3: если quiet hours или server DND активны —
                            // channelId уже переопределён на *_silent выше.
                            channelId = effectiveChannelId,
                        )
                    } catch (e: Exception) {
                        AppLog.w("SovaApp", "MessageNotifier event handling failed: ${e.message}")
                    }
                }
            }
        }
    }

    /**
     * P3.4 (DIAG-A2 §7): централизованная логика дедупликации incoming call events.
     *
     * Вызывается из `incomingCallMutex.withLock { ... }` в каждом из 4
     * коллекторов (LP 115 / queuev4 HAR / calls_queue HAR) и в
     * [handleQueuev4Incoming].
     *
     * Skip conditions (по приоритету):
     *  1. [pendingIncomingCallPayload] null/blank → process (первый event
     *     звонка).
     *  2. Same payload (current == new) → skip (dup того же event'а).
     *  3. Have real payload (current != "-1"), new is "-1"/null/blank marker
     *     → skip (real > marker; LP "-1" после calls_queue real не должен
     *     перезаписать pending).
     *  4. In dedup window (now - [lastIncomingCallProcessedAt] <
     *     [INCOMING_CALL_DEDUP_WINDOW_MS]), current is real, new is real and
     *     different → skip (2 канала прислали РАЗНЫЕ payload'ы ОДНОГО звонка;
     *     V2.1.6 dedup-аналог).
     *  5. Otherwise → process (placeholder "-1" → real upgrade, или новый
     *     звонок вне dedup-окна).
     *
     * ВАЖНО: НЕ skip'ает placeholder → real upgrade (current="-1", new=real)
     * — это нужно чтобы calls_queue HAR real convParams мог заменить LP "-1"
     * placeholder (V2.1.6 flow сохранён).
     *
     * @param newPayload новый payload из event ("-1" / null / blank / реальный
     *                   convParams).
     * @return true — skip event, false — process.
     */
    private fun shouldSkipIncomingCall(newPayload: String?): Boolean {
        val currentPayload = pendingIncomingCallPayload
        val now = System.currentTimeMillis()
        val inDedupWindow = now - lastIncomingCallProcessedAt < INCOMING_CALL_DEDUP_WINDOW_MS
        val newIsMarker = newPayload == null || newPayload == "-1" || newPayload.isBlank()
        return when {
            // 1) Первый event (current null/blank) — process.
            currentPayload.isNullOrBlank() -> false
            // 2) Same payload already processed — dup, skip.
            currentPayload == newPayload -> true
            // 3) Have real payload (current != "-1"), new is marker — skip (real > marker).
            currentPayload != "-1" && newIsMarker -> true
            // 4) In dedup window, both payloads real & different — skip
            //    (2 канала прислали РАЗНЫЕ payload'ы ОДНОГО звонка).
            inDedupWindow && currentPayload != "-1" && !newIsMarker && currentPayload != newPayload -> true
            // 5) Otherwise — process (placeholder "-1" → real upgrade, или
            //    новый звонок вне dedup-окна, или другой сценарий).
            else -> false
        }
    }

    /**
     * P3.4: отметить что incoming call обработан (обновить timestamp
     * [lastIncomingCallProcessedAt]). Вызывать ТОЛЬКО когда реально начали
     * обработку (после успешного [shouldSkipIncomingCall] == false), НЕ при
     * skip — иначе легитимный следующий звонок в течение 5с будет ложно
     * скипнут.
     */
    private fun markIncomingCallProcessed() {
        lastIncomingCallProcessedAt = System.currentTimeMillis()
    }

    /**
     * #CALLS: слушатель queuev4 — входящие звонки (LP 115).
     *
     * Подписывается на [Queuev4Client.events]. При LP 115 (INCOMING_CALL)
     * payload = строка conversation-params звонка (см. CallModels.QueueCredential).
     * Сейчас только логируем + показываем системное уведомление — полный
     * ответ на входящий (декомпрессия conversation params → WebSocket
     * signaling → WebRTC) реализуется отдельной задачей.
     */
    private fun startCallNotifier() {
        // #CALLS: входящие звонки приходят через messages LongPoll code 115
        // (подтверждено: LongPollClient «unknown event type=115 ev=[115,-1,-1]»).
        // Это основной канал. queuev4-канал оставлен как fallback.
        keepAliveScope.launch {
            longPollClient.events.collect { event ->
                // #SETTINGS-CALLS-TOGGLE (2026-10-14): kill-switch звонков — при
                // выключенном входящие звонки (LP 115) игнорируются полностью.
                // #CALLS-LOG-ENABLED (2026-10-14): логируем АКТУАЛЬНОЕ значение
                // prefsSnapshot.callsEnabled при каждом LP-событии — чтобы по логу
                // было видно, что тумблер реально включён/выключен и где решаем.
                val callsEnabledNow = prefsSnapshot?.callsEnabled
                val lpPayloadLen = if (event is re.pinok.realtime.LongPollEvent.IncomingCall) event.payload?.length ?: 0 else -1
                AppLog.i("SovaApp", "LP-event: type=${event.javaClass.simpleName} callsEnabled=$callsEnabledNow (payload.len=$lpPayloadLen)")
                if (callsEnabledNow != true) {
                    AppLog.i("SovaApp", "INCOMING-CALL-KILLSWITCH: LP-событие проигнорировано (callsEnabled=$callsEnabledNow) — включите тумблер «Звонки» в настройках")
                    return@collect
                }
                if (event is re.pinok.realtime.LongPollEvent.IncomingCall) {
                    try {
                        AppLog.i("SovaApp", "INCOMING_CALL (LP 115): payload.len=${event.payload?.length ?: 0}")
                        // P0.43-r8-V216-RESTORE: в V2.1.6 (последней рабочей версии) LP 115
                        // с payload="-1" НЕ пропускался — handleQueuev4Incoming тянул реальный
                        // caller_id через messagesGetCurrentCalls(), потом usersGetByIds для
                        // имени/фото. CallScreen получал conversation_params через
                        // vchat.getConversationParams. Отключение "-1" в P0.42 сломало входящие.
                        // #CALLS-NO-DOUBLE-CALLSCREEN: guard перезаписи — один звонок приходит
                        // ИЗ ТРЁХ коллекторов (LP 115 / queuev4 / events_queue); повторная
                        // запись того же payload перезапускала LaunchedEffect в SovaNavHost
                        // и пушила вторую копию CallScreen в backstack.
                        // P3.4 (DIAG-A2 §7): mutex + window-based dedup для сериализации
                        // обработки incoming call events из 4 коллекторов. Без mutex
                        // 2 коллектора могли race'ить pendingIncomingCallPayload (LP "-1"
                        // + calls_queue real convParams одного звонка) → двойная навигация
                        // на CallScreen или race в refreshIncomingCaller.
                        incomingCallMutex.withLock {
                            // P3.4: централизованный dedup-guard (skip conditions см. в
                            // shouldSkipIncomingCall). Заменяет старый guard
                            // `pendingIncomingCallPayload != event.payload`, который
                            // пропускал только ТОТ ЖЕ payload (не покрывал разные
                            // payload'ы одного звонка).
                            if (!shouldSkipIncomingCall(event.payload)) {
                                markIncomingCallProcessed()
                                // Сохраняем pending — MainActivity откроет CallScreen по тапу на уведомление.
                                // P0.43-r8: при payload="-1" (маркер без данных) передаём null в
                                // handleQueuev4Incoming — оно через messagesGetCurrentCalls вытянет
                                // реальный caller_id (как V2.1.6).
                                val realPayload = event.payload?.takeIf { it.isNotBlank() && it != "-1" }
                                if (realPayload != null) {
                                    pendingIncomingCallPayload = realPayload
                                } else if (pendingIncomingCallPayload.isNullOrBlank()) {
                                    pendingIncomingCallPayload = "-1"  // placeholder, handleQueuev4Incoming вытянет реальный
                                }
                                refreshIncomingCaller()
                                // #CALLS-COMMON-SIGNALING: поднимаем WS на ring сразу
                                // (поймать offer) — ТОЛЬКО при реальном payload (не "-1").
                                if (realPayload != null) ensureIncomingSignalingOnRing(realPayload)
                                showIncomingCallNotification()
                            } else {
                                AppLog.i("SovaApp", "P3.4: LP 115 incoming call SKIPPED by dedup (cur=${pendingIncomingCallPayload?.take(20)} new=${event.payload?.take(20)})")
                            }
                        }
                    } catch (e: Exception) {
                        AppLog.w("SovaApp", "startCallNotifier: ${e.message}")
                    }
                }
            }
        }
        keepAliveScope.launch {
            queuev4Client.events.collect { ev ->
                try {
                    // #SETTINGS-CALLS-TOGGLE (2026-10-14): kill-switch звонков.
                    // #CALLS-LOG-ENABLED (2026-10-14): логируем актуальное значение
                    // callsEnabled при каждом queuev4-событии (для диагностики входящих).
                    val callsEnabledNow = prefsSnapshot?.callsEnabled
                    AppLog.i("SovaApp", "queuev4-event: queueId=${ev.queueId} type=${ev.payload["type"]} callsEnabled=$callsEnabledNow")
                    if (callsEnabledNow != true) {
                        AppLog.i("SovaApp", "INCOMING-CALL-KILLSWITCH: queuev4-событие проигнорировано (callsEnabled=$callsEnabledNow)")
                        return@collect
                    }
                    if (ev.queueId == re.pinok.realtime.Queuev4Client.QUEUE_CALLS) {
                        // P0.42-CALLS-HAR: новый формат — type/incoming_call с conversation_params.
                        val type = ev.payload["type"] as? String
                        if (type == "incoming_call") {
                            val callId = ev.payload["call_id"] as? String ?: ""
                            val fromId = ev.payload["from_id"] as? Long ?: 0L
                            val convParams = ev.payload["conversation_params"] as? String ?: ""
                            val callerInfo = ev.payload["caller_info"] as? com.google.gson.JsonObject
                            AppLog.i("SovaApp", "INCOMING_CALL (queuev4 HAR): callId=$callId fromId=$fromId convParams.len=${convParams.length}")
                            // Сохраняем conversation_params как payload — CallScreen decode'ит их.
                            if (convParams.isNotBlank()) {
                                // P3.4 (DIAG-A2 §7): mutex + window-based dedup — сериализация
                                // с другими коллекторами (LP 115 / events_queue / calls_queue).
                                incomingCallMutex.withLock {
                                    if (!shouldSkipIncomingCall(convParams)) {
                                        markIncomingCallProcessed()
                                        pendingIncomingCallPayload = convParams
                                        pendingIncomingCallPeerId = fromId
                                        // Подтягиваем имя/фото из caller_info (если есть).
                                        if (callerInfo != null) {
                                            val firstName = callerInfo.get("first_name")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                            val lastName = callerInfo.get("last_name")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                            val photo = callerInfo.get("photo_400")?.takeIf { !it.isJsonNull }?.asString
                                            pendingIncomingCallTitle = "$firstName $lastName".trim().ifBlank { "Входящий звонок" }
                                            pendingIncomingCallPhoto = photo
                                        } else {
                                            refreshIncomingCaller()
                                        }
                                        // #CALLS-COMMON-SIGNALING: поднимаем WS на ring сразу.
                                        ensureIncomingSignalingOnRing(convParams)
                                        showIncomingCallNotification()
                                    } else {
                                        AppLog.i("SovaApp", "P3.4: queuev4 HAR incoming call SKIPPED by dedup (callId=$callId)")
                                    }
                                }
                            } else {
                                // Fallback: старый формат payload (строка).
                                val payload = ev.payload["payload"] as? String
                                AppLog.i("SovaApp", "INCOMING_CALL (queuev4 legacy): payload.len=${payload?.length ?: 0}")
                                handleQueuev4Incoming(payload)
                            }
                        } else if (type == "call_accepted") {
                            AppLog.i("SovaApp", "CALL_ACCEPTED (queuev4)")
                        } else if (type == "current_calls_update" || type == "call_history_updated") {
                            AppLog.d("SovaApp", "$type (queuev4)")
                        } else {
                            // Legacy: payload как строка.
                            val payload = ev.payload["payload"] as? String
                            if (!payload.isNullOrBlank()) {
                                AppLog.i("SovaApp", "INCOMING_CALL (queuev4 legacy): payload.len=${payload.length}")
                                handleQueuev4Incoming(payload)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.w("SovaApp", "startCallNotifier: ${e.message}")
                }
            }
        }
        // #CALLS: events_queue<uid> — полный payload входящего звонка (conversation params).
        keepAliveScope.launch {
            eventsQueuev4Client.events.collect { ev ->
                try {
                    // #SETTINGS-CALLS-TOGGLE (2026-10-14): kill-switch звонков.
                    // #CALLS-LOG-ENABLED (2026-10-14): логируем callsEnabled при событии.
                    val callsEnabledNow = prefsSnapshot?.callsEnabled
                    AppLog.i("SovaApp", "events_queue-event: queueId=${ev.queueId} callsEnabled=$callsEnabledNow")
                    if (callsEnabledNow != true) {
                        AppLog.i("SovaApp", "INCOMING-CALL-KILLSWITCH: events_queue-событие проигнорировано (callsEnabled=$callsEnabledNow)")
                        return@collect
                    }
                    val payload = ev.payload["payload"] as? String
                    if (ev.queueId == re.pinok.realtime.Queuev4Client.QUEUE_CALLS || !payload.isNullOrBlank()) {
                        AppLog.i("SovaApp", "INCOMING_CALL (events_queue): queue=${ev.queueId} payload.len=${payload?.length ?: 0}")
                        handleQueuev4Incoming(payload)
                    }
                } catch (e: Exception) {
                    AppLog.w("SovaApp", "eventsQueuev4 notifier: ${e.message}")
                }
            }
        }
        // #CALLS-INCOMING (2026-10-13): dedicated calls-очередь (callsQueuev4Client) —
        // реальный канал входящих звонков в простое (LP 115/70).
        // P0.42-CALLS-FIX: раньше читал ev.payload["payload"] (внутренний JSON
        // {"is_video":false} — НЕ conversation_params), поэтому звонок показывался
        // с пустым payload. Теперь использует тот же парсер нового формата, что и
        // queuev4Client.events.collect выше — type/call_id/from_id/conversation_params/caller_info.
        keepAliveScope.launch {
            callsQueuev4Client.events.collect { ev ->
                try {
                    // #SETTINGS-CALLS-TOGGLE (2026-10-14): kill-switch звонков.
                    // #CALLS-LOG-ENABLED (2026-10-14): логируем callsEnabled при событии.
                    val callsEnabledNow = prefsSnapshot?.callsEnabled
                    AppLog.i("SovaApp", "calls-queue-event: queueId=${ev.queueId} type=${ev.payload["type"]} callsEnabled=$callsEnabledNow")
                    if (callsEnabledNow != true) {
                        AppLog.i("SovaApp", "INCOMING-CALL-KILLSWITCH: calls-очередь-событие проигнорировано (callsEnabled=$callsEnabledNow)")
                        return@collect
                    }
                    if (ev.queueId == re.pinok.realtime.Queuev4Client.QUEUE_CALLS) {
                        val type = ev.payload["type"] as? String
                        if (type == "incoming_call") {
                            val callId = ev.payload["call_id"] as? String ?: ""
                            val fromId = ev.payload["from_id"] as? Long ?: 0L
                            val convParams = ev.payload["conversation_params"] as? String ?: ""
                            val callerInfo = ev.payload["caller_info"] as? com.google.gson.JsonObject
                            AppLog.i("SovaApp", "INCOMING_CALL (calls-очередь HAR): callId=$callId fromId=$fromId convParams.len=${convParams.length}")
                            if (convParams.isNotBlank()) {
                                // P3.4 (DIAG-A2 §7): mutex + window-based dedup — сериализация
                                // с другими коллекторами (LP 115 / queuev4 / events_queue).
                                incomingCallMutex.withLock {
                                    if (!shouldSkipIncomingCall(convParams)) {
                                        markIncomingCallProcessed()
                                        pendingIncomingCallPayload = convParams
                                        pendingIncomingCallPeerId = fromId
                                        if (callerInfo != null) {
                                            val firstName = callerInfo.get("first_name")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                            val lastName = callerInfo.get("last_name")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                            val photo = callerInfo.get("photo_400")?.takeIf { !it.isJsonNull }?.asString
                                            pendingIncomingCallTitle = "$firstName $lastName".trim().ifBlank { "Входящий звонок" }
                                            pendingIncomingCallPhoto = photo
                                        } else {
                                            refreshIncomingCaller()
                                        }
                                        // #CALLS-COMMON-SIGNALING: поднимаем WS на ring сразу.
                                        ensureIncomingSignalingOnRing(convParams)
                                        showIncomingCallNotification()
                                    } else {
                                        AppLog.i("SovaApp", "P3.4: calls-очередь HAR incoming call SKIPPED by dedup (callId=$callId)")
                                    }
                                }
                            } else {
                                // Fallback: старый формат payload как строка (LP 115 legacy).
                                val payload = ev.payload["payload"] as? String
                                handleQueuev4Incoming(payload)
                            }
                        } else if (type == "call_accepted") {
                            AppLog.i("SovaApp", "CALL_ACCEPTED (calls-очередь)")
                        } else if (type == "current_calls_update" || type == "call_history_updated") {
                            AppLog.d("SovaApp", "$type (calls-очередь)")
                        } else {
                            val payload = ev.payload["payload"] as? String
                            if (!payload.isNullOrBlank()) {
                                AppLog.i("SovaApp", "INCOMING_CALL (calls-очередь legacy): payload.len=${payload.length}")
                                handleQueuev4Incoming(payload)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.w("SovaApp", "callsQueuev4 notifier: ${e.message}")
                }
            }
        }
    }

    /**
     * #CALLS-INCOMING (2026-10-13): единый обработчик входящего из queuev4-calls
     * (queuev4Client / events_queue / dedicated callsQueuev4Client).
     *
     * payload — событие LP 115/70: либо строка conversation params (реальный payload
     * с tkn для WebSocket-сигналинга), либо "-1"/null (маркер без данных). При
     * "-1"/null полные атрибуты звонка (caller_id и т.п.) тянем через
     * messagesGetCurrentCalls() — не ждём полного payload из events_queue (может быть null).
     *
     * Устойчивость: если messagesGetCurrentCalls вернул пусто/0 (звонок уже снят/принят
     * на другом устройстве) — ложный входящий не показываем, только логируем.
     */
    private fun handleQueuev4Incoming(payload: String?) {
        keepAliveScope.launch {
            try {
                // P3.4 (DIAG-A2 §7): mutex для сериализации с другими коллекторами
                // и другими вызовами handleQueuev4Incoming (мульти-коллекторы
                // могут одновременно делегировать сюда — keepAliveScope
                // многопоточный). Mutex НЕ реентерабельный, но т.к. это отдельная
                // корутина (keepAliveScope.launch выше), коллектор, который вызвал
                // handleQueuev4Incoming, уже отпустил свой mutex (launch — async).
                // withContext(Dispatchers.IO) внутри withLock — ОК: mutex
                // привязан к корутине, не к потоку; другие корутины suspend'ят
                // на withLock пока ждут.
                incomingCallMutex.withLock {
                    // 1) Реальный payload (не "-1") — используем как есть (guard перезаписи).
                    val realPayload = payload?.takeIf { it != "-1" }
                    if (!realPayload.isNullOrBlank()) {
                        // P3.4: shouldSkipIncomingCall заменяет старый guard
                        // `pendingIncomingCallPayload == realPayload` (покрывает и
                        // window-based dedup, и "have real → skip new marker/dup").
                        if (shouldSkipIncomingCall(realPayload)) {
                            AppLog.i("SovaApp", "P3.4: handleQueuev4Incoming real payload SKIPPED by dedup (len=${realPayload.length})")
                            return@withLock
                        }
                        markIncomingCallProcessed()
                        pendingIncomingCallPayload = realPayload
                        refreshIncomingCaller()
                        // #CALLS-COMMON-SIGNALING: поднимаем WS на ring сразу.
                        ensureIncomingSignalingOnRing(realPayload)
                        showIncomingCallNotification()
                        return@withLock
                    }
                    // 2) payload == "-1"/null — маркер без данных: проверяем, есть ли реальный
                    //    входящий через messagesGetCurrentCalls (caller_id).
                    val callerId = withContext(Dispatchers.IO) {
                        apiClient.messagesGetCurrentCalls().firstOrNull()?.get("caller_id")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                    }
                    AppLog.i("SovaApp", "handleQueuev4Incoming(-1): callerId=$callerId")
                    if (callerId <= 0L) {
                        // Звонка на сервере нет (getCurrentCalls пусто/0) — не показываем ложный входящий.
                        AppLog.i("SovaApp", "handleQueuev4Incoming: getCurrentCalls пусто/0 — входящего нет, пропускаем")
                        return@withLock
                    }
                    // P3.4: dedup-проверка ПОСЛЕ подтверждения что звонок реальный
                    // (callerId > 0). Если skip — НЕ обновляем lastIncomingCallProcessedAt
                    // (другой коллектор уже его обновил), но caller_id всё равно
                    // запоминаем — он пригодится для refreshIncomingCaller если
                    // текущий pending = "-1" placeholder (имя/фото ещё не подтянулись).
                    if (shouldSkipIncomingCall(payload)) {
                        AppLog.i("SovaApp", "P3.4: handleQueuev4Incoming -1 SKIPPED by dedup (callerId=$callerId, cur=${pendingIncomingCallPayload?.take(20)})")
                        pendingIncomingCallPeerId = callerId
                        return@withLock
                    }
                    markIncomingCallProcessed()
                    pendingIncomingCallPeerId = callerId
                    // Placeholder "-1" — оверлей IncomingCallScreen и decline обрабатывают "-1"
                    // через HTTP-фолбэк (performIncomingDecline), пока реальный payload не пришёл
                    // (перезапишется реальным параметризованным payload выше по guard).
                    if (pendingIncomingCallPayload.isNullOrBlank()) {
                        pendingIncomingCallPayload = "-1"
                    }
                    refreshIncomingCaller()
                    // #CALLS-COMMON-SIGNALING: payload=null — метод сам дёрнет
                    // getCurrentCalls и получит conversation params через vchat.
                    ensureIncomingSignalingOnRing(null)
                    showIncomingCallNotification()
                }
            } catch (e: Exception) {
                AppLog.w("SovaApp", "handleQueuev4Incoming: ${e.message}")
            }
        }
    }

    /**
     * #CALLS: подтягиваем информацию о звонящем (caller_id → имя + фото).
     * Вызывается из startCallNotifier при входящем звонке (LP 115).
     * messagesGetCurrentCalls().first() → caller_id → usersGetByIds → title/photo.
     * При ошибке оставляем заглушку «Входящий звонок».
     */
    private fun refreshIncomingCaller() {
        keepAliveScope.launch {
            try {
                val callerId = withContext(Dispatchers.IO) {
                    apiClient.messagesGetCurrentCalls().firstOrNull()?.get("caller_id")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                }
                // #CALLS-NAME-FIX (2026-08-29): раньше отказ был невидим (молча return)
                // — в логе 22:29 имя/аватар остались заглушкой без единой подсказки почему.
                AppLog.i("SovaApp", "refreshIncomingCaller: callerId=$callerId")
                if (callerId <= 0L) {
                    pendingIncomingCallPeerId = callerId
                    return@launch
                }
                pendingIncomingCallPeerId = callerId
                val profile = withContext(Dispatchers.IO) {
                    apiClient.usersGetByIds(listOf(callerId))[callerId]
                }
                AppLog.i("SovaApp", "refreshIncomingCaller: profile=${if (profile != null) "OK" else "нет"}")
                if (profile != null) {
                    val name = (profile.firstName + " " + profile.lastName).trim()
                    pendingIncomingCallTitle = name.take(40).ifBlank { "Входящий звонок" }
                    pendingIncomingCallPhoto = profile.photo100
                    // #CALLS-FIX (2026-08-27): имя подтянулось — обновляем уведомление,
                    // чтобы в шторке было «Иван Иванов», а не «Кто-то звонит вам в VK».
                    showIncomingCallNotification()
                }
            } catch (e: Exception) {
                AppLog.w("SovaApp", "refreshIncomingCaller: ${e.message}")
            }
        }
    }

    /**
     * #CALLS: автоподключение queuev4 (входящие звонки).
     *
     * Вызывается при старте приложения (когда есть валидный токен) —
     * параллельно с LongPoll. Получает queue-credential через
     * [VKApiClient.queueSubscribe] (queue.subscribe с SAT/web-токеном) и
     * запускает long-poll на queuev4.vk.ru — ловим LP 115 (входящий звонок).
     *
     * Если credential уже задан вручную (SovaPrefs callsQueueKey/Ts) — используем его.
     */
    fun startCallSignaling() {
        // #CALLS-DEDICATED-QUEUE-RESTORE (2026-10-14): подписка на входящие звонки.
        // РЕАЛЬНЫЙ канал входящих — dedicated calls-очередь (calls_<uid>_7879029_1,
        // см. callDedicatedCallsQueueStart ниже) — восстановлен как v1.9.8.
        //
        // Прежний P0.43-CALLS-FIX ошибочно утверждал, что incoming_call приходят через
        // IM-очередь (onlfriends_<uid>,accountcounters_<uid>) и удалял calls-очередь.
        // Это опровергнуто живым логом: queuev4/multiaccount/events дают только
        // online/im/counters (parseCallEvents: entity_types=[online/null]), а входящий
        // звонок не доходит. IM/multiaccount/events-очереди остаются для счётчиков/
        // онлайн (блоки 3-4 ниже), callsQueuev4Client — только за calls-очередью.
        if (queuev4Client.isRunning()) return
        keepAliveScope.launch {
            try {
                val vkUid = exchangeAuthRepository.userId()

                // 1) #CALLS-DEDICATED-QUEUE-RESTORE (2026-10-14): IM-очередь НЕ подписываем
                //    на callsQueuev4Client — он зарезервирован за dedicated calls-очередью
                //    (см. callDedicatedCallsQueueStart ниже, v1.9.8-механизм). IM/multiaccount/
                //    events-очереди (см. блоки 3-4) мультиплексируют online/im/counters и НЕ
                //    доставляют calls-события (зафиксировано: parseCallEvents entity_types=[online/null]).

                // 2) session_key для vchat (auth.anonymLogin) - для исходящих звонков.
                //    Входящим не нужен, но EnsureCallsSessionKey нужен для accept-call WS.
                ensureCallsSessionKey(force = false)

                // 3) multiaccount-очередь - через stickers.subscribeToQueue (без параметров).
                //    Доставляет messages/online/counters events (дублирует IM-очередь,
                //    но VK web тоже подписывает обе - оставляем для совместимости).
                val multiJson = apiClient.stickersSubscribeToQueue()
                if (multiJson != null) {
                    val baseUrl = multiJson.get("base_url")?.takeIf { !it.isJsonNull }?.asString
                    val key = multiJson.get("key")?.takeIf { !it.isJsonNull }?.asString
                    val ts = multiJson.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                    if (!baseUrl.isNullOrBlank() && !key.isNullOrBlank()) {
                        val cred = re.pinok.data.model.QueueCredential(
                            key = key, ts = ts, url = baseUrl, userId = vkUid,
                        )
                        AppLog.i("SovaApp", "stickers.subscribeToQueue OK (key=${key.take(8)}... ts=$ts url=$baseUrl)")
                        queuev4Client.setCredential(cred)
                        queuev4Client.start()
                        AppLog.i("SovaApp", "queuev4 активна (multiaccount, через stickers.subscribeToQueue)")
                    }
                }

                // 4) events-очередь - второй вызов stickers.subscribeToQueue (новый credential).
                val eventsJson = apiClient.stickersSubscribeToQueue()
                if (eventsJson != null) {
                    val eKey = eventsJson.get("key")?.takeIf { !it.isJsonNull }?.asString
                    val eTs = eventsJson.get("ts")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                    val eUrl = eventsJson.get("base_url")?.takeIf { !it.isJsonNull }?.asString ?: re.pinok.auth.exchange.AuthDomainsConfig.queuev4BaseUrl()
                    if (!eKey.isNullOrBlank()) {
                        val eventsCred = re.pinok.data.model.QueueCredential(
                            key = eKey, ts = eTs, url = eUrl, userId = vkUid,
                        )
                        eventsQueuev4Client.setCredential(eventsCred)
                        eventsQueuev4Client.start()
                        AppLog.i("SovaApp", "events_queuev4 активна (через stickers.subscribeToQueue)")
                    }
                }

                // 5) #CALLS-DEDICATED-QUEUE-RESTORE (2026-10-14): dedicated calls-очередь
                //    calls_<uid>_7879029_1 — РЕАЛЬНЫЙ канал входящих звонков (LP 115/70).
                //    IM/multiaccount/events-очереди мультиплексируют online/im/counters,
                //    но НЕ доставляют calls-события входящих (зафиксировано в логе:
                //    parseCallEvents: entity_types=[online/null]). Восстановлено как v1.9.8.
                callDedicatedCallsQueueStart()
            } catch (e: Exception) {
                AppLog.e("SovaApp", "startCallSignaling failed", e)
            }
        }
    }

    /**
     * #CALLS-DEDICATED-QUEUE-RESTORE (2026-10-14): подписка на dedicated calls-очередь
     * (calls_<uid>_<clientId>_1) — реальный канал входящих звонков в простое (LP 115/70).
     * Восстановлено из v1.9.8/d1a8dff (было удалено в P0.43-CALLS-FIX в пользу ошибочного
     * утверждения, что IM-очередь доставляет calls-события). client_id = VK_WEB_MOBILE_CLIENT_ID
     * (7879029), НЕ VK_WEB_CLIENT_ID (6287487) — иначе queue.subscribe err=15.
     */
    private fun callDedicatedCallsQueueStart() {
        keepAliveScope.launch {
            try {
                val callsUid = exchangeAuthRepository.userId()
                val callsClientId = BuildConfig.VK_WEB_MOBILE_CLIENT_ID
                val callsQueueName = re.pinok.api.VKEndpoints.callsQueueId(callsUid, callsClientId)
                var callsCred = apiClient.queueSubscribe(userId = 0L, queueIdSuffix = callsQueueName)
                if (callsCred == null) {
                    // Fallback: кэшированный calls-credential (persistQueueCredential → SovaPrefs).
                    val snap = prefs.data.first()
                    if (snap.callsQueueKey.isNotBlank() && snap.callsQueueTs > 0L) {
                        callsCred = re.pinok.data.model.QueueCredential(
                            key = snap.callsQueueKey,
                            ts = snap.callsQueueTs,
                            url = "https://queuev4.vk.ru/im1180",
                            userId = callsUid,
                        )
                    }
                }
                if (callsCred != null) {
                    AppLog.i("SovaApp", "queue.subscribe OK (calls=$callsQueueName key=${callsCred.key.take(8)}… ts=${callsCred.ts})")
                    callsQueuev4Client.setCredential(callsCred)
                    callsQueuev4Client.start()
                    AppLog.i("SovaApp", "queuev4 calls-очередь активна (dedicated, v1.9.8-механизм)")
                } else {
                    AppLog.w("SovaApp", "входящие звонки недоступны (нет queue credential для calls: $callsQueueName)")
                }
            } catch (e: Exception) {
                AppLog.w("SovaApp", "calls queue subscribe error: ${e.message}")
            }
        }
    }

    // #CALLS-DEDICATED-QUEUE-RESTORE (2026-10-14): dedicated calls-очередь
    // восстановлена (см. callDedicatedCallsQueueStart выше) — v1.9.8-механизм
    // приёма входящих; IM/multiaccount/events-очереди НЕ несут calls-события.

    /**
     * #CALLS-AUTO (2026-08-23): автоматическое получение session_key (vchat)
     * и okcdn uid — как браузер. Цепочка:
     *   get_anonym_token (oauth.vk.ru, с CookieJar антифрод-кук)
     *     → auth.anonymLogin (calls.okcdn.ru) → { session_key, session_secret_key, uid }
     *
     * Результат сохраняется в SovaPrefs (callsSessionKey / callsSessionUid) —
     * используется CallScreen/vchat без ручного ввода.
     *
     * @return session_key (не пустой) или null.
     */
    override suspend fun ensureCallsSessionKey(force: Boolean): String? {
        return try {
            // 1) Уже есть в prefs — используем (если не force).
            val snap = prefs.data.first()
            if (!force && snap.callsSessionKey.isNotBlank()) {
                AppLog.d("SovaApp", "ensureCallsSessionKey: уже есть (len=${snap.callsSessionKey.length})")
                return snap.callsSessionKey
            }
            // 2) Получаем через get_anonym_token → auth.anonymLogin.
            //    Для vchat нужен session_key ПРАВИЛЬНОГО формата (-w-fl..., 156), который
            //    даёт auth.anonymLogin С auth_token = $Ksd-токен (version=3). Без auth_token
            //    сервер даёт ключ -w-vF... (134), который vchat не принимает.
            //
            //    #CALLS-TOKEN-REFRESH (2026-08-31, лог 21:26 исходящий): $-токен из prefs
            //    ПРОТУХ (auth.anonymLogin → 401 «AUTH_LOGIN : Token is outdated»), при этом
            //    раньше свежий токен запрашивался ТОЛЬКО если кэш ПУСТ — при непустом, но
            //    протухшем кэше цепочка умирала: session_key не возвращался, у исходящего
            //    пропускался startConversation (см. #CALLS-OUT-SK2-FALLBACK в CallScreen),
            //    собеседник не получал вызов. Теперь провал на кэш-токене → принудительно
            //    обновляем токен через messages.getCallToken (VK-сессия жива — входящие
            //    работают) и повторяем auth.anonymLogin со свежим токеном.

            // Локальный помощник: anonymLogin по всем application_key.
            suspend fun anonymLoginWith(tok: String): String? {
                val deviceId = exchangeAuthRepository.deviceId()
                for (apiKey in listOf("CDLGIBMGDIHBABABA", "CGMMEJLGDIHBABABA", "7793118", "android_web", "0")) {
                    val sk = withContext(Dispatchers.IO) {
                        apiClient.vchatAnonymLogin(tok, apiKey, deviceId)
                    }
                    if (!sk.isNullOrBlank()) return sk
                }
                return null
            }
            // Локальный помощник: свежий $Ksd через messages.getCallToken.
            // #CALLS-FIX (2026-08-24): НЕ getAnonymToken (даёт anonym.eyJ…, который сервер
            // НЕ принимает: AUTH_LOGIN), а именно messages.getCallToken — как браузер.
            // Нужны VK access_token + cookieHeader (remixsid/httoken).
            suspend fun freshCallToken(): String? {
                val token = tokenStorage.load()
                val accessToken = token?.accessToken
                val cookieHeader = try {
                    re.pinok.auth.exchange.RemixsidCapturer.buildVkCookieHeader()
                } catch (_: Exception) { null }
                if (accessToken.isNullOrBlank() || cookieHeader.isNullOrBlank()) return null
                val ct: String? = withContext(Dispatchers.IO) {
                    apiClient.getCallToken(accessToken, cookieHeader)
                }
                if (!ct.isNullOrBlank()) {
                    prefs.setCallsCallToken(ct)
                    AppLog.i("SovaApp", "ensureCallsSessionKey: получен \$Ksd через getCallToken (len=${ct.length})")
                }
                return ct
            }

            var callToken = snap.callsCallToken.takeIf { it.isNotBlank() && it.startsWith("$") }
            var sessionKey: String? = null
            if (!callToken.isNullOrBlank()) {
                AppLog.i("SovaApp", "ensureCallsSessionKey: callToken=${callToken.take(12)}… (кэш)")
                sessionKey = anonymLoginWith(callToken)
                if (sessionKey.isNullOrBlank()) {
                    AppLog.w("SovaApp", "ensureCallsSessionKey: кэш-токен отклонён (401 Token is outdated?) — обновляю через messages.getCallToken (#CALLS-TOKEN-REFRESH)")
                }
            }
            if (sessionKey.isNullOrBlank()) {
                val fresh = freshCallToken()
                if (!fresh.isNullOrBlank()) {
                    callToken = fresh
                    sessionKey = anonymLoginWith(fresh)
                }
            }
            if (sessionKey.isNullOrBlank() && callToken.isNullOrBlank()) {
                // Fallback: getAnonymToken (может не сработать, но попробуем)
                val anon = withContext(Dispatchers.IO) { apiClient.getAnonymToken() }
                if (!anon.isNullOrBlank()) {
                    AppLog.w("SovaApp", "ensureCallsSessionKey: fallback getAnonymToken (может не сработать: ${anon.take(12)}…)")
                    sessionKey = anonymLoginWith(anon)
                }
            }
            if (sessionKey.isNullOrBlank()) {
                AppLog.w("SovaApp", "ensureCallsSessionKey: auth.anonymLogin не вернул session_key")
                // P0.42-CALLS: проверяем ошибку 101 (application_key изменён).
                checkCallsApiKeyError()
                return null
            }
            // 3) Сохраняем в prefs. okcdn uid (584520805550) — из auth.anonymLogin
            //    (lastAnonymUid), НЕ VK user_id. Он нужен для userId в WS URL сигналинга.
            prefs.setCallsSessionKey(sessionKey)
            val okUid = apiClient.lastAnonymUid()
            val uid = if (okUid > 0L) okUid else exchangeAuthRepository.userId()
            if (uid > 0L) prefs.setCallsSessionUid(uid)
            // P0.43-CALLS-FIX: сохраняем session_secret_key в prefs — нужен для
            // calls.subscribeToQueue при следующих запусках (без повторного auth.anonymLogin).
            val secret = apiClient.lastAnonymSecret()
            if (secret.isNotBlank()) prefs.setCallsSessionSecret(secret)
            AppLog.i("SovaApp", "ensureCallsSessionKey: OK (len=${sessionKey.length}, uid=$uid, secret=${secret.length})")
            sessionKey
        } catch (e: Exception) {
            AppLog.w("SovaApp", "ensureCallsSessionKey error: ${e.message}")
            null
        }
    }

    // P0.42-CALLS: проверка ошибки 101 (неверный application_key) и показ уведомления.
    // expose State<Boolean> for Compose `by` delegate; keep var API for internal read/write.
    private val _callsApiKeyErrorDetected = mutableStateOf(false)
    val callsApiKeyErrorDetectedState: State<Boolean> get() = _callsApiKeyErrorDetected
    var callsApiKeyErrorDetected: Boolean
        get() = _callsApiKeyErrorDetected.value
        set(value) { _callsApiKeyErrorDetected.value = value }

    fun checkCallsApiKeyError() {
        if (callsApiKeyErrorDetected) return
        val errorCode = apiClient.lastApiErrorCode
        if (errorCode == 101) {
            callsApiKeyErrorDetected = true
            AppLog.e("SovaApp", "CALLS_API_KEY_ERROR: application_key изменён VK (error 101 PARAM_API_KEY). Звонки не будут работать до обновления ключа.")
        }
    }

    suspend fun dismissCallsApiKeyWarning() {
        prefs.setCallsApiKeyWarningShown(true)
        callsApiKeyErrorDetected = false
    }

    /**
     * #CALLS-AUTO (2026-08-24): ПОЛНАЯ автоматическая цепочка получения
     * conversation params для звонка — как в браузере, без ручного ввода:
     *
     *   1) session_key из prefs (если есть)
     *   2) vchat.getConversationParams(call_id, session_key)
     *   3) если vchat вернул 102 PARAM_SESSION_EXPIRED (session_key протух) —
     *      автоматически получаем СВЕЖИЙ через get_anonym_token → auth.anonymLogin,
     *      сохраняем в prefs и повторяем vchat.
     *
     * Возвращает пару (sessionKey, vchatResponse). vchatResponse может быть null —
     * вызывающий сам решает (FAILED). sessionKey может быть null если не удалось
     * получить вообще (нет сети/аномалогин не прошёл).
     *
     * @param conversationId call_id из messages.getCurrentCalls
     * @return (sessionKey, vchatResponse)
     */
    override suspend fun getCallConversationParams(
        conversationId: String,
    ): Pair<String?, com.google.gson.JsonObject?> {
        return withContext(Dispatchers.IO) {
            var sessionKey: String? = null
            var vchatResp: com.google.gson.JsonObject? = null
            try {
                // 1) session_key из prefs.
                val snap = prefs.data.first()
                val rawSk = snap.callsSessionKey
                if (!rawSk.isNullOrBlank()) {
                    sessionKey = rawSk
                    AppLog.i("SovaApp", "getCallParams: session_key из prefs (${rawSk.take(12)}…)")
                }

                // 2) vchat.getConversationParams (до 2 попыток: если 102 — обновляем ключ).
                for (attempt in 1..2) {
                    vchatResp = apiClient.vchatGetConversationParams(conversationId, sessionKey)
                    if (vchatResp != null) {
                        AppLog.i("SovaApp", "getCallParams: vchat OK (attempt $attempt)")
                        break
                    }
                    // #CALLS-IN-FIX (2026-08-29): сбой должен быть ВИДЕН в логе —
                    // раньше attempt с null проходил молча, и по логу было не понять,
                    // где именно завис входящий звонок.
                    AppLog.w("SovaApp", "getCallParams: vchat null (attempt $attempt, convId=$conversationId)")
                    // 3) Не получилось — проверяем, была ли ошибка именно 102 (session expired)
                    //    и обновляем session_key. Даже если причина другая — пробуем свежий ключ.
                    if (sessionKey.isNullOrBlank() || attempt == 1) {
                        val fresh = ensureCallsSessionKey(force = true)
                        if (!fresh.isNullOrBlank() && fresh != sessionKey) {
                            sessionKey = fresh
                            AppLog.i("SovaApp", "getCallParams: получен свежий session_key (${fresh.take(12)}…)")
                            continue
                        }
                    }
                    break
                }
            } catch (e: Exception) {
                AppLog.e("SovaApp", "getCallParams error: ${e.message}")
            }
            sessionKey to vchatResp
        }
    }

    /**
     * #CALLS: системное уведомление «Входящий звонок».
     * Пока входящие звонки не могут быть приняты (нет WebSocket-сигналинга),
     * показываем информационное уведомление, чтобы пользователь знал о звонке.
     * Звук/вибрация задаются каналом vk_calls (создаётся в onCreate — иначе
     * Android 8+ создаст канал с дефолтными настройками без звука).
     */
    private fun createCallNotificationChannel() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val nm = getSystemService(android.content.Context.NOTIFICATION_SERVICE)
                        as android.app.NotificationManager
                val ch = android.app.NotificationChannel(
                    "vk_calls", "Звонки",
                    android.app.NotificationManager.IMPORTANCE_HIGH,
                )
                ch.description = "Входящие звонки VK"
                // Звук: системный рингтон звонка. Вибрация: стандартный паттерн.
                ch.setSound(
                    android.media.RingtoneManager.getDefaultUri(
                        android.media.RingtoneManager.TYPE_RINGTONE
                    ),
                    android.app.Notification.AUDIO_ATTRIBUTES_DEFAULT,
                )
                ch.enableVibration(true)
                ch.vibrationPattern = longArrayOf(0, 500, 400, 500, 400, 500)
                ch.enableLights(true)
                nm.createNotificationChannel(ch)
            }
        } catch (e: Exception) {
            AppLog.w("SovaApp", "createCallNotificationChannel failed: ${e.message}")
        }
    }

    /**
     * #CALLS-COMMON-SIGNALING (2026-10-14): поднять сигналинг входящего звонка
     * СРАЗУ на ring (при получении события), а не только в accept. Веб-эталон
     * держит канал открытым весь период ожидания (offer звонящего приходит
     * на ~2-й секунде, ещё до поднятия трубки); у нас раньше WS стартовал
     * только в performIncomingAccept — offer терялся, звонящий слышал тишину.
     *
     * Декодирует conversation params из payload (если реальные), иначе получает
     * через vchat.getConversationParams по conversationId, и стартует ОБЩИЙ
     * signaling-клиент (incoming=true → tgt=accept). Повторные входы (коллекторы-
     * дубли) игнорируются флагом incomingSignalingStarted.
     */
    private fun ensureIncomingSignalingOnRing(payload: String?) {
        if (incomingSignalingStarted) return
        incomingSignalingStarted = true
        keepAliveScope.launch {
            try {
                // 1) conversation params — из payload (могут быть "-1" placeholder).
                var params: re.pinok.media.ConversationParamsDecoder.Params? = null
                val real = payload?.takeIf { !it.isNullOrBlank() && it != "-1" }
                if (!real.isNullOrBlank()) {
                    params = withContext(Dispatchers.Default) {
                        runCatching { re.pinok.media.ConversationParamsDecoder.decode(real) }.getOrNull()
                    }
                    AppLog.i("SovaApp", "RING-SIGNALING: params декодированы из payload (endpoint=${params?.endpoint?.take(40) ?: "null"} token=${params?.token?.take(8) ?: "null"})")
                }
                // 2) conversationId — ВСЕГДА из getCurrentCalls (в Params поля conversationId
                //    нет!). Ранее блок выполнялся только при params==null — если params уже
                //    декодировались из payload, convId оставался null и WS стартовал с ПУСТЫМ
                //    conversationId → SERVER_ERROR "Parameter conversationId is required" +
                //    сломанное соединение. РЕГРЕСС от 2026-10-14 (ring-подъём).
                var convId: String? = null
                val calls = withContext(Dispatchers.IO) {
                    runCatching { apiClient.messagesGetCurrentCalls() }.getOrNull()
                }
                val first = calls?.firstOrNull()
                if (first != null) {
                    val v1 = first.get("conversation_id")
                    val v2 = first.get("id")
                    val v3 = first.get("call_id")
                    convId = (v1?.takeIf { it.isJsonPrimitive }?.asString)
                        ?: (v2?.takeIf { it.isJsonPrimitive }?.asString)
                        ?: (v3?.takeIf { it.isJsonPrimitive }?.asString)
                }
                AppLog.i("SovaApp", "RING-SIGNALING: getCurrentCalls items=${calls?.size ?: 0} convId=$convId")
                val cid = convId
                // 3) если params нет, а convId есть — vchat.getConversationParams.
                if (params == null && !cid.isNullOrBlank()) {
                    val (sk, vchatResp) = getCallConversationParams(cid)
                    if (vchatResp != null) {
                        params = re.pinok.media.ConversationParamsDecoder.decodeParamsJson(vchatResp)
                    }
                }
                val resolved = params
                if (resolved == null || cid.isNullOrBlank()) {
                    AppLog.w("SovaApp", "RING-SIGNALING: conversation params/convId не получены — WS НЕ поднят (params=${resolved != null} convId=$cid payload=${payload?.take(30)})")
                    incomingSignalingStarted = false
                    return@launch
                }
                // 4) uid — okcdn uid (callsSessionUid), при отсутствии — VK uid.
                val okUid = prefsSnapshot?.callsSessionUid ?: 0L
                val uid = if (okUid > 0L) okUid else exchangeAuthRepository.userId()
                val conv = cid
                AppLog.i("SovaApp", "RING-SIGNALING: поднимаю WS на ring conv=$conv uid=$uid (params endpoint=${resolved.endpoint.take(40)})")
                signaling.start(userId = uid, conversationId = conv, params = resolved, incoming = true)
            } catch (e: Exception) {
                AppLog.w("SovaApp", "RING-SIGNALING error: ${e.message}")
                incomingSignalingStarted = false
            }
        }
    }

    private fun showIncomingCallNotification() {
        try {
            val nm = getSystemService(android.content.Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager
            // Гарантируем канал со звуком/вибрацией (создаётся при первом звонке,
            // если onCreate ещё не вызывал — см. createCallNotificationChannel).
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val cur = nm.getNotificationChannel("vk_calls")
                if (cur == null) createCallNotificationChannel()
            }
            val intent = Intent(this, re.pinok.ui.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                this, 0xB17, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val builder = @Suppress("DEPRECATION")
            android.app.Notification.Builder(this, "vk_calls")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Входящий звонок")
                // #CALLS-FIX (2026-08-27): показываем имя звонящего (если уже подтянулось),
                // а не безличное «Кто-то звонит вам в VK».
                .setContentText(
                    if (pendingIncomingCallTitle.isNotBlank()) pendingIncomingCallTitle
                    else "Кто-то звонит вам в VK"
                )
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(android.app.Notification.PRIORITY_HIGH)
                .setCategory(android.app.Notification.CATEGORY_CALL)
                .setOngoing(true)
            // FullScreenIntent: экран поверх блокировки/другого приложения.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                builder.setFullScreenIntent(pi, true)
            } else {
                builder.setFullScreenIntent(pi, true)
            }
            nm.notify(0xB17, builder.build())
        } catch (e: Exception) {
            AppLog.w("SovaApp", "showIncomingCallNotification failed: ${e.message}")
        }
    }

    /**
     * Fix #135: строит осмысленное описание сообщения для системного пуша.
     *
     * Раньше возвращала «Вложение» для всех сообщений с пустым text —
     * теперь строит описание по типу вложения (Стикер/Фото/Голосовое
     * сообщение/Видео/...) и добавляет признаки reply/forward если есть.
     *
     * Логика приоритета:
     *  1. action (сервисное сообщение) → actionText или красивое описание action
     *  2. text непустой → text (приоритет тексту, даже если есть вложение)
     *  3. attachType → «Стикер»/«Фото»/«Голосовое сообщение»/...
     *  4. fwdCount > 0 → «Пересланное сообщение (N)»
     *  5. replyMessagePreview != null → «Ответ: <превью>»
     *  6. fallback → «Вложение»
     *
     * Fix #138c (URGENT 2026-08-03): если text состоит ТОЛЬКО из цифр и длина
     * 9-13 символов — это подозрительно на Unix timestamp / random_id, не на
     * реальный текст сообщения. Такие сообщения показывались в шторке как
     * «1785781370» (просто число) — пользователь жаловался на «непонятные
     * уведомления». Если text выглядит как timestamp — пропускаем его и
     * строим описание из вложений/forward/reply, либо fallback «Новое сообщение».
     */
    private fun describeMessageForPush(event: re.pinok.realtime.LongPollEvent.NewMessage): String {
        // 1. Сервисные сообщения (chat_create, chat_kick_user, chat_pin_message, ...).
        if (!event.action.isNullOrBlank()) {
            return describeActionForPush(event.action, event.actionText)
        }
        // Fix #138c: проверка text на «timestamp pattern» — только цифры, 9-13 символов.
        // Типичные Unix timestamps: 1785781370 (10 цифр, секунды), 1785781370123 (13, миллис).
        // Если text такой — игнорируем его, идём к описанию вложений.
        val realText = if (looksLikeTimestamp(event.text)) "" else event.text

        // 2. Текст сообщения — приоритет, если есть (даже с вложением — VK
        //    обычно отдаёт caption в text, а photo в attachType).
        if (realText.isNotBlank()) {
            // #PUSH-BR (2026-12-02): VK text может содержать HTML (<br>) —
            // чистим до плэйн-текста, чтобы в пуше не светился сырой «<br>».
            val base = re.pinok.util.stripHtmlForPush(realText).take(200).replace("\n", " ").trim()
            // Если есть reply — добавляем контекст «↩ Ответ: <превью>».
            return if (event.replyMessagePreview != null && event.replyMessagePreview != "<вложение>") {
                "↩ Ответ: $base"
            } else {
                base
            }
        }
        // 3. Вложение по типу.
        val attachDesc = if (event.attachType != null) {
            describeAttachTypeForPush(event.attachType)
        } else if (event.fwdCount > 0) {
            // 4. Только пересланные сообщения, без своего вложения.
            if (event.fwdCount == 1) "Пересланное сообщение" else "Пересланные сообщения (${event.fwdCount})"
        } else if (event.replyMessagePreview != null) {
            // 5. Только reply, без своего текста/вложения (редкий случай).
            "↩ Ответ"
        } else if (realText.isBlank() && event.text.isBlank()) {
            // Fix #139-P0.6 (2026-08-03): РАНЬШЕ возвращала «Вложение» даже
            // когда вложения нет (если text пустой). Это вводило пользователя
            // в заблуждение — пуш показывал «Вложение» для служебных/meta-events
            // которые прошли фильтр Fix #139, но не имели реального контента.
            // Теперь показываем нейтральное «Новое сообщение».
            // (event.attachType здесь всегда null — если бы был не null,
            // зашли бы в ветку 3 выше.)
            "Новое сообщение"
        } else {
            // Fix #138c: text был, но мы его отбросили как timestamp-pattern.
            // Не показываем «Вложение» (это введёт в заблуждение — вложения нет),
            // показываем нейтральное «Новое сообщение».
            "Новое сообщение"
        }
        // Доп. маркеры: если есть reply или forward одновременно с вложением.
        val extras = mutableListOf<String>()
        if (event.replyMessagePreview != null) extras.add("↩")
        if (event.fwdCount > 0) extras.add("↪${event.fwdCount}")
        return if (extras.isEmpty()) attachDesc else "$attachDesc ${extras.joinToString(" ")}"
    }

    /**
     * Fix #138c: проверка, выглядит ли строка как Unix timestamp / random_id.
     *
     * Признаки:
     *  - Состоит ТОЛЬКО из цифр (после trim).
     *  - Длина 9-13 символов (10 = seconds, 13 = millis).
     *  - Не empty.
     *
     * Используется в [describeMessageForPush] чтобы отбрасывать подозрительные
     * «числовые» text'ы, которые на самом деле являются random_id или msg_date
     * из VK LP v14 echo-events (см. Fix #138 в LongPollClient.handleNewMessage).
     *
     * ВНИМАНИЕ: это эвристика. Реальный текст сообщения МОЖЕТ состоять только
     * из цифр (например, пользователь отправил «1234567890» как код). Но:
     *  - Такие сообщения редки.
     *  - Если это реальный текст, пользователь всё равно откроет чат и увидит его.
     *  - Лучше показать «Новое сообщение» чем «1785781370» — это менее запутывает.
     *
     * Альтернатива: проверять что число попадает в диапазон реальных Unix
     * timestamps (1_000_000_000..2_000_000_000 для секунд, или
     * 1_000_000_000_000..2_000_000_000_000 для миллисекунд). Но VK random_id
     * может быть любым — и он тоже часто похож на timestamp. Поэтому оставляем
     * простую эвристику по длине.
     */
    private fun looksLikeTimestamp(s: String): Boolean {
        if (s.length !in 9..13) return false
        if (s.isBlank()) return false
        // Только цифры (без пробелов, точек, дефисов).
        return s.all { it.isDigit() }
    }

    /** Fix #135: красивое описание типа вложения для пуша.
     *  Fix #139-P0.7 (2026-08-03): добавлены 12 недостающих типов из анализа
     *  архивов m.vk.ru и VK API docs. */
    private fun describeAttachTypeForPush(type: String): String = when (type) {
        "sticker"       -> "Стикер"
        "photo"         -> "Фото"
        "video"         -> "Видео"
        "audio"         -> "Аудиозапись"
        "audio_message" -> "Голосовое сообщение"
        "doc"           -> "Документ"
        "wall"          -> "Запись на стене"
        "gift"          -> "Подарок"
        "link"          -> "Ссылка"
        "poll"          -> "Опрос"
        "story"         -> "История"
        "market"        -> "Товар"
        "call"          -> "Звонок"
        "money_request" -> "Запрос денег"
        "article"       -> "Статья"
        "podcast"       -> "Подкаст"
        "narrative"     -> "Сюжет"
        "event"         -> "Событие"
        // Fix #139-P0.7: недостающие типы
        "graffiti"              -> "Граффити"
        "audio_playlist"        -> "Плейлист"
        "money_transfer"        -> "Денежный перевод"
        "widget"                -> "Виджет"
        "podcast_episode"       -> "Эпизод подкаста"
        "story_reply"           -> "Ответ на историю"
        "call_missed"           -> "Пропущенный звонок"
        "market_album"          -> "Подборка товаров"
        "narrative_reply"       -> "Ответ на сюжет"
        "curator"               -> "Куратор"
        "video_message"         -> "Видеосообщение"
        "currency"              -> "Валюта"
        "app_action"            -> "Действие в приложении"
        else            -> "Вложение"
    }

    /** Fix #135: описание сервисных action-сообщений (chat_create, kick, pin, ...). */
    private fun describeActionForPush(action: String, actionText: String?): String {
        if (!actionText.isNullOrBlank()) return actionText
        return when (action) {
            "chat_create"            -> "Создал(а) беседу"
            "chat_title_update"      -> "Изменил(а) название беседы"
            "chat_photo_update"      -> "Обновил(а) фото беседы"
            "chat_photo_remove"      -> "Удалил(а) фото беседы"
            "chat_invite_user"       -> "Пригласил(а) пользователя"
            "chat_kick_user"         -> "Исключил(а) пользователя"
            "chat_pin_message"       -> "Закрепил(а) сообщение"
            "chat_unpin_message"     -> "Открепил(а) сообщение"
            "chat_invite_user_by_link" -> "Присоединился(ась) по ссылке"
            "accepted_message_request" -> "Принял(а) запрос на сообщение"
            else                     -> "Сервисное сообщение"
        }
    }

    /**
     * §42 #PUSH-NOTIFICATIONS: подписка на LongPoll code 114
     * (NotificationsCountChanged) + запуск периодического poller'а.
     *
     * - LongPoll code 114 → notificationsPoller.triggerImmediatePoll()
     *   → notifications.getRedesign → diff → system notifications.
     * - Периодический poll (pushPollingIntervalSec, default 120с) — fallback
     *   если code 114 не пришёл (LongPoll отключён или VK не шлёт).
     *
     * Poller сам проверяет pushEnabled и hasValidToken перед каждым poll.
     */
    private fun startNotificationsPoller() {
        val poller = notificationsPoller
        if (poller == null) {
            AppLog.w("SovaApp", "startNotificationsPoller: poller is null — skip")
            return
        }
        // Подписка на LongPoll code 114 → немедленный poll.
        keepAliveScope.launch {
            longPollClient.events.collect { event ->
                if (event is re.pinok.realtime.LongPollEvent.NotificationsCountChanged) {
                    AppLog.d("SovaApp", "LongPoll code 114 → triggerImmediatePoll")
                    poller.triggerImmediatePoll()
                    // P1.7-fix #DRAWER-NOTIF-BADGE: code 114 = «изменилось кол-во
                    // непрочитанных уведомлений» → параллельно обновляем бейдж drawer'а,
                    // не дожидаясь периодического refresh (2 мин может быть долго).
                    refreshNotificationsUnreadCount()
                }
            }
        }
        // Запуск периодического poller'а.
        poller.start()
        AppLog.i("SovaApp", "NotificationsPoller started (push notifications)")
        // P1.7-fix #DRAWER-NOTIF-BADGE: отдельный периодический refresh бейджа.
        startNotificationsBadgeRefresh()
    }

    /**
     * P1.7-fix #DRAWER-NOTIF-BADGE: периодический refresh [notificationsUnreadCount]
     * для бейджа drawer-пункта «Уведомления». Запускается из [startNotificationsPoller].
     *
     * Цикл: initial refresh через 5с (не конкурировать со стартом LongPoll) →
     * далее каждые [NOTIF_BADGE_REFRESH_INTERVAL_MS] (2 мин, как NotificationsPoller).
     * Каждый тик проверяет hasValidToken() + network — без валидного токена запрос
     * пропускается (notifications.getUnreadCounters вернёт err 5, не тратьм сеть).
     *
     * НЕ редактирует NotificationsPoller (другой агент работает там) — использует
     * apiClient напрямую. Сетевые ошибки swallow'ятся (counter остаётся прежним).
     */
    private fun startNotificationsBadgeRefresh() {
        keepAliveScope.launch {
            delay(5_000L) // first refresh через 5с (после старта LongPoll/Poller)
            while (true) {
                try {
                    if (tokenStorage.hasValidToken() && networkObserver.isOnline()) {
                        refreshNotificationsUnreadCount()
                    }
                } catch (e: Exception) {
                    AppLog.d("SovaApp", "#DRAWER-NOTIF-BADGE refresh failed: ${e.message}")
                }
                delay(NOTIF_BADGE_REFRESH_INTERVAL_MS)
            }
        }
    }

    /**
     * P1.7-fix #DRAWER-NOTIF-BADGE: обновить [notificationsUnreadCount] из
     * `notifications.getUnreadCounters`. Суммирует значения по всем категориям
     * (mentions/comments/likes/…). Вызывается из [startNotificationsBadgeRefresh]
     * периодически + из startNotificationsPoller по LongPoll code 114.
     *
     * suspend: обычно зовётся из keepAliveScope. НЕ блокирует UI.
     * Swallow'ит ошибки — счетчик остаётся прежним (best-effort).
     */
    suspend fun refreshNotificationsUnreadCount() {
        try {
            val counters = apiClient.notificationsGetUnreadCounters()
            val total = counters.values.sum()
            if (total != notificationsUnreadCount.value) {
                AppLog.d("SovaApp", "#DRAWER-NOTIF-BADGE: ${counters} → total=$total (was ${notificationsUnreadCount.value})")
                notificationsUnreadCount.value = total
            }
        } catch (e: Exception) {
            AppLog.d("SovaApp", "#DRAWER-NOTIF-BADGE refresh error: ${e.message}")
        }
    }

    /**
     * #COMMUNITY-POSTS (2026-10-10): запуск CommunityPostsPoller.
     *
     * Poller каждые POLL_INTERVAL_SEC (default 120с) опрашивает
     * `newsfeed.get(filters="post")`. При новом посте сообщества — отдельное
     * уведомление в канал `community_posts`. НЕ зависит от LongPoll — это
     * чисто REST API polling. Poller сам проверяет pushEnabled,
     * communityPostPushEnabled, notifyMode и hasValidToken перед каждым poll.
     */
    private fun startCommunityPostsPoller() {
        val poller = communityPostsPoller
        if (poller == null) {
            AppLog.w("SovaApp", "startCommunityPostsPoller: poller is null — skip")
            return
        }
        poller.start()
        AppLog.i("SovaApp", "CommunityPostsPoller started (#COMMUNITY-POSTS)")
    }

    /**
     * §49.5.1 #SAFETY-NET-ALERTS (2026-08-04): запуск SecurityAlertsPoller.
     *
     * Poller каждые safetyNetPollIntervalMin минут (default 10) опрашивает
     * `accountPersonal.getSecurityAlerts`. При новом alert'е — heads-up
     * notification (channel `vk_security_alerts`, IMPORTANCE_HIGH, bypassDnd).
     *
     * НЕ зависит от LongPoll — это REST API polling.
     *
     * Poller сам проверяет pushSafetyNetAlerts и hasValidToken перед каждым poll.
     */
    private fun startSecurityAlertsPoller() {
        val poller = securityAlertsPoller
        if (poller == null) {
            AppLog.w("SovaApp", "startSecurityAlertsPoller: poller is null — skip")
            return
        }
        poller.start()
        AppLog.i("SovaApp", "SecurityAlertsPoller started (§49.5.1 safety-net alerts)")
    }

    /**
     * Fix #45: Единый обработчик переключения сети (WiFi↔Mobile).
     * Fix #171: разделены ПОЛНАЯ потеря сети (onLostListeners) и СМЕНА default
     * network (onDefaultNetworkChangedListener). Раньше onLost срабатывал на
     * любую потерю сети → cancelAll() убивал HLS-стрим ExoPlayer при switch
     * mobile→Wi-Fi даже когда сеть оставалась онлайн.
     */
    private fun registerGlobalNetworkWatcher() {
        // Полная потеря сети — жёсткий reset (evictAll + cancelAll).
        // Срабатывает ТОЛЬКО когда checkOnline() == false (см. NetworkObserver.onLost).
        //
        // #NET-GRACE: теперь этот listener вызывается НЕ мгновенно на onLost, а только
        // после 3с/2-probe grace в NetworkObserver (см. NetworkObserver.startOfflineGrace).
        // Это значит cancelAll() рвёт OkHttp calls ТОЛЬКО при настоящем offline — 200мс
        // Wi-Fi blip больше не убивает in-flight HLS-сегменты ExoPlayer.
        networkObserver.addOnNetworkLostListener {
            AppLog.w("SovaApp", "Network FULLY lost (post-#NET-GRACE: 3s/2-probe expired) — evicting OkHttp pool + cancelling in-flight calls (global)")
            try { httpClient.connectionPool.evictAll() } catch (_: Exception) {}
            try { httpClient.dispatcher.cancelAll() } catch (_: Exception) {}
            try { re.pinok.media.PlayerConnection.onNetworkChanged(online = false) } catch (_: Exception) {}
            // #NET-SWITCH-POPUP: полная потеря сети → Offline state.
            setNetworkSwitchState(NetworkSwitchState.Offline)
        }

        // Fix #171: СМЕНА default network (mobile→Wi-Fi или Wi-Fi→mobile), сеть
        // осталась онлайн. Мягкий reset: только evictAll (закрыть keep-alive на
        // старом мёртвом интерфейсе), БЕЗ cancelAll (не рвать HLS-стрим).
        // + переподготовка плеера чтобы ExoPlayer перестроил MediaSource на новом
        // интерфейсе с сохранением позиции.
        networkObserver.addOnDefaultNetworkChangedListener {
            val ctype = try { networkObserver.connectionType() } catch (_: Exception) { "network" }
            AppLog.i("SovaApp", "Default network SWITCHED to $ctype — soft reset (evictAll, NO cancelAll) + reprepare player")
            try { httpClient.connectionPool.evictAll() } catch (_: Exception) {}
            // #AUTO-OFFLINE-REMOVAL (W41): resetNetworkErrorCounter/clearAutoOffline
            // убраны вместе с авто-офлайном #38.
            // #NET-GRACE: БЕЗ forceReprepare — смена default route (Wi-Fi↔mobile) не означает
            // потерю стрима. ExoPlayer сам ретраит упавший сегмент на новом интерфейсе.
            // prepare() тут рвал бы HLS и вызывал ребуфер. forceReprepare оставлен только
            // для случая когда плеер реально в STATE_IDLE (ошибка) — см. PlayerConnection.
            try { re.pinok.media.PlayerConnection.onNetworkChanged(online = true, forceReprepare = false) } catch (_: Exception) {}

            // #VKID-SEAMLESS (vk.id.md P0-5): PROACTIVE silent refresh на смене сети.
            // Раньше refresh запускался ТОЛЬКО реактивно — когда следующий API-вызов
            // падал с err=5/1117 (VK инвалидировал token из-за IP change) и VKApiClient
            // err-handler вызывал ensureFreshToken(force=true). Это значит пользователь
            // успевал увидеть ошибку / NetworkSwitchPopup c spinner.
            //
            // Теперь: СРАЗУ на onAvailable(default route switched) запускаем
            // ensureFreshToken(force=true) в фоне. Path 1.5 silentRefreshViaRemixsid
            // использует p cookie (1 год, НЕ IP-bound) + remixsid + полный cookie-set
            // → получает новый web_token на новый IP ДО того, как UI сделает API-запрос.
            // Бесшовно: пользователь не видит ни popup, ни AuthActivity.
            //
            // Guard hasSilentReloginMeans() (теперь включает pCookie — см. P0-2):
            // если совсем нет credentials (пользователь не залогинен) — пропускаем,
            // не делаем холостых HTTP-вызовов. refreshMutex внутри ensureFreshToken
            // сериализует concurrent вызовы (keepAlive / reactive err-handler / этот).
            if (::exchangeAuthRepository.isInitialized) {
                keepAliveScope.launch {
                    // #SESSION-WEB-MECHANISM (2026-09-24): cookie-sync удалён —
                    // hasSilentReloginMeans() теперь читает ЖИВОЙ CookieManager
                    // (без стейл-копий), ложных «средств нет» больше не бывает.
                    val canSilent = try { exchangeAuthRepository.hasSilentReloginMeans() } catch (_: Exception) { false }
                    if (canSilent) {
                        try {
                            val refreshed = exchangeAuthRepository.ensureFreshToken(force = true)
                            if (refreshed != null) {
                                AppLog.i("SovaApp", "Proactive silent refresh after network switch: OK — token valid on new IP")
                                setNetworkSwitchState(NetworkSwitchState.Idle)
                            } else {
                                AppLog.w("SovaApp", "Proactive silent refresh after network switch: null " +
                                    "(reactive err-handler path will retry on next API call)")
                            }
                        } catch (e: Exception) {
                            AppLog.w("SovaApp", "Proactive silent refresh after network switch failed: ${e.message}")
                        }
                    } else {
                        AppLog.i("SovaApp", "Proactive silent refresh skipped — no silent relogin means (user not logged in)")
                        // #SESSION-HOLD (упрощён #SESSION-WEB-MECHANISM): нет cookies в
                        // CookieManager (типично для VK-app SSO — токен без web-сессии).
                        // Best-effort: прогреваем cookie jar скрытым WebView — если
                        // VK-сессия есть в webview-хранилище, cookies осядут в
                        // CookieManager и следующие смены сети будут тихими.
                        // Дёшево (≤10с в фоне), UI не блокирует.
                        val signedIn = try { exchangeAuthRepository.isSignedIn() } catch (_: Exception) { false }
                        if (signedIn) {
                            try {
                                val captured = RemixsidCapturer.capture(this@SovaApp)
                                AppLog.i("SovaApp", "#SESSION-HOLD: cookie jar прогрет после смены сети " +
                                    "(remixsid=${captured?.remixsid?.length ?: "null"}) — cookies в CookieManager")
                            } catch (e: Exception) {
                                AppLog.w("SovaApp", "#SESSION-HOLD: cookie capture failed: ${e.message}")
                            }
                        }
                    }
                }
            }

            // #NET-SWITCH-POPUP: смена default route → Switching state.
            // Popup покажет спиннер + «Отмена»/«Закрыть». При успехе proactive refresh
            // выше переведёт в Idle; при неудаче VKApiClient err-handler переведёт в
            // Refreshing, затем Failed. Если VK не вернёт err=5 (IP binding не изменился)
            // — Switching auto-очистится в Idle через короткий таймаут в NetworkSwitchPopup.
            setNetworkSwitchState(NetworkSwitchState.Switching(
                sinceMs = System.currentTimeMillis(),
                reason = "Смена сети → $ctype",
            ))
        }

        keepAliveScope.launch {
            var wasOnline = networkObserver.isOnline()
            networkObserver.isOnlineFlow.collect { online ->
                if (!wasOnline && online) {
                    AppLog.i("SovaApp", "Network restored (offline→online)")
                    // #AUTO-OFFLINE-REMOVAL (W41): resetNetworkErrorCounter/clearAutoOffline
                    // убраны вместе с авто-офлайном #38.
                    try { re.pinok.media.PlayerConnection.onNetworkChanged(online = true) } catch (_: Exception) {}
                    // #NET-SWITCH-POPUP: сеть восстановилась → Idle (скрыть popup).
                    setNetworkSwitchState(NetworkSwitchState.Idle)
                }
                wasOnline = online
            }
        }
    }

    /**
     * S7-4: Session keep-alive — proactively refreshes the access token every 60s
     * to prevent session drops during idle. Uses [ExchangeAuthRepository.keepAlive]
     * which only triggers a network call when the token is within 300 seconds of
     * expiry (Fix #216, P1.1 — было 60с, стало 300с).
     *
     * 60-секундный polling интервал остаётся — это частота проверки, а не окно
     * refresh. Окно refresh (когда silentAuth вызывается) теперь 300с.
     */
    private fun startKeepAlive() {
        keepAliveScope.launch {
            var failStreak = 0
            while (true) {
                delay(keepAliveDelayMs(failStreak))
                try {
                    if (!::exchangeAuthRepository.isInitialized) {
                        failStreak = 0
                        continue
                    }
                    when (exchangeAuthRepository.keepAlive()) {
                        KeepAliveResult.REFRESHED -> {
                            failStreak = 0
                            AppLog.i("SovaApp", "Keep-alive: token refreshed proactively")
                        }
                        KeepAliveResult.NOT_NEEDED -> {
                            failStreak = 0
                        }
                        KeepAliveResult.FAILED -> {
                            failStreak++
                            AppLog.w("SovaApp", "Keep-alive: refresh needed but failed " +
                                "(streak=$failStreak) — retry with backoff (#KEEPALIVE-BACKOFF)")
                        }
                    }
                } catch (e: Exception) {
                    failStreak++
                    AppLog.w("SovaApp", "Keep-alive failed: ${e.message}")
                }
            }
        }
        // #SETTINGS-FIX: периодический account.setOnline — посылает VK ping
        // каждые ~5 минут, обновляя last_seen. Пропускается если
        // privacyHideLastSeen=true (тогда accountSetOnline() → no-op).
        keepAliveScope.launch {
            while (true) {
                try { apiClient.accountSetOnline() } catch (_: Exception) {}
                delay(300_000L) // 5 минут (как в оригинальном VK Android)
            }
        }
    }

    /**
     * P0 #KEEPALIVE-BACKOFF: интервал опроса keepAlive зависит от числа подряд
     * идущих провалов. Если токен в окне истечения, а silent refresh падает —
     * ретраим быстрее (15с/30с/45с), а не ждём полные 60с. Успех/not-needed
     * сбрасывает интервал на базовые 60с.
     */
    private fun keepAliveDelayMs(failStreak: Int): Long = when (failStreak) {
        0 -> 60_000L
        1 -> 15_000L
        2 -> 30_000L
        else -> 45_000L
    }

    /**
     * Coil 3 single-image-loader factory — reuses our OkHttp client
     * so images go through the same User-Agent / connection pool as API calls.
     *
     * Fix #229: анимированные стикеры (GIF + animated WebP).
     * В Coil 3.3.0 API поменялся относительно Coil 2:
     *  - GifDecoder / AnimatedWebPDecoder / AnimatedImageDecoder — это Decoder,
     *    а НЕ Decoder.Factory → add() их НЕ принимает.
     *  - Регистрируем через вложенный класс Factory: AnimatedImageDecoder.Factory()
     *    (один декодер для GIF + animated WebP + animated HEIF, на android.graphics.ImageDecoder).
     *  - AnimatedImageDecoder требует API 28+. На API 24-27 фолбэк на GifDecoder.Factory()
     *    (GIF только, animated WebP НЕ поддерживается — стикеры покажутся статичными).
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // #IMAGE-FAST-LOAD: используем ОТДЕЛЬНЫЙ клиент для картинок (не httpClient),
        // чтобы фото не конкурировали за пул с API/LongPoll и не ретраились
        // NetworkRetryInterceptor'ом. Если imageHttpClient ещё не готов (крайний
        // случай) — fallback на httpClient.
        val client = if (::imageHttpClient.isInitialized) imageHttpClient else httpClient
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = client))
                // Fix #IM-REACTIONS-SVG: картинки реакций VK (getReactionsAssets
                // links.static) — SVG с vkuserphoto.ru, без декодера не грузятся.
                add(coil3.svg.SvgDecoder.Factory())
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    add(coil3.gif.AnimatedImageDecoder.Factory())
                } else {
                    add(coil3.gif.GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }

    companion object {
        private const val SECURE_PREFS_FILE = "sova_secure_prefs.xml"

        @Volatile
        private var instance: SovaApp? = null

        fun get(): SovaApp = instance ?: error("SovaApp not initialized")

        fun getOrNull(): SovaApp? = instance

        fun get(context: Context): SovaApp =
            context.applicationContext as? SovaApp ?: get()

        /**
         * #LOG-SECTIONS (волна 31-f): разбор CSV выключенных секций логов
         * ("#IM,#AUDIO" → {"#IM", "#AUDIO"}; blank/"" → пустое множество =
         * все секции логируются). Пустые/пробельные элементы отбрасываются.
         * Живёт в app-слое по решению задачи 31-f: core/data логики не
         * содержит (там только CSV-строка в Snapshot.logSectionsOff);
         * вызывается из SovaApp.onCreate (старт) и SettingsScreen LoggingTab
         * (тумблер секции — и запись префа, и применение гейта немедленно).
         */
        fun parseLogSectionsOff(csv: String): Set<String> {
            if (csv.isBlank()) return emptySet()
            return csv.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }
    }
}

// ══════════════════════════════════════════════════════════════════════════
//  #CALLS-DNS-PIN (Task 26-2-b): file-level хелперы DNS-пина звонков.
//
//  Встроенный IPv4 для okcdn-доменов звонков (calls.okcdn.ru /
//  calls-test.okcdn.ru / api.mycdn.me). OkHttp/Java InetAddress не резолвит
//  calls.okcdn.ru (IPv6-проблема) — см. Dns-объект в onCreate. Ручной IP из
//  Настройки → Звонки (callsDnsPinIp) перекрывает это значение; пустой/
//  невалидный ручной IP → снова встроенный.
//  File-level private — виден только внутри SovaApp.kt (политика #NULL-ЯВНО
//  распространяется на сами проверки в lookup, а не на имена хелперов).
// ══════════════════════════════════════════════════════════════════════════
private const val AUTO_IP = "155.212.204.12"

/**
 * #CALLS-DNS-PIN: проверка строкового IPv4 — ровно 4 октета, только цифры,
 * каждый 0..255, длина октета 1..3 символа. Ведущие нули отсечены намеренно:
 * java.net.InetAddress.getByName трактует «012» как ВОСЬМЕРИЧНУЮ запись, и
 * пин ушёл бы на другой адрес, чем показал бы валидатор/поле настроек.
 * Дубликат с SettingsScreen.kt (там своя file-level private копия) —
 * допустим по спецификации задачи: file-level private наружу не виден.
 */
private fun isValidIpv4(s: String): Boolean {
    val parts = s.split(".")
    if (parts.size != 4) return false
    for (part in parts) {
        if (part.isEmpty() || part.length > 3) return false
        for (ch in part) {
            if (ch < '0' || ch > '9') return false
        }
        if (part.length > 1 && part[0] == '0') return false
        val octet = part.toInt()
        if (octet < 0 || octet > 255) return false
    }
    return true
}

// ══════════════════════════════════════════════════════════════════════════
// #NET-TIMEOUT (2026-12-22): адаптивный read-таймаут для mediaHttpClient.
// Источник — xgplayer packages/xgplayer-streaming-shared/src/net/dynamic-timeout.js
// (класс JacobsonKarelsTimeout), алгоритм Jacobson/Karels из RFC 6298.
// Ретраи НЕ дублируются: в PinoK уже есть grace-retry (#NET-GRACE) и
// retryWithFreshUrl (VideoPlayerConfig.kt) — интерсептор только адаптирует
// таймаут и всегда перебрасывает исходное исключение дальше.
// ══════════════════════════════════════════════════════════════════════════

/**
 * #NET-TIMEOUT (2026-12-22): application-интерсептор адаптивного read-таймаута
 * медиа-датасорсов (OkHttpDataSource видео/аудио/клипов/stories/voice).
 * Подключён ТОЛЬКО к mediaHttpClient (onCreate, сборка mediaHttpClient) —
 * общий httpClient и imageHttpClient не затронуты.
 *
 * Алгоритм — Jacobson/Karels (RFC 6298), по мотивам xgplayer
 * packages/xgplayer-streaming-shared/src/net/dynamic-timeout.js
 * (класс JacobsonKarelsTimeout: константы alpha/beta/k в строках 76-78,
 * формулы обновления в строках 115-124):
 *   srtt   = srtt + alpha * (sample - srtt);             alpha = 0.125
 *   rttvar = rttvar + beta * (|sample - srtt| - rttvar); beta = 0.25
 *   timeout = srtt + K * rttvar;                         K = 4
 * Первый сэмпл: srtt = sample, rttvar = sample / 2.
 *
 * Поведение:
 * - Семпл = время до получения заголовков ответа (TTFB) каждого медиа-запроса.
 * - Пока сэмплов нет (srtt == 0) таймаут chain'а НЕ меняется — proceed как есть,
 *   нулевое изменение поведения до накопления статистики.
 * - Далее таймаут = clamp(srtt + 4 * rttvar, [readTimeout клиента, 60с]).
 * - Таймаут запроса даёт синтетический сэмпл clamp(timeoutUsed * 5, min, max)
 *   (в xgplayer — net/xhr.js и net/fetch.js: update(timeout * 5)); после серии
 *   таймаутов srtt растёт и следующие запросы получают более щедрый таймаут.
 *
 * Ретраи НЕ дублируются: при таймауте исходное исключение перебрасывается
 * как есть — повторные попытки остаются за существующими механизмами PinoK
 * (grace-retry #NET-GRACE и retryWithFreshUrl в VideoPlayerConfig.kt).
 *
 * Потокобезопасность: OkHttp зовёт intercept из нескольких потоков dispatcher'а,
 * состояние EWMA под synchronized на приватном lock-объекте.
 *
 * Примечание про окно сэмплов: в текущем xgplayer ограничения числа сэмплов
 * НЕТ — dynamic-timeout.js это рекурсивная EWMA без окна, поэтому здесь
 * хранится только счётчик samplesCount (диагностика), без буфера сэмплов.
 */
private class AdaptiveReadTimeoutInterceptor(
    /** Нижняя граница адаптивного таймаута — фактический readTimeout
     *  mediaHttpClient из builder (readTimeout(30, SECONDS) в onCreate). */
    private val minReadMs: Long,
    /** Верхняя граница адаптивного таймаута (60с) — деградация не растёт бесконечно. */
    private val maxReadMs: Long = 60_000L
) : Interceptor {

    /** Коэффициент сглаживания srtt (xgplayer dynamic-timeout.js:76, RFC 6298). */
    private val alpha = 0.125
    /** Коэффициент вариации rttvar (xgplayer dynamic-timeout.js:77, RFC 6298). */
    private val beta = 0.25
    /** Множитель rttvar в итоговом таймауте (xgplayer dynamic-timeout.js:78). */
    private val k = 4.0
    /** Множитель семпла при таймауте (xgplayer net/xhr.js и net/fetch.js: update(timeout * 5)). */
    private val timeoutSampleFactor = 5L

    /** Замок состояния EWMA — dispatcher OkHttp вызывает intercept параллельно. */
    private val lock = Any()

    /** Сглаженный RTT, мс. 0.0 — сэмплов ещё нет (таймаут chain'а не трогаем). */
    private var srttMs = 0.0
    /** Вариация RTT Jacobson/Karels, мс. */
    private var rttvarMs = 0.0
    /** Число обработанных сэмплов (диагностика; окна сэмплов в xgplayer нет). */
    private var samplesCount = 0

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val startedMs = SystemClock.elapsedRealtime()

        // До первого сэмпла (srtt == 0) таймаут НЕ меняем — нулевое изменение поведения.
        val timeoutUsedMs: Long = synchronized(lock) {
            if (srttMs <= 0.0) {
                0L
            } else {
                (srttMs + k * rttvarMs).toLong().coerceIn(minReadMs, maxReadMs)
            }
        }

        val effectiveChain = if (timeoutUsedMs > 0L) {
            // OkHttp 4.x: Chain.withReadTimeout принимает Int (в отличие от callTimeout — Long);
            // timeoutUsedMs клампится в 30-60с, переполнение Int невозможно.
            chain.withReadTimeout(timeoutUsedMs.toInt(), TimeUnit.MILLISECONDS)
        } else {
            chain
        }

        val response = try {
            effectiveChain.proceed(request)
        } catch (e: SocketTimeoutException) {
            // Таймаут: синтет-сэмпл и переброс ИСХОДНОГО исключения — не глотаем,
            // не ретраим внутри (ретраи делают grace-retry и retryWithFreshUrl).
            onTimeoutSample(timeoutUsedMs)
            throw e
        } catch (e: InterruptedIOException) {
            // SocketTimeoutException уже пойман выше; сюда попадает прочая
            // InterruptedIOException — синтет-сэмпл только для таймаут-варианта.
            if (e.message?.contains("timeout", ignoreCase = true) == true) {
                onTimeoutSample(timeoutUsedMs)
            }
            throw e
        }

        // proceed вернулся — заголовки получены: семпл TTFB этого медиа-запроса.
        onRealSample(SystemClock.elapsedRealtime() - startedMs)
        return response
    }

    /** Успешный ответ — реальный семпл в Jacobson/Karels (аналог update() xgplayer). */
    private fun onRealSample(sampleMs: Long) {
        if (sampleMs < 0L) return
        synchronized(lock) { updateEwma(sampleMs.toDouble()) }
    }

    /** Таймаут — синтетический сэмпл clamp(timeoutUsed * 5, minReadMs, maxReadMs). */
    private fun onTimeoutSample(timeoutUsedMs: Long) {
        val syntheticMs = (timeoutUsedMs * timeoutSampleFactor).coerceIn(minReadMs, maxReadMs)
        synchronized(lock) { updateEwma(syntheticMs.toDouble()) }
    }

    /** Jacobson/Karels EWMA: первый сэмпл — прямая инициализация, далее RFC 6298. */
    private fun updateEwma(sampleMs: Double) {
        if (srttMs <= 0.0) {
            srttMs = sampleMs
            rttvarMs = sampleMs / 2.0
        } else {
            val prevSrtt = srttMs
            srttMs = prevSrtt + alpha * (sampleMs - prevSrtt)
            rttvarMs = rttvarMs + beta * (Math.abs(sampleMs - prevSrtt) - rttvarMs)
        }
        samplesCount++
    }
}
