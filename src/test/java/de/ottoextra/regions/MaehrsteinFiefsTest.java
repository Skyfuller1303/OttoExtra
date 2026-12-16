package de.ottoextra.regions;

import com.google.gson.Gson;
import de.ottoextra.api.model.RegionRecord;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaehrsteinFiefsTest {
    private static final Gson GSON = new Gson();

    @Test void inactiveChildUsesItsOwnFiefNameForTheMissingFactionHudValue() {
        RegionRecord root = region("""
                {"region_id":"4","name":"Heldweg","name_override":"Mährstein"}
                """);
        RegionRecord child = region("""
                {"region_id":"2","name":"Eberfeld","parent_region_ref":"lehen_4"}
                """);
        Map<String, RegionRecord> byRef = Map.of("lehen_4", root);

        assertEquals("Eberfeld", MaehrsteinFiefs.hudFactionFallback(child, byRef::get));
        assertEquals("Mährstein", MaehrsteinFiefs.hudFactionFallback(root, ignored -> null));
    }

    @Test void renamedRootIsMatchedByItsCurrentNameAndUnrelatedFiefStaysEmpty() {
        RegionRecord renamed = region("""
                {"region_id":"4","name":"Neuheim","name_override":"Neuheim"}
                """);
        RegionRecord child = region("""
                {"name":"Eberfeld","parent_region_ref":"lehen_4"}
                """);
        RegionRecord unrelated = region("""
                {"region_id":"44","name":"Andersdorf"}
                """);

        assertEquals("", MaehrsteinFiefs.hudFactionFallback(child, ignored -> renamed));
        assertEquals("", MaehrsteinFiefs.hudFactionFallback(unrelated, ignored -> null));
    }

    private RegionRecord region(String json) { return GSON.fromJson(json, RegionRecord.class); }
}
