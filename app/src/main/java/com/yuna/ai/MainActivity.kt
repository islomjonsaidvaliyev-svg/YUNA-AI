package com.yuna.ai

import android.Manifest
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private val night = Color(0xFF050A14)
private val panel = Color(0xFF0B192B)
private val cyan = Color(0xFF38DFFF)
private val blue = Color(0xFF168BFF)
private val dim = Color(0xFF8AA7C8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val master = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        val prefs = EncryptedSharedPreferences.create(
            this, "yuna_secure", master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        setContent { YunaApp(prefs) }
    }
}

private data class ChatLine(val role: String, val text: String)

@Composable
private fun YunaApp(prefs: android.content.SharedPreferences) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
    var setup by remember { mutableStateOf(apiKey.isBlank()) }
    var settings by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var wakeEnabled by remember { mutableStateOf(prefs.getBoolean("wake_enabled", false)) }
    var autoSendVoice by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("TIZIM TAYYOR") }
    val scope = rememberCoroutineScope()
    val history = remember {
        mutableStateListOf<ChatLine>().apply {
            runCatching {
                val array = JSONArray(prefs.getString("chat_history", "[]"))
                for (i in 0 until minOf(array.length(), 40)) {
                    val item = array.getJSONObject(i)
                    add(ChatLine(item.optString("role"), item.optString("text")))
                }
            }
        }
    }
    fun persistHistory() {
        val array = JSONArray()
        history.takeLast(40).forEach { array.put(JSONObject().put("role", it.role).put("text", it.text)) }
        prefs.edit().putString("chat_history", array.toString()).apply()
    }

    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) {
                // Uzbek voice availability depends on the speech engine installed on the phone.
            }
        }
    }
    DisposableEffect(tts) {
        onDispose { tts.stop(); tts.shutdown() }
    }
    fun speak(text: String) {
        val languageResult = tts.setLanguage(Locale("uz", "UZ"))
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.language = Locale.getDefault()
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yuna-response")
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    DisposableEffect(recognizer) {
        onDispose { recognizer?.destroy() }
    }
    val wakePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
            wakeEnabled = true
            prefs.edit().putBoolean("wake_enabled", true).apply()
            status = "HEY YUNA FAOL"
        } else status = "MIKROFON RUXSATI KERAK"
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "uz-UZ")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            runCatching { recognizer?.startListening(intent) }
            listening = recognizer != null
            status = if (recognizer == null) "OVOZ XIZMATI TOPILMADI" else "TINGLAYAPMAN..."
        } else status = "MIKROFON RUXSATI BERILMAGAN"
    }
    DisposableEffect(context, recognizer) {
        val wakeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == WakeWordService.ACTION_WAKE) {
                    status = "HEY YUNA ANIQLANDI"
                    speak("Ha, eshitaman")
                    val listenIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "uz-UZ")
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    }
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        runCatching { recognizer?.startListening(listenIntent) }
                        listening = recognizer != null
                        status = "BUYRUQNI ESHITYAPMAN..."
                    }, 1100)
                }
            }
        }
        val filter = IntentFilter(WakeWordService.ACTION_WAKE)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(wakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") context.registerReceiver(wakeReceiver, filter)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true; status = "TINGLAYAPMAN..." }
            override fun onBeginningOfSpeech() { status = "GAPIRING..." }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false; status = "QAYTA ISHLANYAPTI..." }
            override fun onError(error: Int) { listening = false; status = "OVOZ ANIQLANMADI — QAYTA URINING" }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    input = spoken
                    if (wakeEnabled) autoSendVoice = true
                }
                status = if (spoken.isNullOrBlank()) "OVOZ ANIQLANMADI" else if (wakeEnabled) "YUNA BUYRUQNI BAJARYAPTI..." else "MATN TAYYOR — YUBORISHNI BOSING"
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) input = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            runCatching { context.unregisterReceiver(wakeReceiver) }
            recognizer?.cancel()
        }
    }

    fun sendMessage(raw: String) {
        val prompt = raw.trim()
        if (prompt.isEmpty() || loading) return
        input = ""
        history.add(ChatLine("user", prompt))
        val localAnswer = scheduleLocalReminder(context, prompt) ?: executeLocalCommand(context, prompt)
        if (localAnswer != null) {
            history.add(ChatLine("assistant", localAnswer))
            persistHistory()
            status = "BUYRUQ BAJARILDI"
            if (prefs.getBoolean("voice_reply", true)) speak(localAnswer)
            if (wakeEnabled) {
                context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME).setPackage(context.packageName))
            }
            return
        }
        persistHistory()
        loading = true
        status = "YUNA TAHLIL QILMOQDA..."
        scope.launch {
            val requestHistory = history.toList()
            val answer = withContext(Dispatchers.IO) { sendToYuna(endpoint, apiKey, model, requestHistory) }
            history.add(ChatLine("assistant", answer))
            persistHistory()
            loading = false
            status = "TIZIM TAYYOR"
            if (prefs.getBoolean("voice_reply", true)) speak(answer)
            // The wake listener pauses while the user speaks a command. Resume it
            // after the response so "Hey YUNA" can be used again.
            if (wakeEnabled) {
                context.sendBroadcast(Intent(WakeWordService.ACTION_RESUME).setPackage(context.packageName))
            }
        }
    }

    // Restore the opt-in wake listener when the app is opened again.
    LaunchedEffect(Unit) {
        if (wakeEnabled && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
            }.onFailure {
                status = "HEY YUNA XIZMATINI ISHGA TUSHIRIB BO‘LMADI"
            }
        }
    }

    LaunchedEffect(autoSendVoice, input) {
        if (autoSendVoice && input.isNotBlank() && !loading) {
            val command = input
            autoSendVoice = false
            sendMessage(command)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = cyan, background = night, surface = panel)) {
        Surface(Modifier.fillMaxSize(), color = night) {
            if (setup || settings) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text("YUNA", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                    Text("INTELLIGENCE SYSTEM", color = cyan, fontSize = 10.sp, letterSpacing = 3.sp)
                    Spacer(Modifier.height(22.dp))
                    Text("API ulanishi", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Bir marta sozlang. Keyingi safar YUNA sozlamalarni eslab qoladi.", color = dim, fontSize = 13.sp)
                    Spacer(Modifier.height(18.dp))
                    ApiField("API ENDPOINT", endpoint, { endpoint = it }, "https://api.openai.com/v1/chat/completions")
                    ApiField("MODEL", model, { model = it }, "Model ID")
                    ApiField("API KEY", apiKey, { apiKey = it }, "API kalit", secret = true)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            prefs.edit().putString("endpoint", endpoint.trim()).putString("key", apiKey.trim()).putString("model", model.trim()).apply()
                            setup = false; settings = false
                        },
                        enabled = isSafeHttpsEndpoint(endpoint) && apiKey.isNotBlank() && apiKey.length <= 4096 && model.isNotBlank() && model.length <= 120,
                        modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)
                    ) { Text("CONNECT YUNA", fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp) }
                    if (!setup) TextButton(onClick = { settings = false }) { Text("ORTGA") }
                    Spacer(Modifier.height(8.dp))
                    Text("Kalit Android EncryptedSharedPreferences orqali shifrlanadi. Faqat HTTPS endpoint ishlatiladi.", color = dim, fontSize = 10.sp)
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("YUNA", color = Color.White, fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                            Text("PERSONAL INTELLIGENCE", color = dim, fontSize = 9.sp, letterSpacing = 2.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).background(Color(0xFF39E59B), CircleShape))
                            Spacer(Modifier.width(5.dp))
                            Text("READY", color = Color(0xFF39E59B), fontSize = 9.sp)
                            IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Sozlamalar", tint = cyan) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    YunaCore(status, listening)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("HEY YUNA", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Text(if (wakeEnabled) "Fon rejimida tinglash yoqilgan" else "Uyg‘otish iborasini tinglash o‘chiq",
                                color = dim, fontSize = 9.sp)
                        }
                        Switch(checked = wakeEnabled, onCheckedChange = { enabled ->
                            if (enabled) {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
                                    wakeEnabled = true
                                    prefs.edit().putBoolean("wake_enabled", true).apply()
                                } else wakePermission.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                context.stopService(Intent(context, WakeWordService::class.java))
                                wakeEnabled = false
                                prefs.edit().putBoolean("wake_enabled", false).apply()
                                status = "HEY YUNA O‘CHIRILDI"
                            }
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("NEURAL INTERFACE", color = dim, fontSize = 10.sp, letterSpacing = 2.sp)
                        TextButton(onClick = { history.clear(); persistHistory() }) { Text("CHATNI TOZALASH", fontSize = 9.sp) }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (history.isEmpty()) item {
                            Text("Assalomu alaykum. Men YUNA. O‘zbek tilida savol bering yoki mikrofon tugmasidan foydalaning.",
                                color = Color(0xFFDCEBFA), modifier = Modifier.padding(8.dp), fontSize = 14.sp)
                        }
                        items(history) { line ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.role == "user") Arrangement.End else Arrangement.Start) {
                                Surface(color = if (line.role == "user") Color(0xFF103B61) else panel,
                                    shape = RoundedCornerShape(15.dp), modifier = Modifier.widthIn(max = 320.dp)) {
                                    Text(line.text, color = Color(0xFFEAF5FF), modifier = Modifier.padding(12.dp), fontSize = 14.sp)
                                }
                            }
                        }
                        if (loading) item { Text("YUNA javob tayyorlamoqda...", color = cyan, fontSize = 12.sp) }
                    }
                    if (input.isNotBlank()) Text(input, color = Color(0xFFB9D5F1), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    Row(Modifier.fillMaxWidth().background(panel, RoundedCornerShape(22.dp)).padding(horizontal = 5.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "uz-UZ")
                                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                                    }
                                    runCatching { recognizer?.startListening(intent) }
                                    listening = recognizer != null
                                    status = "TINGLAYAPMAN..."
                                } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        ) { Icon(if (listening) Icons.Default.MicOff else Icons.Default.Mic, "Ovozli kiritish", tint = if (listening) Color(0xFFFF647C) else cyan) }
                        androidx.compose.foundation.text.BasicTextField(
                            value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f).padding(9.dp),
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                            decorationBox = { inner -> if (input.isEmpty()) Text("YUNA ga gapiring yoki yozing...", color = dim, fontSize = 12.sp); inner() }
                        )
                        IconButton(enabled = input.isNotBlank() && !loading, onClick = { sendMessage(input) }) {
                            Icon(Icons.Default.Send, "Yuborish", tint = cyan)
                        }
                    }
                    Text("Ovoz tanish sifati Android qurilmadagi speech service'ga bog‘liq.", color = dim, fontSize = 9.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp))
                }
            }
        }
    }
}

