package de.ottoextra.regions;

import com.google.gson.Gson;
import de.ottoextra.api.OttoExtraApiClient;
import de.ottoextra.api.model.ApiEnvelope;
import de.ottoextra.api.model.RegionRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RegionActivityOwnershipTest {
    private static final Gson JSON = new Gson();
    private static final String ACTIVITY = """
            [{"id":"lehen_6","name":"Merdorf","player_gathering":"2"},
             {"id":"lehen_18","name":"Oberpölt","player_gathering":"1"},
             {"id":"lehen_12","name":"Dunberg","player_gathering":"2"}]
            """;
    private static final String CURRENT = """
            {"ok":true,"snapshot_complete":true,
             "factions":[{"uuid":"lav","name":"Lavendelaue","region_name":"Merdorf"},
                         {"uuid":"may","name":"Mayenburg","region_name":"Oberpölt"},
                         {"uuid":"sa","name":"Sankt Aegidius","region_name":"Dunberg","lord_name":"Mayenburg"},
                         {"uuid":"old1","name":"Holdstewik","region_name":"Merdorf"},
                         {"uuid":"old2","name":"Nordhaven","region_name":"Oberpölt"}],
             "regions":[{"id":"lehen_6","name":"Merdorf","current_faction":{"uuid":"lav","name":"Lavendelaue"}},
                        {"id":"lehen_18","name":"Oberpölt","current_faction":{"uuid":"may","name":"Mayenburg"}},
                        {"id":"lehen_12","name":"Dunberg","parent_region_ref":"lehen_18",
                         "current_faction":{"uuid":"sa","name":"Sankt Aegidius","lord_name":"Mayenburg"}}]}
            """;

    @TempDir Path temp;
    private RegionDataService data;

    private void awaitTasks() throws Exception {
        var field = RegionDataService.class.getDeclaredField("scheduler");
        field.setAccessible(true);
        ((ScheduledExecutorService) field.get(data)).submit(() -> {}).get(10, TimeUnit.SECONDS);
    }

    @AfterEach void close() throws Exception {
        if (data != null) {
            awaitTasks();
            data.shutdown();
        }
    }

    @Test void delayedBootstrapRebindsTheSameLevelsWithoutShowingOwnersFromDisk() throws Exception {
        var path = temp.resolve("snapshot.json");
        Files.writeString(path, """
                {"regions":[{"id":"lehen_6","current_faction":{"uuid":"old1","name":"Holdstewik"}},
                            {"id":"lehen_18","current_faction":{"uuid":"old2","name":"Nordhaven"}},
                            {"id":"lehen_12","current_faction":{"uuid":"may","name":"Mayenburg"}}]}
                """);
        var bootstrap = new CompletableFuture<ApiEnvelope>();
        AtomicInteger details = new AtomicInteger();
        var api = (OttoExtraApiClient) Proxy.newProxyInstance(OttoExtraApiClient.class.getClassLoader(),
                new Class<?>[]{OttoExtraApiClient.class}, (proxy, method, args) -> {
                    if (method.getName().equals("bootstrap")) return bootstrap;
                    details.incrementAndGet();
                    return CompletableFuture.completedFuture(null);
                });
        data = new RegionDataService(api, 120, path);
        data.onServerJoin(false);
        data.applyActivityJson(ACTIVITY);
        long received = data.activityUpdatedAtMs();
        assertEquals(List.of("Dunberg", "Merdorf", "Oberpölt"),
                data.activityEntries().stream().map(RegionDataService.ActivityEntry::displayName).toList());
        assertTrue(data.activityEntries().stream().noneMatch(RegionDataService.ActivityEntry::confirmed));
        bootstrap.complete(JSON.fromJson(CURRENT, ApiEnvelope.class));
        assertEquals(List.of(new RegionDataService.ActivityEntry("lehen6", "Lavendelaue", 2, true),
                        new RegionDataService.ActivityEntry("lehen12", "Sankt Aegidius", 2, true),
                        new RegionDataService.ActivityEntry("lehen18", "Mayenburg", 1, true)),
                data.activityEntries());
        assertEquals(received, data.activityUpdatedAtMs());
        data.prefetchEntry("Merdorf");
        data.prefetchEntry("Lavendelaue");
        awaitTasks();
        assertEquals(0, details.get(), "No HTTP detail requests for an already indexed entry banner");
        data.prefetchEntry("Unbekannt");
        awaitTasks();
        assertEquals(1, details.get());
        data.onDisconnect();
        assertTrue(data.activityEntries().isEmpty());
        assertEquals(0, data.gatheringCount("lehen_6"));
    }

    @Test void delayedDetailCannotUndoANewerOwnerRenameOrTransfer() {
        var old = JSON.fromJson(CURRENT, ApiEnvelope.class);
        var merdorf = new CompletableFuture<RegionRecord>();
        var oberpoelt = new CompletableFuture<RegionRecord>();
        var api = (OttoExtraApiClient) Proxy.newProxyInstance(OttoExtraApiClient.class.getClassLoader(),
                new Class<?>[]{OttoExtraApiClient.class}, (proxy, method, args) ->
                        "Merdorf".equals(args[0]) ? merdorf : oberpoelt);
        data = new RegionDataService(api, 120, temp.resolve("snapshot.json"));
        data.applyEnvelope(old, true);
        data.applyActivityJson(ACTIVITY);
        var first = data.requestRegionDetailAsync("Merdorf");
        var second = data.requestRegionDetailAsync("Oberpölt");
        data.applyEnvelope(JSON.fromJson("""
                {"ok":true,"snapshot_complete":false,
                 "factions":[{"uuid":"lav","name":"Neuer Name","region_name":"Merdorf"}],
                 "regions":[{"id":"lehen_18","name":"Oberpölt","current_faction":{"uuid":"other","name":"Wechsel"}}]}
                """, ApiEnvelope.class), false);
        merdorf.complete(old.regions().getFirst());
        oberpoelt.complete(old.regions().get(1));
        first.join();
        second.join();
        assertEquals(List.of("Neuer Name", "Sankt Aegidius", "Wechsel"),
                data.activityEntries().stream().map(RegionDataService.ActivityEntry::displayName).toList());
    }

    @Test void renameTransferAndLossRefreshWithoutWaitingForTheNextActivityPoll() {
        data = new RegionDataService(null, 120, temp.resolve("snapshot.json"));
        data.applyEnvelope(JSON.fromJson(CURRENT, ApiEnvelope.class), true);
        data.applyActivityJson("""
                [{"id":"lehen_6","name":"Oberpölt","player_gathering":2}]
                """);
        assertEquals("Lavendelaue", data.activityEntries().getFirst().displayName());
        assertEquals(0, data.gatheringCount("Oberpölt"));
        data.applyEnvelope(JSON.fromJson("""
                {"ok":true,"factions":[{"uuid":"lav","name":"Neu","region_name":"Merdorf"}],"regions":[]}
                """, ApiEnvelope.class), false);
        assertEquals("Neu", data.activityEntries().getFirst().displayName());
        data.applyEnvelope(JSON.fromJson("""
                {"ok":true,"factions":[],"regions":[{"id":"lehen_6","name":"Merdorf",
                  "current_faction":{"uuid":"lav","name":"Neu aus Detail"}}]}
                """, ApiEnvelope.class), false);
        assertEquals("Neu aus Detail", data.activityEntries().getFirst().displayName());
        data.applyEnvelope(JSON.fromJson("""
                {"ok":true,"factions":[],"regions":[{"id":"lehen_6","name":"Merdorf",
                  "current_faction":{"uuid":"new","name":"Neue Familie"}}]}
                """, ApiEnvelope.class), false);
        assertEquals("Neue Familie", data.activityEntries().getFirst().displayName());
        data.applyEnvelope(JSON.fromJson("""
                {"ok":true,"factions":[],"regions":[{"id":"lehen_6","name":"Merdorf",
                  "name_override":"Freie Mark","current_faction":null}]}
                """, ApiEnvelope.class), false);
        assertEquals("Freie Mark", data.activityEntries().getFirst().displayName());
        assertEquals(2, data.gatheringCount("lehen_6"));
        data.applyActivityJson("[]");
        assertTrue(data.activityEntries().isEmpty());
    }
}
