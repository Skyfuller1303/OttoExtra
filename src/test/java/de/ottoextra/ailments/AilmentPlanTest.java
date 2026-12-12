package de.ottoextra.ailments;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static de.ottoextra.ailments.AilmentPlan.Effect.*;
import static org.junit.jupiter.api.Assertions.*;

class AilmentPlanTest {
    @Test
    void everyKnownNameHasADistinctEffectForPreviewAndSharedState() {
        var seen = EnumSet.noneOf(AilmentPlan.Effect.class);
        for (String name : AilmentNames.ALL) {
            var preview = AilmentPlan.select(List.of(), List.of(name));
            var shared = AilmentPlan.select(List.of(new Condition(name, List.of(), Condition.KIND_LEIDEN)), List.of());
            assertEquals(1, preview.size(), name);
            assertEquals(preview, shared, name);
            assertTrue(seen.addAll(preview), name);
        }
        assertEquals(EnumSet.allOf(AilmentPlan.Effect.class), seen);
    }

    @Test
    void ignoresStatusAndUnknownNamesAndNeverMergesOwnDataIntoPreview() {
        var known = List.of(new Condition("Pocken", List.of(), Condition.KIND_STATUS),
                new Condition("unbekannt", List.of("Verwundet"), Condition.KIND_LEIDEN),
                new Condition("§cTRUNKEN", List.of(), Condition.KIND_LEIDEN));
        assertEquals(Set.of(DRUNK), AilmentPlan.select(known, List.of()));
        assertEquals(Set.of(WOUND), AilmentPlan.select(known, List.of("Verwundet")));
    }

    @Test
    void suppressesOnlyConflictingEffects() {
        assertEquals(Set.of(GANGRENE, COLD, DRUNK, DIRT), AilmentPlan.select(List.of(),
                List.of("Verwundet", "Wundbrand", "Unterkühlung", "Trinksucht", "Trunken", "Verdreckt")));
    }

    @Test
    void previewCyclesGesturesWithPausesAndStopsWhenMoving() {
        var plan = new AilmentPlan(EnumSet.of(STOMACH, TIRED), true, 0);
        for (int i = 0; i < 20; i++) plan.tick(false, false, true, true);
        assertEquals(STOMACH, plan.gesture());
        assertEquals(1, plan.amount(.5f));
        for (int i = 0; i < 35; i++) plan.tick(false, false, true, true);
        assertNull(plan.gesture());
        for (int i = 0; i < 41; i++) plan.tick(false, false, true, true);
        assertEquals(TIRED, plan.gesture());
        plan.tick(true, false, true, true);
        assertNull(plan.gesture());
        for (int i = 0; i < 20; i++) plan.tick(false, false, true, false);
        assertNull(plan.gesture());
    }

    @Test
    void refreshingUnrelatedStatusOrLoreDoesNotResetTimerOrStartPreview() {
        var wound = new Condition("Verwundet", List.of(), Condition.KIND_LEIDEN);
        var stomach = new Condition("Magenleiden", List.of(), Condition.KIND_LEIDEN);
        var status = new Condition("Rast", List.of(), Condition.KIND_STATUS);
        var plan = AilmentPlan.refresh(null, List.of(wound, stomach), 5);
        assertNotNull(plan);
        firstGestureTick(plan, true);
        var updated = new Condition("Verwundet", List.of("Aktualisiert"), Condition.KIND_LEIDEN);
        assertSame(plan, AilmentPlan.refresh(plan, List.of(status, stomach, updated), 5));
        assertEquals(WOUND, plan.gesture());
        assertNotSame(plan, AilmentPlan.refresh(plan, List.of(stomach), 5));
        assertNull(AilmentPlan.refresh(plan, List.of(status), 5));
        var preview = new AilmentPlan(EnumSet.of(WOUND), true, 5);
        assertFalse(AilmentPlan.refresh(preview, List.of(wound), 5).preview);
    }

