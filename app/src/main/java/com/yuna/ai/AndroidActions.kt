package com.yuna.ai

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import java.text.Normalizer
import java.util.Calendar

private fun normalizeCommand(value: String): String =
    Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('ʻ', '\'')
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9' ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

/** Executes only reversible, low-risk on-device commands. Returns null if not recognized. */
fun executeLocalCommand(context: Context, raw: String): String? {
    val command = normalizeCommand(raw)
    fun openSettings(action: String, label: String): String = runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "$label sozlamalari ochildi."
    }.getOrElse { "$label sozlamalarini ochib bo‘lmadi: ${it.localizedMessage ?: "xatolik"}" }

    if (command.contains("wifi") && listOf("och", "sozlama", "settings", "yoq").any { command.contains(it) }) {
        return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi")
    }
    if (command.contains("bluetooth") && listOf("och", "sozlama", "settings", "yoq").any { command.contains(it) }) {
        return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth")
    }
    if (command == "sozlamalar" || command.contains("telefon sozlamalarini och")) {
        return openSettings(Settings.ACTION_SETTINGS, "Telefon")
    }

    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    if (command.contains("ovoz") && listOf("pasaytir", "kamaytir", "past").any { command.contains(it) }) {
        audio.adjustVolume(AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
        return "Ovoz balandligi pasaytirildi."
    }
    if (command.contains("ovoz") && listOf("kotar", "oshir", "baland").any { command.contains(it) }) {
        audio.adjustVolume(AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
        return "Ovoz balandligi oshirildi."
    }
    if (command.contains("ovoz") && (command.contains("mute") || command.contains("ochir"))) {
        audio.adjustVolume(AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
        return "Ovoz o‘chirildi."
    }

    if (listOf("ilovalarimni korsat", "ilovalarni korsat", "qanday ilovalar bor", "ilovalar royxati").any { command.contains(it) }) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = context.packageManager.queryIntentActivities(launcher, 0)
            .map { it.loadLabel(context.packageManager).toString() }
            .distinct()
            .sorted()
            .take(30)
        return if (apps.isEmpty()) "Ishga tushiriladigan ilovalar topilmadi."
        else "Telefoningizdagi ishga tushiriladigan ilovalar:\n" + apps.joinToString("\n")
    }

    val openMatch = Regex("^(?:hey yuna )?(.+?)(?:'ni|ni|\\s+ni)?\\s+(?:och|ochib ber|ishga tushir)$").find(command)
    if (openMatch != null) {
        val requested = openMatch.groupValues[1].trim()
        if (requested.isNotBlank()) {
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val matches = context.packageManager.queryIntentActivities(launcher, 0).filter {
                normalizeCommand(it.loadLabel(context.packageManager).toString()) == requested
            }
            if (matches.size > 1) return "Bir nechta mos ilova topildi. Ilovaning to‘liq nomini ayting."
            val match = matches.singleOrNull()
            if (match != null) {
                return runCatching {
                    val launch = context.packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
                        ?: return@runCatching "Bu ilovani ochish uchun launcher topilmadi."
                    context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "${match.loadLabel(context.packageManager)} ochildi."
                }.getOrElse { "Ilovani ochib bo‘lmadi." }
            }
            return "${openMatch.groupValues[1]} nomli aniq ilova topilmadi. Ilova nomini to‘liq ayting."
        }
    }

    return null
}

/** Creates a local reminder alarm. Notification display still depends on Android notification permission. */
fun scheduleLocalReminder(context: Context, raw: String): String? {
    val command = normalizeCommand(raw)
    if (!command.contains("eslat") && !command.contains("reminder")) return null
    val time = Regex("(bugun|ertaga).*?soat\\s*(\\d{1,2})(?::(\\d{2}))?").find(command) ?: return null
    val hour = time.groupValues[2].toIntOrNull() ?: return "Eslatma vaqti noto‘g‘ri ko‘rsatilgan."
    val minute = time.groupValues[3].ifBlank { "0" }.toIntOrNull() ?: 0
    if (hour !in 0..23 || minute !in 0..59) return "Soatni 00:00–23:59 oralig‘ida kiriting."

    val calendar = Calendar.getInstance().apply {
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        if (time.groupValues[1] == "ertaga" || timeInMillis <= System.currentTimeMillis()) {
            add(Calendar.DAY_OF_YEAR, 1)
        }
    }
    val message = raw.substringAfter("eslatma", "").replace(Regex("(?i)\\b(qoy|qo'y|qo‘ying|qoying|ber|bering)\\b"), "")
        .trim().ifBlank { "Rejalashtirilgan eslatma" }
    val requestCode = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
    val alarmIntent = Intent(context, ReminderReceiver::class.java).putExtra("message", message)
    val pending = PendingIntent.getBroadcast(
        context, requestCode, alarmIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending)
    val formatted = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(calendar.time)
    return "Eslatma qo‘yildi: $formatted. Bildirishnomalar ruxsati yoqilgan bo‘lishi kerak."
}
