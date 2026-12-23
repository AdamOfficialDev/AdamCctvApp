package com.example.core.network

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.net.Inet4Address
import java.net.NetworkInterface

data class LocalNetworkInfo(
    val ipAddress: String?,
    val interfaceName: String?,
    val isHotspotLikely: Boolean
)

object NetworkMonitor {

    fun getLocalIpv4Info(): LocalNetworkInfo {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Triple<Int, String, String>>()

            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val addresses = iface.inetAddresses?.toList().orEmpty()
                for (addr in addresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                    val ip = addr.hostAddress ?: continue
                    val priority = when {
                        name.startsWith("wlan") -> 1
                        name.startsWith("ap") || name.startsWith("softap") || name.startsWith("swlan") -> 2
                        name.startsWith("eth") -> 3
                        name.startsWith("rndis") || name.startsWith("usb") -> 4
                        name.startsWith("tun") || name.startsWith("tap") || name.startsWith("ppp") -> 9
                        name.startsWith("rmnet") || name.startsWith("ccmni") -> 10
                        else -> 6
                    }
                    if (priority <= 6) {
                        candidates.add(Triple(priority, iface.name, ip))
                    }
                }
            }

            val best = candidates.minByOrNull { it.first }
            if (best != null) {
                val lowerName = best.second.lowercase()
                val isHotspot = lowerName.startsWith("ap") ||
                    lowerName.startsWith("softap") ||
                    lowerName.startsWith("swlan") ||
                    best.third.startsWith("192.168.43.") ||
                    best.third.startsWith("192.168.137.")
                LocalNetworkInfo(
                    ipAddress = best.third,
                    interfaceName = best.second,
                    isHotspotLikely = isHotspot
                )
            } else {
                LocalNetworkInfo(null, null, false)
            }
        } catch (_: Exception) {
            LocalNetworkInfo(null, null, false)
        }
    }

    fun getBatteryStatus(context: Context): Pair<Int, Boolean> {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) ((level * 100) / scale) else -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        } catch (_: Exception) {
            -1 to false
        }
    }
}
