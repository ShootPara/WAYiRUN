package com.example.runningapp

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.lifecycle.ViewModelProvider
import com.example.runningapp.account.AccountViewModel
import com.example.runningapp.domain.RunMode
import com.example.runningapp.domain.RunSettings
import com.example.runningapp.domain.RunState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.example.runningapp.tracking.*
import com.example.runningapp.ui.WayirunApp

class MainActivity : ComponentActivity() {
    private val accountModel by lazy { ViewModelProvider(this)[AccountViewModel::class.java] }
    private val updateModel by lazy {
        if (BuildConfig.PRODUCTION_READY) ViewModelProvider(this)[com.example.runningapp.updates.UpdateModel::class.java] else null
    }
    private val entry by lazy { ViewModelProvider(this)[RunEntryState::class.java] }
    private var pendingStart: RunSettings? = null
    private var requesting = false
    private var settingsError by mutableStateOf<String?>(null)
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        requesting = false
        val start = pendingStart
        pendingStart = null
        if (start != null) {
            TrackingService.send(this, TrackingService.START, start)
        } else {
            settingsError = if (result.values.all { it }) null else
                "Some permissions are off. You can enable them in App permissions. Local running is still available."
            TrackingService.send(this, TrackingService.OPEN)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        pendingStart = savedInstanceState?.getString("pendingStart")?.let { Json.decodeFromString<RunSettings>(it) }
        requesting = savedInstanceState?.getBoolean("requesting") ?: false
        entry.externalRunId = entry.externalRunId ?: savedInstanceState?.getString("externalRunId")
        entry.photoRunId = entry.photoRunId ?: savedInstanceState?.getString("photoRunId")
        enableEdgeToEdge()
        // Keep Android's existing launcher splash. There is no in-app setup overlay.
        setContent {
            val account by accountModel.state.collectAsState()
            CompositionLocalProvider(
                com.example.runningapp.photos.LocalExternalRunAction provides { runId -> entry.externalRunId = runId },
                com.example.runningapp.photos.LocalPhotoRunAction provides { runId -> entry.photoRunId = runId },
            ) {
                WayirunApp(updateModel = updateModel, onPermissions = { requestPermissions() }, accountView = account,
                    onSignIn = { accountModel.signIn(this) }, onSignOut = { accountModel.signOut() },
                    onImport = { accountModel.importRuns(it) }, onRetrySync = { accountModel.retrySync() },
                    onAppPermissions = { openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())) },
                    settingsError = settingsError, onStart = ::startRun)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.runningapp.health.HealthScheduler.enqueue(this)
        val appEntry = entry.needsEntry || entry.externalRunId != null || entry.photoRunId != null || entry.recreationRunId != null
        val returnRunId = entry.resumed()
        TrackingService.send(this, if (appEntry) TrackingService.ENTER else TrackingService.OPEN, runId = returnRunId)
    }

    override fun onStop() {
        entry.stopped(isChangingConfigurations,
            TrackingService.view.value.snapshot?.takeIf { it.state == RunState.FINISHED }?.runId)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingStart?.let { outState.putString("pendingStart", Json.encodeToString(it)) }
        outState.putBoolean("requesting", requesting)
        outState.putString("externalRunId", entry.externalRunId)
        outState.putString("photoRunId", entry.photoRunId)
        super.onSaveInstanceState(outState)
    }

    private fun missingPermissions(settings: RunSettings? = null): List<String> = buildList {
        if (settings?.mode != RunMode.INDOOR && !granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val sensors = getSystemService(android.hardware.SensorManager::class.java)
        val usesSteps = settings == null ||
            (settings.strideLengthMeters != null && sensors.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_COUNTER) != null) ||
            (settings.autoPauseEnabled && sensors.getDefaultSensor(android.hardware.Sensor.TYPE_STEP_DETECTOR) != null)
        if (usesSteps && Build.VERSION.SDK_INT >= 29 && !activityAllowed()) add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun startRun(settings: RunSettings) {
        if (requesting) return
        val prompts = getSharedPreferences("run-permission-prompts", MODE_PRIVATE)
        val needed = missingPermissions(settings).filterNot { prompts.getBoolean(it, false) }
        if (needed.isEmpty()) {
            TrackingService.send(this, TrackingService.START, settings)
        } else {
            pendingStart = settings
            requestPermissions(needed)
        }
    }

    private fun requestPermissions(needed: List<String> = missingPermissions()) {
        if (requesting || needed.isEmpty()) return
        getSharedPreferences("run-permission-prompts", MODE_PRIVATE).edit {
            needed.forEach { putBoolean(it, true) }
        }
        requesting = true
        permissions.launch(needed.toTypedArray())
    }

    private fun openSettings(intent: Intent): Boolean = try {
        startActivity(intent)
        settingsError = null
        true
    } catch (_: android.content.ActivityNotFoundException) {
        settingsError = "This phone could not open that settings page. Your run can still start."
        false
    } catch (_: SecurityException) {
        settingsError = "Android blocked this settings page. You can manage permissions in Android settings."
        false
    }
}
