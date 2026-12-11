package com.example.mazdamfd

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** "Customize Gauges": one row per gauge with a checkbox. Ticked = shown on the main screen. */
@Composable
fun CustomizeScreen(
    hidden: Set<String>,
    onToggle: (label: String, visible: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val font = rememberMfdFont()
    var message by remember { mutableStateOf<String?>(null) }
    val tickedCount = Gauges.all.count { it.label !in hidden }

    message?.let { text ->
        // same look as the adapter picker that opens from CONNECT
        Dialog(onDismissRequest = { message = null }) {
            Column(Modifier.background(Color(0xFF1A1A1A)).padding(16.dp)) {
                Text(text, color = Color.White, fontSize = 16.sp)
                Text(
                    "OK",
                    color = Red,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { message = null }
                        .padding(top = 16.dp, bottom = 4.dp),
                )
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "CUSTOMIZE GAUGES",
                color = Ink,
                fontSize = 20.sp,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
                fontFamily = font,
                modifier = Modifier.weight(1f),
            )
            MfdButton("BACK", onBack)
        }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (g in Gauges.all) {
                val checked = g.label !in hidden
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(2.dp, Line)
                        .clickable {
                            if (checked && tickedCount <= 1) {
                                message = "You need to have at least one gauge ticked on"
                            } else if (!checked && tickedCount >= MAX_GAUGES) {
                                message = "You cannot pick more than $MAX_GAUGES gauges. If you wish to tick on this particular gauge, you need to tick off other gauge"
                            } else {
                                onToggle(g.label, !checked)
                            }
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        g.label,
                        color = Ink,
                        fontSize = 17.sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Bold,
                        fontFamily = font,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(if (checked) Red else Color.Black)
                            .border(2.dp, Line),
                    ) {
                        if (checked) {
                            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                                val w = size.width
                                val h = size.height
                                drawLine(Ink, Offset(w * 0.1f, h * 0.55f), Offset(w * 0.4f, h * 0.85f), 4f, StrokeCap.Round)
                                drawLine(Ink, Offset(w * 0.4f, h * 0.85f), Offset(w * 0.92f, h * 0.15f), 4f, StrokeCap.Round)
                            }
                        }
                    }
                }
            }
        }
    }
}
