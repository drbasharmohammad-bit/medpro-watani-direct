// This file is a table of drawing constants (petal geometry, the
// models' exact hex values, animation seeds) — the literals ARE the
// design tokens, as in Color.kt (whose tokens are baselined the
// same way in spirit).
@file:Suppress("MagicNumber")

package sy.medpro.watani.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Girl mode rose artwork (build 1.2.66), DRAWN in-app as vector
 * geometry — a faithful port of the approved models' own artwork
 * (build_pink3r.py in ~/workspace/pink-mode-models-2026-12-01/):
 * a stylised rose = 5 outer petals #F7C9D6 + 5 mid petals #F2A7BB +
 * a #E58AA5 heart with a #B03A5F spiral; leaves in pale sage
 * #C4D4B2 / stem #A9BE97 with one gold #D9BE7E leaf; the corner
 * bouquet = curving stems + 3 roses + 2 buds in a 200×200 space.
 * No image assets: the official logo and every raster stay untouched.
 */

private val SageLeaf = Color(0xFFC4D4B2)
private val SageStem = Color(0xFFA9BE97)
private val SageStemSoft = Color(0xFFB9CBA8)
private val GoldLeaf = Color(0xFFD9BE7E)

@Suppress("MagicNumber")
private fun DrawScope.drawRose(cx: Float, cy: Float, r: Float, rotDeg: Float) {
    for (i in 0 until 5) {
        val a = Math.toRadians((rotDeg + i * 72).toDouble())
        drawCircle(
            color = GirlPetalLight,
            radius = r * 0.52f,
            center = Offset(cx + (r * 0.52 * cos(a)).toFloat(), cy + (r * 0.52 * sin(a)).toFloat())
        )
    }
    for (i in 0 until 5) {
        val a = Math.toRadians((rotDeg + 36 + i * 72).toDouble())
        drawCircle(
            color = GirlPetalMid,
            radius = r * 0.40f,
            center = Offset(cx + (r * 0.34 * cos(a)).toFloat(), cy + (r * 0.34 * sin(a)).toFloat())
        )
    }
    drawCircle(color = GirlPetalDeep, radius = r * 0.42f, center = Offset(cx, cy))
    val s = r * 0.20f
    val sw = maxOf(1.2f, r * 0.07f)
    drawArc(
        color = GirlRoseDeep, startAngle = -90f, sweepAngle = 300f, useCenter = false,
        topLeft = Offset(cx - s, cy - s), size = Size(s * 2, s * 2),
        style = Stroke(width = sw, cap = StrokeCap.Round), alpha = 0.75f
    )
    drawArc(
        color = GirlRoseDeep, startAngle = 60f, sweepAngle = 260f, useCenter = false,
        topLeft = Offset(cx - s * 0.55f, cy - s * 0.55f), size = Size(s * 1.1f, s * 1.1f),
        style = Stroke(width = sw, cap = StrokeCap.Round), alpha = 0.75f
    )
}

@Suppress("MagicNumber", "LongParameterList")
private fun DrawScope.drawLeaf(
    x: Float,
    y: Float,
    len: Float,
    angleDeg: Float,
    color: Color,
    alpha: Float
) {
    val a = Math.toRadians(angleDeg.toDouble())
    val dx = cos(a).toFloat()
    val dy = sin(a).toFloat()
    val px = cos(a + Math.PI / 2).toFloat()
    val py = sin(a + Math.PI / 2).toFloat()
    val w = len * 0.36f
    val tip = Offset(x + len * dx, y + len * dy)
    val c1 = Offset(x + len * 0.45f * dx + w * px, y + len * 0.45f * dy + w * py)
    val c2 = Offset(x + len * 0.45f * dx - w * px, y + len * 0.45f * dy - w * py)
    val path = Path().apply {
        moveTo(x, y)
        quadraticBezierTo(c1.x, c1.y, tip.x, tip.y)
        quadraticBezierTo(c2.x, c2.y, x, y)
        close()
    }
    drawPath(path, color = color, alpha = alpha)
}

