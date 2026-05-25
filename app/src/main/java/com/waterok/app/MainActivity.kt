package com.waterok.app

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waterok.app.ui.HistoryScreen
import com.waterok.app.ui.WaterOkTheme
import com.waterok.app.ui.WaterTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WaterOkTheme { App() } }
    }
}

private enum class Tab { Home, History }

@Composable
private fun App() {
    var tab by remember { mutableStateOf(Tab.Home) }

    Scaffold(
        containerColor = WaterTokens.Background,
        bottomBar = {
            NavigationBar(
                containerColor = WaterTokens.Surface,
                tonalElevation = 0.dp,
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = WaterTokens.Primary,
                    selectedTextColor = WaterTokens.Primary,
                    indicatorColor = WaterTokens.SurfaceAlt,
                    unselectedIconColor = WaterTokens.Muted,
                    unselectedTextColor = WaterTokens.Muted,
                )
                NavigationBarItem(
                    selected = tab == Tab.Home,
                    onClick = { tab = Tab.Home },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    label = { Text("Home") },
                    colors = itemColors,
                )
                NavigationBarItem(
                    selected = tab == Tab.History,
                    onClick = { tab = Tab.History },
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.DateRange,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    label = { Text("History") },
                    colors = itemColors,
                )
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                Tab.Home -> Home()
                Tab.History -> HistoryTab()
            }
        }
    }
}

@Composable
private fun HistoryTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val entries by Prefs.history(ctx).collectAsState(initial = emptyList())
    HistoryScreen(
        entries = entries,
        onClear = { scope.launch { Prefs.clearHistory(ctx) } },
        modifier = Modifier.statusBarsPadding(),
    )
}

@Composable
private fun Home() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val interval by Prefs.intervalMs(ctx).collectAsState(initial = Prefs.DEFAULT_INTERVAL_MS)
    val enabled by Prefs.enabled(ctx).collectAsState(initial = false)
    val lastDrink by Prefs.lastDrinkAt(ctx).collectAsState(initial = 0L)

    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var notifOk by remember { mutableStateOf(hasNotificationPermission(ctx)) }
    var alarmOk by remember { mutableStateOf(hasExactAlarmPermission(ctx)) }

    val notifLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notifOk = it }

    LaunchedEffect(Unit) {
        while (true) {
            overlayOk = Settings.canDrawOverlays(ctx)
            notifOk = hasNotificationPermission(ctx)
            alarmOk = hasExactAlarmPermission(ctx)
            delay(1500)
        }
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val sleepOn by Prefs.sleepEnabled(ctx).collectAsState(initial = false)
    val sleepStart by Prefs.sleepStartMin(ctx).collectAsState(initial = Prefs.DEFAULT_SLEEP_START_MIN)
    val sleepEnd by Prefs.sleepEndMin(ctx).collectAsState(initial = Prefs.DEFAULT_SLEEP_END_MIN)
    val asleep = sleepOn && SleepWindow.isInside(now, sleepStart, sleepEnd)

    val nextDueAt = if (lastDrink > 0) lastDrink + interval else now + interval
    val effectiveDue = if (asleep) SleepWindow.nextWakeAfter(now, sleepEnd) else nextDueAt
    val remaining = (effectiveDue - now).coerceAtLeast(0)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ok),
                contentDescription = null,
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Box(Modifier.size(width = 10.dp, height = 0.dp))
            Text(
                "WaterOk",
                color = WaterTokens.Ink,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Card {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    when {
                        !enabled -> "Hydration guard is off"
                        asleep -> "Sleeping — wakes in"
                        else -> "Next drink in"
                    },
                    color = WaterTokens.Muted,
                    fontSize = 13.sp,
                )
                Box(Modifier.height(6.dp))
                Text(
                    if (enabled) formatRemaining(remaining) else "—",
                    color = WaterTokens.Ink,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Light,
                )
            }
        }

        IntervalCard(
            currentMs = interval,
            onPick = { ms ->
                scope.launch {
                    Prefs.setInterval(ctx, ms)
                    TimerNotifier.refreshSuspending(ctx)
                }
            },
        )

        SleepCard(
            enabled = sleepOn,
            startMin = sleepStart,
            endMin = sleepEnd,
            onToggle = { v ->
                scope.launch {
                    Prefs.setSleepEnabled(ctx, v)
                    TimerNotifier.refreshSuspending(ctx)
                }
            },
            onPickStart = { v ->
                scope.launch {
                    Prefs.setSleepStart(ctx, v)
                    TimerNotifier.refreshSuspending(ctx)
                }
            },
            onPickEnd = { v ->
                scope.launch {
                    Prefs.setSleepEnd(ctx, v)
                    TimerNotifier.refreshSuspending(ctx)
                }
            },
        )

        PermissionsCard(
            overlayOk = overlayOk,
            notifOk = notifOk,
            alarmOk = alarmOk,
            onFixOverlay = { ctx.openOverlaySettings() },
            onFixNotif = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onFixAlarm = { ctx.openExactAlarmSettings() },
        )

        val ready = overlayOk && notifOk && alarmOk
        Button(
            onClick = {
                scope.launch {
                    if (enabled) {
                        Prefs.setEnabled(ctx, false)
                        AlarmScheduler.cancel(ctx)
                        ctx.startService(Intent(ctx, LockService::class.java).apply {
                            action = LockService.ACTION_STOP
                        })
                        TimerNotifier.cancel(ctx)
                    } else {
                        Prefs.setEnabled(ctx, true)
                        Prefs.resetTimer(ctx)
                        AlarmScheduler.scheduleNext(ctx, interval)
                        TimerNotifier.refreshSuspending(ctx)
                    }
                }
            },
            enabled = ready || enabled,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (enabled) WaterTokens.SurfaceAlt else WaterTokens.Primary,
                contentColor = if (enabled) WaterTokens.PrimaryDark else Color.White,
                disabledContainerColor = WaterTokens.Outline,
                disabledContentColor = WaterTokens.Muted,
            ),
        ) {
            Text(
                if (enabled) "Stop hydration guard" else "Start hydration guard",
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
        }

        TextButton(
            onClick = {
                val i = Intent(ctx, LockService::class.java).apply {
                    action = LockService.ACTION_LOCK
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i)
                else ctx.startService(i)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = overlayOk,
        ) {
            Text("Test lock now", color = WaterTokens.Muted)
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(WaterTokens.Surface),
    ) { content() }
}

@Composable
private fun PermissionsCard(
    overlayOk: Boolean,
    notifOk: Boolean,
    alarmOk: Boolean,
    onFixOverlay: () -> Unit,
    onFixNotif: () -> Unit,
    onFixAlarm: () -> Unit,
) {
    Card {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Permissions", color = WaterTokens.Ink, fontWeight = FontWeight.Medium)
            PermissionRow("Display over other apps", overlayOk, onFixOverlay)
            PermissionRow("Post notifications", notifOk, onFixNotif)
            PermissionRow("Schedule exact alarms", alarmOk, onFixAlarm)
        }
    }
}

