package com.example.runningapp.updates

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun UpdatePanel(model: UpdateModel, inSettings: Boolean, canInstall: Boolean) {
    val release = model.update
    if (!inSettings && release == null) return
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        release?.let {
            Text("WAYiRUN ${it.versionName} is available", style = MaterialTheme.typography.titleMedium)
            if (!canInstall) Text("Finish your run to install the update.")
            OutlinedButton(enabled = !model.busy && canInstall, onClick = {
                if (model.ready) model.install(context) else model.download()
            }) { Text(if (model.ready) "Install update" else "Download update") }
        }
        model.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (inSettings) TextButton(enabled = !model.busy, onClick = { model.check(automatic = false) }) {
            Text("Check for updates")
        }
    }
}
