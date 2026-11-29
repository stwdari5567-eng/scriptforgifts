package com.giftbot.frostborn

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Логика из исходного скрипта:
 *  1) есть кнопка "взять" -> нажать;
 *  2) нет кнопки, есть подарок рядом -> джойстиком идти к ближайшему;
 *  3) долго ничего нет -> поставить свой мешок (быстрый слот или инвентарь -> подарок -> Use).
 */
object BotEngine {
    @Volatile var running = false
    var onStatus: ((String) -> Unit)? = null

    private class Tpl(val take: Mat, val gift: Mat, val invItem: Mat?, val use: Mat?, val tab: Mat?, val invBtn: Mat?)

    private var thread: Thread? = null
    private var tpl: Tpl? = null
    private lateinit var acc: BotAccessibilityService
    private lateinit var cap: ScreenCaptureService
    private var last = 0L
    private var taps = 0
    private var stuck = 0
    private var same = 0

    /** Возвращает текст ошибки или null, если запущено. */
    fun start(ctx: Context): String? {
        if (running) return null
        if (!OpenCVLoader.initLocal()) return "OpenCV не загрузился"
        acc = BotAccessibilityService.instance ?: return "Включи доступность"
        cap = ScreenCaptureService.instance ?: return "Дай запись экрана"
        cap.prepare()
        if (tpl == null) tpl = loadTemplates(ctx) ?: return "Нет button.png/gift_item.png"
        running = true
        thread = Thread {
            try { loop() } catch (e: InterruptedException) { } catch (e: Exception) { Log.e("GiftBot", "crash", e) }
            running = false; status("Остановлен")
        }.also { it.isDaemon = true; it.start() }
        return null
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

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
        running = false; thread?.interrupt()
    }

    // ---------------- основной цикл ----------------
    private fun loop() {
        last = System.currentTimeMillis(); taps = 0; stuck = 0; same = 0
        status("Работаю")
        while (running) {
            cap.prepare()                       // подстроиться под ориентацию экрана (игра - ландшафт)
            val scr = cap.grab()
            if (scr == null) { sleep(1000); continue }
            try { step(scr) } finally { scr.release() }
        }
    }

    private fun step(scr: Mat) {
        val t = tpl!!
        val w = scr.cols().toDouble(); val h = scr.rows().toDouble()
        val ch = Point(w * Config.CHAR_X, h * Config.CHAR_Y)

        // 1) кнопка "взять" (нижняя полоса - это инвентарь, пропускаем)
        val btn = findAll(scr, t.take, Config.BUTTON_THR, null, 4, Config.SCALES_UI).filter { it.y < h * 0.85 }
        if (btn.isNotEmpty()) {
            taps++; status("Беру ($taps)")
            tapAt(btn[0]); last = System.currentTimeMillis(); stuck = 0
            if (++same > 6) { status("Кнопка не пропадает, жду"); sleep(5000); same = 0 }
            sleep(rnd(1000, 1800)); return
        }
        same = 0

        // 2) подарки рядом с персонажем
        val r = minOf(w, h) * Config.SEARCH_FRAC
        val roi = Rect((ch.x - r).toInt(), (ch.y - r).toInt(), (2 * r).toInt(), (2 * r).toInt())
        val gifts = findAll(scr, t.gift, Config.ITEM_THR, roi, 6, Config.SCALES_ITEM)
        val best = gifts.minByOrNull { hypot(it.x - ch.x, it.y - ch.y) }
        if (best != null) {
            last = System.currentTimeMillis()
            if (hypot(best.x - ch.x, best.y - ch.y) < w * Config.INTERACT_DIST) {
                if (++stuck > 4) { status("Не подобрать, пропускаю"); stuck = 0; sleep(Config.CHECK_PERIOD_MS) }
                else sleep(600)
                return
            }
            stuck = 0
            status("Иду к подарку")
            walkToward(best, w, h)
            return
        }

        // 3) ничего нет
        val now = System.currentTimeMillis()
        if (t.invItem != null && t.use != null && now - last > Config.IDLE_PLACE_MS) {
            placeOwnGift(t)
            last = System.currentTimeMillis(); taps = 0
            return
        }
        if (taps > 0 && now - last > Config.IDLE_TIMEOUT_MS) { status("Подарков нет, жду мешок"); taps = 0 }
        sleep(Config.CHECK_PERIOD_MS)
    }

    // ---------------- движение и нажатия ----------------
    private fun walkToward(target: Point, w: Double, h: Double) {
        val dx = target.x - w * Config.CHAR_X; val dy = target.y - h * Config.CHAR_Y
        val d = hypot(dx, dy)
        if (d < 1) return
        val fw = w / Config.DS; val fh = h / Config.DS          // размер реального экрана
        val jx = fw * Config.JOY_X; val jy = fh * Config.JOY_Y; val rad = fw * Config.JOY_RADIUS
        val dur = (d / Config.DS / Config.MOVE_SPEED).coerceIn(200.0, 1200.0).toInt() + rnd(-40, 60)
        acc.swipe(jx.toInt(), jy.toInt(), (jx + dx / d * rad).toInt(), (jy + dy / d * rad).toInt(), dur.toLong())
        sleep(rnd(100, 250))
    }

