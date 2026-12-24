package com.newsflow.app.feature.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.newsflow.app.R
import com.newsflow.app.core.common.NewsUiState
import com.newsflow.app.core.design.*
import com.newsflow.app.domain.model.Category

/** Asks for the Android 13+ permission only when the user turns notifications on. */
@Composable
fun rememberNotificationToggle(save: (Boolean) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { save(it) }
    return { on ->
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) request.launch(Manifest.permission.POST_NOTIFICATIONS) else save(on)
    }
}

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
fun NotificationScreen(s: NewsUiState, enable: (Boolean) -> Unit, set: (String, String) -> Unit, open: (String) -> Unit, clear: () -> Unit) {
    val context = LocalContext.current
    val n = s.notify
    var keywords by remember { mutableStateOf<String?>(null) }
    ScreenList {
        item { Toggle(R.string.notifications, n.enabled, enable) }
        item {
            Text(stringResource(R.string.notifications_note), style = MaterialTheme.typography.bodySmall)
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) TextButton({
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.blocked)) }
        }
        if (n.enabled) {
            item { Toggle(R.string.ch_breaking, n.breaking) { set("n.breaking", "$it") } }
            item {
                OutlinedTextField(keywords ?: n.keywords, { keywords = it; set("n.keywords", it) }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.keywords)) })
            }
            item { Toggle(R.string.ch_followed, n.followed) { set("n.followed", "$it") } }
            item { Toggle(R.string.all_news, n.allNews) { set("n.all", "$it") } }
            item { Toggle(R.string.by_category, n.byCategory) { set("n.byCategory", "$it") } }
            if (n.byCategory) item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Category.filterable.forEach { c ->
                        val selected = c.name in n.categories
                        CategoryChip(stringResource(c.label), selected) {
                            set("n.categories", (if (selected) n.categories - c.name else n.categories + c.name).joinToString(","))
                        }
                    }
                }
            }
            item { Toggle(R.string.quiet, n.quiet) { set("n.quiet", "$it") } }
            if (n.quiet) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ set("n.from", "${(n.from + 1) % 24}") }) { Text(stringResource(R.string.starts, n.from)) }
                    OutlinedButton({ set("n.to", "${(n.to + 1) % 24}") }) { Text(stringResource(R.string.ends, n.to)) }
                }
            }
            item { Toggle(R.string.sound, n.sound) { set("n.sound", "$it") } }
        }
        item { SectionTitle(R.string.alert_history) }
        if (s.alerts.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
        else item { TextButton(clear) { Text(stringResource(R.string.clear_alerts)) } }
        items(s.alerts, key = { it.articleId }) { a ->
            Column(Modifier.fillMaxWidth().clickable { open(a.articleId) }.padding(vertical = 8.dp)) {
                Text(a.title, fontWeight = if (a.read) FontWeight.Normal else FontWeight.Bold)
                Text(a.publisher + " · " + formatTime(a.postedAt) + " · " + stringResource(if (a.read) R.string.read else R.string.unread),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
