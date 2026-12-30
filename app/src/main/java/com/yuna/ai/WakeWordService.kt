package com.yuna.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.pm.ServiceInfo

/**
 * User-enabled foreground wake-word listener.
 * Uses the Android speech recognition service; offline operation depends on
 * the recognizer and language pack installed on the device.
 */
class WakeWordService : Service() {
    companion object {
        const val ACTION_WAKE = "com.yuna.ai.ACTION_WAKE_WORD"
        const val ACTION_RESUME = "com.yuna.ai.ACTION_RESUME_WAKE_LISTENER"
        private const val CHANNEL_ID = "yuna_voice_listener"
        private const val NOTIFICATION_ID = 4107
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var pausedForCommand = false
    private var destroyed = false
    private var wakeSent = false

    private val resumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_RESUME && !destroyed) {
                pausedForCommand = false
                wakeSent = false
                handler.postDelayed({ startRecognition() }, 700)
                updateNotification("Hey YUNA iborasini tinglayapman")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = IntentFilter(ACTION_RESUME)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(resumeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(resumeReceiver, filter)
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            recognizer?.setRecognitionListener(listener)
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Hey YUNA iborasini tinglayapman")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        handler.postDelayed({ startRecognition() }, 800)
        return START_STICKY
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { updateNotification("Hey YUNA deb ayting") }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            if (!pausedForCommand && !destroyed) handler.postDelayed({ startRecognition() }, 900)
        }
        override fun onResults(results: Bundle?) {
            val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            detectWakePhrase(phrase)
            if (!pausedForCommand && !destroyed) handler.postDelayed({ startRecognition() }, 650)
        }
        override fun onPartialResults(results: Bundle?) {
            val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            detectWakePhrase(phrase)
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun detectWakePhrase(text: String) {
        val normalized = text.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (!wakeSent && (normalized.contains("Hey YUNA") || normalized.contains("hey jervis") || normalized.contains("hey yuna") || normalized.contains("hey aris") || normalized.contains("hey airis"))) {
            wakeSent = true
            pausedForCommand = true
            runCatching { recognizer?.cancel() }
            updateNotification("Uyg‘otish aniqlandi — buyruqni ayting")
            sendBroadcast(Intent(ACTION_WAKE).setPackage(packageName))
        }
    }

    private fun startRecognition() {
        if (destroyed || pausedForCommand) return
        val speech = recognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        runCatching {
            speech.cancel()
            speech.startListening(intent)
        }.onFailure {
            if (!destroyed) handler.postDelayed({ startRecognition() }, 1500)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "YUNA voice listener", NotificationManager.IMPORTANCE_LOW)
            channel.description = "YUNA mikrofoni faol bo‘lganda ko‘rinadigan bildirishnoma"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("YUNA — Hey YUNA")
                .setContentText(message)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("YUNA — Hey YUNA")
                .setContentText(message)
                .setOngoing(true)
                .build()
        }
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onDestroy() {
        destroyed = true
        handler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(resumeReceiver) }
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
