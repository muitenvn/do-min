package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.game.model.ExplosionFxLevel
import com.example.ui.theme.ShellAccent
import com.example.ui.theme.ShellCyan
import com.example.ui.theme.ShellDanger
import com.example.ui.theme.ShellWarning
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

enum class ExplosionKind {
  STANDARD,
  CHAIN,
  COLLAPSE,
  SHIELD_HIT,
}

data class ExplosionBurst(
  val row: Int,
  val col: Int,
  val kind: ExplosionKind = ExplosionKind.STANDARD,
  val delayMs: Long = 0L,
  val intensity: Float = 1f,
)

data class ExplosionEvent(
  val id: Long,
  val bursts: List<ExplosionBurst>,
  val shakeStrength: Float = 1f,
)

private data class ActiveParticle(
  val originX: Float,
  val originY: Float,
  val vx: Float,
  val vy: Float,
  val size: Float,
  val rotationDeg: Float,
  val spinDeg: Float,
  val startMs: Long,
  val lifeMs: Long,
  val color: Color,
  val isRect: Boolean,
)

private data class ActiveRing(
  val originX: Float,
  val originY: Float,
  val startRadius: Float,
  val endRadius: Float,
  val strokeWidth: Float,
  val startMs: Long,
  val lifeMs: Long,
  val color: Color,
  val flashAlpha: Float,
)

private const val MAX_PARTICLES = 180
private const val SHAKE_DURATION_MS = 380L

/**
 * Returns a short decaying micro-shake offset triggered only when an explosion event arrives.
 * Never loops while idle.
 */
@Composable
fun rememberExplosionShakeOffset(
  event: ExplosionEvent?,
  fxLevel: ExplosionFxLevel,
  shakeEnabled: Boolean,
): State<Offset> {
  val offsetState = remember { mutableStateOf(Offset.Zero) }

  LaunchedEffect(event?.id, fxLevel, shakeEnabled) {
    if (event == null || fxLevel == ExplosionFxLevel.OFF || !shakeEnabled || event.shakeStrength <= 0f) {
      offsetState.value = Offset.Zero
      return@LaunchedEffect
    }
    val levelScale = if (fxLevel == ExplosionFxLevel.FULL) 1f else 0.45f
    val maxPx = 11f * levelScale * event.shakeStrength.coerceIn(0.25f, 1.5f)
    val startNanos = withFrameNanos { it }
    while (true) {
      val nowNanos = withFrameNanos { it }
      val elapsedMs = (nowNanos - startNanos) / 1_000_000f
      if (elapsedMs >= SHAKE_DURATION_MS) {
        offsetState.value = Offset.Zero
        break
      }
      val t = elapsedMs / SHAKE_DURATION_MS
      val decay = (1f - t) * (1f - t)
      val x = sin(elapsedMs * 0.085f) * maxPx * decay
      val y = cos(elapsedMs * 0.11f) * maxPx * 0.65f * decay
      offsetState.value = Offset(x, y)
    }
  }

  return offsetState
}

/**
 * Finite, theme-aware explosion overlay rendered cleanly above the board canvas.
 * Runs frame updates only while active particles or shockwave rings remain, then goes completely idle.
 */
