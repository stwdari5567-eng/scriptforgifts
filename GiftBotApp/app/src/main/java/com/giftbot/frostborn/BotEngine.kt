package com.giftbot.frostborn

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import kotlin.random.Random

/** Упрощённая версия: бот только двигает джойстик. Без записи экрана и без поиска картинок. */
object BotEngine {
    // ---------------- настройки ----------------
    private const val JOY_X = 0.146          // центр джойстика (доли экрана) - по твоему скриншоту 2412x1080
    private const val JOY_Y = 0.701
    private const val JOY_RADIUS = 0.045     // длина "тяги" джойстика (доля ширины экрана)
    private const val LEG_MIN_MS = 1500      // сколько идти в одну сторону
    private const val LEG_MAX_MS = 4000
    private const val PAUSE_MIN_MS = 1000    // пауза между движениями
    private const val PAUSE_MAX_MS = 3000

    @Volatile var running = false
    var onStatus: ((String) -> Unit)? = null

    private val DIRS = listOf(
        0.0 to -1.0, 1.0 to 0.0, 0.0 to 1.0, -1.0 to 0.0,
        0.7 to -0.7, 0.7 to 0.7, -0.7 to 0.7, -0.7 to -0.7
    )
    private var thread: Thread? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    /** Возвращает текст ошибки или null, если запущено. */
    fun start(ctx: Context): String? {
        if (running) return null
        val acc = BotAccessibilityService.instance ?: return "Включи Достъпност"
        running = true
        thread = Thread {
            try { loop(acc) } catch (e: InterruptedException) { } catch (e: Exception) { Log.e("GiftBot", "crash", e) }
            running = false
            status("Остановлен")
        }.also { it.isDaemon = true; it.start() }
        return null
    }

    /** Старт через паузу: успеть свернуть приложение и открыть игру. */
    fun startDelayed(ctx: Context, delayMs: Long) {
        val app = ctx.applicationContext
        pending?.let { handler.removeCallbacks(it) }
        status("Старт через ${delayMs / 1000} с - открой игру")
        pending = Runnable {
            pending = null
            val err = start(app)
            if (err != null) { status(err); Toast.makeText(app, err, Toast.LENGTH_LONG).show() }
        }.also { handler.postDelayed(it, delayMs) }
    }

    fun stop() {
        pending?.let { handler.removeCallbacks(it) }; pending = null
        running = false
        thread?.interrupt()
    }

    // ---------------- движение ----------------
    // Идёт в случайную сторону, потом обратно на то же время - персонаж остаётся рядом с местом.
    private fun loop(acc: BotAccessibilityService) {
        status("Двигаю джойстик")
        var fails = 0
        while (running) {
            val (ux, uy) = DIRS.random()
            val ms = Random.nextInt(LEG_MIN_MS, LEG_MAX_MS + 1)
            if (!move(acc, ux, uy, ms)) fails++ else fails = 0
            Thread.sleep(Random.nextLong(300, 900))
            if (!move(acc, -ux, -uy, ms)) fails++ else fails = 0
            if (fails >= 3) { status("Нажатията не работят: провери Достъпност"); return }
            Thread.sleep(Random.nextLong(PAUSE_MIN_MS.toLong(), PAUSE_MAX_MS.toLong() + 1))
        }
    }

    @Suppress("DEPRECATION")
    private fun move(acc: BotAccessibilityService, ux: Double, uy: Double, ms: Int): Boolean {
        val dm = DisplayMetrics()
        (acc.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        val w = dm.widthPixels.toDouble(); val h = dm.heightPixels.toDouble()
        val jx = w * JOY_X; val jy = h * JOY_Y; val r = w * JOY_RADIUS
        return acc.swipe(jx.toInt(), jy.toInt(), (jx + ux * r).toInt(), (jy + uy * r).toInt(), ms.toLong())
    }

    private fun status(s: String) { Log.d("GiftBot", s); onStatus?.invoke(s) }
}
