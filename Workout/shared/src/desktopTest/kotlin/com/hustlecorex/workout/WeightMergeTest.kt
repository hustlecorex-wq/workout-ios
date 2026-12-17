package com.hustlecorex.workout

import com.hustlecorex.workout.data.BodyStore
import org.junit.Assert.assertEquals
import org.junit.Test

/** The morning weight is logged in another app, so the server's copy has to reach this phone. */
class WeightMergeTest {

    private val held = mapOf("2026-12-16" to 72.5, "2026-12-17" to 72.0)

    @Test
    fun `the server replaces a stale copy and adds a new day`() {
        val merged = BodyStore.mergeWeights(
            before = held,
            now = held,
            remote = mapOf("2026-12-17" to 73.4, "2026-12-18" to 73.1),
            pending = emptySet(),
        )
        assertEquals(mapOf("2026-12-16" to 72.5, "2026-12-17" to 73.4, "2026-12-18" to 73.1), merged)
    }

    @Test
    fun `a write still owed to the server keeps the phone's number`() {
        val merged = BodyStore.mergeWeights(held, held, mapOf("2026-12-17" to 73.4), setOf("2026-12-17"))
        assertEquals(72.0, merged.getValue("2026-12-17"), 0.0)
    }

    @Test
    fun `a weight saved while the fetch was in flight is not undone by it`() {
        val now = held + ("2026-12-17" to 73.0)
        val merged = BodyStore.mergeWeights(held, now, mapOf("2026-12-17" to 73.4), emptySet())
        assertEquals(73.0, merged.getValue("2026-12-17"), 0.0)
    }
}
