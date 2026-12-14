package com.example.mazdamfd

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * "OBD DIAGNOSTIC": scans the car's trouble codes (stored, pending, permanent), shows what each
 * means, and can clear them. Same look and size as the gauge page. Tap a code to look it up online.
 */
@Composable
fun DiagScreen(vm: MfdViewModel, onBack: () -> Unit) {
    val font = rememberMfdFont()
    val ctx = LocalContext.current
    val diag by vm.diag.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().background(Bg).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("OBD DIAGNOSTIC", color = Ink, fontSize = 20.sp, fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold, fontFamily = font, modifier = Modifier.weight(1f))
            val mil = diag.milOn
            Text(
                when (mil) { true -> "CHECK ENGINE: ON"; false -> "CHECK ENGINE: OFF"; null -> "CHECK ENGINE: --" },
                color = if (mil == true) Red else Schemes.current.muted,
                fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = font,
                modifier = Modifier.padding(end = 12.dp),
            )
            MfdButton("BACK", onBack)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MfdButton(if (diag.busy) "SCANNING..." else "SCAN CODES") { vm.scanCodes() }
            MfdButton("CLEAR CODES") { if (!diag.busy) confirmClear = true }
            Text(diag.message ?: "Ignition on, then tap SCAN CODES", color = Red, fontSize = 12.sp, fontFamily = font,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth().border(2.dp, Line)) {
            if (diag.codes.isEmpty()) {
                Text(
                    when {
                        diag.busy -> "Reading codes from the car..."
                        diag.scanned -> "NO TROUBLE CODES"
                        else -> "No scan yet"
                    },
                    color = if (diag.scanned && !diag.busy) Ink else Schemes.current.muted,
                    fontSize = 18.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontFamily = font,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(diag.codes) { dtc ->
                        Row(
                            Modifier.fillMaxWidth().height(46.dp).border(1.dp, Line)
                                .clickable {
                                    val q = Uri.encode("${dtc.code} Mazda 6 ${dtc.meaning}")
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dtc.code, color = Ink, fontSize = 22.sp, fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Bold, fontFamily = font, modifier = Modifier.width(92.dp))
                            Box(
                                Modifier.width(84.dp).border(1.dp, if (dtc.kind == DtcKind.STORED) Red else Schemes.current.muted)
                                    .padding(vertical = 3.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(dtc.kind.label, color = if (dtc.kind == DtcKind.STORED) Red else Schemes.current.muted,
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(dtc.meaning, color = Ink, fontSize = 14.sp, fontFamily = font, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp))
                            Text("›", color = Schemes.current.muted, fontSize = 22.sp)
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        Dialog(onDismissRequest = { confirmClear = false }) {
            Column(Modifier.background(Bg).padding(16.dp)) {
                Text("Clear all trouble codes?", color = Ink, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "This turns off the check engine light and resets the emission readiness monitors. " +
                        "Clear only after the fault is fixed. Engine off, ignition on.",
                    color = Color.LightGray, fontSize = 13.sp,
                )
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.End) {
                    Text("CANCEL", color = Ink, fontSize = 14.sp,
                        modifier = Modifier.clickable { confirmClear = false }.padding(12.dp))
                    Text("CLEAR", color = Red, fontSize = 14.sp,
                        modifier = Modifier.clickable { confirmClear = false; vm.clearCodes() }.padding(12.dp))
                }
            }
        }
    }
}
