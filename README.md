# Telegram Backup App

Telegram Backup App is an Android application that sends selected device events and backups to a Telegram chat through a Telegram bot.

> **Use responsibly:** This app can access sensitive device data and can hide its launcher icon. Use it only on devices you own or are authorized to administer. Obtain explicit consent before collecting data.

## Features

- Uploads existing and newly added gallery images to Telegram
- Excludes configured folders such as WhatsApp Images, Messenger, and Telegram Images
- Uploads call logs, contacts, SMS events, app lists, battery alerts, Wi-Fi/Bluetooth events, and device status
- Forwards received SMS and incoming call alerts
- Supports Telegram commands for location, camera capture, ringing, locking, muting, status, call logs, installed apps, SMS sending, and icon visibility
- Supports a secondary Telegram chat ID
- Uses Room to track uploaded media and avoid duplicate uploads
- Uses WorkManager for health checks and periodic retries
- Supports Android device-admin setup

## Requirements

- Android 7.0 (API 24) or newer
- Android Studio or JDK 17
- Android SDK Platform 34
- A Telegram bot and Telegram chat ID
- Internet access on the device

## Telegram Setup

1. Create a bot with [BotFather](https://t.me/BotFather).
2. Copy the bot token.
3. Replace `BOT_TOKEN` in `app/src/main/java/com/example/telegrambackup/Config.kt` or configure a runtime bot token through the app's protected token settings screen.
4. Start a conversation with the bot and open the app.
5. Enter your Telegram chat ID and optional secondary chat ID during setup.
6. Grant the permissions shown by Android and confirm the device-admin and battery-optimization prompts.

The primary chat ID is saved as `telegram_chat_id`. The app only processes Telegram commands sent by this chat ID.

## Building

Build from the project root:

```bash
gradle assembleDebug
```

The debug APK is created at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

You can also open the project in Android Studio and run the `app` configuration on a device or emulator.

## GitHub Actions

The repository includes workflows that build the debug APK:

- `.github/workflows/android.yml`
- `.github/workflows/build.yml`

Both workflows use JDK 17 and can be run manually or from repository pushes, depending on the workflow trigger.

## Permissions

The app requests the Android permissions needed for its features, including:

- Media and storage
- SMS and phone/call log
- Camera
- Location
- Contacts
- Bluetooth
- Device admin
- Foreground services
- Battery optimization exemption

Do not grant permissions that are unnecessary for your intended use. Android controls remain available in system settings.

## Telegram Commands

The authorized Telegram chat can send:

```text
/locate
/photo
/photo front
/photo back
/ring
/lock
/status
/calllog
/apps
/sms <number> <message>
/mute
/unmute
/hide
/showicon
/wipe CONFIRM
/help
```

The `/wipe CONFIRM` command performs a permanent device factory reset through Android DevicePolicyManager and should be used only for authorized device recovery scenarios.

## Security

- Do not commit Telegram bot tokens or other credentials.
- Rotate a bot token immediately if it may have been exposed.
- Restrict the app to one trusted Telegram chat ID.
- Review the permissions and receivers in `app/src/main/AndroidManifest.xml` before installation.
- Device-admin access should be tested and revoked through Android system settings if no longer needed.
