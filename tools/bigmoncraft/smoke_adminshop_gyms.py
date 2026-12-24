"""Focused AdminShopGate smoke. Run with codex-minecraft and unshare -Urn."""
import argparse
from decimal import Decimal
import hashlib
import json
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time
import zipfile

import ensaio_gemas_local as runner
import ensaio_vip_local as lab

DOCS = Path.home() / "Documentos"
GYMS = DOCS / "ChatGPT/bigbangcraft/cobblemon/correcao-pedestal-20261219/bigbanggyms-0.5.4.jar"
GYMS_SHA = "0da7e5685cd8b18d5e0d6dfe230dd667917bd3a123f154e805fe88ecce072b50"
FIX = DOCS / "Codex/sellall-20261224/gyms-fix-1614/bigbangessentials-fabric-1.0.2.6+build.1614.jar"
FIX_SHA = "d184ed45935e6aa2dda786365ecf8303f34d421371008eeeb43675b3773549b1"
CATALOG = {
    "version": 2,
    "stores": {"money": {"currency": "money", "title": "Smoke", "categories": ["blocks"]}},
    "categories": {"blocks": {"title": "Blocos", "icon": "minecraft:stone", "order": 1}},
    "products": {"blocks_12": {
        "store": "money", "category": "blocks", "displayName": "Pedra", "itemId": "minecraft:stone",
        "quantity": {"defaultQuantity": 1, "options": [1, 7], "max": 64},
        "price": {"buy": 0.72, "sell": 0.11, "dynamic": {"enabled": False}},
        "buyEnabled": True, "sellEnabled": True, "stock": -1, "limit": -1, "order": 1,
    }},
}


