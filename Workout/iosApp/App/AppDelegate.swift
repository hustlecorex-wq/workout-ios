import UIKit
import UserNotifications
import Shared

/// The whole Swift side: a window that hosts the Kotlin Compose app, and the
/// notification delegate that routes the daily reminder's Start button into it.
/// Everything else (screens, data, sync, the reminder text) is Kotlin in ../shared.
@main
final class AppDelegate: UIResponder, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        // Set before launch finishes, so a Start tapped while the app was closed
        // still reaches didReceive below.
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: "Default", sessionRole: session.role)
        c.delegateClass = SceneDelegate.self
        return c
    }

    /// The day's plan is worth a banner even with the app open.
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification, withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .list, .sound])
    }

    /// "Start" opens today's session; a plain tap only opens the app.
    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse, withCompletionHandler completionHandler: @escaping () -> Void) {
        if response.actionIdentifier == "START_TODAY" {
            MainViewControllerKt.reminderStartTapped()
        }
        completionHandler()
    }
}

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let ws = scene as? UIWindowScene else { return }
        let w = UIWindow(windowScene: ws)
        w.rootViewController = MainViewControllerKt.MainViewController()
        w.makeKeyAndVisible()
        window = w
    }

    /// Back in front: rebuild the week of reminders so their text is today's plan.
    func sceneDidBecomeActive(_ scene: UIScene) {
        MainViewControllerKt.appDidBecomeActive()
    }

    /// workout://open (Tick's widget) only has to bring the app to the front,
    /// which iOS has already done by the time this runs.
    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {}
}
