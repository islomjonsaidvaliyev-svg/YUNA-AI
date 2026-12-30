package com.yuna.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object ApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    suspend fun chat(endpoint: String, apiKey: String, model: String, prompt: String): String = withContext(Dispatchers.IO) {
        require(endpoint.startsWith("https://")) { "Endpoint HTTPS bo‘lishi kerak." }
        require(apiKey.isNotBlank() && model.isNotBlank()) { "API sozlamalarini tekshiring." }
        val body = JSONObject().put("model", model)
            .put("messages", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url(endpoint).header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json").post(body).build()
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("HTTP ${response.code}: ${raw.take(300)}")
            val json = JSONObject(raw)
            json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                ?.optString("content")?.takeIf { it.isNotBlank() }
                ?: error("API javob formati qo‘llab-quvvatlanmadi.")
        }
    }
}
