package com.samsung.a16xm.assistant

import android.util.Base64
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = false)
data class GeminiInlineData(
    @Json(name = "mime_type") val mimeType: String,
    val data: String,
)

@JsonClass(generateAdapter = false)
data class GeminiPart(
    val text: String? = null,
    @Json(name = "inline_data") val inlineData: GeminiInlineData? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

@JsonClass(generateAdapter = false)
data class GeminiGenerationConfig(
    val temperature: Double = 0.7,
)

@JsonClass(generateAdapter = false)
data class GeminiChatRequest(
    val contents: List<GeminiContent>,
    @Json(name = "system_instruction") val systemInstruction: GeminiContent,
    @Json(name = "generationConfig") val generationConfig: GeminiGenerationConfig,
)

@JsonClass(generateAdapter = false)
data class GeminiResponsePart(
    val text: String? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiCandidate(
    val content: GeminiResponseContent?,
)

@JsonClass(generateAdapter = false)
data class GeminiResponseContent(
    val parts: List<GeminiResponsePart>? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiChatResponse(
    val candidates: List<GeminiCandidate>? = null,
    val error: GeminiError? = null,
)

@JsonClass(generateAdapter = false)
data class GeminiError(
    val message: String?,
)

class GeminiClient {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun generate(
        apiKey: String,
        model: String,
        prompt: String,
        imageBytes: ByteArray?,
        mimeType: String?,
    ): String {
        val parts = mutableListOf(GeminiPart(text = prompt))
        if (imageBytes != null && mimeType != null) {
            val encoded = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
            parts.add(GeminiPart(inlineData = GeminiInlineData(mimeType, encoded)))
        }

        val system = GeminiContent(
            parts = listOf(
                GeminiPart(
                    text = "তুমি একজন সাবধান Android ব্যক্তিগত সহকারী। " +
                        "সমর্থিত ডিভাইস action ঠিক এগুলো: open <app name>, home, recents, notifications, accessibility. " +
                        "ডিভাইস action সফল হয়েছে দাবি কোরো না, যতক্ষণ না app সেটি নিশ্চিত করে।",
                ),
            ),
        )
        val requestJson = moshi.adapter(GeminiChatRequest::class.java).toJson(
            GeminiChatRequest(
                contents = listOf(GeminiContent(role = "user", parts = parts)),
                systemInstruction = system,
                generationConfig = GeminiGenerationConfig(),
            ),
        )
        val encodedModel = URLEncoder.encode(model.trim(), StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "$encodedModel:generateContent?key=${apiKey.trim()}"
        val request = Request.Builder()
            .url(url)
            .post(requestJson.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsedError = moshi.adapter(GeminiChatResponse::class.java).fromJson(body)?.error
                throw IllegalStateException(parsedError?.message ?: "Gemini error ${response.code}")
            }
            val result = moshi.adapter(GeminiChatResponse::class.java).fromJson(body)
                ?: throw IllegalStateException("Gemini থেকে অবৈধ response")
            val text = result.candidates
                ?.firstOrNull()
                ?.content
                ?.parts
                ?.mapNotNull { it.text }
                ?.joinToString("")
                .orEmpty()
            return text.ifBlank { "Gemini কোনো উত্তর দেয়নি।" }
        }
    }
}
