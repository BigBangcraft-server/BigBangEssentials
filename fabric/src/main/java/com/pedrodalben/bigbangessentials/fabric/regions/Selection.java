package com.pedrodalben.bigbangessentials.fabric.regions;

import java.io.Reader;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

record Selection(String id, int priority, ResourceLocation dimension, UUID team, Bounds bounds,
                 boolean noHunger, boolean noFall, boolean noPush, boolean nativeCollision) {
    record Bounds(int minX, int minZ, int maxX, int maxZ) {
        Bounds {
            if (minX < -1875000 || minZ < -1875000 || maxX >= 1875000 || maxZ >= 1875000
                    || minX > maxX || minZ > maxZ || (maxX-minX+1L)*(maxZ-minZ+1L) > 65536)
                throw new IllegalArgumentException("Limites de chunks inválidos ou muito grandes");
        }
        boolean contains(long key) {
            int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
            return minX <= x && x <= maxX && minZ <= z && z <= maxZ;
        }
    }

    private static final Set<String> KEYS = Set.of("id","enabled","priority","dimension","team",
            "chunks","noHunger","noFall","noPush","nativeCollision");

    static List<Selection> read(Reader input) {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(0);
        options.setCodePointLimit(262144);
        Object doc = new Yaml(new SafeConstructor(options)).load(input);
        if (!(doc instanceof Map<?,?> root) || !root.keySet().equals(Set.of("regions"))
                || !(root.get("regions") instanceof List<?> entries) || entries.size() > 128)
            throw new IllegalArgumentException("Esperada lista regions com até 128 entradas");
        var ids = new HashSet<String>();
        var result = new ArrayList<Selection>();
        for (var entry : entries) {
            if (!(entry instanceof Map<?,?> m) || !KEYS.containsAll(m.keySet())
                    || !(m.get("id") instanceof String id) || !id.matches("[a-z0-9_-]{1,48}") || !ids.add(id))
                throw new IllegalArgumentException("Campo desconhecido ou id inválido/repetido na região " + (ids.size()+1));
            if (!(m.get("priority") instanceof Integer priority) || !(m.get("enabled") instanceof Boolean enabled)
                    || !(m.get("dimension") instanceof String dim) || !dim.contains(":")
                    || !(m.get("noHunger") instanceof Boolean hunger) || !(m.get("noFall") instanceof Boolean fall)
                    || !(m.get("noPush") instanceof Boolean push))
                throw new IllegalArgumentException(id + ": confira dimensão, prioridade e booleanos obrigatórios");
            if (m.containsKey("nativeCollision") && !(m.get("nativeCollision") instanceof Boolean))
                throw new IllegalArgumentException(id + ": nativeCollision deve ser booleano");
            UUID team = null;
            if (m.containsKey("team")) {
                var raw = String.valueOf(m.get("team"));
                team = UUID.fromString(raw);
                if (!team.toString().equalsIgnoreCase(raw)) throw new IllegalArgumentException(id + ": UUID inválido");
            }
            Bounds bounds = null;
            if (m.containsKey("chunks")) {
                if (!(m.get("chunks") instanceof List<?> c) || c.size()!=4 || !c.stream().allMatch(Integer.class::isInstance))
                    throw new IllegalArgumentException(id + ": chunks requer [minX, minZ, maxX, maxZ]");
                bounds = new Bounds((int)c.get(0), (int)c.get(1), (int)c.get(2), (int)c.get(3));
            }
            if (team == null && bounds == null) throw new IllegalArgumentException(id + ": informe team ou chunks");
            var selection = new Selection(id, priority, ResourceLocation.parse(dim), team, bounds, hunger, fall, push, Boolean.TRUE.equals(m.get("nativeCollision")));
            if (enabled) result.add(selection);
        }
        result.sort(Comparator.comparingInt(Selection::priority).reversed());
        return List.copyOf(result);
    }
}
