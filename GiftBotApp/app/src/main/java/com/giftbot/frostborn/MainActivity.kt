package com.giftbot.frostborn

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 80, 48, 48); gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "Joystick Bot\nFrostborn: Survival RPG"; textSize = 24f; setTextColor(Color.BLACK)
        })
        status = TextView(this).apply { textSize = 16f; setPadding(0, 40, 0, 40) }
        root.addView(status)

        root.addView(Button(this).apply {
            text = "▶  СТАРТ"; textSize = 22f
            setOnClickListener { onStartClicked() }
        })
        root.addView(Button(this).apply {
            text = "■  СТОП"; textSize = 22f
            setOnClickListener {
                BotEngine.stop()
                BotAccessibilityService.instance?.hideOverlay()
                Toast.makeText(this@MainActivity, "Бот остановлен", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Открыть настройки «Доступность»"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        setContentView(root)
    }

    /** СТАРТ -> приложение сворачивается -> через 5 секунд джойстик начинает двигаться. */
    private fun onStartClicked() {
        val acc = BotAccessibilityService.instance
        if (acc == null) {
            Toast.makeText(this, "Включи Gift Bot в разделе «Доступность», потом снова СТАРТ", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
        }
        acc.showOverlay()                                   // плавающая кнопка ■ СТОП поверх игры
        BotEngine.startDelayed(applicationContext, 5000)
        Toast.makeText(this, "Открывай игру, джойстик начнёт двигаться через 5 секунд", Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }

    override fun onResume() { super.onResume(); refresh(); status.postDelayed({ refresh() }, 400) }

    private fun refresh() {
        val ok = BotAccessibilityService.instance != null
        status.text = "${if (ok) "✅" else "❌"} Доступность\n\n" +
            "Нажми СТАРТ и открой игру (горизонтально). Запись экрана не нужна.\n" +
            "Остановить: ■ СТОП здесь или на плавающей кнопке поверх игры."
    }
}
