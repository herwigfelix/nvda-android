package org.talkingeye.nvda

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.chaquo.python.Python
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject
import org.talkingeye.nvda.settings.SettingsControls

/**
 * The windows of NVDA's update check, one after the other: looking, the result, the download, and
 * the question whether to install now. Texts and buttons are NVDA's own, in its translations.
 */
class UpdateActivity : Activity() {

    private var texts = JSONObject()
    private var dialog: AlertDialog? = null

    /** Set when the current window is left, so that work still going on for it stops. */
    private var cancelled = AtomicBoolean()

    /** Waiting for the user to come back from Android's settings. */
    private var askedForPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open?.get()?.finish()
        open = WeakReference(this)
        // Android brings the window back after NVDA was restarted, but what it was about is over.
        if (savedInstanceState != null) finish() else start(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        start(intent)
    }

    override fun onResume() {
        super.onResume()
        if (!askedForPermission) return
        askedForPermission = false
        if (packageManager.canRequestPackageInstalls()) install() else askInstall()
    }

    override fun onDestroy() {
        cancelled.set(true)
        dialog?.dismiss()
        if (open?.get() === this) open = null
        super.onDestroy()
    }

    private fun start(intent: Intent) {
        texts = try {
            JSONObject(Python.getInstance().getModule("android_update").callAttr("texts").toString())
        } catch (problem: Throwable) {
            // NVDA has not finished starting. Without its words there is nothing to show.
            DiagnosticLog.add("update window: $problem")
            finish()
            return
        }
        when (intent.getStringExtra(MODE)) {
            AVAILABLE -> showResult(
                AppRelease(
                    intent.getStringExtra("version").orEmpty(),
                    false,
                    intent.getStringExtra("url").orEmpty(),
                    intent.getLongExtra("size", 0L),
                    intent.getStringExtra("sha256").orEmpty(),
                ),
            )
            WAITING -> askInstall()
            FAILED -> showError(text("installError") + "\n" + intent.getStringExtra("message").orEmpty())
            else -> check()
        }
    }

    private fun text(name: String, vararg values: Pair<String, String>): String =
        values.fold(texts.optString(name, name)) { text, (key, value) -> text.replace("{$key}", value) }

    // Looking for an update

    private fun check() {
        val left = progress(text("checkingTitle"), text("checking"), null)
        Updater.pool.execute {
            val result = runCatching { Updater.check(this) }
            runOnUiThread {
                if (left.get()) return@runOnUiThread
                result.onSuccess { showResult(it) }.onFailure {
                    DiagnosticLog.add("update check failed: $it")
                    showError(text("checkError"))
                }
            }
        }
    }

    private fun showResult(release: AppRelease?) {
        val waiting = Updater.pending(this)
        val builder = AlertDialog.Builder(this).setTitle(text("title"))
        when {
            release == null && waiting == null -> builder
                .setMessage(text("none"))
                .setNegativeButton(text("close"), null)
            release == null || release.version == waiting -> {
                builder
                    .setMessage(text("downloaded", "version" to waiting.orEmpty()))
                    .setPositiveButton(text("updateNow")) { _, _ -> keep { install() } }
                    .setNegativeButton(text("later")) { _, _ -> Updater.remindLater(this) }
                if (release != null) {
                    builder.setNeutralButton(text("downloadAgain")) { _, _ -> keep { download(release) } }
                }
            }
            else -> {
                var message = text("available", "version" to release.version)
                if (getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true) {
                    message += "\n" + text("metered", "size" to Formatter.formatShortFileSize(this, release.size))
                }
                builder
                    .setMessage(message)
                    .setPositiveButton(text("download")) { _, _ -> keep { download(release) } }
                    .setNegativeButton(text("later")) { _, _ -> Updater.remindLater(this) }
            }
        }
        show(builder)
    }

    // Downloading

    private fun download(release: AppRelease) {
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val message = TextView(this)
        val left = progress(text("downloadingTitle"), text("connecting"), bar, message)
        Updater.pool.execute {
            var shown = -1
            val result = runCatching {
                Updater.download(this, release) { percent ->
                    if (percent != shown) {
                        if (shown < 0) runOnUiThread { message.text = text("downloading") }
                        shown = percent
                        runOnUiThread { bar.progress = percent }
                    }
                    !left.get()
                }
            }
            runOnUiThread {
                if (left.get()) return@runOnUiThread
                result.onSuccess { askInstall() }.onFailure {
                    DiagnosticLog.add("update download failed: $it")
                    showError(text("downloadError"))
                }
            }
        }
    }

