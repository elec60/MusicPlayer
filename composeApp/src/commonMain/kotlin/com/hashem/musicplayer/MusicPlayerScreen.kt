package com.hashem.musicplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val DeepVoid = Color(0xFF09090F)
val SurfaceMid = Color(0xFF1E1E2E)
val SubtleGray = Color(0xFF6B6B8A)

val NeonCyan = Color(0xFF00FFCC)
val NeonMagenta = Color(0xFFFF00AA)
val NeonAmber = Color(0xFFFFAA00)
val NeonLime = Color(0xFF88FF00)

// @Stable tells the compiler this class is safe to skip re-comparing during
// recomposition unless one of its fields actually changes. Saves unnecessary redraws.
@Stable
data class Track(
    val title: String,
    val artist: String,
    val durationSec: Int,
    val accentColor: Color,
    val waveSeeds: List<Float>
)

val PLAYLIST = listOf(
    Track(
        "Neon Drift", "Synthwave X", 120, NeonCyan,
        listOf(0.3f, 0.8f, 0.5f, 0.9f, 0.4f, 0.7f, 0.6f, 0.85f, 0.45f, 0.75f, 0.55f, 0.65f)
    ),
    Track(
        "Void Signal", "Dusk Circuit", 90, NeonMagenta,
        listOf(0.7f, 0.4f, 0.9f, 0.3f, 0.8f, 0.5f, 0.65f, 0.35f, 0.75f, 0.55f, 0.45f, 0.85f)
    ),
    Track(
        "Amber Pulse", "Lux Forma", 130, NeonAmber,
        listOf(0.5f, 0.6f, 0.4f, 0.7f, 0.9f, 0.3f, 0.8f, 0.5f, 0.6f, 0.4f, 0.7f, 0.55f)
    ),
    Track(
        "Lime Protocol", "Circuit Bloom", 196, NeonLime,
        listOf(0.9f, 0.5f, 0.7f, 0.4f, 0.6f, 0.8f, 0.35f, 0.75f, 0.55f, 0.65f, 0.45f, 0.85f)
    )
)

