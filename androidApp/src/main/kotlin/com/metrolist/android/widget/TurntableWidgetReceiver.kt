/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.widget.WidgetKind

class TurntableWidgetReceiver : PlayerWidgetReceiver(WidgetKind.TURNTABLE) {
    companion object {
        const val ACTION_TURNTABLE_PLAY_PAUSE = "com.reomusic.app.widget.TURNTABLE_PLAY_PAUSE"
        const val ACTION_TURNTABLE_NEXT = "com.reomusic.app.widget.TURNTABLE_NEXT"
        const val ACTION_TURNTABLE_PREVIOUS = "com.reomusic.app.widget.TURNTABLE_PREVIOUS"
        const val ACTION_UPDATE_TURNTABLE_WIDGET = "com.reomusic.app.widget.UPDATE_TURNTABLE_WIDGET"
    }
}