    // Installing

    private fun askInstall() {
        val version = Updater.pending(this)
        if (version == null) {
            finish()
            return
        }
        show(
            AlertDialog.Builder(this)
                .setTitle(text("title"))
                .setMessage(text("ready", "version" to version).trim())
                .setPositiveButton(text("updateNow")) { _, _ -> keep { install() } }
                .setNegativeButton(text("postpone"), null),
        )
    }

    private fun install() {
        if (!packageManager.canRequestPackageInstalls()) {
            show(
                AlertDialog.Builder(this)
                    .setTitle(text("title"))
                    .setMessage(text("permission"))
                    .setPositiveButton(text("openSettings")) { _, _ ->
                        keep {
                            askedForPermission = true
                            startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
                            )
                        }
                    }
                    .setNegativeButton(text("postpone"), null),
            )
            return
        }
        progress(text("installingTitle"), text("installing"), null, cancellable = false)
        Updater.pool.execute {
            val problem = runCatching { Updater.install(applicationContext) }.exceptionOrNull() ?: return@execute
            DiagnosticLog.add("update install failed: $problem")
            runOnUiThread { if (!isDestroyed) showError(text("installError") + "\n" + problem.message) }
        }
    }

    // The windows

    private fun showError(message: String) = show(
        AlertDialog.Builder(this)
            .setTitle(text("error"))
            .setMessage(message)
            .setPositiveButton(text("ok"), null),
    )

    /** True while a button's own follow-up opens the next window, which keeps the activity open. */
    private var keeping = false

    private fun keep(next: () -> Unit) {
        keeping = true
        next()
    }

    /** Replace the current window. Leaving the last one without a follow-up closes the activity. */
    private fun show(builder: AlertDialog.Builder): AtomicBoolean {
        if (isFinishing || isDestroyed) return AtomicBoolean(true)
        val left = AtomicBoolean()
        cancelled = left
        dialog?.apply {
            setOnDismissListener(null)
            dismiss()
        }
        keeping = false
        dialog = builder.create().apply {
            setCanceledOnTouchOutside(false)
            setOnDismissListener {
                left.set(true)
                if (!keeping) finish()
            }
            show()
        }
        return left
    }

    /** A window with a message and a bar. The returned flag tells that the user has left it. */
    private fun progress(
        title: String,
        message: String,
        bar: ProgressBar?,
        view: TextView = TextView(this),
        cancellable: Boolean = true,
    ): AtomicBoolean {
        val space = SettingsControls.dp(this, 24)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(space, space / 2, space, 0)
            addView(
                view.apply {
                    text = message
                    textSize = 18f
                },
            )
            addView(
                bar ?: ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                    isIndeterminate = true
                },
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val builder = AlertDialog.Builder(this).setTitle(title).setView(content).setCancelable(cancellable)
        if (cancellable) builder.setNegativeButton(text("cancel"), null)
        return show(builder)
    }

    companion object {
        private const val MODE = "mode"
        private const val AVAILABLE = "available"
        private const val WAITING = "waiting"
        private const val FAILED = "failed"

        private var open: WeakReference<UpdateActivity>? = null

        /** "Check for update" in NVDA's Help menu. */
        fun check(context: Context) = context.startActivity(intent(context, "check"))

        internal fun showAvailable(context: Context, release: AppRelease) = context.startActivity(
            intent(context, AVAILABLE)
                .putExtra("version", release.version)
                .putExtra("url", release.url)
                .putExtra("size", release.size)
                .putExtra("sha256", release.sha256),
        )

        fun showPending(context: Context) = context.startActivity(intent(context, WAITING))

        fun showFailure(context: Context, message: String) =
            context.startActivity(intent(context, FAILED).putExtra("message", message))

        fun close() {
            open?.get()?.finish()
        }

        private fun intent(context: Context, mode: String) = Intent(context, UpdateActivity::class.java)
            .putExtra(MODE, mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
