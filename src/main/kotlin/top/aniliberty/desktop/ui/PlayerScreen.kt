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
import uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent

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
 * Плеер. Видео занимает только центральную зону: панель «Назад + название + качество»
 * и панель управления расположены НАД и ПОД видео, поэтому всегда видны и кликабельны.
 */
@Composable
fun PlayerScreen(
    repo: Repository,
    request: PlayerRequest,
    onClose: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val component = remember(request.episode.id) { CallbackMediaPlayerComponent() }
    val player: MediaPlayer = remember(request.episode.id) { component.mediaPlayer() }

    var playing by remember(request.episode.id) { mutableStateOf(true) }
    var position by remember(request.episode.id) { mutableStateOf(request.resumeMs) }
    var duration by remember(request.episode.id) { mutableStateOf(((request.episode.duration ?: 0.0) * 1000).toLong().coerceAtLeast(1L)) }
    var error by remember(request.episode.id) { mutableStateOf<String?>(null) }
    var quality by remember(request.episode.id) { mutableStateOf(if (request.episode.hls720 != null) 720 else if (request.episode.hls1080 != null) 1080 else 480) }
    var speed by remember { mutableStateOf(1f) }
    var seeking by remember { mutableStateOf(false) }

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
    fun toggle() { if (player.status().isPlaying) player.controls().pause() else player.controls().play() }
    fun seekBy(delta: Long) {
        val target = Rules.seekTarget(player.status().time().coerceAtLeast(position), duration, delta)
        player.controls().setTime(target); position = target
    }

    DisposableEffect(player) {
        val listener = object : MediaPlayerEventAdapter() {
            override fun timeChanged(media: MediaPlayer?, newTime: Long) { if (!seeking) position = newTime }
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
                    else -> false
                }
            }.focusRequester(focus).focusable()
    ) {
        // ===== Верхняя панель: назад, название серии, качество — всегда видна =====
        Row(Modifier.fillMaxWidth().background(SurfaceDark).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(ButtonShape).background(SurfaceHigh).clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ArrowBack, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                Text("Назад".uppercase(), color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 7.dp))
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text("Серия ${request.episode.number}", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
                request.episode.name?.let {
                    Text(it, color = TextDim, fontSize = 11.sp, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.weight(1f))
            listOf(480, 720, 1080).forEach { q ->
                if (request.episode.url(q) != null) Chip("${q}p", selected = q == quality) { if (q != quality) quality = q }
            }
        }

        // ===== Видео: единственный элемент в центральной зоне =====
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
            SwingPanel(background = Color.Black, factory = { component }, modifier = Modifier.fillMaxSize())
        }

        // ===== Нижняя панель: полное управление — всегда видна =====
        Column(Modifier.fillMaxWidth().background(SurfaceDark).padding(horizontal = 18.dp, vertical = 10.dp)) {
            error?.let {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WifiOff, null, tint = BrandRed, modifier = Modifier.size(18.dp))
                    Text(it, color = BrandRed, fontSize = 12.sp, fontFamily = Manrope, modifier = Modifier.padding(start = 8.dp))
                    Spacer(Modifier.weight(1f))
                    Chip("Повторить", selected = true) { playEpisode() }
                }
            }
            Slider(
                value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { seeking = true; position = it.toLong() },
                onValueChangeFinished = { seeking = false; player.controls().setTime(position) },
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(thumbColor = BrandRed, activeTrackColor = BrandRed, inactiveTrackColor = TextDim.copy(alpha = .35f))
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(BrandRed).clickable { toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(10.dp))
                ControlButton(Icons.Rounded.SkipPrevious, onPrev)
                ControlButton(Icons.Rounded.FastRewind) { seekBy(-10_000) }
                ControlButton(Icons.Rounded.FastForward) { seekBy(10_000) }
                ControlButton(Icons.Rounded.SkipNext, onNext)
                Spacer(Modifier.width(12.dp))
                Text(formatTime(position / 1000.0), color = TextPrimary, fontSize = 12.sp, fontFamily = Manrope)
                Text(" / " + formatTime(duration / 1000.0), color = TextDim, fontSize = 12.sp, fontFamily = Manrope)
                Spacer(Modifier.weight(1f))
                listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×").forEach { (value, label) ->
                    Chip(label, selected = speed == value) { speed = value; player.controls().setRate(value) }
                }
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
