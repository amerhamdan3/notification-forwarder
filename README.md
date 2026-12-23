# Notification Forwarder

A small, self-hosted Android app that forwards **your own** phone's incoming
SMS messages, call events, and chosen app notifications to Telegram chats that
**you** control.

It's meant as a personal tool — for example, to read messages from a spare/backup
phone, a travel SIM, or an old device you keep at home, without having to pick it up.

---

## ⚠️ Important — read before installing

This app can access sensitive personal data: **incoming SMS, call logs, and
every notification** shown on the device. Because of that:

- **Only install this on a phone you own and control.** Installing an app that
  silently forwards messages, calls, and notifications onto **someone else's**
  phone without their knowledge and consent is **stalkerware** — it is unethical
  and illegal in most jurisdictions.
- Each user configures **their own** Telegram bot token and chat ID inside the
  app. The project ships with **no credentials** — nothing is sent anywhere
  until you enter your own details.
- Messages are sent to Telegram's servers over HTTPS. Review Telegram's privacy
  policy and decide whether that's acceptable for your data.

The authors provide this software "as is", with no warranty, and accept no
liability for misuse. See [LICENSE](LICENSE).

---

## Features

- **SMS** and **missed / rejected / incoming calls**, each labelled with the SIM it came on
- **One Telegram chat per SIM** (optionally a separate bot per SIM), plus a default chat
- **Offline queue with retry**: a message is removed only after Telegram accepts it
- **App notifications**: only from apps you choose; off by default
- No duplicate when the SMS app also shows a notification for a forwarded SMS
- Restarts after reboot; bot token excluded from backups

## Setup

### 1. Install

Take the APK from the [Releases](../../releases) page or build it, then:

```bash
adb install -r NotificationForwarder.apk
```

Installing with `adb` avoids Android 13's "Restricted setting" block. If you install
from a file manager instead: App info → ⋮ → **Allow restricted settings**.

Or let `./setup-phone.sh SERIAL` install, grant the permissions and, if a `telegram.env`
file is present (see the script header), configure the chats and send test messages.

### 2. Follow the in-app wizard

1. Create a bot with @BotFather and paste its token.
2. Enter a default chat ID and, per SIM, a chat ID and label. For a private chat,
   send the bot a message first; for a group, add the bot to it.
3. Save.
4. Grant SMS and call permissions. Optionally enable notification access and choose apps.
5. Do the "Keep it running" steps.
6. Start, then **Send Test Message**: the real result for each chat is shown.

### Xiaomi / MIUI

- **Autostart** on.
- Battery saver: **No restrictions**.
- Other permissions → **Service SMS** (OTP codes may otherwise never reach the app).

### Configure over adb (optional)

```bash
adb shell am broadcast -f 32 -n com.notificationforwarder/.ConfigReceiver \
  --es bot_token TOKEN --es chat_id DEFAULT \
  --es sim0_chat CHAT_A --es sim0_label Vodafone \
  --es sim1_chat CHAT_B --es sim1_label Turkcell --ez test true
```

The receiver requires the `DUMP` permission, which the adb shell has and other apps cannot get.
The token may end up in your shell history.

## Limits

- Delivery is at-least-once: if the app is killed mid-send, a message can arrive twice.
- Queued messages are dropped after 7 days or beyond 1000 entries.
- The live "incoming call" alert identifies the SIM on Android 12+ only; the missed or
  rejected follow-up reads it from the call log.
- App notifications carry no SIM and go to the default chat. RCS chat messages are not
  SMS: allow your messaging app if you want them.

## Building from source

Requirements: JDK 17, python3, and an Android SDK with **build-tools 33.0.2** and
**platform android-33** (set `ANDROID_HOME`).

```bash
./test.sh    # logic tests, no device needed
./build.sh
```

The script creates `debug.keystore` on first run. **Keep that file**: an APK signed with a
different key cannot update an installed app. CI builds use the `KEYSTORE_BASE64` repository
secret when set, and a throwaway key otherwise.

## License

[MIT](LICENSE)
