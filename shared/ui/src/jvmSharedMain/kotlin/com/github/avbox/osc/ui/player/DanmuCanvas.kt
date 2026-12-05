package com.github.avbox.osc.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.player.danmu.DanmuClock
import com.github.avbox.osc.player.danmu.DanmuItem
import com.github.avbox.osc.player.danmu.DanmuMetrics
import com.github.avbox.osc.player.danmu.DanmuMode
import com.github.avbox.osc.player.danmu.DanmuMotion
import com.github.avbox.osc.player.danmu.DanmuParser
import com.github.avbox.osc.player.danmu.DanmuTimeline
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos

data class DanmuClockSample(
    val positionMs: Long,
    val advancing: Boolean,
    val speed: Float,
)

@Composable
fun DanmuCanvas(
    items: List<DanmuItem>,
    contentAspect: Float,
    clock: () -> DanmuClockSample,
    settings: DanmuSettingsUi,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    baseFontPx: Float? = null,
) {
    if (items.isEmpty()) return
    if (!settings.open) return
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = MEASURER_CACHE_SIZE)
    var container by remember { mutableStateOf(Size.Zero) }
    val horizontalMargin = with(density) { playerDim(PlayerDims.VS_12).toPx() }
    val portrait = container.height > container.width
    val topInsetMax = if (portrait) container.height * PORTRAIT_TOP_INSET_RATIO else 0f
    val bottomInsetMax = with(density) { playerDim(PlayerDims.VS_50).toPx() }
    val designFontPx = (baseFontPx ?: with(density) { DanmuMetrics.BASE_FONT_SP.sp.toPx() }) *
        if (portrait) PORTRAIT_FONT_SCALE else 1f
    val metrics = remember(
        container,
        contentAspect,
        horizontalMargin,
        topInsetMax,
        bottomInsetMax,
        designFontPx,
        settings.sizeScale,
        settings.maxLine,
    ) {
        DanmuMetrics.compute(
            containerWidth = container.width,
            containerHeight = container.height,
            contentAspect = contentAspect,
            horizontalMarginPx = horizontalMargin,
            topInsetMaxPx = topInsetMax,
            bottomInsetMaxPx = bottomInsetMax,
            baseFontPx = designFontPx,
            sizeScale = settings.sizeScale,
            maxLine = settings.maxLine,
        )
    }
    val viewport = metrics.viewport
    val topInset = metrics.topInset
    val usableWidth = metrics.usableWidth
    val usableHeight = metrics.usableHeight
    val baseFontPx = metrics.fontPx
    val lineHeight = metrics.lineHeight
    val layouts = remember(measurer, density, baseFontPx) {
        DanmuTextLayouts(measurer, density, baseFontPx)
    }
    val timeline = remember(items, layouts, usableWidth, lineHeight, settings.maxLine, settings.speed) {
        if (usableWidth <= 1f || baseFontPx <= 0f) {
            null
        } else {
            DanmuTimeline(
                items = items,
                config = DanmuTimeline.Config(
                    maxLine = settings.maxLine,
                    scrollDurationMs = scrollDurationMs(settings.speed, settings.sizeScale),
                    viewportWidth = usableWidth,
                    widthOf = layouts::widthOf,
                    gapPx = (baseFontPx * GAP_RATIO).coerceAtLeast(MIN_GAP_PX),
                ),
            )
        }
    }
    val clockState = remember { DanmuClock() }
    val frame = remember { DanmuFrameState() }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(items) {
        clockState.reset()
    }

    LaunchedEffect(items, timeline) {
        frame.reset()
    }

    LaunchedEffect(items, timeline, visible) {
        if (!visible) return@LaunchedEffect
        val activeTimeline = timeline ?: return@LaunchedEffect
        while (isActive) {
            val sample = clock()
            if (!sample.advancing) {
                withFrameNanos { nanos ->
                    if (frame.needsSeek(sample.positionMs, nanos)) {
                        clockState.seek(sample.positionMs, nanos)
                        activeTimeline.seekTo(sample.positionMs)
                    }
                    val position = clockState.sample(sample.positionMs, false, sample.speed, nanos)
                    if (frame.apply(activeTimeline, clockState, position, nanos, sample.positionMs)) frameTick++
                }
                snapshotFlow { clock().advancing }.first { it }
                continue
            }
            withFrameNanos { nanos ->
                if (frame.needsSeek(sample.positionMs, nanos)) {
                    clockState.seek(sample.positionMs, nanos)
                    activeTimeline.seekTo(sample.positionMs)
                }
                val position = clockState.sample(sample.positionMs, true, sample.speed, nanos)
                if (frame.apply(activeTimeline, clockState, position, nanos, sample.positionMs)) frameTick++
            }
            val position = clockState.positionAt(frame.frameNanos)
            val next = activeTimeline.nextTimeMs()
            val idle = activeTimeline.activeAt(position).isEmpty() &&
                (next == null || next - position > HORIZON_MS)
            if (idle) delay(idleDelay(position, next, sample.speed))
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .onSizeChanged { container = Size(it.width.toFloat(), it.height.toFloat()) },
    ) {
        if (frameTick < 0) return@Canvas
        if (!visible) return@Canvas
        val activeTimeline = timeline ?: return@Canvas
        if (viewport.width <= 0f || viewport.height <= 0f) return@Canvas
        val position = clockState.positionAt(frame.frameNanos)
        if (position < 0L) return@Canvas
        val entries = activeTimeline.activeAt(position)
        if (entries.isEmpty()) return@Canvas
        val now = settings
        val originX = viewport.left + horizontalMargin
        val originY = viewport.top + topInset
        clipRect(viewport.left, viewport.top, viewport.right, viewport.bottom) {
            for (entry in entries) {
                when (entry.item.mode) {
                    DanmuMode.SCROLL_RL, DanmuMode.SCROLL_LR, DanmuMode.TOP -> {
                        val layout = layouts.layout(entry.item)
                        val fontPx = layouts.fontPx(entry.item)
                        drawDanmuText(
                            layout = layout,
                            x = originX + activeTimeline.xAt(entry, position),
                            y = originY + activeTimeline.laneTop(entry.lane, lineHeight),
                            color = danmuColor(entry.item, now, layouts),
                            stroke = layouts.stroke(fontPx),
                            alphaScale = 1f,
                            config = now,
                        )
                    }
                    DanmuMode.SPECIAL -> {
                        val motion = entry.item.special ?: continue
                        val special = DanmuMotion.frame(
                            motion = motion,
                            elapsedMs = position - entry.startMs,
                            scaleX = usableWidth / DanmuParser.BILI_WIDTH,
                            scaleY = usableHeight / DanmuParser.BILI_HEIGHT,
                        )
                        val layout = layouts.layout(entry.item)
                        val left = originX + special.x
                        val top = originY + special.y
                        val pivot = Offset(left + layout.size.width / 2f, top + layout.size.height / 2f)
                        val scaleX = if (special.rotateY == 0f) {
                            1f
                        } else {
                            cos(Math.toRadians(special.rotateY.toDouble())).toFloat().coerceAtLeast(0.05f)
                        }
                        withTransform({
                            if (special.rotateZ != 0f) rotate(special.rotateZ, pivot)
                            if (scaleX != 1f) scale(scaleX, 1f, pivot)
                        }) {
                            drawDanmuText(
                                layout = layout,
                                x = left,
                                y = top,
                                color = danmuColor(entry.item, now, layouts),
                                stroke = layouts.stroke(layouts.fontPx(entry.item)),
                                alphaScale = special.alpha,
                                config = now,
                            )
                        }
                    }
                    DanmuMode.BOTTOM -> Unit
                }
            }
        }
    }
}