@Composable
fun MusicPlayerScreen() {
    var trackIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    // Sentinel trick: -1f = no pending seek. The user tap writes a real fraction here,
    // the LaunchedEffect below picks it up once, applies it, then resets to -1f.
    var seekToFracByTap by remember { mutableFloatStateOf(-1f) }

    fun seekToFrac(frac: Float) {
        seekFraction = frac.coerceIn(0f, 1f)
    }

    fun goToTrack(index: Int) {
        seekFraction = 0f
        trackIndex = index
    }

    var favoriteIndices by remember { mutableStateOf(setOf<Int>()) }

    val track = PLAYLIST[trackIndex]

    // derivedStateOf so isFavorite only re-evaluates when favoriteIndices or trackIndex
    // changes, not on every recomposition of the parent.
    val isFavorite = remember {
        derivedStateOf { trackIndex in favoriteIndices }
    }.value

    val accentColor by animateColorAsState(
        targetValue = track.accentColor,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "accent"
    )

    LaunchedEffect(key1 = seekToFracByTap) {
        if (seekToFracByTap == -1f) return@LaunchedEffect
        seekToFrac(seekToFracByTap)
        seekToFracByTap = -1f
    }

    // Restarts on play/pause, track change, or tap-seek. withFrameMillis ties
    // progress to actual render frames instead of a fixed delay loop, so it stays
    // accurate even when frames drop.
    LaunchedEffect(
        key1 = isPlaying,
        key2 = trackIndex,
        key3 = seekToFracByTap,
    ) {
        if (!isPlaying || seekToFracByTap != -1f) return@LaunchedEffect
        val durationSec = track.durationSec
        val startMs = withFrameMillis { it } - seekFraction * durationSec * 1_000
        while (isActive) {
            val fr = withFrameMillis { now ->
                val elapsedSec = (now - startMs) / 1_000f
                (elapsedSec / durationSec).coerceIn(0f, 1f)
            }
            seekToFrac(if (seekToFracByTap != -1f) break else fr)
            if (seekFraction >= 1f) {
                goToTrack((trackIndex + 1) % PLAYLIST.size)
                break
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DeepVoid)) {
        AmbientGlow(accentColor = accentColor)
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(56.dp))
            TopBar(accentColor)
            Spacer(Modifier.height(32.dp))
            VinylRecord(
                isPlaying = isPlaying,
                accentColor = accentColor,
                modifier = Modifier.size(240.dp)
            )
            Spacer(Modifier.height(36.dp))
            SpectrumVisualizer(
                isPlaying = isPlaying,
                seeds = track.waveSeeds,
                accentColor = accentColor,
                modifier = Modifier.fillMaxWidth().height(56.dp)
            )
            Spacer(Modifier.height(28.dp))
            TrackInfo(
                track = track,
                isFavorite = isFavorite,
                onFavorite = {
                    favoriteIndices = if (trackIndex in favoriteIndices) {
                        favoriteIndices - trackIndex
                    } else {
                        favoriteIndices + trackIndex
                    }
                }
            )
            Spacer(Modifier.height(28.dp))
            ProgressIndicator(
                progress = seekFraction,
                durationSec = track.durationSec,
                accentColor = accentColor,
                onTap = { frac -> seekToFracByTap = frac }
            )
            Spacer(Modifier.height(32.dp))
            PlaybackControls(
                isPlaying = isPlaying,
                accentColor = accentColor,
                onPrev = { goToTrack((trackIndex - 1 + PLAYLIST.size) % PLAYLIST.size) },
                onNext = { goToTrack((trackIndex + 1) % PLAYLIST.size) },
                onPlayPause = { isPlaying = !isPlaying }
            )
            Spacer(Modifier.height(28.dp))
            VolumeKnob(accentColor = accentColor)
        }
    }
}

@Composable
fun AmbientGlow(accentColor: Color) {
    val inf = rememberInfiniteTransition(label = "glow")
    val pulse by inf.animateFloat(
        initialValue = 0.35f, targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = pulse * 0.18f), Color.Transparent),
                center = Offset(size.width * 0.25f, size.height * 0.3f),
                radius = size.width * 0.7f
            ),
            radius = size.width * 0.7f,
            center = Offset(size.width * 0.25f, size.height * 0.3f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = pulse * 0.12f), Color.Transparent),
                center = Offset(size.width * 0.75f, size.height * 0.7f),
                radius = size.width * 0.5f
            ),
            radius = size.width * 0.5f,
            center = Offset(size.width * 0.75f, size.height * 0.7f)
        )
    }
}

@Composable
fun TopBar(accentColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlowIconButton(Icons.Default.KeyboardArrowDown, accentColor, "Close", onClick = {})
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NOW PLAYING", color = SubtleGray, fontSize = 11.sp, letterSpacing = 3.sp)
            Text(
                "My Playlist",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        GlowIconButton(Icons.Default.MoreVert, accentColor, "More", onClick = {})
    }
}

