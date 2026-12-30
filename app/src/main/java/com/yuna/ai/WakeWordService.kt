package com.yuna.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import java.util.Locale

class WakeWordService : Service() {
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private val channelId = "yuna_voice"

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("YUNA ovozni tinglayapti")
            .setContentText("To‘xtatish uchun bildirishnomani bosing va ilovaga kiring.")
            .setContentIntent(open).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(21, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(21, notification)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) { listening = true }
                override fun onResults(results: android.os.Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (words.any { it.lowercase(Locale.ROOT).contains("hey yuna") || it.lowercase(Locale.ROOT).trim() == "yuna" }) {
                        val openIntent = Intent(this@WakeWordService, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        val pending = PendingIntent.getActivity(this@WakeWordService, 22, openIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                        val nm = getSystemService(NotificationManager::class.java)
                        nm.notify(22, NotificationCompat.Builder(this@WakeWordService, channelId)
                            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("YUNA chaqirildi")
                            .setContentText("Suhbatni ochish uchun bosing").setContentIntent(pending).setAutoCancel(true).build())
                    }
                    restart()
                }
                override fun onError(error: Int) { restart() }
                override fun onBeginningOfSpeech() {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    val words = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (words.any { it.lowercase(Locale.ROOT).contains("hey yuna") }) {
                        getSystemService(NotificationManager::class.java).notify(22,
                            NotificationCompat.Builder(this@WakeWordService, channelId)
                                .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("YUNA chaqirildi")
                                .setContentText("Suhbatni ochish uchun bosing").setAutoCancel(true).build())
                    }
                }
                override fun onRmsChanged(rmsdB: Float) {}
            })
            restart()
        }
    }

    private fun restart() {
        if (listening) {
            listening = false
            recognizer?.cancel()
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { recognizer?.startListening(intent) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channelId, "YUNA Voice Assistant", NotificationManager.IMPORTANCE_LOW))
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onDestroy() { recognizer?.destroy(); recognizer = null; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
}
