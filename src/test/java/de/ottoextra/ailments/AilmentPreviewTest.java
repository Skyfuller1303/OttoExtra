package de.ottoextra.ailments;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AilmentPreviewTest {

    @AfterEach
    void clearPreview() {
        AilmentPreview.clear();
    }

    @Test
    void startsInactiveAndClears() {
        assertTrue(AilmentPreview.names().isEmpty());
        assertFalse(AilmentPreview.active());
        assertTrue(AilmentPreview.activate("Pocken"));
        assertEquals(List.of("Pocken"), AilmentPreview.names());
        assertEquals(0, AilmentPreview.variant());

        AilmentPreview.clear();

        assertTrue(AilmentPreview.names().isEmpty());
        assertFalse(AilmentPreview.active());
        assertEquals(0, AilmentPreview.variant());
    }

    @Test
    void normalTimingIsLocalAndResetsOnTheNextQuickPreview() {
        assertTrue(AilmentPreview.suggestionOptions("").contains("normal"));
        assertTrue(AilmentPreview.suggestionOptions("normal ").contains("Magenleiden"));
        assertFalse(AilmentPreview.suggestionOptions("normal ").contains("normal"));
        assertTrue(AilmentPreview.suggestionOptions("normal Heimsuchung ").contains("2"));
        assertTrue(AilmentPreview.activate("normal Verwundet Magenleiden Heimsuchung 2"));
        assertTrue(AilmentPreview.normalTiming());
        assertEquals(2, AilmentPreview.variant());
        assertEquals(List.of("Verwundet", "Magenleiden", "Heimsuchung"), AilmentPreview.names());
        assertFalse(AilmentPreview.activate("normal"));
        assertTrue(AilmentPreview.normalTiming());
        assertTrue(AilmentPreview.activate("Magenleiden"));
        assertFalse(AilmentPreview.normalTiming());
        assertTrue(AilmentPreview.activate("NORMAL Muede"));
        AilmentPreview.clear();
        assertFalse(AilmentPreview.normalTiming());
    }

    @Test
    void acceptsUmlautsAndAsciiSpellings() {
        assertEquals(List.of("Unterkühlung", "Übermüdet"),
                AilmentPreview.resolveNames("Unterkuehlung Uebermuedet"));
        assertEquals(List.of("Unterkühlung", "Übermüdet"),
                AilmentPreview.resolveNames("Unterkühlung Übermüdet"));
    }

    @Test
    void acceptsMultipleNamesAndDeduplicates() {
        assertEquals(List.of("Pocken", "Wundbrand", "Heimsuchung"),
                AilmentPreview.resolveNames("Pocken Wundbrand Heimsuchung Pocken"));
        assertEquals(List.of("Pocken", "Wundbrand"),
                AilmentPreview.resolveNames("Pocken, Wundbrand"));
    }

    @Test
    void rejectsUnknownOrEmptyInputWithoutReplacingPreview() {
        assertTrue(AilmentPreview.activate("Heimsuchung 2"));
        List<String> oldNames = AilmentPreview.names();

        assertFalse(AilmentPreview.activate("Heimsuchung 4"));
        assertFalse(AilmentPreview.activate("Pocken 4"));
        assertFalse(AilmentPreview.activate("Pocken unbekannt"));
        assertFalse(AilmentPreview.activate(""));
        assertEquals(List.of("Heimsuchung"), AilmentPreview.names());
        assertSame(oldNames, AilmentPreview.names());
        assertEquals(2, AilmentPreview.variant());
    }

    @Test
    void acceptsFixedVariantsAndOvermuedetAliases() {
        assertTrue(AilmentPreview.activate("Heimsuchung 2"));
        assertEquals(List.of("Heimsuchung"), AilmentPreview.names());
        assertEquals(2, AilmentPreview.variant());

        assertTrue(AilmentPreview.activate("Muede 3"));
        assertEquals(List.of("Übermüdet"), AilmentPreview.names());
        assertEquals(3, AilmentPreview.variant());

        assertTrue(AilmentPreview.activate("Müde 1"));
        assertEquals(List.of("Übermüdet"), AilmentPreview.names());
        assertEquals(1, AilmentPreview.variant());
        assertTrue(AilmentPreview.activate("müde"));
        assertEquals(0, AilmentPreview.variant());

        assertTrue(AilmentPreview.activate("Pocken 2"));
        assertEquals(List.of("Pocken"), AilmentPreview.names());
        assertEquals(2, AilmentPreview.variant());
    }

    @Test
    void acceptsFixedVariantsForEveryAilmentAndCombinations() {
        for (String name : AilmentNames.ALL) {
            for (int variant = 1; variant <= 3; variant++) {
                assertTrue(AilmentPreview.activate(name + " " + variant), name + " " + variant);
                assertEquals(List.of(name), AilmentPreview.names());
                assertEquals(variant, AilmentPreview.variant());
            }
        }

        assertTrue(AilmentPreview.activate("Heimsuchung Pocken Unterkuehlung 3"));
        assertEquals(List.of("Heimsuchung", "Pocken", "Unterkühlung"), AilmentPreview.names());
        assertEquals(3, AilmentPreview.variant());
    }

    @Test
    void supportsFixedVariantInMixedSelectionAndCreatesFreshImmutableNames() {
        assertTrue(AilmentPreview.activate("Verwundet Heimsuchung 2"));
        List<String> first = AilmentPreview.names();
        assertEquals(List.of("Verwundet", "Heimsuchung"), first);
        assertEquals(2, AilmentPreview.variant());
        assertThrows(UnsupportedOperationException.class, () -> first.add("Pocken"));

        assertTrue(AilmentPreview.activate("Verwundet Heimsuchung 2"));
        assertNotSame(first, AilmentPreview.names());
        assertEquals(2, AilmentPreview.variant());

        assertTrue(AilmentPreview.activate("Verwundet Heimsuchung"));
        assertNotSame(first, AilmentPreview.names());
        assertEquals(0, AilmentPreview.variant());

        List<String> normal = AilmentPreview.names();
        assertTrue(AilmentPreview.activate("Verwundet Heimsuchung"));
        assertNotSame(normal, AilmentPreview.names());
        assertEquals(0, AilmentPreview.variant());
    }

    @Test
    void resetClearsFixedVariant() {
        assertTrue(AilmentPreview.activate("Übermüdet 3"));

        AilmentPreview.clear();

        assertTrue(AilmentPreview.names().isEmpty());
        assertEquals(0, AilmentPreview.variant());
    }

    @Test
    void suggestionsOfferAliasesAndOnlyRelevantVariantNumbers() {
        List<String> first = AilmentPreview.suggestionOptions("");
        assertTrue(first.contains("aus"));
        assertTrue(first.contains("Müde"));
        assertTrue(first.contains("Muede"));

        List<String> eligible = AilmentPreview.suggestionOptions("Heimsuchung ");
        assertTrue(eligible.containsAll(List.of("1", "2", "3")));
        for (String name : AilmentNames.ALL) {
            assertTrue(AilmentPreview.suggestionOptions(name + " ").containsAll(List.of("1", "2", "3")), name);
        }
        assertTrue(AilmentPreview.suggestionOptions("Verwundet Lausbefall ").contains("1"));
        assertFalse(AilmentPreview.suggestionOptions("unbekannt ").contains("1"));
        assertFalse(AilmentPreview.suggestionOptions("Pocken 2 ").contains("1"));
    }
}