@Composable
fun VinylRecord(isPlaying: Boolean, accentColor: Color, modifier: Modifier = Modifier) {
    val rotDeg = remember { mutableFloatStateOf(0f) }
    val orbDeg = remember { mutableFloatStateOf(0f) }

    // rememberUpdatedState so the frame loop always reads the latest isPlaying
    // without restarting. Without this, LaunchedEffect(Unit) captures isPlaying
    // from the first composition and never sees it flip — disc never spins.
    val isPlay by rememberUpdatedState(isPlaying)

    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (isActive) {
            last = withFrameNanos { now ->
                val dt = (now - last) / 1_000_000f  // nanoseconds → milliseconds
                if (isPlay) {
                    rotDeg.floatValue += 0.09f * dt  // 0.09 deg/ms
                    orbDeg.floatValue -= 0.04f * dt  // counter-clockwise, slightly slower
                }
                now
            }
        }
    }

    val inf = rememberInfiniteTransition(label = "vinyl_glow")
    val glowPulse by inf.animateFloat(
        0.3f, 0.7f,
        infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        "glow"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val haloR = size.minDimension / 2f * 1.22f

            // 16 dots at 22.5° apart (360/16). Alpha oscillates per-dot so it mimics
            // a light source sweeping around.
            for (i in 0 until 16) {
                val angle = toRadians((orbDeg.floatValue + i * 22.5f).toDouble())
                val r = haloR + sin(toRadians((orbDeg.floatValue * 0.7f + i * 40f).toDouble())).toFloat() * 6.dp.toPx()
                val px = cx + r * cos(angle).toFloat()
                val py = cy + r * sin(angle).toFloat()
                val alpha = ((sin(toRadians((orbDeg.floatValue + i * 22.5f + 180.0))) * 0.5 + 0.5) * glowPulse * 0.6f).toFloat()
                val radius = if (i % 4 == 0) 4.dp.toPx() else 2.dp.toPx()
                drawCircle(accentColor.copy(alpha = alpha), radius = radius, center = Offset(px, py))
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = glowPulse * 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = haloR
                ),
                radius = haloR
            )
        }

        // graphicsLayer.rotationZ is a GPU-side matrix transform on the already-drawn bitmap
        // no recomposition, no layout pass, just a cheap matrix multiply every frame.
        Canvas(
            modifier = Modifier
                .fillMaxSize(0.88f)
                .graphicsLayer { rotationZ = rotDeg.floatValue }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val R = size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1C1C1C), Color(0xFF0A0A0A)),
                    center = Offset(cx, cy),
                    radius = R
                ),
                radius = R
            )

            val grooveStart = 0.28f
            val grooveEnd = 0.97f
            val grooveCount = 28
            for (i in 0..grooveCount) {
                val frac = grooveStart + (grooveEnd - grooveStart) * (i.toFloat() / grooveCount)
                val ringR = R * frac
                val ringColor = if (i % 2 == 0)
                    Color(0xFFB0B0B0).copy(alpha = 0.06f)
                else
                    Color(0xFF050505).copy(alpha = 0.55f)
                drawCircle(ringColor, radius = ringR, style = Stroke(1.2.dp.toPx()))
            }

            drawArc(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.08f to Color.White.copy(alpha = 0.055f),
                        0.18f to Color.Transparent,
                        0.55f to Color.Transparent,
                        0.60f to Color.White.copy(alpha = 0.025f),
                        0.68f to Color.Transparent,
                        1.00f to Color.Transparent
                    ),
                    center = Offset(cx, cy)
                ),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                topLeft = Offset(cx - R * grooveEnd, cy - R * grooveEnd),
                size = Size(R * grooveEnd * 2, R * grooveEnd * 2)
            )

            val labelR = R * 0.27f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF5F0E8),
                        accentColor.copy(alpha = 0.25f).compositeOver(Color(0xFFE8E0D0)),
                        Color(0xFFD0C8BC)
                    ),
                    center = Offset(cx, cy),
                    radius = labelR
                ),
                radius = labelR
            )

            drawCircle(color = accentColor.copy(alpha = 0.55f), radius = labelR, style = Stroke(1.5.dp.toPx()))
            drawCircle(color = accentColor.copy(alpha = 0.25f), radius = labelR * 0.88f, style = Stroke(0.8.dp.toPx()))

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(cx - labelR * 0.25f, cy - labelR * 0.25f),
                    radius = labelR * 0.7f
                ),
                radius = labelR
            )

            drawCircle(Color(0xFF050505), radius = 5.dp.toPx())

            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(Color(0xFF444444), Color(0xFF888888), Color(0xFF333333), Color(0xFF777777), Color(0xFF444444)),
                    Offset(cx, cy)
                ),
                radius = R - 1.5.dp.toPx(),
                style = Stroke(3.dp.toPx())
            )
        }
    }
}

