package vn.langfocus.update

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import vn.langfocus.block.Notifications
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** A newer Android build published on GitHub Releases. */
data class Release(val version: String, val apkUrl: String, val size: Long, val notes: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data object Installing : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Self-update from this project's GitHub Releases (tags "android-vX.Y.Z").
 * Android only installs it over the current app if it is signed with the same key,
 * so a tampered download cannot replace the app.
 */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/kohaku4869/lang-focus/releases?per_page=30"
    private const val TAG_PREFIX = "android-v"
    private const val PREFS = "update"
    private const val JOB_ID = 4242

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Set while an Activity of ours is visible, so the install prompt can be shown directly. */
    @Volatile var foreground = false

    fun currentVersion(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"

    fun autoUpdate(ctx: Context) = ctx.getSharedPreferences(PREFS, 0).getBoolean("auto", true)
    fun setAutoUpdate(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, 0).edit().putBoolean("auto", on).apply()
    private fun lastCheck(ctx: Context) = ctx.getSharedPreferences(PREFS, 0).getLong("last", 0)

    /** "0.10.1" > "0.9.3" */
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Blocking network call. Returns the newest release if it is newer than the installed app. */
    fun fetchLatest(ctx: Context): Release? {
        val conn = URL(RELEASES).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "lang-focus-updater")
        val body = try {
            if (conn.responseCode != 200) throw IllegalStateException("GitHub trả về lỗi ${conn.responseCode}")
            conn.inputStream.bufferedReader().readText()
        } finally {
            conn.disconnect()
        }
        ctx.getSharedPreferences(PREFS, 0).edit().putLong("last", System.currentTimeMillis()).apply()
        val arr = JSONArray(body)
        val releases = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("tag_name").startsWith(TAG_PREFIX) && !it.optBoolean("draft") && !it.optBoolean("prerelease") }
            .mapNotNull { r ->
                val assets = r.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@mapNotNull null
                Release(
                    r.getString("tag_name").removePrefix(TAG_PREFIX),
                    apk.getString("browser_download_url"),
                    apk.optLong("size"),
                    r.optString("body"),
                )
            }
        val best = releases.reduceOrNull { a, b -> if (newer(b.version, a.version)) b else a } ?: return null
        return best.takeIf { newer(it.version, currentVersion(ctx)) }
    }

    /** Check in the background; updates [state]. */
    fun check(ctx: Context, then: ((Release?) -> Unit)? = null) {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Installing) return
        _state.value = UpdateState.Checking
        thread(name = "lang-update-check") {
            val result = runCatching { fetchLatest(ctx.applicationContext) }
            _state.value = result.fold(
                { r -> if (r == null) UpdateState.UpToDate else UpdateState.Available(r) },
                { UpdateState.Failed("Không kiểm tra được cập nhật: ${it.message ?: "lỗi mạng"}") },
            )
            then?.invoke(result.getOrNull())
        }
    }

    /** Check at most every 6 hours when the app is opened. */
    fun checkIfStale(ctx: Context) {
        if (System.currentTimeMillis() - lastCheck(ctx) > TimeUnit.HOURS.toMillis(6)) check(ctx)
    }

    /** Download the APK and hand it to the system installer. */
    fun install(ctx: Context, release: Release) {
        val app = ctx.applicationContext
        _state.value = UpdateState.Downloading(release, 0f)
        thread(name = "lang-update-install") {
            try {
                val file = download(app, release)
                _state.value = UpdateState.Installing
                commit(app, file)
            } catch (e: Exception) {
                _state.value = UpdateState.Failed("Cập nhật thất bại: ${e.message ?: "lỗi không rõ"}")
            }
        }
    }

    private fun download(ctx: Context, release: Release): File {
        val out = File(ctx.cacheDir, "update.apk")
        var url = URL(release.apkUrl)
        var conn: HttpURLConnection
        // GitHub redirects to its CDN; follow manually (HttpURLConnection won't follow across hosts).
        var hops = 0
        while (true) {
            conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 20_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", "lang-focus-updater")
            val code = conn.responseCode
            if (code in 300..399 && hops++ < 5) {
                url = URL(url, conn.getHeaderField("Location")); conn.disconnect(); continue
            }
            if (code != 200) throw IllegalStateException("tải về lỗi $code")
            break
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    done += n
                    if (total > 0) _state.value = UpdateState.Downloading(release, done.toFloat() / total)
                }
            }
        }
        conn.disconnect()
        return out
    }

    private fun commit(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            // Android 12+: no prompt once this app is its own installer of record.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("lang.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val result = PendingIntent.getBroadcast(
                ctx, id, Intent(ctx, InstallResultReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(result.intentSender)
        }
    }

    internal fun onInstallResult(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (foreground && runCatching { ctx.startActivity(confirm) }.isSuccess) return
                Notifications.updateReady(ctx, confirm)
                _state.value = UpdateState.Idle
            }
            PackageInstaller.STATUS_SUCCESS -> _state.value = UpdateState.UpToDate
            else -> _state.value = UpdateState.Failed(
                "Cài bản cập nhật thất bại: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "bị từ chối"}"
            )
        }
    }

    /** Daily background check (needs network); installs automatically if enabled. */
    fun scheduleDaily(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB_ID) != null) return
        js.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(ctx, UpdateJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TimeUnit.HOURS.toMillis(24))
                .setPersisted(true)
                .build()
        )
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onInstallResult(context, intent)
}

class UpdateJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Updater.check(this) { release ->
            if (release != null) {
                if (Updater.autoUpdate(this)) Updater.install(this, release)
                else Notifications.updateAvailable(this, release.version)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
