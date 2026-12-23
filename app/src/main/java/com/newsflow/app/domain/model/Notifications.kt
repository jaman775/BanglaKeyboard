package com.newsflow.app.domain.model


enum class AlertType { BREAKING, FOLLOWED, CATEGORY, NEWS }

data class NotificationSettings(
    val enabled: Boolean, val breaking: Boolean, val followed: Boolean, val allNews: Boolean, val byCategory: Boolean,
    val categories: Set<String>, val keywords: String, val quiet: Boolean, val from: Int, val to: Int, val sound: Boolean,
) {
    fun isQuiet(hour: Int) = quiet && if (from <= to) hour >= from && hour < to else hour >= from || hour < to

    /** Breaking needs a publisher tag or a keyword the user entered. Null means no alert. */
    fun typeFor(title: String, feedCategory: String, category: String, sourceId: String, followedIds: Set<String>): AlertType? {
        val tagged = feedCategory.split(",").any { it.trim().lowercase() in setOf("breaking", "breaking news") }
        val keyword = keywords.split(",").map { it.trim() }.any { it.isNotEmpty() && title.contains(it, ignoreCase = true) }
        return when {
            !enabled -> null
            breaking && (tagged || keyword) -> AlertType.BREAKING
            followed && sourceId in followedIds -> AlertType.FOLLOWED
            byCategory && category in categories -> AlertType.CATEGORY
            allNews -> AlertType.NEWS
            else -> null
        }
    }

    companion object {
        fun from(p: Map<String, String>) = NotificationSettings(
            p["notifications"] == "true", p["n.breaking"] != "false", p["n.followed"] != "false",
            p["n.all"] == "true", p["n.byCategory"] == "true",
            p["n.categories"].orEmpty().split(",").filter { it.isNotEmpty() }.toSet(), p["n.keywords"].orEmpty(),
            p["n.quiet"] == "true", p["n.from"]?.toIntOrNull() ?: 22, p["n.to"]?.toIntOrNull() ?: 7, p["n.sound"] != "false",
        )
    }
}
