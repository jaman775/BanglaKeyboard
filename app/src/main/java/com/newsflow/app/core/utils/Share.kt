package com.newsflow.app.core.utils

import android.content.Context
import android.content.Intent
import com.newsflow.app.domain.model.Article

fun Context.shareArticle(a: Article) {
    val text = listOfNotNull(a.title, a.publisher.name, a.url).joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}
