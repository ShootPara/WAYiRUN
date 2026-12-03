package com.example.runningapp.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.example.runningapp.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

class UpdateFileProvider : FileProvider()

internal class ApkRepository(private val context: Context) {
    private val releases = "https://github.com/ShootPara/WAYiRUN/releases"
    private val directory = File(context.cacheDir, "updates")
    fun artifact(update: ApkUpdate) = File(directory, "WAYiRUN-${update.versionCode}.apk")

    fun readFeed(): String {
        val body = ByteArrayOutputStream()
        fetch("$releases/latest/download/wayirun-update.json", 4096, body)
        return body.toString(Charsets.UTF_8.name())
    }

    fun download(update: ApkUpdate) {
        check(BuildConfig.PRODUCTION_READY && context.packageName == PRODUCTION_PACKAGE)
        val apk = artifact(update)
        if (apk.isFile && runCatching { verify(apk, update) }.isSuccess) return
        check(directory.isDirectory || directory.mkdirs())
        val partial = File.createTempFile("download-", ".apk", directory)
        try {
            partial.outputStream().use { fetch("$releases/download/v${update.versionName}/WAYiRUN.apk", update.size, it) }
            verify(partial, update)
            check(partial.renameTo(apk))
            directory.listFiles()?.filter { it != apk && it.name.startsWith("WAYiRUN-") }?.forEach { it.delete() }
        } finally {
            partial.delete()
        }
    }

    @Suppress("DEPRECATION")
    private fun verify(file: File, update: ApkUpdate) {
        check(file.length() == update.size)
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> input.consumeChunks { bytes, count -> digest.update(bytes, 0, count) } }
        check(digest.digest().joinToString("") { "%02x".format(it) } == update.sha256)
        val pm = context.packageManager
        val candidate = requireNotNull(pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES))
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        check(candidate.packageName == installed.packageName && candidate.longVersionCode == update.versionCode.toLong()
            && candidate.longVersionCode > installed.longVersionCode && candidate.versionName == update.versionName)
        fun signers(info: PackageInfo) = requireNotNull(info.signingInfo).apkContentsSigners.map { it.toCharsString() }.toSet()
        val expected = signers(installed)
        check(expected.isNotEmpty() && signers(candidate) == expected)
    }

    private fun fetch(address: String, limit: Long, output: OutputStream) {
        check(BuildConfig.PRODUCTION_READY)
        var url = URL(address)
        repeat(6) {
            require(url.protocol == "https" && url.userInfo == null && (url.port == -1 || url.port == 443))
            require(url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                connectTimeout = 8000
                readTimeout = 20000
            }
            try {
                when (connection.responseCode) {
                    301, 302, 303, 307, 308 -> url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                    200 -> {
                        var total = 0L
                        connection.inputStream.use { input ->
                            input.consumeChunks { bytes, count ->
                                total += count
                                check(total <= limit)
                                output.write(bytes, 0, count)
                            }
                        }
                        return
                    }
                    else -> error("Download unavailable")
                }
            } finally {
                connection.disconnect()
            }
        }
        error("Too many redirects")
    }
}

private inline fun InputStream.consumeChunks(consume: (ByteArray, Int) -> Unit) {
    val buffer = ByteArray(32768)
    while (true) {
        val count = read(buffer)
        if (count < 0) return
        consume(buffer, count)
    }
}
