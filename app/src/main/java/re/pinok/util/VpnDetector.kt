package re.pinok.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.NetworkInterface

// #VPN-WARN (2026-12-20) — детектор активного VPN-соединения.
// Методология (по убыванию надёжности):
//  1. Основная ветка: ConnectivityManager.allNetworks + getNetworkCapabilities,
//     поиск транспорта NetworkCapabilities.TRANSPORT_VPN — система сама сообщает
//     о любом активном VPN-туннеле (WireGuard, OpenVPN, встроенный VPN и т.п.).
//     allNetworks и TRANSPORT_VPN доступны с API 21, minSdk проекта = 24, поэтому
//     основная ветка выполняется на всех поддерживаемых устройствах.
//  2. Legacy-ветка (fallback, если ConnectivityService недоступен, вернул пустой
//     результат или бросил исключение): перебор NetworkInterface.getNetworkInterfaces()
//     с эвристикой по имени интерфейса — «tun0/tun1…», «ppp0…», либо имя содержит
//     «vpn». Типичные имена TUN-интерфейсов Android-VPN.
// Любой сбой ОС/драйвера трактуется как «VPN не обнаружен» (false), чтобы
// предупреждение не мешало пользователю из-за системной ошибки.
object VpnDetector {

    // #VPN-WARN (2026-12-20) — публичная точка входа: true, если найден активный VPN.
    fun isVpnActive(context: Context): Boolean {
        return detectViaConnectivityManager(context) || detectViaNetworkInterfaces()
    }

    // #VPN-WARN (2026-12-20) — основной способ: TRANSPORT_VPN у любой из системных сетей.
    private fun detectViaConnectivityManager(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return try {
            // allNetworks доступен с API 21 — при minSdk 24 guard по версии не нужен.
            cm.allNetworks.any { network ->
                val caps = cm.getNetworkCapabilities(network)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            }
        } catch (e: Exception) {
            false
        }
    }

    // #VPN-WARN (2026-12-20) — fallback: эвристика по именам интерфейсов (tun*/ppp*/*vpn*).
    private fun detectViaNetworkInterfaces(): Boolean {
        return try {
            val en = NetworkInterface.getNetworkInterfaces() ?: return false
            while (en.hasMoreElements()) {
                val name = en.nextElement()?.name?.lowercase() ?: continue
                if (name.startsWith("tun") || name.startsWith("ppp") || name.contains("vpn")) {
                    return true
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }
}
