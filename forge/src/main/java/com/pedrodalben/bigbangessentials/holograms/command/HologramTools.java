package com.pedrodalben.bigbangessentials.holograms.command;

import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.*;
import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.persistence.HologramFiles;
import com.pedrodalben.bigbangessentials.holograms.render.*;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import com.pedrodalben.bigbangessentials.npcs.service.NpcManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import static com.pedrodalben.bigbangessentials.holograms.command.HologramCommand.*;

final class HologramTools {
    private static BigBangHologramsManager manager() { return BigBangHologramsManager.getInstance(); }

    static String resolve(CommandSourceStack source, String input) throws CommandSyntaxException {
        if (!input.equals(".selected") && !input.equals(".nearest")) return input;
        var player = source.getPlayerOrException();
        var session = manager().getViewerService().getSession(player);
        if (input.equals(".selected")) {
            if (session.selected != null && manager().exists(session.selected)) return session.selected;
        } else {
            var nearest = manager().getRegistry().queryNearby(player.level().dimension().location(),player.getX(),player.getZ(),32)
                .stream().map(id -> manager().getRegistry().get(id).definition())
                .filter(d -> distance(player,d) <= 1024 && RenderService.permitted(player,d.requiredPermission()))
                .min(Comparator.comparingDouble((HologramDefinition d) -> distance(player,d)).thenComparing(HologramDefinition::id));
            if (nearest.isPresent()) return nearest.get().id();
        }
        throw new SimpleCommandExceptionType(Component.literal("Nenhum holograma encontrado para " + input)).create();
    }

    private static double distance(ServerPlayer player, HologramDefinition d) {
        return player.distanceToSqr(d.location().x()+d.offsetX(),d.location().y()+d.offsetY(),d.location().z()+d.offsetZ());
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        for (String op : List.of("select","center","moveup","movedown","shift","brightness","glow","alignment",
            "rotation","scale","interpolate","animation","background","opacity","shadow","seethrough","width",
            "export","link","unlink","file","countdown","ranking","editor")) {
            String permission = switch (op) {
                case "select" -> HologramPermissions.INFO;
                case "moveup","movedown","center","shift" -> HologramPermissions.MOVE;
                case "export" -> HologramPermissions.EXPORT;
                case "file","link","unlink" -> HologramPermissions.ADMIN;
                default -> HologramPermissions.EDIT;
            };
            root.then(Commands.literal(op).requires(s -> hasPermission(s,permission))
                .then(Commands.argument("id", StringArgumentType.string()).suggests(HologramCommand::suggestIds)
                    .executes(ctx -> execute(ctx.getSource(),op,getId(ctx),""))
                    .then(Commands.argument("options",StringArgumentType.greedyString())
                        .executes(ctx -> execute(ctx.getSource(),op,getId(ctx),StringArgumentType.getString(ctx,"options"))))));
        }
        for (String op : List.of("backup","import","template")) {
            root.then(Commands.literal(op).requires(s -> hasPermission(s,HologramPermissions.ADMIN)
                    || op.equals("import") && hasPermission(s,HologramPermissions.IMPORT))
                .then(Commands.argument("options", StringArgumentType.greedyString())
                    .executes(ctx -> library(ctx.getSource(),op,StringArgumentType.getString(ctx,"options")))));
        }
    }

    static void lines(LiteralArgumentBuilder<CommandSourceStack> root) {
        for (String op : List.of("sethand","blockstate","action","condition")) {
            root.then(Commands.literal(op).requires(s -> !op.equals("action") || hasPermission(s,HologramPermissions.ACTIONS))
                .then(Commands.argument("id",StringArgumentType.string()).suggests(HologramCommand::suggestIds)
                    .then(Commands.argument("page",IntegerArgumentType.integer(1))
                        .then(Commands.argument("index",IntegerArgumentType.integer(1))
                            .executes(ctx -> line(ctx.getSource(),op,getId(ctx),IntegerArgumentType.getInteger(ctx,"page")-1,
                                IntegerArgumentType.getInteger(ctx,"index")-1,""))
                            .then(Commands.argument("options",StringArgumentType.greedyString())
                                .executes(ctx -> line(ctx.getSource(),op,getId(ctx),IntegerArgumentType.getInteger(ctx,"page")-1,
                                    IntegerArgumentType.getInteger(ctx,"index")-1,StringArgumentType.getString(ctx,"options"))))))));
        }
    }

