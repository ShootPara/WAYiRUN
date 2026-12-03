package com.example.runningapp.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.runningapp.account.AccountSession
import com.example.runningapp.domain.*
import com.example.runningapp.storage.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import java.io.File
import java.util.UUID

class PhotoEditorTest {
    @Test fun indoorEditorUsesRunStartWeatherOfflineBeforeArchiveSync() {
        snapshot=snapshot.copy(settings=snapshot.settings.copy(mode=RunMode.INDOOR))
        runBlocking {
            dao.putOperation(dao.operation(snapshot.runId)!!.copy(status="PENDING"))
            dao.captureWeather(coarseWeatherContext(snapshot.runId,40.8,-74.0,0))
            dao.cacheWeather(snapshot.runId,weatherFixture())
        }
        val api=WeatherFakeApi().apply {respond={throw AssertionError("Cached weather must not need a connection")}}
        show(api)
        compose.waitUntil(15000) {compose.onAllNodesWithTag("photo-overlay-Weather").fetchSemanticsNodes().any {!it.config.contains(SemanticsProperties.Disabled)}}
        ready()
        compose.onNodeWithTag("photo-overlay-Weather").performScrollTo().assertIsOn()
        compose.onNodeWithText("Keep on this run").performScrollTo().performClick()
        assertNotNull(saved().weather);assertEquals(0,api.calls)
    }

    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private lateinit var db: RunDatabase
    private lateinit var draft: File
    private lateinit var snapshot: RunSnapshot
    private val visible=mutableStateOf(true)
    private var account: AccountSession?=AccountSession("alice",null,null,"test-session",Long.MAX_VALUE)
    private val dao get()=db.runs()
    @Before fun setup() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        db=Room.inMemoryDatabaseBuilder(context,RunDatabase::class.java).build()
        val id=UUID.randomUUID().toString()
        val run=RunController(id,RunSettings(RunMode.OUTDOOR,RunUnits.MILES,0,RunGoal.None,null),RunClock {RunTime(0,0)})
        run.start();run.finish();snapshot=run.snapshot()
        runBlocking {
            RunRepository(dao).save(run.checkpoint(),"photo-editor-test","UTC",0,false,cloudOwnerId="alice")
            dao.putOperation(dao.operation(id)!!.copy(status="SYNCED"))
            dao.putRoute(RoutePoint(0,id,1,0,40.0,-74.0,5f));dao.putRoute(RoutePoint(0,id,1,1000,40.001,-73.999,5f))
        }
        draft=File(File(context.cacheDir,"photos").apply {mkdirs()},"draft-$id.jpg")
        val image=Bitmap.createBitmap(600,800,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.BLUE)}
        draft.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,95,it)};image.recycle()
        compose.activityRule.scenario.onActivity {it.setTurnScreenOn(true);it.setShowWhenLocked(true)}
    }
    @After fun close() {
        compose.runOnIdle {visible.value=false};compose.waitForIdle()
        draft.delete();db.close()
    }
    private fun show(api: WeatherFakeApi, restoration: StateRestorationTester?=null, keepOpen: Boolean=false) {
        val content: @androidx.compose.runtime.Composable () -> Unit = {
            MaterialTheme(colorScheme=if(androidx.compose.foundation.isSystemInDarkTheme()) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                if(visible.value)PhotoDialog(snapshot,{visible.value=false},dao,api,{account},{if(!keepOpen)visible.value=false})
            }
        }
        if(restoration!=null)restoration.setContent(content) else compose.setContent(content)
    }
    private fun ready() {
        compose.waitUntil(15000) {compose.onAllNodesWithText("Keep on this run").fetchSemanticsNodes().any { !it.config.contains(SemanticsProperties.Disabled) }}
    }
    private fun saved(): RunPhoto {
        compose.waitUntil(15000) {runBlocking {dao.photo(snapshot.runId)!=null}}
        return runBlocking {dao.photo(snapshot.runId)!!}
    }
    private fun capture(name: String) {
        val directory=File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir(null),"milestone-5-1").apply {mkdirs()}
        val configuration=compose.activity.resources.configuration
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let {image ->
            File(directory,"$name-${configuration.uiMode}-${configuration.fontScale}.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
    }

    @Test fun keepWhileWeatherPendingIgnoresLateResult() {
        val gate=CompletableDeferred<JSONObject>();val api=WeatherFakeApi().apply {respond={gate.await()}}
        show(api);ready();compose.waitUntil(15000) {api.calls==1}
        compose.onNodeWithText("Keep on this run").performScrollTo().performClick()
        val first=saved();assertNull(first.weather);assertFalse(JSONObject(first.options).getBoolean("weather"))
        gate.complete(JSONObject().put("weather",JSONObject(weatherFixture())))
        compose.waitForIdle()
        val later=runBlocking {dao.photo(snapshot.runId)!!}
        assertEquals(first.revision,later.revision);assertArrayEquals(first.jpeg,later.jpeg);assertNull(later.weather)
    }

    @Test fun snapshotSurvivesEditorRestorationAndMatchesSavedUpload() {
        val api=WeatherFakeApi();val restoration=StateRestorationTester(compose)
        show(api,restoration)
        compose.waitUntil(15000) {compose.onAllNodesWithTag("photo-overlay-Weather").fetchSemanticsNodes().any {!it.config.contains(SemanticsProperties.Disabled)}}
        ready();restoration.emulateSavedInstanceStateRestore();ready()
        compose.onNodeWithText("Your run photo").performScrollTo();capture("weather-editor-preview")
        compose.onNodeWithTag("photo-overlay-Weather").performScrollTo().assertIsOn();capture("weather-editor-controls")
        compose.onNodeWithText("Keep on this run").performScrollTo();capture("weather-editor-keep")
        compose.onNodeWithText("Keep on this run").performScrollTo().performClick()
        val photo=saved();assertEquals(1,api.calls)
        assertEquals(JSONObject(weatherFixture()).toString(),JSONObject(photo.weather!!).toString())
        assertEquals(photo.weather,String(java.util.Base64.getDecoder().decode(photoUploadHeaders(photo)["X-Photo-Weather"]),Charsets.UTF_8))
        assertTrue(JSONObject(photo.options).getBoolean("weather"))
    }

    @Test fun openEditorCanResolveAfterSyncThenKeepWeatherOff() {
        runBlocking {dao.putOperation(dao.operation(snapshot.runId)!!.copy(status="PENDING"))}
        val api=WeatherFakeApi();show(api);ready()
        compose.onNodeWithTag("photo-overlay-Weather").performScrollTo().assertIsNotEnabled()
        assertEquals(0,api.calls)
        runBlocking {dao.putOperation(dao.operation(snapshot.runId)!!.copy(status="SYNCED"))}
        compose.waitUntil(15000) {api.calls==1};ready()
        compose.onNodeWithTag("photo-overlay-Weather").performScrollTo().performClick()
        ready();compose.onNodeWithText("Keep on this run").performScrollTo().performClick()
        val photo=saved();assertNull(photo.weather);assertFalse(JSONObject(photo.options).getBoolean("weather"))
    }

    @Test fun keptPhotoShowsUploadFailureThenConfirmedAccountSave() {
        draft.delete()
        runBlocking {dao.putPhoto(RunPhoto(snapshot.runId,"saved",byteArrayOf(-1,-40,-1,-39),"{}",false,syncError="REJECTED"))}
        show(WeatherFakeApi())
        compose.waitUntil(10000) {compose.onAllNodesWithText(photoSyncMessage("REJECTED")).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText(photoSyncMessage("REJECTED")).performScrollTo().assertIsDisplayed()
        runBlocking {dao.photoUploadResult(snapshot.runId,"saved","alice",true,null)}
        compose.waitUntil(10000) {compose.onAllNodesWithText("Photo kept on this run and synced to your account.").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText(photoSyncMessage("REJECTED")).assertDoesNotExist()
    }

    @Test fun accountChangeClosesEditorAndDiscardsLateReply() {
        val gate=CompletableDeferred<JSONObject>();val api=WeatherFakeApi().apply {respond={gate.await()}}
        show(api);ready();compose.waitUntil(15000) {api.calls==1}
        compose.runOnIdle {account=account!!.copy(ownerId="bob",token="different")}
        gate.complete(JSONObject().put("weather",JSONObject(weatherFixture())))
        compose.waitUntil(15000) {!visible.value}
        assertNull(runBlocking {dao.photo(snapshot.runId)})
    }

    @Test fun exitingEditorDiscardsPendingWeatherWithoutSavingPhoto() {
        val gate=CompletableDeferred<JSONObject>();val api=WeatherFakeApi().apply {respond={gate.await()}}
        show(api);ready();compose.waitUntil(15000) {api.calls==1}
        compose.onNodeWithText("Skip").performScrollTo().performClick()
        gate.complete(JSONObject().put("weather",JSONObject(weatherFixture())))
        compose.waitForIdle();assertFalse(visible.value);assertFalse(draft.exists())
        assertNull(runBlocking {dao.photo(snapshot.runId)})
    }

    @Test fun retryIsDisabledDuringCooldownThenPerformsNewLookup() {
        val api=WeatherFakeApi().apply {respond={
            if(calls==1) JSONObject().put("weather",JSONObject.NULL).put("reason","provider_timeout")
                .put("retryAfter",System.currentTimeMillis()+10000)
            else JSONObject().put("weather",JSONObject(weatherFixture()))
        }}
        val restoration=StateRestorationTester(compose)
        show(api,restoration);ready()
        compose.waitUntil(15000) {compose.onAllNodesWithText("Weather request timed out.",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Retry weather").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Keep on this run").performScrollTo().assertIsEnabled()
        restoration.emulateSavedInstanceStateRestore();ready()
        assertEquals(1,api.calls)
        compose.waitUntil(20000) {compose.onAllNodesWithText("Retry weather").fetchSemanticsNodes().any {!it.config.contains(SemanticsProperties.Disabled)}}
        assertEquals(1,api.calls) // Eligibility does not start an automatic provider loop.
        compose.onNodeWithText("Retry weather").performScrollTo().performClick()
        compose.waitUntil(15000) {compose.onAllNodesWithTag("photo-overlay-Weather").fetchSemanticsNodes().any {!it.config.contains(SemanticsProperties.Disabled)}}
        assertEquals(2,api.calls);ready()
        compose.onNodeWithText("Keep on this run").performScrollTo().performClick()
        assertNotNull(saved().weather)
    }

    @Test fun failedWeatherCooldownDoesNotBlockKeepOrSave() {
        val api=WeatherFakeApi().apply {respond={JSONObject().put("weather",JSONObject.NULL)
            .put("reason","retry_later").put("retryAfter",System.currentTimeMillis()+3600000)}}
        show(api,keepOpen=true);ready()
        compose.waitUntil(15000) {compose.onAllNodesWithText("Weather unavailable. Retry in",substring=true).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Retry weather").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Keep on this run").performScrollTo().assertIsEnabled().performClick()
        val photo=saved();assertNull(photo.weather);assertFalse(JSONObject(photo.options).getBoolean("weather"))
        compose.waitUntil(15000) {compose.onAllNodesWithText("Save a file").fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithText("Save a file").performScrollTo().assertIsEnabled()
        assertEquals(1,api.calls)
    }
}
