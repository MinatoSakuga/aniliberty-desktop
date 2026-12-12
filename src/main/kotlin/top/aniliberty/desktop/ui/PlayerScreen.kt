package top.aniliberty.desktop.ui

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import top.aniliberty.desktop.data.*
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import java.awt.event.ActionEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.AbstractAction
import javax.swing.JComponent
import javax.swing.KeyStroke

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
 * Плеер: видео — Swing-поверхность между двумя панелями (работает стабильно),
 * управление внизу как в AniLibrix: таймлайн, затем ряд кнопок.
 * Механика исправлена: перемотка с защитой от соскакивания, клик по видео,
 * горячие клавиши на уровне Swing (фокус не мешает).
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
    val component = remember(request.episode.id) { EmbeddedMediaPlayerComponent() }
    val player: MediaPlayer = remember(request.episode.id) { component.mediaPlayer() }

    var playing by remember(request.episode.id) { mutableStateOf(true) }
    var position by remember(request.episode.id) { mutableStateOf(request.resumeMs) }
    var duration by remember(request.episode.id) { mutableStateOf(((request.episode.duration ?: 0.0) * 1000).toLong().coerceAtLeast(1L)) }
    var error by remember(request.episode.id) { mutableStateOf<String?>(null) }
    var quality by remember(request.episode.id) { mutableStateOf(if (request.episode.hls720 != null) 720 else if (request.episode.hls1080 != null) 1080 else 480) }
    var speed by remember { mutableStateOf(1f) }
    var seeking by remember { mutableStateOf(false) }
    var seekGuardUntil by remember { mutableStateOf(0L) }
    var volume by remember { mutableStateOf(100) }
    var muted by remember { mutableStateOf(false) }

    val focus = remember { FocusRequester() }

    fun save() {
        runCatching { repo.saveProgress(request.releaseId, request.episode, player.status().time(), player.status().length().takeIf { it > 0 } ?: duration) }
    }
    fun playEpisode() {
        val url = request.episode.url(quality) ?: run { error = "Это качество недоступно"; return }
        error = null
        player.media().play(url, ":no-video-title-show", ":network-caching=2500")
        ScreenKeeper.keep(true)
    }
    fun toggle() {
        // setPause детерминирован: никаких «перезапусков» серии
        player.controls().setPause(player.status().isPlaying)
    }
    fun seekTo(target: Long) {
        val ms = target.coerceIn(0L, duration.coerceAtLeast(0L))
        position = ms
        seekGuardUntil = System.currentTimeMillis() + 1200 // игнорируем старые события позиции
        player.controls().setTime(ms)
    }
    fun seekBy(delta: Long) {
        // база — отслеживаемая позиция, а не дёргающийся status().time()
        seekTo(position + delta)
    }
    fun setVolume(v: Int) {
        volume = v.coerceIn(0, 100)
        runCatching { player.audio().setVolume(volume) }
    }
    fun toggleMute() {
        muted = !muted
        runCatching { player.audio().setMute(muted) }
    }

    DisposableEffect(player) {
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
        player.events().addMediaPlayerEventListener(listener)

        // Горячие клавиши на уровне Swing — работают даже когда фокус на видео
        fun bind(keyCode: Int, action: () -> Unit) {
            component.registerKeyboardAction(
                object : AbstractAction() { override fun actionPerformed(e: ActionEvent) = action() },
                KeyStroke.getKeyStroke(keyCode, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
            )
        }
        bind(java.awt.event.KeyEvent.VK_SPACE) { toggle() }
        bind(java.awt.event.KeyEvent.VK_LEFT) { seekBy(-10_000) }
        bind(java.awt.event.KeyEvent.VK_RIGHT) { seekBy(10_000) }
        bind(java.awt.event.KeyEvent.VK_ESCAPE) { onClose() }
        bind(java.awt.event.KeyEvent.VK_N) { onNext() }
        bind(java.awt.event.KeyEvent.VK_P) { onPrev() }
        bind(java.awt.event.KeyEvent.VK_UP) { setVolume(volume + 10) }
        bind(java.awt.event.KeyEvent.VK_DOWN) { setVolume(volume - 10) }
        bind(java.awt.event.KeyEvent.VK_M) { toggleMute() }
        bind(java.awt.event.KeyEvent.VK_F) { toggleFullscreen() }

        // Клик по видео — пауза/воспроизведение
        val mouse = object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent?) = toggle()
        }
        component.addMouseListener(mouse)
        runCatching { component.videoSurfaceComponent().addMouseListener(mouse) }

        onDispose {
            save(); ScreenKeeper.keep(false)
            runCatching { player.controls().stop() }
            runCatching { component.release() }
        }
    }

    LaunchedEffect(request.episode.id, quality) {
        playEpisode()
        if (request.resumeMs > 0) { delay(700); runCatching { player.controls().setTime(request.resumeMs) } }
    }
    LaunchedEffect(player) { while (true) { delay(30_000); save() } }
    LaunchedEffect(player) {
        while (true) {
            delay(1000)
            if (playing && Rules.shouldSkipOpening(player.status().time(), request.episode.opening, repo.settings.value.skipOpening)) {
                player.controls().setTime(((request.episode.opening?.stop ?: 0.0) * 1000).toLong())
                repo.message("Опенинг пропущен")
            }
        }
    }
    LaunchedEffect(player) { focus.requestFocus() }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .onKeyEvent { e ->
                when (e.key) {
                    Key.Spacebar -> { toggle(); true }
                    Key.DirectionLeft -> { seekBy(-10_000); true }
                    Key.DirectionRight -> { seekBy(10_000); true }
                    Key.Escape -> { onClose(); true }
                    Key.DirectionUp -> { setVolume(volume + 10); true }
                    Key.DirectionDown -> { setVolume(volume - 10); true }
                    else -> false
                }
            }.focusRequester(focus).focusable()
    ) {
        // ===== Верх: назад, название серии, качество =====
        PlayerTopBar(request, quality, onQuality = { quality = it }, onClose = onClose)

        // ===== Видео: Swing-поверхность + мягкие градиенты по краям =====
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
            SwingPanel(background = Color.Black, factory = { component }, modifier = Modifier.fillMaxSize())
        }

        // ===== Низ как в AniLibrix: таймлайн, затем ряд кнопок =====
        PlayerBottomBar(position, duration, playing, speed, error,
            onSeek = { seeking = it; if (!it) seekTo(position) },
            onSeekPos = { position = it },
            onToggle = ::toggle, onSeekBy = ::seekBy,
            onPrev = onPrev, onNext = onNext,
            onSpeed = { speed = it; player.controls().setRate(it) },
            onRetry = ::playEpisode,
            volume = volume, muted = muted, onVolume = ::setVolume, onMute = ::toggleMute)
    }
}

