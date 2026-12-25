package com.dispatcharr.android.ui.components

import android.content.Context
import android.content.Intent
import com.dispatcharr.android.data.model.Stream

/**
 * External-player hand-off. Fires an ACTION_VIEW intent with the stream URL
 * and a video MIME type so the system offers whatever player the user has
 * installed (VLC, MX Player, etc.). Also usable as a "copy URL" source — the
 * caller decides; this helper only launches.
 *
 * Returns false when no activity could handle the intent.
 */
object PlayerHandoff {

    fun openStream(context: Context, stream: Stream): Boolean {
        val url = stream.url?.trim().orEmpty()
        if (url.isEmpty()) return false
        val mime = when {
            url.endsWith(".m3u8", true) -> "application/x-mpegURL"
            url.endsWith(".mpd", true) -> "application/dash+xml"
            url.endsWith(".ts", true) -> "video/MP2T"
            else -> "video/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(android.net.Uri.parse(url), mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: android.content.ActivityNotFoundException) {
            false
        }
    }
}
