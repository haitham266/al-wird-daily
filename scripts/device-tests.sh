#!/usr/bin/env bash
# Installs the app on the connected device, runs the UI tests and collects screenshots.
set -uo pipefail
adb logcat -c
adb install -r -t app/build/outputs/apk/debug/app-x86_64-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w org.alwird.daily.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt
mkdir -p screens
adb pull /sdcard/Android/data/org.alwird.daily/files/shots screens || true
adb logcat -d | grep -E 'System.out|ExoPlayerImplInternal|AndroidRuntime|FATAL|ListeningService|ANR in' | tail -400
grep -q '^OK (' result.txt