@Composable
private fun PermissionRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ok) WaterTokens.Primary else WaterTokens.Outline,
        )
        Box(Modifier.size(width = 12.dp, height = 0.dp))
        Text(label, color = WaterTokens.Ink, modifier = Modifier.weight(1f))
        if (!ok) {
            OutlinedButton(
                onClick = onFix,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            ) { Text("Grant", color = WaterTokens.PrimaryDark) }
        }
    }
}

private fun formatRemaining(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private fun humanInterval(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m"
        else -> "%.1fh".format(s / 3600.0)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervalCard(currentMs: Long, onPick: (Long) -> Unit) {
    Card {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Reminder interval", color = WaterTokens.Ink, fontWeight = FontWeight.Medium)
                Text(
                    humanInterval(currentMs),
                    color = WaterTokens.Primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                for (mins in Prefs.INTERVAL_PRESETS_MIN) {
                    val ms = mins * 60_000L
                    IntervalChip(
                        label = chipLabel(mins),
                        selected = currentMs == ms,
                        onClick = { onPick(ms) },
                    )
                }
            }
        }
    }
}

@Composable
private fun IntervalChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) WaterTokens.Primary else WaterTokens.SurfaceAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            color = if (selected) Color.White else WaterTokens.PrimaryDark,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
        )
    }
}

private fun chipLabel(mins: Int): String = when {
    mins < 60 -> "${mins}min"
    mins % 60 == 0 -> "${mins / 60}hr"
    else -> "%.1fhr".format(mins / 60.0)
}

@Composable
private fun SleepCard(
    enabled: Boolean,
    startMin: Int,
    endMin: Int,
    onToggle: (Boolean) -> Unit,
    onPickStart: (Int) -> Unit,
    onPickEnd: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    Card {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Sleep window", color = WaterTokens.Ink, fontWeight = FontWeight.Medium)
                    Text(
                        "Pauses reminders while you sleep.",
                        color = WaterTokens.Muted,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = WaterTokens.Primary,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = WaterTokens.Outline,
                        uncheckedBorderColor = WaterTokens.Outline,
                    ),
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TimeSlot(
                    label = "Sleep starts",
                    minutes = startMin,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    onClick = { pickTime(ctx, startMin, onPickStart) },
                )
                TimeSlot(
                    label = "Sleep ends",
                    minutes = endMin,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                    onClick = { pickTime(ctx, endMin, onPickEnd) },
                )
            }
        }
    }
}

@Composable
private fun TimeSlot(
    label: String,
    minutes: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(WaterTokens.SurfaceAlt)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(label, color = WaterTokens.Muted, fontSize = 12.sp)
        Box(Modifier.height(2.dp))
        Text(
            formatMinutesOfDay(minutes),
            color = if (enabled) WaterTokens.Ink else WaterTokens.Muted,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun pickTime(ctx: Context, currentMinutes: Int, onPicked: (Int) -> Unit) {
    val h = currentMinutes / 60
    val m = currentMinutes % 60
    android.app.TimePickerDialog(
        ctx,
        { _, hh, mm -> onPicked(hh * 60 + mm) },
        h, m, false,
    ).show()
}

private fun formatMinutesOfDay(min: Int): String {
    val h24 = (min / 60) % 24
    val mm = min % 60
    val h12 = ((h24 + 11) % 12) + 1
    val ampm = if (h24 < 12) "AM" else "PM"
    return "%d:%02d %s".format(h12, mm, ampm)
}

private fun hasNotificationPermission(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) true
    else androidx.core.content.ContextCompat.checkSelfPermission(
        ctx, Manifest.permission.POST_NOTIFICATIONS
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED

private fun hasExactAlarmPermission(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    return am.canScheduleExactAlarms()
}

private fun Context.openOverlaySettings() {
    val i = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:$packageName"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(i)
}

private fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val i = Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.parse("package:$packageName"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(i)
}
