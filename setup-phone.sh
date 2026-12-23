#!/bin/bash
# Install the APK on one phone, grant what adb can grant and, if telegram.env
# exists, configure Telegram and send a test message to each chat.
#
#   ./setup-phone.sh SERIAL            (ADB=/path/to/adb to override adb)
#
# telegram.env (never commit it):
#   TOKEN=123456789:AbC...
#   VODAFONE_CHAT=...    SIM slot 1; also the default chat
#   TURKCELL_CHAT=...    SIM slot 2
set -euo pipefail
cd "$(dirname "$0")"

SERIAL="${1:?usage: ./setup-phone.sh SERIAL   (see: adb devices)}"
ADB="${ADB:-adb}"
PKG=com.notificationforwarder
APK=NotificationForwarder.apk
run() { "$ADB" -s "$SERIAL" "$@"; }

[ -f "$APK" ] || { echo "Build first: ./build.sh" >&2; exit 1; }
# A Windows adb.exe under WSL needs a Windows path.
apk_path="$APK"
case "$("$ADB" version 2>/dev/null)" in
    *'\'*) command -v wslpath >/dev/null && apk_path="$(wslpath -w "$APK")" ;;
esac

echo "Installing (watch the phone: MIUI may ask to confirm)..."
run install -r "$apk_path"

for p in RECEIVE_SMS READ_PHONE_STATE READ_CALL_LOG POST_NOTIFICATIONS; do
    run shell pm grant $PKG android.permission.$p && echo "granted $p" || echo "NOT granted: $p"
done
run shell dumpsys deviceidle whitelist +$PKG
run shell am start -n $PKG/.MainActivity >/dev/null

[ -f telegram.env ] || { echo "No telegram.env: app installed, Telegram not configured."; exit 0; }

value() { sed -n "s/^$1=//p" telegram.env | head -1 | tr -d "\r\"' "; }
token=$(value TOKEN); vodafone=$(value VODAFONE_CHAT); turkcell=$(value TURKCELL_CHAT)
# Strict formats, because these end up in a shell command on the phone.
[[ $token =~ ^[0-9]+:[A-Za-z0-9_-]+$ ]] || { echo "TOKEN missing or malformed" >&2; exit 1; }
for chat in "$vodafone" "$turkcell"; do
    [[ $chat =~ ^(-?[0-9]+|@[A-Za-z0-9_]+)$ ]] || { echo "A chat id is missing or malformed" >&2; exit 1; }
done

# Sent on stdin so the token does not appear in this machine's process list.
printf '%s\n' "am broadcast -f 32 -n $PKG/.ConfigReceiver \
--es bot_token '$token' --es chat_id '$vodafone' \
--es sim0_chat '$vodafone' --es sim0_label Vodafone \
--es sim1_chat '$turkcell' --es sim1_label Turkcell --ez test true" | run shell
