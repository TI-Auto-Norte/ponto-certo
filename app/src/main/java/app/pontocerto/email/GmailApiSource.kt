package app.pontocerto.email

import android.accounts.Account
import android.content.Context
import android.util.Base64
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Lê o Gmail pela API REST, com token obtido via Google Identity (AuthorizationClient).
 * Exige um OAuth Client ID do tipo Android no Google Cloud (ver README).
 */
class GmailApiSource(
    private val context: Context,
    private val email: String,
) : MailSource {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
        private const val BASE = "https://gmail.googleapis.com/gmail/v1/users/me"

        fun request(email: String?): AuthorizationRequest {
            val b = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE)))
            if (!email.isNullOrBlank()) b.setAccount(Account(email, "com.google"))
            return b.build()
        }

        /**
         * Converte a pasta escolhida em termo de busca do Gmail. Vazio = sem restrição
         * (todos os e-mails, exceto spam e lixeira).
         */
        fun gmailLabelQuery(folder: String): String? {
            val f = folder.trim()
            if (f.isEmpty()) return null
            return when (f.uppercase()) {
                "INBOX", "CAIXA DE ENTRADA" -> "in:inbox"
                else -> "label:" + f.lowercase().replace(Regex("[\\s/&()]+"), "-")
            }
        }

        suspend fun authorize(context: Context, email: String?): AuthorizationResult =
            Identity.getAuthorizationClient(context).authorize(request(email)).await()
    }

    private suspend fun token(): String {
        val result = authorize(context, email)
        if (result.hasResolution()) {
            throw ConsentRequiredException(result.pendingIntent!!)
        }
        return result.accessToken ?: throw MailConfigException("Não foi possível obter o token do Google")
    }

    override var searchedIn: String? = null
        private set

    override suspend fun fetch(since: Instant, filter: MailFilter, limit: Int): List<MailMessage> {
        val token = token()
        return withContext(Dispatchers.IO) {
            val q = buildString {
                append("after:").append(since.epochSecond)
                val senders = filter.senderTerms
                if (senders.isNotEmpty()) append(" from:(").append(senders.joinToString(" OR ")).append(")")
                gmailLabelQuery(filter.folder)?.let { append(' ').append(it) }
            }
            val ids = mutableListOf<String>()
            var pageToken: String? = null
            do {
                val url = "$BASE/messages".toHttpUrl().newBuilder()
                    .addQueryParameter("q", q)
                    .addQueryParameter("maxResults", "100")
                    .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                    .build()
                val json = get(url.toString(), token)
                val arr = json.optJSONArray("messages")
                if (arr != null) for (i in 0 until arr.length()) ids += arr.getJSONObject(i).getString("id")
                pageToken = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
            } while (pageToken != null && ids.size < limit)
            searchedIn = "Gmail, busca: $q"

            ids.take(limit).mapNotNull { id -> runCatching { message(id, token, filter) }.getOrNull() }
        }
    }

    override suspend fun listFolders(): List<String> {
        val token = token()
        return withContext(Dispatchers.IO) {
            val arr = get("$BASE/labels", token).optJSONArray("labels") ?: return@withContext emptyList()
            val system = setOf("INBOX")
            (0 until arr.length()).map { arr.getJSONObject(it) }
                .filter { it.optString("type") == "user" || it.optString("id") in system }
                .map { it.optString("name") }
                .sortedWith(compareBy({ it != "INBOX" }, { it.lowercase() }))
        }
    }

    private fun message(id: String, token: String, filter: MailFilter): MailMessage? {
        val json = get("$BASE/messages/$id?format=full", token)
        val payload = json.getJSONObject("payload")
        val headers = payload.optJSONArray("headers")
        var from = ""
        var subject = ""
        if (headers != null) for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            when (h.getString("name").lowercase()) {
                "from" -> from = h.getString("value")
                "subject" -> subject = h.getString("value")
            }
        }
        if (!filter.matches(from, subject)) return null

        val texts = mutableListOf<String>()
        collect(id, payload, token, texts)
        val received = Instant.ofEpochMilli(json.optString("internalDate").toLongOrNull() ?: System.currentTimeMillis())
        return MailMessage("gmail:$id", from, subject, received, texts)
    }

    private fun collect(msgId: String, part: JSONObject, token: String, out: MutableList<String>) {
        val mime = part.optString("mimeType")
        val body = part.optJSONObject("body")
        when {
            mime.startsWith("multipart/") -> {
                val parts = part.optJSONArray("parts")
                if (parts != null) for (i in 0 until parts.length()) collect(msgId, parts.getJSONObject(i), token, out)
            }
            mime == "text/plain" || mime == "text/html" -> {
                body?.optString("data")?.takeIf { it.isNotEmpty() }?.let { out += String(decode(it), Charsets.UTF_8) }
            }
            mime == "application/pdf" || part.optString("filename").endsWith(".pdf", true) -> {
                val bytes = body?.optString("data")?.takeIf { it.isNotEmpty() }?.let(::decode)
                    ?: body?.optString("attachmentId")?.takeIf { it.isNotEmpty() }?.let { attId ->
                        decode(get("$BASE/messages/$msgId/attachments/$attId", token).getString("data"))
                    }
                bytes?.let { PdfText.extract(context, it) }?.let { out += it }
            }
        }
    }

    private fun decode(data: String): ByteArray = Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private fun get(url: String, token: String): JSONObject {
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 401) throw MailConfigException("Sessão do Google expirada; toque em Conectar novamente")
                throw MailConfigException("Gmail respondeu ${resp.code}: ${body.take(160)}")
            }
            return JSONObject(body)
        }
    }
}
