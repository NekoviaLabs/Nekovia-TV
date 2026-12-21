#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
javac -encoding UTF-8 -d "$work" app/src/main/java/ru/nekovia/tv/WallpaperPolicy.java tests/WallpaperPolicyTest.java
java -cp "$work" ru.nekovia.tv.WallpaperPolicyTest
javac -encoding UTF-8 -d "$work" app/src/main/java/ru/nekovia/tv/SettingsSync.java tests/SettingsSyncTest.java
java -cp "$work" ru.nekovia.tv.SettingsSyncTest

