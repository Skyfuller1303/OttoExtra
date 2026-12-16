package de.ottoextra.ailments;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Presentation only. All timing is in game ticks, including partial ticks during rendering. */
final class AilmentPlan {
    enum Effect {
        GANGRENE("Wundbrand"), POX("Pocken"), WOUND("Verwundet"), HAUNTING("Heimsuchung"),
        COLD("Unterkühlung"), STOMACH("Magenleiden"), DRUNK("Trunken"), BRUISE("Prellung"),
        TIRED("Übermüdet"), THIRST("Trinksucht"), LICE("Lausbefall"), DIRT("Verdreckt"), DICE("Spielsucht");

        final String name;

        Effect(String name) {
            this.name = name;
        }
    }

    private static final Effect[] ALL = Effect.values();

    static Set<Effect> select(List<Condition> known, List<String> preview) {
        EnumSet<Effect> selected = EnumSet.noneOf(Effect.class);
        if (!preview.isEmpty()) {
            for (String name : preview) add(selected, name);
        } else {
            for (Condition condition : known) {
                if (condition.isLeiden()) AilmentNames.match(condition.name()).ifPresent(name -> add(selected, name));
            }
        }
        if (selected.contains(Effect.GANGRENE)) selected.remove(Effect.WOUND);
        if (selected.contains(Effect.DRUNK)) selected.remove(Effect.THIRST);
        return selected;
    }

    private static void add(Set<Effect> selected, String name) {
        for (Effect e : ALL) if (e.name.equals(name)) selected.add(e);
    }

    /** Changes to unrelated statuses, lore or list order must not restart the animation clocks. */
    static AilmentPlan refresh(AilmentPlan previous, List<Condition> known, int seed) {
        Set<Effect> current = select(known, List.of());
        if (current.isEmpty()) return null;
        if (previous != null && !previous.preview && previous.effects.equals(current)) return previous;
        return new AilmentPlan(current, false, seed);
    }

    final Set<Effect> effects;
    final boolean preview;
    private final int fixedVariant;
    private final boolean fastPreview;
    private final RandomGenerator random;
    private final Effect[] gestures;
    private int age;
    private final Set<Effect> played = EnumSet.noneOf(Effect.class);
    private Map<Effect, Integer> variants;
    private boolean airborne;
    private boolean ran;
    private int reaction;
    private Effect gesture;
    private int elapsed;
    private int nextGestureAt;
    private int gestureStartedAt = -1;
    private int nextGestureIndex;
    private final int ghostPeriod;
    private int nextGhostAt;
    private int ghostStartedAt = -1;
    private int ghostCycle;

    AilmentPlan(Set<Effect> effects, boolean preview, int seed) {
        this(effects, preview, seed, 0, false, new Random());
    }

    AilmentPlan(Set<Effect> effects, boolean preview, int seed, int variant) {
        this(effects, preview, seed, variant, false, new Random());
    }

    AilmentPlan(Set<Effect> effects, boolean preview, int seed, int variant, boolean normalTiming) {
        this(effects, preview, seed, variant, normalTiming, new Random());
    }

    AilmentPlan(Set<Effect> effects, boolean preview, int seed, int variant,
                boolean normalTiming, RandomGenerator random) {
        this.effects = effects;
        this.preview = preview;
        fixedVariant = preview ? variant : 0;
        fastPreview = preview && !normalTiming;
        this.random = java.util.Objects.requireNonNull(random, "random");
        gestures = effects.stream().filter(e -> e != Effect.HAUNTING).toArray(Effect[]::new);
        // Fast preview keeps the established four-tick gesture and 90-tick ghost cycles.
        ghostPeriod = fastPreview ? 90 : 0;
        age = 0;
        var initial = new EnumMap<Effect, Integer>(Effect.class);
        for (Effect e : effects) initial.put(e, variant(preview ? 0 : Math.floorMod(seed + e.ordinal(), 3)));
        variants = Map.copyOf(initial);
        nextGestureAt = fastPreview ? 4 : randomTicks(4, 9);
        nextGhostAt = fastPreview ? 0 : randomTicks(6, 14);
    }

