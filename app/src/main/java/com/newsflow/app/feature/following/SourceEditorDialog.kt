package com.newsflow.app.feature.following

import com.newsflow.app.core.design.CategoryChip
import androidx.compose.ui.platform.LocalUriHandler
import com.newsflow.app.data.remote.normalizeUrl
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
                OutlinedTextField(form.website, { change(form.copy(website = it, feed = "")) }, singleLine = true,
                    label = { Text(stringResource(R.string.website_url)) })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("" to stringResource(R.string.auto), "bn" to "বাংলা", "en" to "English").forEach { (code, label) ->
                        CategoryChip(label, form.lang == code) { change(form.copy(lang = code)) }
                    }
                }
                if (form.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                val browser = LocalUriHandler.current
                if (form.error != null) normalizeUrl(form.website)?.let { url ->
                    TextButton({ runCatching { browser.openUri(url.toString()) } }) { Text(stringResource(R.string.open_website)) }
                }
                form.error?.let {
                    Text(stringResource(when (it) {
                        SourceError.NAME_REQUIRED -> R.string.err_name
                        SourceError.INVALID_URL -> R.string.err_url
                        SourceError.UNREACHABLE -> R.string.err_unreachable
                        SourceError.NO_FEED -> R.string.err_no_feed
                        SourceError.DUPLICATE -> R.string.err_duplicate
                        SourceError.BLOCKED -> R.string.err_blocked
                        SourceError.ROBOTS -> R.string.err_robots
                        SourceError.JS_ONLY -> R.string.err_js
                    }), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(save, enabled = !form.saving) { Text(stringResource(R.string.save_website)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
    )
}
