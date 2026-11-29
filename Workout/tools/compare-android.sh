#!/usr/bin/env bash
# Lists how each shared Kotlin file stands against the Android app, so a change made
# on Android can be carried over:
#   SAME      byte-identical: copy the Android file over as it is
#   IMPORTS   only import lines differ: copy it over, then put back this file's imports
#   DIFF(n)   n body lines differ: port the Android change by hand (git diff below)
#   NEW       iPhone-only file
#
# usage: tools/compare-android.sh [path to workout-app]
#        tools/compare-android.sh "" domain/Program.kt   (show one file's diff)
set -euo pipefail
ANDROID="${1:-}"
[ -n "$ANDROID" ] || ANDROID="$HOME/.gemini/Business Dashboard/project/Main Business Dashboard/workout-app"
SRC="$ANDROID/app/src/main/java/com/hustlecorex/workout"
HERE="$(cd "$(dirname "$0")/.." && pwd)/shared/src/commonMain/kotlin/com/hustlecorex/workout"
[ -d "$SRC" ] || { echo "No Android sources at $SRC" >&2; exit 1; }

if [ -n "${2:-}" ]; then
  f="$2"; a="$SRC/$f"; [ "$f" = "App.kt" ] && a="$SRC/MainActivity.kt"
  git --no-pager diff --no-index -- "$a" "$HERE/$f" || true
  exit 0
fi

cd "$HERE"
find . -name '*.kt' -not -path './platform/*' | sed 's#^\./##' | sort | while read -r f; do
  a="$SRC/$f"; [ "$f" = "App.kt" ] && a="$SRC/MainActivity.kt"
  if [ ! -f "$a" ]; then echo "NEW      $f"; continue; fi
  if cmp -s "$a" "$f"; then echo "SAME     $f"; continue; fi
  n=$(diff <(grep -v '^import ' "$a") <(grep -v '^import ' "$f") | grep -c '^[<>]' || true)
  if [ "$n" = "0" ]; then echo "IMPORTS  $f"; else echo "DIFF($n) $f"; fi
done
# Android files with no counterpart here (replaced by platform code or dropped).
cd "$SRC"
find . -name '*.kt' | sed 's#^\./##' | sort | while read -r f; do
  t="$f"; [ "$f" = "MainActivity.kt" ] && t="App.kt"
  [ -f "$HERE/$t" ] || echo "ANDROID-ONLY $f"
done
