#!/usr/bin/env python3
"""Disposable, loopback-only Fabric/LuckPerms smoke test with a non-OP player.

Run under codex-minecraft. The parent stages only runtime libraries and mod JARs,
then a private network namespace contains the server and client. No production
configuration, world, accounts, purchases or database are copied.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
import uuid
import zipfile
import ctypes
import select

REMOTE = "brainiac:/home/brainiac/modded/bigmoncraft-ruinas"
BOT_MODULES = "/home/pedro/Documentos/java/BigBangDungeon/local/bots/node_modules"
PLAYER = "BmcVipLab"
COBBLEMON = Path("/home/pedro/Documents/curseforge/minecraft/Instances/BigMonCraft - O inicio/mods/Cobblemon-fabric-1.8.4+1.21.1.jar")
GAME_MODS = COBBLEMON.parent
FTB_MODS = ("ftb-chunks-fabric-2101.1.25.jar", "ftb-teams-fabric-2101.1.12.jar",
    "ftb-library-fabric-2101.1.41.jar", "ftb-xmod-compat-fabric-21.1.15.jar",
    "architectury-13.0.12-fabric.jar", "cobblemon-multi-battle-1.2.0-1.21.1.jar",
    "rctmod-fabric-1.21.1-0.19.2-beta.jar", "rctapi-fabric-1.21.1-0.16.2-beta.jar",
    "ForgeConfigAPIPort-v21.1.6-1.21.1-Fabric.jar")
BACKPACK_MODS = ("owo-lib-0.12.15.4+1.21.jar", "sophisticatedbackpacks-1.21.1-3.23.4.3.106.jar",
    "sophisticatedcore-1.21.1-1.2.9.21.168.jar", "ForgeConfigAPIPort-v21.1.6-1.21.1-Fabric.jar",
    "cloth-config-15.0.166-fabric.jar")
INTERMEDIARY = Path("/home/pedro/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-intermediary/1.21.1-loom.mappings.1_21_1.layered+hash.2198-v2/minecraft-merged-intermediary-1.21.1-loom.mappings.1_21_1.layered+hash.2198-v2.jar")
MISSIONS = Path("/home/pedro/.codex/worktrees/bmc-mochila/BigMinecraftAddons/season/porto/missions.json")
LAB_MOD = r'''package bmclab;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.class_2170;
import com.pedrodalben.bigminecraftaddons.mission.Missions;
public final class LabEntrypoint implements ModInitializer {
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
        {
            dispatcher.register(class_2170.method_9247("bmc_lab_visit")
                .requires(source -> source.method_9259(2))
                .executes(ctx -> { boolean result = Missions.visitNpc(ctx.getSource().method_9207(), "p02");
                    System.out.println("[BMC_LAB] researcher interaction=" + result); return result ? 1 : 0; }));
            dispatcher.register(class_2170.method_9247("bmc_lab_league_start")
                .requires(source -> source.method_9259(2))
                .executes(ctx -> { ctx.getSource().method_9207().method_5780("bbg_league_active");
                    System.out.println("[BMC_LAB] league enabled"); return 1; }));
            dispatcher.register(class_2170.method_9247("bmc_lab_league_end")
                .requires(source -> source.method_9259(2))
                .executes(ctx -> { ctx.getSource().method_9207().method_5738("bbg_league_active");
                    System.out.println("[BMC_LAB] league disabled"); return 1; }));
        });
    }
}'''

def make_lab_mod(lab, addons_jar):
    """Build a test-only admin command against intermediary names; never install this mod."""
    work = lab / "lab-compile"
    work.mkdir()
    api = lab / "mods/fabric-api-0.116.19-1.21.1.jar"
    with zipfile.ZipFile(api) as source:
        modules = [n for n in source.namelist() if n.startswith("META-INF/jars/fabric-command-api-v2-")
                   or n.startswith("META-INF/jars/fabric-api-base-")]
        assert len(modules) == 2
        for name in modules: (work / Path(name).name).write_bytes(source.read(name))
    source_file = work / "LabEntrypoint.java"
    source_file.write_text(LAB_MOD)
    cp = (lab / "runtime/classpath.txt").read_text().strip()
    cp += ":" + ":".join(str(p) for p in [INTERMEDIARY, addons_jar.resolve(), *work.glob("*.jar")])
    subprocess.run(["javac", "-proc:none", "--release", "21", "-cp", cp, "-d", str(work), str(source_file)], cwd=lab, check=True)
    metadata = {"schemaVersion": 1, "id": "bmc_lab", "version": "1", "environment": "server",
        "entrypoints": {"main": ["bmclab.LabEntrypoint"]}, "depends": {"bigminecraftaddons": "*"}}
    with zipfile.ZipFile(lab / "mods/bmc-lab.jar", "w") as jar:
        jar.writestr("fabric.mod.json", json.dumps(metadata))
        jar.write(work / "bmclab/LabEntrypoint.class", "bmclab/LabEntrypoint.class")

def client_command(client_dir):
    """Use installed, read-only libraries and assets with an offline disposable client."""
    base = Path("/home/pedro/Documents/curseforge/minecraft/Install")
    def metadata(name): return json.loads((base / "versions" / name / (name + ".json")).read_text())
    def library(name):
        group, artifact, version, *classifier = name.split(":")
        path = base / "libraries" / group.replace(".", "/") / artifact / version / ("-".join([artifact, version] + classifier) + ".jar")
        if not path.is_file(): raise FileNotFoundError(path)
        return str(path)
    minecraft = metadata("1.21.1")
    cp = [library(item["name"]) for item in metadata("fabric-loader-0.20.1-1.21.1")["libraries"]]
    for entry in minecraft["libraries"]:
        rules = entry.get("rules", [])
        if rules and not any(rule.get("os", {}).get("name", "linux") == "linux" and rule["action"] == "allow" for rule in rules): continue
        cp.append(library(entry["name"]))
    cp.append(str(base / "versions/1.21.1/1.21.1.jar"))
    return ["java", "-Xms256m", "-Xmx3G", "-XX:ActiveProcessorCount=3",
        "-Djava.library.path=" + str(base / "natives/fabric-0.20.1-1.21.1"),
        "-Duser.home=" + str(client_dir), "-Djava.io.tmpdir=" + str(client_dir),
        "-cp", ":".join(cp), "net.fabricmc.loader.impl.launch.knot.KnotClient",
        "--version", "1.21.1", "--username", PLAYER, "--accessToken", "0", "--userType", "legacy",
        "--gameDir", str(client_dir), "--assetsDir", str(base / "assets"), "--assetIndex", minecraft["assets"],
        "--width", "960", "--height", "640", "--quickPlayMultiplayer", "127.0.0.1:26180"]

def client_input(display_name, text=None, key=None):
    """Send keys only to the disposable Xvfb display, never the user's desktop."""
    x = ctypes.CDLL("libX11.so.6")
    xt = ctypes.CDLL("libXtst.so.6")
    ptr, ul = ctypes.c_void_p, ctypes.c_ulong
    x.XOpenDisplay.argtypes = [ctypes.c_char_p]; x.XOpenDisplay.restype = ptr
    x.XDefaultRootWindow.argtypes = [ptr]; x.XDefaultRootWindow.restype = ul
    x.XQueryTree.argtypes = [ptr, ul, ctypes.POINTER(ul), ctypes.POINTER(ul), ctypes.POINTER(ctypes.POINTER(ul)), ctypes.POINTER(ctypes.c_uint)]
    x.XFetchName.argtypes = [ptr, ul, ctypes.POINTER(ctypes.c_char_p)]
    x.XSetInputFocus.argtypes = [ptr, ul, ctypes.c_int, ul]
    x.XStringToKeysym.argtypes = [ctypes.c_char_p]; x.XStringToKeysym.restype = ul
    x.XKeysymToKeycode.argtypes = [ptr, ul]; x.XKeysymToKeycode.restype = ctypes.c_uint
    x.XFlush.argtypes = [ptr]; x.XFree.argtypes = [ptr]; x.XCloseDisplay.argtypes = [ptr]
    xt.XTestFakeKeyEvent.argtypes = [ptr, ctypes.c_uint, ctypes.c_int, ul]
    display = x.XOpenDisplay(display_name.encode())
    if not display: raise RuntimeError("Não foi possível abrir o Xvfb isolado")
    try:
        root = x.XDefaultRootWindow(display); root_return = ul(); parent = ul()
        children = ctypes.POINTER(ul)(); count = ctypes.c_uint()
        if not x.XQueryTree(display, root, ctypes.byref(root_return), ctypes.byref(parent), ctypes.byref(children), ctypes.byref(count)):
            raise RuntimeError("Não foi possível localizar a janela de teste")
        window = None
        try:
            for index in range(count.value):
                name = ctypes.c_char_p()
                if x.XFetchName(display, children[index], ctypes.byref(name)) and name.value:
                    title = name.value.decode(errors="replace"); x.XFree(name)
                    if "minecraft" in title.lower(): window = children[index]; break
        finally:
            if children: x.XFree(children)
        if not window: raise RuntimeError("Janela do Minecraft não encontrada no Xvfb")
        x.XSetInputFocus(display, window, 2, 0); x.XFlush(display)
        def press(symbol):
            code = x.XKeysymToKeycode(display, x.XStringToKeysym(symbol.encode()))
            if not code: raise RuntimeError("Tecla indisponível: " + symbol)
            xt.XTestFakeKeyEvent(display, code, 1, 0); xt.XTestFakeKeyEvent(display, code, 0, 0); x.XFlush(display)
            time.sleep(.02)
        if key: press(key)
        if text:
            press("t"); time.sleep(.25)
            for char in text: press("slash" if char == "/" else "space" if char == " " else char)
            press("Return")
    finally: x.XCloseDisplay(display)

