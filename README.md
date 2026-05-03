# SMS Webhook Relay

[中文说明](README_zh.md)

SMS Webhook Relay is a small Android app that forwards matched incoming SMS messages to webhook URLs.



## Features

- Match SMS by sender text search
- Use `*` to match all senders
- Filter by SIM slot on dual-SIM devices
- Configure webhook URL, JSON payload template, and request headers
- Retry failed requests automatically
- Optional insecure SSL/TLS mode for private endpoints
- Foreground service notification with forwarded SMS count and service start time



## Android Version

The minimum supported version is Android 8.0.



## Permissions

The app requests the permissions needed for SMS forwarding and background reliability:

- SMS permission: receive incoming SMS messages
- Notification permission: show the foreground service notification
- Foreground service permission: keep the relay service running
- Boot completed permission: start the foreground service after reboot
- Ignore battery optimization: reduce background killing by the system
- Internet permission: send webhook requests

Android vendors, especially heavily customized ROMs, may still restrict background work. For important use cases, also allow background running/autostart for this app in your device's system settings when available.



## Sender Matching

Each relay rule has a sender filter.

- `*` matches every incoming SMS.
- Any other value is treated as a case-insensitive text search. If Android reports the SMS sender as a phone number, short code, or alphanumeric sender ID, the rule matches when that sender contains the configured text.
- All matching rules are executed. If several webhook rules match the same SMS, each matching webhook is called.

Examples:

- `1069` matches `106900123456`
- `95588` matches `95588`
- `1380` matches `+8613800138000`
- `pay` matches `PAYPAL`
- `*` matches all incoming SMS messages



## Webhook Payload

Default JSON template:

```json
{
  "from": "%from%",
  "text": "%text%",
  "timestamp": %timestamp%,
  "sim": "%sim%"
}
```

Available placeholders:

- `%from%`: SMS sender
- `%text%`: SMS body
- `%timestamp%`: app receive/processing time as a Unix timestamp in seconds
- `%sim%`: SIM slot string, for example `1`, `2`, or `undetected`

## Retry Behavior

Each matched SMS is sent once first, then retried up to the configured retry count. The default retry count is 10, so one SMS may be attempted up to 11 times.

The app retries server errors, timeouts, refused connections, and most temporary network I/O errors. It does not retry invalid URLs, HTTP 4xx responses, DNS lookup failures, SSL setup errors, or invalid request headers.

Retries use Android WorkManager exponential backoff, starting from about 10 seconds. Android may delay retries further depending on battery and background restrictions.



## Local Build

Use Android Studio or the Gradle wrapper with JDK 17 or newer.

```bash
./gradlew assembleDebug
```



## Privacy

The app does not use analytics, ads, crash reporting, or any server. SMS content is sent only to webhook URLs you configure.

See [PRIVACY.md](PRIVACY.md).



## License

MIT
