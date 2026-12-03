package com.example.runningapp.ui



import android.content.Context

import androidx.core.content.edit

import androidx.activity.compose.BackHandler

import androidx.compose.ui.res.painterResource

import com.example.runningapp.R

import androidx.compose.foundation.background

import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.foundation.isSystemInDarkTheme

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.text.KeyboardOptions

import androidx.compose.foundation.verticalScroll

import androidx.compose.material3.*

import androidx.compose.runtime.*

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.input.pointer.pointerInput

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.platform.LocalDensity

import androidx.compose.ui.platform.testTag

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.input.KeyboardType

import androidx.compose.ui.unit.IntOffset

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import com.example.runningapp.domain.*

import com.example.runningapp.BuildConfig

import com.example.runningapp.account.AccountView

import com.example.runningapp.tracking.*
import com.example.runningapp.storage.RunDatabase

import java.time.Instant

import java.time.ZoneId

import java.time.format.DateTimeFormatter

import java.util.Locale

import kotlin.math.roundToInt



@Composable

fun WayirunApp(viewOverride: TrackingView? = null, onCommand: ((String, RunSettings?) -> Unit)? = null, onPermissions: () -> Unit = {},

    accountView: AccountView = AccountView(), onSignIn: () -> Unit = {}, onSignOut: () -> Unit = {},

    onImport: (String) -> Unit = {}, onRetrySync: () -> Unit = {},
    onAppPermissions: () -> Unit = {}, settingsError: String? = null,

    updateModel: com.example.runningapp.updates.UpdateModel? = null,
    onStart: (RunSettings) -> Unit) {

    val context = LocalContext.current

    val preferences = remember { context.getSharedPreferences("local-settings", Context.MODE_PRIVATE) }

    val online by produceState(false) {
        while (true) {
            val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java)
            value = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
                ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            kotlinx.coroutines.delay(15000)
        }
    }
    val systemDark = isSystemInDarkTheme()

    var dark by rememberSaveable { mutableStateOf(preferences.getBoolean("dark", systemDark)) }

    var showSettings by rememberSaveable { mutableStateOf(false) }

    BackHandler(showSettings) { showSettings = false }

    val liveView by TrackingService.view.collectAsState()

    val view = viewOverride ?: liveView

    val command = onCommand ?: { action: String, settings: RunSettings? -> TrackingService.send(context, action, settings,

        view.snapshot?.runId) }

    val colors = if (dark) darkColorScheme(primary = Color(0xFFB7F36B), secondaryContainer = Color(0xFF2B402C),

        onSecondaryContainer = Color(0xFFDBF2D7), background = Color(0xFF111914), surface = Color(0xFF19231D))

        else lightColorScheme(primary = Color(0xFF315F30), secondaryContainer = Color(0xFFDCE9D5),

            onSecondaryContainer = Color(0xFF1B351D), background = Color(0xFFF7F9F2), surface = Color(0xFFF7F9F2))

    MaterialTheme(colorScheme = colors) {

        Surface(Modifier.fillMaxSize()) {

            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp)) {

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {

                    Text("WAYiRUN", Modifier.weight(1f), fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)

                    IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.testTag("settings-gear")) {

                        Icon(painterResource(R.drawable.ic_settings), if (showSettings) "Close settings" else "Open settings")

                    }

                }

            val snapshot = view.snapshot
            val active = !showSettings && view.ready && snapshot?.state in listOf(RunState.RUNNING, RunState.PAUSED)
            val scroll = rememberScrollState()
            val screenState = if (active) RunState.RUNNING else snapshot?.state
            LaunchedEffect(showSettings, screenState, snapshot?.runId) { scroll.scrollTo(0) }
            Column(Modifier.weight(1f).verticalScroll(scroll),

                verticalArrangement = Arrangement.spacedBy(18.dp)) {

                Spacer(Modifier.height(4.dp))

                if (showSettings) {

                    Text("Build ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)

                    Text("Settings", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.testTag("settings-screen"))

                    if (view.snapshot?.state in listOf(RunState.RUNNING, RunState.PAUSED, RunState.COUNTDOWN)) {

                        Text("Run settings apply to your next run. Your current run continues unchanged. Finish it before changing accounts or importing runs.")

                    }

                    val accountEnabled = !view.busy && view.snapshot?.state !in listOf(RunState.COUNTDOWN, RunState.RUNNING, RunState.PAUSED)
                    SettingsScreen(
                        busy = view.busy,
                        prefs = preferences,
                        dark = dark,
                        onDark = { dark = it; preferences.edit { putBoolean("dark", it) } },
                        accountView = accountView,
                        accountEnabled = accountEnabled,
                        onSignIn = onSignIn,
                        onSignOut = onSignOut,
                        onImport = onImport,
                        onRetrySync = onRetrySync,
                        onPermissions = onPermissions,
                        onAppPermissions = onAppPermissions,
                        settingsError = settingsError,
                        updateModel = updateModel,
                    )

                } else {

                if (!view.ready) Text("Opening your run…", style = MaterialTheme.typography.titleLarge)

                view.error?.let { error ->

                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)

                }

                if (view.ready) {

                    val s = view.snapshot

                    when (s?.state) {

                        null, RunState.READY -> {

                            AccountPanel(accountView, !view.busy, onSignIn, onSignOut, showActions = false)

                            Setup(view.busy, preferences, dark, onStart, online = online)
                            RecentRuns(accountView, view.busy)
                            updateModel?.let { model ->
                                LaunchedEffect(model) { model.check(automatic = true) }
                                com.example.runningapp.updates.UpdatePanel(model, inSettings = false, canInstall = !view.busy)
                            }

                        }

                        RunState.COUNTDOWN -> {

                            Text("Get ready", style = MaterialTheme.typography.headlineLarge)

                            Text(((s.countdownRemainingMs + 999) / 1_000).toString(), fontSize = 88.sp, fontWeight = FontWeight.Bold)

                        }

                        RunState.RUNNING, RunState.PAUSED -> ActiveRun(view) { command(TrackingService.FINISH, null) }

                        RunState.FINISHED -> if (view.achievements.isNotEmpty()) {
                            AchievementCelebration(view.achievements) { command(TrackingService.DISMISS_AWARDS, null) }
                        } else Summary(s, accountView, view.busy, view.error, { command(TrackingService.DISCARD, null) }) { command(TrackingService.NEW, null) }

                    }

                }

                }

                Spacer(Modifier.height(20.dp))

            }

            if (active) ActiveRunControls(view) { action -> command(action, snapshot?.settings) }


            }

        }

    }

}



