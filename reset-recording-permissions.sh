#!/bin/bash
set -euo pipefail

ADB="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}/platform-tools/adb"
PACKAGE="com.dmcdev.yama"

sdk_int=$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')
permissions=(
    android.permission.ACCESS_FINE_LOCATION
    android.permission.ACCESS_COARSE_LOCATION
)

if (( sdk_int >= 33 )); then
    permissions=(android.permission.POST_NOTIFICATIONS "${permissions[@]}")
else
    echo "Skipping POST_NOTIFICATIONS reset: Android API $sdk_int does not support it."
fi

for permission in "${permissions[@]}"; do
    "$ADB" shell pm revoke "$PACKAGE" "$permission"
    "$ADB" shell pm clear-permission-flags "$PACKAGE" "$permission" user-set
    "$ADB" shell pm clear-permission-flags "$PACKAGE" "$permission" user-fixed
done
