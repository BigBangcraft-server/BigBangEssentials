"""Focused client/server lab for the exact Porto client binary, using one Xvfb and a disposable home."""
import os,select,shutil,subprocess,time,json,hashlib,zipfile
from pathlib import Path

def exercise(root,e,here,rt,src,client,cp,server,send,focused=False,swim_only=False):
    if hashlib.sha256(client.read_bytes()).hexdigest()!='7e88f4b3e988fff8ffc15849076e6d9821024417c09f613cd88352f90aa593b5':
        raise RuntimeError("Porto hash")
    home=root/'porto'
    (home/'mods').mkdir(parents=True)
    for pattern in ('fabric-api','Cobblemon-fabric','fabric-language-kotlin','owo-lib','architectury','cloth-config','Cobbreeding-fabric'):
        shutil.copy(next(src.glob(pattern+'-*.jar')),home/'mods')
    shutil.copy(client,home/'mods')
    (e/'client.manifest').write_text(''.join(hashlib.sha256(m.read_bytes()).hexdigest()+'  '+m.name+'\n' for m in (home/'mods').glob('*.jar')))
    subprocess.run(['javac','-J-Xmx192m','-proc:none','-cp',cp,'-d',home,here/'Porto.java'],check=True)
    with zipfile.ZipFile(home/'mods/observer.jar','w') as z:
        z.writestr('fabric.mod.json',json.dumps(dict(schemaVersion=1,id='portoobserver',version='1',environment='client',entrypoints=dict(client=['Porto']))))
        z.write(home/'Porto.class','Porto.class')
    (home/'options.txt').write_text('version:3955\nlang:pt_br\nguiScale:2\nrenderDistance:2\nmaxFps:30\nenableVsync:false\nskipMultiplayerWarning:true\nonboardAccessibility:false\ntutorialStep:none\npauseOnLostFocus:false\nsoundCategory_master:0.0\ngraphicsMode:0\n')
    read,write=os.pipe()
    x=subprocess.Popen(['Xvfb','-displayfd',str(write),'-screen','0','960x640x24','-nolisten','tcp'],cwd=home,pass_fds=(write,))
    os.close(write)
    player=None
    try:
        if not select.select([read],[],[],10)[0]: raise RuntimeError('Xvfb')
        display=':'+os.read(read,32).decode().strip()
        os.close(read)
        rt.PLAYER='AsaSol'
        args=rt.client_command(home)
        args[2:4]=['-Xmx3100m','-XX:ActiveProcessorCount=2','-XX:+UseSerialGC']
        def cmd(c):
            send(server,c)
            time.sleep(.4)
        def control(c):
            (home/'next').write_text(c)
            (home/'next').rename(home/'control')
            time.sleep(1)
        def status(label):
            (root/'next').write_text(label)
            (root/'next').rename(root/'trigger')
            time.sleep(.4)
        def lane(label):
            cmd('tick rate 20')
            status('start')
            control('swim')
            time.sleep(3.5)
            status(label)
            time.sleep(6.5)
            cmd('tp AsaSol 0.5 -59 -1.5 0 0')
            time.sleep(3)
        cmd('difficulty peaceful')
        cmd('forceload add -4 0 4 48')
        # A dry approach avoids the Addons 100-tick teleport veto and flowing water.
        cmd('fill -3 -63 2 3 -60 49 minecraft:stone')
        cmd('fill -2 -62 3 2 -60 48 minecraft:water')
        cmd('fill -3 -60 -6 3 -60 2 minecraft:stone')
        if focused and not swim_only:
            cmd('gamerule doMobSpawning true')
            cmd('time set noon')
        for session in ((2,) if focused else (1,2)):
            cmd('tick rate 60')
            log=e/f'porto-{session}.log'
            with log.open('w') as out:
                player=subprocess.Popen(args,cwd=home,stdout=out,stderr=subprocess.STDOUT,env=dict(os.environ,DISPLAY=display,LP_NUM_THREADS='2',LIBGL_ALWAYS_SOFTWARE='1',ALSOFT_DRIVERS='null'))
                rt.wait(log,'PORTO connected',0,195,player)
                time.sleep(4)
                if focused:
                    cmd('tp AsaSol 0.5 -59 -1.5 0 0')
                    if not swim_only:
                        control('asas equipar wing_13')
                        time.sleep(23)
                        status('hit')
                        time.sleep(9)
                        control('asas desativar')
                    time.sleep(9)
                    lane('baseline')
                    cmd('tick rate 60')
                    control('asas equipar wing_07')
                    time.sleep(17)
                    status('dry')
                    lane('maré')
                    status('exit')
                    break
                if session==1:
                    control('asas equipar wing_14')
                time.sleep(23)
                status('login'+str(session))
                if session==2:
                    # No client command before the restore observation.
                    control('asas desativar')
                    status('off')
                    lane('baseline')
                    cmd('tick rate 60')
                    control('asas equipar wing_07')
                    time.sleep(17)
                    status('dry')
                    lane('maré')
                    status('exit')
                rt.stop(player)
                player=None
                time.sleep(3)
    finally:
        if player:rt.stop(player)
        rt.stop(x)
