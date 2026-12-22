# RcsUnblock

LSPosed module for Google Messages (Bugle) that overrides the `RcsFlags__mcc_mnc`
Phenotype flag so Bugle attempts Jibe RCS provisioning on carriers Google
hasn't allow-listed server-side.

## Why

Bugle's RCS activation path reads `RcsFlags__mcc_mnc` from its PhenotypePrefs
cache and checks the SIM's MCC-MNC against that list. Google keeps it empty
for carriers it hasn't enabled Jibe for (e.g. STC Saudi Arabia, `42001`).
Bugle then marks RCS as `DISABLED_VIA_FLAGS` and surfaces status code **1005**
in the UI. Direct Phenotype flag overrides (via `am broadcast` or direct
`flag_overrides` SQL insert) are silently filtered by GMS — only trusted
channels can push a value through.

This module skips the whole Phenotype layer by hooking
`android.app.SharedPreferencesImpl#getString(String, String)` in Bugle's
process and returning `42001` whenever the key is `RcsFlags__mcc_mnc`.
Whether Jibe accepts the provisioning request afterwards is a separate,
server-side decision.

## Build

GitHub Actions builds a release APK on every push. Download it from the
Actions run → **Artifacts** → `RcsUnblock-APK`.

Local build:

```
gradle :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

## Install

1. Install the APK
2. Enable it in LSPosed Manager → Modules
3. In its scope, confirm only `com.google.android.apps.messaging` is selected
4. Force-stop Google Messages
5. Open Google Messages, go to Settings → Chat features

LSPosed's Logs tab should show `[RcsUnblock] hook installed in com.google.android.apps.messaging`.

## Change the override value

Edit `app/src/main/java/com/islam/rcsunblock/RcsUnblock.java` and change
`OVERRIDE_VALUE` to your carrier's `MCC_MNC` (concatenated, no separator),
e.g. `310260` for T-Mobile USA, `42003` for Mobily SA.
