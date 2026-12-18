#!/usr/bin/env python3
"""Prepare, but do not install, BigMonCraft VIP configuration updates."""
import hashlib
import json
from pathlib import Path
import re
import sys
from waystones_costs import prepare as prepare_waystones


def digest(data):
    return hashlib.sha256(data).hexdigest()


def main():
    root = Path(sys.argv[1]).resolve(strict=True)
    stage = Path(sys.argv[2]).resolve(strict=True)
    before, after = stage / "before", stage / "after"
    before.mkdir(mode=0o700)
    after.mkdir(mode=0o700)
    paths = ["world/serverconfig/bigbangessentials/config.json", "config/ftbchunks-world.snbt",
             "config/waystones-common.toml", "config/bigminecraftaddons/missions.json",
             "config/bigminecraftaddons/dialogos.json", "world/serverconfig/bigbanggyms-vip-chunks.json"]
    manifest = {}
    for index, name in enumerate(paths):
        source = root / name
        original = source.read_bytes() if source.exists() else None
        if index != 5 and original is None: raise ValueError("Arquivo ausente: " + name)
        if original is not None: (before / str(index)).write_bytes(original)
        if index == 0:
            data = json.loads(original)
            data.setdefault("permissions", {})["restrictVipDefaults"] = True
            data.setdefault("teleportation", {}).setdefault("homeSettings", {})["homeTeleportDelay"] = 5
            updated = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()
        elif index == 1:
            text = original.decode()
            for key, value in (("max_claimed_chunks", "10"), ("max_force_loaded_chunks", "0"),
                    ("hard_team_claim_limit", "0"), ("hard_team_force_limit", "0"),
                    ("party_limit_mode", '"largest"'), ("force_load_mode", '"never"')):
                text, count = re.subn(rf'(?m)^(\s*{key}:\s*)[^\n]+', rf'\g<1>{value}', text)
                if count != 1: raise ValueError("Configuração FTB inesperada: " + key)
            updated = text.encode()
        elif index == 2:
            updated = prepare_waystones(original.decode()).encode()
        elif index == 3:
            data = json.loads(original)
            matches = {m["id"]: m for m in data["fixed"] if m.get("id") in ("insignia_planta", "licenca_porto")}
            if len(matches) != 2: raise ValueError("Marcos da licença não encontrados")
            matches["insignia_planta"]["hint"] = matches["insignia_planta"]["hint"].replace("7 espaços", "8 espaços")
            matches["licenca_porto"]["hint"] = "Deixe 8 espaços livres no inventário e fale com a pesquisadora em /warp laboratorio. Receba uma mochila básica e a licença para explorar o mundo."
            updated = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()
        elif index == 4:
            data = json.loads(original)
            if "visita.p02.sem_espaco" not in data or "visita.p02.licenca" not in data:
                raise ValueError("Diálogos da pesquisadora não encontrados")
            data["visita.p02.sem_espaco"] = "Pressione E para abrir o inventário e deixe oito espaços livres, contando a barra rápida. Fale comigo de novo para receber o kit, a mochila e a Licença de Explorador."
            if "mochila" not in data["visita.p02.licenca"].lower():
                data["visita.p02.licenca"] = data["visita.p02.licenca"].rstrip() + " Você recebeu uma mochila básica para a viagem."
            updated = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()
        else:
            data = json.loads(original) if original is not None else {}
            data["enabled"] = True
            updated = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()
        (after / str(index)).write_bytes(updated)
        manifest[name] = {"before_sha256": digest(original) if original is not None else None,
                          "after_sha256": digest(updated), "file": str(index)}
    (stage / "config-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print("Configurações preparadas; nenhum arquivo ativo foi alterado.")


if __name__ == "__main__":
    main()
