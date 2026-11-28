package hu.szfvbus.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.szfvbus.BuildConfig

/** Igaz a fejlesztői (debug) buildben; ilyenkor az alkalmazás több helyen is jelzi ezt. */
val isDebugBuild: Boolean get() = BuildConfig.DEBUG

/** A debug jelölések színe. */
val DebugRed = Color(0xFFD32F2F)

/**
 * Ferde „DEBUG” szalag a képernyő jobb felső sarkában, minden oldal fölött. Nem kezel érintést,
 * így az alatta lévő gombok ugyanúgy működnek. Kiadott buildben nem rajzol semmit.
 */
@Composable
fun DebugRibbon() {
    if (!isDebugBuild) return
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
        Canvas(Modifier.size(72.dp).clipToBounds()) {
            // A szalag közepe a sarokból induló átlón van; 45 fokkal elforgatva levágja a sarkot.
            val inset = 22.dp.toPx()
            val center = Offset(size.width - inset, inset)
            val bandHeight = 15.dp.toPx()
            rotate(45f, pivot = center) {
                drawRect(
                    color = DebugRed.copy(alpha = 0.9f),
                    topLeft = Offset(center.x - size.width, center.y - bandHeight / 2),
                    size = Size(size.width * 2, bandHeight),
                )
                val text = measurer.measure("DEBUG", style)
                drawText(
                    text,
                    topLeft = Offset(center.x - text.size.width / 2f, center.y - text.size.height / 2f),
                )
            }
        }
    }
}

/** Kis piros „DEBUG” címke, például a keresősávba vagy a Névjegybe. Kiadott buildben üres. */
@Composable
fun DebugBadge(modifier: Modifier = Modifier) {
    if (!isDebugBuild) return
    Surface(color = DebugRed, contentColor = Color.White, shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(
            "DEBUG",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
