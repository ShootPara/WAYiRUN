package com.example.runningapp.updates

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val PRODUCTION_PACKAGE = "com.unopenedparachute.wayirun"
internal const val MAX_APK_BYTES = 100L * 1024 * 1024

@Serializable
internal data class ApkUpdate(
    val packageName: String, val versionCode: Int, val versionName: String, val size: Long, val sha256: String,
)

internal fun parseUpdateFeed(json: String, installedCode: Int): ApkUpdate? {
    val update = Json.decodeFromString<ApkUpdate>(json)
    require(update.packageName == PRODUCTION_PACKAGE && update.versionCode > 0)
    require(update.versionName.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+""")))
    require(update.size in 1..MAX_APK_BYTES && update.sha256.matches(Regex("[0-9a-f]{64}")))
    return update.takeIf { it.versionCode > installedCode }
}
