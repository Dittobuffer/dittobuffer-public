<!--
  Copyright (C) Dittobuffer Contributors
  Copyright (C) chucny
  Copyright (C) gekkedavi

  This file is part of Dittobuffer. It is distributed under the GNU General
  Public License v3.0 (see LICENSE). The copyright notices in this file must
  be preserved in all copies, forks, and derivative works. Removing or
  altering these notices violates the license and copyright law.
-->

# Dittobuffer 1.0.7 Android build

Built 2026-11-26 from `mergesimulwork`, package `org.dittobuffer.mobile`.

## Artifact

```
apk/built/Dittobuffer-1.0.7.xapk
bytes    8,743,526,576  (8.14 GiB)
sha256   1e9ddf1c4de167a6635e4aabd89b288275185336402e77d02ac1272914f97e13
version  1.0.7 (versionCode 8)
```

The XAPK is a Zip64 archive with `manifest.json`, `info.json`, `README.txt`,
`icon.png`, `base.apk` and `payload1.apk` … `payload5.apk`. Every member is
stored; no payload bytes are re-compressed.

## Base and split hashes

| file | bytes | sha256 |
|---|---:|---|
| `base.apk` (`dittobuffer-mobile-base.apk`) | 249,277,347 | `c3f8aac96737138e98a6358039f4eb699029e36bdbe0c33e22871e963cc5ae62` |
| `payload1.apk` | 1,800,642,972 | `170e6f35f9165a0356905890180bacda0ef28816e5e4524f08bf77dd738376b8` |
| `payload2.apk` | 1,706,770,844 | `d511bf12b4ee22b2a81c13fc4ed2182838b32ef8791ca7aa0885f713eb05a14b` |
| `payload3.apk` | 1,800,118,684 | `5cec1555f3cc97a302be8b7ac3a15b68d74e4c95928a027d32b9bb66347ee41d` |
| `payload4.apk` | 1,800,892,828 | `4d735c311effc2025dfd26d79682c0779cfeb5c95b8f2300611027353c58e888` |
| `payload5.apk` | 1,385,779,612 | `767c109e70593d15ffe653b062a24ab39ec1163b4e3b9a224ba861a345112183` |

The XAPK contains the exact base bytes above: the `base.apk` member hash equals
the local base hash. All six APKs carry the same debug signer:

```
SHA-256 207b4e1e311f0fc6e2e6ad7ed39660a3d4ee6576b5600262202947906e6ac0fc
```

## What changed in this build

- The admin **Map & spawns** tab now exposes the rotating wild-spawn algorithm
  as slider controls: density, refresh, level and IV bands, shiny odds,
  alternate-form weight, generation window and an explicit legendary/mythical/
  Ultra Beast opt-in with its own weight.
- Formal presets (Balanced, Dense, Quiet, Shiny focus, Rare forms) load values
  without saving; the operator reviews the live metrics and presses **Save
  algorithm**.
- Manual spawns use sliders for level, ATK/DEF/STA IVs, count, radius and
  lifetime, with Perfect/Great/Randomize IV shortcuts and a radius ring on the
  map.
- The panel is bundled in `server-bootstrap.zip` inside the base APK. The
  Android app's **Admin** tab is the same phone-local panel, so the new sliders
  are available on both the desktop server and the phone.
- `random_spawns` gained `generation_min`, `generation_max`, `allow_legendary`
  and `legendary_weight`; `shiny_rate` and `special_weight` are now editable
  from the panel.
- `/api/spawn-settings` also returns `defaults` for a safe reset.

## Verification performed

* `python -m py_compile` on the modified Python modules — passed.
* Inline admin JavaScript parsed by `node --check` — passed.
* Bootstrap inside the final base APK contains the new `admin_ui.html`,
  `random_spawns.py` and `config/family.json` fields — passed.
* `aapt2 dump badging` reports `versionCode='8' versionName='1.0.7'` for the
  base and for splits `payload1` … `payload5` — passed.
* `apksigner verify` on the base and every payload — passed.
* XAPK `zipfile.testzip()` — `None` (all CRCs good).
* `manifest.json` and `info.json` list package `org.dittobuffer.mobile`,
  version `1.0.7`, code `8` and all six split entries — passed.
* XAPK `base.apk` member SHA-256 equals the local base SHA-256 — passed.

Android installation, first-run unpacking and gameplay were **not** run in this
pass. Do not claim device verification from this build report.

## Install

Open `apk/built/Dittobuffer-1.0.7.xapk` with a Zip64/split-aware XAPK installer.
The payload splits live inside the archive; the retained
`dittobuffer-mobile-base.apk` is the signed base for inspection.
