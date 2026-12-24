package com.newsflow.app.domain.model


data class SyncSettings(val auto: Boolean = true, val wifiOnly: Boolean = false, val minutes: Long = 60) {
    companion object {
        val INTERVALS = listOf(15L, 30L, 60L, 180L, 360L, 720L)
        fun from(p: Map<String, String>) = SyncSettings(
            p["autoSync"] != "false", p["wifiOnly"] == "true",
            p["interval"]?.toLongOrNull()?.takeIf { it in INTERVALS } ?: 60,
        )
    }
}
data class SourceStatus(val sourceId: String, val lastTry: Long, val lastSuccess: Long?) {
    val failed get() = lastTry > (lastSuccess ?: 0)
}
data class SyncRun(val startedAt: Long, val total: Int, val failed: Int, val updated: Int, val errors: String?)
