package com.yuna.ai

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

/**
 * Safe on-device shortcuts. These open Android screens/apps; they do not silently
 * change protected system settings or perform actions on the user's behalf.
 */
object LocalCommands {
    fun execute(context: Context, raw: String): String? {
        val text = raw.lowercase(Locale.ROOT).trim()
        val intent = when {
            listOf("wifi sozlam", "wi-fi sozlam", "wi fi sozlam", "вайфай настрой").any { text.contains(it) } ->
                Intent(Settings.ACTION_WIFI_SETTINGS)
            listOf("bluetooth sozlam", "блютуз настрой").any { text.contains(it) } ->
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            listOf("telefon sozlam", "settingsni och", "sozlamalarni och", "настройки открой").any { text.contains(it) } ->
                Intent(Settings.ACTION_SETTINGS)
            listOf("budilnik", "alarm och", "будильник").any { text.contains(it) } ->
                Intent(AlarmClock.ACTION_SHOW_ALARMS)
            listOf("kalendarni och", "calendar och", "календарь открой").any { text.contains(it) } ->
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            listOf("kamerani och", "kamera och", "камеру открой").any { text.contains(it) } ->
                Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            else -> null
        }
        if (intent != null) {
            return try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Bajarildi. Kerakli Android ilovasi yoki sozlamasi ochildi."
            } catch (_: Exception) {
                "Bu funksiya ushbu qurilmada mavjud emas yoki ochishga ruxsat berilmadi."
            }
        }

        val appPrefix = listOf("ilovani och ", "och ilova ", "open app ", "открой приложение ")
            .firstOrNull { text.startsWith(it) } ?: return null
        val requested = text.removePrefix(appPrefix).trim()
        if (requested.isBlank()) return "Qaysi ilovani ochay?"
        return try {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val matches = pm.queryIntentActivities(launcher, 0)
            val found = matches.firstOrNull {
                it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(requested)
            }
            val launch = found?.activityInfo?.packageName?.let(pm::getLaunchIntentForPackage)
            if (launch == null) "“$requested” nomli o‘rnatilgan ilova topilmadi."
            else {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                "Bajarildi. $requested ilovasi ochildi."
            }
        } catch (_: Exception) {
            "Ilovani ochib bo‘lmadi."
        }
    }
}
