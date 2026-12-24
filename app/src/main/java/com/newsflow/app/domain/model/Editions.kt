package com.newsflow.app.domain.model

fun languageName(code: String) = when (code) { "bn" -> "বাংলা"; "en" -> "English"; else -> code.uppercase() }

/** Adds the language to the names of sources that share a website, e.g. two editions of one paper. */
fun labelEditions(sources: List<Publisher>): List<Publisher> {
    fun host(p: Publisher) = p.websiteUrl.ifEmpty { p.feedUrl }.substringAfter("://").substringBefore('/')
        .removePrefix("www.").lowercase()
    val languages = sources.filter { it.custom }.groupBy(::host).mapValues { (_, all) -> all.map { it.lang }.toSet() }
    return sources.map { p ->
        val label = languageName(p.lang)
        if (!p.custom || label.isEmpty() || (languages[host(p)]?.size ?: 0) < 2 || label in p.name) p
        else p.copy(name = "${p.name} ($label)")
    }
}