    private static int line(CommandSourceStack source,String op,String id,int page,int index,String options) {
        return mutateLine(source,id,page,index,(lines,d) -> {
            var line = lines.get(index);
            var old = line.extras();
            switch (op) {
                case "sethand" -> line = line.replaceContent(StackCodec.capture(player(source)));
                case "blockstate" -> {
                    if (line.contentType()!=HologramContentType.BLOCK) throw new IllegalArgumentException("Escolha uma linha de bloco");
                    String block = line.blockId().split("\\[",2)[0];
                    if (!options.equals("reset")) block += "["+options+"]";
                    ObjectDisplayContent.parseBlock(block);
                    line = line.replaceContent(HologramLine.block(block));
                }
                case "condition" -> {
                    if (options.startsWith("score:")) {
                        if (!options.matches("score:[A-Za-z0-9_.-]+:-?[0-9]+")) throw new IllegalArgumentException("Use score:objetivo:mínimo");
                        Integer.parseInt(options.split(":")[2]);
                    }
                    if (!options.matches("!?[A-Za-z0-9_.*:-]+")) throw new IllegalArgumentException("Use permissão, !permissão ou none");
                    line = line.withExtras(new HologramLine.Extras(old.actions(),old.itemData(),options.equals("none") ? "" : options));
                }
                case "action" -> {
                    var actions = new ArrayList<>(old.actions());
                    if (options.equals("clear")) actions.clear();
                    else {
                        String[] parts = options.split(" ",3);
                        if (parts.length<2) throw new IllegalArgumentException("Use gatilho tipo [valor] ou clear");
                        var type = HologramActionType.valueOf(parts[1].toUpperCase(Locale.ROOT));
                        if (type==HologramActionType.CONSOLE_COMMAND && !hasPermission(source,HologramPermissions.ADMIN))
                            throw new IllegalArgumentException("Comando de console exige administrador");
                        actions.add(new HologramAction(HologramActionTrigger.valueOf(parts[0].toUpperCase(Locale.ROOT)),
                            type,parts.length==3 ? parts[2] : ""));
                    }
                    line = line.withExtras(new HologramLine.Extras(actions,old.itemData(),old.condition()));
                }
            }
            lines.set(index,line);
            return lines;
        });
    }

    private static ServerPlayer player(CommandSourceStack source) {
        if (source.getPlayer()==null) throw new IllegalArgumentException("Execute como jogador");
        return source.getPlayer();
    }

    private static int success(CommandSourceStack source,String text) {
        source.sendSuccess(() -> Component.literal("§a"+text),false);
        return 1;
    }

    private static int failure(CommandSourceStack source,Exception e) {
        source.sendFailure(Component.literal("§c"+Objects.toString(e.getMessage(),"Argumentos inválidos")));
        return 0;
    }

