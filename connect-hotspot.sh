#!/bin/bash
set -euo pipefail

if [[ $# -ne 1 || ! "$1" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}$ ]]; then
    echo "Usage: $0 <IPv4 address>" >&2
    exit 1
fi
IFS=. read -r -a octets <<< "$1"
for octet in "${octets[@]}"; do
    if (( 10#$octet > 255 )); then
        echo "Invalid IPv4 address: $1" >&2
        exit 1
    fi
done

ADB="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}/platform-tools/adb"

"$ADB" tcpip 5555
"$ADB" connect "$1:5555"
