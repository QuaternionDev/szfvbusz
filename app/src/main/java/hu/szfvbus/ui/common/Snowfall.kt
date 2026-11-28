package hu.szfvbus.ui.common

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlin.math.sin
import kotlin.random.Random

/** Egy hópehely; a helyzetek és a sebesség a képernyő méretéhez viszonyítva. */
private class Flake(
    val x: Float,
    val startY: Float,
    /** Képernyőmagasság másodpercenként. */
    val speed: Float,
    /** Sugár dp-ben. */
    val radius: Float,
    /** Oldalirányú lengés dp-ben. */
    val sway: Float,
    val swayRate: Float,
    val phase: Float,
    val alpha: Float,
)

private const val FLAKE_COUNT = 70

/** A pelyhek alatti halvány árnyék, hogy világos térképen is látsszanak. */
private val FlakeShadow = Color(0x33000000)

private fun randomFlakes(random: Random) = List(FLAKE_COUNT) {
    Flake(
        x = random.nextFloat(),
        startY = -0.02f - random.nextFloat() * 0.6f,
        speed = 0.3f + random.nextFloat() * 0.25f,
        radius = 1.5f + random.nextFloat() * 2.5f,
        sway = 6f + random.nextFloat() * 14f,
        swayRate = 1.5f + random.nextFloat() * 2f,
        phase = random.nextFloat() * 6.28f,
        alpha = 0.7f + random.nextFloat() * 0.3f,
    )
}

/**
 * Néhány másodperces hóesés a teljes képernyőn. Minden új [trigger] értékre (0 fölött) újraindul, és
 * amikor az utolsó pehely is kiesett a képernyőből, eltűnik. Érintést nem kezel, így semmit sem takar
 * el. Ha a rendszerben ki vannak kapcsolva az animációk, nem esik.
 */
@Composable
fun Snowfall(trigger: Int) {
    if (trigger <= 0) return
    val context = LocalContext.current
    val animationsOn = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    if (!animationsOn) return

    val flakes = remember(trigger) { randomFlakes(Random(System.nanoTime())) }
    // Amikor a leglassabb, legmagasabbról induló pehely is kiért a képernyő aljáról.
    val endSec = remember(flakes) { flakes.maxOf { (1.05f - it.startY) / it.speed } }
    var elapsed by remember(trigger) { mutableFloatStateOf(0f) }
    var running by remember(trigger) { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        val start = withFrameNanos { it }
        while (elapsed < endSec) {
            elapsed = withFrameNanos { (it - start) / 1_000_000_000f }
        }
        running = false
    }
    if (!running) return

    Canvas(Modifier.fillMaxSize()) {
        // Az időt csak a rajzolás olvassa, így képkockánként nem fut újra az egész felület.
        val t = elapsed
        val px = density
        flakes.forEach { f ->
            val y = (f.startY + f.speed * t) * size.height
            val r = f.radius * px
            if (y < -r || y > size.height + r) return@forEach
            val x = f.x * size.width + sin(f.phase + t * f.swayRate) * f.sway * px
            drawCircle(FlakeShadow, r + 0.8f * px, Offset(x, y + 0.6f * px))
            drawCircle(Color.White.copy(alpha = f.alpha), r, Offset(x, y))
        }
    }
}