    private fun tapAt(p: Point) {
        sleep(rnd(80, 220))
        acc.tap((p.x / Config.DS).toInt() + rnd(-3, 3), (p.y / Config.DS).toInt() + rnd(-3, 3))
    }

    private fun tapTemplate(tm: Mat, thr: Double, name: String): Boolean {
        repeat(3) {
            val s = cap.grab()
            if (s != null) {
                val r = findAll(s, tm, thr, null, 1, Config.SCALES_ITEM)
                s.release()
                if (r.isNotEmpty()) { status("Нажимаю: $name"); tapAt(r[0]); return true }
            }
            sleep(700)
        }
        status("Не нашёл: $name"); return false
    }

    private fun placeOwnGift(t: Tpl) {
        status("Ставлю свой мешок")
        val inv = t.invItem ?: return; val use = t.use ?: return
        // быстрый слот (внизу справа)
        val s = cap.grab()
        if (s != null) {
            val w = s.cols(); val h = s.rows()
            val slots = Rect((w * 0.70).toInt(), (h * 0.80).toInt(), (w * 0.30).toInt(), (h * 0.20).toInt())
            val r = findAll(s, inv, Config.QUICK_THR, slots, 1, Config.SCALES_ITEM)
            s.release()
            if (r.isNotEmpty()) { tapAt(r[0]); sleep(rnd(1200, 1800)); return }
        }
        // инвентарь -> вкладка -> подарок -> Use
        var opened = t.invBtn?.let { tapTemplate(it, Config.INV_THR, "инвентарь") } ?: false
        if (!opened) {
            acc.tap((cap.width * Config.INV_X).toInt(), (cap.height * Config.INV_Y).toInt()); opened = true
        }
        sleep(rnd(900, 1400))
        t.tab?.let { tb ->
            val s2 = cap.grab()
            if (s2 != null) {
                val r = findAll(s2, tb, 0.72, null, 1, Config.SCALES_UI); s2.release()
                if (r.isNotEmpty()) { tapAt(r[0]); sleep(rnd(600, 900)) }
            }
        }
        if (opened && tapTemplate(inv, Config.INV_THR, "подарок")) {
            sleep(rnd(700, 1100)); tapTemplate(use, Config.USE_THR, "Use")
        }
        sleep(rnd(1200, 1800))
    }

    // ---------------- поиск по шаблону ----------------
    private fun findAll(scr: Mat, tm: Mat, thr: Double, roiIn: Rect?, maxN: Int, scales: DoubleArray): List<Point> {
        val x1 = maxOf(0, roiIn?.x ?: 0); val y1 = maxOf(0, roiIn?.y ?: 0)
        val x2 = minOf(scr.cols(), (roiIn?.let { it.x + it.width }) ?: scr.cols())
        val y2 = minOf(scr.rows(), (roiIn?.let { it.y + it.height }) ?: scr.rows())
        if (x2 <= x1 || y2 <= y1) return emptyList()
        val roi = Rect(x1, y1, x2 - x1, y2 - y1)
        val sub = Mat(scr, roi)
        val found = ArrayList<Pair<Double, Point>>()
        for (s in scales) {
            val tt = Mat()
            Imgproc.resize(tm, tt, Size(), s, s, if (s < 1) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR)
            if (roi.width < tt.cols() || roi.height < tt.rows()) { tt.release(); continue }
            val res = Mat()
            Imgproc.matchTemplate(sub, tt, res, Imgproc.TM_CCOEFF_NORMED)
            for (i in 0 until maxN) {
                val mm = Core.minMaxLoc(res)
                if (mm.maxVal.isNaN() || mm.maxVal < thr) break
                val loc = mm.maxLoc
                found.add(mm.maxVal to Point(roi.x + loc.x + tt.cols() / 2.0, roi.y + loc.y + tt.rows() / 2.0))
                Imgproc.rectangle(res,
                    Rect((loc.x - tt.cols() / 2).toInt(), (loc.y - tt.rows() / 2).toInt(), tt.cols(), tt.rows()),
                    Scalar(-1.0), -1)
            }
            tt.release(); res.release()
        }
        sub.release()
        found.sortByDescending { it.first }
        val out = ArrayList<Point>()
        for ((_, p) in found) if (out.none { hypot(it.x - p.x, it.y - p.y) < 10 }) out.add(p)
        return out
    }

    private fun loadTemplates(ctx: Context): Tpl? {
        fun load(name: String): Mat? = try {
            val bmp = BitmapFactory.decodeStream(ctx.assets.open(name))
            val rgba = Mat(); Utils.bitmapToMat(bmp, rgba)
            val rgb = Mat(); Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            val small = Mat(); Imgproc.resize(rgb, small, Size(), Config.DS, Config.DS, Imgproc.INTER_AREA)
            rgba.release(); rgb.release(); small
        } catch (e: Exception) { null }
        val take = load("button.png") ?: return null
        val gift = load("gift_item.png") ?: return null
        return Tpl(take, gift, load("inv_item.png"), load("use_button.png"), load("inv_tab.png"), load("inventory_btn.png"))
    }

    private fun sleep(ms: Int) = Thread.sleep(ms.toLong())
    private fun sleep(ms: Long) = Thread.sleep(ms)
    private fun rnd(a: Int, b: Int) = Random.nextInt(a, b + 1)
    private fun status(s: String) { Log.d("GiftBot", s); onStatus?.invoke(s) }
}