private fun danmuColor(item: DanmuItem, config: DanmuSettingsUi, layouts: DanmuTextLayouts): Color =
    if (config.randomColor) Color(layouts.seededColor(item.text)) else Color(item.color)

private fun DrawScope.drawDanmuText(
    layout: TextLayoutResult,
    x: Float,
    y: Float,
    color: Color,
    stroke: Stroke,
    alphaScale: Float,
    config: DanmuSettingsUi,
) {
    val alpha = (color.alpha * config.alpha * alphaScale).coerceIn(0f, 1f)
    if (alpha <= MIN_VISIBLE_ALPHA) return
    val topLeft = Offset(x, y)
    drawText(
        textLayoutResult = layout,
        color = Color.Black.copy(alpha = alpha * SHADOW_ALPHA),
        topLeft = topLeft,
        drawStyle = stroke,
    )
    drawText(
        textLayoutResult = layout,
        color = color.copy(alpha = alpha),
        topLeft = topLeft,
        drawStyle = Fill,
    )
}

private class DanmuFrameState {

    var lastPositionMs = -1L

    var frameNanos = 0L

    private var lastInputMs = -1L

    fun reset() {
        lastPositionMs = -1L
        lastInputMs = -1L
    }

    fun needsSeek(positionMs: Long, nanos: Long): Boolean {
        if (lastInputMs < 0L) return true
        if (frameNanos > 0L && nanos - frameNanos > RESUME_GAP_NANOS) return false
        return abs(positionMs - lastInputMs) > SEEK_JUMP_MS
    }

