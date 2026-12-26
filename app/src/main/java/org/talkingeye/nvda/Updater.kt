package org.talkingeye.nvda

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import org.json.JSONArray

/**
 * NVDA's updateCheck for this app: looks for a newer release, downloads it, and hands it to
 * Android to install. What the user sees of it is in [UpdateActivity].
 *
 * The releases are those of the project on GitHub. Nothing about the phone or its user is sent
 * along. A download counts only when it has the SHA-256 that GitHub published for it, and Android
 * itself refuses an update that is not signed with the key of the installed app.
 */
object Updater {

    private const val REPOSITORY = "herwigfelix/nvda-android"
    private const val RELEASES = "https://api.github.com/repos/$REPOSITORY/releases?per_page=20"
    private const val DOWNLOADS = "https://github.com/$REPOSITORY/releases/download/"

    private const val PREFS = "app_updates"
    private const val LAST_CHECK = "last_check"
    private const val DONT_REMIND = "dont_remind_version"
    private const val PENDING = "pending_version"
    private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

    internal val pool = Executors.newSingleThreadExecutor { Thread(it, "app-update") }

    /** Pending updates are announced once after a start, not every time the timer comes round. */
    private var startupDone = false

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** For NVDA's About text. */
    @JvmStatic
    fun currentVersion(): String = application()?.let { currentVersion(it) }.orEmpty()

    /** For NVDA's menu: the version that waits to be installed, or an empty string. */
    @JvmStatic
    fun pendingVersion(): String = application()?.let { pending(it) }.orEmpty()

    private fun application(): Context? = (Python.getPlatform() as? AndroidPlatform)?.application

    // Looking for a release

    /** The newer release there is, or null. Blocks; throws when the server cannot be asked. */
    internal fun check(context: Context): AppRelease? {
        val connection = open(RELEASES)
        val text = try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Server returned status ${connection.responseCode}")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        prefs(context).edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply()
        val found = AppRelease.newest(releases(JSONArray(text)), currentVersion(context))
        DiagnosticLog.add("update check: ${found?.version ?: "none"}")
        return found
    }

    private fun releases(json: JSONArray): List<AppRelease> = buildList {
        for (index in 0 until json.length()) {
            val release = json.getJSONObject(index)
            if (release.optBoolean("draft")) continue
            val assets = release.optJSONArray("assets") ?: continue
            for (position in 0 until assets.length()) {
                val asset = assets.getJSONObject(position)
                val url = asset.optString("browser_download_url")
                val digest = asset.optString("digest")
                if (!url.startsWith(DOWNLOADS) || !url.endsWith(".apk") || !digest.startsWith("sha256:")) continue
                add(
                    AppRelease(
                        release.getString("tag_name").removePrefix("v"),
                        release.optBoolean("prerelease"),
                        url,
                        asset.getLong("size"),
                        digest.removePrefix("sha256:"),
                    ),
                )
                break
            }
        }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "NVDA-for-Android")
    }

    /**
     * What NVDA does by itself: point at an update that waits to be installed, and look for a new
     * one once a day. Returns true when something could not be shown yet and is worth another try.
     */
    fun automatic(context: Context): Boolean {
        if (!NvdaOptions.loaded) return true
        val waiting = pending(context)
        val announce = waiting != null && !startupDone && NvdaOptions.bool("update.startupNotification", true)
        val sinceLast = System.currentTimeMillis() - prefs(context).getLong(LAST_CHECK, 0L)
        val look = NvdaOptions.bool("update.autoCheck", true) && sinceLast !in 0 until CHECK_INTERVAL_MS
        if (!announce && !look) {
            startupDone = true
            return false
        }
        if (!mayInterrupt(context)) return true
        startupDone = true
        if (announce) {
            UpdateActivity.showPending(context)
            return false
        }
        if (context.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null) return true
        pool.execute {
            try {
                val found = check(context) ?: return@execute
                if (found.version == waiting || found.version == prefs(context).getString(DONT_REMIND, "")) return@execute
                // As in NVDA: "Remind me later" asks again, closing the window in another way does not.
                prefs(context).edit().putString(DONT_REMIND, found.version).apply()
                UpdateActivity.showAvailable(context, found)
            } catch (problem: Exception) {
                DiagnosticLog.add("update check failed: $problem")
            }
        }
        return false
    }

    /** A window must not come up over a locked screen or a phone call. */
    private fun mayInterrupt(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
            context.getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL

    fun remindLater(context: Context) = prefs(context).edit().remove(DONT_REMIND).apply()

    // The downloaded file

    private fun file(context: Context, version: String) =
        File(File(context.noBackupFilesDir, "updates"), "nvda-android-$version.apk")

    /** The version that is downloaded and newer than this one. What is left of older ones goes. */
    fun pending(context: Context): String? {
        val version = prefs(context).getString(PENDING, null) ?: return null
        val parsed = AppVersion.parse(version)
        val own = AppVersion.parse(currentVersion(context))
        if (parsed != null && own != null && parsed > own && file(context, version).isFile) return version
        discard(context)
        return null
    }

    private fun discard(context: Context) {
        prefs(context).edit().remove(PENDING).apply()
        File(context.noBackupFilesDir, "updates").deleteRecursively()
    }

    /** Download [release], blocking. [progress] gets 0 to 100 and returns false to stop. */
    internal fun download(context: Context, release: AppRelease, progress: (Int) -> Boolean): Boolean {
        discard(context)
        val target = file(context, release.version)
        val part = File(target.path + ".part")
        target.parentFile?.mkdirs()
        // Android copies the file once more while it installs.
        if (part.parentFile!!.usableSpace < release.size * 2) throw IOException("Not enough free storage")
        val connection = open(release.url)
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Server returned status ${connection.responseCode}")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > release.size) throw IOException("The file is longer than announced")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        if (!progress((done * 100 / release.size).toInt())) return false
                    }
                }
            }
            val sum = digest.digest().joinToString("") { "%02x".format(it) }
            if (!sum.equals(release.sha256, ignoreCase = true)) throw IOException("The checksum is wrong")
            if (!part.renameTo(target)) throw IOException("The file could not be stored")
            prefs(context).edit().putString(PENDING, release.version).apply()
            return true
        } finally {
            part.delete()
            connection.disconnect()
        }
    }

    /** Hand the downloaded file to Android, blocking. How it goes on arrives at [UpdateReceiver]. */
    fun install(context: Context) {
        val version = pending(context) ?: throw IOException("There is no downloaded update")
        val source = file(context, version)
        val installer = context.packageManager.packageInstaller
        // What an interrupted attempt left behind takes up the size of the app.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(source.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Android still asks the first time, until NVDA has installed itself once.
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("nvda", 0, source.length()).use { output ->
                    source.inputStream().use { it.copyTo(output, 65536) }
                    session.fsync(output)
                }
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, UpdateReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(result.intentSender)
            }
        } catch (problem: Exception) {
            runCatching { installer.abandonSession(id) }
            throw problem
        }
    }
}
