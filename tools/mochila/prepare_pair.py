"""Adapt a copy of the wardrobe 36 Fabric fixture. Never launches a server or game."""
import pathlib, sys, textwrap
source, target = [pathlib.Path(p).resolve() for p in sys.argv[1:]]
target.mkdir(parents=True, exist_ok=False)
for name in ('ActivityChecks.java', 'LabServer.java'):
    (target/name).write_bytes((source/name).read_bytes())
client = (source/'LabClient.java').read_text()
marker = '                Files.writeString(Path.of("reply"),state);'
assert client.count(marker) == 1
client = client.replace(marker, '''                if (player instanceof net.minecraft.class_746 local) {
                    var container = local.field_7512;
                    if (container.field_7761.size() == 90) {
                        if (text.startsWith("move ")) {
                            var op = text.split(" ");
                            mc.field_1761.method_2906(container.field_7763,Integer.parseInt(op[1]),
                                Integer.parseInt(op[2]), op[3].equals("shift") ?
                                net.minecraft.class_1713.field_7794 : net.minecraft.class_1713.field_7790,local);
                        }
                        state += " storage90 cursor="+container.method_34255().method_7947();
                        for (int k=0;k<90;k++) {
                            var stack=container.method_7611(k).method_7677();
                            if (!stack.method_7960()) state+=" s"+k+"="+stack.method_7947()+",";
                        }
                    }
                }
''' + marker)
(target/'LabClient.java').write_text(client)
runner=(source/'run.py').read_text()
assert "private loopback namespace required" in runner and runner.count("'-Dbigbangessentials.gems.wardrobe=true'")==1
runner=runner.replace("'-Dbigbangessentials.gems.wardrobe=true'", """'-Dbigbangessentials.gems.wardrobe=true',
        '-Dbigbangessentials.gems.wardrobe.bags=true','-Dbigbangessentials.mochila.storage=true'""")
start=runner.index('        def test():')
end=runner.index('        test()\n', start)
body=(pathlib.Path(__file__).parent/'pair.py').read_text()
runner=runner[:start]+textwrap.indent(body,'        ')+runner[end:]
compile(runner,'run.py','exec')
(target/'run.py').write_text(runner)
print('Prepared only. Requires exclusive lab lock and a disposable loopback namespace.')
