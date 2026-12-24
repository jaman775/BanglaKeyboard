package com.newsflow.app

import com.newsflow.app.domain.model.Collections
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionsTest {
    @Test fun keepsEmptyCollectionsAndDropsDeletedOnes() {
        val prefs = mapOf(Collections.key(" News ") to Collections.encode(setOf("b", "a")),
            Collections.key("New") to Collections.encode(emptySet()), Collections.key("Old") to "", "language" to "bn")
        assertEquals(mapOf("New" to emptySet(), "News" to setOf("a", "b")), Collections.read(prefs))
    }
}
