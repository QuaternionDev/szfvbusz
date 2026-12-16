package hu.szfvbus.ui.common

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import hu.szfvbus.data.ColorTheme
import hu.szfvbus.ui.theme.LocalColorTheme
import hu.szfvbus.util.tr

/** Igaz, ha most a karácsonyi téma látszik. */
val isChristmasTheme: Boolean
    @Composable @ReadOnlyComposable get() = LocalColorTheme.current == ColorTheme.CHRISTMAS

private val HatRed = Color(0xFFD32F2F)
private val HatShade = Color(0xFFB71C1C).copy(alpha = 0.45f)
private val Fur = Color.White
private val FurEdge = Color(0xFFD0D0D0)

/**
 * Mikulássapka, a karácsonyi témában a keresősáv sarkára ültetve. Rákoppintva jókívánság ugrik fel
 * (kis meglepetés). Az alak egy 40 × 36 egységes rácson készült, és a megadott méretre nagyítódik.
 */
@Composable
fun SantaHat(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Canvas(
        modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            Toast.makeText(context, tr("Ho-ho-ho! Boldog karácsonyt! 🎅", "Ho-ho-ho! Merry Christmas! 🎅"), Toast.LENGTH_SHORT).show()
        },
    ) {
        val u = size.width / 40f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)

        // A sapka teste: balra felfut, a csúcsa jobbra lekonyul.
        val cap = Path().apply {
            moveTo(5 * u, 29 * u)
            quadraticTo(7 * u, 6 * u, 22 * u, 3 * u)
            quadraticTo(35 * u, 1 * u, 37 * u, 19 * u)
            quadraticTo(33 * u, 13 * u, 28 * u, 15 * u)
            quadraticTo(30 * u, 22 * u, 32 * u, 28 * u)
            close()
        }
        drawPath(cap, HatRed)
        // Árnyék a bal oldalán, hogy térbelinek hasson.
        val shade = Path().apply {
            moveTo(5 * u, 29 * u)
            quadraticTo(7 * u, 6 * u, 22 * u, 3 * u)
            quadraticTo(16 * u, 9 * u, 15 * u, 28 * u)
            close()
        }
        drawPath(shade, HatShade)

        // Szőrmeszegély és bojt, vékony szürke kontúrral, hogy világos háttéren is kirajzolódjon.
        val brimTopLeft = p(2f, 26f)
        val brimSize = Size(33 * u, 7.5f * u)
        val radius = CornerRadius(3.75f * u)
        val edge = Stroke(width = 0.6f * u)
        drawRoundRect(Fur, brimTopLeft, brimSize, radius)
        drawRoundRect(FurEdge, brimTopLeft, brimSize, radius, style = edge)
        drawCircle(Fur, 4.2f * u, p(37f, 20f))
        drawCircle(FurEdge, 4.2f * u, p(37f, 20f), style = edge)
    }
}