    @Test
    void quickPreviewResumesWithNextGestureAfterWalkingOrUsingAnItem() {
        var plan = new AilmentPlan(EnumSet.of(STOMACH, TIRED, DICE), true, 0);
        assertEquals(4, firstGestureTick(plan, true));
        assertEquals(STOMACH, plan.gesture());
        plan.tick(true, false, true, true);
        assertNull(plan.gesture());
        assertEquals(4, firstGestureTick(plan, true));
        assertEquals(TIRED, plan.gesture());
        for (int i = 0; i < 80; i++) plan.tick(false, false, true, false);
        assertNull(plan.gesture());
        assertEquals(4, firstGestureTick(plan, true));
        assertEquals(DICE, plan.gesture());
        assertEquals(0f, plan.gestureTime(0));
    }

    @Test
    void reactsOnceToLandingsAndSprintEnd() {
        var plan = new AilmentPlan(EnumSet.of(BRUISE, WOUND), false, 25);
        plan.tick(false, false, false, true);
        assertEquals(0, plan.reaction(0));
        plan.tick(false, false, true, true);
        assertTrue(plan.reaction(0) > 0);
        for (int i = 0; i < 20; i++) plan.tick(true, true, true, true);
        assertEquals(0, plan.reaction(0));
        plan.tick(false, false, true, true);
        assertTrue(plan.reaction(0) > 0);
    }

    @Test
    void allGesturesHaveThreeMotifsAndEachCanBePinned() {
        for (var effect : AilmentPlan.Effect.values()) {
            if (effect == HAUNTING) continue; // Has an independent clock.
            for (int fixed = 0; fixed <= 3; fixed++) {
                var plan = new AilmentPlan(EnumSet.of(effect), true, 0, fixed);
                var first = plan.variants();
                for (int i = 0; i < 305; i++) {
                    plan.tick(false, false, true, true);
                    if (i % 76 == 10) {
                        assertEquals(effect, plan.gesture());
                        assertEquals(fixed == 0 ? 1 + (i / 76) % 3 : fixed, plan.variants().get(effect), effect.name);
                    }
                }
                assertEquals(fixed == 0 ? 1 : fixed, first.get(effect), "Published frame mutated");
            }
        }
    }

    @Test
    void individualMotifsInCombinationAdvanceOnlyOnTheirOwnTurn() {
        var plan = new AilmentPlan(EnumSet.of(DIRT, COLD, STOMACH), true, 0);
        for (int i = 0; i < 240; i++) plan.tick(false, false, true, true);
        assertEquals(2, plan.variants().get(COLD));
        assertEquals(1, plan.variants().get(DIRT));
        assertEquals(1, plan.variants().get(STOMACH));
    }

    @Test
    void ghostDisappearsCompletelyAndReturnsOnAlternatingSidesEvenWhileMoving() {
        var plan = new AilmentPlan(EnumSet.of(HAUNTING), true, 0);
        for (int i = 0; i < 360; i++) {
            int phase = i % 90;
            var ghost = plan.apparition(.5f, true);
            if (phase < 64) {
                assertNotNull(ghost);
                assertEquals(1 + i / 90 % 3, ghost.variant());
                assertEquals(i / 90 % 2 == 0 ? 1 : -1, ghost.side());
                assertTrue(ghost.alpha() >= 0 && ghost.alpha() <= 1);
                if (phase == 0 || phase == 63) assertTrue(ghost.alpha() < .02f);
            } else {
                assertNull(ghost);
            }
            plan.tick(true, false, true, true);
        }
    }

    @Test
    void sleepGesturesRotateIndependentlyOfGhostAndResetWhenWalking() {
        var plan = new AilmentPlan(EnumSet.of(TIRED, HAUNTING), true, 42);
        for (int tick = 1; tick <= 240; tick++) {
            plan.tick(false, false, true, true);
            if (tick % 76 == 10) {
                assertEquals(TIRED, plan.gesture());
                assertEquals(1 + tick / 76 % 3, plan.variants().get(TIRED));
                assertEquals(6.5f, plan.gestureTime(.5f));
            }
            if (tick % 76 == 50) assertNull(plan.gesture());
        }
        plan.tick(true, false, true, true);
        assertNull(plan.gesture());
        assertEquals(0, plan.gestureTime(.5f));
    }

