package top.aniliberty.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import top.aniliberty.desktop.data.*
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent
import java.awt.BorderLayout
import javax.swing.JPanel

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

@Composable
fun PlayerScreen(
    repo: Repository,
    request: PlayerRequest,
    onClose: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val session = remember(request.episode.id) { VideoSession() }
    val player = session.player
    val engine = session.engine

    var playing by remember(request.episode.id) { mutableStateOf(true) }
    var position by remember(request.episode.id) { mutableStateOf(request.resumeMs) }
    var duration by remember(request.episode.id) { mutableStateOf(((request.episode.duration ?: 0.0) * 1000).toLong().coerceAtLeast(1L)) }
    var error by remember(request.episode.id) { mutableStateOf<String?>(null) }
    var quality by remember(request.episode.id) { mutableStateOf(if (request.episode.hls720 != null) 720 else if (request.episode.hls1080 != null) 1080 else 480) }
    var speed by remember { mutableStateOf(1f) }
    var seeking by remember { mutableStateOf(false) }
    var seekGuardUntil by remember { mutableStateOf(0L) }

    val focus = remember { FocusRequester() }

    fun save() {
        if (player == null) return
        runCatching { repo.saveProgress(request.releaseId, request.episode, player.status().time(), player.status().length().takeIf { it > 0 } ?: duration) }
    }
    fun playEpisode() {
        if (player == null) { error = "Плеер не инициализировался"; return }
        val url = request.episode.url(quality) ?: run { error = "Это качество недоступно"; return }
        error = null
        player.media().play(url, ":no-video-title-show", ":network-caching=2500")
        ScreenKeeper.keep(true)
    }
    fun toggle() {
        if (player == null) return
        if (player.status().isPlaying) player.controls().pause() else player.controls().play()
    }
    fun seekTo(target: Long) {
        if (player == null) return
        val ms = target.coerceIn(0L, duration)
        position = ms
        seekGuardUntil = System.currentTimeMillis() + 1200
        player.controls().setTime(ms)
    }
    fun seekBy(delta: Long) {
        val base = if (System.currentTimeMillis() < seekGuardUntil) position else player?.status()?.time()?.coerceAtLeast(position) ?: position
        seekTo(base + delta)
    }

    DisposableEffect(session) {
        val listener = object : MediaPlayerEventAdapter() {
            override fun timeChanged(media: MediaPlayer?, newTime: Long) {
                if (!seeking && System.currentTimeMillis() >= seekGuardUntil) position = newTime
            }
            override fun lengthChanged(media: MediaPlayer?, newLength: Long) { if (newLength > 0) duration = newLength }
            override fun playing(media: MediaPlayer?) { playing = true; ScreenKeeper.keep(true) }
            override fun paused(media: MediaPlayer?) { playing = false; ScreenKeeper.keep(false); save() }
            override fun finished(media: MediaPlayer?) {
                playing = false; ScreenKeeper.keep(false)
                repo.saveProgress(request.releaseId, request.episode, duration, duration, true)
            }
            override fun error(media: MediaPlayer?) {
                playing = false; ScreenKeeper.keep(false)
                error = "Не удалось загрузить видео — проверьте соединение или выберите другое качество"
            }
        }
        player?.events()?.addMediaPlayerEventListener(listener)
        onDispose {
            save(); ScreenKeeper.keep(false)
            runCatching { player?.controls()?.stop() }
            session.release()
        }
    }

    LaunchedEffect(request.episode.id, quality) {
        playEpisode()
        if (request.resumeMs > 0) { delay(700); runCatching { player?.controls()?.setTime(request.resumeMs) } }
    }
    LaunchedEffect(session) { while (true) { delay(30_000); save() } }
    LaunchedEffect(session) {
        while (true) {
            delay(1000)
            if (playing && Rules.shouldSkipOpening(player?.status()?.time() ?: 0L, request.episode.opening, repo.settings.value.skipOpening)) {
                player?.controls()?.setTime(((request.episode.opening?.stop ?: 0.0) * 1000).toLong())
                repo.message("Опенинг пропущен")
            }
        }
    }
    LaunchedEffect(session) { focus.requestFocus() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onKeyEvent { e ->
                when (e.key) {
                    Key.Spacebar -> { toggle(); true }
                    Key.DirectionLeft -> { seekBy(-10_000); true }
                    Key.DirectionRight -> { seekBy(10_000); true }
                    Key.Escape -> { onClose(); true }
                    else -> false
                }
            }.focusRequester(focus).focusable()
    ) {
        if (session.component != null) {
            // ===== Видео прямо в Compose: любые панели гарантированно поверх =====
            Canvas(Modifier.fillMaxSize().clickable { toggle() }) {
                engine.frameTick.value // новая рамка = перерисовка
                val bmp = engine.imageBitmap ?: return@Canvas
                if (bmp.width <= 0 || bmp.height <= 0) return@Canvas
                val scale = minOf(size.width / bmp.width, size.height / bmp.height)
                val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                drawImage(
                    bmp,
                    dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
                    dstSize = IntSize(w, h),
                    filterQuality = FilterQuality.Medium
                )
            }
        } else {
            // Запасной вариант: Swing-поверхность между панелями
            Column(Modifier.fillMaxSize()) {
                PlayerTopBar(request, quality, onQuality = { quality = it }, onClose = onClose)
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black))
                PlayerBottomBar(position, duration, playing, speed, error,
                    onSeek = { seeking = it; if (!it) seekTo(position) },
                    onSeekPos = { position = it },
                    onToggle = ::toggle, onSeekBy = ::seekBy,
                    onPrev = onPrev, onNext = onNext,
                    onSpeed = { speed = it; player?.controls()?.setRate(it) },
                    onRetry = ::playEpisode)
            }
            return@Box
        }

        // ===== Верх: полупрозрачная панель поверх видео =====
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(64.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color(0x00000000)))))
            PlayerTopBar(request, quality, onQuality = { quality = it }, onClose = onClose, floating = true)
        }

        // ===== Низ: полупрозрачная панель поверх видео =====
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
            PlayerBottomBar(position, duration, playing, speed, error,
                onSeek = { seeking = it; if (!it) seekTo(position) },
                onSeekPos = { position = it },
                onToggle = ::toggle, onSeekBy = ::seekBy,
                onPrev = onPrev, onNext = onNext,
                onSpeed = { speed = it; player?.controls()?.setRate(it) },
                onRetry = ::playEpisode, floating = true)
            Box(Modifier.fillMaxWidth().height(48.dp).background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0xB3000000)))))
        }
    }
}