// Manual Porter-Duff src-over.
// out_rgb = src_rgb * src_alpha + dst_rgb * (1 - src_alpha)
fun Color.compositeOver(background: Color): Color {
    val a = alpha
    return Color(
        red = red * a + background.red * (1f - a),
        green = green * a + background.green * (1f - a),
        blue = blue * a + background.blue * (1f - a),
        alpha = 1f
    )
}

internal fun toRadians(value: Double): Double = value * (PI / 180.0)

@Composable
fun SpectrumVisualizer(
    isPlaying: Boolean,
    seeds: List<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val BAR_COUNT = 24
    val heights = remember { Array(BAR_COUNT) { mutableFloatStateOf(0.05f) } }
    val phases = remember { Array(BAR_COUNT) { it * 0.4f } }
    val isPlay by rememberUpdatedState(isPlaying)
    val seedState by rememberUpdatedState(seeds)

    LaunchedEffect(Unit) {
        var t = 0f
        var last = withFrameNanos { it }
        while (isActive) {
            last = withFrameNanos { now ->
                val dt = (now - last) / 1_000_000f
                t += dt * 0.003f
                for (i in 0 until BAR_COUNT) {
                    val seed = seedState[i % seedState.size]
                    val target = if (isPlay) {
                        val wave = (sin((t + phases[i]).toDouble()) * 0.5 + 0.5).toFloat()
                        0.1f + seed * 0.5f * wave +
                                0.2f * sin((t * 2.3f + phases[i] * 1.7f).toDouble()).toFloat().coerceAtLeast(0f)
                    } else 0.05f
                    heights[i].floatValue += (target - heights[i].floatValue) * (dt / 80f)
                }
                now
            }
        }
    }

    // drawWithCache: the outer block runs once per size change (good for building
    // brushes/paths). onDrawBehind runs every frame. We're not pre-building anything
    // here, but the pattern is still correct — if you moved the Brush construction
    // outside onDrawBehind it would get cached automatically.
    Spacer(modifier = modifier.drawWithCache {
        onDrawBehind {
            val barW = size.width / BAR_COUNT
            val gap = barW * 0.25f
            val usableW = barW - gap
            val midY = size.height / 2

            for (i in 0 until BAR_COUNT) {
                val h = heights[i].floatValue * size.height
                val x = i * barW + gap / 2
                val halfH = h / 2

                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(accentColor.copy(0.9f), accentColor.copy(0.3f)),
                        startY = midY - halfH,
                        endY = midY + halfH
                    ),
                    topLeft = Offset(x, midY - halfH),
                    size = Size(usableW, halfH * 2)
                )
            }
        }
    })
}

@Composable
fun TrackInfo(
    track: Track,
    isFavorite: Boolean,
    onFavorite: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            // Slides old title out downward, new one in from the top when track changes.
            AnimatedContent(
                targetState = track.title,
                transitionSpec = {
                    (slideInVertically { -it } + fadeIn(tween(300))) togetherWith
                            (slideOutVertically { it } + fadeOut(tween(200)))
                },
                label = "title"
            ) { t ->
                Text(t, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            AnimatedContent(
                targetState = track.artist,
                transitionSpec = {
                    (slideInVertically { -it } + fadeIn(tween(400))) togetherWith
                            (slideOutVertically { it } + fadeOut(tween(300)))
                },
                label = "artist"
            ) { a ->
                Text(a, color = SubtleGray, fontSize = 14.sp)
            }
        }

        // DampingRatioHighBouncy lets the icon overshoot past 1.3 and wobble back —
        // makes the "like" tap feel physically satisfying.
        val heartScale by animateFloatAsState(
            targetValue = if (isFavorite) 1.3f else 1f,
            animationSpec = spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium),
            label = "heart"
        )
        val heartColor by animateColorAsState(
            targetValue = if (isFavorite) NeonMagenta else SubtleGray,
            animationSpec = tween(300),
            label = "heart_color"
        )
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = "Favourite",
            tint = heartColor,
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer { scaleX = heartScale; scaleY = heartScale }
                .pointerInput(Unit) { detectTapGestures { onFavorite() } }
        )
    }
}

