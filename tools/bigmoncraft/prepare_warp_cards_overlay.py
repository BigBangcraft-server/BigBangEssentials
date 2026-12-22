#!/usr/bin/env python3
"""Prepare an offline /warp presentation overlay. Never writes to the input JARs."""
import argparse
import hashlib
from pathlib import Path
import zipfile

BASELINE_SHA256 = '76417e41b630023dfe8595ca179484f22673e0eb676eafd94e64cf074355f7a7'
PREFIX = 'com/pedrodalben/bigbangessentials/menu/integration/teleportation/provider/'
CLASSES = {PREFIX + name + '.class' for name in (
    'GlobalWarpsMenuDataProvider', 'WarpMenuPresentation', 'WarpMenuPresentation$Display')}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--baseline', required=True, type=Path)
    parser.add_argument('--compiled', required=True, type=Path)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    if args.out.exists(): parser.error('Output already exists; choose a new isolated file.')
    if hashlib.sha256(args.baseline.read_bytes()).hexdigest() != BASELINE_SHA256:
        parser.error('Baseline differs from the reviewed BigMonCraft build 1598. Rebase and validate the current release.')
    with zipfile.ZipFile(args.compiled) as compiled:
        patch = {name: compiled.read(name) for name in CLASSES}
    with zipfile.ZipFile(args.baseline) as original:
        if any(name.upper().endswith(('.SF', '.RSA', '.DSA')) for name in original.namelist()):
            parser.error('Signed baseline requires its normal release signing process.')
        args.out.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(args.out, 'x', zipfile.ZIP_DEFLATED) as result:
            for info in original.infolist():
                result.writestr(info, patch.pop(info.filename, original.read(info.filename)))
            for name, data in patch.items(): result.writestr(name, data)
    with zipfile.ZipFile(args.baseline) as original, zipfile.ZipFile(args.out) as result:
        unchanged = set(original.namelist()) - CLASSES
        assert all(original.read(name) == result.read(name) for name in unchanged)
        assert set(result.namelist()) == set(original.namelist()) | CLASSES
    print('Only these presentation classes changed:')
    print('\n'.join(sorted(CLASSES)))
    print('SHA256:', hashlib.sha256(args.out.read_bytes()).hexdigest())


if __name__ == '__main__': main()
