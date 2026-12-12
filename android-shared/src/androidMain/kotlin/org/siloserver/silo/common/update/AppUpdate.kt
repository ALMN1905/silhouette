package org.siloserver.silo.common.update

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Entry points of the in-app update. */
object AppUpdate {
    private const val PREFS = "silhouette_update"
    private const val KEY_LAST_CHECK = "last_check"
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** The "Check for updates" action: always answers, also when up to date. */
    fun check(context: Context, versionName: String, buildNumber: String) {
        context.startActivity(intent(context, versionName, buildNumber))
    }

    /** At app start, at most once a day: opens only when a newer release exists. */
    fun checkDaily(activity: Activity, scope: CoroutineScope, versionName: String, buildNumber: String) {
        val preferences = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - preferences.getLong(KEY_LAST_CHECK, 0L) in 0 until CHECK_INTERVAL_MS) return
        val installed = AppVersion.installed(versionName, buildNumber) ?: return
        scope.launch {
            val release = try {
                withContext(Dispatchers.IO) { AppReleases.latest(activity.packageName) }
            } catch (e: Exception) {
                // No network or GitHub unavailable: try again at the next start.
                Log.w("AppUpdate", "update check failed", e)
                return@launch
            }
            preferences.edit().putLong(KEY_LAST_CHECK, now).apply()
            if (release != null && release.version > installed && !activity.isFinishing) {
                activity.startActivity(intent(activity, versionName, buildNumber))
            }
        }
    }

    private fun intent(context: Context, versionName: String, buildNumber: String): Intent =
        Intent(context, UpdateActivity::class.java)
            .putExtra(UpdateActivity.EXTRA_VERSION_NAME, versionName)
            .putExtra(UpdateActivity.EXTRA_BUILD_NUMBER, buildNumber)
            .apply { if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
}