BOT = r'''const readline = require("node:readline");
const mineflayer = require("mineflayer");
const bot = mineflayer.createBot({host:"127.0.0.1",port:26180,version:"1.21.1",username:process.env.BMC_PLAYER || "BmcVipLab",auth:"offline",viewDistance:"tiny"});
const input = readline.createInterface({input:process.stdin});
input.on("line", line => { if (line === "sair") { bot.quit(); input.close(); }
  else if (line === "__fechar__") { if (bot.currentWindow) bot.closeWindow(bot.currentWindow); }
  else bot.chat(line); });
bot.once("spawn", () => console.log("JOGADOR_PRONTO"));
bot.once("login", () => console.log("JOGADOR_LOGIN"));
bot.on("message", msg => console.log("CHAT", JSON.stringify(msg.toString())));
bot.on("kicked", reason => console.log("KICK", JSON.stringify(reason)));
bot.on("error", error => console.log("ERRO", error.message));
bot.on("end", () => input.close());
'''


def wait(log, text, start=0, timeout=90, process=None):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        lines = log.read_text(errors="replace").splitlines() if log.exists() else []
        hits = [line for line in lines[start:] if text.lower() in line.lower()]
        if hits:
            print(hits[-1], flush=True)
            return hits[-1]
        if process is not None and process.poll() is not None:
            break
        time.sleep(.2)
    raise RuntimeError(f"Sem confirmação {text!r}; fim do log:\n" + "\n".join(lines[-35:]))


def nlines(path):
    return len(path.read_text(errors="replace").splitlines()) if path.exists() else 0