@Suppress("MagicNumber")
private fun DrawScope.drawBud(cx: Float, cy: Float, r: Float, rotDeg: Float) {
    withTransform({ rotate(rotDeg, Offset(cx, cy)) }) {
        val body = Path().apply {
            moveTo(cx, cy + r)
            quadraticBezierTo(cx - r * 0.9f, cy, cx, cy - r)
            quadraticBezierTo(cx + r * 0.9f, cy, cx, cy + r)
            close()
        }
        drawPath(body, color = GirlPetalDeep)
        val sepal = Path().apply {
            moveTo(cx - r * 0.7f, cy + r * 0.55f)
            quadraticBezierTo(cx, cy + r * 1.25f, cx + r * 0.7f, cy + r * 0.55f)
            quadraticBezierTo(cx, cy + r * 0.85f, cx - r * 0.7f, cy + r * 0.55f)
            close()
        }
        drawPath(sepal, color = SageStem)
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawSprigArtwork() {
    val stem = Path().apply {
        moveTo(168f, 168f)
        cubicTo(148f, 148f, 130f, 122f, 118f, 84f)
    }
    drawPath(stem, color = SageStem, style = Stroke(width = 3.5f, cap = StrokeCap.Round), alpha = 0.8f)
    val stem2 = Path().apply {
        moveTo(148f, 138f)
        cubicTo(138f, 124f, 132f, 110f, 130f, 96f)
    }
    drawPath(stem2, color = SageStemSoft, style = Stroke(width = 2.5f, cap = StrokeCap.Round), alpha = 0.7f)
    drawLeaf(140f, 140f, 32f, 200f, SageLeaf, 0.9f)
    drawLeaf(138f, 128f, 34f, 150f, GoldLeaf, 0.55f)
    drawLeaf(126f, 104f, 30f, 215f, SageLeaf, 0.85f)
    drawRose(112f, 66f, 34f, 10f)
    drawRose(158f, 104f, 24f, 40f)
    drawRose(84f, 116f, 19f, 70f)
    drawBud(168f, 52f, 11f, 18f)
    drawBud(66f, 78f, 8f, -14f)
}

@Suppress("MagicNumber")
/** One small rose — the mode's symbol: picker icon, title companion,
 *  header touch beside the logo, progress marker. */
@Composable
fun SmallRose(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension * 0.36f
        drawRose(size.width / 2f, size.height / 2f, r, 0f)
    }
}

@Suppress("MagicNumber")
/** The models' corner bouquet (200×200 artwork). [mirrored] renders
 *  the faint flipped sprig of the models' opposite corner. */
@Composable
fun RoseSprig(modifier: Modifier = Modifier, mirrored: Boolean = false) {
    Canvas(modifier) {
        val scale = size.width / 200f
        withTransform({
            if (mirrored) {
                translate(size.width / 2f, size.height / 2f)
                scale(-1f, 1f)
                rotate(14f)
                translate(-size.width / 2f, -size.height / 2f)
            }
            scale(scale, scale, Offset.Zero)
        }) {
            drawSprigArtwork()
        }
    }
}

@Suppress("MagicNumber")
/** The Home divider of the models: a hairline melting into a small
 *  rose at the centre (line gradient transparent → #DFA9BC). */
@Composable
fun RoseDivider(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.weight(1f).height(1.5.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, GirlLine)))
        )
        Spacer(Modifier.width(10.dp))
        SmallRose(Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.weight(1f).height(1.5.dp)
                .background(Brush.horizontalGradient(listOf(GirlLine, Color.Transparent)))
        )
    }
}

/**
 * Light falling petals — Girl mode, HOME SCREEN ONLY (the doctor's
 * scope: petals stop on every study screen; this composable is only
 * ever placed on the home dashboard). Eight soft petals on one
 * infinite phase; a plain Canvas, so it never intercepts touches.
 */
