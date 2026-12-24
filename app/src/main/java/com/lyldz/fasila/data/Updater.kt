package com.lyldz.fasila.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.FileProvider
import com.lyldz.fasila.core.Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ReleaseInfo(
    val tag: String,
    val apkUrl: String,
    val sha256Url: String? = null,
    val apkSizeBytes: Long = 0L,
    val notes: String = ""
)

class IntegrityCheckException : IllegalStateException("APK SHA-256 doğrulaması başarısız.")

object Updater {

    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/lyldz/fasila/releases/latest"
    private const val MAX_APK_BYTES = 100L * 1024 * 1024
    private val SHA_REGEX = Regex("\\b([a-fA-F0-9]{64})\\b")

    fun parseExpectedSha256(raw: String): String? =
        SHA_REGEX.find(raw)?.groupValues?.getOrNull(1)?.lowercase()

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstallPackages(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    fun buildInstallPermissionIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    suspend fun checkLatest(currentVersion: String): Result<ReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Fasila-Android")
            }
            try {
                if (conn.responseCode == 404) return@runCatching null
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode}")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                if (tag.isEmpty() || !Version.isNewer(tag, currentVersion)) {
                    return@runCatching null
                }
                val assets = json.optJSONArray("assets") ?: return@runCatching null
                val downloads = (0 until assets.length()).mapNotNull(assets::optJSONObject)
                    .filter { it.optString("browser_download_url").startsWith("https://") }
                    .associateBy { it.optString("name") }
                val apkName = downloads.keys.firstOrNull { name ->
                    name.endsWith(".apk", ignoreCase = true) && downloads.containsKey("$name.sha256")
                }
                if (apkName == null) {
                    if (downloads.keys.any { it.endsWith(".apk", ignoreCase = true) }) {
                        throw IntegrityCheckException()
                    }
                    return@runCatching null
                }
                val apk = downloads.getValue(apkName)
                ReleaseInfo(
                    tag = tag,
                    apkUrl = apk.getString("browser_download_url"),
                    sha256Url = downloads.getValue("$apkName.sha256").getString("browser_download_url"),
                    apkSizeBytes = apk.optLong("size", 0L).coerceAtLeast(0L),
                    notes = json.optString("body", "").trim().take(600)
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAndInstallIntent(
        context: Context,
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val checksumUrl = release.sha256Url ?: throw IntegrityCheckException()
            val expectedSha = fetchSha256Text(checksumUrl)?.let(::parseExpectedSha256)
                ?: throw IntegrityCheckException()
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.name.endsWith(".apk") || old.name.endsWith(".part")) {
                    old.delete()
                }
            }

            val safeTag = release.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val partFile = File(updatesDir, "fasila-$safeTag.apk.part")
            val apkFile = File(updatesDir, "fasila-$safeTag.apk")

            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Fasila-Android")
            }
            try {
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                require(totalBytes <= MAX_APK_BYTES)
                var downloaded = 0L
                var lastReported = -1L
                onProgress(0L, totalBytes)

                conn.inputStream.use { input ->
                    partFile.outputStream().use { output ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            downloaded += read
                            require(downloaded <= MAX_APK_BYTES)
                            output.write(buf, 0, read)
                            if (downloaded - lastReported >= 131_072L) {
                                lastReported = downloaded
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, totalBytes)
                if (!expectedSha.equals(computeSha256(partFile), ignoreCase = true)) {
                    throw IntegrityCheckException()
                }
                // Parse with the .apk name because Android versions differ on archive suffix handling.
                check(partFile.renameTo(apkFile))
                verifyUpdatePackage(context, apkFile)
            } catch (t: Throwable) {
                partFile.delete()
                apkFile.delete()
                throw t
            } finally {
                conn.disconnect()
            }

            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyUpdatePackage(context: Context, apkFile: File) {
        val manager = context.packageManager
        val candidate = manager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            ?: throw IntegrityCheckException()
        val installed = manager.getPackageInfo(context.packageName, 0)
        if (candidate.packageName != installed.packageName ||
            PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(installed)
        ) throw IntegrityCheckException()
    }

    private fun fetchSha256Text(url: String): String? = runCatching {
        if (!url.startsWith("https://")) return@runCatching null
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Fasila-Android")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
