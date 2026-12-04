package com.chatora.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal data class ChatoraRelease(val code: Long, val url: String, val size: Long, val digest: String)

internal class ChatoraUpdates(private val context: Context) {
    companion object {
        private const val REPO = "hazhanhasani/CHATORA"
        private const val RELEASES = "https://api.github.com/repos/$REPO/releases/latest"
        private const val CERT = "eb071145d08826779f7c26d44b419f12a6beb24c21927a90f0c12b5c0dd92d2e"
        private const val MAX_SIZE = 80L * 1024 * 1024
    }
    private val http = OkHttpClient.Builder().callTimeout(3, TimeUnit.MINUTES).followSslRedirects(false).build()
    private val main = Handler(Looper.getMainLooper())
    private var active: Call? = null
    var release by mutableStateOf<ChatoraRelease?>(null); private set
    var message by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set

    @Suppress("DEPRECATION")
    private fun installedCode(): Long {
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
    }

    private fun readRelease(json: JSONObject): ChatoraRelease? {
        check(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
        val tag = json.getString("tag_name")
        val version = ChatoraUpdateStatus.releaseCode(tag) ?: error("Unknown release channel")
        if (version <= installedCode()) return null
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") != "CHATORA.apk" || a.optString("state") != "uploaded") continue
            val url = a.getString("browser_download_url")
            val digest = a.optString("digest").removePrefix("sha256:")
            val size = a.optLong("size")
            check(url == "https://github.com/$REPO/releases/download/$tag/CHATORA.apk")
            check(digest.matches(Regex("[a-f0-9]{64}")) && size in 1..MAX_SIZE)
            return ChatoraRelease(version, url, size, digest)
        }
        error("APK unavailable")
    }

    fun check(manual: Boolean) {
        if (busy) return
        val request = Request.Builder().url(RELEASES).header("Accept", "application/vnd.github+json").build()
        run(request, { response ->
            val published = ChatoraUpdateStatus.hasPublishedChannel(response.code)
            val update = if (!published) null else {
                val body = response.body ?: error("No response")
                val data = body.source()
                check(!data.request(256L * 1024))
                readRelease(JSONObject(data.readUtf8()))
            }
            val apply: () -> Unit = {
                release=update
                message=if (update == null && manual) ChatoraUpdateStatus.noUpdateMessage(published) else ""
            }
            apply
        }, if (manual) "بررسی به‌روزرسانی ممکن نشد." else "")
    }

    fun install() {
        val update = release ?: return
        if (busy) return
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            message="پس از دادن مجوز نصب به چتورا، دوباره «نصب به‌روزرسانی» را بزنید."
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
            return
        }
        val dir = File(context.cacheDir, "updates")
        val tmp = File(dir, "download.tmp")
        val apk = File(dir, "CHATORA.apk")
        message="در حال دانلود به‌روزرسانی…"
        run(Request.Builder().url(update.url).build(), { response ->
            try {
                check(response.isSuccessful)
                if (!dir.exists()) check(dir.mkdirs())
                val digest = MessageDigest.getInstance("SHA-256")
                val total = (response.body ?: error("No APK")).byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(32768)
                        var count = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            count += n
                            check(count <= update.size)
                            digest.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                        }
                        count
                    }
                }
                check(total == update.size && digest.digest().hex() == update.digest)
                check(apk.delete() || !apk.exists())
                check(tmp.renameTo(apk))
                verifyApk(apk, update)
            } catch (e: Exception) {
                tmp.delete(); apk.delete()
                throw e
            }
            val launch: () -> Unit = {
                val handedOff = runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
                    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(intent)
                }.isSuccess
                message=if (handedOff)
                    "نصب را در پنجرهٔ اندروید تأیید کنید." else "برنامهٔ نصب اندروید باز نشد."
            }
            launch
        }, "دانلود یا بررسی اصالت به‌روزرسانی موفق نبود.")
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(apk: File, update: ChatoraRelease) {
        val modern = Build.VERSION.SDK_INT >= 28
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath,
            if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
            ?: error("Invalid APK")
        val code = if (modern) info.longVersionCode else info.versionCode.toLong()
        val signatures = if (modern) info.signingInfo?.apkContentsSigners else info.signatures
        check(info.packageName == context.packageName && code == update.code && code > installedCode())
        check(signatures?.singleOrNull()?.let { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() } == CERT)
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun run(request: Request, process: (Response) -> (() -> Unit), failure: String) {
        busy=true
        val call = http.newCall(request)
        active=call
        call.enqueue(object : Callback {
            private fun complete(action: (() -> Unit)?) {
                main.post {
                    if (active !== call) return@post
                    active=null; busy=false
                    if (action == null) message=failure else action()
                }
            }
            override fun onFailure(call: Call, e: IOException) = complete(null)
            override fun onResponse(call: Call, response: Response) = complete(
                runCatching { response.use(process) }.getOrNull()
            )
        })
    }

    fun close() { active?.cancel(); active=null; main.removeCallbacksAndMessages(null) }
}
