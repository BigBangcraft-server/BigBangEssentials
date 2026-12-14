package com.pedrodalben.bigbangessentials.holograms.command;

import com.pedrodalben.bigbangessentials.holograms.api.HologramDefinition;
import com.pedrodalben.bigbangessentials.holograms.service.BigBangHologramsManager;
import com.pedrodalben.bigbangessentials.menu.MenuSystem;
import com.pedrodalben.bigbangessentials.menu.model.*;
import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

final class HologramEditor {
    private static final String ID = "bbe_hologram_editor";

    static void open(ServerPlayer player, HologramDefinition def) {
        BigBangHologramsManager.getInstance().getViewerService().getSession(player).selected = def.id();
        var menus = MenuSystem.getInstance();
        int count = Math.min(9,def.pages().get(0).lines().size());
        menus.getRegistry().registerMenu(menu(count));
        menus.getMenuService().openMenu(player, ID+count, new MenuContext(player.getUUID(),"pt_BR",Map.of(),
            Map.of("hologram_id",def.id()),"holograms","bbholo editor",UUID.randomUUID()));
    }

    static MenuDefinition menu(int count) {
        Map<String,MenuItemDefinition> items = new LinkedHashMap<>();
        button(items,10,"feather","Subir 0,25 bloco","moveup .selected 0.25",false);
        button(items,11,"compass","Centralizar","center .selected",false);
        button(items,12,"anvil","Descer 0,25 bloco","movedown .selected 0.25",false);
        button(items,14,"glowstone","Luz máxima","brightness .selected 15",false);
        button(items,15,"clock","Luz ambiente","brightness .selected auto",false);
        button(items,16,"spyglass","Ver detalhes","info .selected",true);
        button(items,20,"gold_ingot","Contorno dourado","glow .selected gold",false);
        button(items,21,"iron_ingot","Remover contorno","glow .selected off",false);
        button(items,23,"ink_sac","Ativar sombra","shadow .selected on",false);
        button(items,24,"paper","Remover sombra","shadow .selected off",false);
        for (int i=1;i<=count;i++) button(items,35+i,"writable_book","Editar página 1 · linha "+i,
            "line edit .selected 1 "+i,true);
        var page = new MenuPageDefinition("main",true,null,List.of(),items,new PageLayoutSpec(),Map.of());
        String title = "Holograma · {hologram_id}";
        return new MenuDefinition(ID+count,1,54,Component.literal(title),title,Map.of(),null,List.of(),
            Map.of("main",page),List.of(),null,null,MenuFlags.defaultFlags(),Map.of());
    }

    private static void button(Map<String,MenuItemDefinition> items,int slot,String icon,String title,String cmd,boolean close) {
        String key = "edit_"+slot;
        var item = new ItemSpec("minecraft:"+icon,1,null,title,Map.of(),List.of("/bbholo "+cmd),
            Map.of(),null,null,List.of(),Map.of(),Map.of(),null,null,null,null);
        var action = new ActionSpec("run_player_command",key,0,1.0,false,true,Map.of("command","bbholo "+cmd),
            List.of(),List.of(),List.of(),"holograms",List.of());
        items.put(key,new MenuItemDefinition(key,new SlotBinding("main",List.of(slot),false,0,false,null),
            item,null,null,List.of(),List.of(),List.of(action),List.of(),false,false,close,false,false,0,Map.of(),List.of()));
    }
}
