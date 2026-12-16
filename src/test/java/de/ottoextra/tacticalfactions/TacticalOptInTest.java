package de.ottoextra.tacticalfactions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TacticalOptInTest {
    @TempDir Path temp;

    @Test void newProfilesStartDisabledAndUnlockingDoesNotChangeIndividualPreferences() {
        var config = TacticalConfig.load(temp.resolve("new.json"));
        assertFalse(config.tacticsEnabled);
        config.tacticsEnabled = true;
        assertFalse(config.combatActive());
        assertFalse(config.squadHudActive());
        config.squadHudEnabled = true;
        assertTrue(config.squadHudActive());
        assertFalse(config.combatActive());
    }

    @Test void previouslyEnabledPreferencesAreDormantUntilOptInAndSurviveDisabling() throws Exception {
        var path = temp.resolve("saved.json");
        Files.writeString(path, """
                {"schemaVersion":5,"combatMode":true,"squadHudEnabled":true,
                 "accountRelations":{"Alex":"HOSTILE"},
                 "squads":[{"id":"squad:test","name":"Test","alwaysAllied":true,"tablistTop":true,
                 "members":[{"account":"Alex"}]}]}
                """);
        var config = TacticalConfig.load(path);
        var politics = new PoliticalStateService(config);
        assertFalse(config.tacticsEnabled);
        assertFalse(config.combatActive());
        assertFalse(config.squadHudActive());
        assertNull(politics.squadFor(null, "Alex"));
        assertEquals(-1, politics.tablistSquadIndex(null, "Alex"));
        assertEquals(Relation.HOSTILE, politics.resolve(null, "Alex").relation());
        config.tacticsEnabled = true;
        assertTrue(config.save(path));
        assertTrue(politics.squadFor(null, "Alex").alwaysAllied);
        assertEquals(0, politics.tablistSquadIndex(null, "Alex"));
        assertEquals(Relation.ALLIED, politics.resolve(null, "Alex").relation());
        var reloaded = TacticalConfig.load(path);
        assertTrue(reloaded.combatActive());
        assertTrue(reloaded.squadHudActive());
        reloaded.tacticsEnabled = false;
        assertTrue(reloaded.save(path));
        var disabled = TacticalConfig.load(path);
        assertFalse(disabled.combatActive());
        assertFalse(disabled.squadHudActive());
        assertTrue(disabled.combatMode);
        assertTrue(disabled.squadHudEnabled);
        assertEquals("Alex", disabled.squads.getFirst().members.getFirst().account);
        assertEquals(Relation.HOSTILE, disabled.accountRelations.get("alex"));
    }
}
