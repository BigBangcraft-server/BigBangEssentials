import hashlib,os,sys,json,socket,subprocess,shutil,uuid,zipfile,time,tempfile
from pathlib import Path
here=Path(__file__).resolve().parent
java=here.parents[3]
sys.path.insert(0,str(here.parents[1]/'bigmoncraft'))
import ensaio_vip_local as rt
multi="--multi" in sys.argv
encounters="--encounters" in sys.argv
edges="--edges" in sys.argv or encounters
porto="--porto" in sys.argv
compile_only="--compile" in sys.argv
if not compile_only:
    if socket.if_nameindex()!=[(1,'lo')]:raise RuntimeError("Requires private network namespace")
    subprocess.run(['ip','link','set','lo','up'],check=True)
e,addons,ess=map(lambda x:Path(x).resolve(),sys.argv[1:4])
e.mkdir(exist_ok=True, parents=True)
if not compile_only and (e/"server.log").exists(): raise FileExistsError("Use a fresh evidence directory")
src=java.parent/'ChatGPT/bigbangcraft/cobblemon/servidor-teste/mods'
mods=[addons,ess,java/'BigBangInstances/build/libs/bigbang-instances-1.0.0.jar',
      java/'BigBangLeaderboards/build/libs/bigbangleaderboards-0.1.0.jar']
for name in ('fabric-api','LuckPerms-Fabric','Cobblemon-fabric','owo-lib','architectury','cloth-config','fabric-language-kotlin','Cobbreeding-fabric','bigbangeventos'):
    mods.append(next(src.glob(name+'-*.jar')))
