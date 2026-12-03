package com.example.runningapp.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.runningapp.BuildConfig
import com.example.runningapp.account.AccountView
import com.example.runningapp.domain.DistanceSource
import com.example.runningapp.domain.RunUnits
import com.example.runningapp.storage.RunDatabase
import com.example.runningapp.tracking.TrackingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

// Read just the summary fields from existing checkpoints. Route points, measurements and full
// controller state stay out of the list and are loaded through the normal run entry path.
@Serializable
private data class RecentCheckpoint(val snapshot: RecentSnapshot)

@Serializable
private data class RecentSnapshot(
    val startedUtcMs: Long?,
    val activeDurationMs: Long,
    val distanceMeters: Double,
    val settings: RecentSettings,
    val segments: List<RecentSegment> = emptyList(),
)

@Serializable
private data class RecentSettings(val units: RunUnits)

@Serializable
private data class RecentSegment(val source: DistanceSource)

private val summaryJson = Json { ignoreUnknownKeys = true }

@Composable
internal fun RecentRuns(account: AccountView, busy: Boolean) {
    val context = LocalContext.current
    val owner = account.session?.ownerId
    val local = remember {
        context.getSharedPreferences("local-settings", Context.MODE_PRIVATE).getString("local-owner", "").orEmpty()
    }
    val dao = remember { RunDatabase.get(context).runs() }
    var browserError by remember { mutableStateOf(false) }

    key(owner, local) {
        val summaries = remember {
            dao.recentRuns(owner, local).map { rows ->
                rows.mapNotNull { row ->
                    try {
                        row to summaryJson.decodeFromString<RecentCheckpoint>(row.checkpoint).snapshot
                    } catch (_: SerializationException) { null }
                }
            }.flowOn(Dispatchers.Default)
        }
        val runs by summaries.collectAsState(initial = emptyList())
        if (runs.isNotEmpty() && !account.busy) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Recent runs", style = MaterialTheme.typography.titleLarge)
                for ((row, run) in runs) {
                    OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("recent-run-${row.id}"),
                        onClick = { TrackingService.send(context, TrackingService.ENTER, runId = row.id) }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(run.startedUtcMs?.let(::runDate) ?: "Saved run")
                            val units = run.settings.units
                            val distance = if (run.segments.isEmpty() && run.distanceMeters == 0.0) "No distance recorded"
                                else "${number(run.distanceMeters / units.metersPerUnit)} ${unitLabel(units)}"
                            Text("$distance · ${time(run.activeDurationMs)}", style = MaterialTheme.typography.bodyMedium)
                            Text(if (row.hasPhoto) "Photo saved on this phone" else "No photo on this phone",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    if (!account.busy) {
        TextButton(enabled = !busy, onClick = {
            browserError = false
            try { context.startActivity(Intent(Intent.ACTION_VIEW, BuildConfig.API_ORIGIN.toUri())) }
            catch (_: android.content.ActivityNotFoundException) { browserError = true }
            catch (_: SecurityException) { browserError = true }
        }) { Text("Open full history on the web") }
        if (browserError) Text("Could not open your browser.", color = MaterialTheme.colorScheme.error)
    }
}
