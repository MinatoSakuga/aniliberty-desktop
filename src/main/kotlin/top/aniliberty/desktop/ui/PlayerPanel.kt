package top.aniliberty.desktop.ui

import top.aniliberty.desktop.data.formatTime
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import java.awt.*
import java.awt.event.*
import javax.swing.*
import javax.swing.event.ChangeEvent

/**
 * Полностью Swing-панель плеера по архитектуре готового плеера vlcj-player
 * (github.com/caprica/vlcj-player): видео и ВСЕ органы управления в одном
 * Swing-контейнере — поэтому кнопки никогда не перекрываются видео,
 * фокус и клавиши работают всегда.
 */
class PlayerPanel(
    private val title: String,
    private val qualityUrls: Map<Int, String>,
    private val initialQuality: Int,
    private val initialPositionMs: Long,
    private val durationHintMs: Long,
    private val onPrev: () -> Unit,
    private val onNext: () -> Unit,
    private val onClose: () -> Unit,
    private val onToggleFullscreen: () -> Unit,
) : JPanel(BorderLayout()) {

    private val video = EmbeddedMediaPlayerComponent()
    private val player: MediaPlayer get() = video.mediaPlayer()

    var onTick: ((positionMs: Long, durationMs: Long, playing: Boolean) -> Unit)? = null

    private var quality = initialQuality
    private var durationMs = durationHintMs.coerceAtLeast(1L)
    private var seeking = false
    private var seekGuardUntil = 0L

    private val seek = JSlider(0, (durationMs / 1000).toInt().coerceAtLeast(1), (initialPositionMs / 1000).toInt())
    private val timeCurrent = JLabel("00:00", SwingConstants.RIGHT)
    private val timeTotal = JLabel("00:00", SwingConstants.LEFT)
    private val playBtn = button("ИГРАТЬ")
    private val muteBtn = button("ЗВУК")
    private val volume = JSlider(0, 100, 100)
    private val qualityButtons = mutableMapOf<Int, JButton>()
    private val speedButtons = mutableMapOf<Float, JButton>()

    init {
        background = Color(0x10, 0x11, 0x13)
        border = BorderFactory.createEmptyBorder()

        // ===== Верх: назад, название, качество =====
        val top = JPanel(BorderLayout()).apply {
            background = Color(0x19, 0x1A, 0x1E)
            border = BorderFactory.createEmptyBorder(9, 14, 9, 14)
        }
        val back = button("← НАЗАД")
        back.addActionListener { onClose() }
        top.add(back, BorderLayout.WEST)
        top.add(JLabel("  $title").apply { foreground = Color(0xF6, 0xF4, 0xF1); font = font(13f, bold = true) }, BorderLayout.CENTER)
        val qRow = JPanel(FlowLayout(FlowLayout.RIGHT, 6, 0)).apply { isOpaque = false }
        qualityUrls.keys.sorted().forEach { q ->
            val b = button("${q}P")
            b.addActionListener {
                quality = q
                refreshQualityButtons()
                play(from = currentPosition())
            }
            qualityButtons[q] = b
            qRow.add(b)
        }
        top.add(qRow, BorderLayout.EAST)
        add(top, BorderLayout.NORTH)

        // ===== Видео =====
        add(video, BorderLayout.CENTER)

        // ===== Низ: таймлайн + все кнопки =====
        val bottom = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            background = Color(0x19, 0x1A, 0x1E)
            border = BorderFactory.createEmptyBorder(4, 14, 10, 14)
        }

        // таймлайн
        val seekRow = JPanel(BorderLayout(10, 0)).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        timeCurrent.font = font(11f); timeCurrent.foreground = Color(0xF6, 0xF4, 0xF1)
        timeTotal.font = font(11f); timeTotal.foreground = Color(0x9A, 0x9B, 0xA6)
        styleSlider(seek)
        seek.addChangeListener { e: ChangeEvent ->
            if (!seek.valueIsAdjusting) {
                if (seeking) {
                    seeking = false
                    seekTo(seek.value.toLong() * 1000)
                }
            } else {
                seeking = true
                timeCurrent.text = formatTime(seek.value.toDouble())
            }
        }
        seekRow.add(timeCurrent, BorderLayout.WEST)
        seekRow.add(seek, BorderLayout.CENTER)
        seekRow.add(timeTotal, BorderLayout.EAST)
        bottom.add(seekRow)

        // кнопки
        val btnRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }

        val prev = button("ПРЕД"); prev.addActionListener { onPrev() }
        val rew = button("-10 СЕК"); rew.addActionListener { seekBy(-10_000) }
        val fwd = button("+10 СЕК"); fwd.addActionListener { seekBy(10_000) }
        val next = button("СЛЕД"); next.addActionListener { onNext() }
        playBtn.addActionListener { toggle() }
        val skip = button("ОПЕНИНГ"); skip.addActionListener { onSkipOpening?.invoke() }
        val full = button("ЭКРАН"); full.addActionListener { onToggleFullscreen() }

        btnRow.add(prev); btnRow.add(rew); btnRow.add(playBtn); btnRow.add(fwd); btnRow.add(next); btnRow.add(skip); btnRow.add(full)

        btnRow.add(Box.createHorizontalStrut(16))
        listOf(0.75f to "0.75×", 1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×", 2f to "2×").forEach { (v, label) ->
            val b = button(label)
            b.addActionListener {
                player.controls().setRate(v)
                refreshSpeedButtons(v)
            }
            speedButtons[v] = b
            btnRow.add(b)
        }

        btnRow.add(Box.createHorizontalStrut(16))
        muteBtn.addActionListener { toggleMute() }
        styleSlider(volume)
        volume.preferredSize = Dimension(100, 20)
        volume.addChangeListener { e ->
            if (!volume.valueIsAdjusting) setVolume(volume.value) else setVolume(volume.value)
        }
        btnRow.add(muteBtn)
        btnRow.add(volume)

        bottom.add(btnRow)
        add(bottom, BorderLayout.SOUTH)

        // ===== Клавиши — работают всегда =====
        fun bind(keyCode: Int, action: () -> Unit) {
            registerKeyboardAction(
                object : AbstractAction() { override fun actionPerformed(e: ActionEvent) = action() },
                KeyStroke.getKeyStroke(keyCode, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
            )
        }
        bind(KeyEvent.VK_SPACE) { toggle() }
        bind(KeyEvent.VK_LEFT) { seekBy(-10_000) }
        bind(KeyEvent.VK_RIGHT) { seekBy(10_000) }
        bind(KeyEvent.VK_UP) { setVolume(volume.value + 10); volume.value = volume.value.coerceIn(0, 100) }
        bind(KeyEvent.VK_DOWN) { setVolume(volume.value - 10); volume.value = volume.value.coerceIn(0, 100) }
        bind(KeyEvent.VK_M) { toggleMute() }
        bind(KeyEvent.VK_F) { onToggleFullscreen() }
        bind(KeyEvent.VK_ESCAPE) { onClose() }
        bind(KeyEvent.VK_N) { onNext() }
        bind(KeyEvent.VK_P) { onPrev() }

        // клик по видео — пауза
        video.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent?) = toggle()
        })

        refreshQualityButtons()
        refreshSpeedButtons(1f)
    }

    var onSkipOpening: (() -> Unit)? = null

    // ===== Жизненный цикл =====
    private var playbackLaunched = false

    /** Запуск строго после появления видео-поверхности — иначе vlcj выдаёт
     *  "The video surface component must be displayable". */
    private fun launchPlayback() {
        if (playbackLaunched) return
        if (!video.videoSurfaceComponent().isDisplayable) return
        playbackLaunched = true
        play(from = initialPositionMs)
    }

    fun start() {
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun finished(media: MediaPlayer?) {
                SwingUtilities.invokeLater {
                    playBtn.text = "ИГРАТЬ"
                    onTick?.invoke(durationMs, durationMs, false)
                }
            }
            override fun error(media: MediaPlayer?) {
                SwingUtilities.invokeLater { playBtn.text = "ОШИБКА" }
            }
        })
        player.audio().setVolume(100) // страховка от тишины
        volume.value = 100
        addHierarchyListener { e ->
            if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && isShowing) launchPlayback()
        }
        launchPlayback()

        val timer = javax.swing.Timer(500) {
            launchPlayback()
            val pos = currentPosition()
            val len = player.status().length().takeIf { it > 0 } ?: durationMs
            durationMs = len
            if (!seeking && System.currentTimeMillis() >= seekGuardUntil) {
                seek.maximum = (len / 1000).toInt().coerceAtLeast(1)
                seek.value = (pos / 1000).toInt().coerceIn(0, seek.maximum)
                timeCurrent.text = formatTime(pos / 1000.0)
                timeTotal.text = formatTime(len / 1000.0)
            }
            onTick?.invoke(pos, len, player.status().isPlaying)
        }
        timer.isRepeats = true
        timer.start()
    }

    fun release() {
        runCatching { player.controls().stop() }
        runCatching { video.release() }
    }

    fun currentPosition(): Long = player.status().time().coerceAtLeast(0L)
    fun currentDuration(): Long = durationMs
    fun isPlaying(): Boolean = player.status().isPlaying

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs)
        seekGuardUntil = System.currentTimeMillis() + 1000
        player.controls().setTime(target)
        seek.value = (target / 1000).toInt().coerceIn(0, seek.maximum)
        timeCurrent.text = formatTime(target / 1000.0)
    }

    private fun seekBy(delta: Long) = seekTo(currentPosition() + delta)

    private fun play(from: Long) {
        val url = qualityUrls[quality] ?: qualityUrls.values.firstOrNull() ?: return
        player.media().play(url, ":no-video-title-show", ":network-caching=2500")
        if (from > 0) {
            javax.swing.Timer(600) { seekTo(from) }.apply { isRepeats = false; start() }
        }
        playBtn.text = "ПАУЗА"
        player.audio().setVolume(volume.value)
    }

    private fun toggle() {
        if (player.status().isPlaying) {
            player.controls().pause()
            playBtn.text = "ИГРАТЬ"
        } else {
            player.controls().play()
            playBtn.text = "ПАУЗА"
        }
    }

    private fun setVolume(v: Int) {
        val value = v.coerceIn(0, 100)
        volume.value = value
        player.audio().setVolume(value)
        if (value > 0 && player.audio().isMute) {
            player.audio().setMute(false)
            muteBtn.text = "ЗВУК"
        }
    }

    private fun toggleMute() {
        val muted = player.audio().mute()
        muteBtn.text = if (muted) "ТИХО" else "ЗВУК"
    }

    private fun refreshQualityButtons() {
        qualityButtons.forEach { (q, b) ->
            b.background = if (q == quality) Color(0xFE, 0x36, 0x35) else Color(0x24, 0x25, 0x2B)
        }
    }

    private fun refreshSpeedButtons(active: Float) {
        speedButtons.forEach { (v, b) ->
            b.background = if (v == active) Color(0xFE, 0x36, 0x35) else Color(0x24, 0x25, 0x2B)
        }
    }

    // ===== Оформление =====
    private fun font(size: Float, bold: Boolean = true): Font =
        Font("SansSerif", if (bold) Font.BOLD else Font.PLAIN, size.toInt())

    private fun button(text: String): JButton = JButton(text).apply {
        isOpaque = true
        isBorderPainted = false
        isFocusPainted = false
        isContentAreaFilled = true
        background = Color(0x24, 0x25, 0x2B)
        foreground = Color(0xF6, 0xF4, 0xF1)
        font = font(11f)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        border = BorderFactory.createEmptyBorder(7, 13, 7, 13)
    }

    private fun styleSlider(s: JSlider) {
        s.background = Color(0x19, 0x1A, 0x1E)
        s.foreground = Color(0xFE, 0x36, 0x35)
        s.paintTicks = false
        s.paintLabels = false
    }
}
