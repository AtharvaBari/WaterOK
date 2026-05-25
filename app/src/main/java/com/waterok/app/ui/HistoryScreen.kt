package com.waterok.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waterok.app.DrinkEntry
import com.waterok.app.ReportPdf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    entries: List<DrinkEntry>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showReport by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "History",
                color = WaterTokens.Ink,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (entries.isNotEmpty()) {
                TextButton(onClick = { showReport = true }) {
                    Text("Report", color = WaterTokens.Primary, fontWeight = FontWeight.Medium)
                }
                TextButton(onClick = { showClear = true }) {
                    Text("Clear", color = WaterTokens.Muted)
                }
            }
        }

        if (entries.isEmpty()) {
            EmptyState()
        } else {
            val drank = entries.count { !it.skipped }
            val skipped = entries.size - drank

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatChip("Drank", drank.toString(), WaterTokens.Primary, Modifier.weight(1f))
                StatChip("Skipped", skipped.toString(), WaterTokens.Muted, Modifier.weight(1f))
            }

            Box(Modifier.height(16.dp))

            var lastDay: String? = null
            for (entry in entries) {
                val day = dayFormat.format(Date(entry.timestamp))
                if (day != lastDay) {
                    lastDay = day
                    Text(
                        day,
                        color = WaterTokens.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                    )
                }
                EntryRow(entry)
                Box(Modifier.height(8.dp))
            }
            Box(Modifier.height(24.dp))
        }
    }

    if (showReport) {
        ReportDialog(entries = entries, onDismiss = { showReport = false })
    }
    if (showClear) {
        ClearConfirmDialog(
            onDismiss = { showClear = false },
            onConfirm = {
                onClear()
                showClear = false
            },
        )
    }
}

@Composable
private fun ReportDialog(entries: List<DrinkEntry>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val report = remember(entries) { buildReport(entries) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val uri = runCatching { ReportPdf.build(ctx, entries) }.getOrNull()
                if (uri == null) {
                    android.widget.Toast.makeText(
                        ctx, "Couldn't build the PDF.",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                    return@TextButton
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "WaterOk hydration report")
                    putExtra(Intent.EXTRA_TEXT, "Attached: WaterOk hydration report.")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, "Share report"))
            }) {
                Text("Share PDF", color = WaterTokens.Primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = WaterTokens.Muted) }
        },
        title = { Text("Hydration report", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    report,
                    color = WaterTokens.Ink,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
        containerColor = WaterTokens.Surface,
    )
}

@Composable
private fun ClearConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val canConfirm = typed.trim().equals("clear", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = canConfirm) {
                Text(
                    "Clear",
                    color = if (canConfirm) Color(0xFFC0392B) else WaterTokens.Muted,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = WaterTokens.Muted) }
        },
        title = { Text("Clear history?", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "This permanently removes every drink and skip entry on this device. Type clear below to confirm.",
                    color = WaterTokens.Muted,
                    fontSize = 14.sp,
                )
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    singleLine = true,
                    placeholder = { Text("clear") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WaterTokens.Primary,
                        unfocusedBorderColor = WaterTokens.Outline,
                        focusedTextColor = WaterTokens.Ink,
                        unfocusedTextColor = WaterTokens.Ink,
                        cursorColor = WaterTokens.Primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        containerColor = WaterTokens.Surface,
    )
}

@Composable
private fun StatChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(WaterTokens.SurfaceAlt)
            .padding(16.dp),
    ) {
        Text(label, color = WaterTokens.Muted, fontSize = 12.sp)
        Box(Modifier.height(4.dp))
        Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun EntryRow(entry: DrinkEntry) {
    val isDrank = !entry.skipped
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WaterTokens.Surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isDrank) WaterTokens.SurfaceAlt else Color(0xFFF1E5D8)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (isDrank) "💧" else "⏭", fontSize = 18.sp)
        }
        Box(Modifier.size(width = 12.dp, height = 0.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (isDrank) "Drank water" else "Skipped",
                color = WaterTokens.Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                timeFormat.format(Date(entry.timestamp)),
                color = WaterTokens.Muted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🌊", fontSize = 48.sp)
        Box(Modifier.height(12.dp))
        Text(
            "No drinks logged yet",
            color = WaterTokens.Ink,
            fontWeight = FontWeight.Medium,
        )
        Box(Modifier.height(4.dp))
        Text(
            "Your hydration history will appear here.",
            color = WaterTokens.Muted,
            fontSize = 13.sp,
        )
    }
}

private val dayFormat = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
private val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
private val reportDayFormat = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault())
private val reportTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

private fun buildReport(entries: List<DrinkEntry>): String {
    if (entries.isEmpty()) return "No hydration data yet."

    val sorted = entries.sortedBy { it.timestamp }
    val drank = sorted.filter { !it.skipped }
    val skipped = sorted.filter { it.skipped }

    val byDay = sorted.groupBy { reportDayFormat.format(Date(it.timestamp)) }
    val daysTracked = byDay.size
    val drankPerDay = if (daysTracked > 0) drank.size.toDouble() / daysTracked else 0.0

    val gaps = drank.zipWithNext { a, b -> b.timestamp - a.timestamp }
    val avgGapMin = if (gaps.isNotEmpty()) gaps.average() / 60_000 else 0.0
    val longestGapMin = (gaps.maxOrNull() ?: 0L) / 60_000

    val firstAt = sorted.first().timestamp
    val lastAt = sorted.last().timestamp

    return buildString {
        appendLine("WaterOk hydration report")
        appendLine("Generated ${reportDayFormat.format(Date())} ${reportTimeFormat.format(Date())}")
        appendLine("─────────────────────────")
        appendLine()
        appendLine("Summary")
        appendLine("  Entries logged   : ${sorted.size}")
        appendLine("  Drinks completed : ${drank.size}")
        appendLine("  Skipped          : ${skipped.size}")
        appendLine("  Days tracked     : $daysTracked")
        appendLine("  Avg drinks / day : ${"%.1f".format(drankPerDay)}")
        if (drank.size >= 2) {
            appendLine("  Avg gap (drinks) : ${"%.1f".format(avgGapMin)} min")
            appendLine("  Longest gap      : $longestGapMin min")
        }
        appendLine("  First entry      : ${reportDayFormat.format(Date(firstAt))} ${reportTimeFormat.format(Date(firstAt))}")
        appendLine("  Last entry       : ${reportDayFormat.format(Date(lastAt))} ${reportTimeFormat.format(Date(lastAt))}")
        appendLine()
        appendLine("By day")
        for ((day, dayEntries) in byDay) {
            val d = dayEntries.count { !it.skipped }
            val s = dayEntries.size - d
            appendLine("  $day — ${d} drinks, $s skipped")
            for (e in dayEntries) {
                val mark = if (e.skipped) "skip" else "drank"
                appendLine("    ${reportTimeFormat.format(Date(e.timestamp))}  $mark")
            }
        }
    }
}
