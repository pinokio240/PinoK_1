package re.pinok.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import re.pinok.BuildConfig
// #IN-APP-UPDATER: BuildStamp живёт в core:common (re.pinok.BuildStamp) — без
// импорта строка «Штамп сборки» в UpdateTab давала Unresolved reference (:4285).
import re.pinok.BuildStamp
import re.pinok.SovaApp
import re.pinok.contracts.ContainerRegistry
import re.pinok.contracts.SettingsSection
import re.pinok.data.SovaPrefsBackup
import re.pinok.data.SovaPrefsCrypto
import re.pinok.data.local.SovaPrefs
import re.pinok.data.local.AudioFormat
import re.pinok.data.local.AudioQuality
import re.pinok.data.model.DownloadState
import re.pinok.data.model.DownloadStatus
import re.pinok.data.model.Track
// #SETTINGS-FIX (P2-5): BFF-модель настроек для EmailNotifyCard. Имя SettingsSection
// уже занято контрактом re.pinok.contracts.SettingsSection (импорт выше) — алиас.
import re.pinok.data.model.SettingsParam
import re.pinok.data.model.SettingsSection as BffSettingsSection
import re.pinok.ui.theme.SovaColors
// #CTRL-COLOR (2026-12-21): пресеты цвета контролов видео-плеера (карточка в разделе «Видео»).
import re.pinok.ui.videoplayer.VideoControlsTheme
import re.pinok.util.AppLog
import re.pinok.ui.screens.calls.CameraTestScreen
// #PUSH-CHECK (2026-12-19): самодиагностика push-конвейера — UI-агностный
// checker из пакета realtime (permission/каналы/importance/FSI/Doze + тест).
import re.pinok.realtime.PushHealthChecker
import re.pinok.realtime.PushHealthItem
// Fix #391 #IN-APP-UPDATER (волна 29-i): модель/менеджер обновлений — вкладка «Обновления».
import re.pinok.updater.UpdateInfo
import re.pinok.updater.UpdaterManager
import re.pinok.updater.UpdaterUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Wifi
// #PUSH-CHECK (2026-12-19): иконки карточки «Диагностика push-уведомлений»
// (PushDiagnosticsCard во вкладке «Уведомления»). Refresh — filled-вариант:
// outlined.Refresh (строка ниже) уже используется в этом файле ранее.
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
// #POWER-GRAPH (2026-12-19): иконки раздела «Энергопотребление» (#POWER-TAB).
// Extended-набор подключён в app/build.gradle.kts:175 (libs.material-icons-extended);
// BatteryAlert (ниже) и Refresh (filled/outlined) уже были в файле — добавляем минимум.
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Shield
// Fix #391 #IN-APP-UPDATER: иконка вкладки «Обновления» (system update — тренд системных настроек).
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VideoLibrary
// Волна 43 #UPDATER-SOURCE: иконка жёлтого баннера недоверия кастомному источнику обновлений.
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Delete
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.text.DecimalFormat
import java.io.File
// #CALLS-Z (2026-09-05, Этап З): серверные тумблеры/персональные настройки + дефолты устройств.
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.first
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

// ══════════════════════════════════════════════════════════════════════
//  #245 (settings tabs): разбиение длинного списка настроек на вкладки.
//
//  Раньше SettingsScreen был единым LazyColumn с 9 секциями (~50 строк
//  ToggleRow) — пользователю приходилось скроллить экраны, чтобы найти
//  нужный переключатель. Теперь каждая группа вынесена в отдельную вкладку
//  PrimaryScrollableTabRow + HorizontalPager (swipe между вкладками).
//
//  Вкладки:
//    1. Интерфейс  — тема/акцент/шрифт/анимация/стикеры
//    2. Новости    — реклама/репосты/промо
//    3. Сообщения  — все msg* настройки (DNF, multi-select, swipe reply…)
//    4. Музыка     — качество/фон/авто-кэш аудио/скачанные аудио
//    5. Видео      — скачанные видео + путь
//    6. Сеть       — SSL/away/adblock/web-api-шлюз
//    7. Приватность — device mask/anti-telemetry/last seen
//    8. Защита     — PIN/биометрия/on-background
//    9. Логирование — toggle показа плавающего значка логов (кнопка ВКЛ/ВЫКЛ)
// ══════════════════════════════════════════════════════════════════════

/**
 * Группа настроек. Порядок значений определяет порядок вкладок в TabRow.
 * Иконки — Material Outlined (для консистентности с остальным UI).
 */
private enum class SettingsTab(
    val label: String,
    val icon: ImageVector,
) {
    INTERFACE("Интерфейс", Icons.Outlined.Palette),
    NEWS("Новости", Icons.Outlined.Newspaper),
    MESSAGES("Сообщения", Icons.AutoMirrored.Outlined.Chat),
    MUSIC("Музыка", Icons.Outlined.MusicNote),
    // #OFFLINE-TAB: управление офлайн-кэшем аудио — путь, формат (M4A/MP3),
    // «Очистить всё», «Загрузить всё» (sequential queue, Fix #265).
    OFFLINE("Офлайн", Icons.Outlined.CloudOff),
    // #POWER-TAB (2026-12-20): «Энергопотребление» — самостоятельная вкладка
    // (перенос секции #POWER-GRAPH из Офлайна по заказу пользователя).
    POWER("Энергопотребление", Icons.Outlined.BatteryStd),
    VIDEO("Видео", Icons.Outlined.VideoLibrary),
    NETWORK("Сеть", Icons.Outlined.Cloud),
    // Fix #298: вкладка «Уведомления» — быстрый доступ к push-настройкам
    // + переход к полному экрану NotificationSettingsScreen.
    NOTIFICATIONS("Уведомления", Icons.Outlined.Notifications),
    // Fix #337: «Редактор панелей» — настройка боковой и нижней панелей
    // (включение/выключение кнопок + смена порядка).
    PANELS("Редактор панелей", Icons.Outlined.DashboardCustomize),
    PRIVACY("Приватность", Icons.Outlined.Shield),
    SECURITY("Защита", Icons.Outlined.Lock),
    LOGGING("Логирование", Icons.Outlined.BugReport),
    // Волна 45 #SETTINGS-EXPORT: вкладка «Данные» — экспорт/импорт ВСЕХ настроек
    // (DataStore SovaPrefs → JSON через SAF). Сценарий-спутник отката версии:
    // Android стирает данные приложения при удалении, экспорт — единственный
    // способ вернуть настройки/закладки/сессию после переустановки.
    DATA("Данные", Icons.Outlined.DownloadForOffline),
    // Fix #391 #IN-APP-UPDATER (волна 29-i): вкладка «Обновления» — проверка
    // version.json из репозитория, скачивание/установка APK, откат на предыдущие
    // версии, ручное скачивание в браузере. ПЕРЕД AUTHOR (AUTHOR остаётся
    // последней ядерной вкладкой — заказ волны 29).
    UPDATE("Обновления", Icons.Outlined.SystemUpdate),
    // #SETTINGS-DOMAINS (2026-10-14): вкладка «Домены VK» — настройки VK-доменов
    // (.com/.ru). Раньше были отдельным экраном / шестерёнкой на входе; теперь
    // доступны всегда как вкладка в главном экране настроек (в т.ч. гостевой режим).
    DOMAINS("Домены VK", Icons.Outlined.Public),
    // #SETTINGS-DEVTAB (2026-10-14): вкладка «Разработка» — инструменты для
    // разработки/экспериментальных функций (тумблер «Музыка 2» и др.).
    DEVELOPMENT("Разработка", Icons.Outlined.Build),
    // #TASK-14-AUDIO-UI: вкладка «Аудио» — browser headers для web.api.vk.ru
    // (audio.* методы). VK WAF проверяет их наличие; defaults — из HAR #53
    // (Chrome 156). Содержимое: 6 OutlinedTextField + кнопка «Сбросить к defaults».
    AUDIO("headers", Icons.Outlined.Headphones),
    // #CALLS-PERM-TAB (2026-10-15): отдельная вкладка «Разрешения» — запрос любого
    // разрешения вручную (микрофон/камера/уведомления/BT/«Все файлы») + статус.
    PERMISSIONS("Разрешения", Icons.Outlined.Lock),
    AUTHOR("Автор", Icons.Filled.Person),
    // #ARCH-CONTAINERS (Этап 1.4): ядерная вкладка CALLS («Звонки») убрана из
    // enum — вкладка настроек звонков приходит из реестра (SettingsSection
    // контейнера :feature:calls, route "settings_calls", order 90). Контент
    // рендерит ХОСТ: CallsTab остаётся в :app (SovaPrefs недоступен
    // фиче-модулю) — см. hostSettingsContentFor(). Без контейнера вкладки нет,
    // ядерные вкладки не меняются. Дублей быть не должно: одна секция — одна
    // вкладка (ядро в enum больше не рисует).
    // #ARCH-CONTAINERS (Этап 1.5-б): ядерная вкладка EQUALIZER («Эквалайзер»)
    // убрана из enum по той же схеме — вкладка приходит из реестра
    // (SettingsSection контейнера :feature:audio, route "settings_audio",
    // order 80 — до «Звонки»). Контент рендерит ХОСТ: EqualizerTab остаётся
    // в :app (EqualizerFeatureFlags читает SovaApp/EqualizerHelper — data-слой
    // фиче-модулю недоступен). ВИДИМОЕ ОТЛИЧИЕ (механизм 1.4): контейнерные
    // секции всегда ПОСЛЕ ядерных вкладок — «Эквалайзер» теперь после «Автор»,
    // а не между «Офлайн» и «Видео» (как «Звонки» в drawer на 1.4).
}

@Composable
private fun AuthorTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Ссылки") }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val uri = Uri.parse("https://vk.ru/pluton_tut")
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Автор",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "vk.ru/pluton_tut",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val uri = Uri.parse("https://vk.ru/pluton240")
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Группа",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "vk.ru/pluton240",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // #SETTINGS-DOMAINS (2026-10-14): карточка «Настройки доменов VK» в AuthorTab
        // УБРАНА — домены VK теперь отдельная вкладка (SettingsTab.DOMAINS) в верхнем
        // ряду настроек, доступная всегда (в т.ч. гостевой режим). Дубль не нужен.
    }
}

// ═════════════════════════════════════════════════════════════════════
//  #ARCH-CONTAINERS (Этап 1.4): объединённый список страниц настроек
//
//  Страница = ядерная (enum SettingsTab — собственность хоста, НЕИЗМЕННО)
//  либо контейнерная (SettingsSection из реестра, появляется ТОЛЬКО пока
//  контейнер зарегистрирован). Ключ — сумма типов: enum-имя для ядерных,
//  route-строка для контейнерных. PrimaryScrollableTabRow и HorizontalPager
//  строятся из ОДНОГО списка pages → индексы pager'а всегда согласованы.

/**
 * Дескриптор страницы настроек. Контент НЕ захватывается сюда (иначе
 * remember-страницы закэшировали бы устаревший Snapshot s) — контент
 * резолвится при рендере: Core → when(tab), Container → hostSettingsContentFor.
 */
private sealed class SettingsPage(val key: String, val label: String, val icon: ImageVector?) {
    /** Ядерная вкладка (enum SettingsTab). */
    class Core(val tab: SettingsTab) : SettingsPage("core:${tab.name}", tab.label, tab.icon)

    /** Вкладка контейнера (SettingsSection из реестра). */
    class Container(val section: SettingsSection) : SettingsPage(
        "container:${section.route}", section.title, hostSettingsIconFor(section.route),
    )
}

/**
 * route SettingsSection → иконка (контракты без compose — иконку мапит хост,
 * как NavEntry.iconKey в drawer). "settings_calls" → иконка прежней ядерной
 * вкладки «Звонки» (Icons.Filled.Call), "settings_audio" → иконка прежней
 * ядерной вкладки «Эквалайзер» (Icons.Outlined.Equalizer) — UI выглядит как
 * раньше. Неизвестный route → нейтральная иконка (расширение) — НЕ падаем.
 */
private fun hostSettingsIconFor(route: String): ImageVector = when (route) {
    "settings_calls" -> Icons.Filled.Call
    "settings_audio" -> Icons.Outlined.Equalizer
    else -> Icons.Outlined.Extension
}

/**
 * route SettingsSection → контент хоста. Компосаблы настроек остаются в :app
 * (SovaPrefs/SovaApp недоступны фиче-модулю) — хост-маппинг route → компосабл,
 * тот же паттерн, что NavEntry.route → destination в SovaNavHost.
 * Неизвестный route → null (страница-заглушка + предупреждение в лог).
 */
