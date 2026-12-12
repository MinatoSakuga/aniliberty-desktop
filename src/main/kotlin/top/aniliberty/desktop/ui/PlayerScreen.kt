package top.aniliberty.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.aniliberty.desktop.data.*
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent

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
    val component = remember(request.episode.id) { EmbeddedMediaPlayerComponent() }
    val player: MediaPlayer = remember(request.episode.id) { component.mediaPlayer() }

    var playing by remember(request.episode.id) { mutableStateOf(true) }
    var position by remember(request.episode.id) { mutableStateOf(request.resumeMs) }
    var duration by remember(request.episode.id) { mutableStateOf(((request.episode.duration ?: 0.0) * 1000).toLong().coerceAtLeast(1L)) }
    var error by remember(request.episode.id) { mutableStateOf<String?>(null) }
    var quality by remember(request.episode.id) { mutableStateOf(if (request.episode.hls720 != null) 720 else if (request.episode.hls1080 != null) 1080 else 480) }
    var speed by remember { mutableStateOf(1f) }
    var seeking by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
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
            override fun error(media: MediaPlayer?) { playing = false; ScreenKeeper.keep(false); error = "Не удалось загрузить видео. Проверьте соединение или выберите другое качество." }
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
        SwingPanel(background = Color.Black, factory = { component }, modifier = Modifier.fillMaxSize())

        // Верхняя панель: название + закрыть
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Серия ${request.episode.number}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
            request.episode.name?.let { Text(" · $it", color = Color(0xFFD2D3D8), fontSize = 13.sp, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.weight(1f))
            val qshape = RoundedCornerShape(8.dp)
            listOf(480, 720, 1080).forEach { q ->
                if (request.episode.url(q) != null) {
                    Box(Modifier.padding(start = 6.dp).clip(qshape).background(if (q == quality) BrandRed else Color.White.copy(alpha = .12f)).clickable { if (q != quality) quality = q }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text("${q}p", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope)
                    }
                }
            }
            Box(Modifier.padding(start = 12.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = .12f)).clickable(onClick = onClose).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text("Закрыть", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope)
            }
        }

        error?.let {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.WifiOff, null, tint = Color.White, modifier = Modifier.size(40.dp))
                Text(it, color = Color.White, fontSize = 13.sp, fontFamily = Manrope, modifier = Modifier.padding(top = 12.dp))
                Box(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(10.dp)).background(BrandRed).clickable { playEpisode() }.padding(horizontal = 18.dp, vertical = 9.dp)) {
                    Text("Повторить", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Manrope)
                }
            }
        }

        // Центр: назад/вперёд по серии, play/pause, ±10с
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ControlButton(Icons.Rounded.SkipPrevious, onPrev)
            ControlButton(Icons.Rounded.FastRewind) { seekBy(-10_000) }
            Box(Modifier.size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)).clickable { toggle() }, contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
            ControlButton(Icons.Rounded.FastForward) { seekBy(10_000) }
            ControlButton(Icons.Rounded.SkipNext, onNext)
        }

        // Низ: прогресс + время + скорость
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).padding(horizontal = 20.dp, vertical = 10.dp)) {
            Slider(
                value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                onValueChange = { seeking = true; position = it.toLong() },
                onValueChangeFinished = { seeking = false; player.controls().setTime(position) },
                colors = SliderDefaults.colors(thumbColor = BrandRed, activeTrackColor = BrandRed, inactiveTrackColor = Color.White.copy(alpha = .25f))
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(position / 1000.0), color = Color.White, fontSize = 12.sp, fontFamily = Manrope)
                Text(" / " + formatTime(duration / 1000.0), color = Color(0xFF9A9BA6), fontSize = 12.sp, fontFamily = Manrope)
                Spacer(Modifier.weight(1f))
                listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×").forEach { (value, label) ->
                    Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(7.dp)).background(if (speed == value) BrandRed else Color.Transparent).clickable {
                        speed = value; player.controls().setRate(value)
                    }.padding(horizontal = 9.dp, vertical = 4.dp)) {
                        Text(label, color = if (speed == value) Color.White else Color(0xFFD2D3D8), fontSize = 11.sp, fontFamily = Manrope)
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = .4f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}
