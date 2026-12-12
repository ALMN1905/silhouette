package org.siloserver.silo.common.update

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.siloserver.silo.common.R

/**
 * Checks for a newer release, downloads it and hands it to Android's package
 * installer. Plain platform dialogs, so the phone and the TV share it and the
 * D-pad works without extra focus handling. Android only installs an update
 * signed with the installed app's key.
 */
class UpdateActivity : Activity() {
    private val scope: CoroutineScope = MainScope()
    private var dialog: AlertDialog? = null
    private var download: Job? = null

    private val installStatus = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                    if (confirm != null) startActivity(confirm) else showMessage(getString(R.string.update_failed))
                }
                PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> finish()
                else -> {
                    Log.w(TAG, "install failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                    showMessage(getString(R.string.update_failed))
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this,
            installStatus,
            IntentFilter(ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        check()
    }

    override fun onDestroy() {
        unregisterReceiver(installStatus)
        dialog?.setOnCancelListener(null)
        dialog?.dismiss()
        scope.cancel()
        super.onDestroy()
    }

    private fun check() {
        val installed = AppVersion.installed(
            intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty(),
            intent.getStringExtra(EXTRA_BUILD_NUMBER).orEmpty(),
        )
        show(dialogBuilder().setMessage(R.string.update_checking))
        scope.launch {
            val release = try {
                withContext(Dispatchers.IO) { AppReleases.latest(packageName) }
            } catch (e: Exception) {
                Log.w(TAG, "update check failed", e)
                showMessage(getString(R.string.update_checkFailed))
                return@launch
            }
            if (release == null || installed == null || release.version <= installed) {
                showMessage(getString(R.string.update_upToDate, installed?.label.orEmpty()))
            } else {
                offer(release)
            }
        }
    }

    private fun offer(release: AppRelease) {
        show(
            dialogBuilder()
                .setMessage(getString(R.string.update_available, release.version.label))
                .setPositiveButton(R.string.update_install) { _, _ -> install(release) }
                .setNegativeButton(R.string.update_later) { _, _ -> finish() },
        )
    }

    private fun install(release: AppRelease) {
        show(
            dialogBuilder()
                .setMessage(getString(R.string.update_downloading, 0))
                .setNegativeButton(android.R.string.cancel) { _, _ -> finish() },
        )
        download = scope.launch {
            try {
                withContext(Dispatchers.IO) { writeSession(release, coroutineContext[Job]!!) }
                dialog?.setMessage(getString(R.string.update_installing))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "download failed", e)
                showMessage(getString(R.string.update_failed))
            }
        }
    }

    /** Streams the APK into an install session and commits it. */
    private fun writeSession(release: AppRelease, job: Job) {
        val installer = packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(packageName)
        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                val connection = AppReleases.open(release.apkUrl)
                try {
                    val total = connection.contentLengthLong
                    connection.inputStream.use { input ->
                        session.openWrite("base.apk", 0, total).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            var shown = 0
                            while (true) {
                                job.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                val percent = if (total > 0) (done * 100 / total).toInt() else 0
                                if (percent != shown) {
                                    shown = percent
                                    runOnUiThread { dialog?.setMessage(getString(R.string.update_downloading, percent)) }
                                }
                            }
                            session.fsync(output)
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                job.ensureActive()
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val status = PendingIntent.getBroadcast(
                    this,
                    sessionId,
                    Intent(ACTION_STATUS).setPackage(packageName),
                    flags,
                )
                session.commit(status.intentSender)
                committed = true
            }
        } finally {
            if (!committed) installer.abandonSession(sessionId)
        }
    }

    private fun dialogBuilder(): AlertDialog.Builder =
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(R.string.update_title)
            .setOnCancelListener { finish() }

    private fun showMessage(message: String) {
        show(dialogBuilder().setMessage(message).setPositiveButton(android.R.string.ok) { _: DialogInterface, _: Int -> finish() })
    }

    private fun show(builder: AlertDialog.Builder) {
        if (isFinishing || isDestroyed) return
        dialog?.setOnCancelListener(null)
        dialog?.dismiss()
        dialog = builder.show()
    }

    companion object {
        const val EXTRA_VERSION_NAME = "versionName"
        const val EXTRA_BUILD_NUMBER = "buildNumber"
        private const val ACTION_STATUS = "org.siloserver.silo.common.update.INSTALL_STATUS"
        private const val TAG = "AppUpdate"
    }
}
