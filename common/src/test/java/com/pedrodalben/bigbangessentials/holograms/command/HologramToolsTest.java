package com.pedrodalben.bigbangessentials.holograms.command;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import com.pedrodalben.bigbangessentials.holograms.persistence.HologramFiles;
import com.pedrodalben.bigbangessentials.holograms.render.DisplayStyle;
import com.pedrodalben.bigbangessentials.holograms.service.*;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HologramToolsTest {
    private HologramDefinition sample() {
        return HologramDefinition.builder("shop").ownerId("bigbangessentials:admin").persistent(true)
            .location(new HologramLocation(Level.OVERWORLD,-1.9,72,5.8)).lines(List.of("Shop")).build();
    }

    private HologramDefinition edit(HologramDefinition def,String op,String value) {
        return HologramTools.apply(def.toBuilder(),def,op,value).build();
    }

    @Test void commandsAndEditor() {
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
        HologramCommand.register(dispatcher);
        var root = dispatcher.getRoot().getChild("bbholo");
        for (String op : List.of("editor","ranking","countdown","file","backup","template","link","select","center","shift","export","import"))
            assertNotNull(root.getChild(op),op);
        for (String op : List.of("sethand","blockstate","condition","edit","action"))
            assertNotNull(root.getChild("line").getChild(op),op);
        assertEquals(19,HologramEditor.menu(9).pages().get("main").items().size());
    }

    @Test void positioningAndClock() {
        var centered = edit(sample(),"center","");
        assertEquals(-1.5,centered.location().x());
        assertEquals(5.5,centered.location().z());
        var moved = edit(centered,"shift","1 2 -3");
        assertEquals(74,moved.location().y());
        var timer = edit(edit(moved,"countdown","60"),"countdown","30");
        assertEquals(2,timer.pages().get(0).lines().size());
        assertEquals("01:01:01", LiveContent.remaining(3661));
        assertEquals("Encerrado", LiveContent.remaining(-1));
    }

    @Test void visualOptionsComposeAndRespectLimits() {
        var def = edit(edit(edit(sample(),"scale","2 3 4"),"brightness","15 4"),"alignment","right");
        def = edit(edit(def,"glow","#ff0022"),"animation","spin 40");
        var style = DisplayStyle.of(def,10,true);
        assertEquals(90,style.yaw());
        assertEquals(0,DisplayStyle.of(def,10,false).yaw());
        assertEquals(16,style.alignment());
        assertEquals(0xff0022,style.glow());
        assertEquals(3,style.y());
        assertEquals((15<<4)|(4<<20),style.brightness());
        assertThrows(IllegalArgumentException.class,()->DisplayStyle.of(edit(sample(),"scale","NaN"),0,true));
        assertThrows(IllegalArgumentException.class,()->edit(sample(),"ranking","file:secret"));
    }

    @Test void exportPreservesLineActionsItemDataAndConditions(@TempDir Path root) throws Exception {
        var files = new HologramFiles(BigBangHologramsManager.getInstance(),root);
        var action = new HologramAction(HologramActionTrigger.SHIFT_LEFT_CLICK,HologramActionType.OPEN_MENU,"shop");
        var line = HologramLine.item("minecraft:diamond").withExtras(new HologramLine.Extras(List.of(action),"{count:2}","score:wins:2"));
        var page = new HologramPage(List.of(line),List.of(),0,"",Set.of());
        var def = sample().toBuilder().pages(List.of(page)).build();
        files.save("exports","shop",List.of(def));
        var restored = files.single("exports","shop").pages().get(0).lines().get(0);
        assertEquals("{count:2}",restored.extras().itemData());
        assertEquals("score:wins:2",restored.extras().condition());
        assertEquals("shop",restored.extras().actions().get(0).payload());
        assertThrows(java.io.IOException.class,()->files.save("exports","shop",List.of(def)));
    }

    @Test void libraryRejectsTraversalAndSymbolicLinks(@TempDir Path root) throws Exception {
        var files = new HologramFiles(BigBangHologramsManager.getInstance(),root);
        assertThrows(IllegalArgumentException.class,()->files.path("text","../config",".txt"));
        Files.createSymbolicLink(root.resolve("text"),root);
        assertThrows(java.io.IOException.class,()->files.path("text","foo",".txt"));
    }

    @Test void previewIsReadOnlyAndRestoreExcludesSystemDefinitions(@TempDir Path root) throws Exception {
        var manager = mock(BigBangHologramsManager.class);
        var files = new HologramFiles(manager,root);
        var admin = sample();
        var system = HologramCommand.copyDefinition(admin,"crate:one").ownerId("crates").build();
        when(manager.getDefinitions()).thenReturn(List.of(admin,system));
        files.save("backups","empty",List.of());
        assertTrue(files.restore("empty",false).contains("1 remoções"));
        verify(manager,never()).replaceAdministrative(any(),any());
        files.restore("empty",true);
        verify(manager).replaceAdministrative(List.of(),List.of(admin.id()));
        assertEquals(2,files.list("backups").size());
    }
}
