package com.example.runningapp.updates

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.runningapp.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class UpdateModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("release-updates", Context.MODE_PRIVATE)
    private val repository = ApkRepository(application)
    internal var update by mutableStateOf(prefs.getString("feed", null)?.let {
        runCatching { parseUpdateFeed(it, BuildConfig.VERSION_CODE) }.getOrNull()
    })
        private set
    internal var ready by mutableStateOf(false)
        private set
    internal var busy by mutableStateOf(false)
        private set
    internal var message by mutableStateOf<String?>(null)
        private set

    internal fun check(automatic: Boolean) {
        if (busy || !BuildConfig.PRODUCTION_READY) return
        val now = System.currentTimeMillis()
        if (automatic && now - prefs.getLong("lastCheck", 0) in 0 until TimeUnit.DAYS.toMillis(1)) return
        busy = true
        if (!automatic) message = "Checking for updates…"
        viewModelScope.launch {
            try {
                val feed = withContext(Dispatchers.IO) { repository.readFeed() }
                val latest = parseUpdateFeed(feed, BuildConfig.VERSION_CODE)
                if (latest != update) ready = false
                update = latest
                prefs.edit { putString("feed", feed); putLong("lastCheck", now) }
                message = if (!automatic && latest == null) "You have the latest version." else null
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                if (!automatic) message = "Couldn’t check for updates. Try again when you’re online."
            } finally { busy = false }
        }
    }

    internal fun download() {
        val release = update ?: return
        if (busy) return
        busy = true
        message = "Downloading and verifying the update…"
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.download(release) }
                ready = true
                message = "Ready to install. Android will ask you to confirm the update."
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) {
                ready = false
                message = "Couldn’t download or verify the update. Check for updates and try again."
            } finally { busy = false }
        }
    }

    internal fun install(context: Context) {
        val release = update ?: return
        if (!ready || busy) return
        try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
                message = "Allow updates from WAYiRUN, then return here and tap Install update."
            } else {
                val apk = repository.artifact(release)
                if (!apk.isFile) {
                    ready = false
                    message = "Android cleared the download. Download the update again."
                    return
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    clipData = ClipData.newRawUri("WAYiRUN update", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                })
            }
        } catch (_: Exception) {
            message = "Android couldn’t open the installer. Try again or download the APK from GitHub Releases."
        }
    }
}
