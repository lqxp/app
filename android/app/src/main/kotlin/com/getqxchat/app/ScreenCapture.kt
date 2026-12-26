package com.getqxchat.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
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
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.getqxchat.ui.core.ScreenCapture
import com.getqxchat.ui.core.ScreenCaptureResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val SCREEN_CHANNEL = "screen"
private const val SCREEN_NOTIFICATION = 2
private const val PREVIEW_EVERY_MS = 1_000L

/**
 * Screen capture for calls: Android's consent dialog (the user picks
 * the whole screen or one app), then [ScreenCaptureService] in the
 * foreground with the mediaProjection type, which Android 14 requires
 * before the projection is taken. The frames go to our own preview only:
 * the app has no call media path yet, nothing leaves the device.
 * Register it in the activity's onCreate (it registers a result launcher).
 */
class AndroidScreenCapture(private val activity: ComponentActivity) : ScreenCapture {
    private var answer: CompletableDeferred<Pair<Int, Intent?>>? = null
    private val consent = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        answer?.complete(r.resultCode to r.data)
        answer = null
    }

    override val preview: StateFlow<ImageBitmap?> get() = ScreenCaptureService.preview
    override var onLost: (() -> Unit)?
        get() = ScreenCaptureService.onLost
        set(value) { ScreenCaptureService.onLost = value }

    override suspend fun start(height: Int?, fps: Int): ScreenCaptureResult {
        val manager = activity.getSystemService(MediaProjectionManager::class.java) ?: return ScreenCaptureResult.Failed
        val pending = CompletableDeferred<Pair<Int, Intent?>>().also { answer = it }
        consent.launch(manager.createScreenCaptureIntent())
        val (code, data) = pending.await()
        if (code != Activity.RESULT_OK || data == null) return ScreenCaptureResult.Denied
        val ready = CompletableDeferred<Boolean>().also { ScreenCaptureService.ready = it }
        activity.startForegroundService(
            Intent(activity, ScreenCaptureService::class.java)
                .putExtra(ScreenCaptureService.CODE, code)
                .putExtra(ScreenCaptureService.DATA, data)
                .putExtra(ScreenCaptureService.HEIGHT, height ?: 0),
        )
        return if (ready.await()) ScreenCaptureResult.Started else ScreenCaptureResult.Failed
    }

    override fun stop() {
        activity.stopService(Intent(activity, ScreenCaptureService::class.java))
    }
}

/** Holds the projection while a share runs; its notification says the screen is shared. */
class ScreenCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var lastPreviewMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = com.getqxchat.ui.i18n.Strings.forLanguage(resources.configuration.locales[0].language)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(SCREEN_CHANNEL, s.groupCall.sheetTitle, NotificationManager.IMPORTANCE_LOW))
        val ongoing = Notification.Builder(this, SCREEN_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_slideshow)
            .setContentTitle(s.ui.youAreSharing)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(SCREEN_NOTIFICATION, ongoing, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(SCREEN_NOTIFICATION, ongoing)
        }
        val started = intent?.let(::capture) == true
        ready?.complete(started)
        ready = null
        if (!started) stopSelf()
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION") // getParcelableExtra(String, Class) is API 33.
    private fun capture(intent: Intent): Boolean = runCatching {
        val data = intent.getParcelableExtra<Intent>(DATA) ?: return false
        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(intent.getIntExtra(CODE, 0), data) ?: return false
        val main = Handler(Looper.getMainLooper())
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                // The system's own stop control, or the shared app went away.
                onLost?.invoke()
                stopSelf()
            }
        }, main)
        val metrics = resources.displayMetrics
        val cap = intent.getIntExtra(HEIGHT, 0).takeIf { it in 1 until metrics.heightPixels } ?: metrics.heightPixels
        val width = metrics.widthPixels * cap / metrics.heightPixels
        val r = ImageReader.newInstance(width, cap, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ ir ->
            val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
            image.use {
                val now = SystemClock.elapsedRealtime()
                if (now - lastPreviewMs < PREVIEW_EVERY_MS) return@use
                lastPreviewMs = now
                val plane = it.planes[0]
                val bitmap = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, it.height, Bitmap.Config.ARGB_8888)
                bitmap.copyPixelsFromBuffer(plane.buffer)
                preview.value = Bitmap.createBitmap(bitmap, 0, 0, it.width, it.height).asImageBitmap()
            }
        }, main)
        display = p.createVirtualDisplay("qxchat-share", width, cap, metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, main)
        projection = p
        reader = r
        true
    }.getOrDefault(false)

    override fun onDestroy() {
        display?.release()
        reader?.close()
        projection?.stop()
        preview.value = null
        super.onDestroy()
    }

    companion object {
        const val CODE = "code"
        const val DATA = "data"
        const val HEIGHT = "height"
        val preview = MutableStateFlow<ImageBitmap?>(null)
        @Volatile var onLost: (() -> Unit)? = null
        @Volatile var ready: CompletableDeferred<Boolean>? = null
    }
}
