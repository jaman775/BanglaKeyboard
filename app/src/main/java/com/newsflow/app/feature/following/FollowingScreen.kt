package com.newsflow.app.feature.following

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.R
import com.newsflow.app.core.design.*
import com.newsflow.app.core.common.*
import com.newsflow.app.domain.model.*

@Composable
fun FollowingScreen(s: NewsUiState, follow: (String) -> Unit, enable: (String, Boolean) -> Unit, refresh: (String) -> Unit,
    add: () -> Unit, edit: (Publisher) -> Unit, delete: (String) -> Unit) = ScreenList {
    item { PrimaryButton(stringResource(R.string.add_website), add, Modifier.fillMaxWidth()) }
    if (s.followed.isEmpty()) item { Text(stringResource(R.string.empty_message)) }
    items(s.publishers.sortedBy { it.id !in s.followed }, key = { it.id }) { p ->
        Column {
            PublisherCard(p, p.id in s.followed) { follow(p.id) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = p.name + ", " + stringResource(R.string.enabled)
                Switch(p.enabled, { enable(p.id, it) }, Modifier.semantics { contentDescription = label })
                Text(stringResource(R.string.enabled), Modifier.weight(1f).padding(start = 8.dp))
                TextButton({ refresh(p.id) }, enabled = !s.refreshing) { Text(stringResource(R.string.refresh)) }
            }
            if (p.custom) {
                var confirm by remember { mutableStateOf(false) }
                Row {
                    TextButton({ edit(p) }) { Text(stringResource(R.string.edit_website)) }
                    TextButton({ confirm = true }) { Text(stringResource(R.string.delete)) }
                }
                if (confirm) AlertDialog(
                    onDismissRequest = { confirm = false },
                    text = { Text(stringResource(R.string.delete_warning, p.name)) },
                    confirmButton = { TextButton({ confirm = false; delete(p.id) }) { Text(stringResource(R.string.delete)) } },
                    dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            if (p.id in s.failed) Text(stringResource(R.string.load_error), color = MaterialTheme.colorScheme.error)
        }
    }
}
