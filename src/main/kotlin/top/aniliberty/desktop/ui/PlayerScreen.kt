package top.aniliberty.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import top.aniliberty.desktop.data.*
import javax.swing.Timer

/** Не даём экрану гаснуть во время воспроизведения (аналог keep-screen-on на Android). */
object ScreenKeeper {
    private val available = System.getProperty("os.name").orEmpty().startsWith("Windows")
    private const val ES_CONTINUOUS = 0x80000000.toInt()
    private const val ES_SYSTEM_REQUIRED = 0x00000001
    private const val ES_DISPLAY_REQUIRED = 0x00000002

    fun keep(on: Boolean) {
        if (!available) return
        runCatching {
            val kernel = com.sun.jna.platform.win32.Kernel32.INSTANCE
            if (on) kernel.SetThreadExecutionState(ES_CONTINUOUS or ES_SYSTEM_REQUIRED or ES_DISPLAY_REQUIRED)
            else kernel.SetThreadExecutionState(ES_CONTINUOUS)
        }
    }
}

/**
 * Плеер: вся панель управления — одна Swing-панель (архитектура готового плеера
 * vlcj-player), поэтому видео и кнопки не конфликтуют. Здесь только мост к данным.
 */
@Composable
fun PlayerScreen(
    repo: Repository,
    request: PlayerRequest,
    onClose: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    toggleFullscreen: () -> Unit = {},
) {
    val panel = remember(request.episode.id) {
        val qualities = buildMap {
            request.episode.hls480?.let { put(480, it) }
            request.episode.hls720?.let { put(720, it) }
            request.episode.hls1080?.let { put(1080, it) }
        }
        val initialQuality = when {
            qualities.containsKey(720) -> 720
            qualities.containsKey(1080) -> 1080
            else -> qualities.keys.firstOrNull() ?: 480
        }
        PlayerPanel(
            title = "Серия ${request.episode.number}" + (request.episode.name?.let { " · $it" } ?: ""),
            qualityUrls = qualities,
            initialQuality = initialQuality,
            initialPositionMs = request.resumeMs,
            durationHintMs = ((request.episode.duration ?: 0.0) * 1000).toLong().coerceAtLeast(1L),
            onPrev = onPrev,
            onNext = onNext,
            onClose = onClose,
            onToggleFullscreen = toggleFullscreen,
        )
    }

    DisposableEffect(panel) {
        var lastSave = 0L
        var lastPlaying: Boolean? = null
        var finishedSent = false

        panel.onSkipOpening = {
            val stop = request.episode.opening?.stop ?: 0.0
            if (stop > 0) {
                panel.seekTo((stop * 1000).toLong())
                repo.message("Опенинг пропущен")
            }
        }
        panel.onTick = { pos, dur, playing ->
            if (playing != lastPlaying) {
                lastPlaying = playing
                ScreenKeeper.keep(playing)
            }
            val now = System.currentTimeMillis()
            if (now - lastSave > 20_000) {
                lastSave = now
                repo.saveProgress(request.releaseId, request.episode, pos, dur)
            }
            if (playing && Rules.shouldSkipOpening(pos, request.episode.opening, repo.settings.value.skipOpening)) {
                val stop = request.episode.opening?.stop ?: 0.0
                if (stop > 0) {
                    panel.seekTo((stop * 1000).toLong())
                    repo.message("Опенинг пропущен")
                }
            }
            if (!playing && dur > 0 && pos >= dur - 1200 && !finishedSent) {
                finishedSent = true
                repo.saveProgress(request.releaseId, request.episode, dur, dur, true)
            }
        }

        panel.start()
        onDispose {
            ScreenKeeper.keep(false)
            repo.saveProgress(request.releaseId, request.episode, panel.currentPosition(), panel.currentDuration())
            panel.release()
        }
    }

    SwingPanel(background = Color.Black, factory = { panel }, modifier = Modifier.fillMaxSize().background(Color.Black))
}
