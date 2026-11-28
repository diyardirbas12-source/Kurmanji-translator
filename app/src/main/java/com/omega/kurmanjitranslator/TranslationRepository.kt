package com.omega.kurmanjitranslator

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class TranslationResult(
    val transcript: String,
    val arabicSrt: String?,
    val englishSrt: String?
)

class TranslationRepository(private val context: Context) {
    // Replace with your deployed HTTPS API endpoint before using the app.
    private val baseUrl = "https://YOUR_SERVER_HOST"
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.MINUTES)
        .writeTimeout(20, TimeUnit.MINUTES)
        .build()

    fun translate(uri: Uri, arabic: Boolean, english: Boolean): TranslationResult {
        val temp = File.createTempFile("kurmanji_upload_", ".media", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "تعذر قراءة الملف المحدد" }.use { source ->
                    temp.outputStream().use { target -> source.copyTo(target) }
                }
            }
            val mediaBody = temp.asRequestBody("application/octet-stream".toMediaType())
            val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", "media_upload", mediaBody)
                .addFormDataPart("arabic", arabic.toString().toRequestBody())
                .addFormDataPart("english", english.toString().toRequestBody())
                .build()
            val request = Request.Builder().url("$baseUrl/v1/translate").post(multipart).build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                check(response.isSuccessful) { "فشل الخادم (${response.code}): $body" }
                val json = JSONObject(body)
                return TranslationResult(
                    json.getString("transcript"),
                    json.optString("arabic_srt").takeIf { it.isNotBlank() && it != "null" },
                    json.optString("english_srt").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        } finally { temp.delete() }
    }
}
