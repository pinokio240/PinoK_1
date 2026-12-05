package re.pinok.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import re.pinok.auth.exchange.AuthDomainsConfig
import re.pinok.auth.exchange.SilentTokenExchanger
import re.pinok.util.AppLog

/**
 * #VKAUTH-V2 (2026-08-06): чистая реализация WebView-входа с нуля.
 *
 * Цели (по запросу пользователя — переписать с нуля):
 *  1. **Полный cookie capture** — снимаем ВСЕ 9 remix-ключей при onPageFinished
 *     для каждого URL (не только remixsid). Кормим silentRefreshViaRemixsid
 *     (Path 1.5) для удержания сессии при смене IP.
 *  2. **Чистый MVI** — Loading/Success/Error, без thrashing/recreate/retention.
 *     WebView грузит m.vk.ru один раз, polling remixsid, при найденном →
 *     submitOAuthToken со всеми cookies.
 *  3. **Primary CTA** — кнопка «Войти через VK» на Landing.
 *
 * Cookie capture: onPageFinished → CookieManager.getCookie(url) для каждого
 * посещённого VK-домена → парсим name=value → выбираем 9 нужных → storage.
 * Это покрывает случай, когда VK ставит cookies на разные домены
 * (.vk.ru, .login.vk.ru, vk.ru host-only) — снимаем со всех.
 *
 * Reuse из exchange-слоя (не дублируем):
 *  - SilentTokenExchanger.parseSilentToken / parseDirectAccessToken
 *  - AuthDomainsConfig.mobileWebUrl()
 *  - PendingAuthResult (SSO callback)
 */
private const val TAG = "VkAuthWebViewV2"

/**
 * #SSO-DEEPLINK-FIX: Chrome Mobile User-Agent БЕЗ WebView-маркера.
 *
 * `WebSettings.getDefaultUserAgent(ctx)` возвращает UA с маркером WebView
 * (`Version/4.0`), по которому VK ID SDK определяет среду WebView и НЕ
 * генерирует deep-link `intent://qr.vk.ru/ca?q=…` для запуска офиц. VK app
 * (кнопка «Войти через приложение»). В итоге страница id.vk.ru/auth грузится,
 * но VK app не открывается.
 *
 * Убираем `Version/4.0 ` (и возможный `; wv`) — получаем настоящий Chrome
 * Mobile UA (реальный Android-версии и модели устройства), на который VK ID
 * отвечает стандартным web-flow с генерацией intent:// deep-link.
 * Chrome UA безопасен для веб-страниц (см. OAuthWebViewActivity.CHROME_UA):
 * VKAndroidApp-UA наоборот ломает web-flow (error 3).
 */
private fun chromeMobileUserAgent(ctx: android.content.Context): String {
    val def = WebSettings.getDefaultUserAgent(ctx)
    val cleaned = def
        .replace("Version/4.0 ", "")
        .replace("; wv", ";")
    // #WEBVIEW-OUTDATED-FIX: если системный WebView старый (Chrome < 100) —
    // VK mobile блокирует вход («Your browser is out of date»).
    // Подставляем свежий Chrome Mobile UA, который VK ID принимает.
    val verMatch = Regex("Chrome/(\\d+)").find(cleaned)
    val chromeVer = verMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
    if (chromeVer < 100) {
        // #WEBVIEW-OUTDATED-FIX: свежий Chrome Mobile UA (тот же, что в OAuthWebViewActivity).
        return re.pinok.auth.OAuthWebViewActivity.CHROME_UA
    }
    return cleaned
}

// 9 remix-ключей для полного cookie-set (silentRefreshViaRemixsid, Path 1.5).
// Без них VK отвергает silent refresh после смены IP (§55 #SSO-FULL-COOKIE-SET).
private val SESSION_COOKIE_NAMES = setOf(
    "remixsid", "remixnsid", "httoken", "remixnttpid",
    "remixuacck", "remixuas", "remixdmgr", "remixmvk-fp",
    "p",  // persistent login (.login.vk.ru) — critical для cross-IP, опционален.
)