def sha(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def require(ok, detail):
    if not ok:
        raise RuntimeError(detail)


def verify(path, expected, mod):
    require(sha(path) == expected, f"SHA-256 incorreto para {path}")
    with zipfile.ZipFile(path) as jar:
        info = json.loads(jar.read("fabric.mod.json"))
    require(info["id"] == mod, info["id"])
    return info["version"]


class Smoke:
    def __init__(self, args):
        self.args = args
        self.out = args.out
        self.log = args.out / "console.log"
        self.steps = {}

    def prepare(self, root, source, client, cp):
        mods = root / "mods"
        shared = client / "mods"
        shared.mkdir()
        shutil.copyfile(self.args.gyms, mods / "gyms.jar")
        self.versions = {
            "bigbanggyms": verify(mods / "gyms.jar", GYMS_SHA, "bigbanggyms"),
            "bigbangessentials": verify(mods / self.args.jar.name, self.args.sha256, "bigbangessentials"),
        }
        for prefix in ("fabric-api", "Cobblemon-fabric", "fabric-language-kotlin", "cobblemon-multi-battle",
                       "architectury", "cloth-config", "ftb-library", "ftb-chunks", "ftb-teams",
                       "CobbleDollars", "rctmod", "rctapi", "ForgeConfigAPIPort", "owo-lib"):
            path, = source.glob(prefix + "-*.jar")
            shutil.copyfile(path, shared / path.name)
            if prefix != "fabric-api":
                shutil.copyfile(path, mods / path.name)
        (root / "world/serverconfig/bigbangessentials/adminshop.yml").write_text(json.dumps(CATALOG))
        work = root / "probe"
        work.mkdir()
        with zipfile.ZipFile(next(mods.glob("fabric-api-*.jar"))) as api:
            for name in api.namelist():
                if name.startswith(("META-INF/jars/fabric-api-base-", "META-INF/jars/fabric-lifecycle-events-v1-")):
                    (work / Path(name).name).write_bytes(api.read(name))
        libs = [lab.INTERMEDIARY, *cp, *work.glob("*.jar"), mods / self.args.jar.name]
        subprocess.run(["javac", "-proc:none", "--release", "21", "-cp", ":".join(map(str, libs)),
                        "-d", work, Path(__file__).with_name("GymShopProbe.java")], check=True)
        with zipfile.ZipFile(mods / "smoke.jar", "w") as jar:
            jar.writestr("fabric.mod.json", json.dumps({"schemaVersion": 1, "id": "shop_smoke", "version": "1",
                "environment": "server", "entrypoints": {"main": ["lab.GymShopProbe"]}}))
            jar.write(work / "lab/GymShopProbe.class", "lab/GymShopProbe.class")
        (self.out / "SHA256SUMS").write_text("".join(
            f"{sha(p)}  {p.name}\n" for p in sorted(mods.glob("*.jar"))))

    def ready(self, log, server, cmd):
        lab.wait(log, "BigBangGyms •", timeout=45, process=server)
        lines = log.read_text().splitlines()
        for mod, version in self.versions.items():
            require(any(line.strip() == f"- {mod} {version}" for line in lines), f"Runtime divergente {mod}")
        cmd("lp group default permission set bigbangessentials.adminshop.money true")

    def exercise(self, root, server, display, cmd, snap):
        client = self.out / "client.log"

        def action(name):
            marker = "GYM_SHOP " + name + " "
            pos = lab.nlines(self.log)
            pending = root / "next"
            pending.write_text(name)
            pending.rename(root / "gym-action")
            return lab.wait(self.log, marker, pos, 12, server).split(marker, 1)[1].strip()

        def check_state(label, amount, count):
            balance = Decimal(action("balance"))
            pos = lab.nlines(self.log)
            cmd("data get entity GemasLab Inventory")
            inv = lab.wait(self.log, "entity data: ", pos, 5, server).split("entity data: ", 1)[1]
            self.steps[label] = dict(balance=str(balance), inventory=inv)
            (self.out / "states.json").write_text(json.dumps(self.steps, indent=2))
            require(balance == amount, f"{label}: {balance} != {amount}")
            expected = '[{count: %d, Slot: 0b, id: "minecraft:stone"}]' % count if count else "[]"
            require(inv == expected, f"{label}: {inv} != {expected}")

        def review(command):
            lab.client_input(display, text=command)
            time.sleep(1)
            if command == "/shop":
                runner.click(display, 4)
                time.sleep(1)
            runner.click(display, 4)
            snap(command[1:] + "-review")

        def confirm(message, label):
            pos = lab.nlines(client)
            runner.click(display, 16, rows=3)
            lab.wait(client, message, pos, 12, server)
            snap(label)
            lab.client_input(display, key="Escape")
            time.sleep(.6)

        require(action("fund") == "COMPLETED", "Crédito de teste recusado")
        cmd("give GemasLab minecraft:stone 7")
        start = Decimal(action("balance"))
        require(start >= 10, "Saldo inicial insuficiente")
        check_state("before", start, 7)
        review("/shop")
        require(action("lock") == "true", "Não foi possível entrar na trava")
        for op in ("BUY", "SELL"):
            require(action(op) == "false Aguarde o fim da partida.", f"Gyms não vetou {op}")
            check_state("locked-" + op, start, 7)
        confirm("Aguarde o fim da partida.", "locked-shop")
        check_state("locked-shop", start, 7)
        review("/sellall")
        confirm("Aguarde o fim da partida.", "locked-sellall")
        check_state("locked-sellall", start, 7)
        require(action("unlock") == "true", "Não foi possível retirar a trava")
        review("/sellall")
        confirm("Venda concluída", "unlocked")
        check_state("unlocked-sellall", start + Decimal("0.77"), 0)
        require(action("BUY").startswith("true "), "Compra unitária rejeitada")
        check_state("unlocked-BUY", start + Decimal("0.05"), 1)
        require(action("SELL").startswith("true "), "Venda unitária rejeitada")
        check_state("unlocked-SELL", start + Decimal("0.16"), 0)
        require(server.poll() is None, "Servidor encerrado")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("out", type=Path, help="Pasta nova de evidências")
    parser.add_argument("--jar", type=Path, default=FIX)
    parser.add_argument("--sha256", default=FIX_SHA)
    parser.add_argument("--gyms", type=Path, default=GYMS)
    args = parser.parse_args()
    verify(args.jar, args.sha256, "bigbangessentials")
    verify(args.gyms, GYMS_SHA, "bigbanggyms")
    require(socket.if_nameindex() == [(1, "lo")], "Use unshare -Urn")
    subprocess.run(["ip", "link", "set", "lo", "up"], check=True)
    args.out.mkdir(parents=True, exist_ok=False)
    with (args.out / "java.log").open("w") as log:
        subprocess.run(["java", "-version"], stderr=log, check=True)
    with tempfile.TemporaryDirectory(prefix="adminshop-gyms-") as tmp:
        runner.run(Path(tmp), args.jar, args.out, scenario=Smoke(args))
    print("PASS AdminShopGate", args.sha256, args.out)
