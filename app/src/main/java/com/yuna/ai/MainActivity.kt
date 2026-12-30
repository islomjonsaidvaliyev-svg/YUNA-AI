package com.yuna.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.Locale
import kotlinx.coroutines.launch

private val Night = Color(0xFF080D18)
private val Panel = Color(0xFF111B2B)
private val Cyan = Color(0xFF54D8F5)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var speechCallback: ((String) -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!phrase.isNullOrBlank()) speechCallback?.invoke(phrase)
        speechCallback = null
    }
    private val prefs by lazy {
        val key = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(this, "yuna_secure", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        permissionLauncher.launch(permissions.toTypedArray())
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, background = Night, surface = Panel,
                onBackground = Color.White, onSurface = Color.White)) {
                YunaScreen(
                    endpoint = prefs.getString("endpoint", "") ?: "",
                    model = prefs.getString("model", "") ?: "",
                    savedKey = prefs.getString("api_key", "") ?: "",
                    saveConfig = { endpoint, apiKey, model ->
                        prefs.edit().putString("endpoint", endpoint.trim())
                            .putString("api_key", apiKey.trim()).putString("model", model.trim()).apply()
                    },
                    ask = { prompt ->
                        LocalCommands.execute(this, prompt) ?: ApiClient.chat(
                            prefs.getString("endpoint", "") ?: "",
                            prefs.getString("api_key", "") ?: "",
                            prefs.getString("model", "") ?: "", prompt
                        )
                    },
                    speak = { say(it) },
                    listen = { callback ->
                        speechCallback = callback
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "YUNA ga ayting")
                        }
                        runCatching { speechLauncher.launch(intent) }
                    },
                    setWake = { enabled ->
                        if (enabled) {
                            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                ContextCompat.startForegroundService(this, Intent(this, WakeWordService::class.java))
                            } else permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        } else stopService(Intent(this, WakeWordService::class.java))
                    }
                )
            }
        }
    }

    private fun say(text: String) {
        if (tts == null) tts = TextToSpeech(this, this)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yuna-response")
    }
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault()
    }
    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun YunaScreen(
    endpoint: String, model: String, savedKey: String,
    saveConfig: (String, String, String) -> Unit,
    ask: suspend (String) -> String,
    speak: (String) -> Unit,
    listen: ((String) -> Unit) -> Unit,
    setWake: (Boolean) -> Unit
) {
    var configured by remember { mutableStateOf(savedKey.isNotBlank() && endpoint.isNotBlank() && model.isNotBlank()) }
    var url by remember { mutableStateOf(endpoint) }
    var key by remember { mutableStateOf(savedKey) }
    var modelName by remember { mutableStateOf(model) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wakeOn by remember { mutableStateOf(false) }
    val messages = remember { mutableStateListOf("YUNA" to "Salom! Men YUNA. Sizga qanday yordam beray?") }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF101D32), Night)))) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("YUNA", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text("PERSONAL AI ASSISTANT", style = MaterialTheme.typography.labelSmall, color = Cyan)
                }
                Surface(shape = CircleShape, color = Color(0xFF17364A)) {
                    Text("●", color = Cyan, modifier = Modifier.padding(12.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            if (!configured) {
                Text("Birinchi sozlash", style = MaterialTheme.typography.titleLarge)
                Text("OpenAI-compatible API ma’lumotlarini kiriting.", color = Color.LightGray)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(url, { url = it }, label = { Text("API endpoint") },
                    placeholder = { Text("https://.../v1/chat/completions") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(key, { key = it }, label = { Text("API key") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(modelName, { modelName = it }, label = { Text("Model nomi") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Button(onClick = {
                    if (url.startsWith("https://") && key.isNotBlank() && modelName.isNotBlank()) {
                        saveConfig(url, key, modelName)
                        configured = true
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Saqlash va boshlash") }
                Text("API kaliti qurilmada shifrlangan holda saqlanadi.", color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Suhbat", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { configured = false }) {
                        Icon(Icons.Default.Settings, null); Text(" API")
                    }
                }
                Surface(color = Panel.copy(alpha = .8f), shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(messages) { item ->
                            Column(horizontalAlignment = if (item.first == "Siz") Alignment.End else Alignment.Start) {
                                Text(item.first, color = Cyan, style = MaterialTheme.typography.labelSmall)
                                Surface(color = if (item.first == "Siz") Color(0xFF17364A) else Color(0xFF1A2638),
                                    shape = RoundedCornerShape(16.dp)) {
                                    Text(item.second, modifier = Modifier.padding(12.dp), color = Color.White)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(input, { input = it }, modifier = Modifier.weight(1f),
                        placeholder = { Text("YUNA ga yozing...") }, maxLines = 3)
                    IconButton(onClick = { listen { input = if (input.isBlank()) it else "$input $it" } }) {
                        Icon(Icons.Default.Mic, "Ovoz bilan yozish", tint = Cyan)
                    }
                    IconButton(enabled = input.isNotBlank() && !busy, onClick = {
                        val prompt = input.trim()
                        input = ""
                        messages += ("Siz" to prompt)
                        busy = true
                        scope.launch {
                            val answer = runCatching { ask(prompt) }
                                .getOrElse { "Xatolik: ${it.message ?: "API bilan aloqa yo‘q"}" }
                            messages += ("YUNA" to answer)
                            speak(answer)
                            busy = false
                        }
                    }) { Icon(Icons.Default.Send, "Yuborish", tint = Cyan) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hey YUNA tinglash", color = Color.LightGray)
                        Text(if (wakeOn) "Mikrofon xizmati faol" else "Faqat tugma orqali yoqiladi",
                            color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = wakeOn, onCheckedChange = { enabled ->
                        wakeOn = enabled
                        setWake(enabled)
                    })
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
