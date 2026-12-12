package org.siloserver.silo.common.update

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** A published Silhouette release that carries an APK for this app. */
data class AppRelease(val version: AppVersion, val apkUrl: String)

/** A version name and tester build number, ordered oldest first. */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val build: Int,
) : Comparable<AppVersion> {
    val label: String get() = "$major.$minor.$patch ($build)"

    override fun compareTo(other: AppVersion): Int = compareValuesBy(
        this,
        other,
        AppVersion::major,
        AppVersion::minor,
        AppVersion::patch,
        AppVersion::build,
    )

    companion object {
        private val TAG = Regex("""v(\d+)\.(\d+)\.(\d+)-b(\d+)$""")

        /** From a release tag such as `silhouette-v1.2.0-b38`, or null. */
        fun fromTag(tag: String): AppVersion? = TAG.find(tag)?.destructured?.let { (major, minor, patch, build) ->
            AppVersion(major.toInt(), minor.toInt(), patch.toInt(), build.toInt())
        }

        /** From the installed app's version name and build number, or null. */
        fun installed(versionName: String, buildNumber: String): AppVersion? =
            fromTag("v${versionName.substringBefore('-')}-b${buildNumber.trim()}")
    }
}

/** Where releases are published. */
object AppReleases {
    private const val LATEST = "https://api.github.com/repos/ALMN1905/silhouette/releases/latest"

    /**
     * The latest release, or null when it has no APK named after [packageName].
     * Blocking; call off the main thread.
     */
    fun latest(packageName: String): AppRelease? {
        val connection = open(LATEST)
        try {
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val version = AppVersion.fromTag(json.getString("tag_name")) ?: return null
            val assets = json.getJSONArray("assets")
            for (index in 0 until assets.length()) {
                val asset = assets.getJSONObject(index)
                if (asset.getString("name") == "$packageName.apk") {
                    return AppRelease(version, asset.getString("browser_download_url"))
                }
            }
            return null
        } finally {
            connection.disconnect()
        }
    }

    /** A connected HTTPS GET that answered 200. GitHub rejects requests without a User-Agent. */
    fun open(url: String): HttpURLConnection {
        if (!url.startsWith("https://")) throw IOException("Refusing a non-HTTPS address")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Silhouette-updater")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            val code = connection.responseCode
            connection.disconnect()
            throw IOException("HTTP $code")
        }
        return connection
    }
}
