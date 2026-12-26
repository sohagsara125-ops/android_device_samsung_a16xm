package com.samsung.a16xm.assistant

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = false)
data class OllamaChatRequest(
    val model: String,
    val messages: List<OllamaMessage>,
    val stream: Boolean = false,
)

@JsonClass(generateAdapter = false)
data class OllamaMessage(
    val role: String,
    val content: String,
)

@JsonClass(generateAdapter = false)
data class OllamaChatResponse(
    val message: OllamaMessage?,
)

class OllamaClient {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    fun chat(serverUrl: String, model: String, messages: List<OllamaMessage>): String {
        val baseUrl = serverUrl.trim().trimEnd('/')
        val requestJson = moshi.adapter(OllamaChatRequest::class.java).toJson(
            OllamaChatRequest(model, messages, false),
        )
        val request = Request.Builder()
            .url("$baseUrl/api/chat")
            .post(requestJson.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("LAN model error ${response.code}: $body")
            }
            val result = moshi.adapter(OllamaChatResponse::class.java).fromJson(body)
                ?: throw IllegalStateException("Invalid Ollama response")
            return result.message?.content ?: "No response from the model."
        }
    }
}
