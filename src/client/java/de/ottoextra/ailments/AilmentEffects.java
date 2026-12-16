package de.ottoextra.ailments;

import de.ottoextra.config.OttoExtraConfig;
import de.ottoextra.privacy.ConsentPolicy;
import de.ottoextra.rpnames.RpNamesModule;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.item.model.MissingItemModel;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static de.ottoextra.ailments.AilmentPlan.Effect.*;

/** Only extract state for actual, nearby players. No skin downloads, world particles or inventory edits. */
public final class AilmentEffects {
    static final RenderStateDataKey<Frame> KEY = RenderStateDataKey.create(() -> "ottoextra:ailments");
    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    private static final Identifier FLASK = Identifier.of("ottonien", "item/flasche");
    private static final Identifier CUP = Identifier.of("ottonien", "item/becher");
    private static final Identifier ALE = Identifier.of("ottonien", "item/becher_mit_bier");
    private static final Identifier COIN = Identifier.of("ottonien", "item/groschen");
    private static final Identifier GOLD_DIE = Identifier.of("ottonien", "item/goldener_soeldnerwuerfel");
    private static final Identifier DIE = Identifier.of("ottonien", "item/wuerfel");
    private static final Identifier LOCAL_DIE = Identifier.of("ottoextra", "wuerfel");
    private static int tick;

    private AilmentEffects() {}

