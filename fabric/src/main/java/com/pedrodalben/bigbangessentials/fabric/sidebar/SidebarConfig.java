package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

record SidebarConfig(boolean enabled, boolean visible, String title, List<String> lines) {
    static final SidebarConfig OFF = new SidebarConfig(false, false, "", List.of());
    private static final Pattern TOKEN = Pattern.compile("\\{(money|badges|chapter|cap|rank|medals|elo)\\}");

    static SidebarConfig load(Path path) throws IOException {
        if (Files.notExists(path)) {
            Files.createDirectories(path.getParent());
            try (var defaults = SidebarConfig.class.getResourceAsStream("/sidebar-porto.yml")) {
                if (defaults == null) throw new IOException("sidebar-porto.yml");
                Files.copy(defaults, path);
            }
        }
        try (var stream = Files.newInputStream(path)) {
            return read(stream);
        }
    }

    static SidebarConfig read(InputStream stream) {
        var opts = new LoaderOptions();
        opts.setAllowDuplicateKeys(false);
        opts.setMaxAliasesForCollections(0);
        opts.setCodePointLimit(8192);
        Object raw = new Yaml(new SafeConstructor(opts)).load(stream);
        if (!(raw instanceof Map<?, ?> map) || !map.keySet().equals(Set.of("enabled","visible","title","lines"))
                || !(map.get("enabled") instanceof Boolean enabled)
                || !(map.get("visible") instanceof Boolean visible)
                || !(map.get("lines") instanceof List<?> lines) || lines.isEmpty() || lines.size() > 15)
            throw new IllegalArgumentException("enabled, visible, title, lines (1–15)");
        String title = validate(map.get("title"));
        if (title.replaceAll("&[0-9a-flor]", "").isBlank() || title.contains("{"))
            throw new IllegalArgumentException("title");
        if (lines.stream().filter(MissionRows.SLOT::equals).count() > 1)
            throw new IllegalArgumentException("bloco de missões repetido");
        return new SidebarConfig(enabled, visible, title, lines.stream().map(SidebarConfig::validate).toList());
    }

    private static String validate(Object o) {
        if (!(o instanceof String line) || line.length() > 96 || line.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("linha");
        if (line.equals(MissionRows.SLOT)) return line;
        String plain = TOKEN.matcher(line).replaceAll("").replaceAll("&[0-9a-flor]", "");
        if (plain.matches(".*[{}&§].*")) throw new IllegalArgumentException("cor ou campo inválido");
        return line;
    }

    List<String> render(Map<String, String> values) {
        return lines.stream().map(line -> TOKEN.matcher(line).replaceAll(m ->
                java.util.regex.Matcher.quoteReplacement(values.getOrDefault(m.group(1), "—")))).toList();
    }
}
