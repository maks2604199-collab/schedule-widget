package com.example.schedulewidget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

class MyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context)
        scheduleNext(context)
    }

    override fun onEnabled(context: Context) {
        scheduleNext(context)
    }

    override fun onDisabled(context: Context) {
        alarmManager(context).cancel(tickIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action

        if (action == ACTION_TICK) {
            render(context)
            scheduleNext(context)
        }

        if ((action == ACTION_TICK || action == AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            && claimWeatherFetch(context)
        ) {
            val pending = goAsync()
            thread {
                try {
                    if (fetchWeather(context)) render(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_TICK = "com.example.schedulewidget.TICK"

        private val NSK = ZoneId.of("Asia/Novosibirsk")
        private val PERM = ZoneId.of("Asia/Yekaterinburg")   // Нск − 2 ч
        private val MSK = ZoneId.of("Europe/Moscow")         // Нск − 4 ч
        private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

        // Звонки: начало и конец урока в минутах от полуночи
        private val BELLS = listOf(
            510 to 555,  // 1: 08:30-09:15
            565 to 605,  // 2: 09:25-10:05
            625 to 665,  // 3: 10:25-11:05
            685 to 725,  // 4: 11:25-12:05
            735 to 775,  // 5: 12:15-12:55
            795 to 835,  // 6: 13:15-13:55
            845 to 885,  // 7: 14:05-14:45
            905 to 945,  // 8: 15:05-15:45
            955 to 995   // 9: 15:55-16:35
        )

        // 1 = Пн ... 5 = Пт
        private val SCHEDULE = mapOf(
            1 to listOf("РоВ", "Физика", "Англ.яз (1/2)", "Рус.яз", "Алгебра", "Биология", "Физ-ра"),
            2 to listOf("Технология", "Геом", "Геогр", "Химия", "Биология", "Информ", "Англ.яз (1/2)"),
            3 to listOf("История", "Рус.яз", "Химия", "Англ.яз (1/2)", "Алгебра", "Алгебра", "Физ-ра"),
            4 to listOf("Физика", "Геом", "Рус.яз", "Вис", "Литература", "История"),
            5 to listOf("Литература", "Алгебра", "Геом", "История", "ОБЗР", "Музыка", "Геогр")
        )

        private val MONTHS = listOf(
            "янв", "фев", "мар", "апр", "май", "июн",
            "июл", "авг", "сен", "окт", "ноя", "дек"
        )
        private val DAYS = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

        private const val WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=55.03&longitude=82.92&current_weather=true"
        private const val WEATHER_EVERY_MS = 10 * 60 * 1000L
        private const val WEATHER_RETRY_MS = 60 * 1000L

        // ---------- отрисовка ----------

        private fun render(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MyWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val now = ZonedDateTime.now(NSK)
            val (cur, nxt, end) = lessonInfo(now)

            val views = RemoteViews(context.packageName, R.layout.widget_layout)
            views.setTextViewText(R.id.tv_current, "Урок: $cur")
            views.setTextViewText(R.id.tv_next, "След: $nxt")
            views.setTextViewText(R.id.tv_end, end)
            views.setTextViewText(
                R.id.tv_date,
                "${now.dayOfMonth} ${MONTHS[now.monthValue - 1]}, ${DAYS[now.dayOfWeek.value - 1]}"
            )
            views.setTextViewText(R.id.tv_weather, weatherText(context))
            views.setTextViewText(R.id.tv_perm, now.withZoneSameInstant(PERM).format(HHMM))
            views.setTextViewText(R.id.tv_nsk, now.format(HHMM))
            views.setTextViewText(R.id.tv_msk, now.withZoneSameInstant(MSK).format(HHMM))

            manager.updateAppWidget(ids, views)
        }

        private fun lessonInfo(now: ZonedDateTime): Triple<String, String, String> {
            val subjects = SCHEDULE[now.dayOfWeek.value]
                ?: return Triple("Дом", "—", "До конца: —")
            val t = now.toLocalTime().toSecondOfDay()
            val n = subjects.size

            fun name(i: Int) = "${i + 1} - ${subjects[i]}"
            fun mins(sec: Int) = "${(sec + 59) / 60} мин"

            if (t < BELLS[0].first * 60) {
                return Triple("Дом", name(0), "До начала: ${mins(BELLS[0].first * 60 - t)}")
            }
            for (i in 0 until n) {
                val (a, b) = BELLS[i]
                if (t >= a * 60 && t < b * 60) {
                    return Triple(
                        name(i),
                        if (i + 1 < n) name(i + 1) else "Дом",
                        "До конца: ${mins(b * 60 - t)}"
                    )
                }
                if (i + 1 < n && t >= b * 60 && t < BELLS[i + 1].first * 60) {
                    return Triple(
                        "Перемена",
                        name(i + 1),
                        "До звонка: ${mins(BELLS[i + 1].first * 60 - t)}"
                    )
                }
            }
            return Triple("Дом", "—", "До конца: —")
        }

        // ---------- обновление раз в минуту ----------

        private fun alarmManager(context: Context) =
            context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        private fun tickIntent(context: Context): PendingIntent {
            val intent = Intent(context, MyWidgetProvider::class.java).setAction(ACTION_TICK)
            return PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun scheduleNext(context: Context) {
            val next = (System.currentTimeMillis() / 60_000 + 1) * 60_000
            alarmManager(context).setAndAllowWhileIdle(AlarmManager.RTC, next, tickIntent(context))
        }

        // ---------- погода ----------

        private fun prefs(context: Context) =
            context.getSharedPreferences("weather", Context.MODE_PRIVATE)

        private fun weatherText(context: Context): String {
            val p = prefs(context)
            if (!p.contains("temp")) return "🌡 —"
            val t = p.getInt("temp", 0)
            return "🌡 " + (if (t > 0) "+" else "") + t + "°"
        }

        /** true, если пора обновить погоду; сразу отмечает попытку, чтобы не было дублей. */
        @Synchronized
        private fun claimWeatherFetch(context: Context): Boolean {
            val p = prefs(context)
            val now = System.currentTimeMillis()
            val interval = if (p.contains("temp")) WEATHER_EVERY_MS else WEATHER_RETRY_MS
            if (now - p.getLong("last_try", 0L) < interval) return false
            p.edit().putLong("last_try", now).apply()
            return true
        }

        private fun fetchWeather(context: Context): Boolean {
            var conn: HttpURLConnection? = null
            return try {
                conn = (URL(WEATHER_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val temp = JSONObject(body).getJSONObject("current_weather").getDouble("temperature")
                prefs(context).edit().putInt("temp", Math.round(temp).toInt()).apply()
                true
            } catch (e: Exception) {
                false
            } finally {
                conn?.disconnect()
            }
        }
    }
}
