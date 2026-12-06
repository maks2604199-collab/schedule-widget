package com.example.schedulewidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

class HtmlWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        schedule(context)
    }

    override fun onDisabled(context: Context) {
        alarm(context).cancel(tickIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK,
            ACTION_REFRESH,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> {
                schedule(context)
                val pending = goAsync()
                HtmlRenderer.renderAll(context) { pending.finish() }
            }
        }
    }

    companion object {
        const val ACTION_TICK = "com.example.schedulewidget.TICK"
        const val ACTION_REFRESH = "com.example.schedulewidget.REFRESH"

        /** Попросить виджет перерисоваться (после сохранения кода). */
        fun refresh(context: Context) {
            context.sendBroadcast(
                Intent(context, HtmlWidgetProvider::class.java).setAction(ACTION_REFRESH)
            )
        }

        private fun alarm(context: Context) =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        private fun tickIntent(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0,
                Intent(context, HtmlWidgetProvider::class.java).setAction(ACTION_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun schedule(context: Context) {
            val next = (System.currentTimeMillis() / 60_000 + 1) * 60_000
            alarm(context).setAndAllowWhileIdle(AlarmManager.RTC, next, tickIntent(context))
        }
    }
}
