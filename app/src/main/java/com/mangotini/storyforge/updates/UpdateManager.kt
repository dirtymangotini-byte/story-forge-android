package com.mangotini.storyforge.updates

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Result of a network or install step. Errors carry a short plain-English message. */
sealed interface UpdateResult<out T> {
    data class Ok<T>(val value: T) : UpdateResult<T>
    data class Error(val message: String) : UpdateResult<Nothing>
}

/**
 * Talks to GitHub Releases only to check for an update and download its APK. Every call is
 * wrapped so no network, rate limit, or download error can crash Story Forge. Nothing is
 * installed without the user tapping Install update, and Android asks for permission before
 * the installer opens.
 *
 * Before the installer is opened, the downloaded APK is checked against the installed app:
 * same package name, not a lower version code, and the same signing certificate. If the
 * signature or version differs (for example an old install with a different signing key),
 * Story Forge shows a plain message that tells the user to uninstall the old app once.
 * Uninstalling deletes the local stories, so the message says that too.
 */
class UpdateManager(
    context: Context,
    private val apiBaseUrl: () -> String = { UpdateCheck.API_BASE_URL }
) {

    private val appContext = context.applicationContext

    /** Asks the GitHub API for the release list and reads the newest versioned release. */
    suspend fun fetchLatest(): UpdateResult<UpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val connection = openConnection(
                UpdateCheck.releasesUrl(apiBaseUrl()),
                accept = "application/vnd.github+json"
            )
            val code = connection.responseCode
            if (code == 403 || code == 429) {
                connection.disconnect()
                return@withContext UpdateResult.Error(
                    "GitHub is busy right now and asked Story Forge to wait. Try again later."
                )
            }
            if (code == 404) {
                connection.disconnect()
                return@withContext UpdateResult.Error(
                    "Story Forge could not find the update release on GitHub."
                )
            }
            if (code !in 200..299) {
                connection.disconnect()
                return@withContext UpdateResult.Error(
                    "GitHub could not answer the update check right now (code $code). Try again later."
                )
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            connection.disconnect()
            val info = UpdateCheck.parseReleasesJson(text)
            if (info == null) {
                UpdateResult.Error("Story Forge could not read the latest update details. Try again later.")
            } else {
                UpdateResult.Ok(info)
            }
        } catch (e: Exception) {
            UpdateResult.Error("Could not reach GitHub. Check your internet connection and try again.")
        }
    }

    /**
     * Downloads the APK into the app cache and checks that it opens as a Story Forge package.
     * Returns the saved file, or an error with a short message.
     */
    suspend fun downloadApk(url: String): UpdateResult<File> = withContext(Dispatchers.IO) {
        try {
            var current = URL(url)
            var redirects = 0
            var connection: HttpURLConnection
            while (true) {
                val candidate = openConnection(
                    current.toString(),
                    accept = "application/octet-stream",
                    followRedirects = false
                )
                val code = candidate.responseCode
                if (code in 300..399) {
                    val location = candidate.getHeaderField("Location")
                    candidate.disconnect()
                    if (location.isNullOrBlank() || redirects >= 5) {
                        return@withContext UpdateResult.Error("Could not download the update. Try again later.")
                    }
                    current = URL(location)
                    redirects++
                    continue
                }
                connection = candidate
                break
            }
            if (connection.responseCode !in 200..299) {
                val code = connection.responseCode
                connection.disconnect()
                return@withContext UpdateResult.Error(
                    "Could not download the update. GitHub answered with code $code."
                )
            }
            val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val temp = File(dir, "story-forge-update.apk.tmp")
            val target = File(dir, "story-forge-update.apk")
            connection.inputStream.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
            connection.disconnect()
            if (temp.length() <= 0L) {
                temp.delete()
                return@withContext UpdateResult.Error("The downloaded update file was empty. Try again.")
            }
            val archive = packageInfo(temp)
            if (archive == null || archive.packageName != appContext.packageName) {
                temp.delete()
                return@withContext UpdateResult.Error(
                    "The downloaded file is not a Story Forge update. Nothing was installed."
                )
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                return@withContext UpdateResult.Error("Could not save the update file. Try again.")
            }
            UpdateResult.Ok(target)
        } catch (e: Exception) {
            UpdateResult.Error("Could not download the update. Check your internet connection and try again.")
        }
    }

    /** True when Android already allows Story Forge to open its own update installer. */
    fun canInstall(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { appContext.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

    /**
     * Checks whether [apk] can install over the app on this phone. Returns an error when the
     * package name differs, the version code is lower than the installed app, or the signing
     * certificate differs. Never throws.
     */
    fun installCheck(apk: File): UpdateResult<Unit> = try {
        if (!apk.isFile || apk.length() <= 0L) {
            UpdateResult.Error("The downloaded file is not a Story Forge update. Nothing was installed.")
        } else {
            val archive = packageInfo(apk)
            if (archive == null || archive.packageName != appContext.packageName) {
                UpdateResult.Error("The downloaded file is not a Story Forge update. Nothing was installed.")
            } else {
                val installed = runCatching {
                    appContext.packageManager.getPackageInfo(appContext.packageName, signingFlags())
                }.getOrNull()
                when {
                    installed == null -> UpdateResult.Ok(Unit)
                    versionCodeOf(archive) < versionCodeOf(installed) -> conflict()
                    else -> {
                        val archiveCerts = signerDigests(archive)
                        val installedCerts = signerDigests(installed)
                        if (archiveCerts.isEmpty() || installedCerts.isEmpty() || archiveCerts != installedCerts) {
                            conflict()
                        } else {
                            UpdateResult.Ok(Unit)
                        }
                    }
                }
            }
        }
    } catch (t: Throwable) {
        UpdateResult.Error("Story Forge could not read the latest update details. Try again later.")
    }

    private fun conflict(): UpdateResult.Error = UpdateResult.Error(
        "This update cannot install over the old Story Forge app because the signing key or version does not match. " +
            "Uninstall the old Story Forge once, then install this APK again. Uninstalling deletes the local stories " +
            "and settings from the phone, so export your stories first if you need them."
    )

    /**
     * Opens the Android package installer for the downloaded APK. Never runs without a tap.
     * If the signature or version conflicts, the installer is not opened and a plain message
     * explains what to do.
     */
    fun install(apk: File): UpdateResult<Unit> {
        when (val check = installCheck(apk)) {
            is UpdateResult.Error -> return check
            is UpdateResult.Ok -> Unit
        }
        return try {
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                clipData = ClipData.newRawUri(apk.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(appContext.packageManager) == null) {
                UpdateResult.Error(
                    "No app on this phone can open the installer. Open the downloaded APK from your Files app."
                )
            } else {
                appContext.startActivity(intent)
                UpdateResult.Ok(Unit)
            }
        } catch (e: ActivityNotFoundException) {
            UpdateResult.Error(
                "No app on this phone can open the installer. Open the downloaded APK from your Files app."
            )
        } catch (e: SecurityException) {
            UpdateResult.Error(
                "No app on this phone can open the installer. Open the downloaded APK from your Files app."
            )
        } catch (t: Throwable) {
            UpdateResult.Error("Android could not open the installer. Try again.")
        }
    }

    /** The Android settings page where the user allows installs from Story Forge. */
    fun installSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun openConnection(
        url: String,
        accept: String,
        followRedirects: Boolean = true
    ): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = followRedirects
            setRequestProperty("User-Agent", "Story-Forge-Android")
            setRequestProperty("Accept", accept)
        }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun packageInfo(file: File): PackageInfo? =
        runCatching {
            appContext.packageManager.getPackageArchiveInfo(file.absolutePath, signingFlags())
        }.getOrNull()

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    /** SHA-256 digests of the signing certificates, as base64 strings. Empty when unknown. */
    @Suppress("DEPRECATION")
    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures: List<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = runCatching { info.signingInfo }.getOrNull()
            when (signing) {
                null -> null
                else -> runCatching {
                    signing.apkContentsSigners?.takeIf { it.isNotEmpty() }?.toList()
                        ?: signing.signingCertificateHistory?.toList()
                }.getOrNull()
            }
        } else {
            info.signatures?.toList()
        }
        if (signatures.isNullOrEmpty()) return emptySet()
        val out = LinkedHashSet<String>()
        for (signature in signatures) {
            runCatching {
                val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                out += Base64.encodeToString(digest, Base64.NO_WRAP)
            }
        }
        return out
    }
}
