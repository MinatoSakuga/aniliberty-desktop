package top.aniliberty.desktop.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer

/**
 * Принимает кадры от libVLC напрямую в Compose-картинку (RV32/BGRA — без конвертации).
 * Видео становится обычным Compose-слоем, поэтому любые панели рисуются поверх него.
 */
class VideoEngine {
    val frameTick = mutableStateOf(0L)
    @Volatile
    var imageBitmap: ImageBitmap? = null
        private set

    private val lock = Any()
    private var skiaBitmap: org.jetbrains.skia.Bitmap? = null
    private var pixelBytes: ByteArray? = null

    val bufferFormatCallback = object : BufferFormatCallbackAdapter() {
        override fun getBufferFormat(width: Int, height: Int): BufferFormat {
            synchronized(lock) {
                val bmp = org.jetbrains.skia.Bitmap()
                bmp.allocPixels(org.jetbrains.skia.ImageInfo.makeN32(width, height, org.jetbrains.skia.ColorAlphaType.UNPREMUL))
                skiaBitmap = bmp
                pixelBytes = ByteArray(width * height * 4)
                imageBitmap = bmp.asImageBitmap()
            }
            return RV32BufferFormat(width, height)
        }

        override fun allocatedBuffers(buffers: Array<out ByteBuffer>?) {}
    }

    val renderCallback = RenderCallback { _, buffers, _ ->
        val buffer = buffers?.firstOrNull() ?: return@RenderCallback
        synchronized(lock) {
            val bytes = pixelBytes ?: return@RenderCallback
            val bmp = skiaBitmap ?: return@RenderCallback
            if (bytes.size > buffer.remaining()) return@RenderCallback
            buffer.get(bytes)
            bmp.installPixels(bytes)
            // новая обёртка — Compose гарантированно перечитает пиксели
            imageBitmap = bmp.asImageBitmap()
            frameTick.value = System.nanoTime()
        }
    }
}

/** Держит пару «движок + плеер», чтобы кадры и управление жили в одном месте. */
class VideoSession {
    val engine = VideoEngine()
    val component: Any? = try {
        uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent(
            null, null, null, true, null, engine.renderCallback, engine.bufferFormatCallback, null
        )
    } catch (t: Throwable) {
        null
    }
    val player: MediaPlayer? = (component as? uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent)?.mediaPlayer()

    fun release() {
        runCatching { (component as? uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent)?.release() }
    }
}