    @Test
    void pinnedPreviewRepeatsAndReducedMotionStaysStill() {
        var plan = new AilmentPlan(EnumSet.of(TIRED, HAUNTING), true, 17, 3);
        var still = plan.apparition(0, false);
        assertNull(still);
        for (int i = 0; i < 250; i++) {
            plan.tick(false, false, true, true);
            if (plan.gesture() != null) assertEquals(3, plan.variants().get(TIRED));
            var ghost = plan.apparition(.5f, true);
            if (ghost != null) assertEquals(3, ghost.variant());
            assertEquals(still, plan.apparition(.5f, false));
        }
        plan.tick(false, false, true, false);
        assertNull(plan.gesture());
    }

    @Test
    void normalGameplayUsesARealRandomGestureDelayAndKeepsPreviewModeSeparate() {
        var plan = new AilmentPlan(EnumSet.of(STOMACH), true, 31, 3, true, new Random(11));
        assertTrue(plan.preview);
        assertEquals(3, plan.variants().get(STOMACH));
        int first = firstGestureTick(plan, true);
        assertTrue(first >= 80 && first <= 180, "first gesture at " + first);
        assertEquals(STOMACH, plan.gesture());
        assertEquals(3, plan.variants().get(STOMACH));
    }

    @Test
    void normalGestureWindowsAndRandomPauseStayInsideRequestedRanges() {
        for (long seed = 0; seed < 24; seed++) {
            var plan = seededNormal(EnumSet.of(STOMACH), seed);
            int first = firstGestureTick(plan, true);
            assertTrue(first >= 80 && first <= 180, "seed=" + seed + " first=" + first);

            for (int i = 0; i < 40; i++) plan.tick(false, false, true, true);
            assertNull(plan.gesture());
            int ended = first + 40;
            int second = nextGestureTick(plan, ended + 1, true);
            int pause = second - ended;
            assertTrue(pause >= 160 && pause <= 360,
                    "seed=" + seed + " pause=" + pause);
        }
    }

    @Test
    void differentAppearancesReceiveFreshRandomizedIntervals() {
        Set<Integer> firstDelays = new java.util.HashSet<>();
        Set<Integer> pauses = new java.util.HashSet<>();
        for (long seed = 0; seed < 20; seed++) {
            var plan = seededNormal(EnumSet.of(STOMACH), seed);
            int first = firstGestureTick(plan, true);
            firstDelays.add(first);
            for (int i = 0; i < 40; i++) plan.tick(false, false, true, true);
            pauses.add(nextGestureTick(plan, first + 41, true) - (first + 40));
        }
        assertTrue(firstDelays.size() > 1);
        assertTrue(pauses.size() > 1);
    }

    @Test
    void injectedRandomSeedReproducesGestureAndGhostSchedules() {
        var first = new AilmentPlan(EnumSet.of(STOMACH, HAUNTING), false, 12, 0,
                false, new Random(55));
        var second = new AilmentPlan(EnumSet.of(STOMACH, HAUNTING), false, 12, 0,
                false, new Random(55));
        for (int tick = 0; tick < 1600; tick++) {
            boolean moving = tick % 97 < 19;
            first.tick(moving, false, true, true);
            second.tick(moving, false, true, true);
            assertEquals(first.gesture(), second.gesture());
            assertEquals(first.variants(), second.variants());
            assertEquals(first.apparition(.5f, true), second.apparition(.5f, true));
        }
    }

    @Test
    void runningAbortsOneGestureAndDoesNotRerollPauseOnEveryMovingTick() {
        var plan = seededNormal(EnumSet.of(STOMACH, TIRED), 912);
        int first = firstGestureTick(plan, true);
        for (int i = 0; i < 7; i++) plan.tick(false, false, true, true);
        plan.tick(true, false, true, true);
        assertNull(plan.gesture());

        for (int i = 0; i < 500; i++) plan.tick(true, false, true, true);
        assertNull(plan.gesture());
        plan.tick(false, false, true, true);
        assertEquals(TIRED, plan.gesture(), "the next queued effect must survive movement");
        assertTrue(first >= 80 && first <= 180);
    }