/**
 * Чистый экран WebView-авторизации.
 *
 * @param onTokenExchange вызывается когда remixsid найден в CookieManager.
 *   Параметры: (remixsid, sessionCookies) — sessionCookies содержит все 9
 *   найденных remix-ключей для submitOAuthToken.
 * @param onSilentTokenExchanged SSO callback (silent_token / direct access_token
 *   из shouldOverrideUrlLoading).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VkAuthWebViewScreenV2(
    isLoading: Boolean,
    onTokenExchange: (remixsid: String, SessionCookies, WebView) -> Unit,
    onBack: () -> Unit,
    onCancel: () -> Unit = {},
    onOfflineMode: () -> Unit = {},
    onSilentTokenExchanged: (accessToken: String, userId: Long) -> Unit = { _, _ -> },
    silentMode: Boolean = false,
    // Fix #370 #LOGOUT-WEBTOKEN-CLEAR: запуск после logout (AuthActivity передаёт
    // reason="logout" из EXTRA_AUTH_REASON). При ПЕРВОМ onPageFinished на хосте
    // m.vk.ru/m.vk.com удаляем ВСЕ ключи *:web_token:login:auth из localStorage
    // (WebTokenAuth.clearAllWebTokenKeysNow) — РОВНО ОДИН раз, до ввода логина,
    // чтобы валидный web_token предыдущего аккаунта не подобрался «молча» при
    // следующем логине, а свежий токен новой сессии не затрагивался.
    clearStoredWebTokenOnLoad: Boolean = false,
    // #VKID-ONLY (vk.id.md F-apply): стартовый URL WebView. По умолчанию —
    // VK ID entry (m.vk.ru/login?app_id=6287487), чтобы кнопка «Войти через VK»
    // авторизовала ТОЛЬКО через VK ID SDK (silent_token exchange). Caller может
    // передать AuthDomainsConfig.mobileWebUrl() для legacy root-загрузки.
    startUrl: String = AuthDomainsConfig.vkIdLoginUrl(),
    modifier: Modifier = Modifier,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var statusText by remember { mutableStateOf("Открываем VK…") }
    var loading by remember { mutableStateOf(true) }
    // P0-3 #AUTH-AUDIT: safety-net использует этот флаг вместо loading.
    // loading=true означает «страница грузится» (onPageStarted загрузил),
    // а pageStartedReceived — «onPageStarted ВООБЩЕ был». Если loading=true
    // но pageStartedReceived=true — всё ок, страница грузится. Если loading=true
    // и pageStartedReceived=false через 6 сек — chromium starvation → reload.
    var pageStartedReceived by remember { mutableStateOf(false) }
    // #BLACKSCREEN-RENDERER (2026-09-24): webViewEpoch — инкремент пересоздаёт
    // AndroidView (key) когда chromium renderer мёртв; rendererFailed включает
    // оверлей с диагностикой вместо вечного чёрного экрана.
    var webViewEpoch by remember { mutableIntStateOf(0) }
    var rendererFailed by remember { mutableStateOf(false) }
    var isExchanging by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // #AUTH-TOAST-STATUS (2026-09-24): в silent-режиме экран невидим (stealth,
    // Fix #384) — статус авторизации показываем Toast'ом поверх MainActivity:
    // боковая панель и навигация остаются видимыми и кликабельными.
    fun authToast(text: String, long: Boolean = false) {
        if (!silentMode) return
        try {
            android.widget.Toast.makeText(
                context, text,
                if (long) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT,
            ).show()
        } catch (_: Exception) {}
    }

    // Флаг причины закрытия — для точного лога в onDispose.
    var userClosing by remember { mutableStateOf(false) }
    var authSucceeded by remember { mutableStateOf(false) }

    val handleClose: () -> Unit = {
        userClosing = true
        onBack()
    }
    val handleOffline: () -> Unit = {
        userClosing = true
        onOfflineMode()
    }

    // PendingAuthResult polling — SSO callback (silent_token из shouldOverrideUrlLoading).
    LaunchedEffect(Unit) {
        val startTime = System.currentTimeMillis()
        val timeoutMs = 120_000L
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val result = PendingAuthResult.consume()
            if (result != null) {
                val token = result.first
                val uid = result.second
                AppLog.i(TAG, "PendingAuthResult: token found (user_id=$uid)")
                authSucceeded = true
                onSilentTokenExchanged(token, uid)
                return@LaunchedEffect
            }
            delay(500L)
        }
        AppLog.d(TAG, "PendingAuthResult: timeout (120s)")
    }

    // Cookie polling — remixsid. При найденном → снимаем полный cookie-set
    // и вызываем onTokenExchange.
    //
    // P2-9 #AUTH-AUDIT: адаптивный интервал polling.
    // Первые 30 сек — 500мс (быстрый вход, обычно remixsid появляется за 2-10 сек
    // после ввода логина/пароля). После 30 сек — 2000мс (пользователь видимо
    // вводит 2FA код или QR-подтверждение, нет смысла будить CPU каждую секунду).
    // Уменьшает wakeup на Android Doze когда экран долго включён.
    DisposableEffect(Unit) {
        if (silentMode) authToast("Авторизация: проверяем сессию…")
        val pollJob = coroutineScope.launch(Dispatchers.Default) {
            val startTime = System.currentTimeMillis()
            val timeoutMs = if (silentMode) 30_000L else 300_000L
            val fastIntervalMs = 500L   // первые 30 сек
            val slowIntervalMs = 2000L  // после 30 сек
            val fastPhaseMs = 30_000L
            AppLog.i(TAG, "remixsid polling запущен (адаптивный: ${fastIntervalMs}мс → ${slowIntervalMs}мс после ${fastPhaseMs/1000}с)")

            while (isActive) {
                // #AUTH-V2-POLL (2026-11-14): дополнительный путь завершения входа —
                // web_token из localStorage m.vk.ru/id.vk.ru, как в способе 2
                // (VkLiteWebViewAuthScreen). После прохождения VK ID (включая 2FA)
                // VK кладёт web_token в localStorage/*:web_token:login:auth.
                // Способ 1 ждал только remixsid/silent_token и застревал на br=ch;
                // теперь вход завершится, как только в localStorage появится токен.
                try {
                    val wvNow = webViewRef
                    if (wvNow != null) {
                        val u = wvNow.url
                        if (u != null && u.startsWith("https://")) {
                            val host = runCatching { android.net.Uri.parse(u).host }.getOrNull()
                            if (host == "m.vk.ru" || host == "m.vk.com" || host == "id.vk.ru" || host == "id.vk.com") {
                                val rawJs = """
                                    (function(){
                                      if(location.protocol!=='https:' || ['m.vk.com','m.vk.ru','id.vk.com','id.vk.ru'].indexOf(location.hostname)<0) return null;
                                      var found=[];
                                      try {
                                        for(var i=0;i<localStorage.length && i<500;i++) {
                                          var key=localStorage.key(i);
                                          if(!key || key.indexOf(':web_token:login:auth')<0) continue;
                                          var value=JSON.parse(localStorage.getItem(key));
                                          var items=Array.isArray(value)?value:[value];
                                          items.forEach(function(x){if(x && typeof x.access_token==='string' && found.length<16) found.push(x);});
                                        }
                                      } catch(e) {}
                                      var picked=null;
                                      for(var j=0;j<found.length;j++){ if(found[j].is_active===true || found[j].is_active===undefined){ picked=found[j]; break; } }
                                      return picked ? JSON.stringify(picked) : null;
                                    })();
                                """.trimIndent()
                                // #AUTHV2-TOKEN-FIX (2026-12-02): раньше результат
                                // evaluateJavascript читался СИНХРОННО сразу после вызова
                                // (holder[0]) — ValueCallback асинхронный → holder[0]
                                // почти всегда null → web_token не прочитывался.
                                // Теперь ждём callback через suspendCancellableCoroutine
                                // (таймаут 1 сек — polling продолжится).
                                val res = withTimeoutOrNull(1000L) {
                                    suspendCancellableCoroutine<String?> { cont ->
                                        wvNow.evaluateJavascript(rawJs, object : android.webkit.ValueCallback<String> {
                                            override fun onReceiveValue(value: String?) {
                                                if (cont.isActive) cont.resume(value)
                                            }
                                        })
                                    }
                                }
                                if (!res.isNullOrBlank() && res != "null" && res.length >= 2 &&
                                    res.startsWith("\"") && res.endsWith("\"")
                                ) {
                                    val inner = res.substring(1, res.length - 1)
                                        .replace("\\\"", "\"")
                                        .replace("\\\\", "\\")
                                    val parsed = try {
                                        com.google.gson.JsonParser.parseString(inner).asJsonObject
                                    } catch (_: Exception) { null }
                                    if (parsed != null) {
                                        val at = parsed.get("access_token")?.takeIf { !it.isJsonNull }?.asString
                                        val uid = parsed.get("user_id")?.takeIf { !it.isJsonNull }?.asLong ?: 0L
                                        if (!at.isNullOrBlank() && at.startsWith("vk1.a.") && uid > 0L) {
                                            AppLog.i(TAG, "web_token найден в localStorage (user_id=$uid) — завершаем вход (#AUTH-V2-POLL)")
                                            withContext(Dispatchers.Main) {
                                                isExchanging = true
                                                statusText = "Токен получен, вход выполнен…"
                                                authToast("Токен получен, вход выполнен…")
                                                // #AUTH-AUTO-SWITCH: стопаем WebView и для silent_token path.
                                                try {
                                                    wvNow.stopLoading()
                                                    wvNow.loadUrl("about:blank")
                                                    AppLog.i(TAG, "#AUTH-AUTO-SWITCH: WebView stopped (web_token found)")
                                                } catch (e: Exception) {
                                                    AppLog.w(TAG, "#AUTH-AUTO-SWITCH: stopLoading failed: ${e.message}")
                                                }
                                                onSilentTokenExchanged(at, uid)
                                            }
                                            return@launch
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.d(TAG, "web_token polling (V2) error: ${e.message}")
                }

                val remixsid = getRemixSidFromCookieManager()
                if (remixsid != null) {
                    val wv = webViewRef
                    if (wv != null) {
                        AppLog.i(TAG, "remixsid найден! длина=${remixsid.length}")
                        // Снимаем полный cookie-set со всех VK-доменов.
                        val cookies = captureSessionCookies()
                        AppLog.i(TAG, "session cookies captured: " +
                            "remixsid=${cookies.remixsid != null}, " +
                            "remixnsid=${cookies.remixnsid != null}, " +
                            "httoken=${cookies.httoken != null}, " +
                            "p=${cookies.p != null}")
                        withContext(Dispatchers.Main) {
                            isExchanging = true
                            statusText = "Сессия найдена, получаем токен…"
                            authToast("Сессия найдена, получаем токен…")
                            // #AUTH-AUTO-SWITCH (2026-12-02): НЕМЕДЛЕННО стопаем WebView
                            // и грузим about:blank — VK страница (m.vk.ru) НЕ должна быть
                            // видна пользователю. Раньше WebView продолжал грузить m.vk.ru
                            // → юзер видел VK ленту и думал что нужно сворачивать приложение.
                            try {
                                wv.stopLoading()
                                wv.loadUrl("about:blank")
                                AppLog.i(TAG, "#AUTH-AUTO-SWITCH: WebView stopped + about:blank (remixsid found)")
                            } catch (e: Exception) {
                                AppLog.w(TAG, "#AUTH-AUTO-SWITCH: stopLoading failed: ${e.message}")
                            }
                            onTokenExchange(remixsid, cookies, wv)
                            // Fix #377 #DOZE-COOKIE-FLUSH: после успешного обмена
                            // сбрасываем CookieManager на диск. Раньше flush был
                            // только в normal-mode перед loadUrl; в silent-ветке
                            // (Doze re-login) ротации кукисов, полученные WebView
                            // во время обмена, оставались только в памяти процесса —
                            // смерть WebView-процесса (Doze) их теряла, и следующий
                            // silent refresh шёл со stale-куками.
                            try {
                                CookieManager.getInstance().flush()
                                AppLog.i(TAG, "CookieManager.flush() после onTokenExchange (silent re-login, #DOZE-COOKIE-FLUSH)")
                            } catch (e: Exception) {
                                AppLog.w(TAG, "CookieManager.flush() failed: ${e.message}")
                            }
                        }
                    } else {
                        AppLog.w(TAG, "remixsid найден, но webViewRef == null")
                    }
                    return@launch
                }

                if (System.currentTimeMillis() - startTime > timeoutMs) {
                    withContext(Dispatchers.Main) {
                        statusText = if (silentMode)
                            "Не удалось автоматически войти. Возврат на экран входа."
                        else
                            "Таймаут авторизации. Вернитесь и попробуйте снова."
                        handleClose()
                    }
                    return@launch
                }

                // P2-9: адаптивный интервал.
                val elapsed = System.currentTimeMillis() - startTime
                val interval = if (elapsed < fastPhaseMs) fastIntervalMs else slowIntervalMs
                delay(interval)
            }
        }

        // P0-3 #AUTH-AUDIT: safety-net — reload через 6 сек если onPageStarted
        // не сработал (loading остался true). Chromium renderer starvation
        // (cr_ChildProcessConn: Failed to establish the service connection)
        // приводит к тому, что onPageStarted NEVER fires → m.vk.ru не грузится.
        // Variant A (commit 89a71efe5) удалил recreate safety-net (который thrash'ил
        // 3 destroy+recreate за 3 сек). Этот safety-net — ОДИН reload, без recreate.
        // Если reload тоже не помогает — пользователь жмёт «Отмена»/«Офлайн».
        // #BLACKSCREEN-RENDERER (2026-09-24): эскалационная версия safety-net.
        // Логкат юзера (HyperOS, WebView 151.0.7922.202): renderer НЕ поднялся
        // ВООБЩЕ (cr_ChildProcessConn: Failed to establish the service connection
        // ×2) — onPageStarted не приходит никогда, onProgressChanged застревает
        // на 10%, evaluateJavascript не отвечает → вечный цикл reload + чёрный
        // экран. Одиночный reload такой случай не чинит. Эскалация:
        //   1) reload → 2) reload → 3) recreate WebView → 4) recreate →
        //   5) честный оверлей «WebView не запустился» (вместо чёрного экрана).
        // Каждый шаг ждёт 6 сек на pageStartedReceived.
        val safetyNetJob = coroutineScope.launch(Dispatchers.Main) {
            val steps = listOf("reload", "reload", "recreate", "recreate", "fail")
            for ((idx, step) in steps.withIndex()) {
                kotlinx.coroutines.delay(6_000L)  // 6 сек — больше чем нормальный onPageStarted (~500мс-2с)
                // #BLACKSCREEN-RENDERER: isExchanging ВЫПИСАН из условия выхода.
                // На устройстве юзера remixsid лежит в куках → isExchanging=true
                // приходил мгновенно и SAFETY-NET никогда не эскалировал, хотя
                // renderer мёртв (JS не отвечает, onPageStarted не приходит).
                // Обмен без работающего renderer невозможен — эскалация нужна
                // ИМЕННО в этом состоянии. Выходим только по живой странице.
                if (pageStartedReceived || authSucceeded) return@launch
                when (step) {
                    "reload" -> {
                        AppLog.w(TAG, "#WEBVIEW-SAFETY-NET [${idx + 1}/${steps.size}]: onPageStarted не сработал за 6 сек — reload $startUrl")
                        val wv = webViewRef
                        if (wv != null) {
                            try {
                                wv.reload()
                            } catch (e: Exception) {
                                AppLog.w(TAG, "#WEBVIEW-SAFETY-NET: reload failed: ${e.message}")
                            }
                        } else {
                            AppLog.w(TAG, "#WEBVIEW-SAFETY-NET: webViewRef == null, reload невозможен")
                        }
                    }
                    "recreate" -> {
                        AppLog.w(TAG, "#WEBVIEW-SAFETY-NET [${idx + 1}/${steps.size}]: reload не помог — пересоздаём WebView (renderer не поднялся?)")
                        statusText = "WebView не отвечает, перезапускаем…"
                        authToast("WebView не отвечает, перезапускаем авторизацию…")
                        // Сброс page-state — иначе новый инстанс унаследует «живой» флаг
                        // и safety-net ложно решит, что всё ок.
                        pageStartedReceived = false
                        loading = true
                        webViewEpoch++
                    }
                    "fail" -> {
                        AppLog.e(TAG, "#WEBVIEW-SAFETY-NET: renderer WebView не поднялся после reload/recreate — показываем диагностику вместо чёрного экрана")
                        if (silentMode) {
                            // #AUTH-TOAST-STATUS: в silent чёрного экрана нет и быть не
                            // должно — закрываем невидимый экран, Main остаётся юзабельным.
                            authToast(
                                "WebView не работает: перезагрузите телефон или обновите " +
                                    "«Android System WebView» (Play Маркет), затем повторите вход",
                                long = true,
                            )
                            userClosing = true
                            handleClose()
                        } else {
                            rendererFailed = true
                        }
                    }
                }
            }
        }

        // onDispose: cancel polling + safety-net + detach/destroy WebView.
        // #WEBVIEW-DETACH-BEFORE-DESTROY: removeView BEFORE destroy — иначе
        // "WebView.destroy() called while still attached" → binder утечка.
        onDispose {
            pollJob.cancel()
            safetyNetJob.cancel()
            val reason = when {
                userClosing -> "user closed"
                authSucceeded -> "auth succeeded"
                else -> "system destroy"
            }
            val wv = webViewRef
            if (wv != null) {
                try {
                    val parent = wv.parent
                    if (parent is android.view.ViewGroup) {
                        parent.removeView(wv)
                    }
                } catch (_: Exception) {}
                try { wv.destroy() } catch (_: Exception) {}
                AppLog.i(TAG, "onDispose: WebView destroyed ($reason)")
                webViewRef = null
            }
        }
    }

    val errorMessage = null  // Error overlay убран — кнопки Отмена/Офлайн достаточно.
    val hideWebView = isExchanging || silentMode

    Box(modifier = modifier.fillMaxSize().systemBarsPadding()) {
        // #BLACKSCREEN-NORENDER (2026-09-24): фон-подложка + лоадер ПОД WebView.
        // Пока renderer не нарисовал ни одной страницы (pageStartedReceived=false),
        // WebView прозрачен (alpha 0) — вместо чёрного квадрата мёртвого renderer
        // юзер видит фон приложения и живой индикатор. Как только страница
        // начала грузиться — WebView проявляется. Дерево живо, JS/cookies работают.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            if (!pageStartedReceived && !isExchanging && !rendererFailed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(44.dp),
                        strokeWidth = 4.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
        // #BLACKSCREEN-RENDERER: key(webViewEpoch) — инкремент epoch полностью
        // пересоздаёт инстанс WebView (новая попытка поднятия renderer'а).
        key(webViewEpoch) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hideWebView || !pageStartedReceived) Modifier.alpha(0f) else Modifier),
            factory = { ctx ->
                AppLog.i(TAG, "factory: создаём FixedInputWebView")
                FixedInputWebView(ctx).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowContentAccess = true
                        allowFileAccess = true
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        // #51: NORMAL layout — стабильный для input (курсор не сбрасывается).
                        layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                        // #47: Chrome Mobile UA — динамический (system default), НЕ хардкод.
                        // P1-6 #AUTH-AUDIT: ранеe хардкод "HOTWAV Cyber 15 / Chrome/131.0.0.0"
                        // противоречил build.gradle.kts:46-50 (warn про error 15 на messages.*).
                        // System default UA = реальный Chrome Mobile на устройстве пользователя.
                        // P1-6 #AUTH-AUDIT: Chrome Mobile UA, НО БЕЗ WebView-маркера
                        // (Version/4.0). getDefaultUserAgent возвращает маркер → VK ID
                        // не запускает deep-link в офиц. VK app (#SSO-DEEPLINK-FIX).
                        userAgentString = chromeMobileUserAgent(ctx)
                        @Suppress("DEPRECATION")
                        saveFormData = false
                        javaScriptCanOpenWindowsAutomatically = true
                        cacheMode = WebSettings.LOAD_DEFAULT
                        @Suppress("DEPRECATION")
                        defaultTextEncodingName = "UTF-8"
                    }
                    // P1-5 #AUTH-AUDIT (ВОЗВРАЩЕНО): setLayerType(LAYER_TYPE_SOFTWARE).
                    // Я убрал его в коммите 8e60a07da думая что SovaInputConnection справится
                    // один. Ошибка: без software rendering IME на некоторых устройствах шлёт
                    // composition events которые React обрабатывает неправильно → зеркальный
                    // ввод (Pluton240 → 042notulP). Тройной слой фикса:
                    //   1. setLayerType(SOFTWARE) — стабильный IME контекст
                    //   2. SovaInputConnection — перехват setComposingText → commitText
                    //   3. VK_2FA_CURSOR_FIX_JS — forceEnd после input (React controlled inputs)
                    // Все 3 слоя нужны — убирание любого ломает ввод на части устройств.
                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                    isFocusable = true
                    isFocusableInTouchMode = true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                    }
                    // P1-4 #AUTH-AUDIT: очищаем CookieManager перед loadUrl (только normal mode).
                    // Stale cookies от прошлой сессии (logout не вычистил) → polling мгновенно
                    // находит старый remixsid → onTokenExchange → silent refresh fails → Error →
                    // phase=LANDING. Пользователь не видит m.vk.ru, видит Landing снова.
                    // В silentMode НЕ очищаем — там как раз читаем существующий remixsid.
                    if (!silentMode) {
                        try {
                            CookieManager.getInstance().removeAllCookies(null)
                            CookieManager.getInstance().removeSessionCookies(null)
                            CookieManager.getInstance().flush()
                            AppLog.i(TAG, "CookieManager очищен перед loadUrl (normal mode, #AUTH-AUDIT P1-4)")
                        } catch (e: Exception) {
                            AppLog.w(TAG, "CookieManager cleanup failed: ${e.message}")
                        }
                    }
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    CookieManager.getInstance().setAcceptCookie(true)

                    // Fix #370 #LOGOUT-WEBTOKEN-CLEAR: one-shot флаг очистки —
                    // scoped к этому WebView-инстансу (factory выполняется один раз).
                    var webTokenCleanupDone = false

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val url = request.url.toString()
                            val reqScheme = request.url.scheme
                            val scheme = if (reqScheme != null) reqScheme else ""
                            val reqHost = request.url.host
                            val host = if (reqHost != null) reqHost else ""
                            AppLog.d(TAG, "navigate: $url")

                            // Блокировка рекламы.
                            val adHosts = setOf(
                                "ad.mail.ru", "ads.vk.com", "ad.vk.com",
                                "rtb.vk.com", "an.yandex.ru", "mc.yandex.ru",
                                "mc.webvisor.org", "ad.doubleclick.net",
                                "googlesyndication.com", "googleadservices.com",
                                "googletagservices.com", "facebook.com",
                                "connect.facebook.net",
                            )
                            val isAdHost = adHosts.any { host == it || host.endsWith(".$it") }
                            if (isAdHost) {
                                AppLog.d(TAG, "Заблокирована реклама: $host")
                                return true
                            }

                            // intent:// → «Войти через приложение» (QR-SSO в VK app).
                            // #AUTH-SIMPLIFY (2026-08-15): НЕ запускаем VK app по QR.
                            // QR-SSO не работает в WebView: при уходе в VK app Chromium
                            // останавливает JS-таймеры (экономия батареи) → QR-polling
                            // id.vk.ru/auth прерывается → remixsid не ставится → цикл
                            // «новый QR → подтверждение → новый QR». Блокируем переход —
                            // пользователь остаётся на форме VK ID и входит логином/паролем.
                            if (scheme == "intent") {
                                AppLog.i(TAG, "intent:// заблокирован (#AUTH-SIMPLIFY: QR-SSO отключён) — остаёмся на форме VK ID")
                                return true
                            }
                            // Custom schemes.
                            if (scheme == "vkontakte" || scheme == "vk" || scheme == "vklink") {
                                AppLog.i(TAG, "custom scheme $scheme:// — VK app: $url")
                                return IntentLauncher.launchCustomScheme(url, scheme)
                            }
                            if (scheme == "market") {
                                AppLog.i(TAG, "market:// — Play Store: $url")
                                return IntentLauncher.launchMarketUrl(url)
                            }

                            // silent_token перехват (VK ID SDK).
                            val silentPair = SilentTokenExchanger.parseSilentToken(url)
                            if (silentPair != null) {
                                val (st, uuid) = silentPair
                                AppLog.i(TAG, "silent_token перехвачен (uuid=$uuid)")
                                SsoExchangeScope.launch {
                                    val appCtx = re.pinok.SovaApp.get()
                                    val exchanger = SilentTokenExchanger(appCtx.httpClient)
                                    val deviceId = appCtx.exchangeStorage.deviceId()
                                    val result = exchanger.exchange(
                                        silentToken = st,
                                        silentTokenUuid = uuid,
                                        anonymousToken = null,
                                        // #SSO-PROVIDER-FIX: silent_token выдаётся для
                                        // app_id из vkIdLoginUrl() (= webClientId, 6287487),
                                        // а НЕ для VK_CLIENT_ID (2274003, официальный Android
                                        // client для Direct Auth). Раньше здесь был VK_CLIENT_ID —
                                        // auth.getAuthData отклонял silent_token как чужой
                                        // (token issued for другой app_id) → SSO не завершался.
                                        providerAppId = AuthDomainsConfig.webClientId(),
                                        deviceId = deviceId,
                                    )
                                    when (result) {
                                        is SilentTokenExchanger.Result.Success -> {
                                            AppLog.i(TAG, "silent_token exchange УСПЕШЕН → user_id=${result.userId}")
                                            PendingAuthResult.save(result.accessToken, result.userId)
                                            try { onSilentTokenExchanged(result.accessToken, result.userId) } catch (_: Exception) {}
                                        }
                                        is SilentTokenExchanger.Result.TokenInvalid -> {
                                            AppLog.w(TAG, "silent_token exchange: токен невалиден — ${result.message}")
                                        }
                                        is SilentTokenExchanger.Result.Unavailable -> {
                                            AppLog.w(TAG, "silent_token exchange: сервер недоступен — ${result.message}")
                                        }
                                        is SilentTokenExchanger.Result.AllEndpointsFailed -> {
                                            AppLog.w(TAG, "silent_token exchange: все endpoints неудачны — ${result.errors}")
                                        }
                                    }
                                }
                                return true
                            }

                            // direct access_token (vk1.a.*) — без exchange.
                            val directToken = SilentTokenExchanger.parseDirectAccessToken(url)
                            if (directToken != null) {
                                val at = directToken.first
                                val uid = directToken.second
                                AppLog.i(TAG, "direct access_token перехвачен (user_id=$uid)")
                                PendingAuthResult.save(at, uid)
                                onSilentTokenExchanged(at, uid)
                                return true
                            }

                            // VK-домен allowlist.
                            val vkDomains = setOf(
                                "vk.com", "m.vk.com", "new.vk.com",
                                "login.vk.com", "login.vk.ru",
                                "oauth.vk.com", "oauth.vk.ru",
                                "id.vk.com", "id.vk.ru",
                                "connect.vk.com", "api.vk.com",
                                "web.api.vk.ru",
                                "static.vk.com", "st.vk.com", "st2.vk.com", "st3.vk.com",
                                "vkvideo.ru", "im.vk.com",
                                "passport.vk.com", "userapi.com",
                                "vk.ru", "m.vk.ru",
                            )
                            val isVkDomain = vkDomains.any { host == it || host.endsWith(".$it") }
                            return !isVkDomain
                        }

                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            super.onPageStarted(view, url, favicon)
                            loading = true
                            pageStartedReceived = true  // P0-3 fix: safety-net теперь не сработает ложно
                            AppLog.d(TAG, "onPageStarted: $url")
                            // P2-8 fix (восстановление): инжектим JS cursor fix + ad block
                            // на каждой загрузке страницы. IIFE-обёртка с `window.__sovaCursorFix`
                            // / `window.__sovaAdBlock` предотвращает дублирование.
                            // Без этого — зеркальный ввод в VK ID React forms (Pluton240 → 042notulP).
                            try {
                                view.evaluateJavascript(VK_2FA_CURSOR_FIX_JS, null)
                                view.evaluateJavascript(VK_INPUT_HARDENING_JS, null)
                            } catch (e: Exception) {
                                AppLog.w(TAG, "JS injection failed (onPageStarted): ${e.message}")
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            super.onPageFinished(view, url)
                            loading = false
                            AppLog.i(TAG, "onPageFinished: $url")
                            statusText = "Войдите в VK, чтобы продолжить"
                            // Fix #370 #LOGOUT-WEBTOKEN-CLEAR: запуск после logout — на
                            // ПЕРВОЙ странице origin m.vk.ru/m.vk.com удаляем все
                            // *:web_token:login:auth ключи из localStorage (валидный
                            // web_token предыдущего аккаунта иначе остался бы и
                            // tryReadWebToken «молча» вернул бы его при следующем логине).
                            // РОВНО ОДИН раз — свежий токен новой сессии (появится после
                            // логина) не затрагиваем. Очистка строго ПОСЛЕ загрузки
                            // m.vk.ru: localStorage действует на origin текущего
                            // документа (на about:blank/id.vk.ru — другой storage).
                            if (clearStoredWebTokenOnLoad && !webTokenCleanupDone && url != null) {
                                val pageHost = Uri.parse(url).host
                                if (pageHost != null && (pageHost == "m.vk.ru" || pageHost == "m.vk.com")) {
                                    webTokenCleanupDone = true
                                    AppLog.i(TAG, "onPageFinished: reason=logout — чистим web_token из localStorage ($url)")
                                    try {
                                        re.pinok.auth.exchange.WebTokenAuth.clearAllWebTokenKeysNow(view)
                                    } catch (e: Exception) {
                                        AppLog.w(TAG, "clearAllWebTokenKeysNow failed: ${e.message}")
                                    }
                                }
                            }
                            // P2-8 fix (восстановление): повторная инъекция после полной загрузки.
                            // React может ре-рендерить input после navigation (SPA) —
                            // повторная инъекция гарантирует что listeners повешены.
                            try {
                                view.evaluateJavascript(VK_2FA_CURSOR_FIX_JS, null)
                                view.evaluateJavascript(VK_INPUT_HARDENING_JS, null)
                                // #CALLS-AUTOCLICK (временный): на id.vk.ru/auth автоматически
                                // нажимаем кнопку подтверждения входа (по тексту). Чтобы flow
                                // дошёл до onTokenReceived → getCallToken без ручного клика.
                                //
                                // #AUTH-2FA-FIX (2026-11-14): НЕ инжектим autoclick на странице
                                // 2FA/challenge (URL содержит "br=ch", "challenge" или
                                // "no_password" action). Там autoclick кликает по кнопке
                                // «Продолжить» ДО ввода кода → VK не формирует challenge →
                                // редирект с silent_token не происходит → белый экран.
                                // #AUTH-AUTOCLICK-FIX (2026-11-15): сузили таргеты до ТОЛЬКО
                                // «Продолжить как» (SSO-подтверждение). Раньше targets включали
                                // «Войти»/«Войти в VK»/«Продолжить вход» → autoclick срабатывал
                                // на странице ввода ТЕЛЕФОНА и ПАРОЛЯ (onPageFinished до ввода)
                                // → сабмитил пустую форму → VK редиректил на blank/error →
                                // БЕЛЫЙ ЭКРАН + SMS не приходило (flow не доходил до 2FA/phone).
                                // «Продолжить как [Имя]» есть только на SSO-странице (когда VK
                                // уже знает сессию с другого устройства) — там autoclick безопасен.
                                //
                                // #AUTH-ACTION-B64 (2026-11-15): VK прячем имя flow (no_password_flow /
                                // password / phone / 2fa) в base64-параметре action= URL. URLDecoder
                                // декодирует только %XX, НЕ base64 → contains("no_password_flow")
                                // возвращал false на странице ввода телефона → autoclick срабатывал
                                // (теперь это не критично — autoclick всё равно не кликает «Войти»,
                                // но лог был неточный: писал «injected» вместо «SKIPPED»).
                                // Теперь декодируем action base64 → точная детекция страницы ввода.
                                val is2faChallengePage = url?.let { u ->
                                    val urlDecoded = runCatching { java.net.URLDecoder.decode(u, "UTF-8") }
                                        .getOrDefault(u)
                                    // 1) Прямые маркеры в URL (br=ch — после пустого сабмита VK
                                    //    добавляет &br=ch; «2fa»/«challenge» в пути).
                                    val directHit = urlDecoded.contains("br=ch") ||
                                        urlDecoded.contains("challenge") ||
                                        urlDecoded.contains("no_password_flow") ||
                                        urlDecoded.contains("2fa")
                                    // 2) base64-параметр action= — VK кодирует туда JSON с именем flow:
                                    //    {"name":"no_password_flow","input_type":"phone",...}
                                    //    Декодируем и ищем маркеры phone/password/2fa/sms/code/challenge.
                                    val actionHit = decodeVkAuthAction(urlDecoded)?.let { actionJson ->
                                        actionJson.contains("no_password_flow") ||
                                            actionJson.contains("password") ||
                                            actionJson.contains("\"phone\"") ||
                                            actionJson.contains("2fa") ||
                                            actionJson.contains("sms") ||
                                            actionJson.contains("code") ||
                                            actionJson.contains("challenge")
                                    } == true
                                    directHit || actionHit
                                } == true
                                if (url?.contains("id.vk.ru/auth") == true && !is2faChallengePage) {
                                    val autoClickJs = """
                                        (function(){
                                          // #AUTH-AUTOCLICK-FIX: кликаем ТОЛЬКО «Продолжить как [Name]»
                                          // (SSO-подтверждение). Кнопки «Войти»/«Продолжить» НЕ кликаем —
                                          // они есть на страницах ввода телефона/пароля, и автоклик по
                                          // ним сабмитил пустую форму → белый экран, SMS не приходило.
                                          var btns = document.querySelectorAll('button, [role="button"], a');
                                          for (var i=0;i<btns.length;i++){
                                            var t=(btns[i].textContent||'').trim();
                                            if (t.indexOf('Продолжить как')===0){
                                              btns[i].click();
                                              return;
                                            }
                                          }
                                        })();
                                    """.trimIndent()
                                    view.evaluateJavascript(autoClickJs, null)
                                    AppLog.i(TAG, "autoclick injected on id.vk.ru/auth — SSO «Продолжить как» only (phone/password pages NOT clicked)")
                                } else if (url?.contains("id.vk.ru/auth") == true) {
                                    AppLog.d(TAG, "autoclick SKIPPED — 2FA/challenge страница (не кликаем до ввода кода)")
                                }
                            } catch (e: Exception) {
                                AppLog.w(TAG, "JS injection failed (onPageFinished): ${e.message}")
                            }
                            // #FULL-COOKIE-CAPTURE: снимаем полный cookie-set при
                            // каждой загрузке страницы. VK ставит cookies на
                            // разные домены — getCookie(url) снимает для конкретного URL.
                            // Дополняем опросом всех VK-доменов ниже.
                            captureAndLogCookies(url)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest?,
                            error: WebResourceError,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request != null && request.isForMainFrame) {
                                val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    error.description.toString()
                                } else {
                                    "error ${error.errorCode}"
                                }
                                AppLog.e(TAG, "onReceivedError: $msg (code=${error.errorCode}, url=${request.url})")
                                statusText = "Ошибка загрузки: $msg"
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse,
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            if (request != null && request.isForMainFrame) {
                                AppLog.e(TAG, "onReceivedHttpError: ${errorResponse.statusCode} ${request.url}")
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView,
                            handler: android.webkit.SslErrorHandler,
                            error: android.net.http.SslError,
                        ) {
                            AppLog.e(TAG, "onReceivedSslError: ${error.primaryError} url=${error.url}")
                            handler.cancel()
                        }

                        override fun onRenderProcessGone(
                            view: WebView,
                            detail: android.webkit.RenderProcessGoneDetail,
                        ): Boolean {
                            // #BLACKSCREEN-RENDERER: дефолт (return false) УБИВАЕТ
                            // приложение при смерти renderer'а. Пересоздаём WebView.
                            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                detail.didCrash()
                            } else true
                            AppLog.e(TAG, "onRenderProcessGone: didCrash=$didCrash — recreate WebView")
                            rendererFailed = false
                            pageStartedReceived = false
                            loading = true
                            webViewEpoch++
                            return true
                        }
                    }

                    // P0-2 #AUTH-AUDIT: WebChromeClient — КРИТИЧНО для m.vk.ru SPA.
                    // БЕЗ WebChromeClient:
                    //   - onProgressChanged НЕ работает → UI не видит прогресс, нет fallback
                    //   - onJsAlert/Confirm/Prompt молча подавляются → VK ID SDK не получает ответа
                    //   - onCreateWindow НЕ работает → window.open() молча fail (VK ID QR-логин)
                    //   - onConsoleMessage НЕ работает → JS console output не виден в logcat
                    // Сравнение: OAuthWebViewActivity.kt:399 имеет setWebChromeClient (правильно),
                    // V2 — НЕ имел (бага). Это приводило к зависанию m.vk.ru при JS-диалогах.
                    setWebChromeClient(object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            AppLog.d(TAG, "onProgressChanged: $newProgress% (url=${view.url})")
                            // P0-3 #AUTH-AUDIT: safety-net через прогресс.
                            // Если прогресс остался 0 за 6 сек → chromium starvation → reload.
                            // (См. также safetyNetJob в DisposableEffect ниже — double coverage.)
                            if (newProgress >= 100) {
                                loading = false
                            }
                        }

                        override fun onJsAlert(
                            view: WebView,
                            url: String,
                            message: String,
                            result: android.webkit.JsResult,
                        ): Boolean {
                            AppLog.i(TAG, "JS alert: $message (url=$url)")
                            // Auto-confirm — не блокируем flow диалогами.
                            // Если нужно показать пользователю — тут должен быть AlertDialog.
                            result.confirm()
                            return true
                        }

                        override fun onJsConfirm(
                            view: WebView,
                            url: String,
                            message: String,
                            result: android.webkit.JsResult,
                        ): Boolean {
                            AppLog.i(TAG, "JS confirm: $message (url=$url)")
                            // Auto-confirm (VK ID SDK использует confirm для разрешений).
                            result.confirm()
                            return true
                        }

                        override fun onJsPrompt(
                            view: WebView,
                            url: String,
                            message: String,
                            defaultValue: String?,
                            result: android.webkit.JsPromptResult,
                        ): Boolean {
                            AppLog.i(TAG, "JS prompt: $message (url=$url, default=$defaultValue)")
                            // Auto-confirm с defaultValue — VK ID SDK использует prompt для ввода.
                            result.confirm(defaultValue ?: "")
                            return true
                        }

                        override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage): Boolean {
                            // Логируем JS console output — критично для отладки m.vk.ru.
                            AppLog.d(TAG, "JS [${consoleMessage.messageLevel()}]: ${consoleMessage.message()} at ${consoleMessage.sourceId()}:${consoleMessage.lineNumber()}")
                            return true
                        }

                        override fun onCreateWindow(
                            view: WebView,
                            isDialog: Boolean,
                            isUserGesture: Boolean,
                            resultMsg: android.os.Message,
                        ): Boolean {
                            // VK ID SDK может открывать window.open (например, для QR-логина).
                            // Создаём новый WebView в том же контексте с теми же настройками.
                            // API contract: resultMsg.obj — это WebView.WebViewTransport.
                            // Кладём в него новый WebView и sendToTarget().
                            AppLog.i(TAG, "onCreateWindow: isDialog=$isDialog, isUserGesture=$isUserGesture")
                            val newWebView = FixedInputWebView(view.context)
                            newWebView.settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                userAgentString = chromeMobileUserAgent(view.context)
                                cacheMode = WebSettings.LOAD_DEFAULT
                            }
                            newWebView.webViewClient = view.webViewClient
                            newWebView.webChromeClient = view.webChromeClient
                            val transport = resultMsg.obj as? WebView.WebViewTransport
                            if (transport != null) {
                                transport.webView = newWebView
                            }
                            resultMsg.sendToTarget()
                            return true
                        }
                    })

                    AppLog.i(TAG, "loadUrl: $startUrl")
                    loadUrl(startUrl)
                    webViewRef = this
                }
            },
            update = { webView ->
                webViewRef = webView
            },
            onRelease = { wv ->
                // #BLACKSCREEN-RENDERER: destroy старого инстанса при recreate
                // (и при уходе с экрана — двойной destroy безвреден, guarded).
                try {
                    val parent = wv.parent
                    if (parent is android.view.ViewGroup) parent.removeView(wv)
                } catch (_: Exception) {}
                try { wv.destroy() } catch (_: Exception) {}
                AppLog.i(TAG, "AndroidView onRelease: WebView destroyed (epoch=$webViewEpoch)")
            },
        )
        }

        // #BLACKSCREEN-RENDERER: честный экран вместо вечного чёрного.
        // Появляется ТОЛЬКО если renderer не поднялся после 2×reload + 2×recreate.
        if (rendererFailed) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("WebView не смог запуститься", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Системный WebView не поднял процесс рендеринга " +
                            "(renderer). Обычно помогает:\n" +
                            "1. Перезагрузить телефон.\n" +
                            "2. Обновить (или откатить) «Android System WebView» " +
                            "в Play Маркете.\n" +
                            "3. Снять с PinoK ограничения батареи/автозапуска (MIUI).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = {
                            rendererFailed = false
                            pageStartedReceived = false
                            loading = true
                            statusText = "Открываем VK…"
                            webViewEpoch++
                        }) { Text("Повторить") }
                        OutlinedButton(onClick = handleClose) { Text("Отмена") }
                    }
                }
            }
        }

        // Top bar — кнопка "Назад".
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 8.dp, start = 8.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = handleClose,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Статус сверху по центру.
        if (statusText.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 56.dp, vertical = 12.dp),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shadowElevation = 2.dp,
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        // Loading indicator.
        if (loading || isExchanging) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp)
                    .size(32.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // Bottom action bar — Отмена + Офлайн (escape-hatch при зависании WebView).
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            tonalElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Text("Отмена", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = handleOffline,
                    modifier = Modifier.weight(1f).height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Офлайн", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Снимает полный cookie-set со всех VK-доменов и логирует найденные ключи.
 * Вызывается при onPageFinished — дополняет polling (который ловит только remixsid).
 */