@Composable
private fun PlayerTopBar(
    request: PlayerRequest,
    quality: Int,
    onQuality: (Int) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC0D0E10), Color(0xFF191A1E)))).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.clip(ButtonShape).background(SurfaceHigh).clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ArrowBack, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
            Text("Назад".uppercase(), color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 7.dp))
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text("Серия ${request.episode.number}", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
            request.episode.name?.let {
                Text(it, color = TextDim, fontSize = 11.sp, fontFamily = AppFont, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    volume: Int,
    muted: Boolean,
    onVolume: (Int) -> Unit,
    onMute: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF191A1E), Color(0xCC0D0E10)))).padding(horizontal = 18.dp, vertical = 10.dp)) {
        error?.let {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WifiOff, null, tint = BrandRed, modifier = Modifier.size(18.dp))
                Text(it, color = BrandRed, fontSize = 12.sp, fontFamily = AppFont, modifier = Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                Chip("Повторить", selected = true) { onRetry() }
            }
        }
        // таймлайн со временем по краям — как в AniLibrix
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(position / 1000.0), color = TextPrimary, fontSize = 11.sp, fontFamily = AppFont, modifier = Modifier.width(46.dp))
            Slider(
                value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { onSeek(true); onSeekPos(it.toLong()) },
                onValueChangeFinished = { onSeek(false) },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = BrandRed, activeTrackColor = BrandRed, inactiveTrackColor = TextDim.copy(alpha = .35f))
            )
            Text(formatTime(duration / 1000.0), color = TextDim, fontSize = 11.sp, fontFamily = AppFont, modifier = Modifier.width(46.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(BrandRed).clickable { onToggle() }, contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            ControlButton(Icons.Rounded.SkipPrevious, onPrev)
            ControlButton(Icons.Rounded.FastRewind) { onSeekBy(-10_000) }
            ControlButton(Icons.Rounded.FastForward) { onSeekBy(10_000) }
            ControlButton(Icons.Rounded.SkipNext, onNext)
            Spacer(Modifier.weight(1f))
            ControlButton(if (muted || volume == 0) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, onMute)
            Slider(
                value = volume.toFloat(),
                onValueChange = { onVolume(it.toInt()) },
                modifier = Modifier.width(92.dp).padding(start = 2.dp),
                colors = SliderDefaults.colors(thumbColor = BrandRed, activeTrackColor = BrandRed, inactiveTrackColor = TextDim.copy(alpha = .35f))
            )
            Spacer(Modifier.width(10.dp))
            listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×").forEach { (value, label) ->
                Chip(label, selected = speed == value) { onSpeed(value) }
            }
        }
    }
}

@Composable
private fun ControlButton(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(SurfaceHigh).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = TextPrimary, modifier = Modifier.size(19.dp))
    }
}
