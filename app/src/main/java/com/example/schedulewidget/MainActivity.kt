package com.example.schedulewidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.Button
import android.widget.Toast

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btn_pin).setOnClickListener {
            val manager = AppWidgetManager.getInstance(this)
            if (manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(
                    ComponentName(this, MyWidgetProvider::class.java), null, null
                )
            } else {
                Toast.makeText(
                    this,
                    "Лаунчер не поддерживает быстрое добавление. Добавьте виджет вручную: долгое нажатие на рабочем столе → Виджеты.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
