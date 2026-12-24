"""Use codex-minecraft --leve -- unshare -Urn python3 -B ... <jar> <evidence>.
Requires the local offline runtime and a private namespace with only loopback.
"""
import ctypes, json, os, select, shutil, socket, subprocess, sys, tempfile, time, zipfile
from pathlib import Path
from PIL import ImageGrab
import ensaio_vip_local as lab

def click(display, slot):
    # Private 960x640 window, GUI scale 2, generic 9x6 container.
    x = ctypes.CDLL("libX11.so.6")
    xt = ctypes.CDLL("libXtst.so.6")
    x.XOpenDisplay.restype = ctypes.c_void_p
    d = ctypes.c_void_p(x.XOpenDisplay(display.encode()))
    if not d: raise RuntimeError("Xvfb")
    try:
        xt.XTestFakeMotionEvent(d, 0, 336 + 36*(slot%9), 152 + 36*(slot//9), 0)
        x.XSync(d, 0)
        time.sleep(.35)
        for pressed in [1, 0]:
            xt.XTestFakeButtonEvent(d, 1, pressed, 0)
            x.XSync(d, 0)
            time.sleep(.15)
    finally: x.XCloseDisplay(d)

def run(root, jar, evidence):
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
    addons = Path(sys.argv[3]).resolve() if len(sys.argv) > 3 else None
    if addons:
        shared = [addons, lab.COBBLEMON, lab.GAME_MODS/"owo-lib-0.12.15.4+1.21.jar"]
        (client/"mods").mkdir()
        shutil.copyfile(next(mods.glob("fabric-api*.jar")), client/"mods/fabric-api.jar")
        for path in shared:
            shutil.copyfile(path, mods/path.name)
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
    client_args[2] = "-Xmx4G" if addons else "-Xmx1050m"
    cp = client_args[client_args.index("-cp")+1].split(":")
    cp = cp[:next(i for i,p in enumerate(cp) if "fabric-loader-" in p)+1]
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
    server = game = xvfb = None
    with log.open("w") as out, (evidence/"client.log").open("w") as cout:
        try:
            launch = lambda: subprocess.Popen(["java","-Xmx3G" if addons else "-Xmx1050m","-XX:ActiveProcessorCount=2","-Duser.home="+str(root),
                "-cp",":".join(cp),"net.fabricmc.loader.impl.launch.knot.KnotServer","nogui"],
                cwd=root, stdin=subprocess.PIPE, stdout=out, stderr=subprocess.STDOUT, text=True)
            server = launch()
            lab.wait(log, 'For help, type "help"', timeout=180, process=server)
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
            if addons:
                lab.client_input(display, text="/asas")
                snap("00-colecao")
                lab.client_input(display, key="Escape")
                time.sleep(1)
            cmd("gems admin give GemasLab 50 lab")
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
            cmd("gems admin balance GemasLab")
            cmd("gems admin history GemasLab")
            records = log.read_text()
            if records.count("DEBIT (✦ 50)") != 1 or "wing_01" not in records or "Total: §f✦ 0" not in records:
                raise AssertionError("Expected a single wing_01 debit and balance zero")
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
            cmd("gems admin balance GemasLab")
            if "Total: §f✦ 0" not in log.read_text()[len(records):]:
                raise AssertionError("Balance lost on restart")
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
