# NotYourJob（不关你事）

[简体中文](README_ZH.md) | English

> Break free from system restrictions on app permissions — 0 icons, 0 Activities, static scope, minimal `libxposed` API 102 module.

## What it does

On many Android devices, preinstalled and system apps have certain runtime permission switches (such as notifications, location, or other runtime permissions) greyed out and locked in System Settings so the device owner cannot turn them off.

**NotYourJob** is a minimal LSPosed (`libxposed` API 102) module designed for personal device ownership and Android permission-framework study:

- **Unlock locked toggles**: makes system-locked runtime permission and notification switches toggleable again in System Settings on your own rooted device
- **Zero bloat**: no launcher icon, no Activities, no settings UI, no background services, no ads
- **Fixed minimal scope**: statically scoped to `system` (`staticScope=true`) — nothing to tick manually per app
- **Reversible by design**: underlying persisted system definitions are not overwritten; disabling the module in LSPosed and rebooting restores native locked behavior
- **Modern API 102**: built on `io.github.libxposed:api:102.0.0` with `autoHotReload=true`, targeting Android 8.1+ (API 27+)

## How to use

Prerequisites: a rooted personal device with [LSPosed](https://github.com/LSPosed/LSPosed) (or a framework compatible with `libxposed` API 102).

1. Install the APK *(there is no launcher icon — this is intentional)*
2. Open **LSPosed → Modules → NotYourJob → Enable**
   *(scope is statically locked to `system`; no per-app selection is needed)*
3. Reboot the device
4. Open **System Settings → Apps** to manage previously greyed-out runtime permission / notification toggles

## Honest boundaries & risks

- **System component stability**: many preinstalled system apps assume their default runtime permissions can never be revoked and do not handle `SecurityException`. Revoking permissions from critical system components may cause those apps or services to crash or malfunction until re-enabled.
- **Runs in `system_server`**: as with any `system_server` module, defects or unexpected OEM ROM modifications could theoretically cause boot loops — keep a recovery plan and backups before testing on a new ROM.
- **OEM UI hard-coding**: if an OEM's own Settings app hard-codes package names in its UI to disable switches independently of Android framework flags, those UI-only restrictions may remain unaffected.
- **Non-runtime permissions**: `normal` permissions (such as `INTERNET`) and install-time `signature|privileged` permissions do not have runtime switches in Android Settings and are outside the scope of this module.
- **System OTA upgrades**: system updates may re-evaluate default permission policies for preinstalled packages.

## Build from source

```bash
./gradlew :app:assembleRelease
```

The compiled APK is output under `app/build/outputs/apk/release/`.

## Related projects (The Trilogy)

- **[BehaveYourself（管好自己）](https://github.com/Huai-Tian/BehaveYourself)** — One-tap Quick Settings kill-switches for camera & microphone (no root, powered by Shizuku)
- **[DoNotComplain（不许抱怨）](https://github.com/Huai-Tian/DoNotComplain)** — Silences in-app "please enable notifications" nags when you turned notifications off
- **NotYourJob（不关你事）** — This repository

## ⚖️ Disclaimer

- **Purpose Limitation**:
  This project is intended for **personal device customization, Android permission-framework research, and educational purposes** only. Do not use this project on managed/corporate devices to violate organizational policies, or for any illegal purpose.

- **System Stability & Usage Risk Warning**:
  This module operates inside `system_server`, and revoking permissions from preinstalled or core system components may cause app crashes, missing system notifications, broken features, or boot loops requiring recovery intervention. You should assess the impact and maintain backups before use. The developer and contributors **are not responsible for any system instability, data loss, missed notifications, or other losses** arising from use of this software.

- **No Warranty**:
  This software is provided under the terms of its license (GPL-3.0), **without any express or implied warranties**, including but not limited to the warranties of merchantability, fitness for a particular purpose, and non-infringement.

- **Compatibility Disclaimer**:
  This software **does not guarantee full compatibility with all Android versions, OEM ROMs, or Xposed framework implementations**. The developer assumes no responsibility for functional issues or losses caused by system updates, ROM modifications, framework changes, or other uncontrollable factors.

- **Limitation of Liability**:
  To the fullest extent permitted by applicable law, **in no event shall the author or contributors be liable** for any direct, indirect, incidental, special, or consequential damages arising out of or in connection with the use or inability to use this software, even if advised of the possibility of such damages.

- **User Responsibility**:
  Users assume all legal responsibilities arising from the use of this project.

- **Final Interpretation**:
  The final interpretation of this disclaimer belongs to the author of this project.

## 🚫 Non-Commercial Statement

This project was started by the developer out of personal interest and is **non-commercial** in nature:

- **Permanently free**: no paid features, memberships, subscriptions, or in-app purchases
- **No sponsorship channels**: the author has never opened sponsorship channels and accepts no donations of any kind
- **Research & personal-use oriented**: positioned as a personal device customization utility and Android framework research project, not a commercial product

**License is GPL-3.0 only — no commercial exceptions.** This project is offered under the terms of the GPL-3.0 (see [LICENSE](LICENSE)), and **every use must comply with that license in full**. What GPL requires — source availability and the same license for derivatives — is exactly what it means to use this project. **Commercial use that cannot accept GPL terms does not have the author's authorization**: the author does not offer, and will not negotiate, dual licensing, commercial exceptions, or proprietary redistribution. Reselling builds for profit while ignoring GPL obligations is copyright infringement.

- **Attribution and statement integrity**:
  Redistribution of unmodified builds is permitted only together with this statement and proper attribution. **Removing, altering, or obscuring this non-commercial statement when redistributing is prohibited.**
- **Official channels only**:
  Obtain this module **only** from this repository (GitHub) or its official Releases. Builds from any other source are unofficial, unverified, and used entirely at the downloader's own risk. The developer assumes no responsibility for any issues arising from unofficial sources, and **reserves the right to pursue legal remedies against violations of the above terms**.

## 💬 Feedback

Issues, compatibility reports, and suggestions are welcome via GitHub Issues. When reporting ROM compatibility issues, please attach the LSPosed log.

## ⭐ Support the Project

If this tiny module gave you back a bit of control over your own phone, consider giving it a ⭐ on GitHub.
