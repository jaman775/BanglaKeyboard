package com.example.feedreader

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private val defaultFeeds = setOf(
    "https://feeds.bbci.co.uk/bengali/rss.xml",
    "https://www.theverge.com/rss/index.xml"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF00695C))) {
                App()
            }
        }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("data", Context.MODE_PRIVATE) }
    fun load(key: String, default: Set<String> = emptySet()) =
        prefs.getStringSet(key, default)!!.toSet()
    fun save(key: String, value: Set<String>) = prefs.edit().putStringSet(key, value).apply()

    var feeds by remember { mutableStateOf(load("feeds", defaultFeeds)) }
    var read by remember { mutableStateOf(load("read")) }
    var saved by remember { mutableStateOf(load("saved")) }
    var articles by remember { mutableStateOf(listOf<Article>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(feeds, reload) {
        loading = true
        error = ""
        val results = coroutineScope {
            feeds.map { url ->
                async(Dispatchers.IO) { url to runCatching { fetchFeed(url) } }
            }.awaitAll()
        }
        // প্রতিটি ফিড থেকে পালা করে খবর সাজানো, যাতে এক সাইট সব জায়গা না নেয়
        val lists = results.map { it.second.getOrDefault(emptyList()) }
        val longest = lists.maxOfOrNull { it.size } ?: 0
        articles = (0 until longest).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
            .distinctBy { it.link }
        val failed = results.filter { it.second.isFailure || it.second.getOrNull()!!.isEmpty() }
        if (failed.isNotEmpty()) error = "লোড হয়নি: " + failed.joinToString { it.first }
        loading = false
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("📰" to "খবর", "★" to "সেভ করা", "➕" to "ফিড").forEachIndexed { i, (icon, name) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(icon) }, label = { Text(name) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (tab == 2) {
                Column(Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = input, onValueChange = { input = it },
                        label = { Text("RSS লিংক (https://...)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        val url = input.trim()
                        if (url.startsWith("https://")) {
                            feeds = feeds + url
                            save("feeds", feeds)
                            input = ""
                        }
                    }) { Text("ফিড যোগ করুন") }
                }
                LazyColumn {
                    items(feeds.toList()) { url ->
                        ListItem(
                            headlineContent = { Text(url) },
                            trailingContent = {
                                TextButton(onClick = {
                                    feeds = feeds - url
                                    save("feeds", feeds)
                                }) { Text("মুছুন") }
                            }
                        )
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (tab == 0) "আজকের খবর" else "সেভ করা", style = MaterialTheme.typography.headlineSmall)
                    if (tab == 0) TextButton(onClick = { reload++ }, enabled = !loading) { Text("রিফ্রেশ") }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (tab == 0 && error.isNotEmpty()) {
                    Text(error, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                }
                // সেভ করা খবর "title\nlink\nsource" আকারে রাখা হয়, তাই অফলাইনেও তালিকা থাকে
                val shown = if (tab == 0) articles else saved.mapNotNull {
                    val p = it.split("\n")
                    if (p.size == 3) Article(p[0], p[1], p[2]) else null
                }
                LazyColumn {
                    items(shown) { a ->
                        val key = listOf(a.title, a.link, a.source).joinToString("\n") { it.replace("\n", " ") }
                        val isSaved = saved.any { it.split("\n").getOrNull(1) == a.link }
                        ListItem(
                            modifier = Modifier.clickable {
                                read = read + a.link
                                save("read", read)
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link)))
                                }
                            },
                            headlineContent = {
                                Text(a.title, color = if (a.link in read) Color.Gray else Color.Unspecified)
                            },
                            supportingContent = { Text(a.source) },
                            trailingContent = {
                                TextButton(onClick = {
                                    saved = if (isSaved) saved.filterNot { it.split("\n").getOrNull(1) == a.link }.toSet()
                                    else saved + key
                                    save("saved", saved)
                                }) { Text(if (isSaved) "★" else "☆") }
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