    @Test
    void combinedGesturesTakeTurnsWithoutLosingTheirOrder() {
        var plan = seededNormal(EnumSet.of(STOMACH, TIRED, DICE), 77);
        int first = firstGestureTick(plan, true);
        assertEquals(STOMACH, plan.gesture());
        int second = finishAndFindNext(plan, first);
        assertEquals(TIRED, plan.gesture());
        int third = finishAndFindNext(plan, second);
        assertEquals(DICE, plan.gesture());
        int fourth = finishAndFindNext(plan, third);
        assertEquals(STOMACH, plan.gesture());
        assertTrue(fourth > third);
    }

    @Test
    void normalGhostHasRandomAppearancesGapsAndNoReducedMotionFallback() {
        Set<Integer> firstStarts = new java.util.HashSet<>();
        Set<Integer> gaps = new java.util.HashSet<>();
        for (long seed = 0; seed < 24; seed++) {
            var plan = new AilmentPlan(EnumSet.of(HAUNTING), false, 0, 3,
                    false, new Random(seed));
            assertNull(plan.apparition(.5f, false));
            int first = firstGhostTick(plan);
            firstStarts.add(first);
            assertTrue(first >= 120 && first <= 280, "seed=" + seed + " first=" + first);
            int firstVariant = plan.variants().get(HAUNTING);
            assertEquals(firstVariant, plan.apparition(.5f, true).variant());
            assertNull(plan.apparition(.5f, false));

            for (int i = 0; i < 64; i++) plan.tick(true, false, true, false);
            assertNull(plan.apparition(.5f, true));
            int gap = nextGhostTick(plan);
            gaps.add(gap);
            assertTrue(gap >= 240 && gap <= 500, "seed=" + seed + " gap=" + gap);
            assertEquals(1 + firstVariant % 3, plan.apparition(.5f, true).variant());
        }
        assertTrue(firstStarts.size() > 1);
        assertTrue(gaps.size() > 1);
    }

    @Test
    void variantsAreInitializedForEveryEffectAndOldSnapshotsStayImmutable() {
        var plan = seededNormal(EnumSet.of(STOMACH, TIRED, HAUNTING), 13);
        Map<AilmentPlan.Effect, Integer> initial = plan.variants();
        assertEquals(EnumSet.of(STOMACH, TIRED, HAUNTING), initial.keySet());
        for (int i = 0; i < 1000; i++) plan.tick(false, false, true, true);
        assertTrue(initial.values().stream().allMatch(v -> v >= 1 && v <= 3));
        assertThrows(UnsupportedOperationException.class, () -> initial.put(DICE, 1));
    }

    private static AilmentPlan seededNormal(Set<AilmentPlan.Effect> effects, long seed) {
        return new AilmentPlan(effects, false, (int) seed, 0, false, new Random(seed));
    }

    private static int firstGestureTick(AilmentPlan plan, boolean canPose) {
        for (int tick = 1; tick <= 500; tick++) {
            plan.tick(false, false, true, canPose);
            if (plan.gesture() != null) return tick;
        }
        fail("No gesture started");
        return -1;
    }

    private static int nextGestureTick(AilmentPlan plan, int startingTick, boolean canPose) {
        for (int offset = 0; offset <= 500; offset++) {
            plan.tick(false, false, true, canPose);
            if (plan.gesture() != null) return startingTick + offset;
        }
        fail("No next gesture started");
        return -1;
    }

    private static int finishAndFindNext(AilmentPlan plan, int start) {
        for (int i = 0; i < 40; i++) plan.tick(false, false, true, true);
        return nextGestureTick(plan, start + 41, true);
    }

    private static int firstGhostTick(AilmentPlan plan) {
        for (int tick = 1; tick <= 500; tick++) {
            plan.tick(true, false, true, false);
            if (plan.apparition(.5f, true) != null) return tick;
        }
        fail("No ghost appeared");
        return -1;
    }

    private static int nextGhostTick(AilmentPlan plan) {
        for (int tick = 1; tick <= 1000; tick++) {
            plan.tick(true, false, true, false);
            if (plan.apparition(.5f, true) != null) return tick;
        }
        fail("No next ghost appeared");
        return -1;
    }
}
