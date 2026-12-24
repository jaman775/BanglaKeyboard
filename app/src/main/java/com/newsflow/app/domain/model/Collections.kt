package com.newsflow.app.domain.model

/** Named groups of sources, kept as preferences so no database change is needed. */
object Collections {
    private const val PREFIX = "collection."
    fun key(name: String) = PREFIX + name.trim()
    fun encode(ids: Set<String>) = "+" + ids.sorted().joinToString(",")
    /** An empty value is a deleted collection; "+" alone is one with no sources yet. */
    fun read(prefs: Map<String, String>): Map<String, Set<String>> = prefs
        .filter { it.key.startsWith(PREFIX) && it.value.startsWith("+") }
        .map { (k, v) -> k.removePrefix(PREFIX) to v.drop(1).split(',').filter { it.isNotEmpty() }.toSet() }
        .sortedBy { it.first.lowercase() }.toMap()
}
