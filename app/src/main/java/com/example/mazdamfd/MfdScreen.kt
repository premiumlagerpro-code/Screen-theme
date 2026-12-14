package com.example.mazdamfd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Accent for bars and highlights, from the active color scheme (name kept from the red version). */
internal val Red: Color get() = Schemes.current.accent
internal val Line: Color get() = Schemes.current.line
internal val Ink: Color get() = Schemes.current.ink
internal val Bg: Color get() = Schemes.current.bg

/** Loads assets/fonts/supermolot.ttf (or .otf). Falls back to the system sans font if the file is missing. */
@Composable
internal fun rememberMfdFont(): FontFamily {
    val ctx = LocalContext.current
    return remember {
        for (name in listOf("fonts/supermolot.ttf", "fonts/supermolot.otf")) {
            try {
                return@remember FontFamily(android.graphics.Typeface.createFromAsset(ctx.assets, name))
            } catch (_: Exception) {}
        }
        FontFamily.SansSerif
    }
}

@Composable
fun MfdScreen(
    state: MfdState,
    onDisp: () -> Unit,
    onReturn: () -> Unit,
    onMenu: () -> Unit,
    onCustomize: () -> Unit,
    onDiag: () -> Unit,
    onMode: () -> Unit,
) {
    val font = rememberMfdFont()
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Rows keep the size they have with MAX_GAUGES gauges; fewer gauges stack at the top, blank space below.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowHeight = (maxHeight - 3.dp * (MAX_GAUGES - 1)) / MAX_GAUGES
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val visible = Gauges.all.filter { it.label !in state.hidden }.take(MAX_GAUGES)
                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("NO GAUGES SELECTED", color = Red, fontSize = 18.sp, fontFamily = font)
                    }
                }
                for (g in visible) {
                    GaugeRow(g, state.values[g.label], state.fahrenheit, font, Modifier.height(rowHeight))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MfdButton(if (state.demo) "DEMO ON" else "DEMO", onDisp)
            MfdButton("DISCONNECT", onReturn)
            MfdButton("CONNECT", onMenu)
            MfdButton("CUSTOMIZE", onCustomize)
            MfdButton("OBD DIAG", onDiag)
            MfdButton(if (state.fahrenheit) "°F" else "°C", onMode)
            Text(
                state.status,
                color = Red,
                fontSize = 12.sp,
                fontFamily = font,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
internal fun MfdButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(Schemes.current.chipBg)
            .border(1.dp, Schemes.current.chipLine, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Schemes.current.chipFg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GaugeRow(g: GaugeDef, value: Float?, fahrenheit: Boolean, font: FontFamily, modifier: Modifier) {
    val isTemp = g.unit == "°C"
    val shown = value?.let { if (isTemp && fahrenheit) it * 9f / 5f + 32f else it }
    val unit = if (isTemp && fahrenheit) "°F" else g.unit
    val min = if (isTemp && fahrenheit) g.min * 9f / 5f + 32f else g.min
    val max = if (isTemp && fahrenheit) g.max * 9f / 5f + 32f else g.max
    val frac = shown?.let { ((it - min) / (max - min)).coerceIn(0f, 1f) } ?: 0f

    Row(modifier.fillMaxWidth()) {
        // label cell
        Cell(Modifier.weight(0.215f)) {
            Text(
                g.label,
                color = Ink,
                fontSize = 17.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontFamily = font,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Spacer(Modifier.width(3.dp))
        // icon cell
        Cell(Modifier.weight(0.085f)) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) { drawIcon(g.icon) }
        }
        Spacer(Modifier.width(3.dp))
        // bar cell
        Box(
            Modifier
                .weight(0.43f)
                .fillMaxHeight()
                .background(Bg)
                .border(2.dp, Line),
        ) {
            Canvas(Modifier.fillMaxSize().padding(3.dp)) {
                if (shown != null) {
                    drawRect(Red, size = Size(size.width * frac, size.height))
                }
            }
        }
        Spacer(Modifier.width(3.dp))
        // value cell
        Cell(Modifier.weight(0.27f)) {
            val text = buildAnnotatedString {
                withStyle(SpanStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(if (shown == null) "---" else "%.${g.decimals}f".format(shown))
                }
                withStyle(
                    SpanStyle(
                        fontSize = if (unit.length > 2) 11.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        baselineShift = if (unit.length > 2) BaselineShift.Superscript else BaselineShift.None,
                    ),
                ) { append(if (unit.length > 2) unit else " $unit") }
            }
            Text(
                text,
                color = Ink,
                fontFamily = font,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        }
    }
}

@Composable
private fun Cell(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .background(Bg)
            .border(2.dp, Line),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}

/**
 * White dashboard-style pictograms, one per gauge, drawn from SVG path data on a 100 x 100 grid
 * (same paths as the HTML preview). Battery, speedometer, rotation arrow (rpm), oil can, coolant
 * thermometer over water, accelerator pedal, thermometer with air flow (intake).
 */
private class IconPart(val fill: Boolean, val d: String)

private val iconParts: Map<GaugeIcon, List<IconPart>> = mapOf(
    GaugeIcon.VOLTAGE to listOf(
        IconPart(fill = false, d = "M12 32 H88 V82 H12 Z"),
        IconPart(fill = true, d = "M22 20 H38 V32 H22 Z"),
        IconPart(fill = true, d = "M62 20 H78 V32 H62 Z"),
        IconPart(fill = false, d = "M23 57 H41 M32 48 V66"),
        IconPart(fill = false, d = "M59 57 H77"),
    ),
    GaugeIcon.SPEED to listOf(
        IconPart(fill = false, d = "M16 78 A38 38 0 1 1 84 78"),
        IconPart(fill = false, d = "M50 22 V31 M22 52 L30 55 M78 52 L70 55 M30 34 L36 40 M70 34 L64 40"),
        IconPart(fill = false, d = "M50 60 L70 40"),
        IconPart(fill = true, d = "M43 60 a7 7 0 1 0 14 0 a7 7 0 1 0 -14 0"),
    ),
    GaugeIcon.RPM to listOf(
        IconPart(fill = false, d = "M82 54 A32 32 0 1 1 70 26"),
        IconPart(fill = true, d = "M60 12 L80 24 L62 36 Z"),
        IconPart(fill = true, d = "M40 54 a10 10 0 1 0 20 0 a10 10 0 1 0 -20 0"),
        IconPart(fill = false, d = "M50 54 L50 30"),
    ),
    GaugeIcon.OIL_TEMP to listOf(
        IconPart(fill = false, d = "M22 44 H60 L84 32 L88 37 L68 60 H22 Z"),
        IconPart(fill = false, d = "M34 44 V36 H48 V44"),
        IconPart(fill = false, d = "M22 48 L10 42 V56 L22 60"),
        IconPart(fill = true, d = "M90 46 Q95 54 90 58 Q85 54 90 46 Z"),
        IconPart(fill = false, d = "M16 78 Q24 71 32 78 T48 78 T64 78 T80 78"),
    ),
    GaugeIcon.WATER_TEMP to listOf(
        IconPart(fill = false, d = "M50 12 V56"),
        IconPart(fill = true, d = "M40 63 a10 10 0 1 0 20 0 a10 10 0 1 0 -20 0"),
        IconPart(fill = false, d = "M50 22 H62 M50 32 H58 M50 42 H62"),
        IconPart(fill = false, d = "M12 82 Q21 75 30 82 T48 82 T66 82 T84 82"),
        IconPart(fill = false, d = "M12 94 Q21 87 30 94 T48 94 T66 94 T84 94"),
    ),
    GaugeIcon.ACCEL to listOf(
        IconPart(fill = false, d = "M36 14 L68 19 L60 76 L28 71 Z"),
        IconPart(fill = false, d = "M38 30 L63 34 M36 43 L61 47 M34 56 L59 60"),
        IconPart(fill = false, d = "M44 74 L40 88 M20 90 H74"),
    ),
    GaugeIcon.INTAKE_TEMP to listOf(
        IconPart(fill = false, d = "M24 14 V58"),
        IconPart(fill = true, d = "M14 66 a10 10 0 1 0 20 0 a10 10 0 1 0 -20 0"),
        IconPart(fill = false, d = "M24 24 H32 M24 36 H30 M24 48 H32"),
        IconPart(fill = false, d = "M44 32 H76 A8 8 0 1 0 68 24"),
        IconPart(fill = false, d = "M44 50 H88"),
        IconPart(fill = false, d = "M44 68 H74 A8 8 0 1 1 66 76"),
    ),
)

private val iconPaths: Map<GaugeIcon, List<Pair<Boolean, Path>>> by lazy {
    iconParts.mapValues { (_, parts) -> parts.map { it.fill to PathParser().parsePathString(it.d).toPath() } }
}

private fun DrawScope.drawIcon(icon: GaugeIcon) {
    val m = minOf(size.width, size.height)
    val left = (size.width - m) / 2f
    val top = (size.height - m) / 2f
    withTransform({
        translate(left, top)
        scale(m / 100f, m / 100f, pivot = Offset.Zero)
    }) {
        for ((fill, path) in iconPaths[icon].orEmpty()) {
            if (fill) drawPath(path, Ink)
            else drawPath(path, Ink, style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
