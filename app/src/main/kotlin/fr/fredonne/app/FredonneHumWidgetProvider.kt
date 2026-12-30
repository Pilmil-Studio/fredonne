package fr.fredonne.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Widget d'écran d'accueil « Fredonner » : lance la dictée vocale locale en un appui.
 */
class FredonneHumWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_QUICK_HUM = "fr.fredonne.app.ACTION_QUICK_HUM"

        fun createQuickHumIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_QUICK_HUM
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                createQuickHumIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_fredonner).apply {
                setOnClickPendingIntent(R.id.widget_fredonner_root, pendingIntent)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
