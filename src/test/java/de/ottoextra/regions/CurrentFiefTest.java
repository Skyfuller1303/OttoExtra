package de.ottoextra.regions;

import com.google.gson.Gson;
import de.ottoextra.api.model.ApiEnvelope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CurrentFiefTest {
    @TempDir Path directory;

    private static ApiEnvelope snapshot(String regions) {
        return new Gson().fromJson("""
                {"ok":true,"snapshot_complete":true,
                 "factions":[{"uuid":"family","region_id":"lehen_12","region_name":"Altenburg"}],
                 "regions":[%s]}
                """.formatted(regions), ApiEnvelope.class);
    }

    private static void awaitWrites(RegionDataService data) throws Exception {
        var field = RegionDataService.class.getDeclaredField("scheduler");
        field.setAccessible(true);
        var scheduler = (ScheduledExecutorService) field.get(data);
        scheduler.submit(() -> {}).get(10, TimeUnit.SECONDS);
    }

    @Test
    void regionRenameWinsOverOldFactionNameAndSurvivesCacheReload() throws Exception {
        var file = directory.resolve("snapshot.json");
        var data = new RegionDataService(null, 60, file);
        try {
            data.applyEnvelope(snapshot("""
                    {"id":"lehen_12","name":"Altenburg","current_faction":{"uuid":"family"}}
                    """), true);
            var family = data.factionByUuid("family").orElseThrow();
            assertEquals("Altenburg", CurrentFief.name(data, family));
            data.applyEnvelope(new Gson().fromJson("""
                    {"ok":true,"snapshot_complete":false,"factions":[],"regions":[
                      {"id":"lehen_12","name":"Altenburg","name_override":"Neuenburg",
                       "current_faction":{"uuid":"family"}}]}
                    """, ApiEnvelope.class), false);
            assertEquals("Neuenburg", CurrentFief.name(data, family));
            assertTrue(data.regionByName("Neuenburg").isPresent());
            awaitWrites(data);
            var reloaded = new RegionDataService(null, 60, file);
            try {
                assertEquals("Neuenburg", CurrentFief.name(reloaded, family));
            } finally {
                reloaded.shutdown();
            }
        } finally {
            data.shutdown();
        }
    }

    @Test
    void movedOrLostHoldingDoesNotKeepAnotherOwnersFief() throws Exception {
        var data = new RegionDataService(null, 60, directory.resolve("snapshot.json"));
        try {
            String transferred = """
                    {"id":"lehen_12","name":"Fremdburg","current_faction":{"uuid":"other"}}
                    """;
            data.applyEnvelope(snapshot(transferred + """
                    ,{"id":"lehen_18","name":"Neue Mark","current_faction":{"uuid":"family"}}
                    """), true);
            var family = data.factionByUuid("family").orElseThrow();
            assertEquals("Neue Mark", CurrentFief.name(data, family));
            data.applyEnvelope(snapshot(transferred), true);
            assertEquals("", CurrentFief.name(data, family));
            data.applyEnvelope(snapshot("""
                    {"id":"lehen_12","name":"Fremdburg","current_faction":null}
                    """), true);
            assertEquals("", CurrentFief.name(data, family));
            awaitWrites(data);
        } finally {
            data.shutdown();
        }
    }
}
