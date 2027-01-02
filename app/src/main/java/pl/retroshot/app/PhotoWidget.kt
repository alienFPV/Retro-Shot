package pl.retroshot.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.util.Size
import android.widget.RemoteViews

/** A random photo from RetroShot on the home screen; tapping it opens the app. */
class PhotoWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val found = mutableListOf<Long>()
        runCatching {
            context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE 'RSX%'", null, null)?.use { while (it.moveToNext()) found += it.getLong(0) }
        }
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget)
            found.randomOrNull()?.let { photo ->
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, photo)
                runCatching { views.setImageViewBitmap(R.id.photo, context.contentResolver.loadThumbnail(uri, Size(400, 400), null)) }
            }
            views.setOnClickPendingIntent(R.id.photo, PendingIntent.getActivity(context, 0,
                Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(id, views)
        }
    }
}
