// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.ultimatewallpapers.R
import io.github.ultimatewallpapers.UltimateWallpapersApp
import io.github.ultimatewallpapers.wallpaper.WallpaperCommand

/**
 * 100% transparent, resizable home screen widget that toggles 1x <-> 2x video speed on tap
 * without triggering the Android launcher long-press menu.
 */
class Speed2xWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (widgetId in appWidgetIds) {
            val intent = Intent(context, Speed2xWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_SPEED_2X
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_speed_2x).apply {
                setOnClickPendingIntent(R.id.widget_transparent_root, pendingIntent)
            }
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_SPEED_2X) {
            val app = context.applicationContext as? UltimateWallpapersApp ?: return
            app.commandBus.send(WallpaperCommand.ToggleVideoSpeed2x)
        }
    }

    companion object {
        const val ACTION_TOGGLE_SPEED_2X = "io.github.ultimatewallpapers.action.WIDGET_TOGGLE_SPEED_2X"
    }
}