    static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerEntityRenderer<?> player) helper.register(new AilmentFeature(player));
        });
    }

    static void reset() {
        TRACKS.clear();
        AilmentPreview.clear();
    }

    static void tick(MinecraftClient client, boolean onServer, boolean combat) {
        var config = OttoExtraConfig.active();
        var c = config.conditions;
        boolean real = onServer && c.effects;
        boolean others = real && c.showOthers && ConsentPolicy.allowed(config, ConsentPolicy.Purpose.ONLINE_SERVICES);
        List<String> preview = AilmentPreview.names();
        if (client.world == null || client.player == null || (!real && preview.isEmpty())
                || combat || RpNamesModule.isCombatBossBarActive(client)) {
            TRACKS.clear();
            return;
        }
        tick++;
        for (var player : client.world.getPlayers()) {
            boolean self = player == client.player;
            boolean test = self && !preview.isEmpty();
            if (!test && !(self ? real && c.effectsSelf : others)) continue;
            if (player.isSpectator() || !player.isAlive() || player.isInvisible()
                    || player.squaredDistanceTo(client.player) > 16 * 16) continue;
            UUID id = player.getUuid();
            List<Condition> known = test ? List.of() : Conditions.of(id);
            if (!test && known.isEmpty()) continue;
            List<String> names = test ? preview : List.of();
            Track track = TRACKS.get(id);
            // A new local selection restarts the preview, even if the same name was typed again.
            if (track == null || !track.known.equals(known) || (test ? track.names != names : track.plan.preview)) {
                AilmentPlan plan = test
                        ? new AilmentPlan(AilmentPlan.select(List.of(), names), true, id.hashCode(),
                                AilmentPreview.variant(), AilmentPreview.normalTiming())
                        : AilmentPlan.refresh(track == null ? null : track.plan, known, id.hashCode());
                if (plan == null) continue;
                track = new Track(known, names, plan);
                TRACKS.put(id, track);
            }
            track.seen = tick;
            // Remote movement arrives as position updates, often without a corresponding velocity.
            double dx = player.getX() - player.lastX;
            double dz = player.getZ() - player.lastZ;
            // Do not consume a queued gesture while vanilla overrides the pose (e.g. riding or mining).
            boolean canPose = c.effectAnimations && player.getPose() == EntityPose.STANDING
                    && !player.hasVehicle() && !player.isUsingItem() && !player.handSwinging;
            track.plan.tick(dx * dx + dz * dz > .0004 || player.isSprinting(),
                    player.isSprinting(), player.isOnGround(), canPose);
        }
        TRACKS.values().removeIf(t -> t.seen != tick);
    }

    private static final class Track {
        final List<Condition> known;
        final List<String> names;
        final AilmentPlan plan;
        int seen;

        Track(List<Condition> known, List<String> names, AilmentPlan plan) {
            this.known = known;
            this.names = names;
            this.plan = plan;
        }
    }

    record Frame(Map<AilmentPlan.Effect, Integer> variants, boolean movingEffects, float time,
                 AilmentPlan.Effect gesture, float amount, float reaction, AilmentPlan.Apparition ghost,
                 float gestureTime,
                 Arm freeArm, ItemRenderState flask, ItemRenderState die) {
        boolean has(AilmentPlan.Effect e) { return variants.containsKey(e); }
        int variant(AilmentPlan.Effect e) { return variants.getOrDefault(e, 0); }
        int sleepVariant() { return gesture == TIRED ? variant(TIRED) : 0; }
        float sleepTime() { return gesture == TIRED ? gestureTime : 0; }
    }

    public static void extract(PlayerLikeEntity entity, PlayerEntityRenderState state, float partial) {
        if (state.getData(KEY) != null) state.setData(KEY, null);
        if (TRACKS.isEmpty() || !(entity instanceof AbstractClientPlayerEntity player)
                || state.spectator || state.invisible || state.invisibleToPlayer || state.deathTime > 0
                || state.squaredDistanceToCamera > 16 * 16 || entity.isInvisible()) return;
        Track track = TRACKS.get(entity.getUuid());
        if (track == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (player.getEntityWorld() != client.world || (track.plan.preview && player != client.player)
                || (player == client.player && client.options.getPerspective().isFirstPerson())) return;
        AilmentPlan plan = track.plan;
        boolean motion = OttoExtraConfig.active().conditions.effectAnimations;
        boolean standing = state.pose == EntityPose.STANDING && !state.hasVehicle && !state.isUsingItem
                && state.handSwingProgress == 0 && !state.isGliding && !state.isSwimming && !state.usingRiptide;
        boolean animate = motion && standing;
        Arm free = !standing ? null : state.leftHandItem.isEmpty() ? Arm.LEFT
                : state.rightHandItem.isEmpty() ? Arm.RIGHT : null;
        var gesture = animate ? plan.gesture() : null;
        var variants = plan.variants();
        ItemRenderState flask = null;
        ItemRenderState die = null;
        // A prop exists only while playing the matching gesture. It never occupies a hand at rest.
        if (gesture == THIRST) {
            flask = prop(client, player, variants.get(THIRST) == 2 ? CUP : FLASK);
        } else if (gesture == DRUNK && variants.get(DRUNK) == 3) {
            flask = prop(client, player, ALE);
        }
        if (gesture == DICE && free != null) {
            die = prop(client, player, switch (variants.get(DICE)) {
                case 2 -> COIN;
                case 3 -> GOLD_DIE;
                default -> DIE;
            });
        }
        float time = motion ? state.age + Math.floorMod(entity.getUuid().hashCode(), 240) : 0;
        state.setData(KEY, new Frame(variants, motion, time, gesture,
                animate ? plan.amount(partial) : 0, animate ? plan.reaction(partial) : 0,
                plan.apparition(partial, motion), animate ? plan.gestureTime(partial) : 0, free, flask, die));
    }

    /** Resolve models against the current resource pack, including after a reload. */
    private static ItemRenderState prop(MinecraftClient client, AbstractClientPlayerEntity player, Identifier model) {
        var models = client.getBakedModelManager();
        boolean dice = model.equals(DIE) || model.equals(GOLD_DIE);
        ItemStack item = new ItemStack(dice ? Items.PAPER : model.equals(COIN) ? Items.GOLD_NUGGET : Items.GLASS_BOTTLE);
        if (models.getItemModel(model) instanceof MissingItemModel) {
            if (dice) model = models.getItemModel(DIE) instanceof MissingItemModel ? LOCAL_DIE : DIE;
            else if (!model.equals(COIN)) model = FLASK;
        }
        if (!(models.getItemModel(model) instanceof MissingItemModel)) item.set(DataComponentTypes.ITEM_MODEL, model);
        var result = new ItemRenderState();
        client.getItemModelManager().updateForLivingEntity(result, item, ItemDisplayContext.FIXED, player);
        return result;
    }

    /** Vanilla resets transforms on each setAngles call. Never change the camera, input or entity. */
    public static void pose(PlayerEntityModel model, PlayerEntityRenderState state) {
        Frame f = state.getData(KEY);
        if (f == null || !f.movingEffects() || state.pose != EntityPose.STANDING || state.hasVehicle
                || state.isUsingItem || state.handSwingProgress > 0 || state.isGliding || state.isSwimming) return;
        AilmentPoses.apply(model, state, f);
    }
}