@Composable
private fun PlayerTopBar(
    request: PlayerRequest,
    quality: Int,
    onQuality: (Int) -> Unit,
    onClose: () -> Unit,
    floating: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().background(if (floating) Color.Transparent else SurfaceDark).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.clip(ButtonShape).background(Color.White.copy(alpha = .16f)).clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text("Назад".uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 7.dp))
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text("Серия ${request.episode.number}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
            request.episode.name?.let {
                Text(it, color = Color(0xFFD2D3D8), fontSize = 11.sp, fontFamily = AppFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.weight(1f))
        listOf(480, 720, 1080).forEach { q ->
            if (request.episode.url(q) != null) Chip("${q}p", selected = q == quality) { if (q != quality) onQuality(q) }
        }
    }
}

@Composable
private fun PlayerBottomBar(
    position: Long,
    duration: Long,
    playing: Boolean,
    speed: Float,
    error: String?,
    onSeek: (Boolean) -> Unit,
    onSeekPos: (Long) -> Unit,
    onToggle: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSpeed: (Float) -> Unit,
    onRetry: () -> Unit,
    floating: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().background(if (floating) Color.Transparent else SurfaceDark).padding(horizontal = 18.dp, vertical = 10.dp)) {
        error?.let {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WifiOff, null, tint = BrandRed, modifier = Modifier.size(18.dp))
                Text(it, color = BrandRed, fontSize = 12.sp, fontFamily = AppFont, modifier = Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                Chip("Повторить", selected = true) { onRetry() }
            }
        }
        Slider(
            value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
            onValueChange = { onSeek(true); onSeekPos(it.toLong()) },
            onValueChangeFinished = { onSeek(false) },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(thumbColor = BrandRed, activeTrackColor = BrandRed, inactiveTrackColor = Color.White.copy(alpha = .3f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(BrandRed).clickable { onToggle() }, contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            ControlButton(Icons.Rounded.SkipPrevious, onPrev)
            ControlButton(Icons.Rounded.FastRewind) { onSeekBy(-10_000) }
            ControlButton(Icons.Rounded.FastForward) { onSeekBy(10_000) }
            ControlButton(Icons.Rounded.SkipNext, onNext)
            Spacer(Modifier.width(12.dp))
            Text(formatTime(position / 1000.0), color = Color.White, fontSize = 12.sp, fontFamily = AppFont)
            Text(" / " + formatTime(duration / 1000.0), color = Color(0xFFB4B4BE), fontSize = 12.sp, fontFamily = AppFont)
            Spacer(Modifier.weight(1f))
            listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×").forEach { (value, label) ->
                Chip(label, selected = speed == value) { onSpeed(value) }
            }
        }
    }
}

@Composable
private fun ControlButton(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = .14f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
    }
}