@Composable
fun ProgressIndicator(
    progress: Float,
    durationSec: Int,
    accentColor: Color,
    onTap: (Float) -> Unit
) {
    var trackWidth by remember { mutableFloatStateOf(1f) }
    val curProgress by rememberUpdatedState(progress)

    Column {
        Box(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .align(Alignment.Center)
                    .drawWithCache {
                        trackWidth = size.width
                        onDrawBehind {
                            val midY = size.height / 2f
                            val amp = size.height * 0.15f  // wave amplitude = 15% of height
                            val cycles = 8f               // 8 full sine waves across the bar
                            val pts = size.width.toInt().coerceAtLeast(2)
                            val activeX = curProgress * size.width

                            // y(x) = midY + amp * sin(2π * cycles * x/width)
                            fun yAt(x: Float): Float =
                                midY + amp * sin((x / size.width * cycles * 2f * PI).toFloat())

                            val fullPath = Path().apply {
                                moveTo(0f, yAt(0f))
                                for (i in 1..pts) {
                                    val x = i.toFloat().coerceAtMost(size.width)
                                    lineTo(x, yAt(x))
                                }
                            }
                            drawPath(
                                fullPath,
                                color = SubtleGray.copy(alpha = 0.25f),
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            if (activeX > 0f) {
                                val activePath = Path().apply {
                                    moveTo(0f, yAt(0f))
                                    for (i in 1..pts) {
                                        val x = i.toFloat().coerceAtMost(activeX)
                                        lineTo(x, yAt(x))
                                        if (x >= activeX) break
                                    }
                                }
                                drawPath(
                                    activePath,
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(accentColor.copy(0.4f), accentColor),
                                        endX = activeX
                                    ),
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )

                                // Thumb sits exactly on the wave at x=activeX using the same yAt() function
                                val thumbY = yAt(activeX)
                                drawCircle(accentColor.copy(alpha = 0.25f), radius = 12.dp.toPx(), center = Offset(activeX, thumbY))
                                drawCircle(accentColor, radius = 6.dp.toPx(), center = Offset(activeX, thumbY))
                                drawCircle(Color.White, radius = 3.dp.toPx(), center = Offset(activeX, thumbY))
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onTap((offset.x / trackWidth).coerceIn(0f, 1f))
                        }
                    }
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text((curProgress * durationSec).toInt().toTimeString(), color = SubtleGray, fontSize = 12.sp)
            Text(durationSec.toTimeString(), color = SubtleGray, fontSize = 12.sp)
        }
    }
}

fun Int.toTimeString(): String {
    val m = this / 60
    val s = this % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

@Composable
fun PlaybackControls(
    isPlaying: Boolean,
    accentColor: Color,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        GlowIconButton(Icons.Default.SkipPrevious, accentColor, "Prev", onPrev, size = 36)
        PlayPauseButton(isPlaying, accentColor, onPlayPause)
        GlowIconButton(Icons.Default.SkipNext, accentColor, "Next", onNext, size = 36)
    }
}

@Composable
fun PlayPauseButton(isPlaying: Boolean, accentColor: Color, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "pp")
    val pulse by inf.animateFloat(
        0.6f, 1f,
        infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        "pp_pulse"
    )
    val ringAlpha = if (isPlaying) pulse * 0.4f else 0.1f

    Box(
        Modifier.size(72.dp).pointerInput(Unit) { detectTapGestures { onClick() } },
        Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(accentColor.copy(ringAlpha * 0.5f), radius = size.minDimension / 2)
            drawCircle(accentColor.copy(ringAlpha), radius = size.minDimension / 2 * 0.82f)
            drawCircle(accentColor, radius = size.minDimension / 2 * 0.65f)
        }
        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(30.dp), Color.Black)
    }
}

