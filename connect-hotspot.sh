#!/bin/bash
set -euo pipefail

ADB="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}/platform-tools/adb"

"$ADB" tcpip 5555
"$ADB" connect 10.111.222.1:5555