    private static int library(CommandSourceStack s,String op,String options) {
        var files = new HologramFiles(manager());
        var args = options.trim().split("\\s+");
        try {
            if (op.equals("backup")) {
                if (args[0].equals("restore") && args.length < 2)
                    throw new IllegalArgumentException("Use backup restore <nome> [confirmar]");
                return switch(args[0]) {
                    case "create" -> success(s,files.backup());
                    case "list" -> success(s,"Backups "+files.list("backups"));
                    case "restore" -> success(s,files.restore(args[1],args.length==3 && args[2].equals("confirmar")));
                    default -> throw new IllegalArgumentException("Use create, list ou restore");
                };
            }
            if (op.equals("template") && args[0].equals("list")) return success(s,"Modelos "+files.list("templates"));
            if (op.equals("template") && args.length != 3)
                throw new IllegalArgumentException("Use template save <id> <nome> ou template apply <nome> <id>");
            if (op.equals("template") && args[0].equals("save")) {
                var def = manager().findDefinition(resolve(s,args[1])).orElseThrow();
                files.save("templates",args[2],List.of(def));
                return success(s,"Modelo salvo");
            }
            boolean template = op.equals("template");
            if (template && !args[0].equals("apply")) throw new IllegalArgumentException("Use save, apply ou list");
            var def = files.single(template ? "templates" : "exports",args[template ? 1 : 0]);
            if (!hasPermission(s,HologramPermissions.ADMIN) && (def.metadata().containsKey("source.file")
                || def.metadata().containsKey("source.npc") || def.pages().stream().anyMatch(p ->
                    !p.actions().isEmpty() || p.lines().stream().anyMatch(l -> !l.extras().actions().isEmpty()))))
                throw new IllegalArgumentException("Importação com ações ou vínculos exige administrador");
            String id = template ? args[2] : args.length>1 ? args[1] : def.id();
            var builder = copyDefinition(def,id);
            if (template) {
                var player = player(s);
                var metadata = new HashMap<>(def.metadata());
                metadata.remove("source.npc");
                builder.metadata(metadata).location(new HologramLocation(player.level().dimension(),player.getX(),player.getY()+2.2,player.getZ()));
            }
            manager().create(builder.build());
            return success(s,"Criado "+id);
        } catch (Exception e) { return failure(s,e); }
    }

    private static int execute(CommandSourceStack s,String op,String id,String options) {
        try {
            var def = manager().findDefinition(id).orElseThrow(() -> new IllegalArgumentException("Holograma inexistente"));
            switch(op) {
                case "select" -> {
                    manager().getViewerService().getSession(player(s)).selected = def.id();
                    return success(s,"Selecionado "+def.id());
                }
                case "editor" -> {
                    HologramEditor.open(player(s),def);
                    return 1;
                }
                case "export" -> {
                    String name = options.isBlank() ? def.id().replaceAll("[^a-zA-Z0-9_-]","_") : options;
                    new HologramFiles(manager()).save("exports",name,List.of(def));
                    return success(s,"Exportado para exports/"+name+".json");
                }
                case "file" -> {
                    if (!options.equals("off")) {
                        var file = new HologramFiles(manager()).path("text",options,".txt");
                        if (!java.nio.file.Files.isRegularFile(file)) throw new IllegalArgumentException("Arquivo ausente " + file.getFileName());
                    }
                }
            }
            return mutateHologram(s,id,(b,d) -> apply(b,d,op,options.trim()));
        } catch (Exception e) { return failure(s,e); }
    }

    private static int color(String value, boolean alpha) {
        if (!value.matches("#?[a-fA-F0-9]{6}("+ (alpha ? "[a-fA-F0-9]{2}" : "") +")?"))
            throw new IllegalArgumentException("Cor hexadecimal inválida");
        String hex = value.replace("#","");
        return (int) Long.parseLong((alpha && hex.length()==6 ? "ff" : "") + hex,16);
    }

    private static double offset(String value) {
        double n = Double.parseDouble(value);
        if (!Double.isFinite(n) || Math.abs(n)>1024) throw new IllegalArgumentException("Deslocamento inválido");
        return n;
    }

