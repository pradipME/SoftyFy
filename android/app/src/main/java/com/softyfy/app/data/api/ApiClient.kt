package com.softyfy.app.data.api

import com.softyfy.app.BuildConfig
import com.softyfy.app.util.Constants.API_BASE
import com.softyfy.app.util.Constants.TUNNEL_SKIP_HEADER
import com.softyfy.app.util.Constants.TUNNEL_SKIP_VALUE
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

object ApiClient {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        // /get-stream can take up to ~55 s on the Termux backend when yt-dlp
        // falls back across YouTube player clients; never time out before it.
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header(TUNNEL_SKIP_HEADER, TUNNEL_SKIP_VALUE)
                .build()
            chain.proceed(request)
        }
        // Avoid logging URLs/search terms into logcat in signed release builds.
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
                )
            }
        }
        .build()

    fun get(path: String, params: Map<String, String?> = emptyMap()): String {
        val builder = fullUrl(path).newBuilder()
        params.forEach { (key, value) ->
            if (!value.isNullOrBlank()) builder.addQueryParameter(key, value)
        }
        return execute(Request.Builder().url(builder.build()).get().build())
    }

    /** For static files outside the Worker, e.g. the public version.json. */
    fun getAbsolute(url: String): String =
        execute(Request.Builder().url(url.toHttpUrl()).get().build())

    fun post(path: String, body: String): String {
        val requestBody = body.toRequestBody("application/json".toMediaType())
        return execute(Request.Builder().url(fullUrl(path)).post(requestBody).build())
    }

    fun delete(path: String, params: Map<String, String?> = emptyMap()): String {
        val builder = fullUrl(path).newBuilder()
        params.forEach { (key, value) ->
            if (!value.isNullOrBlank()) builder.addQueryParameter(key, value)
        }
        return execute(Request.Builder().url(builder.build()).delete().build())
    }

    private fun fullUrl(path: String) =
        (API_BASE.trimEnd('/') + path.ensureLeadingSlash()).toHttpUrl()

    private fun execute(request: Request): String {
        okHttp.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException("HTTP ${response.code}: ${body.take(200)}", response.code)
            }
            return body
        }
    }

    private fun String.ensureLeadingSlash(): String =
        if (startsWith("/")) this else "/$this"
}

class ApiException(message: String, val code: Int) : Exception(message)