private fun captureAndLogCookies(url: String?) {
    try {
        val cm = CookieManager.getInstance()
        // Список доменов, на которых VK ставит session cookies.
        val domains = listOf(
            "https://vk.ru",
            "https://m.vk.ru",
            "https://login.vk.ru",
            "https://id.vk.ru",
            "https://oauth.vk.com",
        )
        val found = mutableMapOf<String, String>()
        for (domain in domains) {
            val cookieHeader = cm.getCookie(domain)
            if (cookieHeader == null || cookieHeader.isBlank()) continue
            // cookieHeader = "name1=val1; name2=val2; ..."
            for (pair in cookieHeader.split("; ")) {
                val eqIdx = pair.indexOf('=')
                if (eqIdx <= 0) continue
                val name = pair.substring(0, eqIdx).trim()
                val value = pair.substring(eqIdx + 1).trim()
                if (name in SESSION_COOKIE_NAMES && value.isNotBlank()) {
                    found.putIfAbsent(name, value)  // первый найденный (приоритет .vk.ru)
                }
            }
        }
        AppLog.i(TAG, "onPageFinished cookie snapshot ($url): " +
            found.keys.joinToString(", ") { key ->
                val value = found[key]
                if (key == "remixsid" && value != null) "len=${value.length}" else "yes"
            })
    } catch (e: Exception) {
        AppLog.w(TAG, "captureAndLogCookies failed: ${e.message}")
    }
}

