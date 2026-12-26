package com.ferris.browser.engine

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.ferris.browser.core.RrfCore

/**
 * Downloads. The decision (is this dangerous? what should it be called?) comes
 * from Blood; this only does the Android part.
 */
object Downloads {

    fun enqueue(context: Context, url: String, userAgent: String, fileName: String, mime: String) {
        val request = DownloadManager.Request(Uri.parse(url))
        request.setTitle(fileName)
        request.setDescription(RrfCore.urlInfo(url)?.host ?: url)
        if (mime.isNotBlank()) request.setMimeType(mime)
        if (userAgent.isNotBlank()) request.addRequestHeader("User-Agent", userAgent)
        request.addRequestHeader("DNT", "1")
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        runCatching { manager.enqueue(request) }
    }

    /** `name\trisk\treason` for the download prompt. */
    fun describe(url: String): Triple<String, String, String> {
        val safety = RrfCore.safety(url)
        return Triple(safety.fileName, safety.risk, safety.reason)
    }
}
