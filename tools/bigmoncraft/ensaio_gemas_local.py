"""Use codex-minecraft --leve -- unshare -Urn python3 -B ... <jar> <evidence>.
For full coverage use codex-minecraft -- unshare -Urn python3 -B ... <jar> <evidence> <current-addons> <legacy-addons>.
Requires the local offline runtime and a private namespace with only loopback.
"""
import ctypes, json, os, select, shutil, socket, subprocess, sys, tempfile, time, zipfile
from pathlib import Path
from PIL import ImageGrab
import ensaio_vip_local as lab

def click(display, slot, *, rows=6):
    # Private 960x640 window, GUI scale 2, generic chest container.
    x = ctypes.CDLL("libX11.so.6")
    xt = ctypes.CDLL("libXtst.so.6")
    x.XOpenDisplay.restype = ctypes.c_void_p
    d = ctypes.c_void_p(x.XOpenDisplay(display.encode()))
    if not d: raise RuntimeError("Xvfb")
    try:
        xt.XTestFakeMotionEvent(d, 0, 336 + 36*(slot%9), 152 + 18*(6-rows) + 36*(slot//9), 0)
        x.XSync(d, 0)
        time.sleep(.35)
        for pressed in [1, 0]:
            xt.XTestFakeButtonEvent(d, 1, pressed, 0)
            x.XSync(d, 0)
            time.sleep(.15)
    finally: x.XCloseDisplay(d)

def install_disconnect_fixture(root, client, cp):
    # Temporary client-only mod. Fabric sends UNREGISTER over the real play connection.
    work = root/"fixture"
    work.mkdir()
    with zipfile.ZipFile(client/"mods/fabric-api.jar") as api:
        for name in api.namelist():
            if name.startswith(("META-INF/jars/fabric-networking-api-v1-", "META-INF/jars/fabric-api-base-",
                                "META-INF/jars/fabric-lifecycle-events-v1-")):
                (work/Path(name).name).write_bytes(api.read(name))
    source = work/"DropChannel.java"
    source.write_text("""
package lab;
import java.nio.file.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
public class DropChannel implements ClientModInitializer {
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                if (!Files.deleteIfExists(Path.of("drop-channel"))) return;
                var id = ClientPlayNetworking.getReceived().stream()
                    .filter(c -> c.toString().equals("bigminecraftaddons:wings/state_v1")).findFirst().orElseThrow();
                if (ClientPlayNetworking.unregisterReceiver(id) == null) throw new AssertionError(id);
                System.out.println("LAB UNREGISTER " + id);
            } catch (java.io.IOException e) { throw new RuntimeException(e); }
        });
    }
}
""")
    libraries = [*cp, str(lab.INTERMEDIARY), *map(str, work.glob("*.jar"))]
    subprocess.run(["javac","-proc:none","--release","21","-cp",":".join(libraries),"-d",str(work),str(source)], check=True)
    with zipfile.ZipFile(client/"mods/wing-probe.jar","w") as jar:
        jar.writestr("fabric.mod.json", json.dumps({"schemaVersion":1,"id":"wing_probe","version":"1",
            "environment":"client","entrypoints":{"client":["lab.DropChannel"]}}))
        jar.write(work/"lab/DropChannel.class","lab/DropChannel.class")

def run(root, jar, evidence, *, scenario=None):
    lab.PLAYER = "GemasLab"
    source = Path.home()/"Documentos/ChatGPT/bigbangcraft/cobblemon/servidor-teste/mods"
    client = root/"client"
    client.mkdir()
    mods = root/"mods"
    mods.mkdir()
    shutil.copyfile(jar, mods/jar.name)
    for pattern in ("LuckPerms-Fabric-*.jar", "fabric-api-*.jar"):
        path, = source.glob(pattern)
        shutil.copyfile(path, mods/path.name)
    shutil.copytree(source/"luckperms/libs", mods/"luckperms/libs", ignore=shutil.ignore_patterns("*.db"))
    addons = Path(sys.argv[3]).resolve() if scenario is None and len(sys.argv) > 3 else None
    legacy = Path(sys.argv[4]).resolve() if scenario is None and len(sys.argv) > 4 else None
    if addons:
        shared = [addons, lab.COBBLEMON, lab.GAME_MODS/"owo-lib-0.12.15.4+1.21.jar"]
        (client/"mods").mkdir()
        shutil.copyfile(next(mods.glob("fabric-api*.jar")), client/"mods/fabric-api.jar")
        for path in shared:
            shutil.copyfile(path, mods/path.name)
            if legacy and path == addons:
                path = legacy
                (evidence/"legacy.sha256").write_text(lab.hashlib.sha256(path.read_bytes()).hexdigest())
            shutil.copyfile(path, client/"mods"/path.name)
        (evidence/"addons.sha256").write_text(lab.hashlib.sha256(addons.read_bytes()).hexdigest())
    config = root/"world/serverconfig/bigbangessentials/config.json"
    config.parent.mkdir(parents=True)
    defaults = Path(__file__).resolve().parents[2]/"common/src/main/resources/data/config/bigbangessentials/config.json"
    data = json.loads(defaults.read_text())
    data["permissions"]["useExternalPermissions"] = True
    config.write_text(json.dumps(data))
    shutil.copyfile(Path(__file__).resolve().parents[3]/"BigBangDungeon/run-vanilla-server/eula.txt", root/"eula.txt")
    (root/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=26180\nonline-mode=false\nenforce-secure-profile=false\nview-distance=2\nsimulation-distance=2\ndifficulty=peaceful\nlevel-type=minecraft:flat\ngenerate-structures=false\n")
    (client/"options.txt").write_text("version:3955\nlang:pt_br\nguiScale:2\nrenderDistance:2\nmaxFps:20\nskipMultiplayerWarning:true\nonboardAccessibility:false\ntutorialStep:none\n")
    client_args = lab.client_command(client)
    client_args[2] = "-Xmx4G" if addons or scenario else "-Xmx1050m"
    cp = client_args[client_args.index("-cp")+1].split(":")
    if scenario:
        scenario.prepare(root, source, client, cp)
    cp = cp[:next(i for i,p in enumerate(cp) if "fabric-loader-" in p)+1]
    if addons:
        install_disconnect_fixture(root, client, cp)
    with zipfile.ZipFile(Path.home()/".gradle/caches/fabric-loom/1.21.1/minecraft-server.jar") as jarfile:
        for name in jarfile.namelist():
            if name.startswith(("META-INF/versions/", "META-INF/libraries/")) and name.endswith(".jar"):
                cp.append(jarfile.extract(name,root))
    log = evidence/"console.log"
    def cmd(command):
        server.stdin.write(command+"\n")
        server.stdin.flush()
        time.sleep(1)
    def snap(name):
        time.sleep(1.3)
        ImageGrab.grab(xdisplay=display).save(evidence/(name+".png"))
        print(name, flush=True)
    def audit(name, balance, owned):
        start = len(log.read_text())
        cmd("data get entity GemasLab Inventory")
        cmd("gems admin balance GemasLab")
        cmd("gems admin history GemasLab")
        rows = log.read_text()[start:].splitlines()
        inventory, = [r.split("entity data: ",1)[1] for r in rows if "entity data: " in r]
        summary, = [r.split("Total: ",1)[1] for r in rows if "Total: " in r]
        if summary != f"§f✦ {balance}§e | Available: §f✦ {balance}§e | Reserved: §f✦ 0":
            raise AssertionError(summary)
        history = [r.split("§7- §f",1)[1] for r in rows if "§7- §f" in r and "Purpose: " in r]
        receipts = [r.split("Purpose: §f")[1] for r in history if "DEBIT (✦ 50)" in r]
        if receipts != owned or not history or len(history) != sum(1 for r in history if "CREDIT (✦ 50)" in r) + len(owned):
            raise AssertionError(history)
        state = dict(inventory=inventory, balance=balance, reserved=0, entitlements=receipts, history=history)
        (evidence/(name+".json")).write_text(json.dumps(state, ensure_ascii=False, indent=2))
        return state

    def blocked(action, name, owned):
        before = audit(name+"-antes", 50, owned)
        start = lab.nlines(evidence/"client.log")
        action()
        lab.wait(evidence/"client.log", "Atualize o Big Minecraft Addons", start, 12, game)
        snap(name)
        if audit(name+"-depois", 50, owned) != before:
            raise AssertionError("Inventário ou carteira alterados em " + name)

    server = game = xvfb = None
    with log.open("w") as out, (evidence/"client.log").open("w") as cout:
        try:
            launch = lambda: subprocess.Popen(["java","-Xmx3G" if addons or scenario else "-Xmx1050m","-XX:ActiveProcessorCount=2","-Duser.home="+str(root),
                "-cp",":".join(cp),"net.fabricmc.loader.impl.launch.knot.KnotServer","nogui"],
                cwd=root, stdin=subprocess.PIPE, stdout=out, stderr=subprocess.STDOUT, text=True)
            server = launch()
            lab.wait(log, 'For help, type "help"', timeout=180, process=server)
            if scenario:
                scenario.ready(log, server, cmd)
            else:
                for node in ["balance","history"]:
                    cmd("lp group default permission set bigbangessentials.gems."+node+" true")
            r, w = os.pipe()
            xvfb = subprocess.Popen(["Xvfb","-displayfd",str(w),"-screen","0","960x640x24","-nolisten","tcp"],
                pass_fds=(w,), stdout=cout, stderr=subprocess.STDOUT)
            os.close(w)
            if not select.select([r],[],[],10)[0]: raise RuntimeError("Xvfb")
            display = ":" + os.read(r,32).decode().strip()
            os.close(r)
            connect = lambda: subprocess.Popen(client_args, cwd=client, stdout=cout, stderr=subprocess.STDOUT,
                env=dict(os.environ, DISPLAY=display, LIBGL_ALWAYS_SOFTWARE="1", LP_NUM_THREADS="2", ALSOFT_DRIVERS="null"))
            game = connect()
            lab.wait(log, "logged in with entity id", timeout=180, process=game)
            time.sleep(11)
            if scenario:
                return scenario.exercise(root, server, display, cmd, snap)
            cmd("gems admin give GemasLab 50 lab")
            if legacy or not addons:
                lab.client_input(display, text="/gemas")
                snap("antigo-carteira")
                click(display,20)
                snap("antigo-loja")
                blocked(lambda: click(display,22), "antigo-categoria", [])
                blocked(lambda: lab.client_input(display,text="/gemas asas"), "antigo-atalho", [])
                if not addons:
                    # Mixed category in the disposable world. Keep only one blocked wing and a generic product.
                    path, = root.rglob("gem_shop.json")
                    catalog = json.loads(path.read_text())
                    catalog["products"] = [catalog["products"][0], dict(id="lab_cosmetic", category="asas",
                        name="Teste", icon="minecraft:paper", description="Teste sem asas", price=50)]
                    path.write_text(json.dumps(catalog))
                    lab.client_input(display, text="/gemas asas")
                    snap("mista-vitrine")
                    click(display,10)
                    snap("mista-asa-bloqueada")
                    before = audit("mista-antes", 50, [])
                    click(display,11)
                    snap("mista-confirmar")
                    click(display,32)
                    snap("mista-compra")
                    if audit("mista-depois", 0, ["lab_cosmetic"])["inventory"] != before["inventory"]:
                        raise AssertionError("Inventário alterado")
                    return
                lab.stop(game)
                (client/"mods"/legacy.name).unlink()
                shutil.copyfile(addons, client/"mods"/addons.name)
                pos = lab.nlines(log)
                game = connect()
                lab.wait(log, "logged in with entity id", pos, 180, game)
                time.sleep(11)
            initial = audit("novo-antes", 50, [])
            if addons:
                lab.client_input(display, text="/asas")
                snap("00-colecao")
                lab.client_input(display, key="Escape")
                time.sleep(1)
            lab.client_input(display, text="/gems admin give gemaslab 1 lab")
            time.sleep(1)
            lab.client_input(display, text="/gemas")
            snap("01-carteira")
            for index, name in [(20,"02-loja"),(22,"03-asas"),(11,"04-confirmar"),
                                (30,"04b-cancelar"),(11,"04c-reabrir"),(32,"05-compra"),
                                (11,"06-repetir"),(45,"07-voltar"),(45,"08-saldo"),(24,"09-historico")]:
                click(display,index)
                snap(name)
            lab.client_input(display,key="Escape")
            lab.client_input(display,text="/gemas asas")
            snap("10-atalho")
            if addons:
                click(display,49)
                snap("10b-colecao")
            after = audit("novo-depois", 0, ["wing_01"])
            if initial["inventory"] != after["inventory"]:
                raise AssertionError("A compra cosmética mudou o inventário")
            lab.stop(game)
            lab.stop(server, "stop")
            pos = lab.nlines(log)
            server = launch()
            lab.wait(log, 'For help, type "help"', pos, 180, server)
            game = connect()
            lab.wait(log, "logged in with entity id", pos, 180, game)
            time.sleep(10)
            lab.client_input(display, text="/gemas asas")
            snap("11-reinicio")
            click(display,11)
            snap("12-ja-comprada")
            if addons:
                click(display,49)
                snap("13-colecao")
            if audit("novo-reinicio", 0, ["wing_01"]) != after:
                raise AssertionError("Carteira ou inventário mudou no reinício")
            if addons:
                lab.client_input(display,key="Escape")
                cmd("gems admin give GemasLab 50 lab")
                lab.client_input(display,text="/gemas asas")
                snap("14-vitrine")
                click(display,12)
                snap("15-confirmacao")
                (client/"drop-channel").touch()
                lab.wait(evidence/"client.log", "LAB UNREGISTER bigminecraftaddons:wings/state_v1", timeout=10, process=game)
                blocked(lambda: click(display,32), "16-perda-canal", ["wing_01"])
        finally:
            lab.stop(game)
            lab.stop(xvfb)
            lab.stop(server,"stop")

if __name__ == "__main__":
    if socket.if_nameindex() != [(1,"lo")]: raise RuntimeError("Use unshare -Urn")
    subprocess.run(["ip","link","set","lo","up"],check=True)
    evidence = Path(sys.argv[2]).resolve()
    evidence.mkdir(parents=True,exist_ok=False)
    with tempfile.TemporaryDirectory(prefix="gemas-lab-") as temp:
        run(Path(temp), Path(sys.argv[1]).resolve(), evidence)
