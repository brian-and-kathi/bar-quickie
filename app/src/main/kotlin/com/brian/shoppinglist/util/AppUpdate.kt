package com.brian.shoppinglist.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.brian.shoppinglist.R
import java.io.File
import kotlin.concurrent.thread

object AppUpdate {
    private const val APK_TYPE = "application/vnd.android.package-archive"
    private const val PREFS = "app_update"
    private const val CHECKED_AT = "checked_at"
    private const val VERSION = "version_name"
    private const val URL = "apk_url"
    private const val DISMISSED = "dismissed_version"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val waiters = mutableListOf<(ReleaseOffer?) -> Unit>()
    private val promptLock = Any()
    private var refreshInFlight = false
    private var promptedVersion: String? = null
    private var shownOffer: ReleaseOffer? = null
    private var installInFlight = false

    fun offer(context: Context): ReleaseOffer? {
        val stored = readOffer(context) ?: return null
        if (!isNewerRelease(installedVersionName(context), stored.versionName)) return null
        return stored
    }

    fun shownOffer(context: Context): ReleaseOffer? {
        val offer = shownOffer ?: return null
        if (prefs(context).getString(DISMISSED, null) == offer.versionName) return null
        return offer
    }

    fun dismiss(context: Context, versionName: String) {
        prefs(context).edit().putString(DISMISSED, versionName).apply()
        if (shownOffer?.versionName == versionName) shownOffer = null
    }

    fun hidePrompt() {
        shownOffer = null
    }

    fun claimPrompt(context: Context, offer: ReleaseOffer): Boolean {
        synchronized(promptLock) {
            val dismissed = prefs(context).getString(DISMISSED, null)
            if (!shouldPromptForUpdate(offer.versionName, dismissed, promptedVersion)) return false
            promptedVersion = offer.versionName
            shownOffer = offer
            return true
        }
    }

    fun refreshAsync(activity: Activity, onResult: (ReleaseOffer?) -> Unit) {
        val app = activity.applicationContext
        fun deliver(offer: ReleaseOffer?) {
            onMain {
                if (activity.isFinishing || activity.isDestroyed) return@onMain
                onResult(offer)
            }
        }
        val checkedAt = prefs(app).getLong(CHECKED_AT, 0L)
        if (!isReleaseCheckDue(checkedAt, System.currentTimeMillis())) {
            deliver(offer(app))
            return
        }
        synchronized(waiters) {
            waiters.add { result -> deliver(result) }
            if (refreshInFlight) return
            refreshInFlight = true
        }
        thread(name = "shopping-list-update") {
            val found = try {
                fetchAndStore(app)
            } catch (_: Exception) {
                false
            }
            val result = if (found) offer(app) else null
            val pending = synchronized(waiters) {
                refreshInFlight = false
                waiters.toList().also { waiters.clear() }
            }
            pending.forEach { it(result) }
        }
    }

    fun startInstall(activity: Activity, offer: ReleaseOffer): Boolean {
        if (installInFlight) return false
        if (!activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, R.string.update_allow, Toast.LENGTH_LONG).show()
            try {
                activity.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${activity.packageName}")
                    )
                )
            } catch (_: Exception) {
                Toast.makeText(activity, R.string.update_failed, Toast.LENGTH_LONG).show()
            }
            return false
        }
        installInFlight = true
        shownOffer = null
        Toast.makeText(activity, R.string.update_downloading, Toast.LENGTH_SHORT).show()
        thread(name = "shopping-list-update") {
            val file = try {
                ReleaseLookup.downloadApk(offer.apkUrl, activity.applicationContext.cacheDir)
            } catch (_: Exception) {
                null
            }
            onMain {
                installInFlight = false
                if (activity.isFinishing || activity.isDestroyed) return@onMain
                if (file == null || !downloadedApkCanUpgrade(activity, file) || !launchInstaller(activity, file)) {
                    Toast.makeText(activity, R.string.update_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
        return true
    }

    private fun fetchAndStore(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val result = try {
            ReleaseLookup.queryLatest()
        } catch (_: Exception) {
            prefs(context).edit().putLong(CHECKED_AT, now).apply()
            return false
        }
        return when (result) {
            is LatestRelease.Found -> {
                val offer = releaseOffer(
                    result.release.version,
                    result.release.downloadUrl,
                    installedVersionName(context)
                )
                writeCheck(context, now, offer)
                offer != null
            }
            LatestRelease.Unavailable, LatestRelease.Unreadable -> {
                prefs(context).edit().putLong(CHECKED_AT, now).apply()
                false
            }
        }
    }

    private fun downloadedApkCanUpgrade(context: Context, file: File): Boolean {
        val archived = archiveInfo(context, file) ?: return false
        val installed = installedPackage(context)
        return isInstallableUpgrade(
            archived.packageName,
            archived.versionCode(),
            installed.versionCode()
        )
    }

    private fun launchInstaller(activity: Activity, file: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                file
            )
            activity.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, APK_TYPE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun onMain(block: () -> Unit) {
        mainHandler.post(block)
    }

    private fun installedVersionName(context: Context): String {
        return installedPackage(context).versionName.orEmpty()
    }

    private fun installedPackage(context: Context): PackageInfo {
        val manager = context.packageManager
        val name = context.packageName
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageInfo(name, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageInfo(name, 0)
        }
    }

    private fun archiveInfo(context: Context, file: File): PackageInfo? {
        val manager = context.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            manager.getPackageArchiveInfo(file.absolutePath, 0)
        }
    }

    private fun readOffer(context: Context): ReleaseOffer? {
        val version = prefs(context).getString(VERSION, null)?.trim().orEmpty()
        val url = prefs(context).getString(URL, null)?.trim().orEmpty()
        if (version.isEmpty() || !url.startsWith("https://")) return null
        return ReleaseOffer(version, url)
    }

    private fun writeCheck(context: Context, checkedAtMillis: Long, offer: ReleaseOffer?) {
        val editor = prefs(context).edit().putLong(CHECKED_AT, checkedAtMillis)
        if (offer == null) {
            editor.remove(VERSION).remove(URL)
        } else {
            editor.putString(VERSION, offer.versionName).putString(URL, offer.apkUrl)
        }
        editor.apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

private fun PackageInfo.versionCode(): Long {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        longVersionCode
    } else {
        @Suppress("DEPRECATION")
        versionCode.toLong()
    }
}
