package com.hustlecorex.workout.data

import com.hustlecorex.workout.domain.todayISO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The day the screens are drawing. The iPhone keeps the app in memory for days, so a screen
 * that read todayISO() once would still be on yesterday the next morning.
 */
object Today {
    private val _iso = MutableStateFlow(todayISO())
    val iso: StateFlow<String> = _iso

    fun refresh() {
        _iso.value = todayISO()
    }
}
