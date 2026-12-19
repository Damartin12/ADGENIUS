package com.adgenius.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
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
    // Publishable client key only. Never replace this with a service-role or secret key.
    private const val API_KEY = "sb_publishable_usDmr0WwBCsck50Ogw3mfw_g4c1wZqB"
    private const val PREFS = "adgenius_supabase"
    private const val TOKEN = "access_token"
    private const val REFRESH = "refresh_token"
    private const val USER_ID = "user_id"
    private const val MAX_PHOTO_BYTES = 10 * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    data class AuthResult(val userId: String)
    data class CreditResult(
        val allowed: Boolean,
        val plan: String,
        val used: Int,
        val limit: Int,
        val remaining: Int
    )

    fun currentUserId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(USER_ID, null)

    private fun storedAccessToken(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null)

    private fun storedRefreshToken(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(REFRESH, null)

    private fun saveSession(context: Context, data: JSONObject) {
        val user = data.optJSONObject("user") ?: JSONObject()
        val userId = user.optString("id")
        val access = data.optString("access_token")
        val refresh = data.optString("refresh_token")
        if (userId.isBlank() || access.isBlank() || refresh.isBlank()) {
            throw IllegalStateException(
                "Cadastro recebido. Se a confirmação de e-mail estiver ativa, confirme o endereço e entre novamente."
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(USER_ID, userId)
            .putString(TOKEN, access)
            .putString(REFRESH, refresh)
            .apply()
    }

    private fun errorMessage(code: Int, text: String): String {
        val detail = try {
            val json = JSONObject(text)
            json.optString("msg").ifBlank {
                json.optString("message").ifBlank {
                    json.optString("error_description").ifBlank { json.optString("error").ifBlank { text } }
                }
            }
        } catch (_: Exception) {
            text
        }
        return "Supabase ($code): ${detail.ifBlank { "erro sem detalhes" }}"
    }

    private fun execute(
        path: String,
        method: String,
        bearer: String,
        body: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): Pair<Int, String> {
        val builder = Request.Builder().url(BASE_URL + path)
            .addHeader("apikey", API_KEY)
            .addHeader("Authorization", "Bearer $bearer")
            .addHeader("Accept", "application/json")
        extraHeaders.forEach { (key, value) -> builder.addHeader(key, value) }
        val requestBody = body?.toRequestBody("application/json; charset=utf-8".toMediaType())
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: ByteArray(0).toRequestBody(null))
            "DELETE" -> builder.delete()
            else -> throw IllegalArgumentException("Método HTTP inválido.")
        }
        client.newCall(builder.build()).execute().use { response ->
            return response.code to response.body?.string().orEmpty()
        }
    }

    @Synchronized
    private fun refreshSession(context: Context): String {
        val refresh = storedRefreshToken(context)
            ?: throw IllegalStateException("Sua sessão expirou. Entre novamente.")
        val payload = JSONObject().put("refresh_token", refresh)
        val (code, text) = execute(
            "/auth/v1/token?grant_type=refresh_token",
            "POST",
            API_KEY,
            payload.toString()
        )
        if (code !in 200..299) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            throw IllegalStateException("Sua sessão expirou. Entre novamente.")
        }
        val data = JSONObject(text)
        val userId = currentUserId(context)
            ?: throw IllegalStateException("Sessão inválida. Entre novamente.")
        val access = data.optString("access_token")
        val newRefresh = data.optString("refresh_token").ifBlank { refresh }
        if (access.isBlank()) {
            throw IllegalStateException("Não foi possível renovar sua sessão. Entre novamente.")
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(USER_ID, userId)
            .putString(TOKEN, access)
            .putString(REFRESH, newRefresh)
            .apply()
        return access
    }

    private fun request(
        path: String,
        method: String,
        context: Context? = null,
        body: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val token = if (context != null) {
            storedAccessToken(context) ?: throw IllegalStateException("Faça login novamente.")
        } else API_KEY

        var (code, text) = execute(path, method, token, body, extraHeaders)
        if (code == 401 && context != null) {
            val renewed = refreshSession(context)
            val retry = execute(path, method, renewed, body, extraHeaders)
            code = retry.first
            text = retry.second
        }
        if (code !in 200..299) throw IllegalStateException(errorMessage(code, text))
        return text
    }

    fun signIn(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/token?grant_type=password", email, password)

    fun signUp(context: Context, email: String, password: String): AuthResult =
        authenticate(context, "/auth/v1/signup", email, password)

    private fun authenticate(
        context: Context,
        path: String,
        email: String,
        password: String
    ): AuthResult {
        val payload = JSONObject().put("email", email).put("password", password)
        val (code, text) = execute(path, "POST", API_KEY, payload.toString())
        if (code !in 200..299) throw IllegalStateException(errorMessage(code, text))
        val data = JSONObject(text)
        saveSession(context, data)
        return AuthResult(currentUserId(context)!!)
    }

    fun signOut(context: Context) {
        try {
            request("/auth/v1/logout", "POST", context)
        } catch (_: Exception) {
            // Always clear the local session, even if the network is unavailable.
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun loadAds(context: Context): JSONArray {
        val result = request(
            "/rest/v1/ads?select=id,product_name,title,body,tags,channel,created_at&order=created_at.desc",
            "GET",
            context
        )
        return JSONArray(result)
    }

    fun saveAd(
        context: Context,
        product: String,
        title: String,
        body: String,
        tags: String,
        channel: String,
        photoPath: String? = null
    ) {
        val userId = currentUserId(context)
            ?: throw IllegalStateException("Faça login novamente.")
        val row = JSONObject()
            .put("user_id", userId)
            .put("product_name", product)
            .put("title", title)
            .put("body", body)
            .put("tags", tags)
            .put("channel", channel)
        if (photoPath != null) row.put("photo_path", photoPath)
        request(
            "/rest/v1/ads",
            "POST",
            context,
            row.toString(),
            mapOf("Prefer" to "return=minimal")
        )
    }

    fun consumeGenerationCredit(context: Context, kind: String = "ad"): CreditResult {
        require(kind == "ad" || kind == "video") { "Tipo de geração inválido." }
        val result = JSONObject(
            request(
                "/rest/v1/rpc/consume_generation_credit",
                "POST",
                context,
                JSONObject().put("p_kind", kind).toString()
            )
        )
        return CreditResult(
            allowed = result.optBoolean("allowed"),
            plan = result.optString("plan", "free"),
            used = result.optInt("used"),
            limit = result.optInt("limit"),
            remaining = result.optInt("remaining")
        )
    }

    fun generateAd(
        context: Context,
        product: String,
        details: String,
        channel: String,
        tone: String,
        imageUri: Uri?,
        resolver: android.content.ContentResolver
    ): JSONObject {
        val payload = JSONObject()
            .put("productName", product)
            .put("details", details)
            .put("channel", channel)
            .put("tone", tone)

        if (imageUri != null) {
            val mime = resolver.getType(imageUri)?.lowercase()
            if (mime !in setOf("image/jpeg", "image/png", "image/webp")) {
                throw IllegalArgumentException("Formato não suportado. Use JPG, PNG ou WEBP.")
            }
            val bytes = resolver.openInputStream(imageUri)?.use { input ->
                val data = input.readBytes()
                if (data.isEmpty() || data.size > 3 * 1024 * 1024) {
                    throw IllegalArgumentException("Para a análise por IA, use uma foto de até 3 MB.")
                }
                data
            } ?: throw IllegalStateException("Não foi possível ler a foto.")
            payload.put("imageBase64", Base64.encodeToString(bytes, Base64.NO_WRAP))
            payload.put("mimeType", mime)
        }

        return JSONObject(
            request(
                "/functions/v1/generate-ad",
                "POST",
                context,
                payload.toString()
            )
        )
    }

    fun uploadPhoto(
        context: Context,
        uri: Uri,
        resolver: android.content.ContentResolver
    ): String {
        val userId = currentUserId(context)
            ?: throw IllegalStateException("Faça login novamente.")
        val mime = resolver.getType(uri)?.lowercase()
        if (mime !in setOf("image/jpeg", "image/png", "image/webp")) {
            throw IllegalArgumentException("Formato não suportado. Use JPG, PNG ou WEBP.")
        }
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val data = input.readBytes()
            if (data.isEmpty() || data.size > MAX_PHOTO_BYTES) {
                throw IllegalArgumentException("A foto deve ter até 10 MB.")
            }
            data
        } ?: throw IllegalStateException("Não foi possível ler a foto.")

        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val path = "$userId/${UUID.randomUUID()}.$extension"
        val mediaType = mime!!.toMediaType()

        fun upload(token: String): Pair<Int, String> {
            val upload = Request.Builder()
                .url("$BASE_URL/storage/v1/object/product-photos/$path")
                .addHeader("apikey", API_KEY)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", mime)
                .addHeader("x-upsert", "false")
                .post(bytes.toRequestBody(mediaType))
                .build()
            client.newCall(upload).execute().use { response ->
                return response.code to response.body?.string().orEmpty()
            }
        }

        var (code, detail) = upload(
            storedAccessToken(context) ?: throw IllegalStateException("Faça login novamente.")
        )
        if (code == 401) {
            code = upload(refreshSession(context)).first
            if (code !in 200..299) detail = "A sessão expirou durante o envio."
        }
        if (code !in 200..299) {
            throw IllegalStateException("Falha ao enviar foto ($code): $detail")
        }
        return path
    }
}
