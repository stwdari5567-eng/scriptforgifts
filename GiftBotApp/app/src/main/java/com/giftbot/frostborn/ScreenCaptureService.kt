package com.giftbot.frostborn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Снимает экран (MediaProjection) и отдаёт кадры в половинном разрешении как Mat (RGB). */
class ScreenCaptureService : Service() {
    companion object { @Volatile var instance: ScreenCaptureService? = null }

    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private var last: Mat? = null
    @Volatile var width = 0
    @Volatile var height = 0

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bot", "Gift Bot", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "bot")
            .setContentTitle("Gift Bot: запись экрана")
            .setSmallIcon(android.R.drawable.ic_media_play).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, n)

        val code = intent?.getIntExtra("code", 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        projection = mpm.getMediaProjection(code, data).also {
            it.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { stopSelf() }
            }, Handler(Looper.getMainLooper()))
        }
        instance = this
        return START_NOT_STICKY
    }

    /** Вызывать, когда игра на переднем плане (ландшафт): подстраивает размер кадра под экран. */
    @Suppress("DEPRECATION")
    @Synchronized fun prepare() {
        val p = projection ?: return
        val dm = DisplayMetrics()
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        if (display != null && dm.widthPixels == width && dm.heightPixels == height) return
        display?.release(); reader?.close()
        width = dm.widthPixels; height = dm.heightPixels
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        display = p.createVirtualDisplay("gift_cap", width, height, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, null)
        last?.release(); last = null
    }

    /** Новый Mat (можно release). null - кадра ещё нет. */
    @Synchronized fun grab(): Mat? {
        val r = reader ?: return null
        val img = r.acquireLatestImage()
        if (img != null) {
            try {
                val plane = img.planes[0]
                val rs = plane.rowStride
                val bytes = ByteArray(rs * height)
                val buf = plane.buffer
                buf.get(bytes, 0, minOf(buf.remaining(), bytes.size))
                val full = Mat(height, rs / 4, CvType.CV_8UC4)
                full.put(0, 0, bytes)
                val rgb = Mat()
                Imgproc.cvtColor(full.submat(0, height, 0, width), rgb, Imgproc.COLOR_RGBA2RGB)
                val small = Mat()
                Imgproc.resize(rgb, small, Size(), Config.DS, Config.DS, Imgproc.INTER_AREA)
                full.release(); rgb.release()
                last?.release(); last = small
            } finally { img.close() }
        }
        return last?.clone()
    }

    override fun onDestroy() {
        BotEngine.stop()
        display?.release(); reader?.close(); projection?.stop()
        last?.release()
        instance = null
        super.onDestroy()
    }
}