    static HologramDefinitionBuilder apply(HologramDefinitionBuilder b,HologramDefinition d,String op,String value) {
        var metadata = new HashMap<>(d.metadata());
        String[] parts = value.split("\\s+");
        var loc = d.location();
        switch(op) {
            case "center" -> b.location(new HologramLocation(loc.dimension(),Math.floor(loc.x())+.5,loc.y(),Math.floor(loc.z())+.5));
            case "moveup","movedown" -> b.location(new HologramLocation(loc.dimension(),loc.x(),
                loc.y()+(op.equals("moveup") ? 1 : -1)*offset(value.isEmpty() ? "0.1" : value),loc.z()));
            case "shift" -> {
                if (parts.length!=3) throw new IllegalArgumentException("Use x y z");
                b.location(new HologramLocation(loc.dimension(),loc.x()+offset(parts[0]),loc.y()+offset(parts[1]),loc.z()+offset(parts[2])));
            }
            case "shadow","seethrough" -> {
                if (!Set.of("on","off").contains(value)) throw new IllegalArgumentException("Use on ou off");
                if (op.equals("shadow")) b.shadow(value.equals("on")); else b.seeThrough(value.equals("on"));
            }
            case "width" -> b.lineWidth(DisplayStyle.bounded(value,1,4096));
            case "opacity" -> b.textOpacity((byte)DisplayStyle.bounded(value,0,255));
            case "background" -> b.backgroundColor(value.equals("transparent") ? 0 : color(value,true));
            case "glow" -> {
                var color = net.minecraft.ChatFormatting.getByName(value);
                if (color != null && color.getColor()!=null) value = String.format("%06x",color.getColor());
                if (!value.equals("off")) color(value,false);
                metadata.put("visual.glow",value);
            }
            case "scale","rotation","brightness","animation","alignment","interpolate" -> {
                if (op.equals("scale") && parts.length==1) value = value+" "+value+" "+value;
                if (op.equals("animation") && parts.length==1) value += " 80";
                if (op.equals("brightness") && parts.length==1 && !value.equals("auto")) value += " "+value;
                int count = switch(op) {
                    case "scale","rotation" -> 3;
                    case "brightness" -> value.equals("auto") ? 1 : 2;
                    case "animation" -> 2;
                    default -> 1;
                };
                parts = value.split("\\s+");
                if (parts.length!=count) throw new IllegalArgumentException("Esperados "+count+" valores");
                metadata.put("visual."+op,String.join(" ",parts));
            }
            case "link" -> {
                var npc = NpcManager.getInstance().find(value).orElseThrow(() -> new IllegalArgumentException("NPC inexistente"));
                metadata.put("source.npc",npc.id());
                b.location(com.pedrodalben.bigbangessentials.holograms.service.LiveContent.npcLocation(npc));
            }
            case "unlink" -> metadata.remove("source.npc");
            case "file" -> {
                if (value.equals("off")) metadata.remove("source.file");
                else metadata.put("source.file",value);
            }
            case "countdown" -> {
                long end = value.matches("[0-9]+") ? java.time.Instant.now().plusSeconds(Long.parseLong(value)).getEpochSecond()
                    : java.time.Instant.parse(value).getEpochSecond();
                metadata.put("countdown",Long.toString(end));
                if (d.pages().stream().flatMap(p -> p.lines().stream()).noneMatch(l -> l.persistentValue().contains("{countdown}"))) {
                    var pages = new ArrayList<>(d.pages());
                    var page = pages.get(0);
                    var lines = new ArrayList<>(page.lines());
                    lines.add(HologramLine.text("{countdown}"));
                    pages.set(0,new HologramPage(lines,page.actions(),page.durationTicks(),page.requiredPermission(),page.flags()));
                    b.pages(pages);
                }
            }
            case "ranking" -> {
                if (value.equals("off")) metadata.remove("source.ranking");
                else {
                    if (!value.matches("[a-z0-9_-]+|(?:score|jobs):[a-zA-Z0-9_.-]+")) throw new IllegalArgumentException("Ranking inválido");
                    metadata.put("source.ranking",value);
                }
            }
            default -> throw new IllegalArgumentException("Opção desconhecida");
        }
        return b.metadata(metadata);
    }
}
