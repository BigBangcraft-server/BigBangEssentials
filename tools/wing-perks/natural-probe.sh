#!/bin/bash
set -eu
runtimeRoot=$(realpath "$2")
modsRoot=$(realpath "$3")
jar=$(realpath "$1")
alerts=${4:-}
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
cd "$work"
mkdir -p mods classes .fabric
ln -s "$runtimeRoot/runtime" runtime
cp -r "$runtimeRoot/.fabric/remappedJars" .fabric/
cp "$jar" mods/
cp "$modsRoot"/{Cobblemon-fabric*,fabric-api*,fabric-language-kotlin*,architectury*}.jar mods/
if [ -n "$alerts" ]; then cp "$alerts" "$5" mods/; fi
cat > Probe.java <<'END'
package probe;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
public class Probe implements PreLaunchEntrypoint {
    public void onPreLaunch() {
        try {
            var loader = getClass().getClassLoader();
            String prefix = "com.cobblemon.mod.common.";
            for (var name : new String[]{"api.spawning.spawner.PlayerSpawner","api.spawning.selection.FlatSpawnablePositionWeightedSelector",
                    "api.spawning.detail.PokemonSpawnAction","api.pokemon.PokemonProperties","entity.pokemon.PokemonEntity",
                    "net.minecraft.class_1297","net.minecraft.class_1676","io.github.stainlessstasis.cobblemon_spawn_alerts.core.CobblemonSpawnAlerts"}) {
                if (name.startsWith("io.") && !net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cobblemon_spawn_alerts")) continue;
                var type = Class.forName(name.startsWith("net.") || name.startsWith("io.") ? name : prefix+name,false,loader);
                System.out.println("LOADED "+type);
            }
            System.out.println("PROBE_OK");
            System.exit(0);
        } catch (Throwable ex) { ex.printStackTrace(); System.exit(1); }
    }
}
END
echo '{"schemaVersion":1,"id":"naturalprobe","version":"1.0.0","entrypoints":{"preLaunch":["probe.Probe"]}}' > classes/fabric.mod.json
javac -proc:none -d classes -cp runtime/fabric-loader-0.20.1.jar Probe.java
jar cf mods/probe.jar -C classes .
timeout 100s nice -n 15 java -XX:ActiveProcessorCount=2 -Xmx1400M -Dmixin.debug.export=true -Dbigbangessentials.wings.trialPlayer=00000000-0000-0000-0000-000000000001 -cp "$(cat runtime/classpath.txt)" net.fabricmc.loader.impl.launch.knot.KnotServer nogui
grep -alr 'NaturalRoll\|NaturalIsolation' .mixin.out/class > transformed
cat transformed
expected=7
if [ -n "$alerts" ]; then expected=8; fi
test "$(wc -l < transformed)" -eq "$expected"
