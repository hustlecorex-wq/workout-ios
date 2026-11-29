package com.hustlecorex.workout

import androidx.compose.ui.window.ComposeUIViewController
import com.hustlecorex.workout.notify.ReminderRoute
import com.hustlecorex.workout.platform.rootViewController
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/**
 * THE ENTRY POINTS SWIFT CALLS. Swift sees these as MainViewControllerKt.*:
 *
 *   MainViewController()        the whole app, one UIViewController (SceneDelegate)
 *   appDidBecomeActive()        the app came to the front: refresh the reminders
 *   reminderStartTapped()       the Start button on the daily notification
 */
fun MainViewController(): UIViewController {
    onAppStart()
    // CI only (scripts/ci-build.sh, mode=screens, SCREEN_VIDEO): the app opens straight into
    // one move video, so a simulator screenshot proves the in-app player loads. A launch from
    // the home screen never carries this argument.
    if (NSProcessInfo.processInfo.arguments.any { it == "-moveVideoCheck" }) {
        return ComposeUIViewController { MoveVideoCheck() }.also { rootViewController = it }
    }
    return ComposeUIViewController { App() }.also { rootViewController = it }
}

fun appDidBecomeActive() {
    onAppForeground()
}

fun reminderStartTapped() {
    ReminderRoute.startTodayRequested()
}
