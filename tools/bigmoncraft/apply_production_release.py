#!/usr/bin/env python3
"""Install a prepared BigMonCraft release only while its backend is stopped."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import stat
import subprocess
import sys
import tempfile


def digest(data): return hashlib.sha256(data).hexdigest()


def replace_bytes(destination, content, mode):
    fd, name = tempfile.mkstemp(prefix=".vip-release-", dir=destination.parent)
    try:
        with os.fdopen(fd, "wb") as out:
            out.write(content); out.flush(); os.fsync(out.fileno()); os.fchmod(out.fileno(), mode)
        os.replace(name, destination)
    finally:
        if os.path.exists(name): os.unlink(name)


def main():
    root = Path(sys.argv[1]).resolve(strict=True)
    stage = Path(sys.argv[2]).resolve(strict=True)
    if subprocess.run(["tmux", "-S", "/tmp/tmux_shared", "has-session", "-t", "=bigmoncraft"],
                      stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0:
        raise RuntimeError("O backend ainda está em execução")
    configs = json.loads((stage / "config-manifest.json").read_text())
    originals = json.loads((stage / "jar-baseline.json").read_text())
    candidates = json.loads((stage / "jar-candidate.json").read_text())
    replacements = {"bigbangessentials-fabric-1.0.2.6+build.1582.jar": "bigbangessentials-fabric-1.0.2.6+build.1583.jar",
        "bigbanggyms-0.5.1.jar": "bigbanggyms-0.5.1.jar", "big-minecraft-addons-0.8.6.jar": "big-minecraft-addons-0.8.6.jar",
        "easyvip-fabric-1.6.1.jar": "easyvip-fabric-1.6.1.jar"}
    if set(originals) != set(replacements): raise ValueError("Manifesto de JARs inesperado")
    if set(candidates) != set(replacements.values()): raise ValueError("Manifesto de novos JARs inesperado")
    for name, expected in candidates.items():
        if digest((stage / name).read_bytes()) != expected: raise ValueError("JAR preparado foi alterado: " + name)
    mods = root / "mods"
    for name, expected in originals.items():
        f = mods / name
        if f.is_symlink() or not f.is_file() or digest(f.read_bytes()) != expected:
            raise ValueError("JAR ativo mudou desde a preparação: " + name)
    for name, entry in configs.items():
        f = root / name
        if f.is_symlink(): raise ValueError("Configuração é link: " + name)
        actual = digest(f.read_bytes()) if f.exists() else None
        if actual != entry["before_sha256"]: raise ValueError("Configuração mudou desde a preparação: " + name)
        if digest((stage / "after" / entry["file"]).read_bytes()) != entry["after_sha256"]:
            raise ValueError("Configuração preparada foi alterada: " + name)
    new_essentials = mods / replacements["bigbangessentials-fabric-1.0.2.6+build.1582.jar"]
    if new_essentials.exists(): raise ValueError("Já existe outro JAR com a nova versão")

    backup = stage / "rollback"
    backup.mkdir(mode=0o700)
    (backup / "mods").mkdir(mode=0o700)
    (backup / "sql").mkdir(mode=0o700)
    for name in originals: shutil.copy2(mods / name, backup / "mods" / name)
    for name in ("ftbchunks", "ftbteams"):
        f = root / "world" / name
        if f.is_dir() and not f.is_symlink(): shutil.copytree(f, backup / name, symlinks=True)
    for db in ("permissoes", "essentials", "easyvip"):
        with (backup / "sql" / (db + ".sql")).open("xb") as out:
            subprocess.run(["mysqldump", "--defaults-extra-file=" + str(root / "ops/sql" / (db + ".cnf")),
                "--single-transaction", "--skip-lock-tables", "--no-tablespaces", "bmc_ruinas_" + db], stdout=out, check=True)

    try:
        for name, entry in configs.items():
            f = root / name
            mode = stat.S_IMODE(f.stat().st_mode) if f.exists() else 0o644
            replace_bytes(f, (stage / "after" / entry["file"]).read_bytes(), mode)
        for old, new in replacements.items():
            mode = stat.S_IMODE((mods / old).stat().st_mode)
            replace_bytes(mods / new, (stage / new).read_bytes(), mode)
        (mods / "bigbangessentials-fabric-1.0.2.6+build.1582.jar").unlink()
    except BaseException:
        for name, entry in configs.items():
            f = root / name
            if entry["before_sha256"] is None:
                if f.exists(): f.unlink()
            else:
                mode = stat.S_IMODE(f.stat().st_mode) if f.exists() else 0o644
                replace_bytes(f, (stage / "before" / entry["file"]).read_bytes(), mode)
        for name in originals:
            old = backup / "mods" / name
            replace_bytes(mods / name, old.read_bytes(), stat.S_IMODE(old.stat().st_mode))
        if new_essentials.exists(): new_essentials.unlink()
        raise
    (stage / "installed.json").write_text(json.dumps({"mods": replacements, "configs": list(configs)}, indent=2) + "\n")
    print("Release instalada; backups de configuração, JARs, terrenos e três bancos preservados.")


if __name__ == "__main__":
    os.umask(0o077)
    main()
