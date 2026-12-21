package com.adgenius.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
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
    private const val KEY_ALIAS = "adgenius_session_aes_gcm_v1"
    private const val ENCRYPTED_PREFIX = "enc:v1:"
    private const val MAX_PHOTO_BYTES = 10 * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    data class AuthResult(val userId: String)
    data class CreditResult(
        val allowed: Boolean,
        val plan: String,
        val used: Int,
        val limit: Int,
        val remaining: Int
    )

    private fun sessionKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun protect(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sessionKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return ENCRYPTED_PREFIX + Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
    }

    private fun unprotect(value: String): String {
        require(value.startsWith(ENCRYPTED_PREFIX)) { "Formato de sessão inválido." }
        val packed = Base64.decode(value.removePrefix(ENCRYPTED_PREFIX), Base64.NO_WRAP)
        require(packed.size > 12) { "Sessão criptografada inválida." }
        val iv = packed.copyOfRange(0, 12)
        val encrypted = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, sessionKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    // Migrate legacy plaintext sessions once, then keep tokens encrypted with Android Keystore.
    private fun secureRead(context: Context, key: String): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(key, null) ?: return null
        if (!stored.startsWith(ENCRYPTED_PREFIX)) {
            val protected = protect(stored)
            prefs.edit().putString(key, protected).apply()
            return stored
        }
        return try {
            unprotect(stored)
        } catch (_: Exception) {
            prefs.edit().remove(TOKEN).remove(REFRESH).remove(USER_ID).apply()
            null
        }
    }

    private fun secureWrite(editor: android.content.SharedPreferences.Editor, key: String, value: String) {
        editor.putString(key, protect(value))
    }

    fun currentUserId(context: Context): String? = secureRead(context, USER_ID)

    private fun storedAccessToken(context: Context): String? = secureRead(context, TOKEN)

    private fun storedRefreshToken(context: Context): String? = secureRead(context, REFRESH)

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
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        secureWrite(editor, USER_ID, userId)
        secureWrite(editor, TOKEN, access)
        secureWrite(editor, REFRESH, refresh)
        editor.apply()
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
            "PATCH" -> builder.patch(requestBody ?: ByteArray(0).toRequestBody(null))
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
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        secureWrite(editor, USER_ID, userId)
        secureWrite(editor, TOKEN, access)
        secureWrite(editor, REFRESH, newRefresh)
        editor.apply()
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

    fun loadAccount(context: Context): JSONObject = JSONObject(request("/auth/v1/user", "GET", context))

    fun updateAccount(context: Context, displayName: String, email: String) {
        val payload = JSONObject().put("data", JSONObject().put("display_name", displayName))
        if (email.isNotBlank()) payload.put("email", email)
        request("/auth/v1/user", "PATCH", context, payload.toString())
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

    fun loadSubscription(context: Context): JSONObject {
        val result = request(
            "/rest/v1/user_subscriptions?select=plan_code,status,current_period_end&status=in.(active,trialing)&order=created_at.desc&limit=1",
            "GET",
            context
        )
        return JSONArray(result).optJSONObject(0) ?: JSONObject()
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