/**
 * Снимает полный cookie-set со всех VK-доменов для storage.
 * Возвращает SessionCookies со всеми найденными remix-ключами.
 *
 * Приоритет: .vk.ru (remixsid, httoken, remixnttpid, remixuacck, remixuas, remixdmgr)
 * > vk.ru host-only (remixnsid) > .login.vk.ru (p).
 */
private fun captureSessionCookies(): SessionCookies {
    val cm = CookieManager.getInstance()
    val domains = listOf(
        "https://vk.ru",
        "https://m.vk.ru",
        "https://login.vk.ru",
        "https://id.vk.ru",
        "https://oauth.vk.com",
    )
    val found = mutableMapOf<String, String>()
    for (domain in domains) {
        val cookieHeader = cm.getCookie(domain)
        if (cookieHeader == null || cookieHeader.isBlank()) continue
        for (pair in cookieHeader.split("; ")) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val name = pair.substring(0, eqIdx).trim()
            val value = pair.substring(eqIdx + 1).trim()
            if (name in SESSION_COOKIE_NAMES && value.isNotBlank()) {
                found.putIfAbsent(name, value)
            }
        }
    }
    return SessionCookies(
        remixsid = found["remixsid"],
        p = found["p"],
        remixnsid = found["remixnsid"],
        httoken = found["httoken"],
        remixnttpid = found["remixnttpid"],
        remixuacck = found["remixuacck"],
        remixuas = found["remixuas"],
        remixdmgr = found["remixdmgr"],
        remixmvkFp = found["remixmvk-fp"],
    )
}

