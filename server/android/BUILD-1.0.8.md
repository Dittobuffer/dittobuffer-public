<!--
  Copyright (C) Dittobuffer Contributors
  Copyright (C) chucny
  Copyright (C) gekkedavi

  This file is part of Dittobuffer. It is distributed under the GNU General
  Public License v3.0 (see LICENSE). The copyright notices in this file must
  be preserved in all copies, forks, and derivative works. Removing or
  altering these notices violates the license and copyright law.
-->

# Dittobuffer 1.0.8 Android build

Built 2026-11-30 from `mergesimulwork`, package `org.dittobuffer.mobile`.
This build replaces the 8.1 GiB XAPK with a small APK plus two imports.

## Artifacts

| file | bytes | sha256 |
|---|---:|---|
| `apk/built/Dittobuffer-1.0.8.apk` | 33,846,455 | `73822283273b8ec837361cb59ce7960a84c10744345154b05965334233a6793d` |
| `apk/built/payload.zip` | 8,494,365,296 | `d21d96966eabf9b834503ba20d683ce7b244a27edbaa8f8111bede29d7f8589f` |
| `apk/built/Dittobuffer-client.apk` | 198,452,059 | `8fdf7a6ddb1cb901c42c9f5bea66a31272ca8ee40813feb86c0b5e5c61e098eb` |

Version `1.0.8` (versionCode 9). The base APK is a normal APK, not an XAPK;
it carries only `assets/server-bootstrap.zip` (16.2 MiB). The previous base
was 249,277,347 bytes and the XAPK 8,743,526,576 bytes.

## payload.zip

- Zip64, stored entries, 21,019 entries, 8,489,004,914 bytes uncompressed.
- Built by `py make_payload_bundle.py` from `android/payload-parts/payload-1..5.zip`
  (the exact parts the 1.0.7 splits were made from).
- Includes `assets/pokemon`, `assets/avatar`, `assets/world`, `assets/static`,
  `assets/game-master`, `assets/client-runtime`, `assets/client-cache`,
  `builds/`, `data/static`, `data/maps` and `config/`.
- Excludes the game client APK, player databases, tile caches and personal
  machine exports.

## Import flow

1. Install `Dittobuffer-1.0.8.apk`.
2. On **Home**, tap **Import payload.zip**, pick the archive. A foreground
   service streams it into `getExternalFilesDir()/server`, shows progress in the
   notification and Home, checks for ~8.5 GB free space, skips byte-identical
   files (so re-import after an interruption resumes) and rejects zip-slip
   entries. On success it writes `payload.version` (`3-import`) and re-extracts
   the APK's authoritative `config/` tree.
3. Tap **Import client APK**, pick `Dittobuffer-client.apk`. The app validates
   the package (`org.librenlp.pokemongo.dev`), copies it to app-scoped external
   storage and opens the system installer.
4. Press **Start**. The server no longer auto-starts against an empty payload.

## Verification performed

- `PayloadZip` desktop harness (exact extractor source, JDK 21): nested paths,
  marker-entry protection, zip-slip rejection, unchanged-file skip, changed-file
  repair — passed.
- `java.util.zip.ZipInputStream` walked the real `payload.zip` end to end:
  21,019 entries, 8,489,004,914 bytes, all local headers readable across the
  4 GiB boundary — passed.
- The production `PayloadZip` extractor unpacked the real 8.5 GB archive on
  JDK 21: 21,019 files in 324 s, with `builds/m113-reviewed-assets.json`
  (52,335,853 bytes), `builds/m10-avatar-assets.json`, `data/maps/osm.xml`
  (12,505,965 bytes), `config/family.json`, the pokemon bundles, the recovered
  model cache and the client Unity cache all present — passed.
- Python `zipfile.testzip()` on `payload.zip`: `None` (all CRCs good), and the
  required asset paths (`assets/pokemon/bundles`, `assets/client-cache/UnityCache`,
  `builds/m113-reviewed-assets.json`, `builds/m10-avatar-assets.json`,
  `builds/m109-official-pokemon-cache`, `data/maps/osm.xml`, `config/family.json`,
  `assets/client-runtime`) are present — passed.
- `aapt2 dump badging`: `versionCode='9' versionName='1.0.8'` — passed.
- APK contains no `assets/client/`, payload split, or XAPK member — passed.
- `apksigner verify` and `unzip -t` on the APK — passed.
- APK manifest contains `ImportService` with `foregroundServiceType=dataSync` —
  passed.

## Not verified

No Android device was attached to this machine, so install, first import and
gameplay were **not** run. The on-device 8.5 GB extraction path is exercised by
the same `PayloadZip` code the JVM harness covers, but the SAF picker, foreground
service and notification flow still need a real phone pass.

## Rebuild

```
cd android
SKIP_PAYLOAD_ZIP=1 bash build.sh   # reuse apk/built/payload.zip
py make_payload_bundle.py          # only when the asset tree changed
```
