# NotYourJob（不归你管）

[简体中文](README_ZH.md) | English

> Break free from system restrictions on app permissions — 0 icons, 0 Activities, static scope, minimal `libxposed` API 102 module.

## What it does

On many Android devices, preinstalled and system apps have certain runtime permission switches (such as notifications, location, or other runtime permissions) greyed out and locked in System Settings so the device owner cannot turn them off.

**NotYourJob** is a minimal LSPosed (`libxposed` API 102) module designed for personal device ownership and Android permission-framework study:

- **Unlock locked toggles**: makes system-locked runtime permission and notification switches toggleable again in System Settings on your own rooted device; once revoked, the user's choice is persisted by the system just like for ordinary apps (`USER_SET`)
- **Zero bloat**: no launcher icon, no Activities, no settings UI, no background services, no ads
- **Static scope**: the scope is statically declared in module config (system framework plus the ColorOS notification center) — nothing to tick manually per app
- **Reversible and traceless**: the module itself never modifies persisted fixed flags in storage; disabling the module in LSPosed and rebooting restores native locked behavior
- **Modern API 102**: built on `io.github.libxposed:api:102.0.0` with `autoHotReload=true`, targeting Android 8.1+ (API 27+)

## How to use

Prerequisites: a rooted personal device with [LSPosed](https://github.com/LSPosed/LSPosed) (or a framework compatible with `libxposed` API 102).

1. Install the APK *(there is no launcher icon — this is intentional)*
2. Open **LSPosed → Modules → NotYourJob → Enable**
   *(scope is statically built in; no per-app selection is needed)*
3. Reboot the device
4. Open **System Settings → Apps** to manage previously greyed-out runtime permission / notification toggles

## Tested devices

| Device | ROM | SDK | Result |
|---|---|---|---|
| OPPO Reno 9 Pro (PGX110) | ColorOS 15 | 35 | Full chain verified |
| OnePlus Ace 6T (PLR110) | ColorOS 16 | 36 | Full chain verified, including notification center adaptation |

Identical verification content on both devices:

- Permission flag stripping takes effect: `SYSTEM_FIXED` no longer visible in `dumpsys package`
- Notification switches come back to life; after revocation, `USER_SET` is correctly written
- No resurrection across reboots: the user's revoked state (`granted=false`) persists after reboot
- Notification importance locks (app-level `fixedImportance` and channel-level default-app locks) fall as a cascade of the flag stripping
- Zero flag-tampering residue: the module never modifies persisted original fixed flags; disabling the module and rebooting restores the factory-locked state completely

The SDK 27–34 branches were implemented from a source-level investigation of ten AOSP releases (8.1 through 16), with a version matrix of class names, method signatures and parameter orders cross-checked, but have no real-device verification yet; when reporting issues on those versions, please attach the LSPosed log.

## Engineering trade-offs

- **Query-layer only, no writes to persisted fixed flags**: the module returns stripped results at the read-convergence point of permission flags, leaving the original fixed bits in persisted storage untouched (only your explicit revocations are persisted normally by the system as `granted=false` with `USER_SET`). Two properties follow: first, disabling the module and rebooting returns the device to its native locked state with nothing to clean up; second, even permissions you revoked while the module was active self-heal back to factory semantics at the next system OTA (fingerprint change triggers a default-grant re-evaluation). The whole behavior is reversible and traceless.
- **The 10000 boundary — platform identities stay locked**: Android app UIDs come in two segments. The regular segment (appId ≥ 10000) belongs to the owner's discretion, and the module removes every imposed lock there. The platform-identity segment (appId < 10000, e.g. SIM toolkit sharing `android.uid.phone`, engineering modes sharing `android.uid.system`) has permission state shared across the whole identity group; flipping one app's switch would ripple into the telephony stack or the platform itself. That is a genuine safety line, not an annoying overreach, and the module deliberately leaves it intact.
- **Anti-inlining on five chains only, hot paths exempt**: `system_server` is AOT-compiled; to prevent flag reads from being inlined into caller machine code, the module deoptimizes the callers of five behavior chains (query, revoke, grant, flag-write, boot-time restore). `checkPermission`-style paths that run thousands of times per second and read only grant bits are all exempt — zero performance tax.
- **Only names that never obfuscate are hooked**: every hook target is either an AOSP platform symbol (framework code is never obfuscated) or a vendor-kept readable symbol (preserved by R8 keep rules); obfuscated names are never hardcoded. When a target is not found, a WARN is logged and the step is skipped — the module would rather fail than crash `system_server`.
- **The verification bar is persisted state, not appearance**: the acceptance criterion is the authorization state actually flipping in `dumpsys package` (`granted=false` with `USER_SET` written), not the toggle merely looking clickable. The settings UI's grey-out decision and the server-side revocation rejection share the same flag-read chain, so one effective hook covers the whole chain.

## Honest boundaries & risks

- **System component stability**: many preinstalled system apps assume their default runtime permissions can never be revoked and do not handle `SecurityException`. Revoking permissions from critical system components may cause those apps or services to crash or malfunction until re-enabled.
- **Runs in `system_server`**: as with any `system_server` module, defects or unexpected OEM ROM modifications could theoretically cause boot loops — keep a recovery plan and backups before testing on a new ROM.
- **Platform-identity apps stay locked**: the greyed-out radios of shared-UID apps (SIM toolkit, engineering modes, etc.) on the permission page are the identity group's safety line; keeping them is intended native behavior, outside this module's scope.
- **OEM-specific extra protections & limited test devices**: during testing we observed that OEMs add extra vendor-side protections for certain permissions (for example, since ColorOS 16 the notification toggle page is rendered by a standalone notification center app with its own brand lock list, which this module has adapted for). Because the author's test devices are limited and all run **ColorOS**, vendor-protected permissions or ROM-specific UI lock logic on **other OEM ROMs** may not be unlocked/exempted out of the box — issue reports with LSPosed logs are welcome.
- **Non-runtime permissions**: `normal` permissions (such as `INTERNET`) and install-time `signature|privileged` permissions do not have runtime switches in Android Settings and are outside the scope of this module.
- **System OTA upgrades**: after a major system update, default grant policies may re-evaluate preinstalled packages' permission states; with the module enabled the user's revocation choices are respected, while with the module disabled an OTA self-heals permission states back to factory-locked semantics.

## Build from source

```bash
./gradlew :app:assembleRelease
```

The compiled APK is output under `app/build/outputs/apk/release/`.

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

Issues, compatibility reports, and suggestions are welcome via GitHub Issues. When reporting ROM compatibility issues, please attach the LSPosed log; the module prints a one-line deployment summary at boot (like `system server ready: hooks=5 deoptimized=19 sdk=36`), which directly reflects which hook points hit on the current ROM and is the most valuable single line for triage.

## ⭐ Support the Project

If this tiny module gave you back a bit of control over your own phone, consider giving it a ⭐ on GitHub.
