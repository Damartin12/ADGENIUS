package com.adgenius.ai

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

object SupabaseRepository {
    private const val BASE_URL = "https://fptbeszwjgnyunkvnkeh.supabase.co"
    private const val API_KEY = "sb_publishable_usDmr0WwBCsck50Ogw3mfw_g4c1wZqB"
    private const val PREFS = "adgenius_supabase"
    private const val TOKEN = "access_token"
    private const val REFRESH = "refresh_token"
    private const val USER_ID = "user_id"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    data class AuthResult(val userId: String, val message: String)

    fun currentUserId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(USER_ID, null)

    private fun accessToken(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null)

    private fun request(path: String, method: String, context: Context? = null,
                        body: String? = null, contentType: String = "application/json",
                        extraHeaders: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(BASE_URL + path)
            .addHeader("apikey", API_KEY)
            .addHeader("Accept", "application/json")
        if (context != null) {
            val token = accessToken(context) ?: throw IllegalStateException("Faça login novamente.")
            builder.addHeader("Authorization", "Bearer $token")
        } else {
            builder.addHeader("Authorization", "Bearer $API_KEY")
        }
        extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
        val requestBody = body?.toRequestBody(contentType.toMediaType())
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: ByteArray(0).toRequestBody(null))
            "PATCH" -> builder.patch(requestBody ?: ByteArray(0).toRequestBody(null))
            "DELETE" -> builder.delete(requestBody)
            else -> throw IllegalArgumentException("Método inválido")
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try { JSONObject(text).optString("msg").ifBlank {
                    JSONObject(text).optString("message").ifBlank { text }
                } } catch (_: Exception) { text }
                throw IllegalStateException("Supabase (${response.code}): $message")
            }
            return text
        }
    }

    fun signIn(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/token?grant_type=password", email, password)

    fun signUp(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/signup", email, password)

    private fun authenticate(context: Context, path: String, email: String, password: String): AuthResult {
        val json = JSONObject().put("email", email).put("password", password)
        val response = request(path, "POST", body = json.toString())
        val data = JSONObject(response)
        val user = data.optJSONObject("user") ?: data
        val userId = user.optString("id")
        val token = data.optString("access_token")
        if (userId.isBlank() || token.isBlank()) {
            throw IllegalStateException("Conta criada. Confirme seu e-mail e depois entre no aplicativo.")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(USER_ID, userId)
            .putString(TOKEN, token)
            .putString(REFRESH, data.optString("refresh_token"))
            .apply()
        return AuthResult(userId, "Login realizado.")
    }

    fun signOut(context: Context) {
        try { request("/auth/v1/logout", "POST", context) } catch (_: Exception) {}
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun loadAds(context: Context): JSONArray {
        val result = request("/rest/v1/ads?select=id,product_name,title,body,tags,channel,created_at&order=created_at.desc",
            "GET", context)
        return JSONArray(result)
    }

    fun saveAd(context: Context, product: String, title: String, body: String,
               tags: String, channel: String, photoPath: String? = null) {
        val userId = currentUserId(context) ?: throw IllegalStateException("Faça login novamente.")
        val row = JSONObject()
            .put("user_id", userId)
            .put("product_name", product)
            .put("title", title)
            .put("body", body)
            .put("tags", tags)
            .put("channel", channel)
        if (photoPath != null) row.put("photo_path", photoPath)
        request("/rest/v1/ads", "POST", context, row.toString(),
            extraHeaders = mapOf("Prefer" to "return=minimal"))
    }

    fun uploadPhoto(context: Context, uri: Uri, resolver: android.content.ContentResolver): String {
        val userId = currentUserId(context) ?: throw IllegalStateException("Faça login novamente.")
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Não foi possível ler a foto.")
        val mime = resolver.getType(uri) ?: "image/jpeg"
        val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
        val path = "$userId/${UUID.randomUUID()}.$ext"
        val token = accessToken(context) ?: throw IllegalStateException("Faça login novamente.")
        val request = Request.Builder()
            .url("$BASE_URL/storage/v1/object/product-photos/$path")
            .addHeader("apikey", API_KEY)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", mime)
            .addHeader("x-upsert", "false")
            .post(bytes.toRequestBody(mime.toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Falha ao enviar foto (${response.code}): $text")
        }
        return path
    }ge com.adgenius.ai

import android.content.Context
import android.net.Uri
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

object SupabaseRepository {
    private const val BASE_URL = "https://fptbeszwjgnyunkvnkeh.supabase.co"
    private const val API_KEY = "sb_publishable_usDmr0WwBCsck50Ogw3mfw_g4c1wZqB"
    private const val PREFS = "adgenius_supabase"
    private const val TOKEN = "access_token"
    private const val REFRESH = "refresh_token"
    private const val USER_ID = "user_id"
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    data class AuthResult(val userId: String, val message: String)

    fun currentUserId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(USER_ID, null)

    private fun accessToken(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null)

    private fun request(path: String, method: String, context: Context? = null,
                        body: String? = null, contentType: String = "application/json",
                        extraHeaders: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(BASE_URL + path)
            .addHeader("apikey", API_KEY)
            .addHeader("Accept", "application/json")
        if (context != null) {
            val token = accessToken(context) ?: throw IllegalStateException("Faça login novamente.")
            builder.addHeader("Authorization", "Bearer $token")
        } else {
            builder.addHeader("Authorization", "Bearer $API_KEY")
        }
        extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
        val requestBody = body?.toRequestBody(contentType.toMediaType())
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: ByteArray(0).toRequestBody(null))
            "PATCH" -> builder.patch(requestBody ?: ByteArray(0).toRequestBody(null))
            "DELETE" -> builder.delete(requestBody)
            else -> throw IllegalArgumentException("Método inválido")
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try { JSONObject(text).optString("msg").ifBlank {
                    JSONObject(text).optString("message").ifBlank { text }
                } } catch (_: Exception) { text }
                throw IllegalStateException("Supabase (${response.code}): $message")
            }
            return text
        }
    }

    fun signIn(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/token?grant_type=password", email, password)

    fun signUp(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/signup", email, password)

    private fun authenticate(context: Context, path: String, email: String, password: String): AuthResult {
        val json = JSONObject().put("email", email).put("password", password)
        val response = request(path, "POST", body = json.toString())
        val data = JSONObject(response)
        val user = data.optJSONObject("user") ?: data
        val userId = user.optString("id")
        val token = data.optString("access_token")
        if (userId.isBlank() || token.isBlank()) {
            throw IllegalStateException("Conta criada. Confirme seu e-mail e depois entre no aplicativo.")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(USER_ID, userId)
            .putString(TOKEN, token)
            .putString(REFRESH, data.optString("refresh_token"))
            .apply()
        return AuthResult(userId, "Login realizado.")
    }

    fun signOut(context: Context) {
        try { request("/auth/v1/logout", "POST", context) } catch (_: Exception) {}
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun loadAds(context: Context): JSONArray {
        val result = request("/rest/v1/ads?select=id,product_name,title,body,tags,channel,created_at&order=created_at.desc",
            "GET", context)
        return JSONArray(result)
    }

    fun saveAd(context: Context, product: String, title: String, body: String,
               tags: String, channel: String, photoPath: String? = null) {
        val userId = currentUserId(context) ?: throw IllegalStateException("Faça login novamente.")
        val row = JSONObject()
            .put("user_id", userId)
            .put("product_name", product)
            .put("title", title)
            .put("body", body)
            .put("tags", tags)
            .put("channel", channel)
        if (photoPath != null) row.put("photo_path", photoPath)
        request("/rest/v1/ads", "POST", context, row.toString(),
            extraHeaders = mapOf("Prefer" to "return=minimal"))
    }

    fun uploadPhoto(context: Context, uri: Uri, resolver: android.content.ContentResolver): String {
        val userId = currentUserId(context) ?: throw IllegalStateException("Faça login novamente.")
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Não foi possível ler a foto.")
        val mime = resolver.getType(uri) ?: "image/jpeg"
        val ext = when (mime) { "image/png" -> "png"; "image/webp" -> "webp"; else -> "jpg" }
        val path = "$userId/${UUID.randomUUID()}.$ext"
        request("/storage/v1/object/product-photos/$path", "POST", context,
            body = bytes.toString(Charsets.ISO_8859_1), contentType = mime,
            extraHeaders = mapOf("x-upsert" to "false"))
        return path
    }
}
