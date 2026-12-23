package com.newsflow.app.feature.following

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.newsflow.app.R
import com.newsflow.app.domain.model.*

@Composable
fun SourceEditorDialog(form: SourceForm, change: (SourceForm) -> Unit, save: () -> Unit, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(if (form.id == null) R.string.add_website else R.string.edit_website)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(form.name, { change(form.copy(name = it)) }, singleLine = true,
                    label = { Text(stringResource(R.string.website_name)) })
                OutlinedTextField(form.website, { change(form.copy(website = it)) }, singleLine = true,
                    label = { Text(stringResource(R.string.website_url)) })
                OutlinedTextField(form.feed, { change(form.copy(feed = it)) }, singleLine = true,
                    label = { Text(stringResource(R.string.feed_url)) })
                if (form.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                form.error?.let {
                    Text(stringResource(when (it) {
                        SourceError.NAME_REQUIRED -> R.string.err_name
                        SourceError.INVALID_URL -> R.string.err_url
                        SourceError.UNREACHABLE -> R.string.err_unreachable
                        SourceError.NO_FEED -> R.string.err_no_feed
                        SourceError.DUPLICATE -> R.string.err_duplicate
                    }), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(save, enabled = !form.saving) { Text(stringResource(R.string.save_website)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
    )
}
