# Workout for iPhone

The iPhone app of Workout: the strength and mobility log, with the Kotlin shared code built
as a framework into a SwiftUI shell.

This repository is a build mirror. The source lives in a private repository; only the files the
iPhone build needs are copied here, so GitHub's free Mac runners for public repositories can build
it. Nothing here holds a key or a token: signing material and the sync settings are stored as
GitHub Actions secrets.

- `Workout/` the app, the shared Kotlin code and the Xcode project spec (XcodeGen `project.yml`)
- `scripts/ci-build.sh` the build script the workflow runs
- `.github/workflows/ios.yml` started by hand only: compile, screens or testflight

Secrets needed for testflight: APP_STORE_CONNECT_ISSUER_ID, APP_STORE_CONNECT_KEY_IDENTIFIER,
APP_STORE_CONNECT_PRIVATE_KEY, CERTIFICATE_PRIVATE_KEY, WORKOUT_SUPABASE_URL, WORKOUT_SUPABASE_KEY,
WORKOUT_BODY_TOKEN.
