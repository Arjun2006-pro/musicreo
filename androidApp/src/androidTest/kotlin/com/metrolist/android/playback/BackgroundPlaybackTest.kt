package com.metrolist.android.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.metrolist.android.App
import com.metrolist.android.MainActivity
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.spreadShuffled
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Exercise the service contract on a clean, offline emulator with a generated silent WAV. */
class BackgroundPlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }

    @Test
    fun mediaClockAdvancesAfterHomeAndScreenOff() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("reoOfflineProbe") == "true")
        val file = File(context.filesDir, "probe.wav")
        check(file.length() > 44)
        // A new install deliberately disables the service until setup is complete.
        val app = context.applicationContext as App
        instrumentation.runOnMainSync {
            check(app.ensureBoundServiceInfrastructure())
            if (!app.onboardingManager.isComplete) app.completeOnboarding(sendCrashReports = false)
        }
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val service = CompletableFuture<MusicService>()
        val connection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName,
                    binder: IBinder,
                ) {
                    service.complete((binder as MusicService.MusicBinder).getService())
                }

                override fun onServiceDisconnected(name: ComponentName) = Unit
            }
        val intent = Intent(context, MusicService::class.java).putExtra("internal_bind", true)
        check(context.bindService(intent, connection, Context.BIND_AUTO_CREATE))
        try {
            val music = service.get(30, TimeUnit.SECONDS)
            runBlocking { withTimeout(30000L) { music.awaitPlaybackRestore() } }
            val player = music.player
            check(!Settings.shared.stopMusicOnTaskClear)
            val song = SongItem("offlineprobe", "Offline probe", null, emptyList(), null, 90L, isLocal = true)
            val order = listOf(song, song.copy(id = "secondprobe"), song).spreadShuffled()
            check(order.count { it.id == song.id } == 2)
            check(RustPlayback.stopDelay(true, true, false) < 0)
            check(RustPlayback.stopDelay(true, true, true) == 0L)
            instrumentation.runOnMainSync {
                player.setQueue(listOf(song))
                player.play(song, Uri.fromFile(file).toString())
            }
            runBlocking { withTimeout(25000L) { player.isPlaying.first { it } } }

            fun position(): Long {
                var result = 0L
                instrumentation.runOnMainSync { result = player.getRealtimePositionMs() }
                return result
            }
            val start = position()
            shell("input keyevent KEYCODE_HOME")
            SystemClock.sleep(3500)
            val home = position()
            check(home - start > 1500L && player.isPlaying.value) { "Playback stopped after Home: $start -> $home" }
            shell("input keyevent KEYCODE_SLEEP")
            SystemClock.sleep(4000)
            check(!requireNotNull(context.getSystemService(PowerManager::class.java)).isInteractive)
            val asleep = position()
            check(asleep - home > 2000L && player.isPlaying.value) { "Playback stopped with screen off: $home -> $asleep" }
            instrumentation.runOnMainSync { activity.finishAndRemoveTask() }
            SystemClock.sleep(3500)
            val removed = position()
            check(removed - asleep > 1500L && player.isPlaying.value) { "Playback stopped after task removal: $asleep -> $removed" }
            Log.i("ReoCheck", "Playback positions in ms: start=$start home=$home screenOff=$asleep taskRemoved=$removed")
        } finally {
            shell("input keyevent KEYCODE_WAKEUP")
            context.unbindService(connection)
        }
    }
}