/**
 * #AUTH-ACTION-B64: извлекает и base64-декодирует параметр `action=` из URL VK ID.
 *
 * VK кодирует имя flow в base64-параметр: `id.vk.ru/auth?action=eyJuYW1lIjoibm9fcGFzc3dvcmRfZmxvdyIs...`
 * где base64 декодируется в `{"name":"no_password_flow","input_type":"phone","params":{...}}`.
 *
 * URLDecoder.decode декодирует только %XX-escaping, НЕ base64 → проверка
 * `contains("no_password_flow")` на URL-декодированной строке возвращала false
 * на странице ввода телефона → autoclick не распознавал её как challenge.
 *
 * @param urlDecoded URL, уже URL-декодированный (%XX → символы).
 * @return декодированный JSON-строка параметра action, или null если параметра
 *         нет / base64-декодирование не удалось / результат не похож на JSON.
 */
private fun decodeVkAuthAction(urlDecoded: String): String? {
    // action= идёт до следующего & или конца строки. Значение — base64
    // (URL-safe: '-'/'_' вместо '+'/'/', с или без padding '=').
    val actionIdx = urlDecoded.indexOf("action=")
    if (actionIdx < 0) return null
    val start = actionIdx + "action=".length
    val end = urlDecoded.indexOf('&', start).let { if (it < 0) urlDecoded.length else it }
    if (end <= start) return null
    val b64 = urlDecoded.substring(start, end)
    if (b64.isBlank()) return null
    return try {
        // URL_SAFE: '-'/'_' вместо '+'/'/'. NO_WRAP: без переносов. NO_PADDING:
        // терпит отсутствующий '=' padding (VK иногда его не добавляет).
        val bytes = android.util.Base64.decode(b64, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
        val json = String(bytes, Charsets.UTF_8)
        // Защита от ложных срабатываний: декодированное должно быть JSON (начинается с '{').
        if (json.startsWith("{")) json else null
    } catch (_: Exception) {
        null
    }
}

/**
 * 9 session cookies для submitOAuthToken. Все nullable — если cookie не захвачен,
 * не передаём (VK примет то, что есть).
 */
data class SessionCookies(
    val remixsid: String?,
    val p: String?,
    val remixnsid: String?,
    val httoken: String?,
    val remixnttpid: String?,
    val remixuacck: String?,
    val remixuas: String?,
    val remixdmgr: String?,
    val remixmvkFp: String?,
)

// P2-10 #AUTH-AUDIT: tryLaunchIntentUrl / tryLaunchCustomScheme / tryLaunchMarketUrl
// вынесены в [re.pinok.auth.IntentLauncher] object. Этот файл больше НЕ содержит
// private копий — shouldOverrideUrlLoading вызывает IntentLauncher.launchIntentUrl(url) и т.д.