@Composable

private fun Setup(

    busy: Boolean, prefs: android.content.SharedPreferences, dark: Boolean,

    onStart: (RunSettings) -> Unit, online: Boolean = false,

) {

    var mode by rememberSaveable { mutableStateOf(prefs.getString("mode", "OUTDOOR")!!) }

    var units by rememberSaveable { mutableStateOf(prefs.getString("units", "").takeIf { it in listOf("Miles", "Kilometers") }.orEmpty()) }

    var goal by rememberSaveable { mutableStateOf(prefs.getString("goal", "None")!!) }

    var target by rememberSaveable { mutableStateOf(prefs.getString("goal-target", "")!!) }

    var countdown by rememberSaveable { mutableFloatStateOf(prefs.getInt("countdown", 0).toFloat()) }

    var stride by rememberSaveable { mutableStateOf(prefs.getString("stride-entry", "")!!) }

    var strideUnit by rememberSaveable { mutableStateOf(prefs.getString("stride-unit", "cm")!!) }

    var playlist by remember { mutableStateOf(prefs.getString("music-playlist", "").orEmpty()) }

    var announcementsEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("announcements-enabled", true)) }
    var autoPauseEnabled by rememberSaveable { mutableStateOf(prefs.getBoolean("auto-pause-enabled", true)) }
    var announcementSelection by remember { mutableStateOf(AnnouncementPreferences.read(prefs)) }

    val playlistContext = LocalContext.current

    RunSetupChoices(listOf("Outdoor" to "🌳", "Indoor" to "🏠"),
        if (mode == "OUTDOOR") "Outdoor" else "Indoor", "run-mode") {

        mode = it.uppercase(); prefs.edit { putString("mode", mode) }

    }

    RunSetupChoices(listOf("None" to "♾️", "Time" to "⏱️", "Distance" to "📏"), goal, "run-goal") {

        goal = it; target = prefs.getString("goal-target-$it", "").orEmpty()

        prefs.edit { putString("goal", goal); putString("goal-target", target) }

    }

    val strideValue = stride.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val targetValue = target.toDoubleOrNull()
    val targetValid = goal == "None" || (targetValue != null && targetValue.isFinite() && targetValue > 0 &&
        (goal != "Distance" || (targetValue * 1_609.344).isFinite()) &&
        (goal != "Time" || targetValue * 60_000 in 1.0..Long.MAX_VALUE.toDouble()))

    if (goal != "None") OutlinedTextField(
        target, { target = it; prefs.edit { putString("goal-target", it); putString("goal-target-$goal", it) } },
        modifier = Modifier.fillMaxWidth().testTag("goal-target"),
        label = { Text(if (goal == "Time") "Target minutes" else "Target ${units.lowercase().ifEmpty { "distance" }}") },
        supportingText = if (targetValid) null else {{ Text(if (target.isBlank()) "Enter a target to start." else "Enter a valid positive target.") }},
        isError = target.isNotBlank() && !targetValid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
    )

    var playlistError by remember { mutableStateOf<String?>(null) }

    OutlinedButton(onClick = { playlistError = openPlaylist(playlistContext, playlist) },

        enabled = !busy && playlistLink(playlist) != null,

        modifier = Modifier.fillMaxWidth().testTag("open-playlist")) { Text("Open YouTube playlist") }

    playlistError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    RunStatusIndicators(RunMode.valueOf(mode), online, dark)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (units.isEmpty()) {
            Text("Choose your distance units")
            Choices(listOf("Miles", "Kilometers"), units) {
                units = it
                prefs.edit { putString("units", it) }
            }
        }
        if (mode == "INDOOR" && strideValue == null) {
            Text("Time only. Set your stride in Run Tracking to measure distance with steps.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            Text("You can still record time if distance tracking is unavailable.", style = MaterialTheme.typography.bodySmall)
        }
    }

    Button(onClick = {

        val chosenUnits = if (units == "Miles") RunUnits.MILES else RunUnits.KILOMETERS

        val selectedGoal = when (goal) {

            "Time" -> RunGoal.Time((targetValue!! * 60_000).toLong())

            "Distance" -> RunGoal.Distance(targetValue!! * chosenUnits.metersPerUnit)

            else -> RunGoal.None

        }

        prefs.edit {

            putString("mode", mode); putString("units", units); putInt("countdown", countdown.roundToInt())

            putString("stride-entry", stride); putString("stride-unit", strideUnit)

        }

        onStart(RunSettings(RunMode.valueOf(mode), chosenUnits, countdown.roundToInt(), selectedGoal,

            strideValue?.times(if (strideUnit == "cm") 0.01 else 0.0254),
            announcementsEnabled = announcementsEnabled, autoPauseEnabled = autoPauseEnabled,
            announcementSelection = announcementSelection))

    }, enabled = !busy && units.isNotEmpty() && targetValid,

        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag("start")) {

        Text("START RUNNING", fontSize = 21.sp, fontWeight = FontWeight.Bold)

    }

}