@Suppress("MagicNumber")
@Composable
fun FallingPetals(modifier: Modifier = Modifier) {
    // حبر إلكتروني: لا حركة لا نهائية — هدوء كامل.
    if (wataniEinkTheme()) return
    val transition = rememberInfiniteTransition(label = "girlPetals")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 13_000, easing = LinearEasing)),
        label = "girlPetalPhase"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        for (i in 0 until 6) {
            val seed = (i * 0.618f) % 1f
            val speed = 0.92f + seed * 0.13f
            val progress = (phase * speed + seed * 1.7f) % 1f
            val y = -30f + progress * (h + 60f)
            val x = (0.06f + seed * 0.88f) * w +
                sin((phase * 6.283f * (1f + seed) + seed * 40f).toDouble()).toFloat() * 14f
            val petalW = 13f + seed * 9f
            val petalH = petalW * 0.72f
            val rot = 28f + seed * 50f + phase * 40f * (if (i % 2 == 0) 1f else -1f)
            withTransform({ rotate(rot, Offset(x, y)) }) {
                drawOval(
                    color = if (i % 3 == 0) GirlPetalLight else GirlPetalMid,
                    topLeft = Offset(x - petalW / 2f, y - petalH / 2f),
                    size = Size(petalW, petalH),
                    alpha = 0.38f + seed * 0.14f
                )
            }
        }
    }
}


/** Corner-bouquet sizes of the models (146dp hero, 108dp twin). */
val RoseSprigCornerSize: androidx.compose.ui.unit.Dp = 146.dp
val RoseSprigMiniSize: androidx.compose.ui.unit.Dp = 108.dp

// ── 1.2.67 Girl bars/touches package ────────────────────────────────

/** Celebration bounds (research spec, same family as the Home
 * petals): a SHORT one-shot burst — never a loop, never on a study
 * surface. Ten petals, one 2.4s fall, then nothing. */
const val CELEBRATION_PETAL_COUNT: Int = 10
const val CELEBRATION_DURATION_MS: Int = 2400

/**
 * One-shot celebration petals — Girl mode only, RESULT surfaces
 * only (the daily-goal card on the day the goal is achieved, a
 * finished sitting's results card, the simulator's report). The
 * spec's hard bounds are structural here: a single finite pass
 * (no infinite transition), a plain Canvas (it can never intercept
 * touches or block the surface under it), and callers gate it on
 * the system reduce-motion setting exactly like the Home petals.
 * Fires once per composition when [trigger] turns true; a trigger
 * that stays true never refires.
 */
@Suppress("MagicNumber")
@Composable
fun GirlCelebrationPetals(trigger: Boolean, modifier: Modifier = Modifier) {
    // حبر إلكتروني: لا احتفال متحرك — هدوء كامل.
    if (wataniEinkTheme()) return
    val progress = remember { Animatable(0f) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(trigger) {
        if (trigger && !running && progress.value == 0f) {
            running = true
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = CELEBRATION_DURATION_MS, easing = LinearEasing)
            )
            running = false
        }
    }
    if (!running) return
    val p = progress.value
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val fade = if (p > 0.75f) (1f - p) * 4f else 1f
        for (i in 0 until CELEBRATION_PETAL_COUNT) {
            val seed = (i * 0.618f) % 1f
            val y = -30f + p * (h * 0.85f + 30f) * (0.9f + seed * 0.2f)
            val x = (0.05f + seed * 0.9f) * w +
                sin((p * 6.283f * (1f + seed) + seed * 40f).toDouble()).toFloat() * 16f
            val petalW = 14f + seed * 10f
            val petalH = petalW * 0.72f
            val rot = 28f + seed * 50f + p * 50f * (if (i % 2 == 0) 1f else -1f)
            withTransform({ rotate(rot, Offset(x, y)) }) {
                drawOval(
                    color = when (i % 3) {
                        0 -> GirlPetalLight
                        1 -> GirlPetalMid
                        else -> GirlPetalDeep
                    },
                    topLeft = Offset(x - petalW / 2f, y - petalH / 2f),
                    size = Size(petalW, petalH),
                    alpha = (0.5f + seed * 0.2f) * fade
                )
            }
        }
    }
}

/** The daily-goal ring's milestone fractions in Girl mode: a small
 * rose sits on the ring at each quarter, dimmed until reached. */
val GirlGoalMilestones: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1f)

/** Pure milestone verdict for the goal ring (unit-pinned). */
fun girlGoalMilestoneReached(fraction: Float, milestone: Float): Boolean =
    fraction >= milestone

/** Alpha of a pending (not-yet-done) rose progress marker. */
const val PENDING_ROSE_ALPHA: Float = 0.35f

/** Corner-bouquet alphas of the models (hero sprig, faint twin). */
const val SPRIG_CORNER_ALPHA: Float = 0.85f
const val SPRIG_MINI_ALPHA: Float = 0.45f
