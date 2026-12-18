#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
javac -encoding UTF-8 -d "$work" app/src/main/java/ru/familynet/tv/WallpaperPolicy.java tests/WallpaperPolicyTest.java
java -cp "$work" ru.familynet.tv.WallpaperPolicyTest
javac -encoding UTF-8 -d "$work" app/src/main/java/ru/familynet/tv/SettingsSync.java tests/SettingsSyncTest.java
java -cp "$work" ru.familynet.tv.SettingsSyncTest

