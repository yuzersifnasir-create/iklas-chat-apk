#!/bin/bash
set -e
M=android/app/src/main/AndroidManifest.xml
# permissions (mic, camera, audio settings, network state, wake lock)
sed -i '/android.permission.INTERNET/a\    <uses-permission android:name="android.permission.RECORD_AUDIO" />\n    <uses-permission android:name="android.permission.CAMERA" />\n    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />\n    <uses-permission android:name="android.permission.WAKE_LOCK" />' $M
# launcher icons from res/icon.png
R=android/app/src/main/res
for pair in mdpi:48:108 hdpi:72:162 xhdpi:96:216 xxhdpi:144:324 xxxhdpi:192:432; do
  d=${pair%%:*}; rest=${pair#*:}; s=${rest%%:*}; f=${rest#*:}
  [ -d $R/mipmap-$d ] || continue
  convert res/icon.png -resize ${s}x${s} $R/mipmap-$d/ic_launcher.png
  convert res/icon.png -resize ${s}x${s} $R/mipmap-$d/ic_launcher_round.png
  inner=$((f*66/100))
  convert res/icon.png -resize ${inner}x${inner} -background none -gravity center -extent ${f}x${f} $R/mipmap-$d/ic_launcher_foreground.png
done
# fixed signing key so every new APK installs over the old one (update, no uninstall)
mkdir -p ~/.android && cp res/debug.keystore ~/.android/debug.keystore
echo patched
