package app.pontocerto.update

import app.pontocerto.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Versão publicada no GitHub Releases. */
data class Release(val version: String, val apkUrl: String, val pageUrl: String, val notes: String)

/**
 * Procura uma versão mais nova nas releases do GitHub. Exige repositório público:
 * num privado a API responde 404 e o aviso simplesmente não aparece.
 */
object UpdateChecker {
    const val REPO = "ti-auto-norte/ponto-certo"
    const val RELEASES_PAGE = "https://github.com/$REPO/releases/latest"

    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    /** Instalado pela Play Store: atualizações vêm só pela loja. */
    val enabled: Boolean get() = BuildConfig.STORE != "play"

    suspend fun check(current: String = BuildConfig.VERSION_NAME): Release? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$REPO/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@runCatching null
                parse(r.body!!.string())?.takeIf { isNewer(it.version, current) }
            }
        }.getOrNull()
    }

    fun parse(json: String): Release? {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val assets = o.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
        return Release(
            version = o.optString("tag_name").removePrefix("v"),
            apkUrl = apk.optString("browser_download_url"),
            pageUrl = o.optString("html_url", RELEASES_PAGE),
            notes = o.optString("body"),
        )
    }

    /** "1.10.0" > "1.9.3"; ignora sufixos não numéricos. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").split(".").map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
