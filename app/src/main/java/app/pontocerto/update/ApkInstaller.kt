package app.pontocerto.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.pontocerto.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Atualização da versão do GitHub: baixa o APK na pasta interna do app (não vai para Downloads),
 * abre o instalador e apaga o arquivo depois que a versão nova estiver instalada.
 */
object ApkInstaller {
    private const val FILE = "PontoCerto-update.apk"
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates")

    /** Baixa o APK; [onProgress] recebe 0–100 (ou -1 se o tamanho for desconhecido). */
    suspend fun download(ctx: Context, url: String, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val d = dir(ctx).apply { mkdirs() }
        val part = File(d, "$FILE.part")
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val body = r.body ?: error("resposta vazia")
            val total = body.contentLength()
            var done = 0L
            var last = -2
            body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val p = if (total > 0) (done * 100 / total).toInt() else -1
                        if (p != last) { last = p; withContext(Dispatchers.Main) { onProgress(p) } }
                    }
                }
            }
        }
        File(d, FILE).also { f -> f.delete(); if (!part.renameTo(f)) error("não foi possível salvar o arquivo") }
    }

    /** O Android exige liberar "Instalar apps desconhecidos" para o Ponto Certo uma única vez. */
    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** O APK já baixado, se ainda não foi instalado. */
    fun pending(ctx: Context): File? = File(dir(ctx), FILE).takeIf { it.exists() }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * Apaga o APK quando a versão dele já está instalada (ou é inválido) e qualquer download
     * interrompido. Roda a cada abertura do app.
     */
    fun cleanup(ctx: Context) {
        val d = dir(ctx)
        if (!d.exists()) return
        File(d, "$FILE.part").delete()
        val f = File(d, FILE)
        if (f.exists()) {
            @Suppress("DEPRECATION")
            val info = runCatching { ctx.packageManager.getPackageArchiveInfo(f.path, 0) }.getOrNull()
            @Suppress("DEPRECATION")
            val code = info?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() }
            if (code == null || code <= BuildConfig.VERSION_CODE) f.delete()
        }
    }
}
