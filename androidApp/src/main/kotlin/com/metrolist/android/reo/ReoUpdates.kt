package com.metrolist.android.reo

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.metrolist.android.App
import com.metrolist.android.BuildConfig
import com.metrolist.android.R
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.branding.REO_BUILDS
import com.metrolist.shared.youtube.playback.PlaybackNetworkStateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

private const val CHANNEL = "reo-builds"
private const val REVISION_URL = "https://raw.githubusercontent.com/Arjun2006-pro/musicreo/main/.github/metrolist.sha"
private val revision = Regex("[0-9a-f]{40}")
private val lock = Mutex()
private val lastResult = MutableStateFlow<String?>(null)
private val checking = MutableStateFlow(false)

class ReoUpdateWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (!BuildConfig.REO_PLAYER) return Result.success()
        val app = applicationContext as App
        if (app.recovery.isRecovering) return Result.retry()
        app.startup.await()
        if (Settings.shared.checkForUpdates) checkRevision(app, automatic = true)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val work = WorkManager.getInstance(context)
            if (!Settings.shared.checkForUpdates) {
                work.cancelUniqueWork(CHANNEL)
                return
            }
            val request =
                PeriodicWorkRequestBuilder<ReoUpdateWorker>(24, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            work.enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

private suspend fun checkRevision(
    context: Context,
    automatic: Boolean,
) = withContext(Dispatchers.IO) {
    lock.withLock {
        if (!PlaybackNetworkStateStore.current.connected) {
            if (!automatic) lastResult.value = ""
            return@withLock
        }
        val prefs = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
        checking.value = true
        try {
            val request = URL(REVISION_URL).openConnection() as HttpsURLConnection
            val sha =
                try {
                    request.connectTimeout = 10000
                    request.readTimeout = 10000
                    request.instanceFollowRedirects = false
                    request.useCaches = false
                    if (request.responseCode != 200) throw IOException()
                    request.inputStream.bufferedReader().use { it.readLine().orEmpty().trim() }
                } finally {
                    request.disconnect()
                }
            if (!revision.matches(sha)) throw IOException()
            prefs.edit { putString("revision", sha) }
            lastResult.value = sha
            if (automatic && Settings.shared.checkForUpdates && Settings.shared.updateNotifications &&
                sha != BuildConfig.REO_REVISION && sha != prefs.getString("notified", null) && notifyBuild(context, sha)
            ) {
                prefs.edit { putString("notified", sha) }
            }
        } catch (_: IOException) {
            lastResult.value = ""
        } catch (_: SecurityException) {
            lastResult.value = ""
        } finally {
            checking.value = false
        }
    }
}

private fun notifyBuild(
    context: Context,
    sha: String,
): Boolean {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return false
    }
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (!manager.areNotificationsEnabled()) return false
    val title = context.getString(R.string.reo_updates)
    manager.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(context, 0, Intent(Intent.ACTION_VIEW, REO_BUILDS.toUri()), PendingIntent.FLAG_IMMUTABLE)
    manager.notify(
        18482,
        Notification
            .Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.reo_new, sha.take(8)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build(),
    )
    return true
}

@Composable
fun ReoUpdates() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val busy by checking.collectAsState()
    val latest by lastResult.collectAsState()
    val sha = latest ?: context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE).getString("revision", null)
    val settings = Settings.shared
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.reo_updates), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = settings.checkForUpdates, onCheckedChange = {
                    settings.checkForUpdates = it
                    ReoUpdateWorker.schedule(context)
                })
            }
            Text(stringResource(R.string.reo_update_info), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.reo_revision, BuildConfig.REO_REVISION.take(8)), style = MaterialTheme.typography.labelLarge)
            if (sha != null && !busy) {
                Text(
                    when (sha) {
                        "" -> stringResource(R.string.reo_failed)
                        BuildConfig.REO_REVISION -> stringResource(R.string.reo_current)
                        else -> stringResource(R.string.reo_new, sha.take(8))
                    },
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            TextButton(enabled = !busy, onClick = { scope.launch { checkRevision(context, automatic = false) } }) {
                Text(stringResource(if (busy) R.string.updates_checking else R.string.updates_check))
            }
        }
    }
}