    fun apply(timeline: DanmuTimeline, clock: DanmuClock, position: Long, nanos: Long, inputMs: Long): Boolean {
        if (lastPositionMs < 0L || lastPositionMs - position > SEEK_JUMP_MS) {
            timeline.seekTo(position)
            clock.seek(position, nanos)
        }
        val changed = lastPositionMs < 0L || position != lastPositionMs
        lastPositionMs = position
        lastInputMs = inputMs
        frameNanos = nanos
        return changed
    }
}

private class DanmuTextLayouts(
    private val measurer: TextMeasurer,
    private val density: Density,
    private val baseFontPx: Float,
) {

    private data class Key(
        val text: String,
        val sizeFactor: Float,
    )

    private val cache = LinkedHashMap<Key, TextLayoutResult>(LAYOUT_CACHE_LIMIT, 0.75f, true)

    private val colorCache = HashMap<String, Int>()

    private val strokeCache = HashMap<Int, Stroke>()

    fun fontPx(item: DanmuItem): Float = baseFontPx * item.sizeFactor

    fun seededColor(text: String): Int {
        colorCache[text]?.let { return it }
        if (colorCache.size >= COLOR_CACHE_LIMIT) colorCache.clear()
        val value = DanmuPalette.seededColor(text.hashCode())
        colorCache[text] = value
        return value
    }

    fun stroke(fontPx: Float): Stroke {
        val width = (fontPx * STROKE_RATIO).coerceAtLeast(MIN_STROKE_PX)
        return strokeCache.getOrPut(width.toBits()) {
            Stroke(width = width, join = StrokeJoin.Round)
        }
    }

    fun widthOf(item: DanmuItem): Float = layout(item).size.width.toFloat()

    fun layout(item: DanmuItem): TextLayoutResult {
        val key = Key(item.text, item.sizeFactor)
        cache[key]?.let { return it }
        val result = measurer.measure(
            text = item.text,
            style = TextStyle(
                fontSize = with(density) { fontPx(item).toSp() },
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSynthesis = FontSynthesis.None,
                color = Color.White,
            ),
            softWrap = false,
            maxLines = 1,
        )
        if (cache.size >= LAYOUT_CACHE_LIMIT) {
            val iterator = cache.keys.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        cache[key] = result
        return result
    }
}

private fun scrollDurationMs(speedFactor: Float, sizeScale: Float): Long {
    val speed = if (speedFactor.isFinite() && speedFactor > 0f) speedFactor else 1f
    val scale = if (sizeScale.isFinite() && sizeScale > 0f) sizeScale else 1f
    val base = BASE_SCROLL_MS * scale
    val clamped = base.coerceIn(MIN_SCROLL_MS, MAX_SCROLL_MS)
    return (clamped * speed).toLong().coerceAtLeast(1L)
}

private fun idleDelay(position: Long, next: Long?, speed: Float): Long {
    if (next == null) return IDLE_SLEEP_MS
    val waitVideoMs = (next - position - HORIZON_MS).coerceAtLeast(0L)
    val waitMs = (waitVideoMs / speed.coerceAtLeast(0.1f)).toLong()
    return waitMs.coerceIn(MIN_IDLE_SLEEP_MS, IDLE_SLEEP_MS)
}

private const val MEASURER_CACHE_SIZE = 64

private const val LAYOUT_CACHE_LIMIT = 512

private const val COLOR_CACHE_LIMIT = 4096

private const val GAP_RATIO = 0.5f

private const val MIN_GAP_PX = 8f

private const val BASE_SCROLL_MS = 3800f

private const val MIN_SCROLL_MS = 4000f

private const val MAX_SCROLL_MS = 9000f

private const val PORTRAIT_FONT_SCALE = 0.85f

private const val PORTRAIT_TOP_INSET_RATIO = 0.10f

private const val STROKE_RATIO = 0.08f

private const val MIN_STROKE_PX = 1f

private const val SHADOW_ALPHA = 0.8f

private const val MIN_VISIBLE_ALPHA = 0.02f

private const val SEEK_JUMP_MS = 800L

private const val RESUME_GAP_NANOS = 1_000_000_000L

private const val HORIZON_MS = 600L

private const val IDLE_SLEEP_MS = 500L

private const val MIN_IDLE_SLEEP_MS = 120L
