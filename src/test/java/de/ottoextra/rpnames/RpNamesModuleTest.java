package de.ottoextra.rpnames;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RpNamesModuleTest {

    @Test
    void firstPollDoesNotOverrideALiveTitleObservedSinceJoin() {
        var module = new RpNamesModule();
        var profile = new de.ottoextra.rpnames.model.LocalRpProfile();
        profile.title = "Graf";
        profile.titleRevision = 1;
        assertFalse(module.changedTablistTitle(profile, "Ritter"));
        assertFalse(module.changedTablistTitle(profile, "Ritter"));
        assertTrue(module.changedTablistTitle(profile, "Prior"));
    }

    @Test
    void profileLockAlsoPreventsRawTitleUpdates() {
        var module = new RpNamesModule();
        var profile = new de.ottoextra.rpnames.model.LocalRpProfile();
        profile.locked = true;
        assertFalse(module.changedTablistTitle(profile, "Graf"));
        profile.locked = false;
        profile.titleRevision = 1;
        assertTrue(module.changedTablistTitle(profile, "Graf"));
    }

    @Test
    void unchangedTablistDoesNotReapplyAnOldTitleAfterChatUpdates() {
        var module = new RpNamesModule();
        var profile = new de.ottoextra.rpnames.model.LocalRpProfile();
        assertTrue(module.changedTablistTitle(profile, "Ritter"));
        profile.title = "Graf";
        assertFalse(module.changedTablistTitle(profile, "Ritter"));
        assertTrue(module.changedTablistTitle(profile, "Freiherr"));
        profile.titleLocked = true;
        assertFalse(module.changedTablistTitle(profile, "Prior"));
        profile.titleLocked = false;
        assertTrue(module.changedTablistTitle(profile, "Prior"));
    }

    @Test
    void combatBossBarMatchesCaseInsensitively() {
        assertTrue(RpNamesModule.isCombatBossBarName("IM KAMPF"));
        assertTrue(RpNamesModule.isCombatBossBarName("im kampf"));
        assertTrue(RpNamesModule.isCombatBossBarName("Im KaMpF"));
    }

    @Test
    void combatBossBarMatchesInsideVisibleText() {
        assertTrue(RpNamesModule.isCombatBossBarName("Status: IM KAMPF!"));
    }

    @Test
    void localMeetPrefillAvoidsUnnecessaryApiLookup() {
        de.ottoextra.rpnames.model.LocalRpProfile profile =
                new de.ottoextra.rpnames.model.LocalRpProfile();
        assertFalse(RpNamesModule.hasLocalMeetPrefill(profile, null));

        profile.rpName = "Krämerin Ada";
        assertTrue(RpNamesModule.hasLocalMeetPrefill(profile, null));

        profile.rpName = "Unbekannt";
        assertTrue(RpNamesModule.hasLocalMeetPrefill(profile,
                new RpNamesServices.MeetSuggestion("Botin Ulrike", "")));
        assertFalse(RpNamesModule.hasLocalMeetPrefill(profile,
                new RpNamesServices.MeetSuggestion("  ", "Bote")));
    }

    @Test
    void unknownPlaceholderCannotSuppressIdentityLookup() {
        var profile = new de.ottoextra.rpnames.model.LocalRpProfile();
        profile.rpName = " Unbekannt ";
        assertFalse(RpNamesModule.hasLocalMeetPrefill(profile, null));
        assertFalse(RpNamesModule.hasLocalMeetPrefill(null,
                new RpNamesServices.MeetSuggestion(" Unbekannt ", "Graf")));
    }

    @Test
    void unrelatedOrIncompleteBossBarsDoNotMatch() {
        assertFalse(RpNamesModule.isCombatBossBarName(null));
        assertFalse(RpNamesModule.isCombatBossBarName(""));
        assertFalse(RpNamesModule.isCombatBossBarName("Kampf beginnt"));
        assertFalse(RpNamesModule.isCombatBossBarName("IM  KAMPF"));
        assertFalse(RpNamesModule.isCombatBossBarName("IM KÄMPFERLAGER"));
    }
}