private fun hostSettingsContentFor(route: String): (@Composable (SovaPrefs.Snapshot, SovaApp, CoroutineScope) -> Unit)? =
    when (route) {
        "settings_calls" -> { s, app, scope -> CallsTab(s, app, scope) }
        // #ARCH-CONTAINERS (Этап 1.5-б): контент вкладки «Эквалайзер» —
        // компосабл EqualizerTab остаётся в :app (EqualizerFeatureFlags/
        // EqualizerHelper — SovaApp + data.model, фиче-модулю недоступны);
        // параметров вкладка не принимает — лямбда игнорирует s/app/scope.
        "settings_audio" -> { _, _, _ -> EqualizerTab() }
        else -> null
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onOpenNotificationSettings: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    // §PROFILE-P4: VK-приватность на BFF (PrivacySettingsScreen) и
    // самостоятельный чёрный список (BlacklistScreen) — тот же
    // callback-паттерн навигации, что и onOpenNotificationSettings.
    onOpenPrivacySettings: () -> Unit = {},
    onOpenBlacklist: () -> Unit = {},
    // IMP-FEED-2: экран «Скрытые источники» (менеджер мьютов ленты,
    // newsfeed.getBanned/unban) — тот же callback-паттерн навигации.
    onOpenHiddenSources: () -> Unit = {},
) {
    val app = SovaApp.get()
    val snap by app.prefs.data.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // #NULL-EXPLICIT (Этап А null-политики): snapshot ещё не пришёл
    // (collectAsState initial = null) — до первого значения prefs экран не
    // рисуем. Ранее `snap ?: return`; теперь ранний выход явно, захват в val
    // — для smart-cast (делегированное свойство не приводится).
    val s = snap
    if (s == null) return

    // #ARCH-CONTAINERS (Этап 1.4): ядерные вкладки (enum, порядок прежний) +
    // контейнерные секции после них (по order). Реестр не реактивен — читаем
    // при построении composition (контракт ContainerRegistry).
    val containerSections = remember {
        ContainerRegistry.find<SettingsSection>().sortedBy { it.order }
    }
    val tabs = SettingsTab.entries
    // #SETTINGS-CALLS-TOGGLE (2026-10-14): при выключенном kill-switch звонков
    // контейнерная вкладка «Звонки» (SettingsSection route "settings_calls")
    // НЕ добавляется в список вкладок — раздел настроек звонков скрыт целиком.
    val callsActive = s.callsEnabled
    val pages = remember(containerSections, callsActive) {
        buildList {
            tabs.forEach { add(SettingsPage.Core(it)) }
            containerSections
                .filter { callsActive || it.route != "settings_calls" }
                .forEach { add(SettingsPage.Container(it)) }
        }
    }
    // #UPDATER-BANNER-DISMISS: тап-переход «баннер → вкладка Обновлений»
    // (UpdateDeepLink) убран — тап по баннеру теперь просто скрывает его;
    // пейджер всегда стартует с первой вкладки.
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = pagerState.currentPage,
            edgePadding = 0.dp,
        ) {
            pages.forEachIndexed { index, page ->
                Tab(
                    selected = pagerState.currentPage == index,
                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                    text = { Text(page.label, maxLines = 1) },
                    icon = {
                        // Контейнерные секции могут быть без иконки — не падаем.
                        if (page.icon != null) Icon(page.icon, contentDescription = null)
                    },
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (val p = pages[page]) {
                is SettingsPage.Core -> when (p.tab) {
                    SettingsTab.INTERFACE -> InterfaceTab(s, app, scope)
                    SettingsTab.NEWS -> NewsTab(s, app, scope, onOpenHiddenSources)
                    SettingsTab.MESSAGES -> MessagesTab(s, app, scope)
                    SettingsTab.MUSIC -> MusicTab(s, app, scope, context)
                    SettingsTab.OFFLINE -> OfflineTab(s, app, scope, context)
                    // #POWER-TAB (2026-12-20): вкладка «Энергопотребление» —
                    // PowerSection вынесен из Офлайна.
                    SettingsTab.POWER -> PowerTab(context)
                    SettingsTab.VIDEO -> VideoTab(s, app, scope, context)
                    SettingsTab.NETWORK -> NetworkTab(s, app, scope)
                    SettingsTab.NOTIFICATIONS -> NotificationsTab(s, app, scope, onOpenNotificationSettings, onOpenBlacklist)
                    SettingsTab.PANELS -> PanelEditorTab(s, app, scope)
                    SettingsTab.PRIVACY -> PrivacyTab(s, app, scope, onOpenPrivacySettings)
                    SettingsTab.SECURITY -> SecurityTab(s, app, scope, onOpenDevices)
                    SettingsTab.LOGGING -> LoggingTab(s, app, scope)
                    // Волна 45 #SETTINGS-EXPORT: вкладка «Данные» (экспорт/импорт настроек).
                    SettingsTab.DATA -> DataTab(app, scope)
                    // Fix #391 #IN-APP-UPDATER: вкладка «Обновления» (перед AUTHOR).
                    SettingsTab.UPDATE -> UpdateTab(s, app, scope)
                    // #SETTINGS-DOMAINS (2026-10-14): вкладка «Домены VK» — настройки
                    // доменов доступны всегда как вкладка в главном экране настроек
                    // (в т.ч. гостевой режим). Контент общий с отдельным экраном.
                    SettingsTab.DOMAINS -> AuthDomainsContent(snackbar = remember { SnackbarHostState() })
                    // #SETTINGS-DEVTAB (2026-10-14): вкладка «Разработка» — экспериментальные
                    // инструменты/тумблеры (Музыка 2 перенесён из AuthorTab).
                    SettingsTab.DEVELOPMENT -> DevTab(s, app, scope)
                    // #TASK-14-AUDIO-UI: вкладка «Аудио» — browser headers для
                    // web.api.vk.ru (audio.* методы).
                    SettingsTab.AUDIO -> AudioTab(s, app, scope)
                    SettingsTab.PERMISSIONS -> PermissionsTab()
                    SettingsTab.AUTHOR -> AuthorTab(s, app, scope)
                }
                is SettingsPage.Container -> {
                    // #ARCH-CONTAINERS (Этап 1.4): контент контейнерной вкладки —
                    // по host-маппингу route → компосабл (CallsTab остаётся в :app).
                    val content = hostSettingsContentFor(p.section.route)
                    if (content == null) {
                        // Graceful: секция есть, хост-маппинга нет — заглушка, не падаем.
                        LaunchedEffect(p.section.route) {
                            AppLog.w(
                                "SettingsScreen",
                                "CONTAINERS: SettingsSection route '${p.section.route}' не поддержан хостом — показана заглушка",
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item { SectionHeader(p.section.title) }
                            item {
                                Text(
                                    "Раздел предоставлен контейнером и будет доступен после обновления хоста.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        content(s, app, scope)
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Разработка
// ══════════════════════════════════════════════════════════════════════
/**
 * #SETTINGS-DEVTAB (2026-10-14): вкладка «Разработка» — инструменты для
 * разработчика и экспериментальные функции. Содержит тумблер «Музыка 2»
 * (перенесён из AuthorTab, где был в секции «Модули»).
 */
@Composable
private fun DevTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Экспериментальные функции") }
        item {
            // #MUSIC2-TOGGLE: вкл/выкл контейнера «Музыка 2». По умолчанию ВЫКЛЮЧЕН.
            // Выключает пункт «Музыка 2» в меню/панели навигации (см. SovaNavHost).
            ToggleRow(
                title = "Музыка 2",
                subtitle = "Новый контейнер музыки (обособленный от старого). Вкл — по умолчанию выключен.",
                checked = s.music2Enabled,
            ) { v -> scope.launch { app.prefs.setMusic2Enabled(v) } }
        }
        item {
            // #MESSAGES2-TOGGLE (2026-12-01): дубль раздела «Сообщения» — «Сообщения 2».
            // По умолчанию ВЫКЛЮЧЕН. Когда включён — пункт «Сообщения 2» появляется в
            // боковой панели (тот же список диалогов, что и «Мессенджер», см. SovaNavHost).
            ToggleRow(
                title = "Сообщения 2",
                subtitle = "Дубль раздела «Сообщения» (тот же список диалогов) отдельным пунктом в боковой панели. Вкл — по умолчанию выключен.",
                checked = s.messages2Enabled,
            ) { v -> scope.launch { app.prefs.setMessages2Enabled(v) } }
        }
        item {
            // #SETTINGS-DEVTAB (2026-10-14): глобальный kill-switch звонков. По умолчанию
            // ВЫКЛЮЧЕН. Когда выключен — скрывает весь функционал звонков: кнопки
            // аудио/видео в чатах, раздел «Звонки» в настройках/меню, входящий оверлей.
            ToggleRow(
                title = "Звонки",
                subtitle = "Вкл — включить все звонки (аудио/видео). Выкл (по умолчанию) — скрыть раздел звонков и все кнопки аудио/видео-вызовов в интерфейсе.",
                checked = s.callsEnabled,
            ) { v -> scope.launch { app.prefs.setCallsEnabled(v) } }
        }
        item {
            // #AUTH2 (2026-10-17): «Авторизация 2» — альтернативный WebView-флоу входа
            // (по образцу vk-lite-auth: m.vk.ru в WebView, чтение web_token из localStorage).
            // Default true (2026-10-20) — тумблер включён, пока пользователь не выключил.
            // Применяется к ручному входу (не к silent re-login).
            ToggleRow(
                title = "Авторизация 2",
                subtitle = "Вкл — WebView-вход как в vk-lite (VK сам принимает номер/пароль/2FA). Выкл — прежний WebView-вход. Не влияет на авто-вход.",
                checked = s.authV2Enabled,
            ) { v -> scope.launch { app.prefs.setAuthV2Enabled(v) } }
        }
        item {
            // #TASK-7-LOGGER-UI: «Беспрерывное логирование» — file-based лог,
            // переживает краш процесса. Тумблер + 3 кнопки (Отправить/Очистить/Сохранить).
            // Контракт с субагентом 6-LOGGER-INFRA: re.pinok.util.PersistentLogger
            // (setEnabled/getLogFile/getLogSize/clearLog). Pref-флаг persistLogEnabled.
            // ════════════════════════════════════════════════════════════════
            SectionHeader("Беспрерывное логирование")
        }
        item {
            ToggleRow(
                title = "Беспрерывное логирование",
                subtitle = "Записывает полный лог в файл (переживает краш). Внимание: быстро расходует место.",
                checked = s.persistLogEnabled,
            ) { enabled ->
                // Сначала persist в DataStore (для следующего старта), затем
                // мгновенный вкл/выкл в PersistentLogger (текущий процесс).
                scope.launch { app.prefs.setPersistLogEnabled(enabled) }
                re.pinok.util.PersistentLogger.setEnabled(enabled)
            }
        }
        if (s.persistLogEnabled) {
            item {
                // Размер + 3 кнопки. Размер обновляется при входе в секцию
                // (LaunchedEffect) и после Очистить (локальный стейт).
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        val logSize = remember { mutableLongStateOf(0L) }
                        LaunchedEffect(Unit) {
                            logSize.longValue = re.pinok.util.PersistentLogger.getLogSize()
                        }
                        Text(
                            "Размер лога: ${logSize.longValue / 1024} KB",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Кнопка 1: Отправить лог (share sheet через FileProvider).
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val file = re.pinok.util.PersistentLogger.getLogFile()
                                    if (file != null && file.exists()) {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file,
                                        )
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, "PinoK persistent log")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(intent, "Отправить лог")
                                        )
                                    } else {
                                        Toast.makeText(context, "Лог пуст", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) { Text("Отправить") }

                            // Кнопка 2: Очистить лог.
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    re.pinok.util.PersistentLogger.clearLog()
                                    logSize.longValue = 0L
                                    Toast.makeText(context, "Лог очищен", Toast.LENGTH_SHORT).show()
                                },
                            ) { Text("Очистить") }

                            // Кнопка 3: Сохранить в Downloads (pinok_log_<ts>.txt).
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    val file = re.pinok.util.PersistentLogger.getLogFile()
                                    if (file != null && file.exists()) {
                                        try {
                                            val timestamp = System.currentTimeMillis()
                                            val dest = File(
                                                Environment.getExternalStoragePublicDirectory(
                                                    Environment.DIRECTORY_DOWNLOADS
                                                ),
                                                "pinok_log_$timestamp.txt",
                                            )
                                            file.copyTo(dest, overwrite = true)
                                            Toast.makeText(
                                                context,
                                                "Сохранено: ${dest.absolutePath}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        } catch (e: Exception) {
                                            // API 29+: прямой доступ к public Downloads ограничен
                                            // (нужен MediaStore). Фолбэк — поделиться через кнопку «Отправить».
                                            Toast.makeText(
                                                context,
                                                "Не удалось сохранить: ${e.message}",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    } else {
                                        Toast.makeText(context, "Лог пуст", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) { Text("Сохранить") }
                        }
                    }
                }
            }
        }
        // #FORCE-REFRESH-KEYS (2026-12-16) кнопка принудительного обновления ключей (без logout)
        // — кнопка в раздел «Разработка» (SettingsTab.DEVELOPMENT). Инициирует
        // ExchangeAuthRepository.forceRefreshAuthKeys(): validate (auth.getExchangeToken)
        // + silent refresh (Path 1.5 / WEB-MECHANISM), БЕЗ logout / чистки cookies /
        // регенерации device_id. Подробности и гарантии — в KDoc функции.
        item { SectionHeader("Ключи доступа") }
        item {
            var showConfirm by remember { mutableStateOf(false) }
            var refreshing by remember { mutableStateOf(false) }
            // #FORCE-REFRESH-KEYS confirm dialog — текст соответствует запросу пользователя.
            if (showConfirm) {
                AlertDialog(
                    onDismissRequest = { showConfirm = false },
                    title = { Text("Обновить ключи авторизации?") },
                    text = {
                        Text(
                            "Будет выполнено принудительное обновление всех обновляемых " +
                                "ключей доступа. Выход из аккаунта не требуется. Продолжить?",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !refreshing,
                            onClick = {
                                showConfirm = false
                                refreshing = true
                                scope.launch {
                                    val result = try {
                                        app.exchangeAuthRepository.forceRefreshAuthKeys()
                                    } catch (e: Exception) {
                                        re.pinok.util.AppLog.w(
                                            "SettingsScreen",
                                            "#FORCE-REFRESH-KEYS: exception — ${e.message}",
                                        )
                                        re.pinok.auth.exchange.ForceRefreshResult(
                                            tokenRefreshed = false,
                                            tokenValid = false,
                                            message = "Ошибка обновления: ${e.message ?: "unknown"}. " +
                                                "Авторизация не затронута.",
                                        )
                                    }
                                    refreshing = false
                                    Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                                }
                            },
                        ) { Text("Обновить") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showConfirm = false }) { Text("Отмена") }
                    },
                )
            }
            // #FORCE-REFRESH-KEYS-UI (2026-12-18) кнопка приведена к общему стилю
            // пунктов настроек — тот же паттерн, что у «Сменить PIN-код» (SecurityTab),
            // «Оптимизация батареи» (MusicTab) и «Настройки приватности VK» (PrivacyTab):
            // Card(clickable) → Row(padding 16.dp) → Icon(primary) → Spacer(16.dp) →
            // Column(weight) { title bodyLarge + FontWeight.Medium; subtitle bodySmall
            // onSurfaceVariant } → trailing chevron / spinner.
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !refreshing) { showConfirm = true },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Обновление ключей авторизации принудительно (в ручную)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Принудительно обновляет все обновляемые ключи доступа " +
                                "без выхода из аккаунта.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Аудио
// ══════════════════════════════════════════════════════════════════════
/**
 * #TASK-14-AUDIO-UI (Task 14-AUDIO-UI): вкладка «Аудио» — browser headers для
 * web.api.vk.ru (audio.* методы). VK WAF проверяет наличие sec-ch-ua/sec-gpc/
 * priority; без них WAF возвращает decoy-ответ err=3 "Unknown
 * method passed" (см. worklog Task #HAR-53-DECODE). Defaults — из HAR #53
 * (Chrome 156 на Windows). Accept-Encoding НЕ включён — управляется
 * WebAcceptEncodingInterceptor (хардкод "gzip, deflate, br").
 *
 * Контракт с готовой инфраструктурой SovaPrefs (не правим — уже реализовано):
 *   snapshot-поля: audioSecChUa / audioSecChUaMobile / audioSecChUaPlatform /
 *                   audioSecGpc / audioPriority
 *   setters:       setAudioSecChUa(v) / setAudioSecChUaMobile(v) /
 *                   setAudioSecChUaPlatform(v) / setAudioSecGpc(v) /
 *                   setAudioPriority(v) (suspend)
 *   reset:         resetAudioHeaders() — сброс всех 5 полей к defaults.
 *
 * Паттерн: write-through — каждое нажатие клавиши сразу пишет в SovaPrefs
 * (через scope.launch, см. DevTab). Локальный стейт для отзывчивости UI:
 * DataStore пишет асинхронно, локальный mutableStateOf отображает введённое
 * сразу. Ключ remember — snapshot-значение (после resetAudioHeaders локальный
 * стейт синхронизируется с defaults автоматически).
 */
@Composable
private fun AudioTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    // Локальный стейт для каждого поля (write-through).
    var secChUa by remember(s.audioSecChUa) { mutableStateOf(s.audioSecChUa) }
    var secChUaMobile by remember(s.audioSecChUaMobile) { mutableStateOf(s.audioSecChUaMobile) }
    var secChUaPlatform by remember(s.audioSecChUaPlatform) { mutableStateOf(s.audioSecChUaPlatform) }
    var secGpc by remember(s.audioSecGpc) { mutableStateOf(s.audioSecGpc) }
    var priority by remember(s.audioPriority) { mutableStateOf(s.audioPriority) }
    // #DEAD-CODE-REMOVAL (2026-10-27): audioAcceptEncoding удалён — WebAcceptEncodingInterceptor
    // хардкодит "gzip, deflate, br" и всегда overwrite, поле в HTTP-запрос не попадало.

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("headers") }
        item {
            Text(
                "Browser headers для web.api.vk.ru (audio.* методы). " +
                    "VK WAF проверяет их наличие. Defaults — из HAR #53 (Chrome 156). " +
                    "Меняйте если VK обновил требования (например Chrome 157).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(
                value = secChUa,
                onValueChange = { v ->
                    secChUa = v
                    scope.launch { app.prefs.setAudioSecChUa(v) }
                },
                label = { Text("Sec-CH-UA") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = secChUaMobile,
                onValueChange = { v ->
                    secChUaMobile = v
                    scope.launch { app.prefs.setAudioSecChUaMobile(v) }
                },
                label = { Text("Sec-CH-UA-Mobile") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = secChUaPlatform,
                onValueChange = { v ->
                    secChUaPlatform = v
                    scope.launch { app.prefs.setAudioSecChUaPlatform(v) }
                },
                label = { Text("Sec-CH-UA-Platform") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = secGpc,
                onValueChange = { v ->
                    secGpc = v
                    scope.launch { app.prefs.setAudioSecGpc(v) }
                },
                label = { Text("Sec-GPC") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = priority,
                onValueChange = { v ->
                    priority = v
                    scope.launch { app.prefs.setAudioPriority(v) }
                },
                label = { Text("Priority") },
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedButton(
                onClick = {
                    scope.launch { app.prefs.resetAudioHeaders() }
                    Toast.makeText(context, "Сброшено к defaults", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Сбросить к defaults") }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Звонки
// ══════════════════════════════════════════════════════════════════════

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CallsTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    // #CAMERA-TEST (2026-10-15): флаг показа тестового экрана камеры (self-превью).
    var showCameraTest by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // #CALLS-PERM-TAB (2026-10-15): разделы «Разрешения» и «Запрос разрешений»
        // перенесены в отдельную вкладку «Разрешения» (SettingsTab.PERMISSIONS →
        // PermissionsTab). Здесь остаются только настройки звонков.

        // #CALLS-VIDEO-RX (Этап 1, CALLS_MAP §11.2.5): kill-switch приёма видео.
        // При краше видео-декодера на конкретном устройстве пользователь выключает
        // приём БЕЗ пересборки — движок вернётся к прежнему поведению (a=inactive).
        item { SectionHeader("Видео") }
        item {
            ToggleRow(
                title = "Приём видео собеседника",
                subtitle = "Показывать видео во входящих видео-звонках. Выключите, если звонок крашится",
                checked = s.callsVideoRx,
            ) { v ->
                scope.launch { app.prefs.setCallsVideoRx(v) }
            }
        }
        // #CALLS-SYMMETRIC (01.09): чёрная видеозаглушка наружу — симметричный звонок
        // (Этап 2-заготовка, БЕЗ камеры и разрешения CAMERA). Гипотеза: офиц. клиент
        // в Wi-Fi same-NAT не начинает ICE-проверки против recvonly-ответа.
        item {
            ToggleRow(
                title = "Отправлять видеозаглушку",
                subtitle = "Симметричный звонок: чёрные кадры вместо камеры (у собеседника — чёрный тайл). Помогает, если собеседник не подключается",
                checked = s.callsVideoTx,
            ) { v ->
                scope.launch { app.prefs.setCallsVideoTx(v) }
            }
        }
        // #CALLS-SWDECODE (01.09): решающая диагностика чёрного экрана при
        // доказанном рендере (TextureView отрисовал 1354 кадра — экран чёрный).
        item {
            ToggleRow(
                title = "Программный декодер видео",
                subtitle = "Диагностика чёрного экрана: программное декодирование вместо аппаратного. Вступает после перезапуска приложения",
                checked = s.callsVideoSwDecode,
            ) { v ->
                scope.launch { app.prefs.setCallsVideoSwDecode(v) }
            }
        }
        // #CAMERA-TEST (2026-10-15): кнопка ручной проверки захвата камеры — открывает
        // отладочный экран self-превью (CameraTestScreen в feature.calls). Вне звонка.
        item {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { showCameraTest = true },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Проверка камеры", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Открыть тестовый экран self-превью камеры (захват кадров). Вне звонка",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("→", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        // #CALLS-AEC-TOGGLE (2026-09-23): hardware AEC/NS аудиодвижка звонков.
        // Раньше оба были жёстко выключены (WebRtcEngine) — у заглушенного абонента
        // слышалось собственное эхо. Default true (ВКЛ); потребитель —
        // WebRtcEngine.initialize (CallScreen, до старта звонка).
        item { SectionHeader("Звук") }
        item {
            ToggleRow(
                title = "Эхоподавление",
                subtitle = "Убирает эхо собственного голоса у собеседника (аппаратное подавление эха и шума). Применяется со следующего звонка",
                checked = s.callsEchoCancel,
            ) { v ->
                scope.launch { app.prefs.setCallsEchoCancel(v) }
            }
        }

        // #CALLS-DNS-PIN (Task 26-2-b): ручной IPv4 для пина okcdn-доменов звонков.
        // Потребитель — Dns-объект OkHttpClient в SovaApp.onCreate: lookup() читает
        // @Volatile prefsSnapshot на каждое НОВОЕ соединение, поэтому смена IP
        // применяется без перезапуска (живой WS-сигналинг возьмёт адрес при
        // reconnect). Медиапоток (WebRTC ICE/TURN) резолвится нативным libwebrtc —
        // ручной IP на него НЕ влияет (только сигналинг + vchat API).
        // Пусто = авто (встроенный 155.212.204.12).
        item { SectionHeader("DNS-пин звонков") }
        item {
            // Поле НЕ сохраняет каждый символ: промежуточные значения невалидны
            // («15», «155.»), а lookup() сразу применил бы кривой IP к новым
            // соединениям. Сохранение — только по кнопке «Сохранить».
            // remember(s.callsDnsPinIp): пересев локального состояния при внешнем
            // изменении префа (после Сохранить/Сбросить снапшот придёт свежим).
            var ipText by remember(s.callsDnsPinIp) { mutableStateOf(s.callsDnsPinIp) }
            val ipValid = ipText.isBlank() || isValidIpv4(ipText.trim())
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Ручной IP для calls.okcdn.ru / calls-test.okcdn.ru / api.mycdn.me (сигналинг и API звонков). Пусто — встроенный адрес 155.212.204.12. Медиапоток (TURN) резолвится отдельно.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ipText,
                        onValueChange = { v ->
                            // Десятичная клавиатура в ru-локале может дать запятую
                            // вместо точки — заменяем, чтобы IP вводился без смены
                            // раскладки. Валидация ниже остаётся строгой (точки).
                            ipText = v.replace(',', '.')
                        },
                        singleLine = true,
                        placeholder = { Text("авто (155.212.204.12)") },
                        isError = !ipValid,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        supportingText = {
                            Text(
                                if (ipValid) "Формат: четыре числа 0–255 через точки"
                                else "Некорректный IPv4 — кнопка «Сохранить» недоступна",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = ipValid,
                            onClick = {
                                val trimmed = ipText.trim()
                                scope.launch { app.prefs.setCallsDnsPinIp(trimmed) }
                                android.widget.Toast.makeText(
                                    context,
                                    if (trimmed.isEmpty()) "Сохранено — авто (155.212.204.12)"
                                    else "IP сохранён — применится для новых соединений звонков",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) { Text("Сохранить") }
                        OutlinedButton(
                            onClick = {
                                ipText = ""
                                scope.launch { app.prefs.setCallsDnsPinIp("") }
                                android.widget.Toast.makeText(
                                    context,
                                    "Сброшено на авто",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                        ) { Text("Сбросить (авто)") }
                    }
                }
            }
        }

        // #CALLS-AUTO (2026-08-23): session_key и queue-credential получаются
        // автоматически (как браузер): get_anonym_token → auth.anonymLogin →
        // session_key; queue.subscribe → queue-credential. Ручной ввод убран.
        item { SectionHeader("Входящие звонки") }
        item {
            val queueRunning = app.queuev4Client.isRunning()
            val sessOk = s.callsSessionKey.isNotBlank()
            Card(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (queueRunning && sessOk) "Статус: активно" else "Статус: не подключено",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (queueRunning && sessOk) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Session_key: ${if (sessOk) "получен автоматически" else "не получен"}" +
                            (if (sessOk) " (len=${s.callsSessionKey.length})" else ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Queuev4 (входящие): ${if (queueRunning) "слушаем" else "не запущен"}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                // Автопереподключение: получаем СВЕЖИЙ session_key
                                // (force=true — старый может быть протухшим, PARAM_SESSION_EXPIRED)
                                // и queue-credential.
                                val sk = app.ensureCallsSessionKey(force = true)
                                val cred = app.apiClient.queueSubscribe(userId = 0L, queueIdSuffix = null)
                                if (cred != null) {
                                    app.queuev4Client.setCredential(cred)
                                    app.queuev4Client.start()
                                }
                                android.widget.Toast.makeText(
                                    context,
                                    if (sk != null && cred != null) "Звонки подключены"
                                    else "Не удалось подключить (см. лог)",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Переподключить") }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            app.queuev4Client.stop()
                            android.widget.Toast.makeText(context, "Queuev4 остановлен", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Остановить") }
                }
            }
        }

        // ════════════════════════════════════════════════════════════════
        //  #CALLS-Z (2026-09-05): Этап З плана «звонки.перенос.план.md».
        //  З1 — серверные тумблеры (calls.getSettings) + privacy «Определение
        //  IP» + персональные настройки (getUserSettings/setUserSettings);
        //  З2 — устройства/шумодав по умолчанию (SovaPrefs, потребитель — Ж4).
        // ════════════════════════════════════════════════════════════════
        item { SectionHeader("Серверные настройки звонков") }
        item { CallsServerSettingsCard(app, scope) }

        item { SectionHeader("Персональные настройки") }
        item { CallsUserSettingsCard(app, scope, context) }

        item { SectionHeader("Устройства и шумодав по умолчанию") }
        item { CallsDefaultDevicesCards(app, scope, context) }
    }

    // #CAMERA-TEST (2026-10-15): полноэкранный оверлей теста камеры — поверх
    // вкладки настроек. CameraTestScreen сам управляет разрешением/захватом/превью.
    if (showCameraTest) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { showCameraTest = false }) {
            Box(Modifier.fillMaxSize()) {
                CameraTestScreen()
                // #CAMERA-TEST: кнопка закрытия поверх превью (в углу).
                IconButton(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    onClick = { showCameraTest = false },
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Закрыть тест камеры",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Звонки — Этап З (#CALLS-Z, 2026-09-05)
//
//  З1: calls.getSettings (серверные тумблеры toggles[{name,enabled}] +
//      privacy settings{calls_ip, ip_setting_enabled}) и персональные
//      calls.getUserSettings / calls.setUserSettings{settings:<JSON>}.
//  З2: устройства по умолчанию (микрофон/маршрут/камера) и шумодав
//      (AUTO/SIMPLE/NEURAL) — SovaPrefs, ключи ВНЕ Snapshot (паттерн
//      calls_sidebar_cfg), потребитель — Этап Ж4.
//
//  Политика no-stub (план §5.р5): каждый переключатель читает и пишет
//  реальное состояние. Серверные тумблеры getSettings — read-only (write-API
//  в протоколе/фасаде нет — показываем честное состояние сервера);
//  персональные — честная запись тем же набором полей, что прочитали
//  (точная wire-форма settings JSON не восстановлена из снапшота — KDoc
//  фасада callsSetUserSettings; подтверждается живым сервером на Этапе И).
//  I/O — вне main (#ANR-MAIN-IO): fetch+parse в withContext(Dispatchers.Default),
//  HTTP внутри VKApiClient уже на Dispatchers.IO.
// ══════════════════════════════════════════════════════════════════════

/** Состояние загрузки серверных секций звонков (З1). */
private enum class CallsSettingsLoadState { LOADING, READY, ERROR, EMPTY }

/** Серверный тумблер из calls.getSettings: toggles[{name, enabled}] (план §2.4). */
private data class CallsServerToggle(val name: String, val enabled: Boolean)

/** Разобранный ответ calls.getSettings: тумблеры + privacy-поля settings. */
private data class CallsServerSettingsData(
    val toggles: List<CallsServerToggle>,
    val callsIp: String?,
    val ipSettingEnabled: Boolean?,
)

/**
 * Словарь человекочитаемых подписей серверных тумблеров (З1). Имена — из
 * init-контекста web-виджета (звонки.реверс.ui-срезы.md §9.3: toggles
 * {enableSimplePiPVk, videoSlotsCount, noiseReductionMode, enableVmoji, …}).
 * Неизвестное имя — fallback на сырое name (без выдумок).
 */
private val CALLS_SERVER_TOGGLE_LABELS: Map<String, String> = mapOf(
    "enableSimplePiPVk" to "Простой PiP (VK)",
    "enableSimplePiPSafariVk" to "Простой PiP (Safari/VK)",
    "videoSlotsCount" to "Количество видео-слотов",
    "browserWarnings" to "Предупреждения о браузере",
    "disabledBanners" to "Отключённые баннеры",
    "customScreenShareCongestionControlThreshold" to "Порог congestion control демонстрации экрана",
    "customExternalDomain" to "Внешний домен звонков",
    "noiseReductionMode" to "Шумоподавление",
    "enableVmoji" to "Vmoji (анимация вместо себя)",
    "temporaryVirtualBackgrounds" to "Временные виртуальные фоны",
    "deviceId" to "ID устройства",
)

/** Подпись тумблера: словарь → fallback на сырое name. */
private fun callsServerToggleLabel(name: String): String {
    val known = CALLS_SERVER_TOGGLE_LABELS[name]
    if (known != null) return known
    return name
}

/**
 * Разбор ответа calls.getSettings (форма по KDoc фасада/плану §2.4:
 * {settings:{public_key, is_dev, calls_ip, ip_setting_enabled, …},
 * toggles:[{name, enabled}]}). NULL-ЯВНО: явные if-проверки с захватом в val.
 * null = запрос не удался (офлайн/ошибка/парсинг) — caller различает ошибку.
 */
private fun parseCallsServerSettings(resp: JsonObject?): CallsServerSettingsData? {
    if (resp == null) return null
    val toggles = ArrayList<CallsServerToggle>()
    val tEl = resp.get("toggles")
    if (tEl != null && tEl.isJsonArray) {
        for (item in tEl.asJsonArray) {
            if (item.isJsonObject) {
                val t = item.asJsonObject
                val nEl = t.get("name")
                val eEl = t.get("enabled")
                if (nEl != null && nEl.isJsonPrimitive && eEl != null && eEl.isJsonPrimitive) {
                    toggles.add(
                        CallsServerToggle(nEl.asJsonPrimitive.asString, eEl.asJsonPrimitive.asBoolean),
                    )
                }
            }
        }
    }
    var callsIp: String? = null
    var ipEnabled: Boolean? = null
    val sEl = resp.get("settings")
    if (sEl != null && sEl.isJsonObject) {
        val st = sEl.asJsonObject
        val ipEl = st.get("calls_ip")
        if (ipEl != null && ipEl.isJsonPrimitive) callsIp = ipEl.asJsonPrimitive.asString
        val enEl = st.get("ip_setting_enabled")
        if (enEl != null && enEl.isJsonPrimitive && enEl.asJsonPrimitive.isBoolean) {
            ipEnabled = enEl.asJsonPrimitive.asBoolean
        }
    }
    return CallsServerSettingsData(toggles, callsIp, ipEnabled)
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Разрешения (#CALLS-PERM-TAB, 2026-10-15)
//  Отдельная вкладка для запроса ВСЕХ разрешений вручную + статус каждого.
// ══════════════════════════════════════════════════════════════════════
@Composable
private fun PermissionsTab() {
    val context = LocalContext.current
    // Единый launcher запроса одного разрешения (Compose-правило: на уровне композиции).
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        AppLog.i("SettingsScreen", "Permission result: granted=$granted")
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ПРИМЕЧАНИЕ: чтобы кнопки обновляли статус сразу, при re-compose читаем
        // актуальное состояние (isGranted indempotent). Переключатели не нужны —
        // системные диалоги решают выдачу/отзыв, здесь только кнопки-запросы.
        item { SectionHeader("Системные разрешения") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    PermissionRequestButton(
                        label = "Микрофон",
                        granted = re.pinok.util.PermissionManager.isGranted(context, android.Manifest.permission.RECORD_AUDIO),
                        onClick = { permLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                    )
                    PermissionRequestButton(
                        label = "Камера",
                        granted = re.pinok.util.PermissionManager.isGranted(context, android.Manifest.permission.CAMERA),
                        onClick = { permLauncher.launch(android.Manifest.permission.CAMERA) },
                    )
                    PermissionRequestButton(
                        label = "Уведомления",
                        granted = re.pinok.util.PermissionManager.isGranted(
                            context,
                            android.Manifest.permission.POST_NOTIFICATIONS
                        ),
                        onClick = { permLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        PermissionRequestButton(
                            label = "Bluetooth",
                            granted = re.pinok.util.PermissionManager.isGranted(
                                context,
                                android.Manifest.permission.BLUETOOTH_CONNECT
                            ),
                            onClick = { permLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT) },
                        )
                    }
                }
            }
        }

        item { SectionHeader("Доступ к файлам") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    // «Все файлы» (MANAGE_EXTERNAL_STORAGE) — спец-право, только через
                    // системные Настройки (не системный диалог):
                    PermissionRequestButton(
                        label = "«Все файлы»",
                        granted = re.pinok.util.PermissionManager.hasAllFilesAccess(context),
                        onClick = {
                            val intent = re.pinok.util.PermissionManager.allFilesAccessSettingsIntent(context)
                            if (intent != null) {
                                (context as? android.app.Activity)?.startActivity(intent)
                                    ?: android.widget.Toast.makeText(context, "Нужен Activity-контекст", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Доступ не требуется на этом Android", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * З1: секция «Серверные настройки звонков» — calls.getSettings через фасад.
 *
 * Серверные тумблеры (toggles) — feature-флаги сервера: write-API для них в
 * протоколе снапшота нет (в §9.2 ui-срезов у calls.* нет setSettings), поэтому
 * рендерим РЕАЛЬНЫЙ список из ответа как состояние «только для чтения»
 * (честно, без мнимых переключателей — план §5.р5). Privacy-блок «Определение
 * IP» (calls_ip / ip_setting_enabled) — реальные значения из settings, также
 * read-only. Загрузка/ошибка/пусто — в стиле NotificationsTab/CallsSectionScaffold
 * (спиннер / текст ошибки + «Повторить»).
 */
@Composable
private fun CallsServerSettingsCard(app: SovaApp, scope: CoroutineScope) {
    var loadState by remember { mutableStateOf(CallsSettingsLoadState.LOADING) }
    var errorText by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<CallsServerSettingsData?>(null) }

    fun reload() {
        loadState = CallsSettingsLoadState.LOADING
        scope.launch {
            val parsed = withContext(Dispatchers.Default) {
                parseCallsServerSettings(app.apiClient.callsGetSettings())
            }
            if (parsed == null) {
                // Реальное сообщение об ошибке из фасада (lastApiError ставит
                // VKApiClient при error-ответе), иначе — сетевая формулировка.
                val lastErr = app.apiClient.lastApiError
                if (lastErr != null) {
                    errorText = lastErr
                } else {
                    errorText = "офлайн или ошибка сети"
                }
                loadState = CallsSettingsLoadState.ERROR
            } else if (parsed.toggles.isEmpty() && parsed.callsIp == null && parsed.ipSettingEnabled == null) {
                data = parsed
                loadState = CallsSettingsLoadState.EMPTY
            } else {
                data = parsed
                loadState = CallsSettingsLoadState.READY
            }
        }
    }
    LaunchedEffect(Unit) { reload() }

    val d = data
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                loadState == CallsSettingsLoadState.LOADING -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Загрузка настроек сервера…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                loadState == CallsSettingsLoadState.ERROR -> {
                    Text(
                        "Ошибка загрузки: $errorText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { reload() }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                }
                loadState == CallsSettingsLoadState.EMPTY -> {
                    Text(
                        "Сервер не вернул ни тумблеров, ни privacy-полей.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { reload() }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                }
                d != null -> {
                    Text(
                        "Тумблеры сервера (${d.toggles.size})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    if (d.toggles.isEmpty()) {
                        Text(
                            "Список тумблеров пуст",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (t in d.toggles) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(callsServerToggleLabel(t.name), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${t.name} · состояние сервера, только чтение",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            // Read-only: onCheckedChange = null — Switch без взаимодействия.
                            Switch(checked = t.enabled, onCheckedChange = null)
                        }
                        HorizontalDivider()
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Приватность: определение IP",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    val ipVal = d.callsIp
                    Text(
                        if (ipVal != null) "calls_ip: $ipVal" else "calls_ip: нет данных",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val enVal = d.ipSettingEnabled
                    val enText = when {
                        enVal == null -> "нет данных"
                        enVal -> "включено"
                        else -> "выключено"
                    }
                    Text(
                        "ip_setting_enabled: $enText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    // Недостижимо при инварианте (READY ставится только с d != null) — не падаем.
                    Text("Загрузка настроек сервера…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Разобранные персональные настройки: booleans — переключаемые, scalars — только показ. */
private data class CallsUserSettingsData(
    val booleans: List<Pair<String, Boolean>>,
    val scalars: List<Pair<String, String>>,
)

/**
 * Словарь подписей персональных настроек (З1). Точный состав полей
 * calls.getUserSettings в снапшотах не сохранился; включены известные ключи
 * calls_video_options из localStorage-дампа (ui-срезы §9.4). Неизвестное
 * имя — fallback на сырое name.
 */
private val CALLS_USER_SETTING_LABELS: Map<String, String> = mapOf(
    "calls_is_video_mirrored" to "Зеркалить своё видео",
    "noise_cancellation_mode" to "Шумоподавление",
    "simple_pip_enabled_by_user" to "Простой PiP (картинка в картинке)",
    "skip_join_call_prompt" to "Пропускать запрос перед присоединением",
    "is_skip_join_call_prompt_refreshed" to "Подсказка о присоединении обновлена",
    "video_suspend_banner_times" to "Счётчик баннера приостановки видео",
)

/** Подпись персональной настройки: словарь → fallback на сырое name. */
private fun callsUserSettingLabel(key: String): String {
    val known = CALLS_USER_SETTING_LABELS[key]
    if (known != null) return known
    return key
}

/**
 * calls.getUserSettings → тело персональных настроек: response.settings
 * (если сервер так оборачивает), иначе сам response. NULL-ЯВНО.
 */
private fun parseCallsUserSettings(resp: JsonObject?): JsonObject? {
    if (resp == null) return null
    val sEl = resp.get("settings")
    if (sEl != null && sEl.isJsonObject) return sEl.asJsonObject
    return resp
}

/** Разбор тела персональных настроек на переключаемые (boolean) и отображаемые (прочее). */
private fun splitCallsUserSettings(obj: JsonObject): CallsUserSettingsData {
    val booleans = ArrayList<Pair<String, Boolean>>()
    val scalars = ArrayList<Pair<String, String>>()
    for (entry in obj.entrySet()) {
        val v = entry.value
        if (v.isJsonPrimitive && v.asJsonPrimitive.isBoolean) {
            booleans.add(entry.key to v.asJsonPrimitive.asBoolean)
        } else if (v.isJsonPrimitive) {
            scalars.add(entry.key to v.asJsonPrimitive.asString)
        } else if (v.isJsonNull) {
            scalars.add(entry.key to "null")
        } else {
            scalars.add(entry.key to "(объект/массив — только просмотр)")
        }
    }
    return CallsUserSettingsData(booleans, scalars)
}

/**
 * З1: секция «Персональные настройки» — calls.getUserSettings / setUserSettings.
 *
 * Чтение: РЕАЛЬНЫЙ ответ сервера; boolean-поля — переключатели, числа/строки —
 * read-only строки (честное отображение состояния сервера).
 * Запись (no-stub, план §5.р5): точная wire-форма settings JSON не восстановлена
 * из снапшота (KDoc фасада callsSetUserSettings фиксирует то же) — пишем ТЕМ ЖЕ
 * набором полей, что прочитали: глубокая копия разобранного тела + изменённое
 * boolean-поле. Форма подтверждается живым сервером (Этап И, §4-И1).
 * Переключение — оптимистично с откатом при ошибке + РЕАЛЬНОЕ сообщение
 * (lastApiError фасада / текст исключения) — паттерн NotificationsTab.toggleNotify.
 */
@Composable
private fun CallsUserSettingsCard(
    app: SovaApp,
    scope: CoroutineScope,
    context: Context,
) {
    var loadState by remember { mutableStateOf(CallsSettingsLoadState.LOADING) }
    var errorText by remember { mutableStateOf("") }
    var rawBody by remember { mutableStateOf<JsonObject?>(null) }
    var booleans by remember { mutableStateOf<List<Pair<String, Boolean>>>(emptyList()) }
    var scalars by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loadingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun reload() {
        loadState = CallsSettingsLoadState.LOADING
        scope.launch {
            val body = withContext(Dispatchers.Default) {
                parseCallsUserSettings(app.apiClient.callsGetUserSettings())
            }
            if (body == null) {
                val lastErr = app.apiClient.lastApiError
                if (lastErr != null) {
                    errorText = lastErr
                } else {
                    errorText = "офлайн или ошибка сети"
                }
                loadState = CallsSettingsLoadState.ERROR
            } else {
                val split = withContext(Dispatchers.Default) { splitCallsUserSettings(body) }
                rawBody = body
                booleans = split.booleans
                scalars = split.scalars
                if (split.booleans.isEmpty() && split.scalars.isEmpty()) {
                    loadState = CallsSettingsLoadState.EMPTY
                } else {
                    loadState = CallsSettingsLoadState.READY
                }
            }
        }
    }

    /**
     * Оптимистичный toggle персональной настройки: calls.setUserSettings
     * отправляет тот же набор полей, что был прочитан (+ изменённое поле).
     */
    fun toggleUserSetting(key: String, newValue: Boolean) {
        val body = rawBody
        if (body == null) return
        val current = booleans.firstOrNull { it.first == key }
        if (current == null) return
        if (current.second == newValue) return
        // Оптимистичное обновление UI.
        booleans = booleans.map { if (it.first == key) key to newValue else it }
        loadingKeys = loadingKeys + key
        // Снимок ТЕКУЩИХ optimistic-значений: если параллельно летит другой
        // toggle, его значение тоже попадёт в payload (payload всегда строится
        // из того же набора полей, что прочитали — план §5.р5).
        val snapshot = booleans
        scope.launch {
            val updated = withContext(Dispatchers.Default) {
                val copy = body.deepCopy()
                for (b in snapshot) {
                    copy.addProperty(b.first, b.second)
                }
                copy
            }
            var excText: String? = null
            val ok = try {
                app.apiClient.callsSetUserSettings(updated.toString())
            } catch (e: Exception) {
                AppLog.e("CallsSettings", "calls.setUserSettings($key=$newValue) failed", e)
                excText = e.message
                false
            }
            if (ok) {
                rawBody = updated
                AppLog.i("CallsSettings", "calls.setUserSettings ok: $key=$newValue")
            } else {
                // Откат оптимистичного значения + реальное сообщение об ошибке.
                booleans = booleans.map { if (it.first == key) key to current.second else it }
                val lastErr = app.apiClient.lastApiError
                var msg = "ошибка сети"
                if (lastErr != null) {
                    msg = lastErr
                } else {
                    val exc = excText
                    if (exc != null) msg = exc
                }
                android.widget.Toast.makeText(
                    context,
                    "Не удалось изменить «${callsUserSettingLabel(key)}»: $msg",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            loadingKeys = loadingKeys - key
        }
    }

    LaunchedEffect(Unit) { reload() }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                loadState == CallsSettingsLoadState.LOADING -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Загрузка персональных настроек…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                loadState == CallsSettingsLoadState.ERROR -> {
                    Text(
                        "Ошибка загрузки: $errorText",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { reload() }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                }
                loadState == CallsSettingsLoadState.EMPTY -> {
                    Text(
                        "Сервер вернул пустой объект персональных настроек.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(onClick = { reload() }, modifier = Modifier.fillMaxWidth()) { Text("Повторить") }
                }
                else -> {
                    if (booleans.isEmpty()) {
                        Text(
                            "Переключаемых настроек нет",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    for (b in booleans) {
                        ToggleRowWithLoading(
                            title = callsUserSettingLabel(b.first),
                            subtitle = b.first,
                            checked = b.second,
                            loading = b.first in loadingKeys,
                            onToggle = { toggleUserSetting(b.first, it) },
                        )
                    }
                    if (scalars.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Серверные значения (только чтение)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        for (sc in scalars) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(callsUserSettingLabel(sc.first), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "${sc.first} = ${sc.second}",
                                        style = MaterialTheme.typography.bodySmall,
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
}

/** Микрофон из AudioManager.getDevices(INPUTS): value = "type:address", label — productName + тип. */
private data class CallsMicDevice(val value: String, val label: String)

/** Подпись типа аудио-устройства (З2). */
private fun callsAudioDeviceTypeLabel(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Встроенный микрофон"
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth (SCO)"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth (A2DP)"
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Проводная гарнитура"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Проводные наушники"
    AudioDeviceInfo.TYPE_USB_DEVICE -> "USB-устройство"
    AudioDeviceInfo.TYPE_USB_HEADSET -> "USB-гарнитура"
    AudioDeviceInfo.TYPE_TELEPHONY -> "Телефония"
    else -> "Тип $type"
}

/**
 * РЕАЛЬНОЕ перечисление устройств ввода (AudioManager.GET_DEVICES_INPUTS) и
 * камер (CameraManager, LENS_FACING). Вызывается вне main (#ANR-MAIN-IO) —
 * из withContext(Dispatchers.Default). Идентификатор микрофона —
 * «type:address»: address стабилен между перезагрузками (bottom/top у
 * встроенных, MAC у BT), в отличие от AudioDeviceInfo.getId() (per-boot).
 */
private fun enumerateCallMediaDevices(context: Context): Triple<List<CallsMicDevice>, Boolean, Boolean> {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val seen = HashSet<String>()
    val mics = ArrayList<CallsMicDevice>()
    for (info in audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)) {
        val value = info.type.toString() + ":" + info.address
        if (seen.contains(value)) continue
        seen.add(value)
        val product = info.productName
        val typeLabel = callsAudioDeviceTypeLabel(info.type)
        val label: String = if (product != null && product.isNotEmpty()) "$product · $typeLabel" else typeLabel
        mics.add(CallsMicDevice(value, label))
    }
    var hasFront = false
    var hasBack = false
    try {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cameraManager.cameraIdList) {
            val characteristics = cameraManager.getCameraCharacteristics(id)
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
            if (facing == null) continue
            if (facing == CameraCharacteristics.LENS_FACING_FRONT) hasFront = true
            if (facing == CameraCharacteristics.LENS_FACING_BACK) hasBack = true
        }
    } catch (e: Exception) {
        AppLog.w("CallsSettings", "CameraManager enumerate failed: ${e.message}")
    }
    return Triple(mics, hasFront, hasBack)
}

/** Строка-опция с RadioButton (стиль QualityRow/AudioFormatRow). */
@Composable
private fun CallsRadioOptionRow(
    label: String,
    subtitle: String?,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onSelect() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Маршруты звука (З2): Speakerphone/Earpiece/BT — из AudioManager. */
private val CALLS_ROUTE_OPTIONS = listOf(
    "auto" to "Авто (как решит система)",
    "speaker" to "Громкая связь (Speakerphone)",
    "earpiece" to "Телефонный динамик (Earpiece)",
    "bt" to "Bluetooth",
)

/** Режимы шумодава (З2): значения web-бридга (ui-срезы §9.4/§6, default NEURAL). */
private val CALLS_NOISE_OPTIONS = listOf(
    "AUTO" to "Авто",
    "SIMPLE" to "Простой",
    "NEURAL" to "Нейросетевой",
)

/**
 * З2: устройства по умолчанию и шумодав — SovaPrefs (ключи #CALLS-Z:
 * calls_mic_default / calls_route_default / calls_camera_default /
 * calls_noise_cancel_default; ВНЕ Snapshot, паттерн calls_sidebar_cfg).
 * Микрофон — реальный список AudioManager.getDevices(INPUTS), камера —
 * CameraManager (front/back с отметкой доступности), маршрут — enum-набор,
 * шумодав — AUTO/SIMPLE/NEURAL. Значения честно читаются при входе (flow.first)
 * и пишутся сеттерами при выборе. Потребитель — Этап Ж4 (media-панель звонка).
 */
@Composable
private fun CallsDefaultDevicesCards(
    app: SovaApp,
    scope: CoroutineScope,
    context: Context,
) {
    var micValue by remember { mutableStateOf("") }
    var routeValue by remember { mutableStateOf("auto") }
    var cameraValue by remember { mutableStateOf("front") }
    var noiseValue by remember { mutableStateOf("NEURAL") }
    var mics by remember { mutableStateOf<List<CallsMicDevice>>(emptyList()) }
    var hasFrontCamera by remember { mutableStateOf(false) }
    var hasBackCamera by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Восстановление сохранённых дефолтов (SovaPrefs) + перечисление устройств.
        val micSaved = app.prefs.callsMicDefault.first()
        val routeSaved = app.prefs.callsRouteDefault.first()
        val cameraSaved = app.prefs.callsCameraDefault.first()
        val noiseSaved = app.prefs.callsNoiseCancelDefault.first()
        micValue = micSaved
        routeValue = routeSaved
        cameraValue = cameraSaved
        noiseValue = noiseSaved
        val enumerated = withContext(Dispatchers.Default) { enumerateCallMediaDevices(context) }
        mics = enumerated.first
        hasFrontCamera = enumerated.second
        hasBackCamera = enumerated.third
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Микрофон по умолчанию (З2).
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Микрофон по умолчанию",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "Применяется при старте звонка: маршрут связи (setCommunicationDevice, " +
                        "Android 12+). Пусто = выбор системой",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                CallsRadioOptionRow(
                    label = "Авто (выбор системы)",
                    subtitle = null,
                    selected = micValue == "",
                    onSelect = {
                        micValue = ""
                        scope.launch { app.prefs.setCallsMicDefault("") }
                    },
                )
                for (dev in mics) {
                    CallsRadioOptionRow(
                        label = dev.label,
                        subtitle = dev.value,
                        selected = micValue == dev.value,
                        onSelect = {
                            micValue = dev.value
                            scope.launch { app.prefs.setCallsMicDefault(dev.value) }
                        },
                    )
                }
                if (mics.isEmpty()) {
                    Text(
                        "Поиск микрофонов…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Маршрут звука по умолчанию (З2).
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Маршрут звука по умолчанию",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "Speakerphone / Earpiece / Bluetooth — маршрутизация AudioManager",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                for (opt in CALLS_ROUTE_OPTIONS) {
                    val optValue = opt.first
                    CallsRadioOptionRow(
                        label = opt.second,
                        subtitle = null,
                        selected = routeValue == optValue,
                        onSelect = {
                            routeValue = optValue
                            scope.launch { app.prefs.setCallsRouteDefault(optValue) }
                        },
                    )
                }
            }
        }

        // Камера по умолчанию (З2): front/back по реальному CameraManager.
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Камера по умолчанию",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "ВЫБОР СОХРАНЯЕТСЯ на будущее: движок звонков (WebRtcEngine) пока не " +
                        "имеет видеозахвата — применить lensFacing некуда (честное " +
                        "отклонение #SETTINGS-FIX)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                CallsRadioOptionRow(
                    label = "Фронтальная камера",
                    subtitle = if (hasFrontCamera) "Доступна на устройстве" else "Не обнаружена (выбор сохранён)",
                    selected = cameraValue == "front",
                    onSelect = {
                        cameraValue = "front"
                        scope.launch { app.prefs.setCallsCameraDefault("front") }
                    },
                )
                CallsRadioOptionRow(
                    label = "Основная камера",
                    subtitle = if (hasBackCamera) "Доступна на устройстве" else "Не обнаружена (выбор сохранён)",
                    selected = cameraValue == "back",
                    onSelect = {
                        cameraValue = "back"
                        scope.launch { app.prefs.setCallsCameraDefault("back") }
                    },
                )
            }
        }

        // Шумодав по умолчанию (З2): AUTO/SIMPLE/NEURAL, default NEURAL.
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    "Шумоподавление по умолчанию",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "Значения web-клиента (noise_cancellation_mode); по умолчанию NEURAL",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                for (opt in CALLS_NOISE_OPTIONS) {
                    val optValue = opt.first
                    CallsRadioOptionRow(
                        label = opt.second,
                        subtitle = null,
                        selected = noiseValue == optValue,
                        onSelect = {
                            noiseValue = optValue
                            scope.launch { app.prefs.setCallsNoiseCancelDefault(optValue) }
                        },
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Интерфейс
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun InterfaceTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // HOME-SCREEN: выбор «Главного экрана» — перенесён на самый верх по требованию
        // пользователя. Тумблер включает настройку; при включении появляется список
        // радио-кнопок для выбора раздела.
        item { SectionHeader("Начальный экран") }
        item {
            ToggleRow(
                title = "Начальный экран",
                subtitle = "Выбрать раздел, который открывается при запуске и служит целью «назад»",
                checked = s.uiHomeEnabled,
            ) { scope.launch { app.prefs.setUiHomeEnabled(it) } }
        }
        if (s.uiHomeEnabled) {
            // 5 основных разделов (ключи PanelItem.all + feed). При выборе сохраняем
            // Screen.route-строку (она же используется в startDestination/фолбэках).
            val homeOptions = listOf(
                Triple(re.pinok.ui.navigation.Screen.Feed.route, "Лента", null),
                Triple(re.pinok.ui.navigation.Screen.Messages.route, "Сообщения", null),
                Triple(re.pinok.ui.navigation.Screen.Notifications.route, "Уведомления", null),
                Triple(re.pinok.ui.navigation.Screen.Music.route, "Музыка", null),
                Triple(re.pinok.ui.navigation.Screen.Video.route, "Видео", null),
                Triple(re.pinok.ui.navigation.Screen.Profile.route, "Профиль", null),
            )
            item {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    homeOptions.forEach { (route, label, _) ->
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope.launch { app.prefs.setUiHomeRoute(route) } }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = s.uiHomeRoute == route,
                                onClick = { scope.launch { app.prefs.setUiHomeRoute(route) } },
                            )
                            androidx.compose.material3.Text(
                                text = label,
                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader("Тема") }
        item {
            ToggleRow(
                title = "Тёмная тема",
                checked = s.themeDark,
                onToggle = { scope.launch { app.prefs.setThemeDark(it) } },
            )
        }
        item {
            // #MONET-DYNAMIC-COLOR: Material You / Monet — адаптивная цветовая
            // тема, извлекает цвета из обоев. Доступна ТОЛЬКО на Android 12+
            // (API 31, S). На более старых Android переключатель виден, но
            // бесполезен — silent fallback на B&W схему с accent color.
            // Показываем подпись с требованием версии если Android < 12.
            val monetSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            ToggleRow(
                title = if (monetSupported) "Material You (dynamic)"
                        else "Material You (нужен Android 12+)",
                checked = s.themeDynamic && monetSupported,
                enabled = monetSupported,
                onToggle = { scope.launch { app.prefs.setThemeDynamic(it) } },
            )
        }
        item {
            // #MONET-HYBRID: гибридный режим — при включённом Material You
            // перекрывает primary/secondary/tertiary = accent (пользовательский),
            // а surface/background/surfaceVariant остаются от обоев. Без этого
            // Monet полностью перекрашивает все активные элементы под обои, и
            // выбранный accent теряется. Toggle активен только когда Material
            // You включён И Android 12+. По умолчанию = true (accent важнее).
            val monetSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
            val hybridAvailable = monetSupported && s.themeDynamic
            ToggleRow(
                title = "Гибридный accent",
                subtitle = "Кнопки/свитчи = ваш accent, фон = из обоев. " +
                           "Без этого Material You перекрашивает accent под обои.",
                checked = s.themeMonetHybrid && hybridAvailable,
                enabled = hybridAvailable,
                onToggle = { scope.launch { app.prefs.setThemeMonetHybrid(it) } },
            )
        }
        item { AccentPicker(s.themeAccentIndex) { idx -> scope.launch { app.prefs.setThemeAccentIndex(idx) } } }

        item { SectionHeader("Текст и анимации") }
        item {
            // Fix #UISCALE: масштаб всего интерфейса (кнопки/панели/текст).
            UiScaleRow(
                value = s.uiScale,
                onChange = { scope.launch { app.prefs.setUiScale(it) } },
            )
        }
        item {
            FontScaleRow(
                value = s.fontScale,
                onChange = { scope.launch { app.prefs.setFontScale(it) } },
            )
        }
        // Fix #224: скорость анимаций интерфейса (0..100%). 0 = выключены.
        item {
            AnimSpeedRow(
                value = s.interfaceAnimSpeed,
                onChange = { scope.launch { app.prefs.setInterfaceAnimSpeed(it) } },
            )
        }
        // BOTTOMBAR-FIX: фиксация нижней панели. При выключении панель
        // скрывается при просмотре контента (скролл вниз) и возвращается скроллом
        // вверх. При включении панель всегда зафиксирована и не скрывается.
        item {
            ToggleRow(
                title = "Фиксация нижней панели",
                subtitle = "Не скрывать панель навигации при просмотре контента",
                checked = s.uiFixBottomBar,
            ) { scope.launch { app.prefs.setUiFixBottomBar(it) } }
        }
        // #DRAWER-RIGHT-SIDE (2026-12-13): боковое меню справа (RTL-якорь
        // ModalNavigationDrawer). При включении ModalNavigationDrawer оборачивается
        // в CompositionLocalProvider(LocalLayoutDirection provides Rtl) → sheet
        // якорится к правому краю + свайп справа; content/drawerContent re-assert Ltr.
        item {
            ToggleRow(
                title = "Боковое меню справа",
                subtitle = "Открывать боковое меню свайпом от правого края",
                checked = s.uiDrawerOnRight,
            ) { scope.launch { app.prefs.setUiDrawerOnRight(it) } }
        }

        // Fix #228: масштаб стикер-фото в чате (0..40%, шаг 1%).
        item {
            StickerPhotoScaleRow(
                value = s.stickerPhotoScale,
                onChange = { scope.launch { app.prefs.setStickerPhotoScale(it) } },
            )
        }

        item { SectionHeader("Лента") }
        // #238: показ FAB «подняться в верх ленты» при прокрутке вниз.
        // Default: true — FAB виден по умолчанию, пользователь может скрыть.
        item {
            ToggleRow(
                title = "Кнопка «наверх» в ленте",
                subtitle = "Плавающая стрелка для быстрого возврата к началу ленты",
                checked = s.feedShowScrollFab,
            ) { scope.launch { app.prefs.setFeedShowScrollFab(it) } }
        }
        // #STORY-TOGGLE: показ раздела «Истории» в ленте. Default: true.
        item {
            ToggleRow(
                title = "История",
                subtitle = "Показывать истории в ленте",
                checked = s.storiesShown,
            ) { scope.launch { app.prefs.setStoriesShown(it) } }
        }
        // P0.18 #STORY-HELP: блок-инструкция по жестам в полноэкранном
        // просмотрщике историй. Показывается всегда, не зависит от storiesShown.
        item {
            Card {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        "Как пользоваться историями",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "• Удерживайте палец — пауза/воспроизведение\n" +
                            "• Короткий тап — открыть контент (клипы, фото, пост, ссылку)\n" +
                            "• Свайп влево/вправо — следующая/предыдущая история\n" +
                            "• Тап по шапке — страница автора",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // P0.18 #STORY-SWIPE-HINTS: стрелки-подсказки свайпа в StoryViewer.
        // Default: true. Показываются при первом открытии историй, исчезают
        // после первого свайпа. Пользователь может выключить если мешают.
        item {
            ToggleRow(
                title = "Подсказки свайпа в историях",
                subtitle = "Показывать стрелки ← → при просмотре историй. " +
                    "Исчезают после первого свайпа. Выключите если мешают.",
                checked = s.storiesSwipeHints,
            ) { scope.launch { app.prefs.setStoriesSwipeHints(it) } }
        }
        // #FEED-CAROUSEL (19-A, волна 18-γ) + #POST-CAROUSEL-EVERYWHERE (волна 22):
        // ОДИН флаг управляет каруселью фото на ВСЕХ поверхностях — лента,
        // сообщество, профиль, открытый пост. Default: true — как в VK web
        // (photo_page_carousel / attachmentCarousel).
        item {
            FeedCarouselToggleRow(s = s, app = app, scope = scope)
        }

        item { SectionHeader("Сеть") }
        // #NET-SWITCH-POPUP (2026-08-03): popup при переключении сети.
        // Управляет ТОЛЬКО видимостью popup. Логика переключения (grace period,
        // silent refresh, AuthActivity) работает в фоне независимо от тумблера.
        // Default = true — popup виден (пользователь видит что происходит).
        item {
            ToggleRow(
                title = "Окно переключения сети",
                subtitle = "Всплывающее окно при смене Wi-Fi↔Mobile и обновлении " +
                    "токена. При выключении переключение работает скрыто, без UI. " +
                    "Функционал приложения не теряется.",
                checked = s.netSwitchPopupEnabled,
            ) { scope.launch { app.prefs.setNetSwitchPopupEnabled(it) } }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Новости
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun NewsTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    onOpenHiddenSources: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Фильтрация ленты") }
        item { ToggleRow("Блокировка рекламы", s.newsAdsBlocked) { scope.launch { app.prefs.setNewsAdsBlocked(it) } } }
        item { ToggleRow("Скрывать репосты", s.newsRepostsHidden) { scope.launch { app.prefs.setNewsRepostsHidden(it) } } }
        item { ToggleRow("Скрывать промо", s.newsPromoHidden) { scope.launch { app.prefs.setNewsPromoHidden(it) } } }
        // IMP-FEED-2: строка-вход в экран «Скрытые источники» (менеджер мьютов
        // ленты, web: «Редактировать» правого меню) — стиль навигационных строк
        // экрана (иконка+текст+шеврон, как «Чёрный список» в NotificationsTab).
        item {
            Card(
                modifier = Modifier.fillMaxWidth()
                    .androidx_clickable { onOpenHiddenSources() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Скрытые источники",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Пользователи и сообщества, скрытые из ленты",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { SectionHeader("Интерфейс ленты") }
        item {
            ToggleRow(
                title = "Фильтр ленты",
                subtitle = "Выпадающий список разделов (Все/Реакции/Фото/Друзья/Поиск)",
                checked = s.feedShowFilter,
            ) { scope.launch { app.prefs.setFeedShowFilter(it) } }
        }

        // NEWS-COLLAPSE: сворачивание текста поста. Влияет ТОЛЬКО на отображение
        // (обрезает длинный текст до 10 строк), содержимое поста не меняется.
        item { SectionHeader("Текст постов") }
        item {
            ToggleRow(
                title = "Сворачивать текст поста",
                subtitle = "Обрезать длинные посты до 6 строк с кнопкой «Показать всё»",
                checked = s.newsCollapsePostText,
            ) { scope.launch { app.prefs.setNewsCollapsePostText(it) } }
        }

        // NEWS-TIMER / NEWS-AUTO-OFF (2026-10-16): управление фоновым обновлением новостей.
        item { SectionHeader("Обновление новостей") }
        item {
            // Тумблер «Не обновлять новости автоматически» — ПОЛНОСТЬЮ отключает фоновый
            // опрос newsfeed.get и уведомления о постах сообществ (источник один — poller).
            // Честное описание + знак предупреждения (иконка Warning + оранжевая подпись).
            ToggleRow(
                title = "Не обновлять новости автоматически",
                subtitle = "Запрашивать новости только в ленте по вашим действиям (открытие, обновление, смена раздела)",
                checked = s.newsAutoRefreshOff,
            ) { scope.launch { app.prefs.setNewsAutoRefreshOff(it) } }
        }
        if (s.newsAutoRefreshOff) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Внимание: в этом режиме вы НЕ будете получать фоновых уведомлений " +
                            "о новых постах сообществ, пока не откроете ленту.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        // Слайдер интервала опроса. Доступен, только если автообновление не отключено.
        if (!s.newsAutoRefreshOff) {
            item {
                val intervalSec = s.newsPollIntervalSec.coerceIn(120, 3600)
                val minutes = intervalSec / 60
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Таймер обновления новостей",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "$minutes мин",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = intervalSec.toFloat(),
                        onValueChange = { v ->
                            // Округляем до целой минуты (шаг 60 сек).
                            val rounded = ((v / 60).toInt() * 60).coerceIn(120, 3600)
                            scope.launch { app.prefs.setNewsPollIntervalSec(rounded) }
                        },
                        valueRange = 120f..3600f,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Сообщения
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun MessagesTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    // #CHAT-SPECTRUM: состояние открытия диалогов выбора цвета текста и фона диалога.
    var showColorTextDialog by remember { mutableStateOf(false) }
    var showColorBgDialog by remember { mutableStateOf(false) }
    // #MSG-BUBBLE-COLOR: состояние диалога выбора цвета пузыря (рамки сообщения).
    var showBubbleColorDialog by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Приватность сообщений") }
        item { ToggleRow("DNR (не читать)", s.msgDnr) { scope.launch { app.prefs.setMsgDnr(it) } } }
        item { ToggleRow("DNT (не печатать)", s.msgDnt) { scope.launch { app.prefs.setMsgDnt(it) } } }
        // Fix #REMOVE-UNDELETE-UNEDIT (2026-08-04): «Показать удалённые» и
        // «Показать оригинал правок» удалены из настроек по запросу пользователя.
        // Pref (msgUndelete / msgUnedit) и логика MessageMods.apply остаются
        // в коде с default=true — функция работает всегда, юзер не может выключить.
        // P2.6: read receipts (✓/✓✓) — статус прочтения исходящих.
        // #READ-RECEIPTS-DEFAULT (волна 34): subtitle поясняет семантику тумблера;
        // default ON (см. migrateReadReceiptsDefaultOn в SovaPrefs).
        item {
            ToggleRow(
                title = "Статус прочтения (✓/✓✓)",
                subtitle = "Двойная галочка ✓✓ на ваших сообщениях, когда собеседник их прочитал",
                checked = s.msgReadReceipts,
            ) { scope.launch { app.prefs.setMsgReadReceipts(it) } }
        }

        item { SectionHeader("Список чатов") }
        // #MSG-FAVORITES-TOGGLE: показывать «Избранное» в списке чатов.
        item { ToggleRow("«Избранное» в чатах", s.msgShowFavorites) { scope.launch { app.prefs.setMsgShowFavorites(it) } } }
        // P0.3: pinned message bar + pin/unpin в context menu (только group chats).
        item { ToggleRow("Закреплённые сообщения", s.msgPinBar) { scope.launch { app.prefs.setMsgPinBar(it) } } }
        // P1.4: search + tabs в MessagesScreen.
        item { ToggleRow("Поиск и вкладки в чатах", s.msgSearch) { scope.launch { app.prefs.setMsgSearch(it) } } }
        // #IM-FREE-REORDER (2026-12-01): свободное перемещение диалогов.
        // По умолчанию ВКЛЮЧЕН (ручной порядок через drag за ⋮⋮). Выкл —
        // «заморожено»: порядок по дате (как VK), новые сообщения поднимают
        // диалог наверх, drag-handle скрыт.
        item {
            ToggleRow(
                title = "Свободное перемещение диалогов",
                subtitle = "Вкл — ручной порядок диалогов (drag за ⋮⋮, позиции сохраняются). Выкл — порядок по дате, новые сообщения поднимают диалог наверх.",
                checked = s.imFreeReorder,
            ) { v -> scope.launch { app.prefs.setImFreeReorder(v) } }
        }
        // #MSG-TAB-TOGGLES (2026-10-16): полное включение/выключение вкладок
        // «Чаты» и «Каналы» в MessagesScreen. Default ON (вкладки видны).
        item { SectionHeader("Вкладки") }
        item {
            ToggleRow(
                title = "Вкладка «Чаты»",
                subtitle = "Отображать вкладку «Чаты» (групповые беседы и сообщества) в списке диалогов. Выключите, чтобы полностью скрыть вкладку",
                checked = s.msgShowChatsTab,
            ) { scope.launch { app.prefs.setMsgShowChatsTab(it) } }
        }
        item {
            ToggleRow(
                title = "Вкладка «Каналы»",
                subtitle = "Отображать вкладку «Каналы» (broadcast-сообщества) в списке диалогов. Выключите, чтобы полностью скрыть вкладку",
                checked = s.msgShowChannelsTab,
            ) { scope.launch { app.prefs.setMsgShowChannelsTab(it) } }
        }
        // P3.2: mute/unmute chat — toggle уведомлений.
        item { ToggleRow("Заглушение чатов", s.msgMute) { scope.launch { app.prefs.setMsgMute(it) } } }
        // P3.1: ChatInfo screen — отдельный экран информации о чате.
        item { ToggleRow("Экран информации о чате", s.msgChatInfo) { scope.launch { app.prefs.setMsgChatInfo(it) } } }
        // P3.3: folders system — пользовательские папки диалогов (экспериментально).
        item { ToggleRow(
            title = "Папки диалогов",
            subtitle = "Группировка чатов по темам (экспериментально)",
            checked = s.msgFolders,
        ) { scope.launch { app.prefs.setMsgFolders(it) } } }

        item { SectionHeader("Отображение сообщений") }
        // P0.1: typing indicator — показывает «N печатает…» в TopAppBar чата.
        item { ToggleRow("Индикатор «печатает…»", s.msgTypingIndicator) { scope.launch { app.prefs.setMsgTypingIndicator(it) } } }
        // P1.3: message grouping — объединение последовательных сообщений.
        item { ToggleRow("Группировка сообщений", s.msgGrouping) { scope.launch { app.prefs.setMsgGrouping(it) } } }
        // P1.1: date separators + unread divider + scroll-to-bottom FAB.
        item { ToggleRow("Разделители дат", s.msgDateSeparators) { scope.launch { app.prefs.setMsgDateSeparators(it) } } }
        item { ToggleRow("Разделитель непрочитанных", s.msgUnreadDivider) { scope.launch { app.prefs.setMsgUnreadDivider(it) } } }
        item { ToggleRow("Кнопка прокрутки вниз", s.msgScrollFab) { scope.launch { app.prefs.setMsgScrollFab(it) } } }
        // P1.2: reply via swipe — свайп для ответа на сообщение.
        item { ToggleRow("Ответ свайпом", s.msgSwipeReply) { scope.launch { app.prefs.setMsgSwipeReply(it) } } }
        // P3.7: bubble-less дизайн — flat layout сообщений (экспериментально).
        item { ToggleRow(
            title = "Bubble-less дизайн",
            subtitle = "Плоские сообщения без карточек (как в VK web)",
            checked = s.msgBubbleless,
        ) { scope.launch { app.prefs.setMsgBubbleless(it) } } }
        // P3.4: channel mode — отдельный UX для каналов (скрытие composer).
        item { ToggleRow(
            title = "Режим каналов",
            subtitle = "Скрывает поле ввода для каналов (где нельзя писать)",
            checked = s.msgChannelMode,
        ) { scope.launch { app.prefs.setMsgChannelMode(it) } } }
        // CHAN-PREFS: блок «Рекомендации в каналах» в разделе каналов.
        item { ToggleRow(
            title = "Рекомендации в каналах",
            subtitle = "Показывать блок «Рекомендации» во вкладке «Каналы»",
            checked = s.channelRecEnabled,
        ) { scope.launch { app.prefs.setChannelRecEnabled(it) } } }
        // CHAN-PREFS: кнопка «Найти канал» в разделе каналов.
        item { ToggleRow(
            title = "Найти канал",
            subtitle = "Показывать кнопку поиска канала во вкладке «Каналы»",
            checked = s.channelFindEnabled,
        ) { scope.launch { app.prefs.setChannelFindEnabled(it) } } }

        // #CHAT-APPEARANCE: независимый шрифт диалога (чатов/каналов) — не зависит от
        // глобального изменения шрифта в настройках.
        item { SectionHeader("Шрифт диалога") }
        item {
            ToggleRow(
                title = "Независимый шрифт диалога",
                subtitle = "Свой размер и цвет текста в чатах и каналах, независимо от общего шрифта",
                checked = s.chatFontOverride,
            ) { scope.launch { app.prefs.setChatFontOverride(it) } }
        }
        if (s.chatFontOverride) {
            // Выпадающий список размера текста (в sp).
            item {
                var sizeMenuExpanded by remember { mutableStateOf(false) }
                val sizes = re.pinok.data.local.SovaPrefs.CHAT_FONT_SIZES_SP
                val currentSize = sizes.getOrElse(s.chatFontSizeIndex) { sizes.first() }
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { sizeMenuExpanded = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Размер текста",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${currentSize} sp", style = MaterialTheme.typography.bodyMedium)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(expanded = sizeMenuExpanded, onDismissRequest = { sizeMenuExpanded = false }) {
                        sizes.forEachIndexed { idx, sp ->
                            DropdownMenuItem(
                                text = { Text("$sp sp") },
                                onClick = {
                                    scope.launch { app.prefs.setChatFontSizeIndex(idx) }
                                    sizeMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
            // #CHAT-SPECTRUM: выбор цвета текста диалога. Под тумблером — строка «Цвет» + квадратик;
            // по нажатию открывается диалог со спектральным пикером и кнопкой «Применить цвет».
            // Color() и диалог вынесены в конец MessagesTab (после LazyColumn) — здесь нельзя
            // вызывать composable вне item{} (LazyListScope не является composable-контекстом).
            item {
                re.pinok.ui.components.ColorSwatchRow(
                    title = "Цвет",
                    swatchColor = Color(s.chatTextColorArgb.takeIf { it != 0 } ?: 0xFF333333.toInt()),
                    onClick = { showColorTextDialog = true },
                )
            }
        }

        // #CHAT-BACKGROUND: независимый фон диалога (чатов/каналов) — спектральная палитра.
        item { SectionHeader("Фон диалога") }
        item {
            ToggleRow(
                title = "Независимый фон диалога",
                subtitle = "Свой цвет фона в чатах и каналах, независимо от общей темы",
                checked = s.chatBgOverride,
            ) { scope.launch { app.prefs.setChatBgOverride(it) } }
        }
        if (s.chatBgOverride) {
            item {
                re.pinok.ui.components.ColorSwatchRow(
                    title = "Цвет",
                    swatchColor = Color(s.chatBgColorArgb.takeIf { it != 0 } ?: 0xFFF5F5F5.toInt()),
                    onClick = { showColorBgDialog = true },
                )
            }
        }

        // #MSG-BUBBLE-COLOR (2026-11): независимый цвет пузыря (рамки сообщения) —
        // спектральная палитра. Красит ОБА пузыря (исходящий и входящий).
        item { SectionHeader("Цвет пузыря (рамки сообщения)") }
        item {
            ToggleRow(
                title = "Свой цвет пузыря",
                subtitle = "Цвет фона/рамки сообщения, независимый от цветового акцента",
                checked = s.msgBubbleColorOverride,
            ) { scope.launch { app.prefs.setMsgBubbleColorOverride(it) } }
        }
        if (s.msgBubbleColorOverride) {
            item {
                re.pinok.ui.components.ColorSwatchRow(
                    title = "Цвет",
                    swatchColor = Color(s.msgBubbleColorArgb.takeIf { it != 0 } ?: 0xFFE3F2FD.toInt()),
                    onClick = { showBubbleColorDialog = true },
                )
            }
        }

        item { SectionHeader("Действия с сообщениями") }
        // P2.5: multi-select mode — выделение нескольких сообщений.
        // Fix #244: прямой вход в selection по long-press (без DropdownMenu).
        item { ToggleRow("Выбор нескольких сообщений", s.msgMultiSelect) { scope.launch { app.prefs.setMsgMultiSelect(it) } } }
        // P3.5: multi-file upload — до 10 фото за раз.
        item { ToggleRow("Множественный выбор фото", s.msgMultiFile) { scope.launch { app.prefs.setMsgMultiFile(it) } } }
        // P3.6: dual send/mic button — state machine (EDIT/LOADING/LIMIT/MIC/SUBMIT).
        item { ToggleRow("Умная кнопка отправки", s.msgDualButton) { scope.launch { app.prefs.setMsgDualButton(it) } } }

        item { SectionHeader("Ссылки и браузер") }
        // P5.1: открытие ссылок из чата во внутреннем браузере (WebView).
        item { ToggleRow(
            title = "Открывать ссылки внутри приложения",
            subtitle = "Встроенный браузер (WebView) вместо внешнего",
            checked = s.openLinksInInternalBrowser,
        ) { scope.launch { app.prefs.setOpenLinksInInternalBrowser(it) } } }

        item { SectionHeader("LongPoll и transport (экспериментально)") }
        // P4.2: LongPoll backfill — восстановление пропущенных между сессиями.
        item { ToggleRow(
            title = "Восстановление пропущенных сообщений",
            subtitle = "LongPoll backfill: проверяет пропущенные события при запуске (экспериментально)",
            checked = s.msgLpBackfill,
        ) { scope.launch { app.prefs.setMsgLpBackfill(it) } } }
        // P4.1: LongPoll v14 — lp_version=14, mode=1226 (расширенные поля).
        item { ToggleRow(
            title = "LongPoll v14",
            subtitle = "Расширенный протокол (lp_version=14, mode=1226) — больше полей в ответе",
            checked = s.msgLpV14,
        ) { scope.launch { app.prefs.setMsgLpV14(it) } } }
        // §52.5 Sprint A (P0): Modern Sync API — messages.getDiff (lp_version=21).
        item { ToggleRow(
            title = "Modern Sync (getDiff)",
            subtitle = "messages.getDiff (lp_version=21): credentials + папки + счётчики одним запросом (экспериментально)",
            checked = s.msgModernSync,
        ) { scope.launch { app.prefs.setMsgModernSync(it) } } }
        // Fix #REMOVE-DEAD-TOGGLES (2026-08-04): удалены 2 DEAD настройки:
        // - "Execute batching" (msgExecuteBatch) — нет batch-логики в коде,
        //   setter сохраняется но VKApiClient не проверяет флаг.
        // - "WebSocket для каналов" (msgWsChannels) — ChannelWebSocketClient
        //   удалён (P3.2 dead-code cleanup): класс-заглушка был не инстанциирован
        //   нигде, все методы STUB с TODO, KDoc-пример использовал несуществующую
        //   сигнатуру конструктора. Pref остаётся в SovaPrefs — см. причину ниже.
        // P3.2: Pref и setter остаются в SovaPrefs — поле msgWsChannels НЕ удалено,
        // т.к. FeedScreen.kt (вне зоны P3.2) передаёт msgWsChannels=false в Snapshot
        // constructor. AppLog.ws() в core/common/.../AppLog.kt стал orphan'ом (раньше
        // единственный caller был ChannelWebSocketClient) — не трогается (вне зоны).
    }

    // #CHAT-SPECTRUM: диалоги выбора цвета текста и фона диалога. Вынесены сюда (после
    // LazyColumn), чтобы ColorPickerDialog и превью-цвета вызывались в composable-контексте.
    if (showColorTextDialog) {
        re.pinok.ui.components.ColorPickerDialog(
            initialColor = Color(s.chatTextColorArgb.takeIf { it != 0 } ?: 0xFF333333.toInt()),
            onDismiss = { showColorTextDialog = false },
            onApply = { c -> scope.launch { app.prefs.setChatTextColorArgb(c.toArgb()) } },
        )
    }
    if (showColorBgDialog) {
        re.pinok.ui.components.ColorPickerDialog(
            initialColor = Color(s.chatBgColorArgb.takeIf { it != 0 } ?: 0xFFF5F5F5.toInt()),
            onDismiss = { showColorBgDialog = false },
            onApply = { c -> scope.launch { app.prefs.setChatBgColorArgb(c.toArgb()) } },
        )
    }
    // #MSG-BUBBLE-COLOR: диалог выбора цвета пузыря (рамки сообщения).
    if (showBubbleColorDialog) {
        re.pinok.ui.components.ColorPickerDialog(
            initialColor = Color(s.msgBubbleColorArgb.takeIf { it != 0 } ?: 0xFFE3F2FD.toInt()),
            onDismiss = { showBubbleColorDialog = false },
            onApply = { c ->
                scope.launch { app.prefs.setMsgBubbleColorArgb(c.toArgb()) }
                showBubbleColorDialog = false
            },
        )
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Музыка
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun MusicTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    context: android.content.Context,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Воспроизведение") }
        // #FIX-A-HQ (2026-08-03): "Максимальное качество (quality=hq везде)".
        // Эта настройка применяет quality=hq ко ВСЕМ audio.get-family методам:
        // audio.get, audio.getById, audio.search, audio.getPlaylistById,
        // audio.getPlaylistTracks, audio.getRecommendations, audio.getByIdBatch,
        // audio.getAudiosByArtist, audio.getSnippets. Default = true.
        item {
            ToggleRow(
                title = "Максимальное качество (quality=hq)",
                subtitle = "320kbps MP3 / HQ AAC для всех аудио-запросов " +
                           "(библиотека, поиск, плейлисты, рекомендации, артисты).",
                checked = s.musicHighQuality,
            ) { scope.launch { app.prefs.setMusicHighQuality(it) } }
        }
        item { ToggleRow("Фоновое воспроизведение", s.musicBackgroundPlay) { scope.launch { app.prefs.setMusicBackgroundPlay(it) } } }
        // #AUD-NET (2026-09-30): HQ на мобильной сети. По умолчанию ON.
        item {
            ToggleRow(
                title = "HQ на мобильной сети",
                subtitle = "По умолчанию вкл: на мобайле 320kbps. Выключите для 128kbps (меньше перебоев на слабом интернете).",
                checked = s.musicHqOnMobile,
            ) { scope.launch { app.prefs.setMusicHqOnMobile(it) } }
        }

        // #AUDIO-QUALITY: выбор битрейта выходного MP3-файла.
        item { SectionHeader("Качество MP3") }
        item { QualityRow(current = s.audioQuality) { q -> scope.launch { app.prefs.setAudioQuality(q) } } }

        // ── Путь сохранения (дублировано из вкладки Офлайн — польз. ищет тут) ──
        item { SectionHeader("Путь сохранения") }
        item {
            PathSettingRow(
                label = "Папка для скачанных аудио",
                currentPath = s.musicDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setMusicDownloadPath(newPath)
                        re.pinok.media.TrackDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Music/PinoK",
            )
        }

        // #AUTOLOAD-BACK: секция «Авто-загрузка» возвращена во вкладку Музыка.
        // Раньше (#AUTO-CACHE-MOVE) тумблер убирали, считая что «Загрузить всё»
        // из вкладки Офлайн покрывает все сценарии. Но авто-загрузка решает
        // другую задачу: кэшировать ИГРАЮЩИЙ трек и следующий за ним в фоне —
        // чтобы при обрыве сети трек продолжал играть из кеша, а следующий
        // уже был готов. «Загрузить всё» качает всю библиотеку разом, это
        // другое. Поэтому тумблер нужен.
        //
        // PlayerConnection при autoCacheAudio=true:
        //   1) на onPlay → enqueueDownload(currentTrack) — кешит играющий трек;
        //   2) precacheNext() — ставит в очередь следующий трек заранее;
        //   3) при окончании URL — пере-резолвит и кешит заново.
        // Файлы складываются в ту же папку, что и «Загрузить всё» (s.musicDownloadPath).
        //
        // Переименование «Авто Кеш Аудио» → «Авто загрузка Аудио»: слово «кеш»
        // путало (кеш это технический термин), «загрузка» понятнее пользователю.
        // Поле в SovaPrefs осталось autoCacheAudio (без переименования, back-compat).
        item { SectionHeader("Авто-загрузка") }
        item {
            ToggleRow(
                title = "Авто загрузка Аудио",
                subtitle = "При включении играющий трек и следующий за ним " +
                    "автоматически кэшируются в фоне. Файлы сохраняются в папку " +
                    "«Аудио» (вкладка Офлайн). Полезно: при обрыве интернета " +
                    "трек доиграет до конца, а следующий уже будет готов. " +
                    "При выключении — только ручная загрузка через «Загрузить всё» " +
                    "или кнопку скачивания у трека.",
                checked = s.autoCacheAudio,
            ) { scope.launch { app.prefs.setAutoCacheAudio(it) } }
        }
    }
}

// ════════════════════════════════════════════════════════════════════
//  Tab: Офлайн  (#OFFLINE-TAB)
// ════════════════════════════════════════════════════════════════════

/**
 * #OFFLINE-TAB: управление офлайн-кэшем аудио.
 *
 * Содержит:
 *  - Путь сохранения (PathSettingRow — переиспользуется из MusicTab).
 *  - Формат файлов (M4A по умолчанию | MP3 opt-in через ffmpeg-kit, P0 #2).
 *  - Хранилище: live-статистика из [re.pinok.media.TrackDownloadManager].
 *  - «Очистить всё» → [TrackDownloadManager.clearAllDownloads] (с confirm).
 *  - «Загрузить всё» → пагинация audioGet + [TrackDownloadManager.enqueueAll].
 *    Sequential queue (Fix #265) качает по одному треку за раз.
 */
@Composable
private fun OfflineTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    context: android.content.Context,
) {
    // Live-карта загрузок — recompose при каждом изменении (enqueue/progress/done).
    val downloadsMap by re.pinok.media.TrackDownloadManager.downloads.collectAsState()
    val completedCount = downloadsMap.values.count { it.isCompleted }
    val activeCount = downloadsMap.values.count { it.isInProgress }
    // totalBytes делает File I/O (getLocalFile per track) — пересчитываем ТОЛЬКО
    // при смене completedCount (трек доскачался / удалён), а не на каждый progress-tick
    // сегмента (иначе O(N) File.exists на каждом из 50 сегментов трека = jank).
    // #ANR-MAIN-IO (2026-09-04): плюс — сам расчёт перенесён на Dispatchers.IO:
    // для большой библиотеки (2516 треков) remember-блок на main давал секунды
    // блокировки при каждом изменении completedCount (каждое завершение загрузки).
    var totalBytes by remember { mutableStateOf(0L) }
    LaunchedEffect(completedCount) {
        totalBytes = withContext(Dispatchers.IO) {
            re.pinok.media.TrackDownloadManager.getTotalDownloadedBytes()
        }
    }
    // queueSize — ConcurrentLinkedQueue.size() O(n), n мало (<100); пересчитываем
    // при изменении activeCount (enqueue / worker-take / complete меняют карту).
    val queueSize = remember(activeCount, completedCount) {
        re.pinok.media.TrackDownloadManager.getQueueSize()
    }
    // #OFFLINE-STATUS-1: разбивка по статусам — чтобы пользователь ВИДЕЛ дохлые
    // треки и siren-кеш. deadTracks — для секции «Недоступные».
    val failedCount = downloadsMap.values.count { it.status == DownloadStatus.FAILED }
    val deadCount = downloadsMap.values.count { it.isDead }
    val sirenCount = downloadsMap.values.count { it.isSirenCache }
    val deadTracks = remember(downloadsMap) {
        downloadsMap.values.filter { it.isDead }.sortedByDescending { it.trackId }
    }

    var showClearDialog by remember { mutableStateOf(false) }
    var showDownloadAllDialog by remember { mutableStateOf(false) }
    var downloadAllStatus by remember { mutableStateOf<DownloadAllStatus>(DownloadAllStatus.Idle) }

    // #DEAD-RECHECK: авто-проверка дохлых треков при открытии вкладки Офлайн.
    // Треки dead >1ч перепроверяются через audioGetById — VK мог пере-выдать URL.
    // Запускается ОДИН раз при первом входе во вкладку (Unit key). Если URL
    // восстановлен — трек авто-ставится в очередь (revived), пользователь видит
    // прогресс вместо «недоступен».
    LaunchedEffect(Unit) {
        val toRecheck = re.pinok.media.TrackDownloadManager.getDeadTracksForRecheck()
        if (toRecheck.isEmpty()) return@LaunchedEffect
        AppLog.i("Settings", "autoRecheck: ${toRecheck.size} dead tracks to recheck")
        var revived = 0
        for (st in toRecheck) {
            val minimal = Track(
                id = st.trackId, ownerId = st.ownerId,
                artist = st.artist, title = st.title,
                duration = 0, url = null,
            )
            val resolved = app.apiClient.audioGetById(minimal)
            if (resolved != null && resolved.url != null) {
                re.pinok.media.TrackDownloadManager.enqueueDownload(resolved)
                revived++
            }
        }
        if (revived > 0) {
            AppLog.i("Settings", "autoRecheck: revived $revived/${toRecheck.size} dead tracks")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ── Путь сохранения ──────────────────────────────────────────
        item { SectionHeader("Путь сохранения") }
        item {
            PathSettingRow(
                label = "Папка для скачанных аудио",
                currentPath = s.musicDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setMusicDownloadPath(newPath)
                        re.pinok.media.TrackDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Music/PinoK",
            )
        }
        // Видео-путь дублирован из вкладки Видео — пользователь ищет все пути
        // сохранения в одном месте (запрос пользователя 2026-11-04).
        item {
            PathSettingRow(
                label = "Папка для скачанных видео",
                currentPath = s.videoDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setVideoDownloadPath(newPath)
                        re.pinok.media.VideoDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Movies/PinoK",
            )
        }

        // ── Фоновая загрузка (Fix #382 #DL-DISPATCH-PERSIST / #DL-WAKELOCK) ──
        // Персистентная очередь + foreground-сервис + wakelock — в TrackDownloadManager/
        // MusicDownloadService. Здесь — ключевой системный рычаг: без отключения
        // оптимизации батареи OEM-менеджеры (MTK/Samsung/Xiaomi) убивают процесс с
        // очередью при уходе в фон, и никакой диспетчер не поможет.
        item { SectionHeader("Фоновая загрузка") }
        item {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            // #NULL-ЯВНО: явная проверка вместо ?. — pm может быть null только при
            // экзотическом отказе системы; true = «оптимизация включена»
            // (безопасный дефолт: строка предложит открыть системный диалог).
            val batteryOptimized = if (pm == null) {
                true
            } else {
                !pm.isIgnoringBatteryOptimizations(context.packageName)
            }
            Card(modifier = Modifier.fillMaxWidth().clickable {
                if (batteryOptimized) {
                    try {
                        // Direct-диалог: «Разрешить приложению PinoK не оптимизировать
                        // батарею?» — требует REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                        // (объявлен в манифесте, Fix #382).
                        context.startActivity(
                            Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + context.packageName),
                            )
                        )
                    } catch (e: Exception) {
                        // Некоторые прошивки убирают direct-intent — открываем системный список.
                        try {
                            context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        } catch (e2: Exception) {
                            AppLog.w("MusicTab", "battery optimization intent failed: " + e2.message)
                            Toast.makeText(context, "Не удалось открыть настройки батареи", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, "Оптимизация батареи уже отключена для PinoK", Toast.LENGTH_SHORT).show()
                }
            }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.DownloadForOffline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Оптимизация батареи",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            if (batteryOptimized) {
                                "ВКЛЮЧЕНА — Android может убивать загрузки в фоне. " +
                                    "Нажмите и разрешите работу без оптимизации."
                            } else {
                                "Отключена — очередь загрузок доживёт в фоне. " +
                                    "Очередь сохраняется на диск и восстанавливается после перезапуска."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // #POWER-TAB (2026-12-20): секция «Энергопотребление» перенесена в
        // самостоятельную вкладку POWER (PowerTab) по заказу пользователя.

        // ── Формат файлов ─────────────────────────────────────────────
        item { SectionHeader("Формат файлов") }
        item {
            AudioFormatRow(current = s.audioFormat) { fmt ->
                scope.launch { app.prefs.setAudioFormat(fmt) }
            }
        }

        // ── Метаданные и имена файлов (§42.12 P1 #3 / P2 #8 / P2 #9 / P1 #5) ─
        item { SectionHeader("Метаданные и имена") }
        item {
            ToggleRow(
                title = "Писать теги (©nam, ©ART, ©alb)",
                subtitle = "По умолчанию ВКЛ. В .m4a записываются MP4-теги: " +
                    "название, артист, альбом, кодировщик («PinoK»). Теги видны " +
                    "в любом плеере (Google Play Music, Poweramp, AIMP). " +
                    "Хеш файла пишется ДО тегов — integrity-check не ломается.",
                checked = s.writeId3Tags,
            ) { scope.launch { app.prefs.setWriteId3Tags(it) } }
        }
        item {
            ToggleRow(
                title = "Тексты песен из Genius",
                subtitle = "По умолчанию ВЫКЛ. При включении: для каждого трека " +
                    "дополнительный запрос к genius.com, текст пишется в тег ©lyr. " +
                    "Хрупко: если Genius поменяет вёрстку — перестанет работать " +
                    "(трек сохранится, просто без текста). Замедляет скачивание.",
                checked = s.writeGeniusLyrics,
            ) { scope.launch { app.prefs.setWriteGeniusLyrics(it) } }
        }
        item {
            ToggleRow(
                title = "Промо-комментарий",
                subtitle = "По умолчанию ВЫКЛ. Добавляет в тег cmt строку " +
                    "«Downloaded by PinoK v<version>». Опционально, для распространения.",
                checked = s.writePromoComment,
            ) { scope.launch { app.prefs.setWritePromoComment(it) } }
        }
        item {
            ToggleRow(
                title = "Номер трека в имени файла",
                subtitle = "По умолчанию ВКЛ. При скачивании плейлиста добавляет " +
                    "префикс «NN. » (01., 02., ...). Удобно для сохранения порядка " +
                    "в файловом менеджере. Для одиночных треков не используется.",
                checked = s.numTracksInPlaylist,
            ) { scope.launch { app.prefs.setNumTracksInPlaylist(it) } }
        }

        // ── Метод конвертации (§42.12 P3 #11) ─────────────────────────
        item { SectionHeader("Метод конвертации Siren") }
        item {
            ConvertMethodRow(current = s.audioConvertMethod) { method ->
                scope.launch { app.prefs.setAudioConvertMethod(method) }
            }
        }

        // ── Хранилище ─────────────────────────────────────────────────
        item { SectionHeader("Хранилище") }
        item {
            OfflineStatsCard(
                downloadedCount = completedCount,
                totalBytes = totalBytes,
                activeCount = activeCount,
                queueSize = queueSize,
                failedCount = failedCount,
                deadCount = deadCount,
                sirenCount = sirenCount,
            )
        }

        // ── Что значат значки (#WIFI-LEGEND) ──────────────────────────
        // Инструкция-расшифровка: что значит зелёный Wi-Fi на скачанном треке
        // (siren-кеш), чем отличается от обычной галки (M4A) и красного значка
        // (недоступен). Ставим сразу после статистики — естественный поток:
        // вижу числа → вижу расшифровку статусов → вижу действия.
        item { SectionHeader("Что значят значки") }
        item { OfflineLegendCard() }

        // ── Действия ──────────────────────────────────────────────────
        item { SectionHeader("Действия") }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier.weight(1f),
                    enabled = completedCount > 0 || activeCount > 0 || queueSize > 0,
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить всё", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showDownloadAllDialog = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.DownloadForOffline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Загрузить всё", maxLines = 1)
                }
            }
        }
        // Inline-статус операции «Загрузить всё».
        item { DownloadAllStatusRow(downloadAllStatus) }

        // ── Недоступные треки (#OFFLINE-STATUS-1) ─────────────────────
        // Треки с DEAD_URL (URL протух/удалён) — то, что пользователь называет
        // «трек скончался». Показываем отдельным списком, только если есть дохлые.
        if (deadTracks.isNotEmpty()) {
            item { SectionHeader("Недоступные (${deadTracks.size})") }
            // #DEAD-RECHECK: кнопка «Повторить все» — массовый retry всех дохлых
            // треков через audioGetById. URL мог протухнуть временно (VK пере-выдал).
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                var revived = 0
                                var stillDead = 0
                                for (st in deadTracks) {
                                    val minimal = Track(
                                        id = st.trackId, ownerId = st.ownerId,
                                        artist = st.artist, title = st.title,
                                        duration = 0, url = null,
                                    )
                                    val resolved = app.apiClient.audioGetById(minimal)
                                    if (resolved != null && resolved.url != null) {
                                        re.pinok.media.TrackDownloadManager.enqueueDownload(resolved)
                                        revived++
                                    } else {
                                        stillDead++
                                    }
                                }
                                AppLog.i("Settings", "retryAll: revived=$revived, stillDead=$stillDead")
                            }
                        },
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Повторить все", maxLines = 1)
                    }
                }
            }
            item {
                DeadTracksCard(
                    tracks = deadTracks,
                    onRetry = { st ->
                        scope.launch {
                            // Пере-резолвим URL через audioGetById и ставим в очередь.
                            val minimal = Track(
                                id = st.trackId, ownerId = st.ownerId,
                                artist = st.artist, title = st.title,
                                duration = 0, url = null,
                            )
                            val resolved = app.apiClient.audioGetById(minimal)
                            if (resolved != null && resolved.url != null) {
                                re.pinok.media.TrackDownloadManager.enqueueDownload(resolved)
                                AppLog.i("Settings", "retry: re-enqueued dead track #${st.trackId}")
                            } else {
                                AppLog.w("Settings", "retry: audioGetById returned no URL for #${st.trackId}")
                            }
                        }
                    },
                    onRemove = { st ->
                        re.pinok.media.TrackDownloadManager.removeDownload(st.trackId)
                    },
                )
            }
        }
    }

    // ── Confirm: Очистить всё ────────────────────────────────────────
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Очистить офлайн-кэш?") },
            text = {
                Text(
                    "Будут удалены все $completedCount скачанных аудио " +
                        "(${fmtSize(totalBytes)}) и отменена текущая очередь загрузки. " +
                        "Действие необратимо.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    re.pinok.media.TrackDownloadManager.clearAllDownloads()
                }) { Text("Очистить") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Отмена") }
            },
        )
    }

    // ── Confirm: Загрузить всё ───────────────────────────────────────
    if (showDownloadAllDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadAllDialog = false },
            title = { Text("Загрузить всю музыку?") },
            text = {
                Text(
                    "Будут загружены все треки из вашей библиотеки (кроме уже " +
                        "скачанных). Файлы ставятся в очередь и качаются по одному " +
                        "(sequential queue). Уже скачано: $completedCount. " +
                        "Это может занять продолжительное время и расходовать трафик.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDownloadAllDialog = false
                    scope.launch {
                        downloadAllStatus = DownloadAllStatus.Counting
                        val all = ArrayList<re.pinok.data.model.Track>()
                        try {
                            val first = app.apiClient.audioGetWithCount(count = 100, offset = 0)
                            val total = first.first
                            all.addAll(first.second)
                            downloadAllStatus = DownloadAllStatus.CountingProgress(all.size, total)
                            var offset = first.second.size
                            // Cap at 5000 to avoid runaway loops on huge libraries.
                            while (offset < total && all.size < 5000) {
                                val page = app.apiClient.audioGet(count = 100, offset = offset)
                                if (page.isEmpty()) break
                                all.addAll(page)
                                offset += page.size
                                downloadAllStatus = DownloadAllStatus.CountingProgress(all.size, total)
                            }
                        } catch (e: Exception) {
                            val errMsg = e.message
                            val errText = if (errMsg != null) errMsg else "network error"
                            downloadAllStatus = DownloadAllStatus.Error(errText)
                            return@launch
                        }
                        downloadAllStatus = DownloadAllStatus.Enqueuing(all.size)
                        val enqueued = re.pinok.media.TrackDownloadManager.enqueueAll(all)
                        downloadAllStatus = DownloadAllStatus.Done(enqueued, all.size)
                    }
                }) { Text("Загрузить") }
            },
            dismissButton = {
                TextButton(onClick = { showDownloadAllDialog = false }) { Text("Отмена") }
            },
        )
    }
}

/**
 * #POWER-TAB (2026-12-20): самостоятельная вкладка «Энергопотребление» —
 * PowerSection вынесен из OfflineTab (заказ: разделу нужна своя вкладка).
 * Каркас — канонический LazyColumn(8.dp/spacedBy(8.dp)), как PermissionsTab.
 */
@Composable
private fun PowerTab(context: android.content.Context) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { PowerSection(context = context) }
    }
}

/**
 * #POWER-GRAPH (2026-12-19): раздел «Энергопотребление» (Настройки → Энергопотребление).
 *
 * Данные из [re.pinok.PowerMonitor] (самосэмплирование BatteryManager):
 *  - «Сейчас» — ток всей батареи (мА), температура, Зарядка/Батарея;
 *  - «За час» / «За сутки» — интеграл мкА → мА·ч (per-app атрибуции в
 *    публичных API нет → оценка, не точное измерение процесса);
 *  - «≈% батареи» за сутки — относительно полной ёмкости (остаток
 *    CHARGE_COUNTER делится на долю level/scale; #POWER-FIX: ранее делили
 *    на сам остаток — процент завышался на разряженной батарее);
 *  - доли foreground и screen-on за 24ч; «Данные» — размер буфера и глубина.
 *
 * Обновление: при входе во вкладку + кнопка «Обновить» (refreshTick →
 * пересчёт в LaunchedEffect; чтение DataStore/Gson — на Dispatchers.IO).
 */
@Composable
private fun PowerSection(context: android.content.Context) {
    var stats by remember { mutableStateOf<re.pinok.PowerStats?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    LaunchedEffect(refreshTick) {
        stats = withContext(Dispatchers.IO) { re.pinok.PowerMonitor.stats(context) }
    }
    val st = stats
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Энергопотребление")

        // ── График 24ч: бары мА·ч по часам (Canvas, авто-масштаб) ──────
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                if (st == null || st.sampleCount < 2) {
                    // Меньше 2 сэмплов — интеграл/график не имеют смысла.
                    Text(
                        "Данные собираются — нужны ~2 минуты работы приложения",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    PowerHourlyChart(st.hourly)
                }
            }
        }

        // ── Метрики: канонический паттерн Card → Row(16.dp) → Icon → Column ──
        PowerMetricRow(
            icon = Icons.Outlined.Bolt,
            title = "Сейчас",
            subtitle = if (st == null) "…" else {
                val state = if (st.charging) "Зарядка" else "Батарея"
                // #UNITS-FIX: недостоверный/устаревший сэмпл не выдаём за ток.
                val age = if (st.lastSampleAgeMin > 5) " • сэмпл ${st.lastSampleAgeMin} мин назад" else ""
                val cur = if (st.currentMa < 0f) "нет достоверных данных" else "%.0f мА".format(st.currentMa)
                "$cur • %.1f °C • %s".format(st.tempC, state) + age
            },
        )
        PowerMetricRow(
            icon = Icons.Outlined.Schedule,
            title = "За час",
            subtitle = if (st == null) "…" else "%.1f мА·ч".format(st.hourMah),
        )
        PowerMetricRow(
            icon = Icons.Outlined.BatteryStd,
            title = "За сутки",
            subtitle = if (st == null) "…" else {
                val pct = if (st.dayPercent > 0f) " • ≈%.0f%% батареи".format(st.dayPercent) else ""
                "%.1f мА·ч%s".format(st.dayMah, pct)
            },
        )
        PowerMetricRow(
            icon = Icons.Outlined.Insights,
            title = "Foreground/Background",
            subtitle = if (st == null) "…" else "%.0f%%/%.0f%%".format(st.fgShare, 100f - st.fgShare),
        )
        PowerMetricRow(
            icon = Icons.Outlined.Visibility,
            title = "Экран включён",
            subtitle = if (st == null) "…" else "%.0f%% времени".format(st.screenShare),
        )
        PowerMetricRow(
            icon = Icons.Outlined.Storage,
            title = "Данные",
            subtitle = if (st == null) "…" else {
                val hours = st.sampleCount / 60 // 1 сэмпл/мин (верхняя граница буфера — 25ч)
                "${st.sampleCount} сэмплов • ~$hours ч истории"
            },
        )

        // ── Кнопка-строка «Обновить» (Refresh — см. импорты #BATTERY-EXEMPT) ──
        Card(modifier = Modifier.fillMaxWidth().clickable { refreshTick++ }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Обновить", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        "Пересчитать метрики из буфера сэмплов",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ── Кнопка-строка «Системный расход батареи» (deep-link) ──────
        // Паттерн PushDiagnosticsCard: Settings.ACTION_APPLICATION_DETAILS_SETTINGS +
        // package: — экран App info системных настроек.
        Card(modifier = Modifier.fillMaxWidth().clickable {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + context.packageName))
                )
            } catch (e: Exception) {
                AppLog.w("SettingsScreen", "#POWER-GRAPH: app-details intent failed: " + e.message)
            }
        }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.BatteryAlert, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Системный расход батареи",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "Открыть экран Android: траты батареи этим приложением",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * #POWER-GRAPH (2026-12-19): строка метрики — канонический паттерн карточки
 * вкладки (Icon primary → Spacer 16 → заголовок bodyLarge/Medium + подпись
 * bodySmall onSurfaceVariant).
 */
@Composable
private fun PowerMetricRow(icon: ImageVector, title: String, subtitle: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * #POWER-GRAPH (2026-12-19): Canvas-график за 24ч — 24 бара мА·ч по часам
 * (стиль по прецеденту AdminStatsScreenW47 Canvas-чартов, не копипаст).
 * Авто-масштаб по максимуму часа (защита от 0); нулевой час — полоска 2dp
 * onSurfaceVariant alpha 0.3; снизу — тонкая baseline. Ось: idx 0 = «24ч
 * назад», idx 23 = «сейчас» (PowerMonitor.stats — корзины по возрасту сэмпла).
 */
@Composable
private fun PowerHourlyChart(hourly: List<Float>) {
    val barColor = MaterialTheme.colorScheme.primary
    val dimColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxHour = (hourly.maxOrNull() ?: 0f).coerceAtLeast(0.5f) // защита от 0
    Box(modifier = Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gap = 2.dp.toPx()
            val barW = size.width / 24f
            val barWInner = (barW - gap).coerceAtLeast(1f)
            val availableH = size.height - gap
            // baseline: тонкая линия onSurfaceVariant по низу графика
            drawLine(
                color = dimColor.copy(alpha = 0.4f),
                start = Offset(0f, size.height - gap / 2f),
                end = Offset(size.width, size.height - gap / 2f),
                strokeWidth = 1.dp.toPx(),
            )
            for (i in 0..23) {
                val v = hourly.getOrElse(i) { 0f }
                val x = i * barW
                if (v > 0f) {
                    val h = (v / maxHour * availableH).coerceIn(gap, availableH)
                    drawRect(
                        color = barColor.copy(alpha = 0.85f),
                        topLeft = Offset(x, size.height - gap - h),
                        size = Size(barWInner, h),
                    )
                } else {
                    // нулевой час — полоска 2dp onSurfaceVariant alpha 0.3
                    drawRect(
                        color = dimColor.copy(alpha = 0.3f),
                        topLeft = Offset(x, size.height - gap - gap),
                        size = Size(barWInner, gap),
                    )
                }
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("24ч", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("12ч", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("сейчас", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Состояние операции «Загрузить всё».
 *
 * Idle → Counting → CountingProgress(fetched,total) → Enqueuing(total) →
 *   Done(enqueued,total) | Error(message).
 */
private sealed class DownloadAllStatus {
    object Idle : DownloadAllStatus()
    object Counting : DownloadAllStatus()
    data class CountingProgress(val fetched: Int, val total: Int) : DownloadAllStatus()
    data class Enqueuing(val total: Int) : DownloadAllStatus()
    data class Done(val enqueued: Int, val total: Int) : DownloadAllStatus()
    data class Error(val message: String) : DownloadAllStatus()
}

/** Inline-карточка статуса «Загрузить всё» (показывается только если не Idle). */
@Composable
private fun DownloadAllStatusRow(status: DownloadAllStatus) {
    if (status is DownloadAllStatus.Idle) return

    val isBusy = status is DownloadAllStatus.Counting ||
        status is DownloadAllStatus.CountingProgress ||
        status is DownloadAllStatus.Enqueuing

    val text: String = when (status) {
        DownloadAllStatus.Counting -> "Подсчёт треков…"
        is DownloadAllStatus.CountingProgress -> "Получено ${status.fetched} из ${status.total} треков…"
        is DownloadAllStatus.Enqueuing -> "Постановка в очередь: ${status.total} треков…"
        is DownloadAllStatus.Done -> "Поставлено в очередь: ${status.enqueued} из ${status.total} " +
            "(уже скачанные пропущены)"
        is DownloadAllStatus.Error -> "Ошибка: ${status.message}"
        DownloadAllStatus.Idle -> ""  // unreachable (handled above)
    }
    val tint = if (status is DownloadAllStatus.Done) MaterialTheme.colorScheme.primary
        else if (status is DownloadAllStatus.Error) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant
    val icon = if (status is DownloadAllStatus.Error) Icons.Outlined.WarningAmber
        else Icons.Outlined.DownloadForOffline

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = tint)
        }
    }
}

/** Радио-выбор формата сохранения (M4A / MP3). */
@Composable
private fun QualityRow(current: AudioQuality, onChange: (AudioQuality) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Битрейт MP3",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                "Влияет на размер файла: 128kbps ~1MB/мин, 320kbps ~2.4MB/мин",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            for (q in AudioQuality.entries) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onChange(q) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = current == q, onClick = { onChange(q) })
                    Spacer(Modifier.width(8.dp))
                    Text(q.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun AudioFormatRow(current: AudioFormat, onChange: (AudioFormat) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Формат сохранения скачанных аудио",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            for (fmt in AudioFormat.entries) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onChange(fmt) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = current == fmt, onClick = { onChange(fmt) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(fmt.label, style = MaterialTheme.typography.bodyLarge)
                        if (fmt == AudioFormat.M4A) {
                            Text(
                                "AAC в MP4-контейнере. Играет везде, без зависимостей. " +
                                    "Используется по умолчанию. Siren-треки транскодируются " +
                                    "в M4A через ffmpeg-kit (§42.12 P0 #2).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                "Универсальный формат для экспорта (рингтоны, плееры), " +
                                    "ID3v2.4 теги. ffmpeg-kit подключён (P0 #2) — MP3 " +
                                    "кодирование доступно через transcoding pipeline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * §42.12 P3 #11: выбор метода конвертации Siren-треков.
 *
 * Две опции:
 *  - siren_transcoder (default): ffmpeg-kit декодирует Siren→AAC офлайн.
 *    Трек играет без интернета. +15-20 MB к APK (native libs).
 *  - hls_native: Siren-треки кэшируются как .ts (codec=siren), стримятся
 *    онлайн через HLS. Wi-Fi бейдж в UI. Меньше размер APK, но нужен интернет.
 *
 * VKNext имеет 3 метода (ffmpeg/hlsjs/vknext cloud). У нас cloud недоступен —
 * только 2 локальных. Default: siren_transcoder (P0 #2 уже подключён).
 */
@Composable
private fun ConvertMethodRow(current: String, onChange: (String) -> Unit) {
    val methods = listOf(
        Triple(
            "siren_transcoder",
            "Siren-транскодер (ffmpeg-kit)",
            "По умолчанию. Siren-треки декодируются в M4A офлайн через " +
                "ffmpeg-kit. Трек играет без интернета. +15-20 MB к APK.",
        ),
        Triple(
            "hls_native",
            "HLS-нативный (без транскодера)",
            "Siren-треки кэшируются как .ts, стримятся онлайн через HLS. " +
                "Wi-Fi бейдж в UI. Меньше размер APK, но нужен интернет " +
                "для проигрывания siren-кэша.",
        ),
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Как обрабатывать Siren-треки (VK проприетарный кодек)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            for ((key, title, desc) in methods) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onChange(key) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = current == key, onClick = { onChange(key) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Карточка статистики хранилища: размер + количество + активная очередь. */
@Composable
private fun OfflineStatsCard(
    downloadedCount: Int,
    totalBytes: Long,
    activeCount: Int,
    queueSize: Int,
    failedCount: Int = 0,
    deadCount: Int = 0,
    sirenCount: Int = 0,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Скачано",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "${fmtSize(totalBytes)} ($downloadedCount треков)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                )
            }
            if (activeCount > 0 || queueSize > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Очередь загрузки",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "$activeCount активных, $queueSize ожидают",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            // #OFFLINE-STATUS-1: разбивка ошибок и siren-кеша.
            if (failedCount > 0 || sirenCount > 0) {
                val parts = ArrayList<String>()
                if (deadCount > 0) parts.add("недоступно $deadCount")
                if (failedCount - deadCount > 0) parts.add("ошибок ${failedCount - deadCount}")
                if (sirenCount > 0) parts.add("siren-кеш $sirenCount")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Ошибки / кеш",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        parts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = if (deadCount > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (downloadedCount == 0 && activeCount == 0 && queueSize == 0) {
                Text(
                    "Пока ничего не скачано. Включите «Авто загрузка Аудио» во вкладке " +
                        "«Музыка» или нажмите «Загрузить всё».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}


/**
 * #OFFLINE-STATUS-1: Список «недоступных» треков (DEAD_URL — URL протух/удалён).
 *
 * Каждый трек — строка с названием/артистом + кнопки «Повторить» (пере-резолв
 * URL через audioGetById → enqueue) и «Удалить» (убрать из списка/диска).
 * Список скроллится если треков много (max-h с overflow).
 */
@Composable
private fun DeadTracksCard(
    tracks: List<DownloadState>,
    onRetry: (DownloadState) -> Unit,
    onRemove: (DownloadState) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            tracks.forEachIndexed { idx, st ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            st.title.ifBlank { "#${st.trackId}" },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            st.artist.ifBlank { "неизвестный исполнитель" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { onRetry(st) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Refresh, "Повторить", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onRemove(st) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Delete, "Удалить", modifier = Modifier.size(18.dp))
                    }
                }
                if (idx < tracks.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}

/**
 * #WIFI-LEGEND: карточка-инструкция, расшифровывающая значки скачивания.
 *
 * Пользователь спросил: «почему значок скачано имеет зелёную отметку в виде
 * ви-фи». Это siren-кеш: файл есть (COMPLETED, codec=siren), но офлайн НЕ
 * играется — трек стримится онлайн через HLS, потому что Siren (проприетарный
 * VK кодек, модификация ITU-T G.722.1, 16kHz mono) не декодируется ExoPlayer.
 * Маленький зелёный Wi-Fi в углу = «нужен интернет для воспроизведения».
 *
 * Карточка показывает три варианта значка ровно в том виде, в каком они
 * рисуются в MusicScreen.kt (DownloadDone 20dp + Wifi 10dp BottomEnd offset 1dp,
 * цвет 0xFF22C55E), чтобы пользователь узнал их вживую.
 */
@Composable
private fun OfflineLegendCard() {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val sirenGreen = Color(0xFF22C55E)
    val deadRed = MaterialTheme.colorScheme.error

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Заголовок карточки.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    "Что значат значки у треков",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Строка 1: полноценный офлайн-кеш (M4A).
            LegendRow(
                badge = {
                    Icon(
                        Icons.Filled.DownloadDone,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = "Скачано (M4A)",
                description = "Трек полностью сохранён в формате M4A. " +
                    "Играет офлайн без интернета. Тап по значку — удалить файл.",
                titleColor = MaterialTheme.colorScheme.onSurface,
                descColor = muted,
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )

            // Строка 2: siren-кеш (Wi-Fi бейдж) — то, ради чего сделана карточка.
            LegendRow(
                badge = {
                    // Точно такой же Box, как в MusicScreen.kt: DownloadDone 20dp
                    // + Wifi 10dp в BottomEnd, offset 1.dp, цвет 0xFF22C55E.
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.DownloadDone,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Icon(
                            Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = sirenGreen,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 1.dp, y = 1.dp)
                                .size(11.dp),
                        )
                    }
                },
                title = "Онлайн-кеш (Siren)",
                description = "Файл скачан, но VK отдал его в кодеке Siren " +
                    "(проприетарный формат, модификация G.722.1). ExoPlayer не " +
                    "умеет декодировать Siren офлайн — трек стримится через HLS " +
                    "при наличии интернета. Зелёный значок Wi-Fi означает: " +
                    "для проигрывания нужно подключение. Тап — удалить кеш.",
                titleColor = MaterialTheme.colorScheme.onSurface,
                descColor = muted,
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )

            // Строка 3: недоступный трек (DEAD_URL).
            LegendRow(
                badge = {
                    Icon(
                        Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = deadRed,
                        modifier = Modifier.size(22.dp),
                    )
                },
                title = "Недоступен",
                description = "URL трека протух или трек удалён владельцем. " +
                    "VK пере-выдаёт URL не сразу. Нажмите «Повторить все» ниже — " +
                    "приложение попробует пере-резолвить URL через audioGetById " +
                    "и поставить трек в очередь заново.",
                titleColor = MaterialTheme.colorScheme.onSurface,
                descColor = muted,
            )
        }
    }
}

/** Один ряд инструкции: значок-пример слева, заголовок+описание справа. */
@Composable
private fun LegendRow(
    badge: @Composable () -> Unit,
    title: String,
    description: String,
    titleColor: Color,
    descColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Фиксированная ширина под бейдж — чтобы заголовки выровнялись по вертикали.
        Box(
            modifier = Modifier.size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            badge()
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = descColor,
            )
        }
    }
}


// ══════════════════════════════════════════════════════════════════════
//  Tab: Видео
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun VideoTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    context: android.content.Context,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Качество воспроизведения") }
        item { VideoQualityCard(s, app, scope) }
        // Fix #387: предел качества на мобильной сети (экономия трафика).
        item { MobileVideoQualityCard(s, app, scope) }
        // #VIDEO-AUTOPLAY: тумблер автовоспроизведения при открытии видео.
        // Default ON — пользователь запросил «по умолчанию включено».
        // При выключении ExoPlayer создаётся с playWhenReady=false и
        // LifecycleStartEffect не форсирует play при возврате из фона.
        item {
            ToggleRow(
                title = "Автовоспроизведение при открытии",
                subtitle = "По умолчанию ВКЛ. Видео начинает играть сразу при " +
                    "открытии плеера. При выключении — плеер готов, но ждёт " +
                    "нажатия кнопки play. Полезно если не хотите автоматически " +
                    "звучать звук при случайном тапе на видео в ленте.",
                checked = s.videoAutoplay,
            ) { scope.launch { app.prefs.setVideoAutoplay(it) } }
        }
        // Fix #VIDEO-BLOCK-ADS: блокировка рекламных видео в плеере.
        // Default ON — рекламные ролики (is_ad / is_promoted) не воспроизводятся,
        // в плеере показывается заглушка «Реклама заблокирована».
        item {
            ToggleRow(
                title = "Блокировать рекламные видео",
                subtitle = "Не воспроизводить рекламные ролики (is_ad / is_promoted). " +
                    "Выключили — при открытии такого видео в плеере вместо воспроизведения " +
                    "показывается заглушка «Реклама заблокирована» и кнопка «Закрыть».",
                checked = s.videoBlockAds,
            ) { scope.launch { app.prefs.setVideoBlockAds(it) } }
        }

        // #PIP-SIZE-DIRECT (2026-12-02): размер PiP-окна в процентах (40..160,
        // шаг 5, дефолт 100; ПРЯМАЯ логика: меньше 100 = меньше окно, больше 100 =
        // больше). Читается в VideoPipActivity.applyPipSize.
        item { SectionHeader("Картинка в картинке") }
        item {
            Card {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    // #PIP-SIZE-DROPDOWN (2026-12-02): выпадающий список размеров PiP
                    // вместо слайдера. Android НЕ имеет API для абсолютного размера —
                    // setAspectRatio единственный рычаг (ratio → площадь). VK web тоже
                    // не управляет PiP размером (disablePiPResizeHandling: true).
                    // Список предлагает именованные пресеты с конкретными процентами.
                    val pipPresets = remember {
                        listOf(
                            40 to "Минимальный (40%)",
                            60 to "Маленький (60%)",
                            80 to "Средний (80%)",
                            100 to "Обычный (100%)",
                            120 to "Большой (120%)",
                            140 to "Крупный (140%)",
                            160 to "Максимальный (160%)",
                        )
                    }
                    val currentPresetLabel = pipPresets.minByOrNull { kotlin.math.abs(it.first - s.pipSizePercent) }?.second ?: "Обычный (100%)"
                    var pipDropdownExpanded by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Размер окна PIP",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box {
                            TextButton(onClick = { pipDropdownExpanded = true }) {
                                Text(currentPresetLabel, color = MaterialTheme.colorScheme.primary)
                            }
                            DropdownMenu(
                                expanded = pipDropdownExpanded,
                                onDismissRequest = { pipDropdownExpanded = false },
                            ) {
                                pipPresets.forEach { (percent, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            pipDropdownExpanded = false
                                            scope.launch { app.prefs.setPipSizePercent(percent) }
                                        },
                                        leadingIcon = if (percent == s.pipSizePercent) {
                                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                    // Тонкая настройка слайдером (для промежуточных значений, шаг 5%)
                    Text(
                        "Тонкая настройка (шаг 5%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                    Slider(
                        value = s.pipSizePercent.toFloat(),
                        onValueChange = { v ->
                            scope.launch { app.prefs.setPipSizePercent(v.toInt()) }
                        },
                        valueRange = 40f..160f,
                        steps = 23,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    // #PIP-SIZE-SYSTEM-NOTE: размер окна PiP в основном задаёт система
                    // Android — настройка влияет ограниченно, это норма, не баг.
                    Text(
                        "Размер окна PiP в основном задаёт система Android — настройка " +
                            "влияет ограниченно (это норма, не баг).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp).padding(horizontal = 4.dp),
                    )
                }
            }
        }

        // W30-3 #VIDEO-BG-PLAYER: шаг прокрутки фонового видео-плеера.
        // Кнопки «−N сек / +N сек» на lock-screen/в медиа-уведомлении
        // (VideoPlaybackService) прокручивают видео на выбранный шаг.
        item { SectionHeader("Фоновое воспроизведение") }
        // #VIDEO-BG-TOGGLE (волна 39): включение/отключение фонового
        // воспроизведения видео (запрос пользователя 2026-09-12 — раздел
        // «Фоновое воспроизведение» без главного тумблера выглядел незаконченным).
        item {
            ToggleRow(
                title = "Фоновое воспроизведение видео",
                subtitle = "По умолчанию ВКЛ. При сворачивании приложения видео " +
                    "продолжает играть со звуком, управление — в медиа-уведомлении " +
                    "и на экране блокировки. При выключении видео ставится на паузу " +
                    "при уходе из приложения.",
                checked = s.videoBackgroundPlay,
            ) { enabled ->
                scope.launch { app.prefs.setVideoBackgroundPlay(enabled) }
                // Немедленное применение при выключении: если видео сейчас играет
                // в фоне — гасим сервис и ставим плеер на паузу (#VIDEO-BG-TOGGLE).
                if (!enabled) {
                    re.pinok.service.VideoPlaybackBus.disableBackgroundNow()
                }
            }
        }
        item {
            val currentStep = s.videoSeekStepSec
            Card {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        "Шаг прокрутки фонового плеера",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Кнопки «±N сек» в уведомлении и на экране блокировки " +
                            "прокручивают видео на выбранный интервал. " +
                            "Звук видео продолжается при сворачивании приложения.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                    )
                    listOf(5, 10, 15).forEach { step ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable { scope.launch { app.prefs.setVideoSeekStepSec(step) } },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = currentStep == step,
                                onClick = { scope.launch { app.prefs.setVideoSeekStepSec(step) } },
                            )
                            Text(
                                "$step секунд",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // #CTRL-COLOR (2026-12-21): выбор цвета значков/полосы/времени плеера — белый сливается со светлыми кадрами.
        // Стиль карточки зеркалит блок «Шаг прокрутки фонового плеера» выше.
        item {
            val currentColor = s.videoControlsColor
            Card {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        "Цвет элементов управления",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Значки, полоса прокрутки и время в видео-плеере. " +
                            "Текущий: " +
                            (VideoControlsTheme.presetFor(currentColor)?.label ?: "Авто (белый)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                    )
                    VideoControlsTheme.PRESETS.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .clickable {
                                    scope.launch { app.prefs.setVideoControlsColor(preset.key) }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = currentColor == preset.key,
                                onClick = {
                                    scope.launch { app.prefs.setVideoControlsColor(preset.key) }
                                },
                            )
                            // Цветовой кружок слева от подписи: fill = цвет пресета,
                            // для «auto» — белый; рамка у «auto» серая (видна на белом).
                            val swatch = preset.argb?.let { Color(it) } ?: Color.White
                            val swatchBorder = preset.argb?.let { Color(it) } ?: Color(0xFF666666)
                            Box(
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(1.dp, swatchBorder, CircleShape),
                            )
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // #AUTO-CACHE-MOVE: «Авто Кеш Историй» перенесён сюда из вкладки Музыка.
        // Логично: истории это видео-контент. При включении StoryVideoDownloadService
        // авто-скачивает истории при просмотре для офлайн-доступа.
        item { SectionHeader("Авто-кэш") }
        item {
            ToggleRow(
                title = "Авто Кеш Историй",
                subtitle = "При включении истории автоматически скачиваются " +
                    "при просмотре — доступны офлайн до истечения 24ч TTL. " +
                    "При выключении — только ручное сохранение.",
                checked = s.autoCacheStories,
            ) { scope.launch { app.prefs.setAutoCacheStories(it) } }
        }
        // #SETTINGS-FIX: лимит кэша историй (был только в Snapshot без UI).
        item {
            val limMb = s.storyCacheLimitMb
            Text(
                "Лимит кэша: ${limMb} MB",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
        item {
            Slider(
                value = s.storyCacheLimitMb.toFloat(),
                onValueChange = { v -> scope.launch { app.prefs.setStoryCacheLimitMb(v.toInt()) } },
                valueRange = 50f..2000f,
                steps = 38, // 50, 100, 150, ..., 2000
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }

        // #VIDEO-PATH: путь сохранения видео. Раньше был захардкожен в
        // VideoDownloadsCard (filesDir/video_downloads) и не давал выбрать
        // папку. Теперь — PathSettingRow с s.videoDownloadPath, аналогично
        // аудио во вкладке Офлайн.
        item { SectionHeader("Путь сохранения") }
        item {
            PathSettingRow(
                label = "Папка для скачанных видео",
                currentPath = s.videoDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setVideoDownloadPath(newPath)
                        re.pinok.media.VideoDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Movies/PinoK",
            )
        }
        // DL-EXTERNAL-ONLY: пути для stories и clips — отдельные PathSettingRow,
        // чтобы пользователь мог их настраивать как у видео/аудио.
        item {
            PathSettingRow(
                label = "Папка для скачанных историй",
                currentPath = s.storyVideoDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setStoryVideoDownloadPath(newPath)
                        re.pinok.media.StoryVideoDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Movies/PinoK/Stories",
            )
        }
        item {
            PathSettingRow(
                label = "Папка для скачанных клипов",
                currentPath = s.clipDownloadPath,
                onPathChange = { newPath ->
                    scope.launch {
                        app.prefs.setClipDownloadPath(newPath)
                        re.pinok.media.ClipVideoDownloadManager.reconfigurePath(newPath)
                    }
                },
                context = context,
                defaultFolder = "Movies/PinoK/Clips",
            )
        }

        item { SectionHeader("Скачанные видео") }
        item { VideoDownloadsCard(context) }
        // OK-IMPL-1 (Stage 7) + FEED-FIX-4 (#349): toggle для встраивания внешних
        // видео (YouTube/OK iframe) И нативного OK-воспроизведения.
        // Default true — пользователь запросил «тумблер включён по умолчанию».
        // VK-видео играет нативно всегда — этот тумблер на VK НЕ влияет.
        // OkVideoRepository (нативный OK path) НЕ использует WebView → НЕ влияет
        // на авторизацию. WebView включается только для YouTube/EXTERNAL_IFRAME.
        item { SectionHeader("Внешние видео") }
        item {
            ToggleRow(
                title = "Воспроизводить из OK / YouTube",
                subtitle = "По умолчанию ВКЛ. VK-видео работает всегда (нативный " +
                    "ExoPlayer, без рекламы). При включении: OK-видео играет " +
                    "нативно (OkVideoRepository → ExoPlayer, без рекламы, без " +
                    "WebView — не влияет на авторизацию); YouTube/external — через " +
                    "WebView с блокировкой рекламы (7 методов: network block, " +
                    "AdmanHTML stub, advForce, flashvars, ad-cap fake, HD force, " +
                    "device-id wipe). При выключении показывается кнопка «Открыть " +
                    "в браузере».",
                checked = s.externalVideosEnabled,
            ) { scope.launch { app.prefs.setExternalVideosEnabled(it) } }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Эквалайзер (Этап 2)
// ══════════════════════════════════════════════════════════════════════
//  Вкл/выкл отдельных эффектов. Скрывает соответствующие вкладки в
//  полноэкранном EqualizerScreen и toggle'ы в упрощённом EQ аудиоплеера.
//
//  Default: все ВКЛ кроме PresetReverb (часто ломает звук на custom ROM).
//
//  ВАЖНО: это НЕ отключает AudioEffect-объект в AudioEffectsEngine —
//  эффект остаётся созданным (на случай если пользователь вернётся),
//  но enabled=false и UI не даёт к нему доступа.
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun EqualizerTab() {
    // Читаем snapshot один раз при входе. Перечитывается при возврате на вкладку
    // (LazyColumn item recompose). Для мгновенного отклика используем mutableState.
    var flags by remember { mutableStateOf(re.pinok.media.EqualizerFeatureFlags.snapshot()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            SectionHeader("Видимость эффектов")
        }
        item {
            Text(
                "Отключите эффекты, которые не нужны или плохо работают " +
                "на вашем устройстве. Они исчезнут из экрана эквалайзера " +
                "и упрощённой панели в плеере. Сами настройки сохраняются.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        item {
            ToggleRow(
                title = "Эквалайзер (полосы)",
                subtitle = "Частотные полосы ±15 dB. Базовая функция — " +
                    "рекомендуется оставить включённым.",
                checked = flags.eqEnabled,
            ) { on ->
                re.pinok.media.EqualizerFeatureFlags.setEqEnabled(on)
                flags = re.pinok.media.EqualizerFeatureFlags.snapshot()
            }
        }
        item {
            ToggleRow(
                title = "BassBoost",
                subtitle = "Усиление низких частот (0..1000).",
                checked = flags.bassEnabled,
            ) { on ->
                re.pinok.media.EqualizerFeatureFlags.setBassEnabled(on)
                flags = re.pinok.media.EqualizerFeatureFlags.snapshot()
            }
        }
        item {
            ToggleRow(
                title = "Virtualizer",
                subtitle = "Пространственный эффект. Лучше работает в наушниках.",
                checked = flags.virtualizerEnabled,
            ) { on ->
                re.pinok.media.EqualizerFeatureFlags.setVirtualizerEnabled(on)
                flags = re.pinok.media.EqualizerFeatureFlags.snapshot()
            }
        }
        item {
            ToggleRow(
                title = "PresetReverb",
                subtitle = "Реверберация. ВЫКЛ по умолчанию — на некоторых " +
                    "устройствах (Xiaomi/Huawei custom ROM) искажает звук.",
                checked = flags.reverbEnabled,
            ) { on ->
                re.pinok.media.EqualizerFeatureFlags.setReverbEnabled(on)
                flags = re.pinok.media.EqualizerFeatureFlags.snapshot()
            }
        }
        item {
            ToggleRow(
                title = "LoudnessEnhancer",
                subtitle = "Нормализация громкости (Android 4.4+). " +
                    "Поднимает тихие участки трека.",
                checked = flags.loudnessEnabled,
            ) { on ->
                re.pinok.media.EqualizerFeatureFlags.setLoudnessEnabled(on)
                flags = re.pinok.media.EqualizerFeatureFlags.snapshot()
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Сеть
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun NetworkTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Безопасность соединения") }
        item { ToggleRow("SSL pinning (применяется после перезапуска)", s.netSslPinning) { scope.launch { app.prefs.setNetSslPinning(it) } } }
        item { ToggleRow("Обход away.php", s.netAwayBypass) { scope.launch { app.prefs.setNetAwayBypass(it) } } }

        item { SectionHeader("Фильтрация трафика") }
        item { ToggleRow("Блокировка рекламы (сеть)", s.netAdBlock) { scope.launch { app.prefs.setNetAdBlock(it) } } }
        // Task #Web-API: переключатель мобильного web-шлюза m.vk.ru (web.api.vk.ru).
        // По умолчанию выключен — используется стандартный api.vk.com (Android).
        // Включение направляет ВСЕ VK API-запросы на web.api.vk.ru. Полезно при
        // блокировках/throttling со стороны api.vk.com или для диагностики.
        item {
            ToggleRow(
                title = "Web API-шлюз (web.api.vk.ru)",
                subtitle = "Маршрутировать запросы через мобильный web-шлюз m.vk.ru вместо api.vk.com. Применяется сразу. Экспериментально.",
                checked = s.netUseWebApiGateway,
            ) { scope.launch { app.prefs.setNetUseWebApiGateway(it) } }
        }
        // #AUDIO-WRITE-ANDROID-GW (2026-10-27): Fenrir-подход — audio-WRITE
        // (сохранение плейлистов, добавление треков) через api.vk.ru вместо
        // web.api.vk.ru. Fenrir-for-VK использует этот путь без err=3.
        // Default OFF — текущее поведение (web-шлюз с err=3). Включи, если
        // не сохраняются плейлисты — должно помочь.
        item {
            ToggleRow(
                title = "audio-WRITE через api.vk.ru (Fenrir-режим)",
                subtitle = "Сохранение плейлистов/добавление треков через api.vk.ru вместо web.api.vk.ru. Применяется сразу. Исправляет err=3 «Unknown method».",
                checked = s.audioWriteUseAndroidGateway,
            ) { scope.launch { app.prefs.setAudioWriteUseAndroidGateway(it) } }
        }
        // P1.1c #URL-LOG (Вариант C): toggle для логирования URL каждого API-запроса.
        // Default OFF — 0 шума в обычном режиме. При включении логирует полный URL
        // (host + method) для каждого call() в D-level. Полезно для диагностики:
        //  - err=3 "Unknown method" — какой host вернул (api.vk.ru / api.vk.com / web.api.vk.ru)?
        //  - проверка forceWebGateway routing (некоторые методы форсируют api.vk.com)
        //  - подозрение на misconfigured apiHost в AuthDomainsConfig
        // ОЖИДАЕМЫЙ ШУМ: ~500 строк/час (180 вызовов/22мин × 60мин). Выключайте после диагностики.
        item {
            ToggleRow(
                title = "Логировать URL API-запросов",
                subtitle = "Для диагностики: пишет полный URL (host + method) каждого VK API-запроса. ~500 строк/час — выключайте после отладки.",
                checked = s.netLogApiUrls,
            ) { scope.launch { app.prefs.setNetLogApiUrls(it) } }
        }

        // #SETTINGS-FIX (P1-1, аудит настроек ❌1): секция «Прокси» теперь РЕАЛЬНО применяется —
        // SovaApp.onCreate читает netProxyEnabled/Host/Port и ставит builder.proxy(HTTP)
        // при построении OkHttpClient. Клиент immutable после build → переключение в runtime
        // невозможно без пересборки всего сетевого стека (LongPoll/Queuev4/auth используют
        // тот же клиент) — ЧЕСТНАЯ семантика «после перезапуска» (как у SSL pinning выше)
        // + тост при переключении. Тип — HTTP (Proxy.Type.HTTP); SOCKS-режима в VKA-контуре нет.
        item { SectionHeader("Прокси") }
        item {
            ToggleRow(
                title = "Прокси-сервер (применяется после перезапуска)",
                subtitle = "HTTP-прокси для всего трафика приложения (VK API, LongPoll, загрузки). " +
                    "Переключение вступает в силу при следующем запуске.",
                checked = s.netProxyEnabled,
            ) { enabled ->
                scope.launch { app.prefs.setNetProxyEnabled(enabled) }
                android.widget.Toast.makeText(
                    context,
                    if (enabled) "Прокси включён — применится после перезапуска приложения"
                    else "Прокси выключен — применится после перезапуска приложения",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        if (s.netProxyEnabled) {
            item {
                Text(
                    "Хост",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
            item {
                OutlinedTextField(
                    value = s.netProxyHost,
                    onValueChange = { scope.launch { app.prefs.setNetProxyHost(it) } },
                    singleLine = true,
                    placeholder = { Text("proxy.example.com") },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            item {
                Text(
                    "Порт",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp),
                )
            }
            item {
                OutlinedTextField(
                    value = s.netProxyPort.toString(),
                    onValueChange = { v ->
                        val p = v.toIntOrNull() ?: return@OutlinedTextField
                        scope.launch { app.prefs.setNetProxyPort(p.coerceIn(1, 65535)) }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Приватность
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun PrivacyTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    onOpenPrivacySettings: () -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Приватность") }
        // §PROFILE-P4 (этап П-4, инвентарь §4.1 п.10): серверная VK-приватность
        // на BFF settingsGeneral.get/setPrivacySettings — ПЕРЕД локальными
        // модами (маскировка/анти-телеметрия/last seen), как в ТЗ этапа.
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onOpenPrivacySettings() }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Настройки приватности VK",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Кто видит страницу, посты, фото; связь со мной",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // #38: toggle «Офлайн-режим» убран из настроек — теперь офлайн
        // включается автоматически после N сетевых неудач либо вручную
        // из drawer (кнопка «Офлайн» → OfflineManagerScreen).
        item { ToggleRow("Маскировка устройства", s.privacyDeviceMask) { scope.launch { app.prefs.setPrivacyDeviceMask(it) } } }
        item {
            ToggleRow(
                title = "Анти-телеметрия",
                subtitle = "Блокировать отправку событий о ваших действиях в VK (трекинг stats.track*). " +
                    "Не влияет на статистику сообщества (просмотры/охват) и на работу приложения.",
                checked = s.privacyAntiTelemetry,
            ) { scope.launch { app.prefs.setPrivacyAntiTelemetry(it) } }
        }
        item { ToggleRow("Скрывать «был в сети»", s.privacyHideLastSeen) { scope.launch { app.prefs.setPrivacyHideLastSeen(it) } } }

        // Fix #360 #PROFILE-SUGGEST-TOGGLE: включатель раздела «Возможно, вы
        // знакомы» в профиле (friends.getRecommendations, вкладка «Стена»).
        // Юзер: «включатель для отключения раздела (по умолчанию выкл)» —
        // default false (секция скрыта), включается здесь.
        item { SectionHeader("Профиль") }
        item {
            ToggleRow(
                title = "Блок «Возможно, вы знакомы» в профиле",
                subtitle = "Показывать на вкладке «Стена» вашего профиля рекомендации " +
                    "друзей (friends.getRecommendations). По умолчанию выключен.",
                checked = s.profileFriendSuggestions,
            ) { v -> scope.launch { app.prefs.setProfileFriendSuggestions(v) } }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Защита
// ══════════════════════════════════════════════════════════════════════

/**
 * #LOCKER-UX-2 (волна 36): какой пункт вкладки «Защита» запросил открытие
 * PinSetupDialog. Определяет, какой флаг включается после успешной установки
 * PIN: оба повода → lockerOnBackground=true (семантика Fix #380 сохранена:
 * PIN задаётся, чтобы приложение блокировалось).
 *
 * #LOCKER-UX-3: значение BIOMETRIC удалено вместе с тумблером «Биометрия
 * (требует PIN)» (запрос пользователя 2026-09-11).
 *
 * Причина существования: «Блокировка при возврате из фона» включалась и без
 * установленного PIN — pref писался, но resume-чек MainActivity требует
 * lockerPinHash.isNotBlank() → блокировка молча не срабатывала (жалоба
 * пользователя: «тумблер включён, PIN-пад при возврате из фона не
 * появляется»). #LOCKER-UX-3: выключение PIN теперь каскадом гасит
 * lockerOnBackground (и lockerBiometric), так что зависимый пункт без PIN —
 * состояние-transitional, существующее только до установки PIN.
 */
private enum class PinSetupReason { PIN_TOGGLE, BACKGROUND }

@Composable
private fun SecurityTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    onOpenDevices: () -> Unit = {},
) {
    val context = LocalContext.current
    // #SETTINGS-FIX: диалог задания PIN-кода. W31-b #PIN-ALWAYS-SETUP: открывается
    // ПРИ КАЖДОМ включении тумблера — даже когда PIN уже установлен (новый PIN
    // перезаписывает старый, overwrite-семантика; lockerEnabled=true выставляется
    // только после успешной установки, тумблер больше не включается «молча»).
    var showPinSetup by remember { mutableStateOf(false) }
    // #LOCKER-UX-2: контекст последнего открытия PinSetupDialog (какой пункт
    // запросил задание PIN) — читается в onPinSet ниже.
    var pinSetupReason by remember { mutableStateOf(PinSetupReason.PIN_TOGGLE) }
    // Fix #380 #LOCKER-MANAGE: диалог смены уже установленного PIN
    // (раньше смены/сброса PIN не существовало вовсе — единственным способом
    // был сброс данных приложения). W31-b #PIN-CHANGE-VERIFY: открывается
    // ТОЛЬКО после успешного ввода текущего PIN (PinVerifyDialog ниже).
    var showPinChange by remember { mutableStateOf(false) }
    // W31-b #PIN-CHANGE-VERIFY: ввод текущего PIN перед сменой.
    var showPinVerifyChange by remember { mutableStateOf(false) }
    // W31-b #PIN-DISABLE-VERIFY: ввод текущего PIN перед выключением блокировки
    // (раньше выключалось без всякой проверки — любой, взявший телефон,
    // мог снять защиту).
    var showPinVerifyDisable by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // §49.6 Sprint VK-ID-1.2: Управление сессиями/устройствами аккаунта.
        // Позволяет удалённо завершать сессии (через cua verification framework).
        item { SectionHeader("Аккаунт VK") }

        item { SectionHeader("Блокировка приложения") }
        // #SETTINGS-FIX: при включении lockerEnabled без PIN — показываем
        // диалог задания PIN. Без этого lockerEnabled=true, а lockerPinHash=""
        // → toggles бесполезны (MainActivity всегда скипает LockerActivity).
        // Fix #380 #LOCKER-UX: подпись честно описывает семантику. Сами
        // «пункты ниже не работали» из-за re-lock-цикла и boot-скипа —
        // починено в MainActivity (Fix #380 #LOCKER-RELOCK-LOOP /
        // #LOCKER-BOOT-SKIP).
        // Fix #381 #PIN-SUBTITLE-HONEST: при выключенном тумблере с
        // установленным PIN подпись прямо говорит, что PIN есть, но
        // блокировка выключена.
        // W31-b #PIN-SUBTITLE-HONEST: подписи обновлены под overwrite-семантику
        // включения — окно «Задайте PIN-код» теперь открывается ПРИ КАЖДОМ
        // включении (не только при первом), поэтому ни одна ветка не обещает
        // «тихое» включение.
        item {
            val pinSubtitle = when {
                s.lockerPinHash.isBlank() ->
                    "Блокировка при запуске приложения. При включении предложит задать PIN-код."
                s.lockerEnabled ->
                    "Блокировка при запуске приложения. PIN установлен. Повторное включение задаст PIN заново."
                else ->
                    "PIN установлен, но блокировка выключена. Включение попросит задать PIN-код."
            }
            ToggleRow("PIN-код", pinSubtitle, s.lockerEnabled) { enable ->
                if (enable) {
                    // W31-b #PIN-ALWAYS-SETUP: окно задания PIN открывается ВСЕГДА,
                    // даже если PIN уже существует — новый PIN перезаписывает
                    // старый. Раньше при существующем хэше тумблер молча
                    // включался (локер продолжал работать со СТАРЫМ PIN,
                    // возможно забытым).
                    showPinSetup = true
                    pinSetupReason = PinSetupReason.PIN_TOGGLE
                } else {
                    // W31-b #PIN-DISABLE-VERIFY: выключение — только после ввода
                    // верного текущего PIN. Без хэша (PIN ещё не задавался,
                    // защищать нечего) — прямое выключение.
                    val storedHash = s.lockerPinHash
                    if (storedHash.isBlank()) {
                        // #LOCKER-UX-3: каскад выключения — PIN гасит зависимые
                        // пункты («Блокировка при возврате из фона», биометрия):
                        // без PIN они мёртвые (resume-чек требует pinHash) либо
                        // недоступны (тумблер биометрии удалён из UI).
                        scope.launch {
                            app.prefs.setLockerEnabled(false)
                            app.prefs.setLockerOnBackground(false)
                            app.prefs.setLockerBiometric(false)
                        }
                    } else {
                        showPinVerifyDisable = true
                    }
                }
            }
        }
        // Fix #381 #PIN-DIALOG-OVERLAY: диалоги создания/смены PIN вынесены из
        // item{} LazyColumn на уровень вкладки (ниже, после LazyColumn).
        // Айтем LazyColumn, ушедший за viewport при скролле (например, юзер
        // открыл диалог и пролистал вниз к биометрии), ДИСПОУЗИТСЯ — диалог
        // молча закрывался посреди ввода, введённый PIN терялся.
        // Fix #380 #LOCKER-MANAGE: смена уже установленного PIN.
        // W31-b #PIN-CHANGE-VERIFY: теперь начинается с ввода текущего PIN.
        if (s.lockerPinHash.isNotBlank()) {
            item {
                Card(modifier = Modifier.fillMaxWidth().clickable { showPinVerifyChange = true }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Сменить PIN-код",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "Введите текущий PIN, затем задайте новый",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        // #LOCKER-UX-3 (волна 36): тумблер «Биометрия (требует PIN)» УДАЛЕН по
        // запросу пользователя (2026-09-11: «"Биометрия (требует PIN)" - удалить»).
        // Инфраструктура биометрии в LockerActivity сохранена (lockerBiometric +
        // EXTRA_BIOMETRIC + BiometricPrompt), но pref принудительно false
        // одноразовой миграцией migrateLockerDependentsOff (SovaPrefs) — кнопка
        // «Войти по отпечатку» на PIN-паде больше не появляется. Возвращение
        // тумблера = revert этого айтема + миграции.
        item {
            // #LOCKER-UX-2: жалоба пользователя «тумблер включён, PIN-пад при
            // возврате из фона не появляется» — ровно это состояние: тумблер
            // включён, PIN не задан. Подпись теперь объясняет, а включение
            // без PIN ведёт через задание PIN вместо тихой записи мёртвого
            // pref'а. #LOCKER-UX-3: при выключении PIN тумблер гасится
            // каскадом (обе ветки: прямая в PIN-тумблере выше и
            // #PIN-DISABLE-VERIFY-диалог ниже).
            val bgSubtitle = if (s.lockerOnBackground && s.lockerPinHash.isBlank()) {
                "Включено, но PIN-код не задан — блокировка не сработает. " +
                    "Выключите и снова включите тумблер, чтобы задать PIN-код."
            } else {
                "Запрашивать PIN при каждом возвращении в приложение из другого приложения. Требует установленный PIN."
            }
            ToggleRow(
                title = "Блокировка при возврате из фона",
                subtitle = bgSubtitle,
                checked = s.lockerOnBackground,
            ) { enable ->
                if (enable && s.lockerPinHash.isBlank()) {
                    // #LOCKER-UX-2: без PIN задание PIN обязательно — после
                    // установки onBackground=true (см. onPinSet ниже).
                    pinSetupReason = PinSetupReason.BACKGROUND
                    showPinSetup = true
                } else {
                    scope.launch { app.prefs.setLockerOnBackground(enable) }
                }
            }
        }
    }

    // Fix #381 #PIN-DIALOG-OVERLAY: диалоги живут на уровне SecurityTab (не в
    // LazyColumn-айтемах) — не диспоузятся при скролле списка.
    // W31-b: включение — PinSetupDialog с overwrite-семантикой (новый PIN
    // перезаписывает старый), выключение/смена — сперва PinVerifyDialog
    // с вводом ТЕКУЩЕГО PIN.
    if (showPinSetup) {
        PinSetupDialog(
            onDismiss = { showPinSetup = false },
            onPinSet = { hash ->
                showPinSetup = false
                scope.launch {
                    app.prefs.setLockerPinHash(hash)
                    // W31-b #PIN-ALWAYS-SETUP: тумблер включается ТОЛЬКО после
                    // успешной установки (overwrite-семантика включения).
                    app.prefs.setLockerEnabled(true)
                    // Fix #380 #LOCKER-UX: PIN задаётся, чтобы приложение
                    // блокировалось — сразу включаем «Блокировку при возврате
                    // из фона» (дефолт false после #DEFAULTS-OFF делал фичу
                    // «мёртвой» на глазах: включённый PIN ничего не делал при
                    // сворачивании, и юзер справедливо считал его нерабочим).
                    // Отключить можно отдельным тумблером ниже; выключение
                    // самого PIN гасит пункт каскадом (#LOCKER-UX-3).
                    // #LOCKER-UX-3: ветка BIOMETRIC удалена вместе с тумблером
                    // биометрии — оба оставшихся повода ведут к onBackground=true.
                    app.prefs.setLockerOnBackground(true)
                    // #PIN (волна 31-f): крошка включения блокировки —
                    // успешная установка (при overwrite старый хэш заменён).
                    AppLog.i("Settings", "#PIN enabled: hash set " +
                        "(overwrite=${s.lockerPinHash.isNotBlank()}), locker=true, " +
                        "request=$pinSetupReason")
                    // W31-b #PIN-TOASTS: честный фидбек включения. Текст
                    // «PIN-код включён» (а не «установлен»): операция включает
                    // блокировку, PIN при overwrite может быть и повторным.
                    Toast.makeText(context, "PIN-код включён", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    if (showPinChange) {
        PinSetupDialog(
            onDismiss = { showPinChange = false },
            onPinSet = { hash ->
                showPinChange = false
                scope.launch {
                    app.prefs.setLockerPinHash(hash)
                    // #PIN (волна 31-f): крошка смены — сюда попадаем ТОЛЬКО
                    // после верного текущего PIN (showPinVerifyChange →
                    // onVerified → showPinChange=true).
                    AppLog.i("Settings", "#PIN changed: current PIN verified, new hash set")
                    // Fix #381 #PIN-SAVE-FEEDBACK: явная обратная связь при смене.
                    Toast.makeText(context, "PIN-код изменён", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    // W31-b #PIN-DISABLE-VERIFY: выключение требует текущий PIN. Неверный —
    // inline-ошибка «Неверный PIN-код» + вибрация, диалог ОСТАЁТСЯ открытым,
    // lockerEnabled не меняется (локер продолжает работать).
    if (showPinVerifyDisable) {
        PinVerifyDialog(
            storedHash = s.lockerPinHash,
            title = "Выключить PIN-код",
            subtitle = "Введите текущий PIN-код, чтобы отключить блокировку",
            onDismiss = { showPinVerifyDisable = false },
            onVerified = {
                showPinVerifyDisable = false
                scope.launch {
                    app.prefs.setLockerEnabled(false)
                    // #LOCKER-UX-3: каскад выключения — PIN гасит зависимые
                    // пункты («Блокировка при возврате из фона», биометрия):
                    // без PIN они мёртвые (resume-чек требует pinHash) либо
                    // недоступны (тумблер биометрии удалён из UI).
                    app.prefs.setLockerOnBackground(false)
                    app.prefs.setLockerBiometric(false)
                    // #PIN (волна 31-f): крошка выключения — выполняется только
                    // после верного текущего PIN (PinVerifyDialog onVerified).
                    AppLog.i("Settings", "#PIN disabled: current PIN verified, " +
                        "locker=false, onBackground=false, biometric=false")
                    Toast.makeText(context, "PIN-код выключен", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    // W31-b #PIN-CHANGE-VERIFY: смена начинается с ввода текущего PIN;
    // верный → открывается PinSetupDialog для нового (ввод + подтверждение).
    if (showPinVerifyChange) {
        PinVerifyDialog(
            storedHash = s.lockerPinHash,
            title = "Сменить PIN-код",
            subtitle = "Введите текущий PIN-код, чтобы задать новый",
            onDismiss = { showPinVerifyChange = false },
            onVerified = {
                showPinVerifyChange = false
                showPinChange = true
            },
        )
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Логирование
//
//  #245: отдельная вкладка для отладочных настроек. Сейчас здесь только
//  toggle показа плавающего значка логов (DraggableLogFab) — кнопка
//  ВКЛ/ВЫКЛ, по запросу пользователя. При расширении системы логирования
//  (file logging, level filters, log rotation) сюда добавятся соотв.
//  настройки.
// ══════════════════════════════════════════════════════════════════════

// #LOG-SECTIONS (волна 31-f): секции логов для тумблеров LoggingTab
// («Паттерны диагностики»). Левый элемент — маркеры секции: гейт AppLog
// отключает запись, если маркер — префикс ТЕГА или СООБЩЕНИЯ. Крошки волны 31
// ставят маркер в начало сообщения ("#AUDIO-PAGING page: …"); для видео секция
// дополнительно покрывает ЦЕЛЫЕ ТЕГИ (крошки 31-c там уже есть, трогать их
// запрещено условием задачи — гейтится по тегу): VideoPlayerScreen +
// VideoPlatformRouter (плеер), VideoPlaybackService (фон). Маркеры пишутся
// в CSV-преф SovaPrefs.LOG_SECTIONS_OFF и применяются гейтом
// AppLog.setDisabledSections. Порядок = порядок отображения в UI.
// Дефолт: все включены (пустой CSV).
private val LOG_SECTION_TOGGLES: List<Pair<List<String>, String>> = listOf(
    listOf("#IM") to "Сообщения и каналы",
    listOf("#AUDIO") to "Аудио: пагинация и плеер",
    listOf("#VIDEO", "VideoPlayerScreen", "VideoPlatformRouter", "VideoPlaybackService")
        to "Видео: плеер и фон",
    listOf("#NOTIFY") to "Уведомления",
    listOf("#PIN") to "PIN и безопасность",
    listOf("API") to "Сеть и API",
    listOf("#C9") to "Админка: журнал действий",
    listOf("#CALLS") to "Звонки: диагностика",
    listOf("#MSG") to "Сообщения: архив и поиск",
    // #DEEP-LINK-DIAG (2026-10-10): диагностика клика по push-уведомлению
    // (MainActivity.onNewIntent/handleDeepLinkIntent, SovaNavHost DEEP_LINK_EFFECT).
    // Можно выключить — логи глубокой ссылки не пишутся (ERROR всё равно пишутся).
    listOf("#DEEP-LINK") to "Пуш-переходы: диагностика (deep-link)",
)

/**
 * #LOG-CONFIG-STORAGE (2026-10-01): форматирование байт в МБ с одним знаком
 * после запятой для инфо-строки секции «Хранение логов». 0 → «0».
 */
private fun mbFmt(bytes: Long): String {
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 10.0) mb.toInt().toString() else String.format(java.util.Locale.ROOT, "%.1f", mb)
}

@Composable
private fun LoggingTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // ─── #LOG-CONFIG-STORAGE (2026-10-01): «Хранение логов» — размер файла,
        // срок хранения (ротация по возрасту), размер in-memory буфера и ручная
        // очистка. Первая секция вкладки. Сеттеры persist через prefs (suspend →
        // scope.launch) и СРАЗУ применяются через AppLog.applyLogConfig — без
        // перезапуска приложения. Потребитель — AppLog (persistMaxBytes /
        // bufferCapacity / logRetentionDays / autoCleanEnabled).
        item { SectionHeader("Хранение логов") }
        item {
            ToggleRow(
                title = "Авто очистка логов",
                subtitle = "Удалять файлы логов старше срока хранения при каждом применении настроек " +
                    "(и при старте приложения). Работает только если задан срок хранения > 0 дней.",
                checked = s.logAutoClean,
            ) { v ->
                scope.launch {
                    app.prefs.setLogAutoClean(v)
                    AppLog.applyLogConfig(s.logMaxSizeBytes, s.logBufferCapacity, s.logRetentionDays, v)
                }
            }
        }

        // Максимальный размер persistent.log (ротация по размеру). Варианты в МБ:
        // 0.5 / 1 / 2 / 5 / 10. Активный подсвечивается по s.logMaxSizeBytes.
        item {
            val sizeMbOptions = listOf(
                0.5 to (512L * 1024L),
                1.0 to (1L * 1024L * 1024L),
                2.0 to (2L * 1024L * 1024L),
                5.0 to (5L * 1024L * 1024L),
                10.0 to (10L * 1024L * 1024L),
            )
            val current = s.logMaxSizeBytes
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Максимальный размер файла логов",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "После достижения предела активный файл ротируется в резервный (.old)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sizeMbOptions.forEach { (mb, bytes) ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        app.prefs.setLogMaxSizeBytes(bytes)
                                        AppLog.applyLogConfig(bytes, s.logBufferCapacity, s.logRetentionDays, s.logAutoClean)
                                    }
                                },
                            ) {
                                Text(
                                    if (mb == 0.5) "0.5 МБ" else "${mb.toInt()} МБ",
                                    color = if (current == bytes) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Срок хранения (ротация по возрасту): off / 1 / 3 / 7 / 14 / 30 дней.
        // 0 = off (не удалять по возрасту). applyLogConfig при retentionDays > 0
        // сам запускает cleanupByRetention — отдельный вызов не нужен.
        item {
            val retentionOptions = listOf(0 to "off", 1 to "1", 3 to "3", 7 to "7", 14 to "14", 30 to "30")
            val current = s.logRetentionDays
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Хранить логи не дольше",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "Файлы логов старше указанного срока удаляются. Off — не удалять по возрасту",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        retentionOptions.forEach { (days, label) ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        app.prefs.setLogRetentionDays(days)
                                        AppLog.applyLogConfig(s.logMaxSizeBytes, s.logBufferCapacity, days, s.logAutoClean)
                                    }
                                },
                            ) {
                                Text(
                                    when {
                                        days == 0 -> "Off"
                                        days == 1 -> "1 день"
                                        days in 2..4 -> "$days дня"
                                        else -> "$days дней"
                                    },
                                    color = if (current == days) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Размер in-memory буфера логов (записей). При уменьшении лишние
        // записи триммятся (applyLogConfig). Активный подсвечивается.
        item {
            val bufferOptions = listOf(1000, 4000, 10000)
            val current = s.logBufferCapacity
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Размер буфера логов",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "Сколько записей держать в памяти для встроенного просмотрщика",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        bufferOptions.forEach { cap ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        app.prefs.setLogBufferCapacity(cap)
                                        AppLog.applyLogConfig(s.logMaxSizeBytes, cap, s.logRetentionDays, s.logAutoClean)
                                    }
                                },
                            ) {
                                Text(
                                    when {
                                        cap >= 1000 && cap % 1000 == 0 -> "${cap / 1000}K"
                                        else -> cap.toString()
                                    },
                                    color = if (current == cap) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Инфо-строка о фактическом размере файлов + кнопка ручной очистки.
        item {
            var sizes by remember { mutableStateOf<Pair<Long, Long>?>(null) }
            LaunchedEffect(Unit) { sizes = AppLog.logFilesStatus() }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    val sz = sizes
                    Text(
                        if (sz == null) "Размер файла логов: …"
                        else "Размер файла логов: ${mbFmt(sz.first)} МБ / резервный: ${mbFmt(sz.second)} МБ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                AppLog.clear()
                                // Обновляем размер после очистки.
                                sizes = AppLog.logFilesStatus()
                                android.widget.Toast.makeText(context, "Логи очищены", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Очистить логи сейчас") }
                }
            }
        }

        item { SectionHeader("Плавающий значок логов") }
        // Fix #237: показ плавающего значка логирования (DraggableLogFab).
        // Default = BuildConfig.DEBUG (виден в debug-сборке, скрыт в release).
        // Пользователь может включить/выключить вручную в любой сборке —
        // это и есть та самая «кнопка ВК/ВЫКЛ» в настройках.
        item {
            ToggleRow(
                title = "Показывать значок логирования",
                subtitle = "Плавающая кнопка просмотра логов (BugReport). " +
                    "По умолчанию: только в debug-сборке.",
                checked = s.showLogFab,
            ) { scope.launch { app.prefs.setShowLogFab(it) } }
        }

        item { SectionHeader("Logcat (adb)") }
        // #LOGCAT-NOISE-FIX (2026-08-03): verbose logcat toggle.
        // В release-сборке DEBUG/VERBOSE логи НЕ пишутся в logcat по умолчанию
        // (только INFO/WARN/ERROR) — logcat чистый от «мусора» (per-segment
        // download progress, per-op URL unmask). Все логи по-прежнему в
        // in-app LogViewer (buffer) и persistent.log файле.
        // Пользователь может включить verbose для глубокой отладки через adb.
        item {
            val verboseDefault = BuildConfig.DEBUG
            ToggleRow(
                title = "Подробный лог в logcat",
                subtitle = "DEBUG/VERBOSE в adb logcat (сегменты загрузки, " +
                    "unmask URL, API-запросы). По умолчанию: ${if (verboseDefault) "вкл (debug)" else "выкл (release)"}. " +
                    "In-app просмотрщик логов содержит всё всегда.",
                checked = re.pinok.util.AppLog.verboseToLogcat,
                enabled = !s.logErrorsOnly,
            ) { enabled ->
                re.pinok.util.AppLog.setVerboseLogcatEnabled(enabled)
            }
        }

        // #LOG-ERRORS-ONLY (2026-09-30): quiet mode toggle - only ERROR is
        // recorded (logcat + buffer + persistent.log). Default = ON.
        item {
            ToggleRow(
                title = "Логировать только ошибки",
                subtitle = "Тихий режим: пишутся только ERROR в logcat, буфер и persistent.log. " +
                    "WARN/INFO/DEBUG/VERBOSE пропускаются. Отключите для полной диагностики.",
                checked = s.logErrorsOnly,
            ) { v ->
                scope.launch { app.prefs.setLogErrorsOnly(v) }
                re.pinok.util.AppLog.setErrorsOnly(v)
            }
        }

        // ─── #LOG-CATEGORIES (2026-08-04): per-category gating ──────────
        //
        // 11 тумблеров для выборочного логирования по разделам приложения.
        // Отключенная категория = логи этого раздела НЕ пишутся ВООБЩЕ
        // (buffer + file + logcat). WARN/ERROR всегда пишутся (критичные
        // события нельзя терять при диагностике).
        //
        // #LOG-CATEGORIES-DEFAULT-CRITICAL (2026-08-05): по умолчанию включены
        // только критичные (AUTH+SYSTEM+NETWORK, см. AppLog.CRITICAL_CATEGORIES).
        // Остальные 8 выключены. Кнопка «Только критичные» = вернуть к дефолту.
        //
        // Состояние:
        //  - В AppLog хранится @Volatile Set<LogCategory> enabledCategories.
        //  - В SovaPrefs.DataStore хранится Set<String> logCategoriesDisabled
        //    (имена отключенных категорий как enum.name).
        //  - UI: локальный mutableStateMapOf для реактивности. При тумблере:
        //    1) AppLog.setCategoryEnabled(cat, enabled) — мгновенно применяется.
        //    2) prefs.setLogCategoriesDisabled(newSet) — persist для следующего старта.
        item { SectionHeader("Разделы приложения (фильтрация логов)") }
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "По умолчанию включены только критичные разделы (Авторизация, " +
                        "Система, Сеть). Остальные можно включить вручную. " +
                        "Критичные события (WARN/ERROR) пишутся всегда.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                )
                val catStates = remember {
                    mutableStateMapOf<re.pinok.util.AppLog.LogCategory, Boolean>().apply {
                        re.pinok.util.AppLog.LogCategory.values().forEach { c ->
                            put(c, re.pinok.util.AppLog.isCategoryEnabled(c))
                        }
                    }
                }
                re.pinok.util.AppLog.LogCategory.values().forEach { cat ->
                    val checked = catStates[cat] ?: true
                    ToggleRow(
                        title = cat.title,
                        subtitle = cat.description,
                        checked = checked,
                        enabled = !s.logErrorsOnly,
                    ) { enabled ->
                        catStates[cat] = enabled
                        re.pinok.util.AppLog.setCategoryEnabled(cat, enabled)
                        // Persist полного множества отключенных категорий
                        // (замена, не merge). Для следующего старта приложения.
                        val disabled = catStates.entries
                            .filter { !it.value }
                            .map { it.key.name }
                            .toSet()
                        scope.launch { app.prefs.setLogCategoriesDisabled(disabled) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(enabled = !s.logErrorsOnly, onClick = {
                        re.pinok.util.AppLog.LogCategory.values().forEach { c ->
                            catStates[c] = true
                            re.pinok.util.AppLog.setCategoryEnabled(c, true)
                        }
                        scope.launch { app.prefs.setLogCategoriesDisabled(emptySet()) }
                    }) { Text("Включить все") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(enabled = !s.logErrorsOnly, onClick = {
                        // #LOG-CATEGORIES-DEFAULT-CRITICAL: тот же набор что и
                        // default в SovaPrefs/AppLog.CRITICAL_CATEGORIES —
                        // AUTH + SYSTEM + NETWORK. Кнопка возвращает к дефолту.
                        val keep = re.pinok.util.AppLog.CRITICAL_CATEGORIES
                        re.pinok.util.AppLog.LogCategory.values().forEach { c ->
                            val en = c in keep
                            catStates[c] = en
                            re.pinok.util.AppLog.setCategoryEnabled(c, en)
                        }
                        val disabled = re.pinok.util.AppLog.LogCategory.values()
                            .filter { it !in keep }
                            .map { it.name }
                            .toSet()
                        scope.launch { app.prefs.setLogCategoriesDisabled(disabled) }
                    }) { Text("Только критичные") }
                }
            }
        }

        item { SectionHeader("Паттерны диагностики (секции логов)") }
        // ─── #LOG-SECTIONS (волна 31-f): гейты секций по маркерам крошек ──
        //
        // В logcat по умолчанию транслируется ВСЁ (пустой CSV в префе = пустой
        // гейт в AppLog). Выключение тумблера прячет диагностический паттерн
        // целиком — по префиксу тега ИЛИ сообщения ("#AUDIO-PAGING page: …"
        // гейтится секцией "#AUDIO"), без правок сотен вызовов. Ошибки (ERROR)
        // пишутся всегда, даже в выключенной секции (аварийная диагностика).
        //
        // Отличие от блока «Разделы приложения» выше: там 11 широких категорий
        // по ТЕГАМ (LogCategory + categoryForTag, дефолт — только критичные),
        // здесь секции = маркеры крошек волны 31 (#IM/#AUDIO/#VIDEO/#NOTIFY/#PIN)
        // и путь VK API ("API"), дефолт — все включены.
        //
        // Состояние: DataStore CSV SovaPrefs.LOG_SECTIONS_OFF (source of truth
        // для старта процесса, читает SovaApp.onCreate) + локальный
        // mutableStateListOf для мгновенной реакции между рекомпозициями.
        // Каждый тумблер: 1) обновить UI-стейт, 2) prefs.setLogSectionsOff(csv),
        // 3) AppLog.setDisabledSections(...) — гейт применяется НЕМЕДЛЕННО.
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "В logcat по умолчанию транслируется всё. Выключите шумные секции. " +
                        "Ошибки (ERROR) пишутся всегда, независимо от тумблеров. " +
                        "Секции действуют ВМЕСТЕ с блоком «Разделы приложения» выше: " +
                        "запись проходит, если включены и раздел, и секция.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                )
                val disabledSections = remember {
                    mutableStateListOf<String>().apply {
                        addAll(SovaApp.parseLogSectionsOff(s.logSectionsOff))
                    }
                }
                LOG_SECTION_TOGGLES.forEach { (markers, title) ->
                    ToggleRow(
                        title = title,
                        subtitle = "Маркеры «${markers.joinToString(", ")}». " +
                            "Включённый тумблер = секция логируется.",
                        checked = markers.none { it in disabledSections },
                        enabled = !s.logErrorsOnly,
                    ) { enabled ->
                        if (enabled) {
                            disabledSections.removeAll(markers.toSet())
                        } else {
                            disabledSections.addAll(
                                markers.filter { !disabledSections.contains(it) }
                            )
                        }
                        val csv = disabledSections.joinToString(",")
                        scope.launch { app.prefs.setLogSectionsOff(csv) }
                        // Гейт применяется немедленно, без перезапуска приложения —
                        // сразу после записи префа (тот же набор маркеров).
                        AppLog.setDisabledSections(disabledSections.toSet())
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(enabled = !s.logErrorsOnly, onClick = {
                        disabledSections.clear()
                        scope.launch { app.prefs.setLogSectionsOff("") }
                        AppLog.setDisabledSections(emptySet())
                    }) { Text("Включить все") }
                }
            }
        }

        item { SectionHeader("Информация") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Логи приложения пишутся в Android Logcat " +
                            "(теги начинаются на «Sova», «Pinok», «VK»). " +
                            "Плавающий значок позволяет открыть окно просмотра " +
                            "логов прямо из любого экрана без подключения adb.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Версия: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        "Build type: ${BuildConfig.BUILD_TYPE}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                    )
                    if (BuildConfig.DEBUG) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "DEBUG-сборка: значок логов виден по умолчанию.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Video Quality Card — Fix #334: предпочтительное качество видео
// ══════════════════════════════════════════════════════════════════════

/**
 * Fix #334: карта вариантов качества. Порядок — от максимального к минимальному.
 * Значения сохраняются в SovaPrefs.videoPreferredQuality и читаются VideoPlayerScreen
 * при выборе начального качества для воспроизведения.
 *
 * Логика выбора в плеере: если preferred = "1080", плеер ищет доступное качество
 * ≤ 1080 (ближайшее снизу). Если все доступные выше 1080 — берётся минимальное из
 * них (лучше меньшее качество, чем совсем ничего). "auto" = всегда максимальное.
 */
private val VIDEO_QUALITY_OPTIONS = listOf(
    "auto" to "Авто (максимальное)",
    "2160" to "4K (2160p)",
    "1440" to "1440p",
    "1080" to "1080p",
    "720"  to "720p",
    "480"  to "480p",
    "360"  to "360p",
    "240"  to "240p",
    "144"  to "144p",
)

@Composable
private fun VideoQualityCard(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Предпочтительное качество",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Применяется к видео в плеере и клипам. Если выбранное недоступно — берётся ближайшее ниже.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            // Список вариантов как вертикальный radio-список.
            VIDEO_QUALITY_OPTIONS.forEach { (value, label) ->
                val selected = s.videoPreferredQuality == value
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { scope.launch { app.prefs.setVideoPreferredQuality(value) } }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { scope.launch { app.prefs.setVideoPreferredQuality(value) } },
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Mobile video quality limit card
// ══════════════════════════════════════════════════════════════════════

/**
 * Fix #387: предел качества видео на мобильной сети.
 *
 * При воспроизведении по мобильной сети (не Wi-Fi/Ethernet) плеер вместо
 * [SovaPrefs.Snapshot.videoPreferredQuality] берёт этот лимит — трафик и расход
 * батареи ниже. На Wi-Fi действует обычное «Предпочтительное качество».
 * "auto" = без ограничения на мобильной (вести себя как preferred).
 * Переиспользует VIDEO_QUALITY_OPTIONS (тот же список значений, что и
 * VideoQualityCard).
 */
@Composable
private fun MobileVideoQualityCard(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Качество на мобильной сети",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "Ограничение качества при воспроизведении по мобильной сети для экономии трафика. На Wi-Fi применяется обычное «Предпочтительное качество».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            VIDEO_QUALITY_OPTIONS.forEach { (value, label) ->
                val selected = s.mobileVideoQualityLimit == value
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { scope.launch { app.prefs.setMobileVideoQualityLimit(value) } }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { scope.launch { app.prefs.setMobileVideoQualityLimit(value) } },
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Video Downloads Card
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun VideoDownloadsCard(context: android.content.Context) {
    var totalBytes by remember { mutableLongStateOf(0L) }
    var fileCount by remember { mutableIntStateOf(0) }
    var dirPath by remember { mutableStateOf("") }
    // #DOCFILE-SD: отдельная статистика для SD-карты (когда активирована).
    var sdActive by remember { mutableStateOf(false) }
    var sdBytes by remember { mutableLongStateOf(0L) }
    var sdCount by remember { mutableIntStateOf(0) }

    // #VIDEO-PATH: читаем реальные данные из VideoDownloadManager (а не
    // захардкоженный filesDir/video_downloads). Путь меняется через
    // PathSettingRow выше — перечитываем при каждом входе во вкладку.
    LaunchedEffect(Unit) {
        try {
            val stats = re.pinok.media.VideoDownloadManager.getStorageStats()
            totalBytes = stats.first
            fileCount = stats.second
            dirPath = re.pinok.media.VideoDownloadManager.getDownloadDir().absolutePath
            // #DOCFILE-SD: SD-карта stats (если активирована).
            sdActive = re.pinok.media.VideoDownloadManager.isSdCardActive()
            if (sdActive) {
                val sdStats = re.pinok.media.VideoDownloadManager.getSdCardStats()
                sdBytes = sdStats.first
                sdCount = sdStats.second
            }
        } catch (e: IllegalStateException) {
            // VideoDownloadManager ещё не инициализирован — показываем internal fallback.
            val dir = java.io.File(context.filesDir, "video_downloads")
            dirPath = dir.absolutePath
            if (dir.exists()) {
                val files = dir.listFiles() ?: emptyArray()
                totalBytes = files.sumOf { it.length() }
                fileCount = files.size
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Использовано", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${fmtSize(totalBytes)} ($fileCount файлов)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                )
            }
            // #DOCFILE-SD: отдельная строка для SD-карты если активирована.
            if (sdActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("SD-карта", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${fmtSize(sdBytes)} ($sdCount файлов)",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                "Видео не кэшируются при просмотре — только сохраняются по запросу.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (totalBytes > 0 || sdBytes > 0) {
                    OutlinedButton(
                        onClick = {
                            // #DOCFILE-SD: используем clearAllDownloads() — чистит и
                            // internal, и SD-карту (DocumentFile tree). Раньше UI
                            // напрямую дёргал dir.listFiles() → SD-карта оставалась
                            // с «зомби»-файлами после «Удалить все».
                            try {
                                val deleted = re.pinok.media.VideoDownloadManager.clearAllDownloads()
                                totalBytes = 0L
                                fileCount = 0
                                sdBytes = 0L
                                sdCount = 0
                                re.pinok.util.AppLog.i("VideoDownloadsCard",
                                    "clearAllDownloads: $deleted files deleted (internal + SD)")
                            } catch (e: IllegalStateException) {
                                // fallback — internal dir (менеджер не инициализирован).
                                val dir = java.io.File(context.filesDir, "video_downloads")
                                val files = dir.listFiles()
                                if (files != null) {
                                    var deleted = 0
                                    for (f in files) { if (f.delete()) deleted++ }
                                    totalBytes = 0L
                                    fileCount = 0
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Удалить все") }
                }
            }
            // Путь сохранения видео — реальный из VideoDownloadManager.
            Text(
                "Папка сохранения",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                dirPath,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Shared UI Components
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
    )
}

/**
 * #CALLS-DNS-PIN (Task 26-2-b): проверка строкового IPv4 — ровно 4 октета,
 * только цифры, каждый 0..255, длина октета 1..3, ведущие нули запрещены
 * (java.net.InetAddress трактует «012» как восьмеричную запись — пин ушёл бы
 * на другой адрес, чем показал валидатор). Потребитель — секция
 * «DNS-пин звонков» в CallsTab. Дубликат file-level private isValidIpv4 из
 * SovaApp.kt (там он наружу не виден) — допустим по спецификации задачи.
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

// ВАЖНО: onToggle должен быть ПОСЛЕДНИМ параметром, чтобы работала
// trailing-lambda форма вызова: ToggleRow("x", bool) { ... }.
// Если enabled поставить последним, лямбда уйдёт в enabled (Boolean) и
// компилятор выдаст "No value passed for parameter 'onToggle'" +
// "Unresolved reference 'it'" (баг коммита a4d354d, фикс #TOGGLE-SIG).
@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
) {
    Card {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Switch(checked = checked, onCheckedChange = onToggle, enabled = enabled)
        }
    }
}

/**
 * #CALLS-PERM-REQUESTS (2026-10-15): кнопка-строка для запроса ОДНОГО разрешения.
 * Показывает название, статус (Выдано / Не выдано) и кнопку «Запросить».
 */
@Composable
private fun PermissionRequestButton(
    label: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (granted) "Выдано" else "Не выдано",
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        Button(onClick = onClick, enabled = !granted) {
            Text(if (granted) "Выдано" else "Запросить")
        }
    }
}

/**
 * Overload with subtitle — used for experimental toggles that need explanation.
 * Task #Web-API: web.api.vk.ru toggle uses this overload.
 * #MONET-HYBRID: добавлен enabled (onToggle остаётся последним для trailing-lambda).
 */
@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
) {
    Card {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onToggle, enabled = enabled)
        }
    }
}

/**
 * #FEED-CAROUSEL (19-A, волна 18-γ): строка-переключатель «Карусель фото в
 * ленте» (секция «Лента» вкладки «Интерфейс»).
 *
 * Чтение — через SovaPrefs data Flow (snapshot `s`, как у соседних строк).
 * Запись — ОПТИМИСТИЧНО: локальный override мгновенно отражает переключение,
 * затем suspend-запись в DataStore; при ошибке записи override сбрасывается
 * (UI откатывается к значению Snapshot) и показывается Toast с реальной
 * ошибкой (паттерн CallsUserSettingsCard.toggleUserSetting).
 */
@Composable
private fun FeedCarouselToggleRow(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    // null = показываем значение из Snapshot; non-null = optimistic-оверрайд.
    var optimistic by remember { mutableStateOf<Boolean?>(null) }
    // NULL-ЯВНО: захват delegated-переменной в локальный val для смарт-каста
    // (delegated-свойства не смарт-кастятся) + явная развязка вместо elvis.
    val optimisticValue: Boolean? = optimistic
    val checked: Boolean = if (optimisticValue == null) s.feedCarouselEnabled else optimisticValue

    Card {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    "Карусель фото в постах",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    "Лента, сообщества, профили и открытый пост: несколько " +
                        "фото листаются свайпом и стрелками со счётчиком. " +
                        "При выключении — прежний вид: 1-2 фото листаются, " +
                        "3+ показываются сеткой.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = { newValue ->
                    // Оптимистичное обновление UI до подтверждения записи.
                    optimistic = newValue
                    scope.launch {
                        try {
                            app.prefs.setFeedCarouselEnabled(newValue)
                            // Успех: убираем override — Snapshot Flow уже/скоро
                            // отдаст записанное значение.
                            optimistic = null
                        } catch (e: Exception) {
                            // Откат: override=null → снова значение из Snapshot.
                            optimistic = null
                            AppLog.e("SettingsScreen", "setFeedCarouselEnabled($newValue) failed", e)
                            android.widget.Toast.makeText(
                                context,
                                "Не удалось сохранить: ${e.message}",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun FontScaleRow(value: Int, onChange: (Int) -> Unit) {
    // Масштаб текста в процентах: 70% (мельче) .. 150% (крупнее).
    // Шаг 5% — достаточно мелкий для точной настройки, но не бесконечный.
    // Локальный state для мгновенного отклика слайдера; в prefs пишем onValueChangeFinished.
    var local by remember { mutableIntStateOf(value) }
    LaunchedEffect(value) { local = value }

    val clamped = local.coerceIn(FONT_SCALE_MIN, FONT_SCALE_MAX)
    val display = if (clamped == 100) "100% (системный)" else "$clamped%"

    Card {
        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Размер текста", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Масштаб интерфейса: $display",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = display,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = clamped.toFloat(),
                onValueChange = { local = it.roundToInt() },
                onValueChangeFinished = { onChange(local.coerceIn(FONT_SCALE_MIN, FONT_SCALE_MAX)) },
                valueRange = FONT_SCALE_MIN.toFloat()..FONT_SCALE_MAX.toFloat(),
                steps = ((FONT_SCALE_MAX - FONT_SCALE_MIN) / 5) - 1, // шаг 5%
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("A", style = MaterialTheme.typography.bodySmall, fontSize = 10.sp)
                Text("A", style = MaterialTheme.typography.bodySmall, fontSize = 18.sp)
            }
        }
    }
}

private const val FONT_SCALE_MIN = 70
private const val FONT_SCALE_MAX = 150

/**
 * Fix #UISCALE (2026-10-02): выбор масштаба ВСЕГО интерфейса (кнопки/панели/текст).
 * Дискретные варианты 75 / 85 / 100 / 115 / 130 %. Значение хранится как Float
 * (SovaPrefs.ui_scale), база по умолчанию 0.85 (−15%). Применяется глобально
 * ко всем sp-текстам (через LocalDensity.fontScale) и к dp-панелям/кнопкам
 * ключевых экранов (через LocalUiScale / UiScale.scaled()).
 */
@Composable
private fun UiScaleRow(value: Float, onChange: (Float) -> Unit) {
    val options = listOf(
        0.75f to "75%",
        0.85f to "85%",
        1.00f to "100%",
        1.15f to "115%",
        1.30f to "130%",
    )
    val selectedLabel = options.firstOrNull { it.first == value }?.second
        ?: "%.0f%%".format(value * 100f)

    Card {
        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Масштаб интерфейса", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Кнопки, панели и текст. База −15% (85%), растёт с настройкой.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            options.forEach { (factor, label) ->
                val selected = factor == value
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onChange(factor) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = { onChange(factor) })
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Fix #224: слайдер скорости анимаций интерфейса.
 * 0% — анимации выключены (мгновенные переходы через snap).
 * 100% — нормальная скорость. 50% — вдвое быстрее (длительность × 0.5).
 * Применяется к NavHost-переходам и swipe-reply spring в чатах.
 */
@Composable
private fun AnimSpeedRow(value: Int, onChange: (Int) -> Unit) {
    var local by remember { mutableIntStateOf(value) }
    LaunchedEffect(value) { local = value }

    val clamped = local.coerceIn(0, 100)
    val display = when (clamped) {
        0 -> "Выключены"
        100 -> "Норма"
        else -> "$clamped%"
    }
    val hint = when (clamped) {
        0 -> "мгновенные переходы, без анимации"
        100 -> "стандартные переходы между экранами"
        else -> "длительность ${clamped}% от нормы (≈ в ${(100.0 / clamped).formatScaleFactor()}× быстрее)"
    }

    Card {
        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Скорость анимации", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Переходы между экранами, swipe-ответ: $hint",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = display,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = clamped.toFloat(),
                onValueChange = { local = it.roundToInt() },
                onValueChangeFinished = { onChange(local.coerceIn(0, 100)) },
                valueRange = 0f..100f,
                steps = 9, // 11 значений: 0,10,20,…,100
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Выкл", style = MaterialTheme.typography.bodySmall)
                Text("Норма", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun Double.formatScaleFactor(): String = DecimalFormat("0.#").format(this)

/**
 * Fix #228: масштаб стикер-фото в чате (0..40%, шаг 1%).
 *
 * Стикеры, отправленные как картинка (messagesSendStickerAsImage), рендерятся
 * в исходном размере (Fix #227). Ползунок позволяет опционально увеличить их
 * размер — итоговый размер = naturalSize × (1 + scale/100).
 *
 * 0%  — исходный размер (по умолчанию).
 * 40% — +40% к оригиналу (максимум, ограничение пользователя).
 *
 * steps = 39 → 41 значение (0..40) с шагом 1.
 */
@Composable
private fun StickerPhotoScaleRow(value: Int, onChange: (Int) -> Unit) {
    var local by remember { mutableIntStateOf(value) }
    LaunchedEffect(value) { local = value }

    val clamped = local.coerceIn(0, 40)
    val display = when (clamped) {
        0 -> "Оригинал"
        else -> "+$clamped%"
    }
    val hint = when (clamped) {
        0 -> "исходный размер стикер-картинки"
        else -> "итоговый размер ${(100 + clamped)}% от оригинала"
    }

    Card {
        Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Размер стикер-картинок", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Стикеры как фото в чате: $hint",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = display,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Slider(
                value = clamped.toFloat(),
                onValueChange = { local = it.roundToInt() },
                onValueChangeFinished = { onChange(local.coerceIn(0, 40)) },
                valueRange = 0f..40f,
                steps = 39, // 41 значение: 0,1,2,…,40
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Оригинал", style = MaterialTheme.typography.bodySmall)
                Text("+40%", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AccentPicker(selectedIndex: Int, onPick: (Int) -> Unit) {
    val safeIndex = selectedIndex.coerceIn(0, SovaColors.accents.lastIndex)
    val accent = SovaColors.accents[safeIndex]
    val name = SovaColors.accentNames.getOrElse(safeIndex) { "—" }

    Card {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Акцентный цвет", style = MaterialTheme.typography.bodyLarge)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        "${safeIndex + 1} / ${SovaColors.accents.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Slider(
                value = safeIndex.toFloat(),
                onValueChange = { v ->
                    val idx = v.roundToInt().coerceIn(0, SovaColors.accents.lastIndex)
                    if (idx != safeIndex) onPick(idx)
                },
                valueRange = 0f..SovaColors.accents.lastIndex.toFloat(),
                steps = SovaColors.accents.size - 2,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Fix #391 #IN-APP-UPDATER (волна 29-i): вкладка «Обновления».
//  Проверка version.json из git-репозитория (raw.githubusercontent), список
//  версий со статусами (Установлена / Доступно обновление / Предыдущая версия),
//  скачивание APK с прогрессом, установка через системный установщик, откат
//  на предыдущие версии (с честным предупреждением про удаление данных),
//  ручное скачивание в браузере.
//  Волна 43 (docs/UPDATER-PLAN.md, волна A): авто-проверка при первом входе
//  во вкладку за сессию (M2 — юзер сам пришёл, намерение очевидно), опциональная
//  проверка при запуске (M3 — тумблер, default ВЫКЛ), смена источника манифеста
//  (#UPDATER-SOURCE), «Пропустить эту версию». Ручная кнопка остаётся always-on.
// ══════════════════════════════════════════════════════════════════════

@Composable
private fun UpdateTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    // Синглтон-менеджер: HorizontalPager утилизирует дальние страницы —
    // локальный remember-стейт умер бы при свайпе вкладок, состояние
    // проверки/загрузки обязано жить дольше композиции.
    val updater = remember { UpdaterManager.ensureInit(context.applicationContext) }
    val state by updater.state.collectAsState()
    val manifest by updater.manifest.collectAsState()
    // Откат требует подтверждения: Android не ставит более старую версию поверх
    // новой без удаления приложения — предупреждаем честно (AlertDialog ниже).
    var pendingRollback by remember { mutableStateOf<UpdateInfo?>(null) }

    // Волна 43 #UPDATER-AUTOCHECK (M2): первое открытие вкладки за сессию —
    // тихая авто-проверка (внутри: раз за процесс + гейт «< 15 мин назад» +
    // ETag-условный GET). Ручная кнопка ниже остаётся всегда доступной.
    LaunchedEffect(Unit) { updater.maybeCheckOnTabOpen() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Текущая версия") }
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "PinoK " + BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "versionCode: " + BuildConfig.VERSION_CODE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        "Штамп сборки: " + BuildStamp.STAMP,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Пакет: " + BuildConfig.APPLICATION_ID,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { SectionHeader("Проверка обновлений") }
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    when (val st = state) {
                        is UpdaterUiState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Запрашиваю манифест версий…",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        is UpdaterUiState.UpToDate -> Column {
                            Text(
                                "Установлена последняя версия (" + st.currentName + ")",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            // Волна 43: честная пометка (штамп манифеста отличается /
                            // источник старее установленной сборки — кастомный URL отстаёт).
                            val note = st.note
                            if (note != null) {
                                Text(
                                    note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        is UpdaterUiState.Available -> Column {
                            Text(
                                "Доступно обновление: " + st.latest.versionName.orEmpty() +
                                    " (versionCode " + st.latest.versionCode + ")",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            // «Скачать APK» прямо в карточке статуса — раньше кнопка была
                            // только в списке «Версии из манифеста» ниже; юзер, не доскролливший
                            // до списка, не понимал, как начать загрузку.
                            Button(
                                onClick = { updater.downloadApk(st.latest) },
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text("Скачать APK")
                            }
                            // Волна 43: «Пропустить эту версию» — баннер перестанет
                            // показывать этот релиз (до выхода следующего).
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        updater.skipVersion(st.latest.versionCode)
                                        Toast.makeText(
                                            context,
                                            "Версия " + st.latest.versionName.orEmpty() + " скрыта из баннера — вернуть можно здесь же",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Text("Пропустить эту версию")
                            }
                        }
                        is UpdaterUiState.Downloading -> Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (st.progress > 0) "Скачиваю APK… " + st.progress + "%" else "Скачиваю APK…",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { st.progress / 100f },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            )
                        }
                        is UpdaterUiState.Downloaded -> Column {
                            Text(
                                "Обновление скачано: " + st.info.versionName.orEmpty() +
                                    " (versionCode " + st.info.versionCode + ")",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val dlFile = st.file
                            Text(
                                "Файл: " + dlFile.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { updater.installApk(dlFile) },
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Text("Установить APK")
                            }
                        }
                        is UpdaterUiState.Error -> Text(
                            st.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        else -> Text(
                            "Манифест ещё не запрашивался — нажмите «Проверить обновления».",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Busy-гвард: Checking/Downloading блокируют кнопку — состояния
                    // не перемешиваются (см. guard в UpdaterManager.checkForUpdate).
                    val busy = (state is UpdaterUiState.Checking) || (state is UpdaterUiState.Downloading)
                    Button(
                        onClick = { updater.checkForUpdate() },
                        enabled = !busy,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text("Проверить обновления")
                    }
                    // «Повторить» = та же кнопка: при Error она снова активна.
                    // Волна 43: время последней проверки — юзер видит, когда манифест
                    // дёргали в последний раз (троттлинг автопроверок от него считает).
                    if (s.updateLastCheckMs > 0L) {
                        Text(
                            "Последняя проверка: " + android.text.format.DateUtils
                                .getRelativeTimeSpanString(s.updateLastCheckMs).toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    // Волна 43: «пропущенная» версия — вернуть в баннер.
                    val skippedCodeNow = s.updateSkippedCode
                    if (skippedCodeNow > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Версия versionCode " + skippedCodeNow + " скрыта из баннера.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { scope.launch { updater.clearSkippedVersion() } }) {
                                Text("Вернуть в баннер")
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader("Источник обновлений") }
        item {
            // Волна 43 #UPDATER-SOURCE: сменный URL манифеста + токен приватного
            // репозитория + тумблер «Проверять при запуске» (docs/UPDATER-PLAN.md §4).
            UpdateSourceCard(s = s, app = app, scope = scope)
        }

        item { SectionHeader("Версии из манифеста") }
        item {
            // Волна 45 #UPDATER-ROLLBACK: список теперь переживает перезапуск
            // (кэш манифеста в prefs), а «Откатиться» качает в публичные Загрузки.
            Text(
                "Список восстанавливается после перезапуска приложения из кэша последней проверки. " +
                    "«Откатиться» скачивает APK в «Загрузки» — файл переживёт удаление приложения.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        val m = manifest
        val versions: List<UpdateInfo> = if (m == null) emptyList() else m.versions
        if (versions.isEmpty()) {
            item {
                Text(
                    "Манифест ещё не загружен или пуст. Нажмите «Проверить обновления» — приложение прочитает version.json " +
                        "из источника и проверит его ed25519-подпись (волна 46: неподписанный/поддельный манифест отклоняется).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        } else {
            items(versions, key = { it.versionCode }) { info ->
                val currentCode: Long = BuildConfig.VERSION_CODE.toLong()
                // Состояние загрузки конкретно этой версии (глобальный стейт —
                // одна активная загрузка, UI подсвечивает только её строку).
                val isDownloadingThis = when (val st = state) {
                    is UpdaterUiState.Downloading -> st.info == info
                    else -> false
                }
                val downloadProgress = when (val st = state) {
                    is UpdaterUiState.Downloading -> st.progress
                    else -> 0
                }
                val downloadedFile = when (val st = state) {
                    is UpdaterUiState.Downloaded -> if (st.info == info) st.file else null
                    else -> null
                }
                UpdateVersionRow(
                    info = info,
                    currentCode = currentCode,
                    isDownloading = isDownloadingThis,
                    downloadProgress = downloadProgress,
                    downloadedFile = downloadedFile,
                    onDownload = { updater.downloadApk(info) },
                    onInstall = {
                        val file = downloadedFile
                        if (file != null) updater.installApk(file)
                    },
                    onRollback = { pendingRollback = info },
                    onBrowserDownload = {
                        val url = info.apkUrl.orEmpty()
                        if (url.isEmpty()) {
                            Toast.makeText(
                                context,
                                "APK для этой версии ещё не опубликован",
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                                )
                            } catch (t: Throwable) {
                                Toast.makeText(
                                    context,
                                    "Нет приложения для открытия ссылки",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    },
                )
            }
        }
    }

    // AlertDialog отката — вынесен ИЗ item{} LazyColumn (урок #PIN-DIALOG-OVERLAY:
    // dispose по viewport молча закрывал диалоги, живущие внутри списка).
    // Волна 45 #UPDATER-ROLLBACK: прежний флоу («Продолжить» → downloadApk()) был
    // сломан по сути: файл уходил в app-specific updates/, который Android
    // стирает при удалении приложения — а откат НАЧИНАЕТСЯ с удаления. Новый
    // флоу качает в публичные Загрузки через DownloadManager и честно
    // расписывает порядок действий (экспорт → скачивание → удаление → установка).
    val rollbackInfo = pendingRollback
    if (rollbackInfo != null) {
        // Волна 46 #UPDATER-ROLLBACK-SHA: честная строка о пост-проверке SHA-256
        // (и о том, что для версии без хэша проверять нечем — до скачивания).
        val rollbackShaKnown = rollbackInfo.sha256.orEmpty().trim().isNotEmpty()
        AlertDialog(
            onDismissRequest = { pendingRollback = null },
            title = { Text("Откатиться на " + rollbackInfo.versionName.orEmpty() + "?") },
            text = {
                Text(
                    "Android не устанавливает более старую версию поверх новой, поэтому порядок такой:\n" +
                        "1. Экспортируйте настройки (вкладка «Данные») — после удаления приложения они пропадут вместе с ним.\n" +
                        "2. Скачайте APK в «Загрузки» — файл переживёт удаление. После скачивания приложение сверит " +
                        "SHA-256 файла с манифестом; при несовпадении файл будет удалён.\n" +
                        "3. Удалите приложение и откройте скачанный APK из Загрузок.\n\n" +
                        (if (!rollbackShaKnown) {
                            "Внимание: для этой версии в манифесте не задан SHA-256 — автоматически проверить " +
                                "целостность файла нечем; проверяйте источник вручную.\n\n"
                        } else "") +
                        "Данные входа, настройки и локальные закладки сотрутся — восстановите их из экспорта после установки.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRollback = null
                    // rollbackInfo — локальный val (smart-cast на non-null внутри if выше).
                    val queued = updater.downloadApkToPublicDownloads(rollbackInfo)
                    Toast.makeText(
                        context,
                        if (queued) {
                            "Загрузка началась — файл появится в «Загрузки/PinoK/»"
                        } else {
                            "Не удалось начать загрузку — проверьте сеть или ссылку на APK"
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                }) { Text("Скачать в Загрузки") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRollback = null }) { Text("Отмена") }
            },
        )
    }
}

/**
 * Волна 45 #SETTINGS-EXPORT (волна 45-б: покрытие всего «контейнерного»
 * хранилища; механизм восстановления перепроверен в волне 45-в #RESTORE-SAFETY
 * по запросу «не хочу ничего терять»): вкладка «Данные» — перенос настроек
 * между установками/устройствами. Экспортируется НЕ только DataStore SovaPrefs,
 * а ВСЯ карта хранилищ контейнера (см. SovaPrefsBackup): DataStore (интерфейс,
 * музыка, звонки, уведомления, updater, локальные закладки треков/папок) +
 * legacy SharedPreferences «equalizer» (медиа-контейнер) + сессия входа из
 * EncryptedSharedPreferences (через ExchangeTokenStorage — прецедент
 * account.json). Сценарий-спутник отката версии (#UPDATER-ROLLBACK):
 * Android стирает ВСЁ хранилище контейнера при удалении пакета, SAF-экспорт
 * в пользовательскую папку — единственный выживающий носитель.
 *
 * Волна 45-в #RESTORE-SAFETY — что изменилось в восстановлении:
 *  - ПЕРЕД любым импортом автоматически создаётся страховочная копия текущего
 *    состояния (filesDir/sova_prefs_safety.json); неудача копии = импорт
 *    отменяется ДО единой записи. Копия видна отдельной карточкой и
 *    восстанавливается одной кнопкой (SAF не нужен); восстановление ИЗ копии
 *    не перезаписывает её саму (иначе хороший снимок затирается испорченным
 *    текущим состоянием).
 *  - Весь IO (экспорт/чтение/применение) — на Dispatchers.IO; ошибки ловятся
 *    (try/catch/finally): busy больше не залипает, процесс не роняется.
 *  - Результат применения честный по секциям (AppliedResult): конфликты
 *    типов ключей, отказавшие SP-файлы и несостоявшаяся сессия видны в тосте.
 *  - После импорта UI рекомендует перезапуск: часть кода держит значения в памяти.
 *
 * Волна 45-д #SETTINGS-CRYPTO: экспорт может шифроваться кодом (тумблер
 * «Шифровать файл настроек»; AES-256-GCM + PBKDF2, SovaPrefsCrypto). Код
 * нигде не хранится: диалог при каждом экспорте, повторный ввод при импорте
 * зашифрованного файла (окно открывается НЕЗАВИСИМО от тумблера — по
 * заголовку конверта format = 2). Неверный код = честная ошибка в диалоге.
 *
 * Волна 50 #SESSION-PASSWORD-MATRIX → #SESSION-WEB-MECHANISM (2026-09-24):
 * пароль аккаунта больше НЕ хранится на устройстве (Path 2.5 удалён), поэтому
 * штамп sessionPasswordIncluded теперь означает «plaintext без шифроконверта».
 * #SESSION-WEB-EXPORT: вместе с сессией переносится cookie jar (CookieManager)
 * — без него восстановленный токен умирает при первом refresh. Чекбокс
 * «Экспортировать без сессии» убирает и секцию session, и cookies.
 *
 * Честные границы (написаны в UI): медиа-кэш и офлайн-загрузки НЕ переносятся
 * (отдельные файлы); служебные кэши (security_alerts_cache, app_meta) не
 * экспортируются — пересоздаются сами; в файле лежат куки/токены сессии —
 * предупреждаем ДО экспорта. Импорт: DataStore — атомарно (одна транзакция
 * restoreRaw), equalizer/сессия — пакетно по файлам; перед применением —
 * AlertDialog с числом перезаписываемых записей (диалог вне LazyColumn —
 * урок #PIN-DIALOG-OVERLAY).
 *
 * SAF-контракты CreateDocument/OpenDocument — первое применение в проекте
 * (ланчеры живут в композиции; тяжёлая работа — в withContext(Dispatchers.IO),
 * тосты — на Main); имя экспорт-файла с датой — паттерн LogScreen.
 */

/** Волна 45-в #RESTORE-SAFETY: план на подтверждении + признак «источник — страховочная копия». */
private data class PendingImportUi(val plan: SovaPrefsBackup.ImportPlan, val fromSafety: Boolean)

@Composable
private fun DataTab(app: SovaApp, scope: CoroutineScope) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<PendingImportUi?>(null) }
    // Страховочная копия (план состояния «до последнего импорта») — читается
    // один раз при входе во вкладку и обновляется после каждого применения.
    var safety by remember { mutableStateOf<SovaPrefsBackup.ImportPlan?>(null) }
    LaunchedEffect(Unit) {
        safety = withContext(Dispatchers.IO) { SovaPrefsBackup.readSafetyCopy(context) }
    }

    // Волна 45-д #SETTINGS-CRYPTO: состояние шифрования экспорта + диалоги кода.
    // Код шифрования НИГДЕ не хранится (ни в контейнере, ни в файле настроек):
    // вводится в диалоге при каждом экспорте (тумблер включён) и заново при
    // импорте зашифрованного файла на любой установке.
    val snap by app.prefs.data.collectAsState(initial = null)
    val exportEncrypt = snap?.settingsExportEncrypt ?: false
    // Волна 50 #SESSION-PASSWORD-MATRIX: «Экспортировать без сессии» —
    // локальное намерение на этот экспорт (НЕ настройка): безопасный дефолт —
    // сессия включена, сброс при повторном входе во вкладку.
    var exportNoSession by remember { mutableStateOf(false) }
    var showExportCodeDialog by remember { mutableStateOf(false) }
    var exportCode by remember { mutableStateOf("") }
    var exportCode2 by remember { mutableStateOf("") }
    var exportCodeVisible by remember { mutableStateOf(false) }
    var exportCodeError by remember { mutableStateOf<String?>(null) }
    // Код, подтверждённый в диалоге и ожидающий результата SAF-ланчера
    // (null = обычный plaintext-экспорт). Считывается и обнуляется немедленно
    // в onResult — отложенный код не «протекает» в следующий экспорт.
    var exportCodePending by remember { mutableStateOf<String?>(null) }
    // Текст зашифрованного файла, ждущий ввода кода расшифровки (импорт).
    var pendingEncryptedText by remember { mutableStateOf<String?>(null) }
    var decryptCode by remember { mutableStateOf("") }
    var decryptVisible by remember { mutableStateOf(false) }
    var decryptError by remember { mutableStateOf<String?>(null) }

    // SAF CreateDocument: место выбирает юзер (обычно «Загрузки»); MIME json.
    // Волна 45-в: сборка дампа и запись — на IO; ошибки ловятся целиком
    // (busy в finally — кнопки не залипают, процесс не роняется).
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(SovaPrefsBackup.MIME_JSON),
    ) { uri ->
        // Волна 45-д #SETTINGS-CRYPTO: код берётся из состояния диалога
        // (null = тумблер выключен, обычный plaintext-экспорт). Немедленное
        // обнуление после чтения — код живёт в состоянии минимальное время.
        val encryptCode = exportCodePending
        exportCodePending = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val message: String = try {
                val exported = withContext(Dispatchers.IO) {
                    // Волна 50 #SESSION-PASSWORD-MATRIX: includeSessionPassword
                    // = encryptCode != null — last_password живёт только внутри
                    // шифроконверта; plaintext-экспорт получает файл без пароля
                    // (токены остаются — они отзываемые).
                    SovaPrefsBackup.export(
                        context,
                        app.prefs,
                        app.exchangeStorage,
                        BuildConfig.VERSION_NAME + " (versionCode " + BuildConfig.VERSION_CODE + ")",
                        includeSession = !exportNoSession,
                        includeSessionPassword = encryptCode != null,
                    )
                }
                val written = withContext(Dispatchers.IO) {
                    try {
                        // Шифрование на IO: PBKDF2 (до 200k итераций) ≈ 1 сек.
                        val payload = if (encryptCode != null) {
                            SovaPrefsCrypto.encrypt(exported.json, encryptCode.toCharArray())
                        } else {
                            exported.json
                        }
                        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                            out.flush()
                            true
                        } ?: false
                    } catch (t: Throwable) {
                        false
                    }
                }
                if (written) {
                    // Честный тост: зашифрован / без сессии / plaintext без пароля.
                    val note = when {
                        encryptCode != null -> " (файл зашифрован кодом)"
                        exportNoSession -> " (без сессии)"
                        else -> " (сессия: токены + cookie jar)"
                    }
                    "Экспортировано записей: " + exported.totalCount + note
                } else {
                    "Не удалось записать файл"
                }
            } catch (t: Throwable) {
                "Экспорт не удался: " + t.javaClass.simpleName
            } finally {
                busy = false
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // SAF OpenDocument: читаем текст → parse → диалог подтверждения (внизу).
    // Волна 45-в: чтение+разбор — на IO.
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            // Волна 45-д #SETTINGS-CRYPTO: зашифрованный конверт (format = 2)
            // НЕ парсится здесь — открывается окно ввода кода расшифровки,
            // НЕЗАВИСИМО от тумблера (файл мог прийти с другой установки).
            var encryptedText: String? = null
            val plan: SovaPrefsBackup.ImportPlan? = try {
                withContext(Dispatchers.IO) {
                    val read: String? = try {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    } catch (t: Throwable) {
                        null
                    }
                    when {
                        read == null -> null
                        SovaPrefsCrypto.isEncrypted(read) -> {
                            encryptedText = read
                            null
                        }
                        else -> SovaPrefsBackup.parse(read)
                    }
                }
            } catch (t: Throwable) {
                null
            } finally {
                busy = false
            }
            when {
                encryptedText != null -> pendingEncryptedText = encryptedText
                plan == null ->
                    Toast.makeText(context, "Не удалось прочитать файл", Toast.LENGTH_SHORT).show()
                !plan.ok ->
                    Toast.makeText(context, plan.error, Toast.LENGTH_LONG).show()
                else ->
                    pendingImport = PendingImportUi(plan, fromSafety = false)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Экспорт настроек") }
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Сохранить все настройки в файл",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "В файл попадает всё хранилище настроек: DataStore (интерфейс, музыка, " +
                            "звонки, уведомления, логирование, обновления, локальные закладки " +
                            "треков и папок), настройки эквалайзера и данные входа — токены/куки " +
                            "сессии. НЕ переносятся: медиа-кэш, офлайн-загрузки (отдельные файлы) " +
                            "и служебные кэши (пересоздаются сами).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    // Волна 50 #SESSION-PASSWORD-MATRIX: предупреждение честно
                    // исчезает, когда сессии в файле не будет (чекбокс «без сессии»).
                    if (!exportNoSession) {
                        Text(
                            "Файл содержит данные входа в аккаунт — храните его только у себя " +
                                "и не передавайте никому.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    // Волна 45-д #SETTINGS-CRYPTO: тумблер шифрования экспорта.
                    // Влияет ТОЛЬКО на экспорт: импорт всегда умеет оба формата —
                    // зашифрованный файл сам открывает окно ввода кода.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Шифровать файл настроек",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "Файл шифруется кодом (AES-256-GCM): без кода содержимое " +
                                    "не прочитать. Код нигде не хранится — вводится при каждом " +
                                    "экспорте; потеря кода = потеря файла. Без шифрования пароль " +
                                    "аккаунта в файл не включается (токены включаются).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = exportEncrypt,
                            onCheckedChange = { v -> scope.launch { app.prefs.setSettingsExportEncrypt(v) } },
                        )
                    }
                    // Волна 50 #SESSION-PASSWORD-MATRIX: полный отказ от секретов
                    // в файле — чекбокс «без сессии» (токены + пароль не едут).
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                "Экспортировать без сессии",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "Токены и пароль не попадут в файл: настройки, эквалайзер и " +
                                    "закладки перенесутся, но вход в аккаунт после восстановления " +
                                    "придётся выполнить заново.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = exportNoSession,
                            onCheckedChange = { exportNoSession = it },
                        )
                    }
                    Button(
                        onClick = {
                            if (exportEncrypt) {
                                // Шифрование включено: сначала код (диалог), потом SAF.
                                exportCode = ""
                                exportCode2 = ""
                                exportCodeError = null
                                showExportCodeDialog = true
                            } else {
                                // Прямой экспорт: гасим остаточный код от прошлых диалогов.
                                exportCodePending = null
                                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                                    .format(java.util.Date())
                                exportLauncher.launch("pinok_settings_" + stamp + ".json")
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text("Экспортировать в файл")
                    }
                }
            }
        }
        item { SectionHeader("Импорт настроек") }
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Восстановить из файла",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Значения из файла ПЕРЕЗАПИШУТ текущие настройки одним пакетом " +
                            "(DataStore — атомарно: либо всё, либо ничего; эквалайзер и сессия — " +
                            "пакетно по файлам). Полезно после переустановки приложения " +
                            "или при переносе на новое устройство.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/json", "text/plain", "application/octet-stream"),
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text("Выбрать файл экспорта")
                    }
                }
            }
        }
        item {
            // Волна 45-в #RESTORE-SAFETY: карточка страховочной копии. Копии нет
            // (импортов ещё не было или файл битый) — карточка не показывается.
            safety?.let { copyPlan ->
                Card {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Страховочная копия перед импортом",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Состояние на " + java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US)
                                .format(java.util.Date(copyPlan.exportedAt)) +
                                ", записей: " + copyPlan.total +
                                (if (copyPlan.appVersion.isNotEmpty()) ", версия: " + copyPlan.appVersion else "") +
                                ". Если результат последнего импорта не устроил — верните это состояние одной кнопкой.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        OutlinedButton(
                            onClick = { pendingImport = PendingImportUi(copyPlan, fromSafety = true) },
                            enabled = !busy,
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Text("Восстановить из копии")
                        }
                    }
                }
            }
        }
        item {
            // Связка с откатом (#UPDATER-ROLLBACK): порядок действий подсказкой.
            Text(
                "Совет: перед откатом версии или переустановкой приложения сначала " +
                    "экспортируйте настройки здесь, а после установки восстановите их.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    // AlertDialog подтверждения импорта — вне LazyColumn (#PIN-DIALOG-OVERLAY):
    // dispose по viewport молча закрывал диалоги, живущие внутри списка.
    val pending = pendingImport
    if (pending != null) {
        val plan = pending.plan
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(if (pending.fromSafety) "Восстановить страховочную копию?" else "Применить экспорт?") },
            text = {
                Text(
                    if (pending.fromSafety) {
                        "Возврат к состоянию на " +
                            java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.US)
                                .format(java.util.Date(plan.exportedAt)) +
                            " (" + plan.total + " записей). Текущие настройки будут перезаписаны " +
                            "значениями из копии; сама копия сохранится. Продолжить?"
                    } else {
                        "Будет перезаписано записей: " + plan.total +
                            " (настроек: " + plan.entries.size + ", эквалайзер: " + plan.sp.size +
                            ", сессия: " + plan.session.size +
                            (if (plan.cookies.isNotEmpty()) ", cookies: " + plan.cookies.size else "") +
                            "). " +
                            "ПЕРЕД применением текущее состояние будет автоматически сохранено " +
                            "в страховочную копию — её можно будет восстановить на этой вкладке." +
                            (if (plan.skipped > 0) {
                                " Некорректных или дублирующихся записей в файле: " + plan.skipped +
                                    " — будут пропущены."
                            } else "") +
                            // Волна 50 #SESSION-PASSWORD-MATRIX: честное
                            // предупреждение о файле без пароля (plaintext-экспорт).
                            (if (plan.session.isNotEmpty() && !plan.sessionPasswordIncluded) {
                                // #SESSION-WEB-MECHANISM: пароля в файле нет никогда
                                // (не хранится) — смысл штампа теперь «не зашифрован конвертом».
                                " Файл не зашифрован конвертом: внутри токены и cookies сессии — " +
                                    "храните его только у себя."
                            } else "")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        busy = true
                        var applied: SovaPrefsBackup.AppliedResult? = null
                        var failure = ""
                        try {
                            applied = withContext(Dispatchers.IO) {
                                SovaPrefsBackup.apply(
                                    context,
                                    app.prefs,
                                    app.exchangeStorage,
                                    plan,
                                    appVersion = BuildConfig.VERSION_NAME +
                                        " (versionCode " + BuildConfig.VERSION_CODE + ")",
                                    // Восстановление ИЗ копии не перезаписывает копию:
                                    // иначе хороший снимок затёрся бы текущим состоянием.
                                    saveSafetyCopy = !pending.fromSafety,
                                )
                            }
                        } catch (t: Throwable) {
                            failure = t.javaClass.simpleName
                        } finally {
                            busy = false
                            // Карточка страховки обновляется: после импорта там —
                            // состояние, бывшее ДО него.
                            safety = withContext(Dispatchers.IO) {
                                SovaPrefsBackup.readSafetyCopy(context)
                            }
                        }
                        Toast.makeText(context, buildImportToast(applied, failure), Toast.LENGTH_LONG).show()
                    }
                }) { Text("Применить") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImport = null }) { Text("Отмена") }
            },
        )
    }

    // Волна 45-д #SETTINGS-CRYPTO: диалог кода ЭКСПОРТА (тумблер включён).
    // Код запрашивается ДО открытия SAF — отмена диалога не оставляет
    // пустого документа. Диалог вне LazyColumn (#PIN-DIALOG-OVERLAY).
    if (showExportCodeDialog) {
        AlertDialog(
            onDismissRequest = { showExportCodeDialog = false },
            title = { Text("Код шифрования файла") },
            text = {
                Column {
                    Text(
                        "Файл экспорта будет зашифрован этим кодом (AES-256-GCM). " +
                            "Код нигде не хранится: запомните его — без кода файл " +
                            "не восстановить нигде и никак.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = exportCode,
                        onValueChange = {
                            exportCode = it
                            exportCodeError = null
                        },
                        label = { Text("Код (минимум 4 символа)") },
                        singleLine = true,
                        visualTransformation = if (exportCodeVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { exportCodeVisible = !exportCodeVisible }) {
                                Text(if (exportCodeVisible) "Скрыть" else "Показать")
                            }
                        },
                        isError = exportCodeError != null,
                        supportingText = {
                            exportCodeError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    OutlinedTextField(
                        value = exportCode2,
                        onValueChange = {
                            exportCode2 = it
                            exportCodeError = null
                        },
                        label = { Text("Повторите код") },
                        singleLine = true,
                        visualTransformation = if (exportCodeVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        isError = exportCodeError != null,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        val c = exportCode.trim()
                        when {
                            c.length < 4 -> exportCodeError = "Минимум 4 символа"
                            c != exportCode2.trim() -> exportCodeError = "Коды не совпадают"
                            else -> {
                                showExportCodeDialog = false
                                exportCodePending = c
                                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                                    .format(java.util.Date())
                                exportLauncher.launch("pinok_settings_" + stamp + ".json")
                            }
                        }
                    },
                ) { Text("Зашифровать и экспортировать") }
            },
            dismissButton = {
                TextButton(onClick = { showExportCodeDialog = false }) { Text("Отмена") }
            },
        )
    }

    // Волна 45-д #SETTINGS-CRYPTO: окно ввода кода РАСШИФРОВКИ при импорте
    // зашифрованного файла. Открывается НЕЗАВИСИМО от тумблера (файл мог
    // прийти с другой установки). Неверный код = GCM-тег не сходится —
    // диалог остаётся открытым с честной ошибкой (retry без перечитывания).
    val encryptedPending = pendingEncryptedText
    if (encryptedPending != null) {
        AlertDialog(
            onDismissRequest = {
                pendingEncryptedText = null
                decryptCode = ""
                decryptError = null
            },
            title = { Text("Файл зашифрован") },
            text = {
                Column {
                    Text(
                        "Введите код, которым файл был зашифрован при экспорте.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = decryptCode,
                        onValueChange = {
                            decryptCode = it
                            decryptError = null
                        },
                        label = { Text("Код расшифровки") },
                        singleLine = true,
                        visualTransformation = if (decryptVisible) VisualTransformation.None
                        else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { decryptVisible = !decryptVisible }) {
                                Text(if (decryptVisible) "Скрыть" else "Показать")
                            }
                        },
                        isError = decryptError != null,
                        supportingText = {
                            decryptError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && decryptCode.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            busy = true
                            var failMsg = ""
                            val plan: SovaPrefsBackup.ImportPlan? = withContext(Dispatchers.IO) {
                                try {
                                    val plain = SovaPrefsCrypto.decrypt(
                                        encryptedPending,
                                        decryptCode.toCharArray(),
                                    )
                                    SovaPrefsBackup.parse(plain)
                                } catch (t: Throwable) {
                                    failMsg = t.message ?: ("Ошибка расшифровки: " + t.javaClass.simpleName)
                                    null
                                }
                            }
                            busy = false
                            when {
                                // Неверный код/битый файл: диалог остаётся открытым,
                                // ошибка видна в поле (retry без повторного выбора файла).
                                plan == null -> decryptError = failMsg.ifEmpty { "Ошибка расшифровки" }
                                !plan.ok -> {
                                    pendingEncryptedText = null
                                    decryptCode = ""
                                    decryptError = null
                                    Toast.makeText(context, plan.error, Toast.LENGTH_LONG).show()
                                }
                                else -> {
                                    pendingEncryptedText = null
                                    decryptCode = ""
                                    decryptError = null
                                    pendingImport = PendingImportUi(plan, fromSafety = false)
                                }
                            }
                        }
                    },
                ) { Text("Расшифровать") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingEncryptedText = null
                        decryptCode = ""
                        decryptError = null
                    },
                ) { Text("Отмена") }
            },
        )
    }
}

/**
 * Волна 45-в #RESTORE-SAFETY: честный текст результата импорта — по секциям,
 * с предупреждениями вместо молчаливых потерь. failure != null — внешний
 * сбой вне AppliedResult (залипание busy и краш процесса исключены
 * finally-логикой вызова).
 */
private fun buildImportToast(applied: SovaPrefsBackup.AppliedResult?, failure: String): String {
    if (failure.isNotEmpty()) {
        return "Импорт прерван: " + failure +
            ". Если страховочная копия успела создаться, она доступна во вкладке «Данные»."
    }
    val r = applied ?: return "Импорт не выполнен"
    if (!r.ok) return "Импорт отменён, ничего не записано. Причина: " + r.error
    return buildString {
        append("Импорт применён: настроек " + r.dataStore)
        if (r.dataStoreSkipped > 0) {
            append(" (пропущено " + r.dataStoreSkipped + " — конфликт типов с текущими ключами)")
        }
        append(", эквалайзер " + r.sp)
        if (r.spFailed.isNotEmpty()) {
            append("; НЕ записаны хранилища: " + r.spFailed.joinToString(", "))
        }
        if (r.sessionExpected > 0) {
            append(", сессия " + r.session + " из " + r.sessionExpected)
            if (r.session == 0) {
                append(". СЕССИЯ НЕ ВОССТАНОВЛЕНА (в файле нет access_token или запись не удалась)")
            }
        }
        // #SESSION-WEB-EXPORT: cookie jar — сама web-сессия; без кук восстановленные
        // токены живут только до первого refresh (потом ре-логин).
        if (r.cookiesExpected > 0) {
            append(", cookies " + r.cookies + " из " + r.cookiesExpected)
            if (r.cookies == 0) {
                append(". COOKIES НЕ ВОССТАНОВЛЕНЫ — при первом refresh потребуется вход")
            }
        }
        append(". Рекомендуется перезапустить приложение.")
    }
}

/**
 * Строка одной версии манифеста: имя + versionCode + штамп/заметки + статус
 * относительно текущей сборки + действия (скачать / установить / откатиться /
 * скачать в браузере). Тупой компосабл: все состояния вычислены вызывающим.
 */
@Composable
private fun UpdateVersionRow(
    info: UpdateInfo,
    currentCode: Long,
    isDownloading: Boolean,
    downloadProgress: Int,
    downloadedFile: File?,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onRollback: () -> Unit,
    onBrowserDownload: () -> Unit,
) {
    val codeLong = info.versionCode.toLong()
    val status = when {
        codeLong == currentCode -> "Установлена"
        codeLong > currentCode -> "Доступно обновление"
        else -> "Предыдущая версия"
    }
    // apkUrl пуст → скачивание невозможно — честно пишем об этом, кнопки disabled.
    val apkUnpublished = info.apkUrl.orEmpty().isEmpty()

    Card {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                info.versionName.orEmpty() + "  (versionCode " + info.versionCode + ")",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = when (status) {
                    "Установлена" -> MaterialTheme.colorScheme.primary
                    "Доступно обновление" -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(top = 2.dp),
            )
            val stamp = info.stamp.orEmpty()
            if (stamp.isNotEmpty()) {
                Text(
                    "Штамп: " + stamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val notes = info.notes.orEmpty()
            if (notes.isNotEmpty()) {
                Text(
                    notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (apkUnpublished) {
                Text(
                    "APK для этой версии ещё не опубликован (apkUrl пуст в version.json).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            // Кнопки в ДВУХ рядах: один Row с 4 кнопками не влезает на 360dp-экраны.
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isDownloading) {
                    // Прогресс прямо на кнопке — процент по content-length.
                    OutlinedButton(onClick = {}, enabled = false) {
                        Text(if (downloadProgress > 0) "Загрузка… " + downloadProgress + "%" else "Загрузка…")
                    }
                } else {
                    OutlinedButton(onClick = onDownload, enabled = !apkUnpublished) {
                        Text("Скачать APK")
                    }
                }
                val file = downloadedFile
                if (file != null) {
                    Button(onClick = onInstall) { Text("Установить APK") }
                }
            }
            Row(
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Откат — только для версий МЛАДШЕ текущей (versionCode меньше текущего).
                if (codeLong < currentCode) {
                    OutlinedButton(onClick = onRollback) { Text("Откатиться") }
                }
                // Ручное скачивание по юзеру: браузер → APK → установка руками.
                OutlinedButton(onClick = onBrowserDownload, enabled = !apkUnpublished) {
                    Text("В браузере")
                }
            }
            if (isDownloading) {
                // Дублируем прогресс полосой — процент читается и на полосе,
                // и в кнопке (паттерн MusicScreen downloadState.progress).
                LinearProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

/**
 * Волна 43 #UPDATER-SOURCE (docs/UPDATER-PLAN.md §4): карточка смены источника
 * обновлений — URL манифеста (пустое/дефолтное поле = встроенный источник,
 * без миграций), опциональный Bearer-токен приватного репозитория (маскируется,
 * уходит только по https), кнопка «Проверить ссылку» (пробная загрузка БЕЗ
 * смены состояния updater'а), «Сбросить», жёлтый баннер недоверия при активном
 * кастомном источнике и тумблер «Проверять при запуске» (#UPDATER-AUTOCHECK M3).
 * Сохранение сбрасывает ETag — он привязан к конкретному источнику.
 */
@Composable
private fun UpdateSourceCard(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    val defaultUrl = UpdaterManager.DEFAULT_MANIFEST_URL
    // Черновики полей: remember(key) — после «Сохранить» поля пересинхронизируются
    // со снапшотом (когда DataStore переэмитирует Snapshot).
    var urlDraft by remember(s.updateManifestUrl) {
        mutableStateOf(if (s.updateManifestUrl.isEmpty()) defaultUrl else s.updateManifestUrl)
    }
    var tokenDraft by remember(s.updateToken) { mutableStateOf(s.updateToken) }
    var tokenVisible by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    val savedUrl = s.updateManifestUrl.trim()
    val customActive = savedUrl.isNotEmpty()
    val urlTrimmed = urlDraft.trim()
    val urlInvalid = urlTrimmed.isNotEmpty() && !urlTrimmed.startsWith("https://")
    val dirty = (urlTrimmed != (if (customActive) savedUrl else defaultUrl)) ||
        (tokenDraft != s.updateToken)
    val customHost: String = if (customActive) {
        val h = android.net.Uri.parse(savedUrl).host
        if (h == null) savedUrl else h
    } else {
        ""
    }

    Card {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "URL манифеста версий",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Стандартный источник: raw.githubusercontent.com/pinokio240/PinoK_1 (ветка PinoK). " +
                    "Сюда можно вписать манифест своего форка — приложение будет проверять и качать сборки оттуда.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            OutlinedTextField(
                value = urlDraft,
                onValueChange = { urlDraft = it },
                singleLine = true,
                isError = urlInvalid,
                label = { Text("https://…/version.json") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (urlInvalid) {
                Text(
                    "Ссылка должна начинаться с https:// — незащищённые источники запрещены в приложении глобально.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                "Токен приватного репозитория (необязательно)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 10.dp),
            )
            OutlinedTextField(
                value = tokenDraft,
                onValueChange = { tokenDraft = it },
                singleLine = true,
                visualTransformation = if (tokenVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    TextButton(onClick = { tokenVisible = !tokenVisible }) {
                        Text(if (tokenVisible) "Скрыть" else "Показать")
                    }
                },
                label = { Text("ghp_… / github_pat_…") },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Text(
                "Нужен только если репозиторий приватный. Хранится локально в настройках приложения и уходит лишь заголовком Authorization: Bearer по https.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            // Пустое/дефолтное поле = вернуться на встроенный источник.
                            val trimmed = urlDraft.trim()
                            app.prefs.setUpdateManifestUrl(if (trimmed == defaultUrl) "" else trimmed)
                            app.prefs.setUpdateToken(tokenDraft.trim())
                            app.prefs.setUpdateEtag("") // ETag привязан к источнику — сбрасываем
                            // Волна 45 #UPDATER-ROLLBACK: манифест старого источника
                            // больше не авторитетен — кэш в prefs и список версий
                            // в памяти сбрасываются (до следующей проверки).
                            app.prefs.setUpdateLastManifestJson("")
                            UpdaterManager.ensureInit(context.applicationContext).onSourceChanged()
                            Toast.makeText(context, "Источник обновлений сохранён", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = dirty && !urlInvalid,
                ) {
                    Text("Сохранить")
                }
                OutlinedButton(
                    onClick = {
                        testing = true
                        testResult = null
                        // Пробная загрузка: состояние updater'а НЕ трогает,
                        // вердикт приходит строкой в callback (честный текст).
                        UpdaterManager.ensureInit(context.applicationContext)
                            .testManifestUrl(urlDraft, tokenDraft) { verdict ->
                                testResult = verdict
                                testing = false
                            }
                    },
                    enabled = !testing && !urlInvalid,
                ) {
                    Text(if (testing) "Проверяю…" else "Проверить ссылку")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            app.prefs.setUpdateManifestUrl("")
                            app.prefs.setUpdateToken("")
                            app.prefs.setUpdateEtag("")
                            // Волна 45: кэш манифеста привязан к источнику — сбрасываем.
                            app.prefs.setUpdateLastManifestJson("")
                            UpdaterManager.ensureInit(context.applicationContext).onSourceChanged()
                            Toast.makeText(context, "Возвращён стандартный источник", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = customActive || s.updateToken.isNotEmpty(),
                ) {
                    Text("Сбросить")
                }
            }
            val verdict = testResult
            if (verdict != null) {
                Text(
                    verdict,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (verdict.startsWith("OK")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (customActive) {
                // Жёлтый баннер недоверия (план §4): кастомный источник = чужое доверие.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Источник обновлений изменён: " + customHost +
                            ". Сборки с этого источника не контролируются автором приложения; " +
                            "пока проверяется только sha256 из манифеста, сверка подписи APK появится позже.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            // #UPDATER-AUTOCHECK M3: тумблер «Проверять при запуске».
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Проверять при запуске",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Тихая проверка манифеста через ~12 с после старта приложения, не чаще раза в 6 часов. " +
                            "При офлайне пропускается. По умолчанию выключено — ноль фонового трафика без вашего ведома.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = s.updateAutostartCheck,
                    onCheckedChange = { v -> scope.launch { app.prefs.setUpdateAutostartCheck(v) } },
                )
            }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("PinoK", style = MaterialTheme.typography.headlineMedium)
        HorizontalDivider()
        Text("Версия: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
        Text("Сборка: ${BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.bodyMedium)
        Text("VK API: ${BuildConfig.VK_API_VERSION}", style = MaterialTheme.typography.bodyMedium)
        Text("Application ID: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodySmall)
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Formatting helpers
// ══════════════════════════════════════════════════════════════════════

private val sizeFormat = DecimalFormat("#,##0.0")

private fun fmtSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes Б"
        bytes < 1024 * 1024 -> "${sizeFormat.format(bytes / 1024.0)} КБ"
        bytes < 1024 * 1024 * 1024 -> "${sizeFormat.format(bytes / (1024.0 * 1024.0))} МБ"
        else -> "${sizeFormat.format(bytes / (1024.0 * 1024.0 * 1024.0))} ГБ"
    }
}

/**
 * #75: Строка настройки пути сохранения.
 * Показывает текущий путь + кнопку выбора новой директории (SAF).
 */
@Composable
private fun PathSettingRow(
    label: String,
    currentPath: String,
    onPathChange: (String) -> Unit,
    context: android.content.Context,
    defaultFolder: String = "Music/PinoK",
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            // #SAF-PERSIST: персистим URI-grant чтобы выбор папки переживал
            // рестарт приложения. Без этого grant живёт только до process death
            // — после рестарта contentResolver.openFileDescriptor(uri) кидает
            // SecurityException, и пользователь не понимает почему «папка
            // выбрана но не пишется». takePersistableUriPermission хранит grant
            // в системе до явного releasePersistableUriPermission.
            try {
                val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                AppLog.i("Settings", "PathSettingRow: persisted URI grant for $uri")
            } catch (e: SecurityException) {
                AppLog.w("Settings", "PathSettingRow: takePersistableUriPermission failed: ${e.message}")
            }
            // Сохраняем полный URI (content://...). TrackDownloadManager.reconfigurePath
            // парсит /tree/primary:Music/PinoK → /storage/emulated/0/Music/PinoK (File API).
            // Если URI не tree-primary (SD-карта XXXX-XXXX:..., USB OTG) — активируется
            // DocumentFile API (#DOCFILE-SD): финальный файл копируется на SD-карту через
            // DocumentFileStorage.copyFileToTree, internal копия остаётся для playback.
            val path = uri.toString()
            AppLog.i("Settings", "PathSettingRow: selected=$path")
            onPathChange(path)
        }
    }

    // Fix #119: На Android 11+ (API 30+) для записи в /Music/PinoK и другие
    // public-папки через File API нужно MANAGE_EXTERNAL_STORAGE.
    val needsAllFilesAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        !Environment.isExternalStorageManager()
    val allFilesAccessGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        Environment.isExternalStorageManager()

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (currentPath.isBlank()) "По умолчанию (внутренняя память)"
                       else formatDisplayPath(currentPath),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))

            // Fix #119: подсказка про MANAGE_EXTERNAL_STORAGE
            if (needsAllFilesAccess) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Для записи в /$defaultFolder нужен доступ ко всем файлам",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else if (allFilesAccessGranted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                ) {
                    Icon(
                        Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Доступ ко всем файлам предоставлен",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { launcher.launch(null) }) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Выбрать папку")
                }
                if (needsAllFilesAccess) {
                    OutlinedButton(onClick = {
                        // Fix #119: открываем системные настройки для MANAGE_EXTERNAL_STORAGE
                        try {
                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            // Fallback: общий экран всех файлов
                            val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                            context.startActivity(intent)
                        }
                    }) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Доступ к файлам")
                    }
                }
                if (currentPath.isNotBlank()) {
                    TextButton(onClick = { onPathChange("") }) {
                        Text("Сбросить")
                    }
                }
            }
        }
    }
}

/**
 * #SAF-PERSIST: преобразует сохранённый путь в читаемый вид для UI.
 *
 * Поддерживаемые форматы:
 *  - "" → "По умолчанию"
 *  - "/Music/PinoK" → как есть
 *  - "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FPinoK"
 *    → "/Music/PinoK" (извлекаем tree-part, URL-decode)
 *  - "content://com.android.externalstorage.documents/tree/XXXX-XXXX%3AMusic"
 *    → "SD-карта: Music" (non-primary volume)
 *  - прочее → как есть
 */
private fun formatDisplayPath(path: String): String {
    if (path.isBlank()) return "По умолчанию"
    if (!path.startsWith("content://")) return path
    val treeIdx = path.indexOf("/tree/")
    if (treeIdx < 0) return path
    val raw = path.substring(treeIdx + 6)
    val decoded = runCatching { android.net.Uri.decode(raw) }.getOrDefault(raw)
    return when {
        decoded.startsWith("primary:") -> {
            val sub = decoded.removePrefix("primary:").removePrefix("/")
            if (sub.isBlank()) "/storage/emulated/0" else "/$sub"
        }
        decoded.contains(":") -> {
            val vol = decoded.substringBefore(":")
            val sub = decoded.substringAfter(":").removePrefix("/")
            if (sub.isBlank()) "[$vol]" else "[$vol] /$sub"
        }
        else -> decoded
    }
}

// ══════════════════════════════════════════════════════════════════════
//  Tab: Уведомления (Fix #298)
// ══════════════════════════════════════════════════════════════════════

/**
 * Fix #302 (Task 2-b): определение одного sn_* notification-тоггла.
 *
 * @param key      BFF-ключ параметра (например "sn_messages"). Отправляется
 *                 на сервер через settingsGeneral.toggleNotify(key, enabled).
 * @param title    Русский заголовок строки.
 * @param subtitle Русское пояснение (показывается под заголовком;
 *                 пустая строка — без пояснения).
 * @param default  Значение по умолчанию (используется пока API не ответил
 *                 и нет кэша в SovaPrefs.notifyCacheJson).
 */
private data class NotifyToggleDef(
    val key: String,
    val title: String,
    val default: Boolean,
    val subtitle: String = "",
)

/**
 * Fix #302 (Task 2-b): карта всех sn_* параметров, добавленных на вкладку
 * «Уведомления» (поверх базового msgMute-тоггла и карточки «Не беспокоить»).
 *
 * Источник: §32 VK_IMPORT_API.MD + NOTIF-RESEARCH-1 (gap analysis G1 —
 * пользователь хотел конкретные per-category переключатели прямо во вкладке,
 * а не только ссылку на полный NotificationSettingsScreen).
 *
 * Ключи соответствуют BFF settingsGeneral.getNotifySettings(page="notify")
 * → sections[].params[].key. Defaults подобраны под «не терять важные
 * уведомления, но убрать шум»: likes/reposts/new_posts по умолчанию off
 * (слишком много уведомлений), остальное on.
 */
private val NOTIFY_MSG_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_messages",        "Личные сообщения",        default = true),
    NotifyToggleDef("sn_chats",           "Сообщения из бесед",      default = true),
    NotifyToggleDef("sn_mentions",        "Упоминания",              default = true),
    NotifyToggleDef("sn_mass_mentions",   "Массовые упоминания",     default = true),
    NotifyToggleDef("sn_message_requests","Запросы на переписку",    default = true),
)

private val NOTIFY_GROUPS_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_groups",          "Сообщения от сообществ",      default = true),
    NotifyToggleDef("sn_group_invites",   "Приглашения в сообщества",    default = true),
    NotifyToggleDef("sn_group_actions",   "Действия администратора",     default = false),
)

private val NOTIFY_FRIEND_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_friend_accepted", "Принятые заявки в друзья", default = true),
    NotifyToggleDef("sn_friend_requests", "Заявки в друзья",          default = true),
    NotifyToggleDef("sn_friend_found",    "Возможные друзья",         default = false),
    NotifyToggleDef("sn_birthdays",       "Дни рождения",             default = true),
)

private val NOTIFY_REACTION_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_likes",    "Отметки «Нравится»",   default = false),
    NotifyToggleDef("sn_comments", "Комментарии",          default = true),
    NotifyToggleDef("sn_reposts",  "Репосты",              default = false),
    NotifyToggleDef("sn_replies",  "Ответы на комментарии", default = true),
)

// §1-NOTIF-ARCHIVE: «Обратная связь» — категории из архива m.vk.ru/settings?act=notify
// (group= params), отсутствовавшие в приложении. Ключи sn_<archive_key>.
//
// #NOTIF-FEEDBACK-V2 (2026-12-18):
//  1) Дедуп: «Поделились» (sn_copies) убран — дубль тумблера «Репосты»
//     (sn_reposts, секция «Реакции и комментарии»): оба пишут ОДНУ веб-группу
//     copies — при переключении одного кэш второго расходился.
//  2) Подписи к каждому тумблеру (best-practice настроек уведомлений:
//     Telegram/VK web — пояснение категории под заголовком).
//  3) Двойной слой: сервер (act=notify_group_save) + локальная фильтрация
//     в SnNotifyFilter — теперь все 7 ключей имеют предикаты там.
private val NOTIFY_FEEDBACK_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_wall_posts",       "Посты на стене",                default = true,
        subtitle = "Новые записи на вашей стене"),
    NotifyToggleDef("sn_related_events",   "Связано с вами",                default = true,
        subtitle = "События, связанные с вами"),
    NotifyToggleDef("sn_story_reply",      "Ответы на истории",             default = true,
        subtitle = "Ответы на ваши истории"),
    NotifyToggleDef("sn_story_question",   "Вопросы и мнения в историях",   default = false,
        subtitle = "Вопросы и мнения в ваших историях"),
    NotifyToggleDef("sn_clips_duet",       "Дуэты с клипами",               default = false,
        subtitle = "Дуэты с вашими клипами"),
    NotifyToggleDef("sn_clips_from_video", "Клипы с видео",                 default = false,
        subtitle = "Клипы, созданные из ваших видео"),
    NotifyToggleDef("sn_co_ownership",     "Соавторство",                   default = false,
        subtitle = "Совместные публикации с вашим участием"),
)

private val NOTIFY_CONTENT_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_new_posts",  "Новые записи друзей", default = false),
    NotifyToggleDef("sn_stories",    "Истории",            default = true),
    NotifyToggleDef("sn_photo_tags", "Отметки на фото",    default = true),
)

// §1-NOTIF-ARCHIVE: «События» — дополнительные категории из архива.
private val NOTIFY_EVENTS_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_friends_follow",       "Подписчики",              default = true),
    NotifyToggleDef("sn_event_soon",           "Ближайшие мероприятия",   default = false),
    NotifyToggleDef("sn_interest",             "Интересные материалы",    default = false),
    NotifyToggleDef("sn_group_recommendation", "Рекомендации сообществ",  default = false),
    NotifyToggleDef("sn_clips",                "Интересные клипы",        default = false),
    NotifyToggleDef("sn_feed_promo",           "Актуальное",              default = false),
)

private val NOTIFY_OTHER_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_app_invites",   "Приглашения в приложения", default = false),
    NotifyToggleDef("sn_events",        "События",                  default = true),
    NotifyToggleDef("sn_polls",         "Опросы",                   default = true),
    NotifyToggleDef("sn_market_orders", "Заказы из магазина",       default = true),
)

// §1-NOTIF-ARCHIVE: «Другое» — расширенный набор из архива (13 категорий).
private val NOTIFY_EXTRA_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_private_group_post",                  "Посты в закрытых сообществах", default = false),
    NotifyToggleDef("sn_gifts",                               "Подарки",                      default = true),
    NotifyToggleDef("sn_lives",                               "Трансляции",                   default = false),
    NotifyToggleDef("sn_video_playlists",                     "Обновление плейлиста",         default = false),
    NotifyToggleDef("sn_video_groups_publish",                "Новое видео в сообществах",    default = true),
    NotifyToggleDef("sn_content_achievements",                "Достижения",                   default = false),
    NotifyToggleDef("sn_service_recommend",                   "Рекомендации сервисов",        default = false),
    NotifyToggleDef("sn_bookmarks",                           "Закладки",                     default = false),
    NotifyToggleDef("sn_market",                              "Магазин",                      default = false),
    NotifyToggleDef("sn_lovina",                              "Знакомства",                   default = false),
    NotifyToggleDef("sn_stickers_bonus_expiration",           "Энергия скоро сгорит",         default = false),
    NotifyToggleDef("sn_stickers_bonus_discounts_expiration", "Скидки на стикеры",            default = false),
)

// §1-NOTIF-ARCHIVE: master-toggle «Получать push-уведомления» (push_send в архиве).
// Отдельно от секций — управляет всей доставкой push на устройство.
private val NOTIFY_MASTER_TOGGLES: List<NotifyToggleDef> = listOf(
    NotifyToggleDef("sn_push_send", "Получать push-уведомления", default = true),
)

/** Все sn_* toggles одним списком (для построения defaults/titles map). */
private val ALL_NOTIFY_TOGGLES: List<NotifyToggleDef> =
    NOTIFY_MASTER_TOGGLES +
    NOTIFY_MSG_TOGGLES +
    NOTIFY_GROUPS_TOGGLES +
    NOTIFY_FRIEND_TOGGLES +
    NOTIFY_REACTION_TOGGLES +
    NOTIFY_FEEDBACK_TOGGLES +
    NOTIFY_CONTENT_TOGGLES +
    NOTIFY_EVENTS_TOGGLES +
    NOTIFY_OTHER_TOGGLES +
    NOTIFY_EXTRA_TOGGLES

/** Дефолты (для инициализации UI до ответа API). */
private val NOTIFY_DEFAULTS: Map<String, Boolean> =
    ALL_NOTIFY_TOGGLES.associate { it.key to it.default }

/** Русский заголовок по ключу (для Toast-сообщений об ошибке). */
private val NOTIFY_TITLES: Map<String, String> =
    ALL_NOTIFY_TOGGLES.associate { it.key to it.title }

/**
 * #NOTIFY-WEB-REWRITE (2026-09-30): в UI показываем ТОЛЬКО те sn_*-тумблеры,
 * у которых есть РЕАЛЬНАЯ веб-группа VK. Фиктивные скрыты.
 */
private fun realNotifyToggles(src: List<NotifyToggleDef>): List<NotifyToggleDef> =
    src.filter { re.pinok.api.VKNotifyWeb.webGroupForPinoKKey(it.key) != null }

/**
 * Fix #302 (Task 2-b): десериализация кэша sn_* состояний из JSON-строки
 * (SovaPrefs.notifyCacheJson). Формат: `{"sn_messages":true,...}`.
 * Толерантна к мусору/повреждённому JSON — возвращает emptyMap.
 */
private fun parseNotifyCache(json: String): Map<String, Boolean> {
    if (json.isBlank()) return emptyMap()
    return try {
        val obj = com.google.gson.JsonParser.parseString(json).asJsonObject
        val out = mutableMapOf<String, Boolean>()
        obj.entrySet().forEach { (k, v) ->
            if (k.isBlank() || !v.isJsonPrimitive) return@forEach
            // Gson getAsBoolean: boolean→as-is, string→parseBoolean, number→!=0.
            // Нам важны только настоящие boolean-примитивы; остальные игнорируем.
            if (!v.asJsonPrimitive.isBoolean) return@forEach
            out[k] = v.asBoolean
        }
        out
    } catch (e: Exception) {
        AppLog.w("NotificationsTab", "notify cache parse failed: ${e.message}")
        emptyMap()
    }
}

/**
 * Fix #302 (Task 2-b): сериализация кэша sn_* состояний в JSON-строку.
 * Сохраняется в SovaPrefs.notifyCacheJson после успешной загрузки с API
 * или после успешного toggle, чтобы при повторном входе на вкладку
 * пользователь сразу видел актуальное состояние без ожидания сети.
 */
private fun serializeNotifyCache(map: Map<String, Boolean>): String {
    val obj = com.google.gson.JsonObject()
    map.forEach { (k, v) -> obj.addProperty(k, v) }
    return obj.toString()
}

/**
 * Fix #302 (Task 2-b): вариант ToggleRow с состоянием загрузки.
 *
 * Пока API-вызов в полёте, Switch заменяется на маленький
 * CircularProgressIndicator (24dp, strokeWidth=2dp). Это даёт пользователю
 * явный визуальный фидбек, что изменение применяется, и блокирует повторный
 * тап (нельзя начать второй API-вызов поверх первого).
 *
 * @param title   Заголовок строки (крупный текст).
 * @param checked Текущее состояние (optimistic — обновляется мгновенно).
 * @param loading Идёт ли API-вызов для этого ключа.
 * @param onToggle Колбэк на переключение. Вызывается только если !loading.
 */
@Composable
private fun ToggleRowWithLoading(
    title: String,
    checked: Boolean,
    loading: Boolean,
    onToggle: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Card {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    // alpha 0.7 пока идёт запрос — визуально «серое» состояние,
                    // но не ниже 0.7 чтобы сохранить WCAG AA на тёмной теме.
                    color = if (loading) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Switch(checked = checked, onCheckedChange = onToggle)
            }
        }
    }
}

/**
 * Fix #302 (Task 2-b): выводит секцию заголовок + N toggle-строк.
 *
 * Хелпер-расширение на LazyListScope — позволяет компактно описать
 * 6 секций (~20 тогглов) без дублирования кода. Каждый item получает
 * уникальный key (sn_*) для стабильной recomposition.
 *
 * #NOTIF-FEEDBACK-V2 (2026-12-18): subtitle из NotifyToggleDef рендерится
 * в слоте ToggleRowWithLoading; footer — опциональная карточка после
 * тумблеров (например, deep-link в системные каналы Android).
 */
private fun LazyListScope.notifyToggleSection(
    sectionTitle: String,
    toggles: List<NotifyToggleDef>,
    states: Map<String, Boolean>,
    loadingKeys: Set<String>,
    footer: (@Composable () -> Unit)? = null,
    onToggle: (String, Boolean) -> Unit,
) {
    item(key = "header_${sectionTitle}") { SectionHeader(sectionTitle) }
    items(toggles, key = { it.key }) { t ->
        ToggleRowWithLoading(
            title = t.title,
            subtitle = t.subtitle.ifEmpty { null },
            checked = states[t.key] ?: NOTIFY_DEFAULTS[t.key] ?: true,
            loading = t.key in loadingKeys,
            onToggle = { onToggle(t.key, it) },
        )
    }
    if (footer != null) {
        item(key = "footer_${sectionTitle}") { footer() }
    }
}

/**
 * Fix #298: вкладка «Уведомления» в настройках.
 *
 * Показывает быстрые переключатели (звук уведомлений, признак «Не беспокоить»,
 * чаты с отключёнными уведомлениями в счётчике) + кнопку перехода к полному
 * экрану [NotificationSettingsScreen], где находятся:
 *  - «Не беспокоить» с таймерами 15мин/1ч/8ч/навсегда
 *  - BFF-секции (account.setInfo / settingsGeneral.setNotifySettings)
 *  - Уведомления сообществ (groups.get + groups.edit, этап П-4)
 *  - Фильтр нецензурной лексики (account.setObsceneFilter)
 *  - Per-community / per-app push (messages.allowMessagesFromGroup / apps.allowNotifications)
 *
 * §PROFILE-P4: чёрный список перенесён в самостоятельный экран
 * [BlacklistScreen] (инвентарь §1.6) — строка-вход осталась здесь.
 *
 * Карта API и UI структуры построена в NOTIF-RESEARCH-1 (см. WORKLOG.md).
 *
 * @param onOpenNotificationSettings переход к Screen.NotificationSettings
 * @param onOpenBlacklist переход к Screen.Blacklist (§PROFILE-P4)
 */
@Composable
private fun NotificationsTab(
    s: SovaPrefs.Snapshot,
    app: SovaApp,
    scope: CoroutineScope,
    onOpenNotificationSettings: () -> Unit,
    onOpenBlacklist: () -> Unit = {},
) {
    val context = LocalContext.current
    // Локальный кэш «Не беспокоить» — загружаем при первом показе.
    var silentUntil by remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var silentLoading by remember { androidx.compose.runtime.mutableStateOf(false) }

    // #PUSH-CHECK (2026-12-19): состояние диагностики push-уведомлений. Список
    // пуст до первого collect() — карточка не рисуется. Локальная функция
    // refreshHealth() вызывается из LaunchedEffect при первом показе вкладки
    // и из кнопок «Обновить»/«Отправить тестовое уведомление» в карточке.
    var pushHealth by remember { mutableStateOf<List<PushHealthItem>>(emptyList()) }
    fun refreshHealth() { pushHealth = PushHealthChecker.collect(context) }
    LaunchedEffect(Unit) { refreshHealth() }

    // #COMMUNITY-POSTS: состояние диалога выбора цвета уведомлений сообществ.
    var showCommunityColorDialog by remember { androidx.compose.runtime.mutableStateOf(false) }

    // ────────────────────────────────────────────────────────────────────
    // Fix #302 (Task 2-b): состояние sn_* notification toggles.
    // ────────────────────────────────────────────────────────────────────
    // Стратегия:
    //   1. На первом показе UI инициализируется из кэша (SovaPrefs.notifyCacheJson)
    //      — мгновенно, без ожидания сети.
    //   2. Параллельно идёт запрос settingsGeneral.getNotifySettings(page="notify").
    //      При успехе — обновляем states и персистим кэш.
    //   3. На каждый тап тоггла:
    //      a) optimistic update (UI flip мгновенно),
    //      b) добавляем ключ в loadingKeys (Switch → CircularProgressIndicator),
    //      c) асинхронно вызываем settingsGeneral.toggleNotify(key, value),
    //      d) на успех — персистим кэш,
    //      e) на ошибку — откат UI + Toast «Не удалось изменить «…»»,
    //      f) убираем ключ из loadingKeys.
    var notifyStates by remember {
        mutableStateOf<Map<String, Boolean>>(parseNotifyCache(s.notifyCacheJson))
    }
    var loadingKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var notifyInitialLoaded by remember { mutableStateOf(false) }

    /**
     * Optimistic toggle sn_<key> с API-вызовом и revert-on-failure.
     * См. стратегию выше. Локальная функция (замыкает notifyStates / loadingKeys /
     * scope / context / app).
     */
    fun toggleNotify(key: String, newValue: Boolean) {
        val oldValue = notifyStates[key] ?: NOTIFY_DEFAULTS[key] ?: true
        if (oldValue == newValue) return  // нет изменения — нет запроса
        notifyStates = notifyStates + (key to newValue)
        loadingKeys = loadingKeys + key
        scope.launch {
            val ok = try {
                app.apiClient.settingsGeneralToggleNotify(key, newValue)
            } catch (e: Exception) {
                AppLog.e("NotificationsTab", "toggleNotify($key, $newValue) failed", e)
                false
            }
            if (ok) {
                // Персистим кэш для следующего входа на вкладку.
                app.prefs.setNotifyCacheJson(serializeNotifyCache(notifyStates))
            } else {
                // Откатываем UI на прежнее значение + Toast.
                notifyStates = notifyStates + (key to oldValue)
                val title = NOTIFY_TITLES[key] ?: key
                android.widget.Toast.makeText(
                    context,
                    "Не удалось изменить «$title»",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            loadingKeys = loadingKeys - key
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        // 1) Silent-mode — загрузка статуса.
        if (silentUntil == null && !silentLoading) {
            silentLoading = true
            try {
                val st = app.apiClient.accountGetSilentModeStatus()
                silentUntil = st?.silentUntil ?: 0L
            } catch (e: Exception) {
                silentUntil = 0L
            } finally {
                silentLoading = false
            }
        }
        // 2) sn_* toggles — первичная загрузка с BFF (один раз за сессию вкладки).
        if (!notifyInitialLoaded) {
            try {
                val sections = app.apiClient.settingsGeneralGetNotifySettings("notify")
                if (sections != null) {
                    val apiMap = mutableMapOf<String, Boolean>()
                    sections.flatMap { it.params }.forEach { p ->
                        // #ARCH-CONTAINERS 3.7-1: isChecked в :core:data — захват в локальный val
                        val checked = p.isChecked
                        if (checked != null &&
                            p.key.isNotBlank() &&
                            NOTIFY_DEFAULTS.containsKey(p.key)
                        ) {
                            apiMap[p.key] = checked
                        }
                    }
                    // Merge с учётом in-flight тогглов:
                    //   - если ключ в loadingKeys (пользователь только что тапнул)
                    //     — сохраняем его optimistic-значение, не затираем API-ответом;
                    //   - иначе приоритет: API → cache (notifyStates) → default.
                    // Это предотвращает гонку «пользователь тапнул → API применил
                    // старое значение → UI моргнул обратно».
                    // #NULL-EXPLICIT (замена non-null assertion): k всегда берётся из
                    // NOTIFY_DEFAULTS.keys, а apiMap/notifyStates проверены
                    // containsKey — null невозможен по построению; checkNotNull
                    // даёт понятное сообщение вместо тихого NPE.
                    val merged = NOTIFY_DEFAULTS.keys.associateWith { k ->
                        when {
                            k in loadingKeys ->
                                notifyStates[k] ?: checkNotNull(NOTIFY_DEFAULTS[k]) {
                                    "NOTIFY_DEFAULTS[$k] отсутствует (k из NOTIFY_DEFAULTS.keys) — инвариант нарушен"
                                }
                            apiMap.containsKey(k) -> checkNotNull(apiMap[k]) {
                                "apiMap[$k] отсутствует при containsKey == true — инвариант нарушен"
                            }
                            notifyStates.containsKey(k) -> checkNotNull(notifyStates[k]) {
                                "notifyStates[$k] отсутствует при containsKey == true — инвариант нарушен"
                            }
                            else -> checkNotNull(NOTIFY_DEFAULTS[k]) {
                                "NOTIFY_DEFAULTS[$k] отсутствует (k из NOTIFY_DEFAULTS.keys) — инвариант нарушен"
                            }
                        }
                    }
                    notifyStates = merged
                    app.prefs.setNotifyCacheJson(serializeNotifyCache(merged))
                }
            } catch (e: Exception) {
                AppLog.w("NotificationsTab", "getNotifySettings failed: ${e.message}")
            } finally {
                notifyInitialLoaded = true
            }
        }
    }

    val now = System.currentTimeMillis() / 1000
    // #NULL-EXPLICIT: захват var-делегата silentUntil в локальный val —
    // smart-cast делегированного свойства невозможен; состояние читается один
    // раз за рекомпозицию, поведение прежнее.
    val silent = silentUntil
    val isSilentActive = silent != null && (silent == -1L || (silent > 0 && silent > now))

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SectionHeader("Не беспокоить") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isSilentActive) Icons.Outlined.NotificationsOff
                                          else Icons.Outlined.Notifications,
                            contentDescription = null,
                            tint = if (isSilentActive) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSilentActive) "Не беспокоить включено" else "Не беспокоить выключено",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                            )
                            Text(
                                text = when {
                                    silentLoading -> "Проверка статуса…"
                                    silent == -1L -> "До отключения вручную"
                                    silent != null && silent > 0 && isSilentActive ->
                                        "До ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                                            .format(java.util.Date(silent * 1000))}"
                                    else -> "Уведомления включены"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Быстрые таймеры «Не беспокоить»
                        listOf(
                            "15 мин" to 900L,
                            "1 час" to 3600L,
                            "8 часов" to 28800L,
                        ).forEach { (label, secs) ->
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            app.apiClient.accountStartSilentMode(secs)
                                            silentUntil = now + secs
                                            android.widget.Toast.makeText(context,
                                                "Не беспокоить на $label", android.widget.Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context,
                                                "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !isSilentActive,
                                modifier = Modifier.weight(1f),
                            ) { Text(label, maxLines = 1, fontSize = 11.sp) }
                        }
                    }
                    if (isSilentActive) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        app.apiClient.accountStopSilentMode()
                                        silentUntil = 0L
                                        android.widget.Toast.makeText(context,
                                            "Не беспокоить выключено", android.widget.Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(context,
                                            "Ошибка: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Выключить «Не беспокоить»") }
                    }
                }
            }
        }

        // §1-NOTIF-ARCHIVE: master-toggle «Получать push-уведомления» — главный
        // выключатель всей push-доставки (push_send в архиве m.vk.ru/settings?act=notify).
        // Стоит выше всех секций, т.к. при выключении все остальные тогглы не имеют эффекта.
        item { SectionHeader("Push-уведомления") }
        items(NOTIFY_MASTER_TOGGLES, key = { it.key }) { t ->
            ToggleRowWithLoading(
                title = t.title,
                subtitle = "Разрешить ВКонтакте отправлять push на это устройство",
                checked = notifyStates[t.key] ?: NOTIFY_DEFAULTS[t.key] ?: true,
                loading = t.key in loadingKeys,
                onToggle = { toggleNotify(t.key, it) },
            )
        }

        item { SectionHeader("Сообщения") }
        item {
            // #SETTINGS-FIX (P1-3, аудит настроек ⚠️1): раньше строка называлась
            // «Звук уведомлений о сообщениях» и ВРАЛА: msgMute — фича-гейт
            // «Заглушение чатов» (пункт mute/unmute в меню чата, ChatDetailScreen:702,
            // ChatInfoScreen:161), звук push не трогает. Звук push — «Звук уведомления»
            // (pushSoundEnabled) ниже по вкладке. Мёртвый второй ключ не создавали —
            // честная формулировка существующего поведения (дубль MessagesTab).
            ToggleRow(
                title = "Заглушение чатов",
                subtitle = "Пункт mute/unmute в меню чата. Дублирует тумблер вкладки «Сообщения»; " +
                    "звуком push не управляет (звук — «Звук уведомления» ниже)",
                checked = s.msgMute,
            ) { scope.launch { app.prefs.setMsgMute(it) } }
        }
        // Fix #302 (Task 2-b): 5 per-category sn_* тогглов (BFF-backed).
        items(realNotifyToggles(NOTIFY_MSG_TOGGLES), key = { it.key }) { t ->
            ToggleRowWithLoading(
                title = t.title,
                checked = notifyStates[t.key] ?: NOTIFY_DEFAULTS[t.key] ?: true,
                loading = t.key in loadingKeys,
                onToggle = { toggleNotify(t.key, it) },
            )
        }

        // Fix #302 (Task 2-b): 5 новых секций с sn_* тогглами (всего ~18 строк).
        notifyToggleSection(
            sectionTitle = "Сообщества",
            toggles = realNotifyToggles(NOTIFY_GROUPS_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "Друзья",
            toggles = realNotifyToggles(NOTIFY_FRIEND_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "Реакции и комментарии",
            toggles = realNotifyToggles(NOTIFY_REACTION_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "Контент",
            toggles = realNotifyToggles(NOTIFY_CONTENT_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "Прочее",
            toggles = realNotifyToggles(NOTIFY_OTHER_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }

        // §1-NOTIF-ARCHIVE: 3 новые секции из архива m.vk.ru/settings?act=notify
        // (раньше в приложении были только 5 базовых групп; архив раскрыл ещё 27
        // категорий, которые ВК предлагает настроить, но которых не было в UI).
        notifyToggleSection(
            sectionTitle = "Обратная связь",
            toggles = realNotifyToggles(NOTIFY_FEEDBACK_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
            // #NOTIF-FEEDBACK-V2 (2026-12-18): best-practice Android — пер-категорийный
            // звук/вибрация/важность живут в NotificationChannel (API 26+), менять их
            // программно нельзя — даём пользователю системный deep-link.
            footer = {
                val ctx = LocalContext.current
                Card(modifier = Modifier.fillMaxWidth().clickable {
                    try {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                    }
                }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Тонкая настройка в системе",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Звук, вибрация и важность — в настройках Android",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "События",
            toggles = realNotifyToggles(NOTIFY_EVENTS_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }
        notifyToggleSection(
            sectionTitle = "Дополнительно",
            toggles = realNotifyToggles(NOTIFY_EXTRA_TOGGLES),
            states = notifyStates,
            loadingKeys = loadingKeys,
        ) { k, v -> toggleNotify(k, v) }

        // §1-NOTIF-ARCHIVE: Email-уведомления — частота и категории из архива.
        // #SETTINGS-FIX (P2-5, аудит настроек ❌2): раньше — локальный radio (emailNotifyFreq),
        // сохранявшийся в никуда. Теперь — честный серверный контур:
        // settingsGeneral.getNotifySettings(page="email") (VKA:14566, page-параметр сверен)
        // + запись через settingsGeneral.toggleNotify/setNotifySettings (тот же BFF-контур,
        // что и в NotificationSettingsScreen). Локальный pref emailNotifyFreq больше не читается.
        item { SectionHeader("Уведомления на почту") }
        item {
            EmailNotifyCard(app = app)
        }

        // ────────────────────────────────────────────────────────────────────
        // §42 #PUSH-NOTIFICATIONS: локальные push-уведомления PinoK.
        // ────────────────────────────────────────────────────────────────────
        // В отличие от sn_* toggles (server-side, управляют что VK шлёт через FCM),
        // эти — client-side: управляет показывает ли PinoK system notification
        // когда NotificationsPoller находит новые элементы в notifications.getRedesign.
        //
        // Архитектура: LongPoll code 114 → triggerImmediatePoll → getRedesign →
        // diff → system notification (per-category channel). Тап → deep-link →
        // Screen (PostDetail / VideoPlayer / UserProfile / Community / InternalBrowser).
        item { SectionHeader("Push-уведомления (лайки, комментарии, ответы)") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "PinoK показывает системные уведомления для лайков, " +
                            "комментариев, репостов, ответов, подписок, упоминаний, " +
                            "подарков и записей на стене. Тап по уведомлению " +
                            "открывает место события (пост, видео, профиль).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Канал уведомлений: «Push-уведомления ВК» в системных " +
                            "настройках Android. LongPoll code 114 даёт near-real-time " +
                            "доставку без FCM. Fallback-интервал опроса ниже.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // #PUSH-CHECK (2026-12-19): карточка «Диагностика push-уведомлений» —
        // статусы конвейера (permission/POST_NOTIFICATIONS/каналы/heads-up/Doze),
        // тест-уведомление (канал messages, tag push_test), обновление статусов
        // и deep-link в системные настройки при отказе в разрешении.
        item {
            PushDiagnosticsCard(
                pushHealth = pushHealth,
                onRefresh = { refreshHealth() },
                onTest = {
                    PushHealthChecker.sendTestNotification(context)
                    refreshHealth()
                },
            )
        }
        item {
            ToggleRow(
                title = "Включить push-уведомления",
                subtitle = "Глобальный переключатель. Отключает все push-уведомления PinoK.",
                checked = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushEnabled(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Лайки",
                subtitle = "Лайки ваших постов, комментариев, фото и видео",
                checked = s.pushLikes,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushLikes(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Комментарии",
                subtitle = "Новые комментарии к вашим записям",
                checked = s.pushComments,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushComments(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Ответы",
                subtitle = "Ответы на ваши комментарии",
                checked = s.pushReplies,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushReplies(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Новые подписчики",
                subtitle = "Новые подписчики и принятые заявки в друзья",
                checked = s.pushFollows,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushFollows(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Упоминания",
                subtitle = "Упоминания вас в постах и комментариях",
                checked = s.pushMentions,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushMentions(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Репосты",
                subtitle = "Кто поделился вашими записями",
                checked = s.pushReposts,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushReposts(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Записи на стене",
                subtitle = "Новые записи на вашей стене",
                checked = s.pushWall,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushWall(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Подарки",
                subtitle = "Полученные подарки",
                checked = s.pushGifts,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushGifts(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Прочее",
                subtitle = "Приглашения в группы, приложения и т.д.",
                checked = s.pushOther,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushOther(v) } },
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Интервал опроса (fallback): ${s.pushPollingIntervalSec}с",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Если LongPoll недоступен или code 114 не пришёл, PinoK " +
                            "опрашивает notifications.getRedesign каждые N секунд. " +
                            "Меньше = быстрее, но больше расход батареи.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(60, 120, 180, 300).forEach { sec ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushPollingIntervalSec == sec,
                                onClick = { scope.launch { app.prefs.setPushPollingIntervalSec(sec) } },
                                label = { Text("${sec}с") },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                }
            }
        }

        // ── §42.3 #PUSH-SOURCE-FILTER: фильтр по источнику ─────────────
        item { SectionHeader("Источник уведомлений (от кого)") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Фильтр по источнику: показывать уведомления только от " +
                            "сообществ или только от пользователей.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            ToggleRow(
                title = "От сообществ",
                subtitle = "Уведомления где владелец контента — сообщество (посты групп, фото групп, ...)",
                checked = s.pushFromCommunities,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushFromCommunities(v) } },
            )
        }
        item {
            ToggleRow(
                title = "От пользователей (друзей)",
                subtitle = "Уведомления где владелец контента — пользователь (посты на стене, фото, ...)",
                checked = s.pushFromUsers,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushFromUsers(v) } },
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Подробные фильтры по типу события (лайки, комментарии, " +
                            "репосты, ответы, упоминания, подарки, посты на стене, " +
                            "новые подписчики) — в секции «Push-уведомления» выше " +
                            "(pushLikes, pushComments, ...).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Дополнительно: настройки sn_* ниже (sn_likes, sn_reposts, " +
                            "sn_wall_posts, sn_groups, ...) теперь применяются " +
                            "client-side — они фильтруют уведомления PinoK " +
                            "напрямую, а не только FCM-push VK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    )
                }
            }
        }

        // ── §42.2 #PUSH-ENHANCED: группировка ──────────────────────────
        item { SectionHeader("Группировка уведомлений") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Режим группировки: ${groupingLabel(s.pushGroupingMode)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "«Выкл» (рекомендуется) — каждое уведомление отдельной " +
                            "карточкой, можно напрямую тапнуть на конкретный пост/фото/видео.\n" +
                            "Группировка сворачивает N уведомлений в стопку «N новых». " +
                            "Внимание: тап по свёрнутой стопке открывает общий список " +
                            "уведомлений — чтобы открыть конкретный элемент, разверните " +
                            "стопку жестом (см. ниже) и тапните по нужной карточке.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // §42.6 #PUSH-GROUP-EXPAND-HINT: пошаговая инструкция жеста
                    // pinch-out (разведение двумя пальцами). Жест не очевидный —
                    // без подсказки юзер разворачивает группу и видит «один пост»
                    // (InboxStyle-сводку) вместо списка отдельных тапаемых карточек.
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Как развернуть группу (pinch-out)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Когда уведомления свернуты в стопку «N новых», " +
                                    "развернуть её в список отдельных карточек можно " +
                                    "жестом pinch-out (разведение двумя пальцами):\n\n" +
                                    "1. Откройте шторку уведомлений Android (свайп вниз сверху).\n" +
                                    "2. Найдите свернутую стопку «N новых».\n" +
                                    "3. Положите ДВА пальца одновременно на карточку стопки.\n" +
                                    "4. Разведите пальцы в стороны — как при Zoom (увеличении).\n" +
                                    "5. Стопка развернётся в список отдельных уведомлений.\n" +
                                    "6. Тапните по нужному — откроется конкретный пост, " +
                                    "фото или видео по прямой ссылке.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Не получается развернуть? Некоторые оболочки " +
                                    "(MIUI, One UI, EMUI, старые Android) не поддерживают " +
                                    "жест pinch-out для уведомлений. Тогда выберите «Выкл» " +
                                    "— каждое уведомление будет отдельной карточкой, " +
                                    "и разворачивать ничего не нужно.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "none" to "Выкл",
                            "category" to "По типу",
                            "community" to "По сообществу",
                            "user" to "По человеку",
                        ).forEach { (mode, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushGroupingMode == mode,
                                onClick = { scope.launch { app.prefs.setPushGroupingMode(mode) } },
                                label = { Text(label) },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Порог сворачивания: ${s.pushGroupThreshold}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "При N и более уведомлений в группе — показывается " +
                            "сворачиваемый summary. Меньше = агрессивнее сворачивание.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1, 2, 3, 5, 10).forEach { thr ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushGroupThreshold == thr,
                                onClick = { scope.launch { app.prefs.setPushGroupThreshold(thr) } },
                                label = { Text("$thr") },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                }
            }
        }

        // ── §42.2 #PUSH-ENHANCED: приватность превью ───────────────────
        item { SectionHeader("Приватность и превью") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Содержимое уведомления: ${previewModeLabel(s.pushPreviewMode)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "«Полное» — отправитель + текст. «Только отправитель» — " +
                            "имя без текста (приватность). «Скрыто» — только " +
                            "«Новое уведомление».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "full" to "Полное",
                            "sender_only" to "Отправитель",
                            "hidden" to "Скрыто",
                        ).forEach { (mode, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushPreviewMode == mode,
                                onClick = { scope.launch { app.prefs.setPushPreviewMode(mode) } },
                                label = { Text(label) },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Длина превью текста: ${if (s.pushPreviewLength == 0) "выкл" else "${s.pushPreviewLength} симв."}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0, 40, 80, 160).forEach { len ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushPreviewLength == len,
                                onClick = { scope.launch { app.prefs.setPushPreviewLength(len) } },
                                label = { Text(if (len == 0) "выкл" else "$len") },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                }
            }
        }
        item {
            ToggleRow(
                title = "Показывать аватар отправителя",
                subtitle = "Large icon с фото профиля (загружается из VK)",
                checked = s.pushShowAvatar,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushShowAvatar(v) } },
            )
        }
        item {
            ToggleRow(
                title = "BigPicture для фото",
                subtitle = "Превью фото в уведомлении (like_photo, comment_photo)",
                checked = s.pushShowBigPicture,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushShowBigPicture(v) } },
            )
        }

        // ── Fix #390 #NOTIFY-MODES: режимы уведомлений ─────────────────────
        // РАНЬШЕ: все уведомления показывались всегда (звук/вибрация общие).
        // Теперь 4 режима: 0=только Сообщения, 1=Сообщения+Сообщества (default,
        // прежнее поведение), 2=только Сообщества, 3=Тихий (Сообщения без звука/
        // вибрации). Секция стоит ПЕРЕД «Отображение и звук»: режим определяет,
        // к КАКИМ уведомлениям применяются тумблеры ниже. Тот же список опций —
        // в закреплённой кнопке правой панели ленты (FeedRightPanel).
        item { SectionHeader("Режимы уведомлений") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Fix #390: локальный список опций (без file-level символов —
                    // SettingsScreen правится параллельно). Triple(mode, title, description).
                    val notifyModeOptions = listOf(
                        Triple(
                            SovaPrefs.NOTIFY_MODE_MESSAGES_ONLY,
                            "Уведомления Сообщений",
                            "Всплывающие только от Сообщений — звук и вибрация только от них",
                        ),
                        Triple(
                            SovaPrefs.NOTIFY_MODE_ALL,
                            "Уведомления Сообщений и Сообществ",
                            "Всплывающие от Сообщений и от Сообществ",
                        ),
                        Triple(
                            SovaPrefs.NOTIFY_MODE_COMMUNITIES_ONLY,
                            "Уведомления Сообществ",
                            "Всплывающие только от Сообществ",
                        ),
                        Triple(
                            SovaPrefs.NOTIFY_MODE_SILENT,
                            "Тихий режим",
                            "Всплывающие только от Сообщений, но без звука и вибрации",
                        ),
                    )
                    notifyModeOptions.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    // Fix #390 #NOTIFY-MODES: тап по строке = выбор режима
                                    // (RadioButton onClick дублирует действие — доступны оба пути).
                                    scope.launch { app.prefs.setNotifyMode(option.first) }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = s.notifyMode == option.first,
                                onClick = { scope.launch { app.prefs.setNotifyMode(option.first) } },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    option.second,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    option.third,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    // Fix #390: пояснение активного режима (скрытие/тишина — как у юзера).
                    val modeHint = when (s.notifyMode) {
                        SovaPrefs.NOTIFY_MODE_MESSAGES_ONLY ->
                            "Остальные уведомления скрыты: всплывающие только от Сообщений."
                        SovaPrefs.NOTIFY_MODE_COMMUNITIES_ONLY ->
                            "Остальные уведомления скрыты: всплывающие только от Сообществ."
                        SovaPrefs.NOTIFY_MODE_SILENT ->
                            "Уведомления сообществ скрыты, сообщения — беззвучно."
                        else ->
                            "Всплывающие от Сообщений и от Сообществ (как раньше)."
                    }
                    Text(
                        modeHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // #MSG-PRIORITY: тумблер высокого приоритета личных сообщений (обход DND).
        // Виден всегда — влияет на DM в режимах 0/1 (Сообщения / Все). В Тихом режиме
        // (mode 3) флаг не переопределяет беззвучный выбор юзера.
        item {
            ToggleRow(
                title = "Сообщения: высокий приоритет",
                subtitle = "Обход режима «Не беспокоить» — личные сообщения всегда со звуком и всплывающим баннером",
                checked = s.messagesHighPriority,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setMessagesHighPriority(v) } },
            )
        }
        // Fix #390 #NOTIFY-MODES: звук/вибрация ОТ СООБЩЕСТ — видны только в режимах,
        // где сообщества показываются (1 ALL и 2 COMMUNITIES_ONLY). В режимах 0/3
        // сообщества скрыты целиком — настройки звука для них бессмысленны.
        if (s.notifyMode == SovaPrefs.NOTIFY_MODE_ALL ||
            s.notifyMode == SovaPrefs.NOTIFY_MODE_COMMUNITIES_ONLY
        ) {
            item {
                ToggleRow(
                    title = "Звук от сообществ",
                    subtitle = "Звук всплывающих уведомлений от сообществ (новостных и каналов)",
                    checked = s.notifyCommunitiesSound,
                    enabled = s.pushEnabled,
                    onToggle = { v -> scope.launch { app.prefs.setNotifyCommunitiesSound(v) } },
                )
            }
            item {
                ToggleRow(
                    title = "Вибрация от сообществ",
                    subtitle = "Вибрация всплывающих уведомлений от сообществ",
                    checked = s.notifyCommunitiesVibration,
                    enabled = s.pushEnabled,
                    onToggle = { v -> scope.launch { app.prefs.setNotifyCommunitiesVibration(v) } },
                )
            }
        }

        // ── §42.2 #PUSH-ENHANCED: отображение ──────────────────────────
        item { SectionHeader("Отображение и звук") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Авто-скрытие: ${autoDismissLabel(s.pushAutoDismissMs)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Уведомление исчезает из шторки через N. «Никогда» — " +
                            "висит до ручного смахивания.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0L, 10000L, 30000L, 60000L, 1800000L).forEach { ms ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushAutoDismissMs == ms,
                                onClick = { scope.launch { app.prefs.setPushAutoDismissMs(ms) } },
                                label = { Text(autoDismissLabel(ms)) },
                                enabled = s.pushEnabled,
                            )
                        }
                    }
                }
            }
        }
        item {
            ToggleRow(
                title = "Звук уведомления",
                subtitle = "Если выключено — silent channel (без звука и heads-up)",
                checked = s.pushSoundEnabled,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushSoundEnabled(v) } },
            )
        }
        item {
            ToggleRow(
                title = "Вибрация",
                subtitle = "Вибрация при показе уведомления",
                checked = s.pushVibrationEnabled,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushVibrationEnabled(v) } },
            )
        }
        // #COMMUNITY-POSTS: настраиваемая «свободная палитра» для цвета уведомлений
        // сообществ (отличен от VK-blue сообщений). Открывает диалог с сеткой
        // предзаданных цветов + вводом hex (#RRGGBB).
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (s.pushEnabled) Modifier.clickable { showCommunityColorDialog = true }
                        else Modifier,
                    ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Цвет уведомлений сообществ",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (s.pushEnabled) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Цвет тона уведомлений о новых постах сообществ (отдельный от синего сообщений)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Текущий выбранный цвет как цветная точка.
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                color = if (s.communityPostColor != 0) Color(argbOf(s.communityPostColor))
                                        else Color(argbOf(0x9E9E9E)),
                                shape = CircleShape,
                            )
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                }
            }
        }
        item {
            ToggleRow(
                title = "Кнопка «Прочитать»",
                subtitle = "Кнопка в уведомлении: помечает прочитанным на сервере и убирает из шторки",
                checked = s.pushActionButtons,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushActionButtons(v) } },
            )
        }
        // §46 #REMOTE-INPUT: кнопка «Ответить» с прямым вводом из шторки.
        item {
            ToggleRow(
                title = "Кнопка «Ответить» (из шторки)",
                subtitle = "Прямой ответ на комментарий/пост из уведомления — без открытия приложения. " +
                    "Появляется для комментариев, ответов, упоминаний и постов на стене",
                checked = s.pushReplyButton,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushReplyButton(v) } },
            )
        }

        // ── §42.2 #PUSH-ENHANCED: режим «не беспокоить» ────────────────
        item { SectionHeader("Не беспокоить (quiet hours)") }
        item {
            ToggleRow(
                title = "Включить quiet hours",
                subtitle = "Не показывать push-уведомления в заданное окно времени",
                checked = s.pushQuietHoursEnabled,
                enabled = s.pushEnabled,
                onToggle = { v -> scope.launch { app.prefs.setPushQuietHoursEnabled(v) } },
            )
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Окно тишины: ${minutesToTime(s.pushQuietHoursStart)} – ${minutesToTime(s.pushQuietHoursEnd)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (s.pushEnabled && s.pushQuietHoursEnabled)
                                    MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Поддерживает переход через полночь (например 22:00→08:00). " +
                            "Выберите начало и конец окна.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Начало:", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    ) {
                        // Пресеты по 2 часа + полуночь.
                        listOf(0, 480, 600, 720, 840, 960, 1080, 1200, 1320, 1380).forEach { min ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushQuietHoursStart == min,
                                onClick = { scope.launch { app.prefs.setPushQuietHoursStart(min) } },
                                label = { Text(minutesToTime(min)) },
                                enabled = s.pushEnabled && s.pushQuietHoursEnabled,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Конец:", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0, 360, 420, 480, 600, 720, 840, 960, 1080, 1200).forEach { min ->
                            androidx.compose.material3.FilterChip(
                                selected = s.pushQuietHoursEnd == min,
                                onClick = { scope.launch { app.prefs.setPushQuietHoursEnd(min) } },
                                label = { Text(minutesToTime(min)) },
                                enabled = s.pushEnabled && s.pushQuietHoursEnabled,
                            )
                        }
                    }
                }
            }
        }

        item { SectionHeader("Полные настройки уведомлений") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth()
                    .androidx_clickable { onOpenNotificationSettings() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Открыть настройки уведомлений",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        )
                        Text(
                            "Звуки, сообщества, приложения, фильтр мата",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        // §PROFILE-P4 (инвентарь §1.6): чёрный список — самостоятельный экран
        // BlacklistScreen (перенесён из NotificationSettingsScreen).
        item {
            Card(
                modifier = Modifier.fillMaxWidth()
                    .androidx_clickable { onOpenBlacklist() },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Чёрный список",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        )
                        Text(
                            "Заблокированные; добавление по ссылке или короткому имени",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // #COMMUNITY-POSTS: диалог выбора цвета уведомлений сообществ (свободная
    // палитра: сетка предзаданных цветов + ввод hex #RRGGBB). Окно НАРУЖЕ
    // LazyColumn (паттерн #PIN-DIALOG-OVERLAY), состояние — showCommunityColorDialog.
    if (showCommunityColorDialog) {
        CommunityPostColorDialog(
            currentColor = s.communityPostColor,
            onDismiss = { showCommunityColorDialog = false },
            onConfirm = { c ->
                scope.launch { app.prefs.setCommunityPostColor(c) }
                showCommunityColorDialog = false
            },
        )
    }
}

/**
 * #PUSH-CHECK (2026-12-19): карточка «Диагностика push-уведомлений» во вкладке
 * «Уведомления». Рисует статусы PushHealthChecker.collect() (разрешение на
 * уведомления, POST_NOTIFICATIONS, каналы messages/vk_security_alerts +
 * заблокированные IMPORTANCE_NONE, полноэкранный показ API 34+, Doze), кнопки
 * «Отправить тестовое уведомление» (канал "messages", tag "push_test") и
 * «Обновить», а при отказе в разрешении — deep-link в системные настройки
 * уведомлений приложения (паттерн Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
 * + EXTRA_APP_PACKAGE + FLAG_ACTIVITY_NEW_TASK с try/catch — как в footer
 * «Тонкая настройка в системе» этой же вкладки). До первого collect() список
 * пуст — карточка целиком не рисуется. Канонический стиль строки:
 * Card → Row(16.dp, CenterVertically) → Icon(primary) → Spacer(16.dp) →
 * Column(title bodyLarge Medium / subtitle bodySmall onSurfaceVariant).
 */
@Composable
private fun PushDiagnosticsCard(
    pushHealth: List<PushHealthItem>,
    onRefresh: () -> Unit,
    onTest: () -> Unit,
) {
    if (pushHealth.isEmpty()) return

    SectionHeader("Диагностика push-уведомлений")

    pushHealth.forEach { item ->
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (item.ok) Icons.Default.CheckCircle
                                  else Icons.Default.Error,
                    contentDescription = null,
                    tint = if (item.ok) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = item.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Тест-уведомление: PushHealthChecker.sendTestNotification (гейт внутри —
    // без разрешения молча выходит); onTest затем перечитывает статусы.
    Card(modifier = Modifier.fillMaxWidth().clickable { onTest() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = "Отправить тестовое уведомление",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    // Пересборка статусов (после изменения настроек системы или тест-уведомления).
    Card(modifier = Modifier.fillMaxWidth().clickable { onRefresh() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = "Обновить",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    // Отказ в разрешении на уведомления → deep-link в системные настройки
    // уведомлений приложения (тот же паттерн, что в footer вкладки выше).
    if (pushHealth.any { !it.ok && it.title == "Разрешение на уведомления" }) {
        val ctx = LocalContext.current
        Card(modifier = Modifier.fillMaxWidth().clickable {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "Открыть настройки уведомлений системы",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    // #BATTERY-EXEMPT (2026-12-19): кнопки-исключения энергосбережения. Каждая видна,
    // когда соответствующий пункт диагностики not-ok; после возврата из системного
    // экрана (ON_RESUME) статусы пересобираются через onRefresh().
    var pendingBatteryRefresh by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingBatteryRefresh) {
                pendingBatteryRefresh = false
                onRefresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // (a) Исключить из оптимизации батареи (Doze) — ACTION_REQUEST_IGNORE_BATTERY_
    // OPTIMIZATIONS (паттерн MainActivity #DOZE-RELIABILITY), fallback — системный
    // список оптимизации батареи.
    if (pushHealth.any { !it.ok && it.title == "Исключение из энергосбережения (Doze)" }) {
        val ctx = LocalContext.current
        Card(modifier = Modifier.fillMaxWidth().clickable {
            try {
                ctx.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + ctx.packageName),
                    )
                )
            } catch (e: Exception) {
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    )
                } catch (e2: Exception) {
                    AppLog.w("SettingsScreen", "battery exemption intent failed: " + e2.message)
                }
            }
            pendingBatteryRefresh = true
        }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.BatteryAlert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "Исключить из оптимизации батареи",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    // (b) Не приостанавливать работу в неактивный период — экран управления
    // auto-revoke (hibernation) через IntentCompat; fallback — страница приложения
    // в системных настройках (App info).
    if (pushHealth.any {
            !it.ok && it.title == "Приостановка в неактивный период (hibernation)" &&
                it.detail != "Не поддерживается устройством"
        }
    ) {
        val ctx = LocalContext.current
        Card(modifier = Modifier.fillMaxWidth().clickable {
            try {
                ctx.startActivity(
                    IntentCompat.createManageUnusedAppRestrictionsIntent(ctx, ctx.packageName)
                )
            } catch (_: Exception) {
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:" + ctx.packageName))
                    )
                } catch (e2: Exception) {
                    AppLog.w("SettingsScreen", "unused app restrictions intent failed: " + e2.message)
                }
            }
            pendingBatteryRefresh = true
        }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PauseCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "Не приостанавливать работу в неактивный период",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    // (c) Разрешить точные будильники — экран разрешения SCHEDULE_EXACT_ALARM (API 31+).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        pushHealth.any { !it.ok && it.title == "Точные будильники" }
    ) {
        val ctx = LocalContext.current
        Card(modifier = Modifier.fillMaxWidth().clickable {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:" + ctx.packageName))
                )
            } catch (e: Exception) {
                AppLog.w("SettingsScreen", "exact alarm intent failed: " + e.message)
            }
            pendingBatteryRefresh = true
        }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = "Разрешить точные будильники",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * #COMMUNITY-POSTS: диалог «свободной палитры» для цвета уведомлений сообществ.
 *
 * Без внешних библиотек: сетка предзаданных цветов (24) + точное битовое hex-поле
 * (#RRGGBB) с валидацией. Все цвета — opaque ARGB (альфа фиксирована 0xFF). Выбор
 * пресета сразу обновляет hex-поле; ввод hex некорректного значения подсвечивает
 * поле ошибкой и не применяется, пока не станет валидным.
 */
@Composable
private fun CommunityPostColorDialog(
    currentColor: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    // Пресеты: 4 ряда × 6 цветов. Первый — «системный» серый дефолт #9E9E9E.
    val presets = listOf(
        0x9E9E9E, 0x757575, 0x616161, 0x424242, 0x37474F, 0x000000,
        0xF44336, 0xE91E63, 0x9C27B0, 0x673AB7, 0x3F51B5, 0x2196F3,
        0x03A9F4, 0x00BCD4, 0x009688, 0x4CAF50, 0x8BC34A, 0xFFEB3B,
        0xFFC107, 0xFF9800, 0xFF5722, 0x795548, 0x4A76A8, 0xFFFFFF,
    )

    var selected by remember(currentColor) { androidx.compose.runtime.mutableStateOf(currentColor) }
    var hexText by remember(currentColor) { androidx.compose.runtime.mutableStateOf(toHexNoPrefix(currentColor)) }
    var hexError by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }

    fun parseHex(hex: String): Int? {
        var s = hex.trim()
        if (s.startsWith("#")) s = s.drop(1)
        if (s.startsWith("0x", ignoreCase = true)) s = s.drop(2)
        if (s.length != 6 && s.length != 8) return null
        val v = s.toLongOrNull(16) ?: return null
        return if (s.length == 6) (0xFF000000.toInt() or v.toInt()) else v.toInt()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Цвет уведомлений сообществ") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Выберите цвет тона уведомлений о новых постах сообществ. " +
                        "Сообщения из диалогов остаются VK-синими (не меняются).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Сетка предзаданных цветов: 4 ряда по 6.
                presets.chunked(6).forEach { rowColors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowColors.forEach { c ->
                            val isSel = c == selected
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(color = Color(argbOf(c)), shape = CircleShape)
                                    .border(
                                        width = if (isSel) 3.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        selected = c
                                        hexText = toHexNoPrefix(c)
                                        hexError = null
                                    },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        hexText = raw
                        val parsed = parseHex(raw)
                        if (parsed != null) {
                            hexError = null
                            selected = parsed
                        } else {
                            hexError = "Некорректный hex (пример: #4A76A8)"
                        }
                    },
                    label = { Text("Hex (#RRGGBB)") },
                    singleLine = true,
                    isError = hexError != null,
                    supportingText = { hexError?.let { Text(it, color = MaterialTheme.colorScheme.error) } },
                    modifier = Modifier.fillMaxWidth(),
                )

                // Предпросмотр выбранного цвета.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(color = Color(argbOf(selected)), shape = CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Text(
                        "#${toHexNoPrefix(selected)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = (parseHex(hexText) != null),
                onClick = { onConfirm(parseHex(hexText) ?: selected) },
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

/** #COMMUNITY-POSTS: int ARGB → строка "RRGGBB" (6 hex без префикса и без альфы). */
private fun toHexNoPrefix(argb: Int): String {
    return String.format(java.util.Locale.US, "%06X", (argb and 0xFFFFFF))
}

/**
 * #COMMUNITY-POSTS: нормализует int до opaque ARGB для [Color] (Compose ожидает
 * байт альфы в старшем разряде; значения вида 0x9E9E9E/0xF44336 без 0xFF дали бы
 * alpha=0 → прозрачный цвет). Если альфа-байт отсутствует (==0) — подставляем 0xFF.
 */
private fun argbOf(value: Int): Int {
    return if (((value ushr 24) and 0xFF) == 0) (value and 0xFFFFFF) or 0xFF000000.toInt() else value
}

/** Вспомогательный Modifier-мост для clickable без отдельного import-блока. */
private fun Modifier.androidx_clickable(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))

/**
 * §1-NOTIF-ARCHIVE: Карточка «Уведомления на почту» (серверная, BFF).
 *
 * #SETTINGS-FIX (P2-5, аудит настроек ❌2): раньше карточка держала ЛОКАЛЬНЫЙ radio
 * (emailNotifyFreq в SovaPrefs), который никто не читал («сохранение в никуда»).
 * Теперь — честный серверный контур:
 *  - чтение: settingsGeneral.getNotifySettings(page="email") — page-параметр VKA:14566
 *    сверен (KDoc: «other known values: account, privacy, content» — email — допустимое
 *    значение BFF-страницы; при отсутствии/непарсимости ответа VKA вернёт null — показываем
 *    честное сообщение, без выдуманных данных, no-stub);
 *  - запись: settingsGeneral.toggleNotify/setNotifySettings — тот же BFF-контур, что и
 *    у 50 sn_*-тогглов вкладки (оптимистично, откат при ошибке + тост);
 *  - параметры без опций/кнопки/предупреждения — read-only (см. EmailParamRow).
 *
 * P3.1 (2026-10-22): локальный pref emailNotifyFreq полностью удалён из SovaPrefs
 * (field + key + setter) — DEAD STORE очищен. EmailNotifyCard работает только с BFF.
 */
@Composable
private fun EmailNotifyCard(app: SovaApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var sections by remember { mutableStateOf<List<BffSettingsSection>>(emptyList()) }
    // Ключ перезагрузки для честной кнопки «Повторить» (инкремент перезапускает LaunchedEffect).
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
        loading = true
        error = null
        val secs = try {
            app.apiClient.settingsGeneralGetNotifySettings(page = "email")
        } catch (e: Exception) {
            AppLog.w("SettingsScreen", "email notify settings load failed: ${e.message}")
            null
        }
        loading = false
        if (secs == null) {
            error = "Сервер не отдал настроек (BFF page=email недоступен или нет сети). " +
                "Настройки email-уведомлений недоступны."
        } else {
            sections = secs
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Уведомления по электронной почте",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Серверные настройки: как часто ВКонтакте присылает уведомления на почту",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            // #NULL-EXPLICIT: захват var-делегата error в локальный val — smart-cast
            // делегированного свойства невозможен (прецедент NotificationSettingsScreen:177).
            val loadError = error
            when {
                loading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                }
                loadError != null -> {
                    Text(
                        loadError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { refreshKey++ }) {
                        Text("Повторить")
                    }
                }
                sections.isEmpty() -> {
                    Text(
                        "Сервер не вернул ни одной секции для page=email — настроек email " +
                            "у аккаунта нет (честный пустой ответ, nothing to render).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    sections.forEach { section ->
                        val sTitle = section.title
                        if (!sTitle.isNullOrBlank()) {
                            Text(
                                sTitle,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        section.params.forEach { param ->
                            EmailParamRow(
                                param = param,
                                onToggle = { p, newValue ->
                                    val prevSections = sections
                                    sections = sections.map { sec ->
                                        sec.copy(params = sec.params.map { pp ->
                                            if (pp.key == p.key) pp.copy(isChecked = newValue) else pp
                                        })
                                    }
                                    scope.launch {
                                        val ok = app.apiClient.settingsGeneralToggleNotify(p.key, newValue)
                                        if (!ok) {
                                            sections = prevSections
                                            android.widget.Toast.makeText(
                                                context,
                                                "Не удалось изменить",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                                onSelect = { p, value ->
                                    val prevSections = sections
                                    sections = sections.map { sec ->
                                        sec.copy(params = sec.params.map { pp ->
                                            if (pp.key == p.key) pp.copy(value = value) else pp
                                        })
                                    }
                                    scope.launch {
                                        val ok = app.apiClient.settingsGeneralSetNotifySettings(p.key, value)
                                        if (!ok) {
                                            sections = prevSections
                                            android.widget.Toast.makeText(
                                                context,
                                                "Не удалось изменить",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * #SETTINGS-FIX (P2-5): минимальный честный рендер одного BFF-параметра email-страницы.
 * Зеркало приватного ParamRow из NotificationSettingsScreen (выносить в общий файл —
 * вне зоны волны; дублирование сознательное и задокументировано).
 *  - toggle/custom_toggle → Switch + settingsGeneralToggleNotify (запись работает);
 *  - select/radio С ОПЦИЯМИ → dropdown + settingsGeneralSetNotifySettings;
 *  - select/radio БЕЗ опций, button, warning, неизвестные типы → read-only значение
 *    (no-stub: пустой dropdown не открываем, действия не имитируем — см. аудит ⚠️5/§5.5);
 *  - тач-таргеты ≥ 44dp (defaultMinSize).
 */
@Composable
private fun EmailParamRow(
    param: SettingsParam,
    onToggle: (SettingsParam, Boolean) -> Unit,
    onSelect: (SettingsParam, String) -> Unit,
) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    when (param.type) {
        "toggle", "custom_toggle" -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    param.title?.let { Text(it) }
                    param.description?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Switch(
                    checked = param.isChecked == true,
                    onCheckedChange = { onToggle(param, it) },
                )
            }
        }
        "select", "radio" -> {
            val canEdit = param.options.isNotEmpty()
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (canEdit) {
                                Modifier.clickable { dropdownExpanded = true }
                            } else {
                                Modifier // честный read-only: options нет — клик/dropdown не открываем
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        param.title?.let { Text(it) }
                        param.description?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        val selectedLabel = param.options.firstOrNull { it.value == param.value }?.label
                            ?: param.value ?: "—"
                        Text(
                            selectedLabel,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (canEdit) {
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Выбрать")
                    }
                }
                if (canEdit) {
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        param.options.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                onClick = {
                                    dropdownExpanded = false
                                    onSelect(param, opt.value)
                                },
                            )
                        }
                    }
                }
            }
        }
        else -> {
            // button/warning/прочее — read-only отображение (per-key action-методов
            // для email-страницы в BFF-бандлах нет — честный отказ, аудит §5.5).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    param.title?.let { Text(it) }
                    param.description?.let { it1 ->
                        Text(
                            it1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                param.value?.let { v ->
                    Text(
                        v,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────
// §42.2 #PUSH-ENHANCED: helper-функции для лейблов настроек push.
// ──────────────────────────────────────────────────────────────────────

/** Человекочитаемый лейбл для режима группировки. */
private fun groupingLabel(mode: String): String = when (mode) {
    "none" -> "выключена"
    "category" -> "по типу (лайки/комментарии/...)"
    "community" -> "по сообществу"
    "user" -> "по человеку"
    else -> mode
}

/** Человекочитаемый лейбл для режима превью. */
private fun previewModeLabel(mode: String): String = when (mode) {
    "full" -> "полное (отправитель + текст)"
    "sender_only" -> "только отправитель"
    "hidden" -> "скрыто"
    else -> mode
}

/** Человекочитаемый лейбл для авто-скрытия. */
private fun autoDismissLabel(ms: Long): String = when (ms) {
    0L -> "никогда"
    10000L -> "10 сек"
    30000L -> "30 сек"
    60000L -> "1 мин"
    1800000L -> "30 мин"
    else -> "${ms / 1000} сек"
}

/** Конвертация минут от полуночи в HH:MM. */
private fun minutesToTime(min: Int): String {
    val h = (min / 60) % 24
    val m = min % 60
    return "%02d:%02d".format(h, m)
}

/** Человекочитаемый лейбл для задержки показа. */
private fun delayMsLabel(ms: Long): String = when (ms) {
    0L -> "сразу"
    500L -> "0.5 сек"
    1000L -> "1 сек"
    3000L -> "3 сек"
    5000L -> "5 сек"
    else -> "${ms / 1000} сек"
}

// #SETTINGS-FIX: диалог задания PIN-кода при включении блокировки.
// Fix #380 #LOCKER-MANAGE: используется и для смены уже установленного PIN
// (SecurityTab «Сменить PIN-код» — после верного текущего PIN, W31-b
// #PIN-CHANGE-VERIFY).
//
// Fix #381 #PIN-PAD-DIALOG: полный редизайн — IME-поля убраны, вместо них
// детерминированный PIN-пад (те же круглые клавиши, что на экране блокировки
// LockerActivity). Раньше это были два OutlinedTextField: при авто-переходе
// 0→1 (введена 4-я цифра) поле ввода заменялось полем подтверждения, и
// FocusRequester.requestFocus() (Fix #380 #PIN-DIALOG-FOCUS) гонялся с
// удалением прежнего поля из композиции — на части устройств фокус-запрос
// проигрывал, клавиатура печатала «в никуда», confirm оставался пустым,
// «Сохранить» отвечало «PIN-коды не совпадают» и всё сбрасывалось по кругу →
// у юзера «PIN не устанавливается». Клавиатура системы в диалоге больше не
// участвует вовсе: каждый тап гарантированно попадает в активное поле.
// Шаг (0=ввод, 1=подтверждение) теперь ВЫВОДИТСЯ из длины pin, а не хранится
// отдельным стейтом — рассинхрон «шаг уже 1, а pin ещё не 4 цифры» невозможен
// по построению.
@Composable
private fun PinSetupDialog(
    onDismiss: () -> Unit,
    onPinSet: (hash: String) -> Unit,
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val step = if (pin.length < 4) 0 else 1 // 0=ввод, 1=подтверждение (derived)
    val activeValue = if (step == 0) pin else confirm

    fun onKey(k: String) {
        if (k == "del") {
            error = null
            if (step == 0) {
                if (pin.isNotEmpty()) pin = pin.dropLast(1)
            } else {
                if (confirm.isNotEmpty()) confirm = confirm.dropLast(1)
            }
            return
        }
        // Цифра: не принимаем 5-ю — авто-проверка сработала на 4-й.
        if (activeValue.length >= 4) return
        if (step == 0) {
            pin = pin + k
        } else {
            confirm = confirm + k
            if (confirm.length == 4) {
                if (confirm == pin) {
                    onPinSet(re.pinok.locker.LockerActivity.hashPin(pin))
                } else {
                    error = "PIN-коды не совпадают — придумайте новый"
                    // Единый тактильный паттерн с ошибкой неверного PIN на
                    // экране блокировки (LockerActivity.vibrate).
                    re.pinok.locker.LockerActivity.vibrate(context)
                    pin = ""
                    confirm = ""
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // W31-b #PIN-ALWAYS-SETUP: «Задайте» вместо «Создайте» — диалог
        // открывается и при ПОВТОРНОМ включении (overwrite существующего PIN).
        title = { Text(if (step == 0) "Задайте PIN-код" else "Подтвердите PIN-код") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (step == 0) "4 цифры для блокировки приложения" else "Повторите PIN-код",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                // PIN dots — как на экране блокировки LockerActivity.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { i ->
                        val filled = i < activeValue.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }
                val err = error
                if (err != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                // Пад 3×4: 1-9 / del / 0. Клавиши 64dp — touch-таргет ≥48dp.
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "0", "")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    keys.chunked(3).forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            rowKeys.forEach { k ->
                                if (k.isEmpty()) {
                                    // Пустой placeholder — сохранить сетку 3×4.
                                    Box(modifier = Modifier.size(64.dp))
                                } else {
                                    PinPadKey(key = k, onClick = { onKey(k) })
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

/** Fix #381 #PIN-PAD-DIALOG: круглая клавиша PIN-пада (стиль KeyButton LockerActivity). */
@Composable
private fun PinPadKey(key: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (key == "del") {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Удалить")
        } else {
            Text(key, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
    }
}

// W31-b #PIN-VERIFY: переиспользуемый диалог ввода ТЕКУЩЕГО PIN-кода — один
// композабл на оба сценария (#PIN-DISABLE-VERIFY выключение и #PIN-CHANGE-VERIFY
// смена). Одна фаза ввода, авто-проверка на 4-й цифре — без IME и без кнопки
// «Подтвердить» (тот же детерминированный пад 3×4 волны 27, что у PinSetupDialog;
// lessons #PIN-PAD-DIALOG/#PIN-DIALOG-OVERLAY учтены: вызывается ТОЛЬКО на уровне
// SecurityTab, не внутри item{} LazyColumn).
//
// Хэш-сверка — ТОЙ ЖЕ функцией, которой экран блокировки хэширует ввод:
// re.pinok.locker.LockerActivity.hashPin (SHA-256, соль sova2-salt:) — единый
// источник алгоритма, локального дубля нет. storedHash передаётся из
// Snapshot.lockerPinHash — того же поля, что читает MainActivity при запуске
// LockerActivity.
//
// Неверный PIN: inline-ошибка «Неверный PIN-код» + LockerActivity.vibrate (единый
// тактильный паттерн с экраном блокировки), диалог ОСТАЁТСЯ открытым с пустым
// вводом — операция НЕ выполняется (локер остаётся включён / PIN не меняется).
// Консистентно для обоих сценариев.
@Composable
private fun PinVerifyDialog(
    storedHash: String,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun onKey(k: String) {
        if (k == "del") {
            error = null
            if (pin.isNotEmpty()) pin = pin.dropLast(1)
            return
        }
        // Цифра: не принимаем 5-ю — авто-проверка сработала на 4-й.
        if (pin.length >= 4) return
        pin = pin + k
        if (pin.length == 4) {
            val hash = re.pinok.locker.LockerActivity.hashPin(pin)
            if (hash == storedHash) {
                onVerified()
            } else {
                // #PIN (волна 31-f): крошка неверного ввода — операция НЕ
                // выполняется (диалог остаётся открытым, локер не меняется).
                AppLog.w("Settings", "#PIN verify failed: wrong PIN (dialog='$title')")
                error = "Неверный PIN-код"
                re.pinok.locker.LockerActivity.vibrate(context)
                pin = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                // PIN dots — как в PinSetupDialog и на экране блокировки.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { i ->
                        val filled = i < pin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }
                val err = error
                if (err != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                // Пад 3×4: 1-9 / del / 0. Клавиши 64dp — touch-таргет ≥48dp.
                val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "0", "")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    keys.chunked(3).forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            rowKeys.forEach { k ->
                                if (k.isEmpty()) {
                                    // Пустой placeholder — сохранить сетку 3×4.
                                    Box(modifier = Modifier.size(64.dp))
                                } else {
                                    PinPadKey(key = k, onClick = { onKey(k) })
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}
