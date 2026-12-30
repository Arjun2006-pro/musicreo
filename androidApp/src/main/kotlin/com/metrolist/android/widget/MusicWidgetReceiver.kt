/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.widget.WidgetKind

class MusicWidgetReceiver : PlayerWidgetReceiver(WidgetKind.MUSIC) {
    companion object {
        const val ACTION_PLAY_PAUSE = "com.reomusic.app.widget.PLAY_PAUSE"
        const val ACTION_LIKE = "com.reomusic.app.widget.LIKE"
        const val ACTION_NEXT = "com.reomusic.app.widget.NEXT"
        const val ACTION_PREVIOUS = "com.reomusic.app.widget.PREVIOUS"
        const val ACTION_SHUFFLE = "com.reomusic.app.widget.SHUFFLE"
        const val ACTION_REPEAT = "com.reomusic.app.widget.REPEAT"
        const val ACTION_UPDATE_WIDGET = "com.reomusic.app.widget.UPDATE_WIDGET"
    }
}
