<div align="center">

[Tiếng Việt](README.md) · **English**

<img src="docs/en/hero.png" alt="HAVAEMGuard keeps push notifications working on HyperOS, even while the phone sleeps" />

<br><br>

[![Version](https://img.shields.io/github/v/release/havaem/HAVAEM-GUARD?label=version&color=0B57D0)](https://github.com/havaem/HAVAEM-GUARD/releases/latest)
[![Build APK](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/havaem/HAVAEM-GUARD/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-16244A.svg)](LICENSE)

### [Download the latest APK](https://github.com/havaem/HAVAEM-GUARD/releases/latest)

For Xiaomi, Redmi and POCO phones on the China ROM of HyperOS 3 / 4.<br>
No root or Shizuku needed.

</div>

## Why HAVAEMGuard?

To save battery, the China ROM of HyperOS freezes Google Play services when the screen is off. Push notifications (FCM) then arrive late or not at all. HAVAEMGuard keeps Google Play services exempt from those restrictions and reconnects FCM on its own.

## Features

| | |
|---|---|
| **Freeze protection** | Keeps Google Play services and the apps you choose on the exemption list and adds them back when HyperOS removes them. |
| **Sleep protection** | Keeps working from 23:00 to 07:59, when HyperOS 4 is stricter. |
| **FCM reconnect** | At the interval you choose (5 minutes to 12 hours), on unlock and after a network change. Each trigger can be turned off. |
| **Custom notification** | Change the title, text, icon and color; insert the check time and repair count; add buttons to reconnect, open diagnostics or turn off protection. |
| **Custom appearance** | 10 themes, including one that follows your wallpaper (Android 12 and later), a pure black background and the app's own text size. |
| **In-app updates** | Checks for a new version when you open the app, downloads it from GitHub Releases and installs it after you confirm. A nightly channel is available for early builds. |
| **Troubleshooting** | **Still missing notifications?** opens the exact settings to fix. |

## Screens

<table>
<tr>
<td align="center" width="33%"><img src="docs/en/screen-home.png" alt="Home page showing Protected" /></td>
<td align="center" width="33%"><img src="docs/en/screen-interval.png" alt="Choosing a check interval of 15 minutes, 30 minutes or 1 hour" /></td>
<td align="center" width="33%"><img src="docs/en/screen-notif.png" alt="Page for customizing the persistent notification" /></td>
</tr>
<tr>
<td align="center"><b>Status at a glance</b></td>
<td align="center"><b>An interval that suits your battery</b></td>
<td align="center"><b>A notification you can customize</b></td>
</tr>
</table>

### 10 color themes, light and dark

<img src="docs/en/themes.png" alt="Five of the ten HAVAEMGuard color themes" />

## Install

1. Download and install the APK from the [latest release](https://github.com/havaem/HAVAEM-GUARD/releases/latest).
2. Open the app and follow the **Quick setup** page.
3. Turn on **Autostart** and set battery to **No restrictions** for each app that should receive notifications.

The app follows your phone's language: Vietnamese on Vietnamese phones, English otherwise. You can change it in the app.

<details>
<summary>Does the phone say the app was built for an older Android version?</summary>

<br>

Install it from a computer with ADB:

```sh
adb install --bypass-low-target-sdk-block HAVAEMGuard-v1.0.N.apk
```

</details>

> [!IMPORTANT]
> Before uninstalling, turn off **Sleep protection** to remove the entries the app added to the system.

## Limits

- The app cannot read the FCM connection status. Check it under **Still missing notifications? → Open FCM diagnostics**.
- The app cannot help when HyperOS blocks the network for Google Play services or when **Sleep mode** turns the network off. Follow **Still missing notifications?** instead.
- If the phone rejects an update as "not compatible", install it with ADB as shown above.
- Second space and cloned apps are not supported.
- The app relies on undocumented Xiaomi behavior, so a HyperOS update may stop it from working.

## Build

Requires JDK 17 and Android SDK 35.

```sh
./gradlew :app:testReleaseUnitTest :app:assembleDebug
```

<details>
<summary>Signing and releases</summary>

<br>

To sign the release build (`:app:assembleRelease`), set these environment variables:

| Local | GitHub Secrets |
|---|---|
| `HAVAEMGUARD_KEYSTORE_FILE` | `SIGNING_KEYSTORE_BASE64` |
| `HAVAEMGUARD_KEYSTORE_PASSWORD` | `SIGNING_KEYSTORE_PASSWORD` |
| `HAVAEMGUARD_KEY_ALIAS` | `SIGNING_KEY_ALIAS` |
| `HAVAEMGUARD_KEY_PASSWORD` | `SIGNING_KEY_PASSWORD` (leave empty if it matches the keystore password) |

Development happens on `dev`. GitHub Actions builds, signs and publishes:

| Action | Result |
|---|---|
| Push to `dev` | Builds and runs tests, no release |
| Push a `nightly-*` tag | Nightly build (pre-release) |
| Merge `dev` into `main` | Tags `v1.0.N` and publishes a stable release |

```sh
# Set the alias once, then run "git nightly" to publish a nightly from dev
git config alias.nightly '!t=nightly-$(date +%Y%m%d-%H%M) && git tag "$t" dev && git push origin dev "$t"'
```

Changes to `.md` files or `docs/` alone do not start a build.

</details>

> [!WARNING]
> Do not raise `targetSdk 22`. Android only lets apps that target SDK 22 or lower write to Xiaomi's private lists.

## Credits

The HyperOS behavior was investigated by the community in [hyperos-fcm-fix](https://github.com/dingwen07/hyperos-fcm-fix), [Suzumori](https://github.com/27161433/Suzumori) and [hyperos-cn-notification-fix](https://github.com/Le0n1Dos/hyperos-cn-notification-fix).

Released under the [MIT](LICENSE) license.

<sub>Based on source code from [ReedGAOOO/FCMGuard-HyperOS](https://github.com/ReedGAOOO/FCMGuard-HyperOS).</sub>
