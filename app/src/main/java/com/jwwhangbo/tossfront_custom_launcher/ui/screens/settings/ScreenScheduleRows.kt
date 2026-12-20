package com.jwwhangbo.tossfront_custom_launcher.ui.screens.settings

import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.jwwhangbo.tossfront_custom_launcher.R
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsListRow
import com.jwwhangbo.tossfront_custom_launcher.ui.components.TdsSwitch
import com.jwwhangbo.tossfront_custom_launcher.ui.model.ScreenSchedule
import com.jwwhangbo.tossfront_custom_launcher.ui.theme.TdsTheme
import java.time.LocalTime

@Composable
internal fun ScreenScheduleRows(schedule: ScreenSchedule, onChange: (ScreenSchedule) -> Unit) {
    val title = stringResource(R.string.settings_schedule)
    TdsListRow(
        title = title,
        subtitle = stringResource(R.string.settings_schedule_hint),
        showTopDivider = true,
        trailing = {
            TdsSwitch(
                checked = schedule.enabled,
                onCheckedChange = { onChange(schedule.copy(enabled = it)) },
                modifier = Modifier.semantics { contentDescription = title },
            )
        },
    )
    if (!schedule.enabled) return

    ScheduleTimeRow(stringResource(R.string.settings_schedule_start), schedule.start) {
        onChange(schedule.copy(start = it))
    }
    val endLabel = when {
        schedule.start == schedule.end -> stringResource(R.string.settings_schedule_all_day)
        schedule.start > schedule.end -> stringResource(R.string.settings_schedule_next_day, schedule.end.toString())
        else -> schedule.end.toString()
    }
    ScheduleTimeRow(stringResource(R.string.settings_schedule_end), schedule.end, endLabel) {
        onChange(schedule.copy(end = it))
    }

    val context = LocalContext.current
    val alarms = remember(context) { context.getSystemService(AlarmManager::class.java) }
    var exact by remember { mutableStateOf(false) }
    LifecycleResumeEffect(alarms) {
        exact = alarms?.canScheduleExactAlarms() == true
        onPauseOrDispose {}
    }
    if (!exact) {
        TdsListRow(
            title = stringResource(R.string.settings_schedule_permission),
            subtitle = stringResource(R.string.settings_schedule_delay),
            showTopDivider = true,
            trailing = { Text(stringResource(R.string.settings_external_arrow)) },
            onClick = {
                val intent = Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    "package:${context.packageName}".toUri(),
                )
                runCatching { context.startActivity(intent) }
                    .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
            },
        )
    }
}

@Composable
private fun ScheduleTimeRow(
    title: String,
    time: LocalTime,
    label: String = time.toString(),
    onSelected: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    TdsListRow(
        title = title,
        showTopDivider = true,
        trailing = { Text(label, style = TdsTheme.typography.t6, color = TdsTheme.colors.brand) },
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onSelected(LocalTime.of(hour, minute)) },
                time.hour, time.minute, true,
            ).show()
        },
    )
}
