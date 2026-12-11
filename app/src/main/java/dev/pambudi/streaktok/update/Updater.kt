package dev.pambudi.streaktok.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** The newest published GitHub Release, with the APK and its `.apk.sha256` asset. */
data class Release(
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val shaUrl: String?,
) {
    /** What to show the user: "1.1.0" for `v1.1.0`, "build 15" for CI builds tagged `build-15`. */
    val label: String
        get() = buildNumber?.let { "build $it" } ?: tag.removePrefix("v")

    /** Run number of a `build-N` release (every push to main), or null for a version tag. */
    val buildNumber: Int?
        get() = tag.removePrefix("build-").takeIf { tag.startsWith("build-") }?.toIntOrNull()
}

class ChecksumMismatch : IOException("checksum mismatch")
class MissingChecksum : IOException("no .sha256 asset")

/**
 * Updates StreakTok from GitHub Releases: no store, no extra library. Everything here blocks, so
 * call it off the main thread.
 */
object Updater {
    private const val REPO = "GilangPambudi/streaktok"

    /** Returns null when the repo has no release with an APK. */
    fun latest(): Release? {
        val json = JSONObject(get("https://api.github.com/repos/$REPO/releases/latest", api = true).readText())
        val assets = json.getJSONArray("assets")
        var apk: String? = null
        var sha: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.getString("name")
            when {
                name.endsWith(".apk") -> apk = a.getString("browser_download_url")
                name.endsWith(".apk.sha256") -> sha = a.getString("browser_download_url")
            }
        }
        return apk?.let { Release(json.getString("tag_name"), json.optString("body"), it, sha) }
    }

    /**
     * Whether [release] is newer than the running app. Version tags (`v1.2.0`) compare with
     * versionName; CI builds (`build-N`) compare their run number with versionCode, which CI sets
     * to the same run number.
     */
    fun isNewer(release: Release, versionName: String, versionCode: Int): Boolean =
        release.buildNumber?.let { it > versionCode } ?: isNewer(release.tag.removePrefix("v"), versionName)

    /** True when [remote] ("1.2.0") is newer than [current] ("1.1.0", "1.1.0-debug"). */
    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val r = parts(remote)
        val c = parts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val d = r.getOrElse(i) { 0 } - c.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Downloads the APK into cacheDir/update with progress 0..100, then checks its SHA-256. */
    fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File {
        val shaUrl = release.shaUrl ?: throw MissingChecksum()
        val expected = get(shaUrl).readText().trim().substringBefore(' ').lowercase()
        val dir = File(context.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = get(release.apkUrl)
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    done += n
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt()
                        if (pct != last) { last = pct; onProgress(pct) }
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            file.delete()
            throw ChecksumMismatch()
        }
        return file
    }

    /** Hands the APK to Android; [UpdateReceiver] opens the confirm screen. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Android 12+ fills the status extras in, so the PendingIntent has to be mutable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val intent = Intent(context, UpdateReceiver::class.java).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(context, id, intent, flags)
            session.commit(pi.intentSender)
        }
    }

    private fun get(url: String, api: Boolean = false): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true // release assets redirect to objects.githubusercontent.com
            setRequestProperty("User-Agent", "StreakTok")
            if (api) setRequestProperty("Accept", "application/vnd.github+json")
            if (responseCode !in 200..299) throw IOException("HTTP $responseCode")
        }

    private fun HttpURLConnection.readText() = inputStream.bufferedReader().use { it.readText() }
}