    void tick(boolean moving, boolean sprinting, boolean onGround, boolean canPose) {
        age++;
        if (reaction > 0) reaction--;
        if (onGround && airborne && effects.contains(Effect.BRUISE)) reaction = 15;
        if (ran && !sprinting && (effects.contains(Effect.WOUND) || effects.contains(Effect.GANGRENE))) reaction = 26;
        ran = sprinting;
        airborne = !onGround;
        tickGhost();
        if (gestures.length == 0) return;
        if (!canPose || moving || !onGround) {
            if (gesture != null) {
                finishGesture();
                if (!fastPreview) nextGestureAt = age + randomTicks(8, 18);
            }
            // Resume at the next queued gesture instead of replaying the first after each stop.
            if (fastPreview) nextGestureAt = age + 4;
            return;
        }
        if (gesture != null) {
            elapsed = age - gestureStartedAt;
            if (elapsed < 40) return;
            finishGesture();
            nextGestureAt = age + (fastPreview ? 36 : randomTicks(8, 18));
        }
        if (age < nextGestureAt) return;

        Effect next = gestures[nextGestureIndex];
        nextGestureIndex = (nextGestureIndex + 1) % gestures.length;
        updateGestureVariant(next);
        gesture = next;
        gestureStartedAt = age;
        elapsed = 0;
    }

    private void finishGesture() {
        gesture = null;
        elapsed = 0;
        gestureStartedAt = -1;
    }

    private void updateGestureVariant(Effect effect) {
        // Preserve the motif between gestures. Old snapshots remain immutable.
        if (fixedVariant == 0 && !played.add(effect)) {
            var changed = new EnumMap<>(variants);
            changed.put(effect, 1 + variants.get(effect) % 3);
            variants = Map.copyOf(changed);
        }
    }

    private void tickGhost() {
        if (ghostPeriod != 0) return;
        if (ghostStartedAt >= 0) {
            if (age - ghostStartedAt >= 64) {
                ghostStartedAt = -1;
                ghostCycle++;
                nextGhostAt = age + randomTicks(12, 25);
            }
        } else if (effects.contains(Effect.HAUNTING) && age >= nextGhostAt) {
            ghostStartedAt = age;
        }
    }

    private int randomTicks(int minSeconds, int maxSeconds) {
        return 20 * (minSeconds + random.nextInt(maxSeconds - minSeconds + 1));
    }

    Effect gesture() {
        return gesture;
    }

    float amount(float partial) {
        if (gesture == null) return 0;
        float t = elapsed + partial;
        return Math.min(1, Math.min(t / 10f, (40f - t) / 8f));
    }

    float reaction(float partial) {
        return Math.clamp((reaction - partial) / 12f, 0f, 1f);
    }

    private int variant(int cycle) {
        return fixedVariant == 0 ? 1 + cycle % 3 : fixedVariant;
    }

    Map<Effect, Integer> variants() {
        return variants;
    }

    float gestureTime(float partial) {
        return gesture == null ? 0 : elapsed + partial;
    }

    record Apparition(int variant, int side, float phase, float alpha) {}

    Apparition apparition(float partial, boolean motion) {
        if (!effects.contains(Effect.HAUNTING)) return null;
        if (!motion) return null;
        int cycle;
        int side;
        float phase;
        if (ghostPeriod > 0) {
            cycle = age / ghostPeriod;
            phase = (age % ghostPeriod + partial);
            side = cycle % 2 == 0 ? 1 : -1;
            if (phase <= 0 || phase >= 64) return null;
        } else {
            if (ghostStartedAt < 0) return null;
            cycle = ghostCycle;
            phase = age - ghostStartedAt + partial;
            side = cycle % 2 == 0 ? 1 : -1;
            if (phase < 0 || phase >= 64) return null;
        }
        float t = phase / 64;
        float fade = Math.min(1, Math.min(t / .18f, (1 - t) / .24f));
        int motif = fastPreview ? variant(cycle)
                : variant(cycle + variants.get(Effect.HAUNTING) - 1);
        return new Apparition(motif, side, t, fade * fade * (3 - 2 * fade));
    }
}
