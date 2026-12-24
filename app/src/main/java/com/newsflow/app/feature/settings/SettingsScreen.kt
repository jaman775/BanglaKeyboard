package com.newsflow.app.feature.settings

import androidx.compose.ui.platform.LocalUriHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.newsflow.app.R
import com.newsflow.app.core.design.CategoryChip
import com.newsflow.app.domain.model.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(mode: ThemeMode, onModeChange: (ThemeMode) -> Unit, notifications: Boolean, onNotifications: (Boolean) -> Unit, onSync: () -> Unit, onAlerts: () -> Unit, reading: @Composable () -> Unit = {}) {
    val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        reading()
        TextButton(onSync) { Text(stringResource(R.string.sync_title)) }
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ThemeMode.SYSTEM to R.string.system_default,
                ThemeMode.LIGHT to R.string.light,
                ThemeMode.DARK to R.string.dark,
            ).forEach { (value, label) ->
                CategoryChip(stringResource(label), mode == value) { onModeChange(value) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to stringResource(R.string.system_default), "en" to "English", "bn" to "বাংলা")
                .forEach { (value, label) ->
                    CategoryChip(label, tag == value) {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(value))
                    }
                }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth().toggleable(notifications, role = Role.Switch, onValueChange = onNotifications)) {
            Text(stringResource(R.string.notifications), Modifier.weight(1f).padding(vertical = 12.dp))
            Switch(notifications, null)
        }
        Text(stringResource(R.string.notifications_note), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))
        TextButton(onAlerts) { Text(stringResource(R.string.alert_history)) }
        Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.about_text))
        Text(stringResource(R.string.contact, stringResource(R.string.contact_email)))
        val uriHandler = LocalUriHandler.current
        val policy = stringResource(R.string.privacy_policy_url)
        TextButton({ runCatching { uriHandler.openUri(policy) } }) { Text(stringResource(R.string.privacy_policy)) }
    }
}
