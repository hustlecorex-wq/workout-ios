#!/usr/bin/env bash
# Runs on the CI runner after `xcodegen generate` wrote iosApp/App/Info.plist (see
# scripts/ci-build.sh). Bakes the sync links into the app from GitHub secrets, the iPhone
# counterpart of Android's BuildConfig tokens. Values never touch git; they live in the
# repo's Actions secrets and in the built app only. BuildLinks.kt copies them into the
# Keychain on first launch.
#
#   WORKOUT_SUPABASE_URL  -> WorkoutSupabaseURL   (the dashboard's Supabase project)
#   WORKOUT_SUPABASE_KEY  -> WorkoutSupabaseKey   (its public anon key)
#   WORKOUT_BODY_TOKEN    -> WorkoutBodyToken     (Personal OS Body app token)
#
# A missing secret writes nothing, and the app falls back to Settings, as before.
set -euo pipefail

PLIST="App/Info.plist"   # cwd is iosApp/ (PROJECT_DIR)
[ -f "$PLIST" ] || { echo "postgen: $PLIST not found"; exit 1; }

put() {
  local key="$1" value="${2:-}"
  if [ -z "$value" ]; then
    echo "postgen: $key not set, skipped"
    return
  fi
  plutil -replace "$key" -string "$value" "$PLIST"
  echo "postgen: $key written"
}

put WorkoutSupabaseURL "${WORKOUT_SUPABASE_URL:-}"
put WorkoutSupabaseKey "${WORKOUT_SUPABASE_KEY:-}"
put WorkoutBodyToken "${WORKOUT_BODY_TOKEN:-}"
