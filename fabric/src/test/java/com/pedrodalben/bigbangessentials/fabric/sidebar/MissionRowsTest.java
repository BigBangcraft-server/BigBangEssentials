package com.pedrodalben.bigbangessentials.fabric.sidebar;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MissionRowsTest {
    private static final List<String> TEMPLATE = List.of("Money", "{missions}", "", "Jornada", "Estradas abertas",
            "Insígnias", "Limite", "", "Treinador", "Graduação", "Medalhas");
    @Test void noPinLeavesNoPlaceholderOrHeading() {
        var rows = MissionRows.merge(TEMPLATE, List.of());
        assertEquals(10, rows.size());
        assertEquals("Money", rows.getFirst());
        assertFalse(rows.contains("{missions}"));
    }

    @Test void selectedPinAndThreeMorePrecedeSecondaryStats() {
        var active = new MissionRows.Pin("fixed/visita_inicial", "Converse com Lia no píer","0/1","Dica");
        var second = new MissionRows.Pin("fixed/fish", "Peixe", "2/8", "Pesque no lago");
        var rows = MissionRows.merge(TEMPLATE, MissionRows.format(List.of(active, second,
                new MissionRows.Pin("fixed/train","Treine","2/5",""),
                new MissionRows.Pin("fixed/win","Vença","1/3",""))));
        assertTrue(rows.size() <= 15);
        assertTrue(MissionRows.merge(TEMPLATE, MissionRows.format(List.of(active, second))).size() <= 13);
        assertTrue(rows.get(1).contains("0/1"));
        assertTrue(rows.get(2).contains("Lia"));
        assertTrue(rows.get(3).contains("guia"));
        assertTrue(rows.get(4).contains("2/8"));
        assertTrue(rows.contains("Jornada"));
        assertTrue(rows.contains("Estradas abertas"));
    }

    @Test void pendingRewardAndNewPhaseReplacePriorText() {
        var done = new MissionRows.Pin("fixed/visita_inicial", "Lia","1/1","/jornada → Prêmios → Resgatar");
        var next = new MissionRows.Pin("fixed/boas_vindas","Abra a Jornada","0/1","Leia");
        assertTrue(MissionRows.format(List.of(done)).toString().contains("Resgatar"));
        var rows = MissionRows.format(List.of(next));
        assertTrue(rows.toString().contains("Celular"));
        assertFalse(rows.toString().contains("Lia"));
    }
}