@Composable
fun VolumeKnob(accentColor: Color) {
    var volume by remember { mutableFloatStateOf(0.65f) }
    var pressedDown by remember { mutableStateOf(false) }
    var pressedUp by remember { mutableStateOf(false) }

    val scaleDown by animateFloatAsState(
        if (pressedDown) 0.75f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "scaleDown"
    )
    val scaleUp by animateFloatAsState(
        if (pressedUp) 0.75f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "scaleUp"
    )

    val volumeRef = rememberUpdatedState(volume)

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer { scaleX = scaleDown; scaleY = scaleDown }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            pressedDown = true
                            coroutineScope {
                                val job = launch {
                                    while (isActive) {
                                        volume = (volumeRef.value - 0.05f).coerceIn(0f, 1f)
                                        delay(100)
                                    }
                                }
                                tryAwaitRelease()
                                job.cancel()
                            }
                            pressedDown = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Default.VolumeDown, null, Modifier.size(20.dp), SubtleGray)
        }

        Spacer(
            modifier = Modifier
                .size(80.dp)
                .drawWithCache {
                    val cx = size.width / 2
                    val cy = size.height / 2
                    val r = size.minDimension / 2 * 0.82f
                    val stroke = 6.dp.toPx()
                    val startA = 150f  // 7 o'clock — standard physical knob convention
                    val sweep = 240f   // 7 o'clock → 5 o'clock

                    onDrawBehind {
                        drawArc(
                            SurfaceMid, startA, sweep, false,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2, r * 2),
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                        // Active arc: sweep * volume scales the filled portion to match current level
                        drawArc(
                            accentColor, startA, sweep * volume, false,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2, r * 2),
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                        // Project the tip angle onto the circle to get the dot position:
                        // dotX = cx + r * cos(tipAngle), dotY = cy + r * sin(tipAngle)
                        val tipAngle = toRadians((startA + sweep * volume).toDouble())
                        val dotX = cx + r * cos(tipAngle).toFloat()
                        val dotY = cy + r * sin(tipAngle).toFloat()
                        drawCircle(accentColor, radius = 7.dp.toPx(), center = Offset(dotX, dotY))
                        drawCircle(accentColor.copy(0.3f), radius = 13.dp.toPx(), center = Offset(dotX, dotY))
                    }
                }
        )

        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer { scaleX = scaleUp; scaleY = scaleUp }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            pressedUp = true
                            val job = kotlinx.coroutines.CoroutineScope(currentCoroutineContext()).launch {
                                while (isActive) {
                                    volume = (volumeRef.value + 0.05f).coerceIn(0f, 1f)
                                    delay(100)
                                }
                            }
                            tryAwaitRelease()
                            job.cancel()
                            pressedUp = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, Modifier.size(20.dp), SubtleGray)
        }
    }

    Text(
        "${(volume * 100).toInt()}%",
        color = SubtleGray,
        fontSize = 12.sp,
        modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
    )
}

@Composable
fun GlowIconButton(
    icon: ImageVector,
    tint: Color,
    contentDesc: String,
    onClick: () -> Unit,
    size: Int = 24
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (pressed) 0.8f else 1f,
        spring(0.4f, Spring.StiffnessMedium),
        label = "gib_scale"
    )

    Box(
        Modifier
            .size((size + 16).dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                    onClick()
                })
            },
        Alignment.Center
    ) {
        Icon(icon, contentDesc, Modifier.size(size.dp), tint)
    }
}
