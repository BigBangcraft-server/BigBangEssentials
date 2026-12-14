package com.pedrodalben.bigbangessentials.holograms.persistence;

import com.google.gson.*;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class HologramFiles {
    private final Path root;
    private final BigBangHologramsManager manager;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    public HologramFiles(BigBangHologramsManager manager) {
        this(manager, ResourceUtil.getConfigPath("hologram-library"));
    }

    public HologramFiles(BigBangHologramsManager manager, Path root) {
        this.manager = manager;
        this.root = root;
    }

    public Path path(String folder, String name, String suffix) throws IOException {
        if (!Set.of("backups","templates","exports","text").contains(folder)
            || !name.matches("[a-zA-Z0-9_-]{1,80}") || !Set.of(".json",".txt").contains(suffix))
            throw new IllegalArgumentException("Nome inválido. Use letras, números, hífen e sublinhado");
        Path dir = root.resolve(folder);
        Path file = dir.resolve(name + suffix);
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(dir) || Files.isSymbolicLink(file))
            throw new IOException("Links simbólicos não são permitidos");
        Files.createDirectories(dir);
        return file;
    }

    public List<String> list(String folder) throws IOException {
        try (var files = Files.list(path(folder,"index",".json").getParent())) {
            return files.filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS))
                .map(f -> f.getFileName().toString()).filter(n -> n.endsWith(".json"))
                .map(n -> n.substring(0,n.length()-5)).sorted().toList();
        }
    }

    private static boolean editable(HologramDefinition def) {
        return def.persistenceMode() == HologramPersistenceMode.PERSISTENT
            && def.ownerId().equals("bigbangessentials:admin");
    }

    public void save(String folder, String name, Collection<HologramDefinition> defs) throws IOException {
        JsonArray array = new JsonArray();
        for (var def : defs) {
            if (!editable(def)) throw new IllegalArgumentException("Somente hologramas administrativos persistentes");
            array.add(HologramPersistenceService.writeDefinition(def));
        }
        Path file = path(folder,name,".json");
        Path temp = Files.createTempFile(file.getParent(), "export-", ".tmp");
        try {
            Files.writeString(temp,JSON.toJson(array));
            if (Files.size(temp) > 32L*1024*1024) throw new IOException("Arquivo maior que 32 MiB");
            Files.move(temp,file);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public String backup() throws IOException {
        String name = "backup-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0,6);
        save("backups",name,manager.getDefinitions().stream().filter(HologramFiles::editable).toList());
        return name;
    }

    public List<HologramDefinition> read(String folder, String name) throws IOException {
        Path file = path(folder,name,".json");
        if (Files.size(file) > 32L*1024*1024) throw new IOException("Arquivo maior que 32 MiB");
        List<HologramDefinition> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (var element : JsonParser.parseString(Files.readString(file)).getAsJsonArray()) {
            var def = manager.sanitize(HologramPersistenceService.readDefinition(element.getAsJsonObject()));
            var loc = def.location();
            if (!editable(def) || !ids.add(def.id()) || def.id().contains("..") || def.id().contains(":/")
                || !Double.isFinite(loc.x()) || !Double.isFinite(loc.y()) || !Double.isFinite(loc.z()))
                throw new IOException("Definição inválida ou duplicada " + def.id());
            result.add(def);
        }
        return result;
    }

    public String restore(String name, boolean apply) throws IOException {
        var defs = read("backups",name);
        Set<String> ids = new HashSet<>();
        for (var def : defs) {
            ids.add(def.id());
            if (manager.findDefinition(def.id()).filter(d -> !editable(d)).isPresent())
                throw new IOException("ID reservado " + def.id());
        }
        var removed = manager.getDefinitions().stream().filter(HologramFiles::editable)
            .map(HologramDefinition::id).filter(id -> !ids.contains(id)).toList();
        String summary = defs.size() + " definições, " + removed.size() + " remoções";
        if (!apply) return summary + ". Para aplicar, use restore " + name + " confirmar";
        String prior = backup();
        manager.replaceAdministrative(defs,removed);
        return summary + ". Cópia anterior " + prior;
    }

    public HologramDefinition single(String folder,String name) throws IOException {
        var definitions = read(folder,name);
        if (definitions.size()!=1) throw new IOException("Esperado um holograma");
        return definitions.get(0);
    }
}
