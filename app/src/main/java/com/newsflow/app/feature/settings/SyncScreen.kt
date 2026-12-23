package com.newsflow.app.feature.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.R
import com.newsflow.app.core.common.NewsUiState
import com.newsflow.app.core.design.*
import java.text.DateFormat
import java.util.Date

fun formatTime(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

@Composable
private fun Toggle(label: Int, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(stringResource(label), Modifier.weight(1f))
    Switch(on, null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncScreen(s: NewsUiState, auto: (Boolean) -> Unit, wifi: (Boolean) -> Unit, interval: (Long) -> Unit, refresh: () -> Unit) = ScreenList {
    item { Toggle(R.string.auto_sync, s.sync.auto, auto) }
    item { Toggle(R.string.wifi_only, s.sync.wifiOnly, wifi) }
    item { Text(stringResource(R.string.sync_note), style = MaterialTheme.typography.bodySmall) }
    item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.m15, R.string.m30, R.string.h1, R.string.h3, R.string.h6, R.string.h12)
                .zip(com.newsflow.app.domain.model.SyncSettings.INTERVALS).forEach { (label, minutes) ->
                    CategoryChip(stringResource(label), s.sync.minutes == minutes) { interval(minutes) }
                }
        }
    }
    item {
        if (s.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        else PrimaryButton(stringResource(R.string.refresh_all), refresh)
    }
    item { SectionTitle(R.string.sync_history) }
    if (s.runs.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
    items(s.runs, key = { it.startedAt }) { run ->
        val status = when (run.failed) { 0 -> R.string.status_ok; run.total -> R.string.sync_failed; else -> R.string.status_partial }
        Column {
            Text(formatTime(run.startedAt) + " · " + stringResource(status), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.run_counts, run.updated, run.failed))
            run.errors?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
