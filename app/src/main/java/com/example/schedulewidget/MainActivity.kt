package com.example.schedulewidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var edit: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val d = resources.displayMetrics.density
        val pad = (12 * d).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1A1A1A.toInt())
            setPadding(pad, pad * 2, pad, pad)
        }

        val title = TextView(this).apply {
            text = "HTML → виджет"
            setTextColor(0xFFFFD700.toInt())
            textSize = 22f
            typeface = Typeface.SERIF
        }
        val hint = TextView(this).apply {
            text = "Вставь HTML-код, нажми «Сохранить», затем «Создать виджет». Виджет перерисовывается раз в минуту."
            setTextColor(0xFFAAAAAA.toInt())
            textSize = 12f
            setPadding(0, pad / 2, 0, pad / 2)
        }

        edit = EditText(this).apply {
            setText(HtmlRenderer.load(this@MainActivity))
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF111111.toInt())
            gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setHorizontallyScrolling(false)
        }

        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { action() }
        }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("Сохранить") { save() })
            addView(button("Вставить") { paste() })
        }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(button("Создать виджет") { pin() })
            addView(button("Сбросить") { reset() })
        }

        root.addView(title)
        root.addView(hint)
        root.addView(edit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(row1)
        root.addView(row2)
        setContentView(root)
    }

    private fun save() {
        HtmlRenderer.save(this, edit.text.toString())
        HtmlWidgetProvider.refresh(this)
        Toast.makeText(this, "Сохранено, виджет обновится через пару секунд", Toast.LENGTH_SHORT).show()
    }

    private fun paste() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (text.isNullOrEmpty()) {
            Toast.makeText(this, "Буфер обмена пуст", Toast.LENGTH_SHORT).show()
        } else {
            edit.setText(text)
        }
    }

    private fun reset() {
        HtmlRenderer.reset(this)
        edit.setText(HtmlRenderer.loadDefault(this))
        HtmlWidgetProvider.refresh(this)
        Toast.makeText(this, "Возвращено расписание 8А", Toast.LENGTH_SHORT).show()
    }

    private fun pin() {
        HtmlRenderer.save(this, edit.text.toString())
        val manager = AppWidgetManager.getInstance(this)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(
                ComponentName(this, HtmlWidgetProvider::class.java), null, null
            )
        } else {
            Toast.makeText(
                this,
                "Лаунчер не поддерживает быстрое добавление. Добавь вручную: долгое нажатие на рабочем столе → Виджеты → HTML Виджет.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
