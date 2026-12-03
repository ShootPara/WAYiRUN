package com.example.runningapp.photos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class RunCameraTest {
    @get:Rule val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun opensFrontSwitchesAndStartsFrontAgainOnRetake() {
        val pm = ApplicationProvider.getApplicationContext<Context>().packageManager
        assumeTrue(pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT) && pm.hasSystemFeature(PackageManager.FEATURE_CAMERA))
        val open = mutableStateOf(true)
        var captured: File? = null
        compose.setContent {
            if (open.value) RunCamera(onCancel = { open.value = false },
                onCaptured = { captured = it; open.value = false }, onUnavailable = { error("Camera unavailable") })
        }
        fun awaitLabel(label: String) = compose.waitUntil(20000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        try {
            awaitLabel("Front camera")
            compose.onNodeWithText("Switch camera").performClick()
            awaitLabel("Rear camera")
            compose.onNodeWithText("Cancel").performClick()
            compose.runOnIdle { open.value = true }
            awaitLabel("Front camera")
            compose.onNodeWithText("Take picture").performClick()
            compose.waitUntil(20000) { captured?.isFile == true }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(requireNotNull(captured).path, bounds)
            assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
        } finally {
            captured?.delete()
        }
    }
}
