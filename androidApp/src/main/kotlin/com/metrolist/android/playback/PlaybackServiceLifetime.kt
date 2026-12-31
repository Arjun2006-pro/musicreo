package com.metrolist.android.playback

import com.metrolist.android.BuildConfig
import com.metrolist.shared.listentogether.ListenTogetherConnectionState
import com.metrolist.shared.playback.QueuePlanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

internal object RustPlayback : QueuePlanner {
    init {
        System.loadLibrary("reo")
    }

    external override fun shuffle(
        keys: IntArray,
        anchor: Boolean,
        seed: Long,
    ): IntArray?

    external fun stopDelay(
        removed: Boolean,
        required: Boolean,
        stopOnClear: Boolean,
    ): Long
}

internal fun roomNeedsPlaybackService(
    inRoom: Boolean,
    requestPending: Boolean,
    connection: ListenTogetherConnectionState,
): Boolean =
    inRoom || requestPending || connection == ListenTogetherConnectionState.CONNECTING ||
        connection == ListenTogetherConnectionState.RECONNECTING

internal fun shouldKeepPlaybackServiceInForeground(
    roomForegroundRequired: Boolean,
    startInForegroundRequired: Boolean,
): Boolean = roomForegroundRequired || startInForegroundRequired

internal enum class RoomForegroundAction { NONE, PROMOTE, RELEASE_AND_REFRESH, REFRESH }

/**
 * Tracks the foreground claim a Listen Together room holds outside Media3. Media3 cannot demote
 * a startForeground it never issued, so a direct promotion is released before Media3 refreshes
 * its notification when the room demand ends.
 */
internal class RoomForegroundOwner {
    private var demandActive = false
    private var directPromotionHeld = false

    fun onDemandChanged(required: Boolean): RoomForegroundAction {
        if (required == demandActive) return RoomForegroundAction.NONE
        demandActive = required
        if (required) return RoomForegroundAction.PROMOTE
        if (directPromotionHeld) {
            directPromotionHeld = false
            return RoomForegroundAction.RELEASE_AND_REFRESH
        }
        return RoomForegroundAction.REFRESH
    }

    fun onDirectPromotionStarted() {
        directPromotionHeld = true
    }

    fun onPromotionDenied() {
        directPromotionHeld = false
    }
}

internal suspend fun observePlaybackServiceLifetime(
    taskRemoved: Flow<Boolean>,
    playbackRequired: Flow<Boolean>,
    stopOnTaskClear: Flow<Boolean>,
    stop: suspend () -> Unit,
) {
    combine(taskRemoved, playbackRequired, stopOnTaskClear) { removed, required, stopOnClear ->
        when {
            BuildConfig.REO_PLAYER -> RustPlayback.stopDelay(removed, required, stopOnClear)
            !removed -> -1L
            stopOnClear -> 0L
            required -> -1L
            else -> 60_000L
        }
    }.distinctUntilChanged().collectLatest { delayMs ->
        // New playback or a return to the activity cancels a pending stop.
        if (delayMs >= 0) {
            if (delayMs > 0) delay(delayMs)
            stop()
        }
    }
}
