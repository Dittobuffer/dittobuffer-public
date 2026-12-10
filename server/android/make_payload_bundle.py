#!/usr/bin/env python3
# Copyright (C) Dittobuffer Contributors
# Copyright (C) chucny
# Copyright (C) gekkedavi
#
# This file is part of Dittobuffer. It is distributed under the GNU General
# Public License v3.0 (see LICENSE). The copyright notices in this file must
# be preserved in all copies, forks, and derivative works. Removing or
# altering these notices violates the license and copyright law.

"""Merge the payload parts into one importable payload.zip.

The APK ships only the server bootstrap. The game payload is distributed as a
single Zip64 archive and imported once through the app's **Import payload.zip**
button. Entries are stored, not re-compressed: the parts already hold the exact
asset bytes and a stored archive streams quickly on the phone.

Usage: py make_payload_bundle.py [--parts DIR] [--out FILE]
"""
import argparse
import hashlib
import json
import sys
import zipfile
from datetime import datetime, timezone
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
DEFAULT_PARTS = REPO / "android" / "payload-parts"
DEFAULT_OUT = REPO / "apk" / "built" / "payload.zip"
MANIFEST = "payload.manifest.json"


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--parts", default=str(DEFAULT_PARTS))
    parser.add_argument("--out", default=str(DEFAULT_OUT))
    args = parser.parse_args()
    parts = sorted(Path(args.parts).glob("payload-*.zip"))
    target = Path(args.out)
    if not parts:
        print("no payload-*.zip in " + str(args.parts), file=sys.stderr)
        print("run android/make_payload.py first, or point --parts at the packed parts",
              file=sys.stderr)
        return 1
    target.parent.mkdir(parents=True, exist_ok=True)
    temporary = target.with_suffix(".zip.tmp")
    temporary.unlink(missing_ok=True)
    entries = 0
    total = 0
    try:
        with zipfile.ZipFile(temporary, "w", zipfile.ZIP_STORED, allowZip64=True) as out:
            for part in parts:
                print("merging", part.name, flush=True)
                with zipfile.ZipFile(part) as source:
                    for info in source.infolist():
                        if info.is_dir():
                            continue
                        entry = zipfile.ZipInfo(info.filename, date_time=info.date_time)
                        entry.compress_type = zipfile.ZIP_STORED
                        entry.external_attr = info.external_attr
                        entry.create_system = info.create_system
                        with source.open(info) as src, out.open(entry, "w") as dst:
                            while chunk := src.read(1 << 22):
                                dst.write(chunk)
                        entries += 1
                        total += info.file_size
            manifest = {
                "format": "dittobuffer-payload",
                "version": 1,
                "package": "org.dittobuffer.mobile",
                "entries": entries,
                "bytes": total,
                "parts": [part.name for part in parts],
                "built": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            }
            out.writestr(MANIFEST, json.dumps(manifest, indent=2) + "\n")
        temporary.replace(target)
    except Exception:
        temporary.unlink(missing_ok=True)
        raise
    print("%-32s %7.2f GiB  %d files" % (target.name, target.stat().st_size / 1073741824, entries))
    print("sha256 " + sha256(target))
    return 0


if __name__ == "__main__":
    sys.exit(main())
