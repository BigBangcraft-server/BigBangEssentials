package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.scores.DisplaySlot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeBoardTest {
    @Test void defaultOffAndNoBrokenConfigAccepted() throws Exception {
        try (var defaults = getClass().getResourceAsStream("/sidebar-porto.yml")) {
            var config = SidebarConfig.read(defaults);
            assertFalse(config.enabled());
            assertTrue(config.visible());
            assertEquals("&6&lBigMonCraft", config.title());
            assertFalse(config.lines().toString().contains("Porto dos Sinos"));
            assertEquals(MissionRows.SLOT, config.lines().get(1));
            assertTrue(config.render(Map.of("money","$ 0,00")).contains("&fMoney &e$ 0,00"));
            assertFalse(config.lines().toString().matches(".*(Jogadores|Latência|Diárias).*"));
        }
        for (String invalid : List.of("[]", "['{invalid}']", "['&xfoo']", "[12]", "[true]",
                "[" + "'x',".repeat(16) + "]")) {
            var yaml = "enabled: true\nvisible: true\ntitle: test\nlines: " + invalid;
            assertThrows(RuntimeException.class, () -> SidebarConfig.read(
                    new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8))));
        }
    }

    @Test void chapterAndRealProfileFormat() {
        assertEquals("Estradas abertas", PortoData.chapter(Set.of("licenca_porto")));
        assertEquals("Depois da Liga", PortoData.chapter(Set.of("licenca_porto","rota_54")));
        var values = new HashMap<String,String>();
        PortoData.profile(values, "Graduação iniciante  •  Medalhas 0  •  Elo 500");
        assertEquals(Map.of("rank","iniciante","medals","0","elo","500"),values);
    }

    @Test void negotiatedLoginDiffReloadConflictAndReturn() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var b = new NativeBoard();
        var packets = new ArrayList<Packet<?>>();
        var lines = List.of("Money $ 0,00", "", "Jornada", "Estradas abertas");
        b.update(false,"Porto",lines,packets::add);
        assertTrue(packets.isEmpty());
        b.update(true,"Porto",lines,packets::add);
        assertEquals(NativeBoard.OWNER, ((ClientboundSetObjectivePacket)packets.getFirst()).getObjectiveName());
        assertEquals(DisplaySlot.SIDEBAR, ((ClientboundSetDisplayObjectivePacket)packets.getLast()).getSlot());
        assertEquals(7,packets.size());
        packets.clear();
        b.update(true,"Porto",lines,packets::add);
        assertTrue(packets.isEmpty());
        var changed = new ArrayList<>(lines);
        changed.set(0,"Money $ 1,00");
        b.update(true,"Porto",changed,packets::add);
        assertEquals(1,packets.size());
        assertInstanceOf(ClientboundSetScorePacket.class,packets.getFirst());
        packets.clear();
        b.update(true,"BigMonCraft",changed.subList(0,3),packets::add);
        assertEquals(2,((ClientboundSetObjectivePacket)packets.getFirst()).getMethod());
        assertInstanceOf(ClientboundResetScorePacket.class,packets.getLast());
        packets.clear();
        b.update(true,"",List.of(),packets::add);
        assertEquals(1,packets.size());
        var remove = (ClientboundSetObjectivePacket) packets.getFirst();
        assertEquals(NativeBoard.NAME,remove.getObjectiveName());
        assertEquals(1,remove.getMethod());
        packets.clear();
        b.update(true,"Porto",lines,packets::add);
        assertEquals(6,packets.size());
        packets.clear();
        b.update(false,"",List.of(),packets::add);
        assertEquals(2,packets.size());
        assertEquals(NativeBoard.OWNER,((ClientboundSetObjectivePacket)packets.getLast()).getObjectiveName());
    }
}
