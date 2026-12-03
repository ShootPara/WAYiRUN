package com.example.runningapp.photos

import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitCancellation
import java.io.File

@Composable
internal fun RunCamera(onCancel: () -> Unit, onCaptured: (File) -> Unit, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val view = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FIT_CENTER
        }
    }
    var preferFront by remember { mutableStateOf(true) }
    var front by remember { mutableStateOf(true) }
    var canSwitch by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var taking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val showUnavailable by rememberUpdatedState(onUnavailable)
    val deliver by rememberUpdatedState(onCaptured)
    var attached by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { attached = false } }

    LaunchedEffect(lifecycle, view, preferFront) {
        withContext(Dispatchers.Main.immediate) {
            var provider: ProcessCameraProvider? = null
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val photo = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            try {
                val cameras = ProcessCameraProvider.awaitInstance(context)
                provider = cameras
                val hasFront = cameras.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                val hasBack = cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                check(hasFront || hasBack)
                front = hasFront && (preferFront || !hasBack)
                canSwitch = hasFront && hasBack
                val lens = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                cameras.bindToLifecycle(lifecycle, lens, preview, photo)
                capture = photo
                awaitCancellation()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                showUnavailable()
            } finally {
                capture = null
                provider?.unbind(preview, photo)
            }
        }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (capture == null) "Opening camera…" else if (front) "Front camera" else "Rear camera",
            style = MaterialTheme.typography.titleLarge)
        AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().weight(1f))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = capture != null && !taking, modifier = Modifier.fillMaxWidth(), onClick = {
            val camera = capture ?: return@Button
            taking = true
            error = null
            try {
                val file = File.createTempFile("capture-", ".jpg", File(context.cacheDir, "photos").apply { mkdirs() })
                camera.targetRotation = view.display?.rotation ?: Surface.ROTATION_0
                val options = ImageCapture.OutputFileOptions.Builder(file).setMetadata(
                    ImageCapture.Metadata().apply { isReversedHorizontal = front }
                ).build()
                camera.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        if (attached) deliver(file) else file.delete()
                    }
                    override fun onError(exception: ImageCaptureException) {
                        file.delete()
                        taking = false
                        error = "Could not take the photo. Try again."
                    }
                })
            } catch (_: Exception) {
                taking = false
                error = "Could not save the capture. Check the phone’s free space and try again."
            }
        }) { Text("Take picture") }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(enabled = !taking, onClick = onCancel) { Text("Cancel") }
            if (canSwitch) OutlinedButton(enabled = !taking && capture != null, onClick = { preferFront = !front }) {
                Text("Switch camera")
            }
        }
    }
}
