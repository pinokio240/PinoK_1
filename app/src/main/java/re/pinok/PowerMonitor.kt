package re.pinok

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Process
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import re.pinok.util.AppLog

/**
 * #POWER-GRAPH (2026-12-19): точечный замер состояния батареи.
 *
 * ua — ток всей батареи в мкА (abs: большинство OEM отдаёт минус при разряде,
 * Samsung инвертирует знак и возвращает мА — публичного per-app API атрибуции
 * энергии НЕТ, поэтому это ОЦЕНКА расхода процесса, не точная атрибуция).
 * fg — процесс сейчас в foreground; screenOn — экран включён;
 * tempTenths — температура батареи в десятых долях °C (sticky-интент).
 */
data class PowerSample(
    val ts: Long,
    val ua: Int,
    val fg: Boolean,
    val screenOn: Boolean,
    val tempTenths: Int,
)

/**
 * #POWER-GRAPH (2026-12-19): агрегированные метрики для раздела
 * «Энергопотребление» в Настройки → Офлайн (см. [PowerMonitor.stats]).
 */
data class PowerStats(
    val currentMa: Float,
    val hourMah: Float,
    val dayMah: Float,
    val dayPercent: Float,
    val fgShare: Float,
    val screenShare: Float,
    val tempC: Float,
    val charging: Boolean,
    val hourly: List<Float>,
    val sampleCount: Int,
    /** #UNITS-FIX (2026-12-20): возраст последнего сэмпла в минутах
     *  (-1 — сэмплов нет); устаревший сэмпл не выдаётся за «Сейчас». */
    val lastSampleAgeMin: Int,
)

/**
 * #POWER-GRAPH (2026-12-19): самосэмплирование расхода батареи.
 *
 * ОГРАНИЧЕНИЯ (честно):
 *  - Сэмплируется ТОЛЬКО пока процесс жив (loop в appScope); после смерти
 *    процесса буфер сохраняется и пополняется дальше при перезапуске.
 *  - CURRENT_NOW — ток всей БАТАРЕИ (per-app атрибуции в публичных API нет),
 *    плюс OEM-квирки: знак/единицы различаются (Samsung инвертирует и отдаёт
 *    мА) → берём abs() и считаем оценкой, не точной атрибуцией. Часть прошивок
 *    возвращает константный 0 или Long.MIN_VALUE — такие сэмплы пропускаем,
 *    как и токи >3А (#UNITS-FIX: квирки единиц завышали интеграл в разы,
 *    на устройстве пользователя это проявилось как «4687%»).
 *  - На зарядке расход не считаем (plugged != 0 → сэмпл и tail пропускаются).
 *  - #POWER-FIX (2026-12-20): полная ёмкость оценивается как CHARGE_COUNTER /
 *    (level/scale) — CHARGE_COUNTER возвращает ОСТАТОЧНЫЙ заряд (мкА·ч),
 *    деление суточного расхода на остаток завышало процент (на наполовину
 *    разряженной батарее ≈2×).
 *
 * Источник методологии: developer.android.com BatteryManager, AccuBattery
 * (учёт OEM-квирков знака/единиц через abs и номинальный интервал).
 */
object PowerMonitor {
    private const val TAG = "PowerMonitor"
    private const val SAMPLE_INTERVAL_MS = 60_000L
    /** #POWER-GRAPH: кольцевой буфер — 1500 сэмплов ≈ 25 ч истории при 60с. */
    private const val MAX_SAMPLES = 1500
    /** #POWER-GRAPH: максимальный Δt, учитываемый в интеграле (2 номинальных
     *  интервала) — разрыв после смерти процесса не раздувает мА·ч. */
    private const val MAX_DT_MS = 120_000L
    private const val HOUR_MS = 3_600_000L

    /** #UNITS-FIX (2026-12-20): правдоподобный потолок тока разряда — 3 А.
     *  Токи 0 и >3А — квирки прошивок (константный нуль, единицы в нА и т.п.):
     *  без фильтра интеграл и проценты улетали в абсурд. */
    private const val UA_MAX_PLAUSIBLE = 3_000_000

