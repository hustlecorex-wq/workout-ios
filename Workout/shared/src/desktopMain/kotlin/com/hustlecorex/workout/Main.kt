package com.hustlecorex.workout

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/**
 * The desktop window: the shared UI at roughly iPhone size, for looking at the
 * screens on the PC. `./gradlew :shared:run`. Data lives in ~/.workout-desktop
 * (or $WORKOUT_DESKTOP_HOME), never on the phone.
 */
fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Workout",
        state = rememberWindowState(width = 402.dp, height = 874.dp),
    ) {
        App()
    }
}