@Composable
fun ExplosionOverlay(
  event: ExplosionEvent?,
  fxLevel: ExplosionFxLevel,
  boardOrigin: Offset,
  tileSizePx: Float,
  modifier: Modifier = Modifier,
  isHex: Boolean = false,
) {
  if (fxLevel == ExplosionFxLevel.OFF) return

  val dangerColor = ShellDanger
  val warningColor = ShellWarning
  val accentColor = ShellAccent
  val cyanColor = ShellCyan

  var particles by remember { mutableStateOf<List<ActiveParticle>>(emptyList()) }
  var rings by remember { mutableStateOf<List<ActiveRing>>(emptyList()) }
  var animClockMs by remember { mutableLongStateOf(0L) }
  var maxEndMs by remember { mutableLongStateOf(0L) }

  LaunchedEffect(event?.id, fxLevel) {
    if (event == null || event.bursts.isEmpty() || tileSizePx <= 0f) {
      particles = emptyList()
      rings = emptyList()
      return@LaunchedEffect
    }

    val isFull = fxLevel == ExplosionFxLevel.FULL
    val rng = Random(event.id * 9973L + 31L)
    val nextParticles = ArrayList<ActiveParticle>(if (isFull) 128 else 32)
    val nextRings = ArrayList<ActiveRing>(event.bursts.size * 2)
    var endMs = 0L

    val burstsToPlay = if (isFull) event.bursts else event.bursts.take(3)
    for (burst in burstsToPlay) {
      val center = if (isHex) {
        HexLayout.centerOf(boardOrigin, tileSizePx, burst.row, burst.col)
      } else {
        Offset(
          boardOrigin.x + (burst.col + 0.5f) * tileSizePx,
          boardOrigin.y + (burst.row + 0.5f) * tileSizePx,
        )
      }
      val cx = center.x
      val cy = center.y
      val power = burst.intensity.coerceIn(0.4f, 1.8f)

      val ringColor = when (burst.kind) {
        ExplosionKind.SHIELD_HIT -> cyanColor
        ExplosionKind.COLLAPSE -> warningColor
        ExplosionKind.CHAIN -> warningColor
        ExplosionKind.STANDARD -> dangerColor
      }
      val ringLife = when (burst.kind) {
        ExplosionKind.SHIELD_HIT -> 320L
        ExplosionKind.COLLAPSE -> 520L
        else -> if (isFull) 420L else 280L
      }
      val ringEndRadius = tileSizePx * when (burst.kind) {
        ExplosionKind.SHIELD_HIT -> 2.1f
        ExplosionKind.COLLAPSE -> 3.6f
        ExplosionKind.CHAIN -> 2.2f
        ExplosionKind.STANDARD -> 2.9f
      } * power

      nextRings.add(
        ActiveRing(
          originX = cx,
          originY = cy,
          startRadius = tileSizePx * 0.2f,
          endRadius = ringEndRadius,
          strokeWidth = max(2.2f, tileSizePx * 0.11f),
          startMs = burst.delayMs,
          lifeMs = ringLife,
          color = ringColor,
          flashAlpha = if (isFull) 0.42f else 0.22f,
        ),
      )
      endMs = max(endMs, burst.delayMs + ringLife)

      if (isFull && burst.kind != ExplosionKind.SHIELD_HIT) {
        nextRings.add(
          ActiveRing(
            originX = cx,
            originY = cy,
            startRadius = tileSizePx * 0.1f,
            endRadius = ringEndRadius * 0.65f,
            strokeWidth = max(1.6f, tileSizePx * 0.06f),
            startMs = burst.delayMs + 45L,
            lifeMs = ringLife - 60L,
            color = warningColor,
            flashAlpha = 0f,
          ),
        )
      }

      val pCount = when {
        burst.kind == ExplosionKind.SHIELD_HIT -> if (isFull) 10 else 5
        burst.kind == ExplosionKind.CHAIN -> if (isFull) 10 else 4
        burst.kind == ExplosionKind.COLLAPSE -> if (isFull) 22 else 8
        else -> if (isFull) 20 else 7
      }
      for (i in 0 until pCount) {
        if (nextParticles.size >= MAX_PARTICLES) break
        val angle = (i.toFloat() / pCount) * (2f * PI.toFloat()) + (rng.nextFloat() - 0.5f) * 0.45f
        val speed = tileSizePx * (2.6f + rng.nextFloat() * 4.4f) * power
        val life = (if (isFull) 420L else 260L) + rng.nextLong(220L)
        val pColor = when (burst.kind) {
          ExplosionKind.SHIELD_HIT -> if (i % 2 == 0) cyanColor else accentColor
          ExplosionKind.COLLAPSE -> when (i % 3) {
            0 -> dangerColor
            1 -> warningColor
            else -> accentColor
          }
          else -> when (i % 3) {
            0 -> dangerColor
            1 -> warningColor
            else -> Color.White
          }
        }
        nextParticles.add(
          ActiveParticle(
            originX = cx,
            originY = cy,
            vx = cos(angle) * speed,
            vy = sin(angle) * speed - tileSizePx * 1.1f,
            size = max(3f, tileSizePx * (0.11f + rng.nextFloat() * 0.12f)),
            rotationDeg = rng.nextFloat() * 360f,
            spinDeg = (rng.nextFloat() - 0.5f) * 420f,
            startMs = burst.delayMs,
            lifeMs = life,
            color = pColor,
            isRect = i % 2 == 0,
          ),
        )
        endMs = max(endMs, burst.delayMs + life)
      }
    }

    particles = nextParticles
    rings = nextRings
    maxEndMs = endMs
    animClockMs = 0L

    val startNanos = withFrameNanos { it }
    while (true) {
      val nowNanos = withFrameNanos { it }
      val elapsedMs = (nowNanos - startNanos) / 1_000_000L
      animClockMs = elapsedMs
      if (elapsedMs >= maxEndMs) {
        particles = emptyList()
        rings = emptyList()
        break
      }
    }
  }

  if (particles.isEmpty() && rings.isEmpty()) return

  Canvas(modifier = modifier) {
    val nowMs = animClockMs

    for (ring in rings) {
      val localMs = nowMs - ring.startMs
      if (localMs < 0L || localMs > ring.lifeMs) continue
      val t = (localMs.toFloat() / ring.lifeMs).coerceIn(0f, 1f)
      val eased = 1f - (1f - t) * (1f - t) * (1f - t)
      val radius = ring.startRadius + (ring.endRadius - ring.startRadius) * eased
      val alpha = (1f - t) * (1f - t)

      if (ring.flashAlpha > 0f && t < 0.35f) {
        val fAlpha = ring.flashAlpha * (1f - t / 0.35f)
        drawCircle(
          color = ring.color.copy(alpha = fAlpha),
          radius = radius * 0.72f,
          center = Offset(ring.originX, ring.originY),
        )
      }

      drawCircle(
        color = ring.color.copy(alpha = alpha * 0.92f),
        radius = radius,
        center = Offset(ring.originX, ring.originY),
        style = Stroke(width = (ring.strokeWidth * (1f - t * 0.65f)).coerceAtLeast(1f)),
      )
    }

    val gravity = tileSizePx * 7.5f
    for (p in particles) {
      val localMs = nowMs - p.startMs
      if (localMs < 0L || localMs > p.lifeMs) continue
      val t = (localMs.toFloat() / p.lifeMs).coerceIn(0f, 1f)
      val sec = localMs / 1000f
      val drag = (1f - exp((-3.2f * sec).toDouble())).toFloat() / 3.2f
      val x = p.originX + p.vx * drag
      val y = p.originY + p.vy * drag + 0.5f * gravity * sec * sec
      val alpha = (1f - t) * (1f - t * 0.3f)
      val sz = p.size * (1f - t * 0.55f)
      val color = p.color.copy(alpha = alpha.coerceIn(0f, 1f))

      if (p.isRect) {
        rotate(degrees = p.rotationDeg + p.spinDeg * sec, pivot = Offset(x, y)) {
          drawRect(
            color = color,
            topLeft = Offset(x - sz * 0.5f, y - sz * 0.35f),
            size = Size(sz, sz * 0.7f),
          )
        }
      } else {
        drawCircle(
          color = color,
          radius = sz * 0.5f,
          center = Offset(x, y),
        )
      }
    }
  }
}
