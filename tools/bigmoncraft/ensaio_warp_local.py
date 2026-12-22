#!/usr/bin/env python3
"""Interactive /warp fixture, only inside an isolated network namespace.

Stage runtime and dependencies in --lab first. Commands: chat /warp, key Escape,
click X Y [button], shot name.png, console <command>, quit. No live paths are written.
"""
import pathlib, subprocess, os, time, json, importlib.util, select, ctypes, socket
from PIL import ImageGrab
import argparse
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--lab', type=pathlib.Path, required=True)
args = parser.parse_args()
lab = args.lab.resolve()
root = pathlib.Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location('helpers', root / 'tools/bigmoncraft/ensaio_vip_local.py')
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
if socket.if_nameindex() != [(1, 'lo')]:
    raise RuntimeError('Use an isolated network namespace with only loopback.')
marker = lab / '.warp-fixture'
if (lab / 'world').exists() and not marker.exists():
    raise RuntimeError('Refusing a directory with an existing non-fixture world.')
marker.touch()
(lab / 'eula.txt').write_text('eula=true\n')
(lab / 'ops.json').write_text('[]\n')
(lab / 'server.properties').write_text(
    'server-ip=127.0.0.1\nserver-port=26180\nonline-mode=false\nenable-rcon=false\n'
    'enable-query=false\nenforce-secure-profile=false\nview-distance=2\nsimulation-distance=2\n'
    'difficulty=peaceful\nlevel-type=minecraft:flat\ngenerate-structures=false\nspawn-protection=0\n')
server = client = xvfb = None
out = (lab / 'console.log').open('w', buffering=1)
cp = (lab / 'runtime/classpath.txt').read_text().strip()

def launch():
    return subprocess.Popen(['java', '-Xmx3G', '-XX:ActiveProcessorCount=3', '-Duser.home=' + str(lab / 'home'), '-cp', cp, 'net.fabricmc.loader.impl.launch.knot.KnotServer', 'nogui'], cwd=lab, stdin=subprocess.PIPE, stdout=out, stderr=subprocess.STDOUT, text=True)

def cmd(s):
    server.stdin.write(s + '\n')
    server.stdin.flush()
    print('console>', s, flush=True)
try:
    (lab / 'home').mkdir(exist_ok=True)
    server = launch()
    h.wait(lab / 'console.log', 'For help, type "help"', timeout=180, process=server)
    h.stop(server, 'stop')
    cfgp = lab / 'world/serverconfig/bigbangessentials/config.json'
    cfg = json.loads(cfgp.read_text())
    cfg['permissions']['useExternalPermissions'] = True
    cfg['permissions']['restrictVipDefaults'] = True
    cfg['teleportation']['warpSettings']['perWarpPermission'] = True
    cfg['teleportation']['warpSettings']['menuEntries'] = json.loads((root / 'docs/warp-menu/bigmoncraft-menu-entries.json').read_text())['teleportation']['warpSettings']['menuEntries']
    cfgp.write_text(json.dumps(cfg))
    warps = {name: {'world': 'minecraft:overworld', 'x': 20 + i * 3, 'y': -60, 'z': 20, 'yaw': 0, 'pitch': 0} for i, name in enumerate(['banco', 'barco', 'caixas', 'centro', 'laboratorio', 'contratos', 'dungeon', 'lojas', 'pesca', 'arvorenatal', 'praca', 'ginasio', 'sem_config'] + [f'teste{i:02}' for i in range(15)])}
    (lab / 'bigbangessentials').mkdir(exist_ok=True)
    (lab / 'bigbangessentials/warps.json').write_text(json.dumps({'warps': warps}))
    pos = h.nlines(lab / 'console.log')
    server = launch()
    h.wait(lab / 'console.log', 'For help, type "help"', pos, 180, server)
    for perm in ['bigbangessentials.teleport.warp', 'bigbangessentials.teleport.warp.list', 'bigbangessentials.warps.*']:
        cmd('lp group default permission set ' + perm + ' true')
    time.sleep(2)
    read, write = os.pipe()
    clog = (lab / 'client.log').open('w', buffering=1)
    xvfb = subprocess.Popen(['Xvfb', '-displayfd', str(write), '-screen', '0', '1024x768x24', '-nolisten', 'tcp'], pass_fds=(write,), stdout=clog, stderr=subprocess.STDOUT)
    os.close(write)
    assert select.select([read], [], [], 15)[0]
    display = ':' + os.read(read, 32).decode().strip()
    os.close(read)
    client = subprocess.Popen(h.client_command(lab / 'client'), cwd=lab / 'client', stdin=subprocess.DEVNULL, env={**os.environ, 'DISPLAY': display, 'LIBGL_ALWAYS_SOFTWARE': '1'}, stdout=clog, stderr=subprocess.STDOUT)
    h.wait(lab / 'console.log', h.PLAYER + '[/127.0.0.1:', timeout=240, process=client)
    print('READY display=' + display, flush=True)
    for line in __import__('sys').stdin:
        line = line.strip()
        if line == 'quit':
            break
        if line.startswith('console '):
            cmd(line[8:])
        elif line.startswith('chat '):
            h.client_input(display, text=line[5:])
        elif line.startswith('key '):
            h.client_input(display, key=line[4:])
        elif line.startswith('shot '):
            time.sleep(1)
            ImageGrab.grab(xdisplay=display).save(lab / line[5:])
            print('saved ' + line[5:], flush=True)
        elif line.startswith('click '):
            _, sx, sy, *btn = line.split()
            x = ctypes.CDLL('libX11.so.6')
            xt = ctypes.CDLL('libXtst.so.6')
            ptr = ctypes.c_void_p
            x.XOpenDisplay.argtypes = [ctypes.c_char_p]
            x.XOpenDisplay.restype = ptr
            x.XFlush.argtypes = [ptr]
            x.XCloseDisplay.argtypes = [ptr]
            xt.XTestFakeMotionEvent.argtypes = [ptr, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_ulong]
            xt.XTestFakeButtonEvent.argtypes = [ptr, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
            d = x.XOpenDisplay(display.encode())
            xt.XTestFakeMotionEvent(d, -1, int(sx), int(sy), 0)
            button = int(btn[0]) if btn else 1
            xt.XTestFakeButtonEvent(d, button, 1, 0)
            xt.XTestFakeButtonEvent(d, button, 0, 0)
            x.XFlush(d)
            x.XCloseDisplay(d)
        time.sleep(0.2)
finally:
    h.stop(client)
    h.stop(xvfb)
    h.stop(server, 'stop')