def assess_matrix(record):
    """Distinguish permission errors from legitimate cooldown/action errors."""
    chat = " ".join(record.get("chat", [])).casefold()
    denied = any(x in chat for x in ("unknown or incomplete command", "unknown command",
        "comando desconhecido", "comando incompleto", "sem permissão", "não tem permissão",
        "don't have permission", "do not have permission", "permission denied"))
    if denied:
        observed = "negado"
    elif record.get("screen_opened") or chat:
        observed = "liberado"
    else:
        observed = "indeterminado"
    expected = "liberado" if record["expected_allowed"] else "negado"
    return {**record, "denied_message": denied, "observed": observed,
            "result": "ok" if observed == expected else "revisar"}


def stop(proc, command=None):
    if proc is None or proc.poll() is not None:
        return
    try:
        if command and proc.stdin:
            proc.stdin.write(command + "\n")
            proc.stdin.flush()
            proc.wait(timeout=5 if command == "sair" else 25)
        else:
            proc.terminate()
            proc.wait(timeout=10)
    except (BrokenPipeError, subprocess.TimeoutExpired):
        proc.terminate()
        try:
            proc.wait(timeout=10)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=10)


def inside(lab):
    if socket.if_nameindex() != [(1, "lo")]:
        raise RuntimeError("A rede do laboratório não está isolada")
    cobblemon = (lab / "mods" / COBBLEMON.name).is_file()
    ftb = (lab / "ftb-test").exists()
    backpack = (lab / "backpack-test").exists()
    activities = (lab / "activities-test").exists()
    client_test = (lab / "client-test").exists()
    (lab / "home").mkdir(exist_ok=True)
    (lab / "tmp").mkdir(exist_ok=True)
    (lab / "eula.txt").write_text("eula=true\n")
    (lab / "ops.json").write_text("[]\n")
    (lab / "server.properties").write_text(
        "server-ip=127.0.0.1\nserver-port=26180\nonline-mode=false\nenable-rcon=false\n"
        "enable-query=false\nenable-status=false\nenforce-secure-profile=false\nview-distance=2\n"
        "simulation-distance=2\ndifficulty=peaceful\nlevel-type=minecraft:flat\ngenerate-structures=false\nspawn-protection=0\n"
    )
    (lab / "bot.cjs").write_text(BOT)
    server_log, bot_log = lab / "console.log", lab / "bot.log"
    cp = (lab / "runtime/classpath.txt").read_text().strip()
    server = player = player2 = client = xvfb = client_output = None
    with server_log.open("w", buffering=1) as output, bot_log.open("w", buffering=1) as bot_output:
        try:
            def launch():
                return subprocess.Popen(["java", "-Xms512m", "-Xmx4G" if cobblemon else "-Xmx2400m", "-XX:ActiveProcessorCount=3",
                    "-Djava.net.preferIPv4Stack=true", "-Duser.home=" + str(lab / "home"),
                    "-Djava.io.tmpdir=" + str(lab / "tmp"), "-cp", cp,
                    "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"],
                    cwd=lab, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT, text=True)

            # Generate defaults locally, then activate the same external-permissions mode used in production.
            server = launch()
            wait(server_log, 'For help, type "help"', timeout=180, process=server)
            stop(server, "stop")
            config_path = lab / "world/serverconfig/bigbangessentials/config.json"
            config = json.loads(config_path.read_text())
            config["permissions"]["useExternalPermissions"] = True
            config["permissions"]["restrictVipDefaults"] = True
            config.setdefault("teleport-menus", {})["enabled"] = False
            config_path.write_text(json.dumps(config))
            if backpack:
                mission_config = json.loads(MISSIONS.read_text())
                for mission in mission_config["fixed"]:
                    if mission.get("id") == "insignia_planta": mission["requires"] = []
                target = lab / "config/bigminecraftaddons/missions.json"
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(json.dumps(mission_config, ensure_ascii=False))
            if ftb:
                (lab / "world/serverconfig/bigbanggyms-vip-chunks.json").write_text('{"enabled":true}')
                ftb_config = lab / "config/ftbchunks-world.snbt"
                import re
                data = ftb_config.read_text()
                for key, value in (("max_claimed_chunks", "10"), ("max_force_loaded_chunks", "0"),
                        ("hard_team_claim_limit", "0"), ("hard_team_force_limit", "0"),
                        ("party_limit_mode", '"largest"'), ("force_load_mode", '"never"')):
                    data, count = re.subn(rf'(?m)^(\s*{key}:\s*)[^\n]+', rf'\g<1>{value}', data)
                    if count != 1: raise RuntimeError(f"Configuração FTB inesperada: {key} ({count})")
                ftb_config.write_text(data)
            pos = nlines(server_log)
            server = launch()
            wait(server_log, 'For help, type "help"', pos, 180, server)
            wait(server_log, "mode=EXTERNAL", pos, 30, server)

            def command(line, expected):
                pos = nlines(server_log)
                print(">", line, flush=True)
                server.stdin.write(line + "\n")
                server.stdin.flush()
                return wait(server_log, expected, pos, 30, server)

            command("lp creategroup bmc_vip_mare_v1", "was successfully created")
            command("lp creategroup bmc_vip_farol_v1", "was successfully created")
            command("lp creategroup bmc_vip_aurora_v1", "was successfully created")
            command("lp group bmc_vip_mare_v1 permission set bigbangessentials.crafting true", "Set bigbangessentials.crafting")
            command("lp group bmc_vip_mare_v1 permission set bigbangessentials.nightvision true", "Set bigbangessentials.nightvision")
            command("lp group bmc_vip_mare_v1 permission set bigbangessentials.feed true", "Set bigbangessentials.feed")
            if cobblemon:
                command("lp group bmc_vip_mare_v1 permission set bigbangessentials.pokeheal true", "Set bigbangessentials.pokeheal")
                command("lp group bmc_vip_farol_v1 permission set bigbangessentials.pokemon.pc true", "Set bigbangessentials.pokemon.pc")
                command("lp group bmc_vip_aurora_v1 permission set bigbangessentials.pokemon.pc true", "Set bigbangessentials.pokemon.pc")
            command("lp group bmc_vip_mare_v1 permission set bigbangessentials.home.30 true", "Set bigbangessentials.home.30")
            command("lp group bmc_vip_mare_v1 permission set bigbangessentials.teleport.back true", "Set bigbangessentials.teleport.back")
            command("lp group bmc_vip_farol_v1 permission set bigbangessentials.feed true", "Set bigbangessentials.feed")
            command("lp group bmc_vip_farol_v1 permission set bigbangessentials.home.100 true", "Set bigbangessentials.home.100")
            command("lp group bmc_vip_farol_v1 permission set bigbangessentials.item.repair true", "Set bigbangessentials.item.repair")
            command("lp group bmc_vip_aurora_v1 permission set bigbangessentials.feed true", "Set bigbangessentials.feed")
            command("lp group bmc_vip_aurora_v1 permission set bigbangessentials.home.1000 true", "Set bigbangessentials.home.1000")
            command("lp group bmc_vip_aurora_v1 permission set bigbangessentials.item.repair true", "Set bigbangessentials.item.repair")
            command("lp group bmc_vip_aurora_v1 permission set bigbangessentials.fly true", "Set bigbangessentials.fly")
            command("lp group default permission set bigbangessentials.teleport.home.set true", "Set bigbangessentials.teleport.home.set")
            command("lp group default permission set bigbangessentials.teleport.home true", "Set bigbangessentials.teleport.home")
            command("lp group default permission set bigbangessentials.teleport.home.list true", "Set bigbangessentials.teleport.home.list")
            command("lp group default permission set bigbangessentials.home.5 true", "Set bigbangessentials.home.5")

            def connect(name=PLAYER):
                pos = nlines(bot_log)
                bot = subprocess.Popen(["node", str(lab / "bot.cjs")], cwd=lab, stdin=subprocess.PIPE,
                    stdout=bot_output, stderr=subprocess.STDOUT, text=True, env={**os.environ, "NODE_PATH": BOT_MODULES, "BMC_PLAYER": name})
                wait(bot_log, "JOGADOR_LOGIN" if cobblemon else "JOGADOR_PRONTO", pos, 60, bot)
                return bot

            last_chat = 0.0
            def chat(line, expected):
                nonlocal last_chat
                time.sleep(max(0, 1.1 - (time.monotonic() - last_chat)))
                pos = nlines(bot_log)
                print("jogador>", line, flush=True)
                player.stdin.write(line + "\n")
                player.stdin.flush()
                last_chat = time.monotonic()
                return wait(bot_log, expected, pos, 20, player)

            if client_test:
                from PIL import ImageGrab
                client_dir = lab / "client"
                (client_dir / "mods").mkdir(parents=True)
                for name in ("fabric-api-0.116.19-1.21.1.jar", COBBLEMON.name):
                    shutil.copyfile(lab / "mods" / name, client_dir / "mods" / name)
                (client_dir / "options.txt").write_text("version:3955\nlang:pt_br\nguiScale:2\nrenderDistance:3\nmaxFps:20\nskipMultiplayerWarning:true\nonboardAccessibility:false\ntutorialStep:none\n")
                read_fd, write_fd = os.pipe()
                client_output = (lab / "client.log").open("w", buffering=1)
                xvfb = subprocess.Popen(["Xvfb", "-displayfd", str(write_fd), "-screen", "0", "1024x768x24", "-nolisten", "tcp"],
                    pass_fds=(write_fd,), stdout=client_output, stderr=subprocess.STDOUT)
                os.close(write_fd)
                ready, _, _ = select.select([read_fd], [], [], 15)
                if not ready: raise RuntimeError("Xvfb não iniciou")
                display = ":" + os.read(read_fd, 32).decode().strip(); os.close(read_fd)
                env = {**os.environ, "DISPLAY": display, "LIBGL_ALWAYS_SOFTWARE": "1"}
                pos = nlines(server_log)
                client = subprocess.Popen(client_command(client_dir), cwd=client_dir, env=env, stdout=client_output, stderr=subprocess.STDOUT)
                wait(server_log, f"{PLAYER} joined the game", pos, 240, client)
                time.sleep(5)
                ImageGrab.grab(xdisplay=display).save(lab / "client-before.png")
                if (lab / "matrix-test").exists():
                    from PIL import ImageChops, ImageStat
                    manifest = Path(__file__).resolve().parent / "luckperms-vip-utilidades-preparado.console"
                    for line in manifest.read_text().splitlines():
                        if line.startswith("lp "):
                            server.stdin.write(line + "\n")
                    server.stdin.flush()
                    time.sleep(3)
                    command(f"pokegiveother {PLAYER} pikachu", "Gave")
                    actions = ["craft", "nv", "hat", "feed", "pokeheal", "back", "enderchest", "anvil", "stonecutter", "pc", "repair", "fly", "smithing", "grindstone", "loom", "cartography", "homes"]
                    stations = {"craft", "enderchest", "anvil", "stonecutter", "smithing", "grindstone", "loom", "cartography"}
                    allowed = {
                        "default": {"homes"},
                        "mare": {"homes", "craft", "nv", "hat", "feed", "pokeheal", "back"},
                        "farol": {"homes", "craft", "nv", "hat", "feed", "pokeheal", "back", "enderchest", "anvil", "stonecutter", "pc", "repair"},
                        "aurora": set(actions)}
                    matrix = []
                    previous = None
                    for group in ("default", "mare", "farol", "aurora"):
                        if previous:
                            command(f"lp user {PLAYER} parent remove bmc_vip_{previous}_v1", "no longer inherits")
                        if group != "default":
                            command(f"lp user {PLAYER} parent add bmc_vip_{group}_v1", "inherits permissions")
                            previous = group
                        time.sleep(1)
                        for action in actions:
                            if action in ("hat", "repair"):
                                command(f"item replace entity {PLAYER} weapon.mainhand with minecraft:diamond_pickaxe[minecraft:damage=10]", "Replaced")
                            if action == "pokeheal": command(f"pokeeditother {PLAYER} 1 status=poison", "Edited")
                            before_screen = ImageGrab.grab(xdisplay=display).crop((280, 140, 760, 550)) if action in stations else None
                            before_client, before_server = nlines(lab / "client.log"), nlines(server_log)
                            client_input(display, text="/" + action)
                            time.sleep(.7)
                            client_lines = (lab / "client.log").read_text(errors="replace").splitlines()[before_client:]
                            server_lines = server_log.read_text(errors="replace").splitlines()[before_server:]
                            chat = [line.split("[CHAT]", 1)[-1].strip() for line in client_lines if "[CHAT]" in line]
                            opened_pc = any("opened portable Pokémon PC" in line for line in server_lines)
                            expected = action in allowed[group]
                            screen = ImageGrab.grab(xdisplay=display) if action in stations or action == "pc" else None
                            change = sum(ImageStat.Stat(ImageChops.difference(before_screen, screen.crop((280, 140, 760, 550)))).mean) / 3 if before_screen else 0
                            opened = change > 12 if action in stations else opened_pc
                            if opened:
                                screen.save(lab / f"matrix-{group}-{action}.png")
                                client_input(display, key="Escape")
                                time.sleep(.2)
                            matrix.append(assess_matrix({"group": group, "command": action, "expected_allowed": expected,
                                "screen_opened": opened, "screen_change": round(change, 1), "chat": chat[-3:]}))
                            (lab / "matrix.json").write_text(json.dumps(matrix, ensure_ascii=False, indent=2))
                            print(f"MATRIZ {group:7} /{action:12} esperado={'sim' if expected else 'não'} chat={chat[-1:]}", flush=True)
                    assert json.loads((lab / "ops.json").read_text()) == []
                    failures = [entry for entry in matrix if entry["result"] != "ok"]
                    if failures: raise RuntimeError("Comandos que precisam de revisão: " + str(failures))
                    print("OK: bateria de comandos concluída com jogador sem OP; conferir matriz e telas.", flush=True)
                    return
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                command("lp group bmc_vip_farol_v1 permission set bigbangessentials.crafting true", "Set bigbangessentials.crafting")
                command(f"pokegiveother {PLAYER} pikachu", "Gave")
                time.sleep(3)
                pos = nlines(server_log)
                client_input(display, text="/pc")
                wait(server_log, "opened portable Pokémon PC", pos, 30, client)
                time.sleep(3)
                ImageGrab.grab(xdisplay=display).save(lab / "client-pc.png")
                client_input(display, key="Escape")
                time.sleep(1)
                client_input(display, text="/craft")
                time.sleep(3)
                ImageGrab.grab(xdisplay=display).save(lab / "client-craft.png")
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: cliente Fabric real conectado sem OP; imagens do PC e bancada preservadas para inspeção.", flush=True)
                return
            player = connect()
            if activities:
                wait(server_log, f"{PLAYER} joined the game", timeout=30, process=server)
                command(f"lp user {PLAYER} parent add bmc_vip_mare_v1", "inherits permissions")
                command(f"pokegiveother {PLAYER} pikachu", "Gave")
                command(f"pokeeditother {PLAYER} 1 status=poison", "Edited")
                command(f"execute as {PLAYER} run bmc_lab_league_start", "league enabled")
                player_id = uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + PLAYER).encode()).digest(), version=3)
                usage = lab / "world/data/bigbangessentials/vip-usage" / f"{player_id}.json"
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                time.sleep(1.5)
                assert not usage.exists() or "pokeheal" not in json.loads(usage.read_text()).get("lastSuccess", {})
                command(f"execute as {PLAYER} run bmc_lab_league_end", "league disabled")
                pos = nlines(server_log)
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                wait(server_log, "healed Pokémon team with VIP benefit", pos, 20, server)
                assert "pokeheal" in json.loads(usage.read_text())["lastSuccess"]
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: verificação ociosa com Dungeon, Safari, raids, Gyms e Addons; restrição de liga simulada.", flush=True)
                if not backpack: return
            if backpack:
                wait(server_log, f"{PLAYER} joined the game", timeout=30, process=server)
                # Advance only this disposable player to the licensed-researcher step.
                server.stdin.write(f"bmamissions marco {PLAYER} insignia_planta\n")
                server.stdin.flush()
                time.sleep(1)
                server.stdin.write(f"clear {PLAYER}\n")
                server.stdin.flush()
                command("say BMC_LAB_INVENTORY_CLEARED", "BMC_LAB_INVENTORY_CLEARED")
                slots = [f"inventory.{slot}" for slot in range(27)] + ["hotbar.0", "hotbar.1"]
                for slot in slots:
                    command(f"item replace entity {PLAYER} {slot} with minecraft:stone", "Replaced")
                command(f"execute as {PLAYER} run bmc_lab_visit", "researcher interaction=true")
                inventory = command(f"data get entity {PLAYER} Inventory", "entity data")
                assert "sophisticatedbackpacks:backpack" not in inventory, inventory
                command(f"item replace entity {PLAYER} inventory.0 with minecraft:air", "Replaced")
                command(f"execute as {PLAYER} run bmc_lab_visit", "researcher interaction=true")
                inventory = command(f"data get entity {PLAYER} Inventory", "entity data")
                assert inventory.count("sophisticatedbackpacks:backpack") == 1, inventory
                command(f"execute as {PLAYER} run bmc_lab_visit", "researcher interaction=")
                inventory = command(f"data get entity {PLAYER} Inventory", "entity data")
                assert inventory.count("sophisticatedbackpacks:backpack") == 1, inventory
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: mochila básica entregue uma vez ao receber licença; sem espaço não consome a licença.", flush=True)
                return
            if ftb and (lab / "team-test").exists():
                pos = nlines(server_log)
                wait(server_log, f"{PLAYER} joined the game", timeout=30, process=server)
                player2 = connect("BmcVip2")
                wait(server_log, "BmcVip2 joined the game", pos, timeout=30, process=server)
                def player_command(bot, line):
                    bot.stdin.write(line + "\n")
                    bot.stdin.flush()
                    time.sleep(1.5)
                # Party command requirements inspect the player while Brigadier parses;
                # execute-as from console does not provide that player at parse time.
                player_command(player, "/ftbteams party create BmcEquipe")
                player_command(player, "/ftbteams party invite BmcVip2")
                player_command(player2, "/ftbteams party join BmcEquipe")
                command(f"lp user {PLAYER} parent add bmc_vip_mare_v1", "inherits permissions")
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                time.sleep(7)
                claimed = command(f"execute as {PLAYER} at {PLAYER} run ftbchunks claim 160", "claimed 70 chunks")
                assert "team BmcEquipe" in claimed, claimed
                command(f"execute as {PLAYER} at {PLAYER} run ftbchunks load 160", "loaded 13 chunks")
                command("forceload query", "13 force loaded chunks")
                stop(player, "sair")
                player = None
                time.sleep(5)
                command("forceload query", "13 force loaded chunks")
                # This vanilla protocol bot cannot parse Cobblemon recipes indefinitely.
                # Reconnect the remaining member before testing offline permission changes.
                stop(player2, "sair")
                player2 = None
                pos = nlines(server_log)
                player2 = connect("BmcVip2")
                wait(server_log, "BmcVip2 joined the game", pos, timeout=30, process=server)
                command(f"lp user {PLAYER} parent remove bmc_vip_farol_v1", "no longer inherits")
                time.sleep(7)
                command("forceload query", "3 force loaded chunks")
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                time.sleep(7)
                command("forceload query", "13 force loaded chunks")
                stop(player2, "sair")
                player2 = None
                time.sleep(7)
                command("forceload query", "no force loaded chunks")
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: equipe, limite do titular offline e desligamento com equipe vazia.", flush=True)
                return
            if ftb:
                wait(server_log, f"{PLAYER} joined the game", timeout=30, process=server)
                command(f"lp user {PLAYER} parent add bmc_vip_mare_v1", "inherits permissions")
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                time.sleep(6)
                command(f"execute as {PLAYER} at {PLAYER} run ftbchunks claim 160", "claimed 70 chunks")
                command(f"execute as {PLAYER} at {PLAYER} run ftbchunks load 160", "loaded 13 chunks")
                command("forceload query", "13 force loaded chunks")
                command(f"lp user {PLAYER} parent remove bmc_vip_farol_v1", "no longer inherits")
                time.sleep(7)
                command("forceload query", "3 force loaded chunks")
                command(f"execute as {PLAYER} at {PLAYER} positioned 1000 0 1000 run ftbchunks claim", "claimed 0 chunks")
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                time.sleep(7)
                command("forceload query", "13 force loaded chunks")
                stop(player, "sair")
                player = None
                time.sleep(6)
                command("forceload query", "no force loaded chunks")
                stop(server, "stop")
                pos = nlines(server_log)
                server = launch()
                wait(server_log, 'For help, type "help"', pos, 180, server)
                command("forceload query", "no force loaded chunks")
                pos = nlines(server_log)
                player = connect()
                wait(server_log, f"{PLAYER} joined the game", pos, timeout=30, process=server)
                time.sleep(7)
                command("forceload query", "13 force loaded chunks")
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: 70 claims, 13 loaders, pausa e retomada após remover VIP, logout e reinício, sem remover seleções.", flush=True)
                return
            if cobblemon:
                # The plain bot cannot decode Cobblemon's custom data. Keep its real
                # non-OP connection and verify server-side effects and durable state.
                wait(server_log, f"{PLAYER} joined the game", timeout=30, process=server)
                pos = nlines(server_log)
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                time.sleep(1.5)
                assert "Fully healed" not in "\n".join(server_log.read_text().splitlines()[pos:])
                command(f"lp user {PLAYER} parent add bmc_vip_mare_v1", "inherits permissions")
                time.sleep(1)
                player_id = uuid.UUID(bytes=hashlib.md5(("OfflinePlayer:" + PLAYER).encode()).digest(), version=3)
                usage = lab / "world/data/bigbangessentials/vip-usage" / f"{player_id}.json"
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                time.sleep(2)
                assert not usage.exists() or "pokeheal" not in json.loads(usage.read_text()).get("lastSuccess", {})
                command(f"pokegiveother {PLAYER} pikachu", "Gave")
                command(f"pokeeditother {PLAYER} 1 status=poison", "Edited")
                pos = nlines(server_log)
                player.stdin.write(f"/pokeheal {PLAYER}\n"); player.stdin.flush()
                time.sleep(1.5)
                assert "Fully healed" not in "\n".join(server_log.read_text().splitlines()[pos:])
                assert not usage.exists() or "pokeheal" not in json.loads(usage.read_text()).get("lastSuccess", {})
                pos = nlines(server_log)
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                wait(server_log, "healed Pokémon team with VIP benefit", pos, 20, server)
                before = json.loads(usage.read_text())["lastSuccess"]["pokeheal"]
                command(f"pokeeditother {PLAYER} 1 status=poison", "Edited")
                pos = nlines(server_log)
                time.sleep(1.1)
                player.stdin.write("/pokeheal\n"); player.stdin.flush()
                time.sleep(1)
                assert "healed Pokémon team with VIP benefit" not in "\n".join(server_log.read_text().splitlines()[pos:])
                assert json.loads(usage.read_text())["lastSuccess"]["pokeheal"] == before
                command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
                time.sleep(1)
                pos = nlines(server_log)
                player.stdin.write("/pc\n"); player.stdin.flush()
                wait(server_log, "opened portable Pokémon PC", pos, 20, server)
                assert "pokemon_pc" in json.loads(usage.read_text())["lastSuccess"]
                assert json.loads((lab / "ops.json").read_text()) == []
                print("OK: Cobblemon, cura e abertura de PC verificadas no servidor com conta sem OP; interface não inspecionada.", flush=True)
                return
            chat("/feed", "Unknown or incomplete command")
            chat("/back", "Unknown or incomplete command")
            chat("/craft", "Unknown or incomplete command")
            chat("/nv", "Unknown or incomplete command")
            # Wait for the bot to settle on the flat world's ground before saving homes.
            time.sleep(2)
            for index in range(1, 6):
                response = chat(f"/sethome Casa{index}", "set at")
                assert f"Casa{index}" in response, response
                time.sleep(1.1)
            chat("/sethome Casa6", "maximum number of homes (5)")
            chat("/homes", "(5/5)")
            command(f"lp user {PLAYER} parent add bmc_vip_mare_v1", "inherits permissions")
            time.sleep(1)
            chat("/homes", "(5/30)")
            chat("/craft", "virtual crafting table")
            player.stdin.write("__fechar__\n")
            player.stdin.flush()
            chat("/nv", "Night vision")
            command(f"data get entity {PLAYER} active_effects", "night_vision")
            command("lp group bmc_vip_mare_v1 permission unset bigbangessentials.nightvision", "Unset bigbangessentials.nightvision")
            time.sleep(1.5)
            command(f'execute unless entity @a[name={PLAYER},nbt={{active_effects:[{{id:"minecraft:night_vision"}}]}}] run say NV_EFFECT_GONE', "[Server] NV_EFFECT_GONE")
            chat("/back", "No previous location")
            chat("/home Casa1", "Teleporte em 5 segundos")
            pos = nlines(bot_log)
            command(f"execute at {PLAYER} run teleport {PLAYER} ~5 ~ ~", "Teleported")
            wait(bot_log, "você se moveu", pos, 15, player)
            started = time.monotonic()
            chat("/home Casa1", "Teleporte em 5 segundos")
            chat_result_start = nlines(bot_log)
            wait(bot_log, "Teleported to home", chat_result_start, 15, player)
            assert time.monotonic() - started >= 4.5, "Home não aguardou cinco segundos"
            chat("/back", "Teleported back")
            chat("/back", "Aguarde")
            chat("/feed", "fed")
            chat("/feed", "Aguarde")
            command(f"lp user {PLAYER} parent add bmc_vip_farol_v1", "inherits permissions")
            time.sleep(1)
            chat("/homes", "(5/100)")
            farol = chat("/feed", "Aguarde")
            assert any(f"{s} segundo" in farol for s in range(890, 901)), farol
            def damaged_item():
                command(f"item replace entity {PLAYER} weapon.mainhand with minecraft:diamond_pickaxe[minecraft:damage=10]", "Replaced")

            damaged_item()
            chat("/repair", "Item repaired")
            chat("/fix", "Hold a damaged item")
            damaged_item()
            chat("/fix", "Item repaired")
            damaged_item()
            chat("/repair", "limite diário")
            command(f"lp user {PLAYER} parent add bmc_vip_aurora_v1", "inherits permissions")
            time.sleep(1)
            chat("/homes", "(5/1,000)")
            aurora = chat("/feed", "Aguarde")
            assert any(f"{s} segundo" in aurora for s in range(275, 301)), aurora
            chat("/repair", "Item repaired")
            for _ in range(2):
                damaged_item()
                chat("/repair", "Item repaired")
            damaged_item()
            chat("/repair", "limite diário")
            chat("/fly", "Flight")
            command(f"execute at {PLAYER} run teleport {PLAYER} ~ ~30 ~", "Teleported")
            pos = nlines(bot_log)
            command("lp group bmc_vip_aurora_v1 permission unset bigbangessentials.fly", "Unset bigbangessentials.fly")
            wait(bot_log, "Pouse com segurança", pos, 20, player)
            command(f"data get entity {PLAYER} active_effects", "slow_falling")
            stop(player, "sair")
            player = None
            stop(server, "stop")
            pos = nlines(server_log)
            server = launch()
            wait(server_log, 'For help, type "help"', pos, 180, server)
            player = connect()
            after_restart = chat("/feed", "Aguarde")
            assert any(f"{s} segundo" in after_restart for s in range(240, 301)), after_restart
            chat("/repair", "limite diário")
            assert json.loads((lab / "ops.json").read_text()) == [], "O jogador não pode ser OP"
            print("OK: sem OP, homes, back, reparos, voo, VIPs simultâneos e cooldown persistente após reinício", flush=True)
        finally:
            stop(client)
            stop(xvfb)
            if client_output: client_output.close()
            stop(player2, "sair")
            stop(player, "sair")
            stop(server, "stop")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar", type=Path)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--inside", type=Path)
    parser.add_argument("--cobblemon", action="store_true")
    parser.add_argument("--gyms-jar", type=Path)
    parser.add_argument("--teams", action="store_true")
    parser.add_argument("--addons-jar", type=Path)
    parser.add_argument("--activities", action="store_true")
    parser.add_argument("--client", action="store_true")
    parser.add_argument("--matrix", action="store_true")
    args = parser.parse_args()
    if args.inside:
        inside(args.inside)
        return
    if not args.jar or not args.jar.is_file() or not args.out:
        parser.error("--jar e --out são obrigatórios")
    args.out.mkdir(parents=True, exist_ok=False)
    lab = Path(tempfile.mkdtemp(prefix="bmc-vip-e2e-"))
    child = None
    (lab / "mods/luckperms/libs").mkdir(parents=True)
    try:
        subprocess.run(["rsync", "-aL", REMOTE + "/runtime/", str(lab / "runtime") + "/"], check=True)
        subprocess.run(["rsync", "-aL", REMOTE + "/mods/luckperms/libs/", str(lab / "mods/luckperms/libs") + "/"], check=True)
        for name in ("fabric-api-0.116.19-1.21.1.jar", "LuckPerms-Fabric-5.4.140.jar"):
            subprocess.run(["scp", "-q", REMOTE + "/mods/" + name, str(lab / "mods" / name)], check=True)
        shutil.copyfile(args.jar, lab / "mods" / args.jar.name)
        if args.cobblemon or args.gyms_jar or args.addons_jar or args.client:
            shutil.copyfile(COBBLEMON, lab / "mods" / COBBLEMON.name)
        if args.client: (lab / "client-test").touch()
        if args.matrix:
            if not args.client: raise RuntimeError("--matrix exige --client")
            (lab / "matrix-test").touch()
        if args.addons_jar:
            if not args.addons_jar.is_file(): raise RuntimeError("JAR do Addons não encontrado")
            (lab / "backpack-test").touch()
            if args.activities: (lab / "activities-test").touch()
            shutil.copyfile(args.addons_jar, lab / "mods" / args.addons_jar.name)
            for name in BACKPACK_MODS: shutil.copyfile(GAME_MODS / name, lab / "mods" / name)
            make_lab_mod(lab, args.addons_jar)
        if args.gyms_jar:
            if not args.gyms_jar.is_file(): raise RuntimeError("JAR do Gyms não encontrado")
            (lab / "ftb-test").touch()
            if args.teams: (lab / "team-test").touch()
            shutil.copyfile(args.gyms_jar, lab / "mods" / args.gyms_jar.name)
            for name in FTB_MODS: shutil.copyfile(GAME_MODS / name, lab / "mods" / name)
        if args.activities:
            if not args.addons_jar or not args.gyms_jar: raise RuntimeError("Atividades exigem Addons e Gyms")
            for name in ("bigbangsafari-0.1.2.jar", "bigbangdungeon-1.7.4.jar",
                    "cobblemonraiddens-fabric-0.14.6-1.21.1.jar", "geckolib-fabric-1.21.1-4.9.6.jar",
                    "asymmetricbattles-fabric-1.5.5-1.21.1.jar", "bigbang-instances-1.0.0.jar"):
                subprocess.run(["scp", "-q", REMOTE + "/mods/" + name, str(lab / "mods" / name)], check=True)
        child = subprocess.Popen(["unshare", "--user", "--map-root-user", "--net", "sh", "-c",
            'ip link set lo up && exec "$@"', "sh", sys.executable, "-u", "-B", str(Path(__file__).resolve()),
            "--inside", str(lab)], start_new_session=True)
        status = child.wait(timeout=2400)
        if status:
            raise RuntimeError(f"Ensaio retornou {status}")
    finally:
        if child is not None:
            # This group belongs only to this test, including any Showdown child left by Cobblemon.
            try: os.killpg(child.pid, signal.SIGTERM)
            except ProcessLookupError: pass
            try: child.wait(timeout=10)
            except subprocess.TimeoutExpired:
                try: os.killpg(child.pid, signal.SIGKILL)
                except ProcessLookupError: pass
                child.wait(timeout=10)
        for filename in ("console.log", "bot.log", "client.log", "client-before.png", "client-pc.png", "client-craft.png"):
            if (lab / filename).exists(): shutil.copyfile(lab / filename, args.out / filename)
        for artifact in [lab / "matrix.json", *lab.glob("matrix-*.png")]:
            if artifact.is_file(): shutil.copyfile(artifact, args.out / artifact.name)
        # Do not remove a directory still used by a process or containing mount points.
        def lab_users():
            result = []
            for proc in Path("/proc").iterdir():
                if not proc.name.isdecimal(): continue
                for entry in [proc / "cwd", *(proc / "fd").glob("*")]:
                    try:
                        target = os.readlink(entry)
                        if target == str(lab) or target.startswith(str(lab) + "/"):
                            result.append(proc.name); break
                    except (OSError, PermissionError): pass
            return result
        users = lab_users()
        for attempt in range(20):
            if not users: break
            if attempt == 10 and child is not None:
                try: os.killpg(child.pid, signal.SIGKILL)
                except ProcessLookupError: pass
            time.sleep(.2)
            users = lab_users()
        mounted = os.path.ismount(lab)
        for root, dirs, _ in os.walk(lab, followlinks=False):
            for directory in list(dirs):
                if os.path.ismount(Path(root) / directory):
                    mounted = True
                    dirs.remove(directory)
        if users or mounted or lab.is_symlink():
            print(f"Laboratório mantido em {lab}; processos ou montagem ainda o utilizam: {users}", flush=True)
        else:
            shutil.rmtree(lab)
            print(f"Laboratório removido; evidências em {args.out}.", flush=True)


if __name__ == "__main__":
    signal.signal(signal.SIGTERM, lambda *_: (_ for _ in ()).throw(KeyboardInterrupt()))
    main()
