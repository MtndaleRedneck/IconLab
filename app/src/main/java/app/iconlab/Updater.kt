package app.iconlab

import android.content.Context
import android.content.pm.PackageManager
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A published release that is newer than the installed app. */
data class UpdateInfo(
    val versionName: String,
    val notes: List<String>,
    val apkUrl: String,
    val size: Long,
    /** Lowercase hex SHA-256 from the release, or null when GitHub did not publish one. */
    val sha256: String?,
)

/**
 * Update check against this app's public GitHub releases, adapted from BingeMote. It runs automatically each time
 * the app cold-opens (there is no switch), only talks to github.com and githubusercontent.com over HTTPS, and every
 * failure ends quietly or with a plain message.
 */
object Updater {
    /** Icon Lab release tags are plain "v1.0" style. */
    const val TAG_PREFIX = "v"
    private const val DOWNLOAD_PREFIX = "https://github.com/MtndaleRedneck/IconLab/releases/download/"
    /** The releases list of the same repo as DOWNLOAD_PREFIX. */
    const val API = "https://api.github.com/repos/" + DOWNLOAD_PREFIX.removePrefix("https://github.com/").removeSuffix("/download/") + "?per_page=30"
    private const val MAX_APK = 150L * 1024 * 1024