    /** #POWER-GRAPH: singleton DataStore на весь процесс (delegate обязан быть object/top-level). */
    private val Context.ds by preferencesDataStore(name = "power_stats")
    private val KEY = stringPreferencesKey("samples_json")

    private val gson = Gson()
    private val listType = object : TypeToken<List<PowerSample>>() {}.type
    private val started = AtomicBoolean(false)

    /**
     * #POWER-GRAPH: запустить сэмпл-луп (один раз на процесс; повторные вызовы
     * no-op). scope — существующий SovaApp.appScope (НЕ создаём второй scope):
     * сэмпл каждые [SAMPLE_INTERVAL_MS] пока процесс жив.
     */
    fun start(scope: CoroutineScope) {
        if (!started.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            AppLog.i(TAG, "#POWER-GRAPH: сэмплер запущен (60с, буфер $MAX_SAMPLES сэмплов)")
            while (true) {
                runCatching { sample() }
                    .onFailure { AppLog.w(TAG, "#POWER-GRAPH: ошибка сэмпла: ${it.message}") }
                delay(SAMPLE_INTERVAL_MS)
            }
        }
    }

    /**
     * #POWER-GRAPH: один замер → append в кольцевой буфер (load → +sample →
     * prune > 1500 → save, атомарно внутри ds.edit, паттерн ChatDrafts).
     */
    private suspend fun sample() {
        val ctx = SovaApp.getOrNull()?.applicationContext ?: return
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return
        val cur = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (cur == Long.MIN_VALUE) return // свойство недоступно на этой прошивке
        // Sticky-интент батареи: plugged/температура без REGISTER_RECEIVER-подписки.
        val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 1)
        if (plugged != 0) return // на зарядке расход не считаем
        val tempTenths = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val ua = kotlin.math.abs(cur).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        // #UNITS-FIX: недостоверный ток не пишем в буфер вовсе.
        if (ua <= 0 || ua > UA_MAX_PLAUSIBLE) return
        // fg: собственный pid в foreground (importance <= IMPORTANCE_FOREGROUND = 100).
        val fg = (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
            ?.getRunningAppProcesses()
            ?.firstOrNull { it.pid == Process.myPid() }
            ?.let { it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND }
            ?: false
        val screenOn = (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: false
        val s = PowerSample(System.currentTimeMillis(), ua, fg, screenOn, tempTenths)
        ctx.ds.edit { prefs ->
            val list = parseList(prefs[KEY]).toMutableList()
            list.add(s)
            // prune: кольцевой буфер — оставляем последние MAX_SAMPLES.
            val pruned = if (list.size > MAX_SAMPLES) list.subList(list.size - MAX_SAMPLES, list.size).toList() else list
            prefs[KEY] = gson.toJson(pruned)
        }
    }

    /**
     * #POWER-GRAPH: агрегаты для UI. Интеграция мкА → мА·ч: Σ ua_i·Δt_i/3600/1e6,
     * Δt зажат в [MAX_DT_MS]; hourly — 24 корзины по возрасту сэмпла
     * (idx 0 = «24ч назад», idx 23 = «сейчас»). charging/temp читаются прямо
     * из sticky-интента (свежее состояние, не из буфера).
     */
    suspend fun stats(context: Context): PowerStats {
        val now = System.currentTimeMillis()
        val samples = runCatching { parseList(context.ds.data.first()[KEY]) }
            .getOrDefault(emptyList())
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val charging = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 1)?.let { it != 0 } ?: false
        val tempC = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.div(10f) ?: 0f
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val chargeCounter = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0L
        // #POWER-FIX (2026-12-20): полная ёмкость = остаток / (level/scale).
        // Ранее делили на сам остаток (CHARGE_COUNTER) — процент был завышен.
        val fullChargeMah: Float = run {
            val base = if (chargeCounter == Long.MIN_VALUE || chargeCounter <= 0L) 0f else chargeCounter / 1e6f
            val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
            val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
            val full = if (base > 0f && level > 0 && scale > 0) base * scale / level else 0f
            // #UNITS-FIX: окно правдоподобности ёмкости телефона (~0.5–20 А·ч):
            // квирк CHARGE_COUNTER в мА·ч вместо мкА·ч давал ~0.004 мА·ч →
            // «4687%». Вне окна данные недостоверны — процент не показываем (0f).
            if (full in 500f..20000f) full else 0f
        }
        if (samples.isEmpty()) {
            return PowerStats(-1f, 0f, 0f, 0f, 0f, 0f, tempC, charging, List(24) { 0f }, 0, -1)
        }
        val last = samples.last()
        val dayStart = now - 24 * HOUR_MS
        val hourStart = now - HOUR_MS
        var hourMah = 0f
        var dayMah = 0f
        val hourly = FloatArray(24)
        var samples24 = 0
        var fgCount = 0
        var screenCount = 0
        for (i in 1 until samples.size) {
            val cur = samples[i]
            val prev = samples[i - 1]
            val dt = (cur.ts - prev.ts).coerceIn(1L, MAX_DT_MS)
            // вклад интервала в мА·ч: мкА·с / 3600 / 1e6 = / 3.6e9
            val c = (cur.ua.toLong() * dt) / 3.6e9f
            if (cur.ts < dayStart) continue // сэмплы старше 24ч — только в буфер
            samples24++
            if (cur.fg) fgCount++
            if (cur.screenOn) screenCount++
            // #UNITS-FIX: энергию копят только правдоподобные токи — мусорные
            // сэмплы (квирки единиц, legacy-буфер) не завышают мА·ч;
            // fg/screen-доли считаются независимо от тока.
            if (cur.ua in 1..UA_MAX_PLAUSIBLE) {
                if (cur.ts >= hourStart) hourMah += c
                dayMah += c
                val idx = (23 - ((now - cur.ts) / HOUR_MS).toInt()).coerceIn(0, 23)
                hourly[idx] += c
            }
        }
        // #POWER-FIX (2026-12-20): tail — ток последнего сэмпла, продлённый до
        // now, учитываем во ВСЕХ агрегатах (раньше только в корзине графика —
        // «За час»/«За сутки» отставали от sum(hourly)); на зарядке tail
        // пропускаем (методология: расход на зарядке не считаем).
        val tailDt = (now - last.ts).coerceIn(0L, MAX_DT_MS)
        if (!charging && last.ts >= dayStart && last.ua in 1..UA_MAX_PLAUSIBLE) {
            val tailC = (last.ua.toLong() * tailDt) / 3.6e9f
            dayMah += tailC
            if (last.ts >= hourStart) {
                hourMah += tailC
                hourly[23] += tailC
            }
        }
        val dayPercent = if (fullChargeMah > 0f) dayMah / fullChargeMah * 100f else 0f
        val fgShare = if (samples24 > 0) fgCount * 100f / samples24 else 0f
        val screenShare = if (samples24 > 0) screenCount * 100f / samples24 else 0f
        return PowerStats(
            // #UNITS-FIX: мусорный ток не показываем как «Сейчас» (-1 = нет данных).
            currentMa = if (last.ua in 1..UA_MAX_PLAUSIBLE) last.ua / 1000f else -1f,
            hourMah = hourMah,
            dayMah = dayMah,
            dayPercent = dayPercent,
            fgShare = fgShare,
            screenShare = screenShare,
            tempC = tempC,
            charging = charging,
            hourly = hourly.toList(),
            sampleCount = samples.size,
            lastSampleAgeMin = ((now - last.ts).coerceAtLeast(0L) / 60_000L).toInt(),
        )
    }

    /** #POWER-GRAPH: безопасный парс JSON-буфера (коррупт → пустой список). */
    private fun parseList(raw: String?): List<PowerSample> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { gson.fromJson<List<PowerSample>>(raw, listType) }
            .getOrNull()
            ?: run {
                AppLog.w(TAG, "#POWER-GRAPH: коррупт-JSON буфера — начинаем с пустого")
                emptyList()
            }
    }
}
