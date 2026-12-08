plugins {
    alias(libs.plugins.android.application)
    // kotlin-android НЕ нужен — AGP 9.0+ имеет встроенную поддержку Kotlin
    // https://kotl.in/gradle/agp-built-in-kotlin
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "re.pinok"
    compileSdk = 36

    defaultConfig {
        applicationId = "re.pinok"
        minSdk = 24
        targetSdk = 36
        // #RELEASE-V213-BUMP (14.09): bump 3→4 — следующая сборка тестера будет
        // versionCode 4 / versionName 2.1.3; манифест version.json (сейчас 3/2.1.2 →
        // APK V2.1.2) обновим отдельным релизом, когда APK 2.1.3 появится
        // на GitHub Releases (docs/UPDATER.md §1 шаг 1: манифест-код строго 4).
        // #RELEASE-V214-BUMP (14.09): bump 4→5 — подготовка к публикации Task 67
        // (#CHANNELS-HIST: channels.getHistory как рабочий путь контента канала)
        // и Task 68 (Fix #395 #IM-FAST-LIST + #NET-CANCEL-RETRY: ускорение
        // «Сообщений» ~5.5с→~2.6с). Манифест version.json (сейчас 4/2.1.3)
        // обновим отдельным релизом после сборки APK тестером и подтверждения:
        // (а) каналы показывают контент, (б) «Сообщения» грузятся быстрее.
        // #RELEASE-V215-BUMP (18.09): bump 5→6 — накопленные после V2.1.4 фиксы:
        // P0 входящие звонки (queue.subscribe на api.vk.ru, err=100, bef85d4b),
        // #FIX-CALLS-PAGING (бесконечная догрузка «Истории звонков», 46a9abaf),
        // perf Task 72 (#PERF-RPS6/#IM-PARSE-OFFMAIN/#PERF-WS-TICK — впервые
        // в релизе), уведомления (медиа-превью, 86d76200), vkid-контур
        // (accountPersonal через web.api.vk.ru, 31bd6c1b), W37 C1 «Ссылки
        // сообщества». Двухфазный релиз: version.json 6/2.1.5 с пустыми
        // apkUrl/sha256 заполним после публикации APK на GitHub Releases
        // (docs/UPDATER.md §1 шаг 5).
        // #RELEASE-V223-BUMP (2026-10-16): bump 222→223 — накопленные фиксы:
        // настройки мессенджера (шрифт/фон диалога, фиксация панели, домашний экран),
        // редактор панелей (Лента), flood-control (rps 3 + retry 6/9), навигация назад.
        // #RELEASE-V229-BUMP (2026-11-05): bump 228→229 — уведомления: единая карточка,
        // переход по уведомлению к комментарию (пост/клип), фикс лупа загрузки
        // комментариев (CancellationException при закрытии плеера).
        // #RELEASE-V232-BUMP (2026-11-19): bump 231→232 — платные видео/посты (donut),
        // пропадающие карточки с видео в группах (owners.getMainTab), улучшения PiP.
        // #RELEASE-V233-BUMP (2026-11-25): bump 232→233 — устранение регрессов:
        // имя отправителя в чатах (профили при подгрузке старых сообщений/LongPoll),
        // пустая плашка ответа (VK отдаёт reply_message стабом — добираем через
        // getByConversationMessageId, Fenrir-паритет парсера), невидимый текст плашки
        // на светлом акценте, разворачивание ответов в комментариях видео.
        // #RELEASE-V234-BUMP (2026-12-04): bump 233→234 — свободное перемещение
        // диалогов, раздел «Сообщения 2», стабильный ABR/скачки качества, размер
        // окна PiP (40-160%), длинные видео, HLS-resume, прогресс загрузки + в
        // уведомлении, авторизация 2 (переход в UI), статус-бар-иконка, надёжное
        // прикрепление файлов.
        versionCode = 235
        versionName = "2.3.5"
        buildConfigField("String", "BUILD_TIMESTAMP", "\"2026-12-04T12:00:00+03:00\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        // VK credentials — official VK Android client (client_id=2274003).
        // Required for auth via id.vk.com/auth_by_exchange_token.
        // From decompiled VK 8.178: AuthByExchangeToken.kt sends all requests
        // to this single endpoint with different grant_type values.
        buildConfigField("String", "VK_CLIENT_ID", "\"2274003\"")
        buildConfigField("String", "VK_CLIENT_SECRET", "\"hHbZxrka2uZ6jB1inYsH\"")
        buildConfigField("String", "VK_API_VERSION", "\"5.289\"")
        // #API-RU (2026-11-17): api.vk.com → api.vk.ru — российский endpoint VK (classic API methods).
        buildConfigField("String", "VK_API_HOST", "\"https://api.vk.ru\"")
        // VK OAuth endpoint (oauth.vk.com) — Implicit Grant flow, password auth, 2FA.
        // НЕ id.vk.com — id.vk.com это VK ID endpoint (только exchange_token refresh).
        buildConfigField("String", "VK_OAUTH_HOST", "\"https://oauth.vk.com\"")
        // VK ID host — PRIMARY auth endpoint (id.vk.com/auth_by_exchange_token).
        buildConfigField("String", "VK_ID_HOST", "\"https://id.vk.com\"")
        // VK Web client_id — единый canonical ID для web-token flow (audit Medium #1).
        // Значение 6287487 (vk.com desktop web) подтверждено дампом ВК.txt:
        //   6287487:get_anonym_token → anonym.eyJ...
        //   6287487:web_token        → vk1.a.XXXXX... (рабочий access_token)
        // Используется в OAuthWebViewActivity.kt (Implicit Grant flow).
        // WebTokenAuth.kt использует hardcoded WEB_APP_IDS list (7879029 + 6287487)
        // с retry — см. #49.
        buildConfigField("String", "VK_WEB_CLIENT_ID", "\"6287487\"")
        // #49: VK Web mobile client_id — m.vk.com web app (как в VK_X_3).
        // Primary в WebTokenAuth retry. БЕЗ client_secret (в отличие от desktop).
        buildConfigField("String", "VK_WEB_MOBILE_CLIENT_ID", "\"7879029\"")
        // User-Agent генерируется динамически в VkUserAgent.get() — формат
        // идентичен VK.app (SOVA RE: defpackage/C7754aaaaa.java:83).
        // Статический хардкод здесь убран: некорректное содержимое
        // (Android-Studio, smartphone вместо manufacturer/model/WxH)
        // приводило к error 15 на messages.* (VK отбрасывает по UA).
        // #ABI-ARM-ONLY (2026-10-12): собираем ТОЛЬКО ARM-архитектуры (arm64-v8a +
        // armeabi-v7a) — убираем x86/x86_64 из пакета установки. Нативные библиотеки
        // (ffmpeg-kit, WebRTC, Media3) тянули 4 ABI → APK был большой и содержал
        // x86-код, который на реальных смартфонах не используется. Пользователь:
        // «чтобы в пакете установки больше не было X86, устанавливались только
        // совместимые пакеты». x86/x86_64 живут только в эмуляторах — они больше
        // не входят в APK. Чтобы вернуть их для эмулятора — убрать abiFilters.
        ndk {
            abiFilters += setOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE",
                "/META-INF/LICENSE.txt",
                "/META-INF/NOTICE",
                "/META-INF/NOTICE.txt",
                "META-INF/*.kotlin_module"
            )
        }
    }

    androidResources {
        // Support for Cyrillic in resources
        generateLocaleConfig = false
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    // AndroidX core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // #SESSION-COOKIES-BG-REFRESH: ProcessLifecycleOwner — cookie sync на app foreground.
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.documentfile)

    // Compose (BOM-managed)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.runtime)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Fragment (BiometricPrompt requires FragmentActivity)
    implementation(libs.androidx.fragment.ktx)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // Security / EncryptedSharedPreferences
    implementation(libs.androidx.security.crypto)

    // Волна 46 #UPDATER-SIGNING: BouncyCastle (легковесный API, без провайдера) —
    // ed25519-верификация подписи манифеста обновлений (UpdaterSigning.kt).
    implementation(libs.bcprov)

    // Biometric
    implementation(libs.androidx.biometric)

    // WebKit (OAuth WebView fallback)
    implementation(libs.androidx.webkit)

    // Browser (Chrome Custom Tabs — OAuth via external browser to bypass "direct auth" block)
    implementation(libs.androidx.browser)

    // O1 #PERF-BASELINE (Task 77): ProfileInstallReceiver - priyom broadcast ot BaselineProfileRule.
    // Bez etoy zavisimosti generaciya baseline-prof.txt padayet s "save profile broadcast event was not received".
    implementation(libs.androidx.profileinstaller)

    // OkHttp
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    // #BROTLI-INTERCEPTOR: OkHttp 4.12 не умеет декодировать brotli/zstd ответы.
    // VK WAF проверяет Accept-Encoding: 'gzip, deflate, br, zstd' (Chrome шлёт это).
    // Без brotli interceptor PinoK шлёт только 'gzip' → WAF рвёт соединение (✗NET).
    implementation(libs.okhttp.brotli)

    // Coil 3
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    // Fix #229: анимированные стикеры (GIF + animated WebP декодеры).
    implementation(libs.coil.gif)
    // Fix #IM-REACTIONS-SVG: реакции VK рендерятся из SVG (vkuserphoto.ru) — без
    // SvgDecoder картинки реакций не декодировались, оставался юникод-фолбек.
    implementation(libs.coil.svg)

    // #STICKER-LOTTIE: lottie-compose — рендер VK TGS-стикеров (gzipped Lottie JSON).
    // Coil не декодирует Lottie → .tgs/.json пропускался и стикер рисовался
    // статичным PNG. AnimatedStickerView скачивает .tgs, gunzip, парсит
    // LottieComposition, проигрывает через LottieAnimation (loop forever).
    implementation(libs.lottie.compose)

    // Gson
    implementation(libs.gson)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Media3
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.database)
    // Fix #68: HLS для VK audio (index.m3u8?siren=1) и video (video.m3u8).
    implementation(libs.androidx.media3.exoplayer.hls)
    // DASH: видео, где VK отдаёт только .mpd / dash_ondemand / dash_sep (без mp4/hls).
    implementation(libs.androidx.media3.exoplayer.dash)

    // §42.12 P0 #2: ffmpeg-kit-audio — Siren→AAC транскодер.
    // Audio-only build (~15-20 MB). Расшифровывает VK Siren (G.722.1) офлайн.
    // Без этой зависимости siren-треки кэшируются как .ts (codec=siren) и
    // стримятся онлайн — Wi-Fi бейдж в UI. С ней — транскодируются в .m4a (aac),
    // играют офлайн.
    implementation(libs.ffmpeg.kit.audio)

    // §37.12 Phase 5: CameraX для записи клипов (ClipCreateScreen).
    // Preview + VideoCapture (Recorder/FileOutputOptions). minSdk 24 совместим.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.video)

    // #SESSION-COOKIES-BG-REFRESH: WorkManager — periodic background cookie sync
    // (CookieRefreshWorker, каждые 6ч). Ловит ротэйты remixsid/p/remixnsid пока
    // app в фоне, чтобы silentRefreshViaRemixsid не слал стейловые cookies.
    implementation(libs.androidx.work.runtime.ktx)

    // #CALLS: WebRTC (org.webrtc.* API) от Stream — голосовые/видеозвонки.
    implementation(libs.webrtc)

    // #ARCH-CONTAINERS (Этап 1.1): контрактный слой контейнеров-разделов.
    implementation(project(":contracts"))

    // #ARCH-CONTAINERS (Этап 1.2-а): общий core-слой (AppLog, BuildStamp, утилиты).
    implementation(project(":core:common"))

    // #ARCH-CONTAINERS (Этап 1.2-б): сетевой слой (сигналинг звонков, декодер
    // conversation params). Остальной сетевой слой пока в :app (см. контейнеры.план.md).
    implementation(project(":core:network"))

    // #ARCH-CONTAINERS (Этап 1.2-в): медиа-хелперы (AudioRouteLogger,
    // PlaybackPositionStore, DocumentFileStorage и др.). Плеер/download-менеджеры
    // пока в :app (см. контейнеры.план.md, Этап 1.5).
    implementation(project(":core:media"))

    // #ARCH-DATA (Task 20): data-слой (SovaPrefs/Snapshot) переехал в :core:data.
    // Этап 3.7-1: весь пакет re.pinok.data.model (Models/PhotoSizes/VideoQuality/
    // VkAccountModels) тоже в :core:data (пакет сохранён — потребители без правок).
    implementation(project(":core:data"))

    // Этап 3.7-1 (решение пользователя): универсальные compose-компоненты
    // (ErrorView) — дом для ядра и всех контейнеров.
    implementation(project(":core:ui"))

    // #ARCH-CONTAINERS (Этап 1.3): контейнер-пионер звонков (WebRtcEngine,
    // VideoTextureRenderer, CallModels, CallsContainer). Пакеты прежние —
    // потребители в :app (CallScreen и пр.) резолвятся без правок кода.
    implementation(project(":feature:calls"))

    // #ARCH-CONTAINERS (Этап 1.5-а): контейнер фото — PhotosContainer (NavEntry
    // «Фото» + AttachmentRenderer "photos_inline") и компосабл-рендерер
    // фото-вложений PhotosInlineRenderer (хост-маппинг в ChatDetailScreen).
    implementation(project(":feature:photos"))

    // #ARCH-CONTAINERS (Этап 1.5-б): контейнер аудио — AudioContainer (NavEntry
    // «Эквалайзер» + SettingsSection "settings_audio" + AttachmentRenderer
    // "audio_inline") и компосабл-рендерер аудио-вложений AudioInlineRenderer
    // (хост-маппинг в ChatDetailScreen).
    implementation(project(":feature:audio"))
}
