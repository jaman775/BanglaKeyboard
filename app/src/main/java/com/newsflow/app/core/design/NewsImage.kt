package com.newsflow.app.core.design

import com.newsflow.app.R
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private enum class ImageState { LOADING, LOADED, FAILED }

/** Placeholder, image or text fallback. A broken-image icon is never drawn. */
@Composable
fun NewsImage(url: String?, title: String, modifier: Modifier = Modifier) {
    var state by remember(url) { mutableStateOf(if (url == null) ImageState.FAILED else ImageState.LOADING) }
    var scale by remember(url) { mutableStateOf(ContentScale.Crop) }
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceVariant).testTag("image-${state.name}"),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            ImageState.LOADING -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            ImageState.FAILED -> Text(stringResource(R.string.image_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
            ImageState.LOADED -> Unit
        }
        if (url != null) AsyncImage(
            model = url,
            contentDescription = stringResource(R.string.image_for, title),
            modifier = Modifier.matchParentSize(),
            contentScale = scale,
            onSuccess = {
                // Show portrait images whole so faces are not cropped off.
                val d = it.result.drawable
                if (d.intrinsicHeight > d.intrinsicWidth) scale = ContentScale.Fit
                state = ImageState.LOADED
            },
            onError = { state = ImageState.FAILED },
        )
    }
}
