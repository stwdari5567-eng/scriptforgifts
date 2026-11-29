package com.giftbot.frostborn

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.opencv.android.OpenCVLoader

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 80, 48, 48); gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "Gift Bot\nFrostborn: Survival RPG"; textSize = 24f; setTextColor(Color.BLACK)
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

    /** Нажал СТАРТ -> (разрешения при необходимости) -> приложение сворачивается -> бот стартует через 5 с. */
    private fun onStartClicked() {
        if (BotAccessibilityService.instance == null) {
            Toast.makeText(this, "Включи Gift Bot в разделе «Доступность», потом снова СТАРТ", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
        }
        if (ScreenCaptureService.instance == null) {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            startActivityForResult(mpm.createScreenCaptureIntent(), 100); return
        }
        go()
    }

    private fun go() {
        val acc = BotAccessibilityService.instance ?: return
        acc.showOverlay()                                   // плавающая кнопка ■ СТОП поверх игры
        BotEngine.startDelayed(applicationContext, 5000)
        Toast.makeText(this, "Открывай игру, бот начнёт через 5 секунд", Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }

    private fun waitCaptureThenGo(tries: Int = 0) {
        when {
            ScreenCaptureService.instance != null -> go()
            tries < 20 -> status.postDelayed({ waitCaptureThenGo(tries + 1) }, 300)
            else -> Toast.makeText(this, "Не удалось начать запись экрана", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, ScreenCaptureService::class.java)
                .putExtra("code", resultCode).putExtra("data", data))
            waitCaptureThenGo()                             // сразу продолжаем: старт без лишних нажатий
        }
    }

    override fun onResume() { super.onResume(); refresh(); status.postDelayed({ refresh() }, 400) }

    private fun refresh() {
        fun mark(ok: Boolean) = if (ok) "✅" else "❌"
        status.text = "${mark(BotAccessibilityService.instance != null)} Доступность\n" +
            "${mark(ScreenCaptureService.instance != null)} Запись экрана\n" +
            "${mark(OpenCVLoader.initLocal())} OpenCV\n\n" +
            "Нажми СТАРТ и открой игру (горизонтально). Остановить: ■ СТОП здесь или на плавающей кнопке поверх игры."
    }
}
