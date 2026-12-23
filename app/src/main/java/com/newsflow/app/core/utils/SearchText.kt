package com.newsflow.app.core.utils

import com.newsflow.app.domain.model.Category
import java.text.Normalizer
import java.util.Locale

fun normalizeSearch(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(Locale.ROOT).trim()

/** Maps only what the feed itself says. No match means uncategorized. */
fun categoryOf(raw: String): Category {
    val words = raw.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).toSet()
    fun has(vararg k: String) = k.any { it in words }
    return when {
        has("bangladesh") -> Category.BANGLADESH
        has("politics", "election", "elections") -> Category.POLITICS
        has("business", "economy") -> Category.BUSINESS
        has("technology", "tech") -> Category.TECH
        has("sport", "sports", "football", "cricket") -> Category.SPORTS
        has("science") -> Category.SCIENCE
        has("health") -> Category.HEALTH
        has("entertainment", "film", "movies", "music") -> Category.ENTERTAINMENT
        has("environment", "climate") -> Category.ENVIRONMENT
        has("education") -> Category.EDUCATION
        has("world") -> Category.WORLD
        else -> Category.UNCATEGORIZED
    }
}

private val bengali = listOf("বাংলাদেশ", "বিশ্ব", "রাজনীতি", "ব্যবসা", "প্রযুক্তি", "খেলা", "বিজ্ঞান", "স্বাস্থ্য", "বিনোদন", "পরিবেশ", "শিক্ষা")

fun searchText(title: String, description: String, publisher: String, category: Category): String {
    val names = if (category in Category.filterable) {
        val english = if (category == Category.TECH) "technology" else category.name
        english + " " + bengali[Category.filterable.indexOf(category)]
    } else ""
    return normalizeSearch("$title\n$description\n$publisher\n$names")
}