uid=str(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:AsaSol').digest(),version=3))
from contextlib import nullcontext
with (nullcontext(e/"compile") if compile_only else tempfile.TemporaryDirectory(prefix="asas1641-")) as tmp:
    r=Path(tmp)
    r.mkdir(exist_ok=True)

    (r/'private-lab').touch()
    if multi:
        (r/'two-accounts').touch()
        for prefix in ('bigbangfishing','bigbangsafari'):
            mods.append(next(addons.parent.glob(prefix+'-*.jar')))
    if edges or porto:(r/'edge-probe').touch()
    for name in ['config','mods','probe']: (r/name).mkdir(exist_ok=True)
    if not compile_only:
        for mod in mods: shutil.copyfile(mod,r/'mods'/mod.name)
    (e/'manifest').write_text(''.join(hashlib.sha256(m.read_bytes()).hexdigest()+'  '+m.name+'\n' for m in mods))
    if not compile_only: shutil.copytree(src/'luckperms/libs',r/'mods/luckperms/libs',ignore=shutil.ignore_patterns('*.db'))
    lb=json.loads((java/'BigBangLeaderboards/src/main/resources/bigbangleaderboards.json').read_text())
    lb['excluded']=[] if multi else [uid]
    if edges:lb['excluded'].append(str(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:AsaLua').digest(),version=3)))
    (r/'config/bigbangleaderboards.json').write_text(json.dumps(lb))
    shutil.copyfile(java/'BigBangDungeon/run-vanilla-server/eula.txt',r/'eula.txt')
    (r/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=26180\nonline-mode=false\nenforce-secure-profile=false\nview-distance=3\nsimulation-distance=3\ndifficulty=normal\nlevel-type=minecraft:flat\ngenerate-structures=false\nallow-flight=true\npvp=false\ngamemode=survival\nspawn-protection=0\n')
    if multi:
        props=r/'server.properties'
        props.write_text(props.read_text().replace('pvp=false','pvp=true'))
    args=rt.client_command(r)
    cp=args[args.index('-cp')+1].split(':')
    for mod in mods:
        with zipfile.ZipFile(mod) as z:
            for n in z.namelist():
                if n.startswith('META-INF/jars/') and n.endswith('.jar'):z.extract(n,r)
    path=':'.join(map(str,[rt.INTERMEDIARY,*mods,*cp,*r.glob('META-INF/jars/*.jar')]))

    subprocess.run(['javac','-J-Xmx192m','-proc:none','-cp',path,'-d',r/'probe',here/'Lab.java',here/'Cases.java',here/'Edges.java'],check=True)
    if compile_only:sys.exit()
    with zipfile.ZipFile(r/'mods/lab.jar','w') as z:
        z.writestr('fabric.mod.json',json.dumps(dict(schemaVersion=1,id='wingtest',version='1',environment='server',entrypoints=dict(main=['Lab']))))
        for f in (r/'probe').glob('*.class'):z.write(f,f.name)
    cp=cp[:next(i for i,p in enumerate(cp) if 'fabric-loader-' in p)+1]
    with zipfile.ZipFile(Path.home()/'.gradle/caches/fabric-loom/1.21.1/minecraft-server.jar') as z:
        for n in z.namelist():
            if n.startswith(('META-INF/versions/','META-INF/libraries/')) and n.endswith('.jar'):cp.append(z.extract(n,r))
    with (e/'server.log').open('w') as log,(e/'bot.log').open('w') as out:
        flags=['-Dbigbangessentials.wings.trialPlayer='+uid]
        if multi:
            flags=['-Dbigbangessentials.gems.shop=true','-Dbigbangessentials.wings.trace=true',(here/'multiplayer.args').read_text().strip()]
        server=subprocess.Popen(['java',*flags,'-Xmx2800m','-XX:ActiveProcessorCount=2','-XX:+UseSerialGC','-Duser.home='+tmp,'-cp',':'.join(cp),'net.fabricmc.loader.impl.launch.knot.KnotServer','nogui'],cwd=r,stdin=subprocess.PIPE,text=True,stdout=log,stderr=subprocess.STDOUT)
        def send(p,msg):
            p.stdin.write(msg+'\n');p.stdin.flush()
        other=bot=None
        try:
            rt.wait(e/'server.log','For help, type "help"',0,165,server)
            for c in ['gamerule bigWingFlight true','gamerule doMobSpawning false','gamerule doDaylightCycle false','time set day','setworldspawn 0 -60 0','gamerule spawnRadius 0']:send(server,c)
            def join(name='AsaSol'):return subprocess.Popen(['node',here/'bot.cjs',name],env=dict(os.environ,NODE_PATH=str(java/'BigBangDungeon/local/bots/node_modules')),cwd=r,stdin=subprocess.PIPE,text=True,stdout=out,stderr=subprocess.STDOUT)
            # Only the disposable server clock is accelerated. Login and swap checks use the game tick counter.
            send(server,'tick rate 120')
            def act(cmd):
                if cmd.startswith('/'):send(bot,cmd)
                else:
                    (r/'next').write_text(cmd)
                    (r/'next').rename(r/'trigger')
                time.sleep(.5)
            def connect():
                n=rt.nlines(e/'bot.log')
                proc=join()
                rt.wait(e/'bot.log','SPAWN',n,25,proc)
                time.sleep(1.5)
                return proc
            if porto:
                from porto import exercise
                exercise(r,e,here,rt,src,Path(sys.argv[sys.argv.index('--porto')+1]).resolve(),path,server,send,"--lane" in sys.argv or "--swim" in sys.argv,"--swim" in sys.argv)
            else:
                bot=connect()
            if multi:
                send(server,'difficulty peaceful')
                other=join('AsaLua')
                time.sleep(3)
                send(server,'tp AsaLua 2 -60 0')
                send(server,'tp AsaSol 0 -60 0')
                send(other,'/asas equipar wing_06')
                time.sleep(2)
                act('unowned')
                send(other,'/asas equipar wing_14')
                act('/asas equipar wing_14')
                time.sleep(12)
                act('both')
                act('pvp')
                act('stopped')
                time.sleep(6)
                act('restored')
                act('guard')
                act('event')
                for i in [6,1,3,5,7,8,9,10,11,12,13,15,14]:
                    act(f'/asas equipar wing_{i:02d}')
                    act('swap')
                    time.sleep(10 if i in (7,9,13) else 6)
                    act(str(i))
                    if i==3:act('ranked')
                    act('xp' if i==15 else 'effect')
                act('revoke')
                act('off')
                send(other,'/asas desativar')
                time.sleep(1)
                act('end')
                act('/asas equipar wing_04')
                time.sleep(8)
                act('overlap')
                send(server,'gamerule doMobSpawning true')
                time.sleep(5)
                act('separate')
                send(server,'tp AsaLua 320 -60 0')
                for model, label in [(4,'SHINY'),(2,'SPAWN')]:
                    if model==2:
                        act('/asas equipar wing_02')
                        time.sleep(7)
                    act('band'+str(model))
                    for cycle in range(18):
                        if 'natural LOCAL_'+label in (e/'server.log').read_text():break
                        act('sample')
                        time.sleep(1.3)
                    act('observed'+str(model))
                act('/asas desativar')
                act('final')
                send(other,'/asas equipar wing_14')
                time.sleep(2)
                send(other,'exit')
                time.sleep(1.5)
                rt.stop(other)
                other=join('AsaLua')
                time.sleep(2)
                send(other,'/asas')
                time.sleep(1)
                act('rejoin')
                time.sleep(10)
                act('recovered')
            elif edges:
                send(server,'tick rate 60')
                send(server,'difficulty peaceful')
                send(server,'gamerule doMobSpawning true')
                send(server,'time set noon')
                if encounters:
                    act('/asas equipar wing_13')
                    time.sleep(24)
                    act('throw')
                    time.sleep(10)
                    act('afterthrow')
                    act('/asas equipar wing_15')
                    time.sleep(15)
                    act('battle')
                    time.sleep(40)
                    act('afterbattle')
                else:
                    act('/asas equipar wing_14')
                    time.sleep(22)
                    act('revoke')
                    act('check')
                    other=join('AsaLua')
                    time.sleep(4)
                    act('foreign')
                    time.sleep(2)
            elif not porto:
                for cmd in '1 3 5 10 11 8 12 6 7 9 15 xp'.split():act(cmd)
                for i in [14,6,1,3,5,10,8,11,12,13,7,9,15]:
                    act(f'/asas equipar wing_{i:02d}')
                    act('swap')
                    time.sleep(12)
                    act('guard')
                    act(str(i))
                    act('xp' if i==15 else 'after')
                for i in [15,14,6,1,3,5,7,8,9,10,11,12,13]:
                    act(f'/asas equipar wing_{i:02d}')
                    act('selected')
                    send(bot,'exit')
                    time.sleep(1.5)
                    rt.stop(bot)
                    bot=connect()
                    act('/asas')
                    act('restoring')
                    time.sleep(11)
                    act('guard')
                    act('event')
                    time.sleep(1)
                    act('/asas desativar')
                    act('disabled')
                act('/asas equipar wing_08')
                time.sleep(6)
                act('8')
                act('8')
                act('/asas equipar wing_14')
                time.sleep(6)
                act('shared')
                time.sleep(5)
                act('recovered')
                act('/asas desativar')
                act('end')
        finally:
            if other:rt.stop(other)
            if bot:rt.stop(bot)
            rt.stop(server,'stop')

if not (edges or porto or multi):subprocess.run([sys.executable,here/"verify.py",e/"server.log"],check=True)

if multi:subprocess.run([sys.executable,here/"verify_multi.py",e/"server.log"],check=True)
