#!/bin/bash
echo "Waiting for Android device to connect via ADB (USB or Wireless Debugging)..."
adb wait-for-device
echo "Device detected! Installing freshly compiled release APK..."
adb install -r "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE/FRONTEND/ANDROID/alone/app/build/outputs/apk/release/app-release.apk"
echo "Restarting ALONE Application..."
adb shell am force-stop com.alone
adb shell am start -n com.alone/.MainActivity
echo "Successfully installed and restarted updated ALONE application!"

