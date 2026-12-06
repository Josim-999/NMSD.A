#!/bin/bash
# Runs inside the GitHub runner while the virtual phone is up. Never prints settings.
JOB="$1"
PKG=com.videostudio.app
D=/sdcard/Android/data/$PKG/files/cloud
mkdir -p out
adb install -r -g app.apk || { echo "Could not install the app" > out/error.txt; exit 0; }
adb shell am start -W -n $PKG/.cloud.CloudRunActivity --ez prepare true
sleep 4
adb shell mkdir -p $D
adb push "jobs/$JOB.json" $D/job.json
adb push settings.json $D/settings.json >/dev/null
rm -f settings.json
adb shell am start -n $PKG/.cloud.CloudRunActivity --es job "$JOB"
for i in $(seq 1 720); do
  sleep 10
  if adb shell "[ -f $D/done.txt ] || [ -f $D/error.txt ] && echo end" | grep -q end; then break; fi
  if [ $((i % 6)) -eq 0 ]; then adb shell cat $D/progress.txt 2>/dev/null | tail -1; adb shell input keyevent KEYCODE_WAKEUP; fi
done
adb pull $D/out.mp4 out/video.mp4 || true
adb pull $D/out.json out/project.json || true
adb pull $D/out_credits.txt out/credits.txt || true
adb pull $D/error.txt out/error.txt || true
adb pull $D/progress.txt out/progress.txt || true
adb shell rm -f $D/settings.json
ls -la out