@Composable
private fun YunaCore(status: String, listening: Boolean) {
    val infinite = rememberInfiniteTransition(label = "yuna-core")
    val rotation by infinite.animateFloat(0f, 360f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "ring")
    val pulse by infinite.animateFloat(0.94f, 1.04f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    Box(Modifier.fillMaxWidth().height(226.dp).clip(RoundedCornerShape(26.dp))
        .background(Brush.radialGradient(listOf(Color(0xFF102F54), Color(0xFF09182B), night))), contentAlignment = Alignment.Center) {
        Box(Modifier.size(174.dp).graphicsLayer { rotationZ = rotation; scaleX = pulse; scaleY = pulse }
            .border(1.dp, cyan.copy(alpha = .55f), CircleShape).padding(9.dp)
            .border(1.dp, blue.copy(alpha = .7f), CircleShape).padding(9.dp)
            .border(1.dp, cyan.copy(alpha = .35f), CircleShape))
        Box(Modifier.size(112.dp).background(Brush.radialGradient(listOf(Color(0xFF37DFFF), Color(0xFF1465A6), Color(0xFF07172B))), CircleShape)
            .border(1.dp, Color.White.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Hub, null, tint = Color.White, modifier = Modifier.size(48.dp))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (listening) "VOICE INPUT ACTIVE" else "YUNA CORE • ACTIVE", color = cyan, fontSize = 10.sp, letterSpacing = 2.sp)
            Text(status, color = dim, fontSize = 9.sp)
        }
    }
}

