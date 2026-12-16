package de.ottoextra.rpnames.store;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TitleUnlockMigrationTest {
    private static final String V1 = """
            {"schemaVersion":1,"players":[
              {"accountName":"Person","uuid":"abc","rpName":"Lina","title":"Prior","titleLocked":true,
               "knowledgeState":"MANUAL","notes":"Bekannt","favorite":true,"colors":{"chatNameColor":"#123456"}},
              {"accountName":"Protected","locked":true,"knowledgeState":"MANUAL_LOCKED",
               "titleLocked":true,"rpName":"Alma","title":"Gräfin"},
              {"accountName":"Empty","titleLocked":true,"title":""}
            ]}
            """;

    @TempDir Path temp;

    private LocalRpIdentityStore open() {
        var store = new LocalRpIdentityStore(temp.resolve("known-players.json"), temp.resolve("backups"));
        store.load();
        return store;
    }

    @Test void onlyTitleLocksAreClearedOnceAndBackedUp() throws Exception {
        Path file = temp.resolve("known-players.json");
        Files.writeString(file, V1);
        var store = open();
        try {
            var p = store.find("abc", "Person").orElseThrow();
            assertFalse(p.titleLocked);
            assertEquals("Prior", p.title);
            assertEquals("Lina", p.rpName);
            assertEquals("Bekannt", p.notes);
            assertTrue(p.favorite);
            assertEquals("#123456", p.colors.chatNameColor);
            assertFalse(store.findByName("Empty").orElseThrow().titleLocked);
            var protectedPerson = store.findByName("Protected").orElseThrow();
            assertTrue(protectedPerson.locked);
            assertFalse(protectedPerson.titleLocked);
            assertFalse(store.updateTitleIfChanged("Protected", null, "Ritter"));
            store.importServerGui("Protected", null, "Neu", "Herzogin", "Adel");
            store.importApi("Protected", null, "Neu", "Herzogin", "Adel");
            assertEquals("Gräfin", protectedPerson.title);
            assertEquals("Alma", protectedPerson.rpName);
            store.importServerGui("Person", "abc", "Servername", "Äbtissin", "Klerus");
            assertEquals("Äbtissin", p.title);
            assertEquals("Lina", p.rpName);
            store.saveNow();
            store.updateManual("Person", p2 -> p2.titleLocked = true, false);
            store.updateManual("Empty", p2 -> p2.titleLocked = true, false);
        } finally {
            store.shutdown();
        }
        assertEquals(2, JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                .get("schemaVersion").getAsInt());
        var next = open();
        try {
            assertTrue(next.findByName("Person").orElseThrow().titleLocked);
            assertFalse(next.updateTitleIfChanged("Person", "abc", "Graf"));
            assertFalse(next.updateTitleIfChanged("Empty", null, "Graf"));
            assertEquals("", next.findByName("Empty").orElseThrow().title);
            assertEquals("Äbtissin", next.findByName("Person").orElseThrow().title);
        } finally {
            next.shutdown();
        }
        try (var files = Files.walk(temp.resolve("backups"))) {
            var backups = files.filter(Files::isRegularFile).toList();
            assertEquals(1, backups.size());
            assertEquals(V1, Files.readString(backups.getFirst()));
        }
    }

    @Test void recoveryAlsoMigratesFilesWithoutASchemaAndPersistsTheResult() throws Exception {
        Path file = temp.resolve("known-players.json");
        Files.writeString(file, "{broken");
        Files.writeString(temp.resolve("known-players.previous.json"),
                V1.replace("\"schemaVersion\":1,", ""));
        var store = open();
        try {
            assertEquals(LocalRpIdentityStore.RepairStatus.RESTORED, store.lastRepairResult().status());
            assertFalse(store.findByName("Person").orElseThrow().titleLocked);
        } finally {
            store.shutdown();
        }
        var saved = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        assertEquals(2, saved.get("schemaVersion").getAsInt());
        assertEquals(3, saved.getAsJsonArray("players").size());
    }
}
