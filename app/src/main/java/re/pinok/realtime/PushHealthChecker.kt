package re.pinok.realtime

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import re.pinok.R

/**
 * PushHealthChecker — #PUSH-CHECK: самодиагностика работоспособности push-уведомлений.
 *
 * Назначение: единая точка проверки push-конвейера — разрешение на уведомления
 * (permission), runtime-разрешение POST_NOTIFICATIONS (API 33+), наличие и
 * заглушённость каналов (API 26+), полноэкранный heads-up показ (API 34+),
 * исключение из энергосбережения (Doze) — плюс отправка тест-уведомления
 * в канал "messages".
 *
 * Используемые паттерны:
 *  - NotificationManagerCompat.areNotificationsEnabled() — флаг уведомлений,
 *    корректен на всех API (на <33 фиксирует «отключено в системе»);
 *  - notificationChannels / getNotificationChannel + importance — каналы и
 *    их заглушённость (IMPORTANCE_NONE);
 *  - canUseFullScreenIntent() — полноэкранный (heads-up) показ на API 34+;
 *  - PowerManager.isIgnoringBatteryOptimizations() — исключение из Doze,
 *    влияет на фоновый приём сообщений.
 *
 * Дата: 2026-12-19
 */

/** Один пункт самодиагностики #PUSH-CHECK: заголовок, статус ok/not, детализация. */
data class PushHealthItem(val title: String, val ok: Boolean, val detail: String)

object PushHealthChecker {

    private const val CHANNEL_MESSAGES = "messages"
    private const val CHANNEL_SECURITY_ALERTS = "vk_security_alerts"

    /** #PUSH-CHECK: собрать пункты самодиагностики push-конвейера. */
    fun collect(context: Context): List<PushHealthItem> {
        val items = mutableListOf<PushHealthItem>()
        val nm = NotificationManagerCompat.from(context)

        // #PUSH-CHECK 1. Разрешение на уведомления — работает на всех API.
        val enabled = nm.areNotificationsEnabled()
        items.add(
            PushHealthItem(
                title = "Разрешение на уведомления",
                ok = enabled,
                detail = if (enabled) "Разрешено" else "Отключено в системе",
            )
        )

        // #PUSH-CHECK 2. Runtime-разрешение POST_NOTIFICATIONS — API 33+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            items.add(
                PushHealthItem(
                    title = "Runtime-разрешение POST_NOTIFICATIONS",
                    ok = granted,
                    detail = if (granted) "Выдано" else "Не выдано",
                )
            )
        }

        // #PUSH-CHECK 3. Каналы уведомлений — API 26+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = nm.notificationChannels

            // 3а. Канал сообщений создан.
            val hasMessages = channels.any { it.id == CHANNEL_MESSAGES }
            items.add(
                PushHealthItem(
                    title = "Канал сообщений создан",
                    ok = hasMessages,
                    detail = if (hasMessages) "Найден" else "Отсутствует",
                )
            )

            // 3б. Канал оповещений безопасности создан.
            val hasAlerts = channels.any { it.id == CHANNEL_SECURITY_ALERTS }
            items.add(
                PushHealthItem(
                    title = "Канал оповещений безопасности создан",
                    ok = hasAlerts,
                    detail = if (hasAlerts) "Найден" else "Отсутствует",
                )
            )

            // 3в. Заблокированные каналы (importance == IMPORTANCE_NONE).
            val blocked =
                channels.filter { it.importance == NotificationManager.IMPORTANCE_NONE }
            val blockedDetail =
                if (blocked.isEmpty()) "Все каналы активны"
                else "Заблокированы: " + blocked.joinToString(", ") { it.id }
            items.add(
                PushHealthItem(
                    title = "Заблокированные каналы",
                    ok = blocked.isEmpty(),
                    detail = blockedDetail,
                )
            )
        }

        // #PUSH-CHECK 4. Полноэкранный показ (heads-up) — API 34+.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val fsi = nm.canUseFullScreenIntent()
            items.add(
                PushHealthItem(
                    title = "Полноэкранный показ (heads-up)",
                    ok = fsi,
                    detail = if (fsi) "Разрешён" else "Ограничен системой",
                )
            )
        }

        // #PUSH-CHECK 5. Исключение из энергосбережения (Doze) — влияет на
        // фоновый приём сообщений: без исключения система может будить сокет
        // редко и push-сообщения будут приходить с задержкой.
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val ignoring = pm.isIgnoringBatteryOptimizations(context.packageName)
        items.add(
            PushHealthItem(
                title = "Исключение из энергосбережения (Doze)",
                ok = ignoring,
                detail = if (ignoring) "Исключено"
                else "Ограничено (влияет на фоновый приём сообщений)",
            )
        )

        return items
    }

    /**
     * #PUSH-CHECK: отправить тест-уведомление в канал "messages".
     * Гейт: без исключений молча выходим, если уведомления отключены
     * (глобальный флаг, все API) или на API 33+ не выдано POST_NOTIFICATIONS.
     */
    fun sendTestNotification(context: Context) {
        val nm = NotificationManagerCompat.from(context)

        // Гейт 1: уведомления отключены в системе (все API).
        if (!nm.areNotificationsEnabled()) return

        // Гейт 2: runtime-разрешение POST_NOTIFICATIONS (API 33+).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notif =
            NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                .setSmallIcon(R.drawable.ic_notification)  // тот же ресурс, что в MessageNotifier.showNotification
                .setContentTitle("Тест push-уведомления")
                .setContentText(
                    "Проверка в " +
                        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                )
                .setAutoCancel(true)
                .build()

        nm.notify("push_test", System.currentTimeMillis().toInt(), notif)
    }
}