@Composable
private fun ApiField(label: String, value: String, onValue: (String) -> Unit, hint: String, secret: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, color = cyan, fontSize = 10.sp, letterSpacing = 1.sp)
        OutlinedTextField(value, onValue, modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(hint, color = dim) },
            visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = cyan, unfocusedBorderColor = Color(0xFF29415C)))
    }
}

private suspend fun sendToYuna(endpoint: String, key: String, model: String, history: List<ChatLine>): String {
    if (!isSafeHttpsEndpoint(endpoint) || key.isBlank() || key.length > 4096 || model.isBlank() || model.length > 120) {
        return "API sozlamalari noto‘g‘ri. HTTPS endpoint, model va API kalitini tekshiring."
    }
    return try {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content",
            "Sen YUNA nomli foydali, aniq va muloyim AI yordamchisan. Foydalanuvchi qaysi tilda yozsa, shu tilda javob ber. O‘zbekcha savollarga tabiiy, ravon o‘zbek tilida, lotin yozuvida javob ber. Bilmagan narsangni to‘qib chiqarmagin."))
        history.takeLast(30).forEach { line ->
            if (line.role == "user" || line.role == "assistant") {
                messages.put(JSONObject().put("role", line.role).put("content", line.text.take(6000)))
            }
        }
        val payload = JSONObject().put("model", model).put("messages", messages).put("temperature", 0.65)
            .toString().toRequestBody("application/json".toMediaType())
        val client = OkHttpClient.Builder()
            .callTimeout(45, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val request = Request.Builder().url(endpoint.trim()).header("Authorization", "Bearer $key").post(payload).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return "API so‘rovi bajarilmadi (HTTP ${response.code}). Endpoint, model va API kalitini tekshiring."
            val responseBuffer = okio.Buffer()
            response.body?.source()?.read(responseBuffer, 128_000)
            val raw = responseBuffer.readUtf8()
            JSONObject(raw).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
                ?.takeIf { it.isNotBlank() }?.take(8000) ?: "API javobida matn topilmadi."
        }
    } catch (_: Exception) {
        "API bilan xavfsiz ulanish amalga oshmadi. Internet, HTTPS endpoint, model va API kalitini tekshiring."
    }
}
