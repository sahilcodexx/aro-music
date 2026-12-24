package com.aro.music.ui.glancewidget

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Lightweight translucent Activity launched from home-screen widgets to open the
 * system Share sheet from a foreground Activity context (avoiding Android 12–16
 * PendingIntent / chooser restrictions inside launcher RemoteViews).
 */
class WidgetShareActivity : Activity() {

    companion object {
        const val EXTRA_TITLE = "widget_share_title"
        const val EXTRA_ARTIST = "widget_share_artist"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().trim()
        val artist = intent?.getStringExtra(EXTRA_ARTIST).orEmpty().trim()
        val shareText = when {
            title.isNotEmpty() && artist.isNotEmpty() -> "$title — $artist"
            title.isNotEmpty() -> title
            else -> getString(com.aro.music.R.string.app_name)
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, title.ifEmpty { null })
        runCatching { startActivity(chooser) }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
