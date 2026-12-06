package com.example.schedulewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.RemoteViews
import java.io.File

/** Хранит HTML-код и превращает его в картинку для виджета. */
object HtmlRenderer {

    private const val FILE = "widget.html"
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var busy = false

    // ---------- хранение кода ----------

    fun loadDefault(ctx: Context): String =
        ctx.assets.open("default.html").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun load(ctx: Context): String {
        val f = File(ctx.filesDir, FILE)
        return if (f.exists()) f.readText(Charsets.UTF_8) else loadDefault(ctx)
    }

    fun save(ctx: Context, html: String) {
        File(ctx.filesDir, FILE).writeText(html, Charsets.UTF_8)
    }

    fun reset(ctx: Context) {
        File(ctx.filesDir, FILE).delete()
    }

    // ---------- отрисовка ----------

    /** Вызывать из главного потока. По окончании вызывает done(). */
    fun renderAll(ctx: Context, done: () -> Unit) {
        val app = ctx.applicationContext
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, HtmlWidgetProvider::class.java))
        if (ids.isEmpty() || busy) {
            done()
            return
        }
        busy = true

        try {
            val density = app.resources.displayMetrics.density
            val opts = mgr.getAppWidgetOptions(ids[0])
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).let { if (it > 0) it else 320 }
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).let { if (it > 0) it else 160 }
            val w = (wDp * density).toInt().coerceAtLeast(100)
            val h = (hDp * density).toInt().coerceAtLeast(100)

            val wv = WebView(app)
            var finished = false

            fun finish() {
                if (finished) return
                finished = true
                try {
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    wv.draw(Canvas(bmp))
                    val rv = RemoteViews(app.packageName, R.layout.widget_html)
                    rv.setImageViewBitmap(R.id.img, bmp)
                    rv.setOnClickPendingIntent(R.id.img, openAppIntent(app))
                    mgr.updateAppWidget(ids, rv)
                } catch (e: Throwable) {
                    // оставляем прошлую картинку
                }
                try {
                    wv.destroy()
                } catch (e: Throwable) {
                }
                busy = false
                done()
            }

            wv.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            wv.setBackgroundColor(Color.TRANSPARENT)
            wv.settings.javaScriptEnabled = true
            wv.settings.domStorageEnabled = true
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            wv.layout(0, 0, w, h)

            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    // даём скриптам 2 секунды (например, на загрузку погоды)
                    handler.postDelayed({ finish() }, 2200)
                }
            }
            // страховка: если страница не загрузилась
            handler.postDelayed({ finish() }, 7000)

            wv.loadDataWithBaseURL("https://widget.local/", load(app), "text/html", "utf-8", null)
        } catch (e: Throwable) {
            busy = false
            done()
        }
    }

    private fun openAppIntent(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