@Composable

private fun Choices(options: List<String>, selected: String, onSelect: (String) -> Unit) {

    if (LocalDensity.current.fontScale >= 1.5f) {
        Column(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                FilterChip(selected == option, { onSelect(option) }, label = { Text(option) },
                    modifier = Modifier.fillMaxWidth().testTag("units-$option"))
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(selected == option, { onSelect(option) }, label = { Text(option) },
                    modifier = Modifier.weight(1f).testTag("units-$option"))
            }
        }
    }

}



@Composable
private fun ActiveRun(view: TrackingView, onFinish: () -> Unit) {
    val s = requireNotNull(view.snapshot)
    val paused = s.state == RunState.PAUSED
    Text(if (s.pauseReason == PauseReason.AUTOMATIC) "Auto-paused" else if (paused) "Paused" else "Keep moving",
        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

    if (view.interrupted) Text("Tracking was interrupted. Your saved progress is here. Resume or finish when you're ready.",
        style = MaterialTheme.typography.bodyLarge)

    val tracking = when {
        paused -> "Tracking paused"
        view.distanceSource == DistanceSource.GPS -> "GPS distance"
        view.distanceSource == DistanceSource.STEPS -> "Step distance"
        else -> "Time only · Distance unavailable"
    }
    Text(tracking, Modifier.testTag("tracking-source"), style = MaterialTheme.typography.titleMedium)
    if (!paused && view.distanceSource == null) {
        val context = LocalContext.current
        val reason = when {
            s.settings.mode == RunMode.OUTDOOR && context.locationAllowed() -> "Waiting for a usable GPS fix."
            s.settings.mode == RunMode.OUTDOOR -> "Precise location is off or GPS is unavailable."
            s.settings.strideLengthMeters == null -> "Step distance needs a stride length."
            !context.activityAllowed() -> "Physical activity permission is off."
            else -> "Step distance is unavailable."
        }
        Text(reason, style = MaterialTheme.typography.bodySmall)
    }
    Metric("Active time", time(s.activeDurationMs), true)
    val distanceText = when {
        s.distanceMeters > 0 || view.distanceSource != null || (paused && s.segments.isNotEmpty()) -> number(s.distanceMeters / s.settings.units.metersPerUnit)
        else -> "—"
    }
    val distanceLabel = if (s.distanceMeters > 0 && !paused && view.distanceSource == null) "Recorded distance" else "Distance"
    Metric("$distanceLabel · ${unitLabel(s.settings.units)}", distanceText)
    Metric("Average pace · /${unitLabel(s.settings.units)}", pace(s.averagePaceMsPerUnit))
    if (s.goalReached) Text("Goal reached · Keep going", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    s.splits.lastOrNull()?.let { Text("Split ${it.number} · ${time(it.durationMs)}", style = MaterialTheme.typography.titleLarge) }
    if (paused) FinishSwipe(!view.busy, onFinish)
}

@Composable
private fun ActiveRunControls(view: TrackingView, command: (String) -> Unit) {
    val run = requireNotNull(view.snapshot)
    val paused = run.state == RunState.PAUSED
    var confirm by rememberSaveable(run.runId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Button(onClick = { command(if (paused) TrackingService.RESUME else TrackingService.PAUSE) },
            enabled = !view.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag(if (paused) "resume" else "pause")) {
            Text(if (paused) "Resume" else "Pause", style = MaterialTheme.typography.titleLarge)
        }
        if (run.pauseReason == PauseReason.AUTOMATIC) {
            TextButton(onClick = { command(TrackingService.PAUSE) }, enabled = !view.busy,
                modifier = Modifier.fillMaxWidth().testTag("keep-paused")) { Text("Keep paused") }
        }
        OutlinedButton(onClick = { confirm = true }, enabled = !view.busy,
            modifier = Modifier.fillMaxWidth().testTag("finish-run")) { Text("Finish…") }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Finish this run?") },
        text = { Text("Tracking will stop and your run will be saved.") },
        confirmButton = {
            TextButton(onClick = { confirm = false; command(TrackingService.FINISH) }, enabled = !view.busy,
                modifier = Modifier.testTag("confirm-finish")) { Text("Finish run") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable

private fun FinishSwipe(enabled: Boolean, onFinish: () -> Unit) {

    var width by remember { mutableIntStateOf(0) }

    var drag by remember { mutableFloatStateOf(0f) }

    val thumb = with(LocalDensity.current) { 60.dp.toPx() }

    val maxDrag = (width - thumb).coerceAtLeast(1f)

    val latestFinish by rememberUpdatedState(onFinish)

    Box(Modifier.fillMaxWidth().heightIn(min = 68.dp).testTag("finish-slider")

        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(34.dp)).onSizeChanged { width = it.width }

        .pointerInput(enabled, width) {

            detectHorizontalDragGestures(onDragEnd = {

                if (enabled && drag >= maxDrag * 0.9f) latestFinish()

                drag = 0f

            }, onDragCancel = { drag = 0f }) { change, amount ->

                if (enabled) { change.consume(); drag = (drag + amount).coerceIn(0f, maxDrag) }

            }

        }, contentAlignment = Alignment.Center) {

        Text("Swipe to finish", Modifier.padding(horizontal = 68.dp, vertical = 10.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)

        Surface(Modifier.align(Alignment.CenterStart).offset { IntOffset(drag.roundToInt(), 0) }.padding(4.dp).size(60.dp),

            color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(30.dp)) {

            Box(contentAlignment = Alignment.Center) { Text("→", fontSize = 30.sp) }

        }

    }

}



@Composable
private fun Summary(s: RunSnapshot, account: AccountView, busy: Boolean, error: String?, onDiscard: () -> Unit, onNew: () -> Unit) {
    var confirmDiscard by rememberSaveable(s.runId) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var showSplits by rememberSaveable(s.runId) { mutableStateOf(false) }
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { if (!busy) confirmDiscard = false },
        title = { Text("Delete this run?") },
        text = { Text(error ?: "This permanently deletes the run and its photo. Any shared link will be revoked when deletion syncs.") },
        confirmButton = {
            TextButton(onClick = onDiscard, enabled = !busy, modifier = Modifier.testTag("confirm-delete")) {
                Text("Delete run", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }, enabled = !busy) { Text("Cancel") } },
    )

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Run saved", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Box {
            TextButton(onClick = { menu = true }, enabled = !busy) { Text("More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Delete run") }, onClick = { menu = false; confirmDiscard = true },
                    modifier = Modifier.testTag("discard-run"))
            }
        }
    }
    s.startedUtcMs?.let { Text(runDate(it), style = MaterialTheme.typography.bodySmall) }

    SavedRunStatus(s.runId, account)
    val measured = s.segments.isNotEmpty() || s.distanceMeters > 0
    Text("Active time  ${time(s.activeDurationMs)}", style = MaterialTheme.typography.titleLarge)
    Text("Distance  ${if (measured) "${number(s.distanceMeters / s.settings.units.metersPerUnit)} ${unitLabel(s.settings.units)}" else "—"}",
        style = MaterialTheme.typography.titleLarge)
    Text("Average pace  ${s.averagePaceMsPerUnit?.let { "${pace(it)}/${unitLabel(s.settings.units)}" } ?: "—"}",
        style = MaterialTheme.typography.titleLarge)

    com.example.runningapp.photos.RunPhotoButton(s)
    Button(onClick = onNew, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("new-run")) { Text("Done") }

    com.example.runningapp.sharing.RunSharing(s.runId)

    val partial = s.partialSplit()
    if (s.splits.isNotEmpty() || partial != null) {
        TextButton(onClick = { showSplits = !showSplits }) { Text(if (showSplits) "Hide splits" else "Show splits") }
        if (showSplits) {
            s.splits.forEach { Text("${it.number} ${unitLabel(s.settings.units)}   ·   ${time(it.durationMs)}", fontSize = 20.sp) }
            partial?.let {
                Text("Partial · ${number(it.distanceMeters / s.settings.units.metersPerUnit)} ${unitLabel(s.settings.units)}", fontSize = 20.sp)
                Text("${time(it.durationMs)} · ${pace(it.paceMsPerUnit)}/${unitLabel(s.settings.units)}", fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun SavedRunStatus(runId: String, account: AccountView) {
    val context = LocalContext.current
    val dao = remember { RunDatabase.get(context).runs() }
    val status by remember(runId) { dao.savedRunSync(runId) }.collectAsState(initial = null)
    val session = account.session
    val signedIn by produceState(session?.expired() == false, session) {
        value = session?.expired() == false
        if (value && session != null) {
            kotlinx.coroutines.delay((session.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0))
            value = false
        }
    }
    val label = when {
        status?.cloudOwnerId == null -> "Saved on this phone"
        status?.cloudOwnerId != session?.ownerId -> "Saved on this phone"
        status?.status == "SYNCED" -> "Saved on this phone and in your account"
        !signedIn || status?.status == "AUTH" -> "Saved on this phone · Sign in again to sync"
        status?.status == "PENDING" -> "Saved on this phone · Waiting to sync"
        status?.status == "BLOCKED" -> "Saved on this phone · Sync needs attention"
        else -> "Saved on this phone"
    }
    Text(label, Modifier.testTag("saved-run-status"), style = MaterialTheme.typography.bodyMedium)
}

internal fun runDate(ms: Long) =
    DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

@Composable

private fun Metric(label: String, value: String, large: Boolean = false) {

    Column {

        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text(value, fontSize = if (large) 54.sp else 38.sp, fontWeight = FontWeight.Bold)

    }

}

internal fun unitLabel(units: RunUnits) = if (units == RunUnits.MILES) "mi" else "km"

internal fun number(value: Double) = String.format(Locale.getDefault(), "%.2f", value)

private fun pace(value: Double?) = value?.takeIf { it.isFinite() && it >= 0 }?.let { time(it.toLong()) } ?: "—"

internal fun time(ms: Long): String {

    val seconds = ms / 1_000

    return if (seconds >= 3_600) String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3_600, seconds / 60 % 60, seconds % 60)

        else String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)

}
