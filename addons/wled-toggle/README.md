# WLED Toggle

A silent, one-press On/Off toggle for a [WLED](https://kno.wled.ge) ESP32 light on your wireless network. Tapping the top-bar lightbulb button sends `POST /json/state` (`{"on":"t","v":true}`) in the background with no popup window.

The WLED IP or hostname is configured from **Launcher Settings** (via `SettingsActivity`, `com.cleanyourtv.wledtoggle.SETTINGS`) or pushed over ADB.

## Setup

Open **Settings -> Launcher Settings -> TV Light (WLED)** (or hold OK on the top-bar lightbulb button), enter your WLED controller's IP address or hostname (for example `192.168.1.50`), and select **Save** or **Save & Test Toggle**. You can also push a config file over ADB:

```bash
echo '{"url": "http://192.168.1.50"}' > backup/wled-toggle.json
```

and write it to `content://com.cleanyourtv.wledtoggle.config/config.json`.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | Sends power toggle and state requests to your local WLED ESP32 over Wi-Fi (`http://<address>/json/state`), and nothing else: no telemetry, no update checks, no ads. |

Plain `http://` is allowed (`res/xml/network.xml`) because WLED controllers on a home LAN serve HTTP. `ConfigProvider` requires `WRITE_SECURE_SETTINGS` so only the ADB shell can push a config file. No background service, accounts or third-party libraries.

## Build and install

JDK 17 and Android SDK platform 34 with build-tools 34.0.0:

```bat
cd addons\wled-toggle
gradlew.bat assembleRelease
```

Run JVM unit tests:

```bat
gradlew.bat testReleaseUnitTest
```
