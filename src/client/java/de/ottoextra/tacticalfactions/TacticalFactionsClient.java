package de.ottoextra.tacticalfactions;

import com.mojang.brigadier.CommandDispatcher;
import de.ottoextra.OttoExtraGate;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class TacticalFactionsClient implements ClientModInitializer {
    private static KeyBinding combatKey;
    private static KeyBinding squadHudKey;
    private static long nextRefresh;

    @Override
    public void onInitializeClient() {
        TacticalFactions.config();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> registerCommands(dispatcher));
        combatKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ottoextra_tacticalfactions.combat", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));
        squadHudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.ottoextra_tacticalfactions.squad_hud", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KeyBinding.Category.MISC));
        FriendlyFireGuard.register();
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register(SquadActivityHud::render);

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            nextRefresh = System.currentTimeMillis() + 1000L;
            TacticalFactions.politics().resetRefreshTimer();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            nextRefresh = 0L;
            RetaliationMarkers.clear();
            SquadActivityHud.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            TacticalConfig config = TacticalFactions.config();
            // Consume presses even while disabled. They must never fire after the command.
            while (combatKey.wasPressed()) {
                if (!config.tacticsEnabled) continue;
                setCombatMode(!config.combatMode);
                if (client.player != null) client.player.sendMessage(Text.translatable(
                        config.combatMode ? "ottoextra_tacticalfactions.combat.on"
                                : "ottoextra_tacticalfactions.combat.off"), true);
            }
            while (squadHudKey.wasPressed()) {
                if (!config.tacticsEnabled) continue;
                config.squadHudEnabled = !config.squadHudEnabled;
                config.save();
                SquadActivityHud.invalidate();
                if (client.player != null) client.player.sendMessage(Text.translatable(
                        config.squadHudEnabled ? "ottoextra_tacticalfactions.squad_hud.on"
                                : "ottoextra_tacticalfactions.squad_hud.off"), true);
            }
            if (!config.tacticsEnabled) return;
            SquadActivityHud.tick(client);
            long now = System.currentTimeMillis();
            // nextRefresh only delays the first refresh after joining; the service throttles itself
            // (5 min after success, 30 s retry while data is missing).
            if (nextRefresh > 0L && now >= nextRefresh && OttoExtraGate.isOnOttonien(client)) {
                TacticalFactions.politics().refreshIfDue(now);
            }
        });
        de.ottoextra.logging.DebugLog.debug("[tacticalfactions] bereit.");
    }

    static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        var tactics = literal("taktik").executes(c -> status(c.getSource()))
                .then(literal("status").executes(c -> status(c.getSource())));
        for (String word : new String[]{"an", "on", "aus", "off"}) {
            boolean enable = word.equals("an") || word.equals("on");
            tactics.then(literal(word).executes(c -> setTactics(c.getSource(), enable)));
        }
        dispatcher.register(literal("ottoextra").then(tactics));
    }

    private static int setTactics(FabricClientCommandSource source, boolean enabled) {
        TacticalConfig config = TacticalFactions.config();
        config.tacticsEnabled = enabled;
        RetaliationMarkers.clear();
        SquadActivityHud.clear();
        if (enabled) TacticalFactions.politics().resetRefreshTimer();
        boolean saved = config.save(TacticalConfig.defaultPath());
        status(source);
        if (!saved) source.sendError(Text.translatable("ottoextra_tacticalfactions.command.unsaved"));
        return saved ? 1 : 0;
    }

    private static int status(FabricClientCommandSource source) {
        source.sendFeedback(Text.translatable(TacticalFactions.config().tacticsEnabled
                ? "ottoextra_tacticalfactions.command.enabled" : "ottoextra_tacticalfactions.command.disabled"));
        return 1;
    }

    /** Localized name of the key currently bound to combat mode. */
    static Text combatKeyName() {
        return combatKey != null ? combatKey.getBoundKeyLocalizedText() : Text.literal("K");
    }

    /** Shared by the K key and the combat tab of the book. */
    static void setCombatMode(boolean on) {
        TacticalConfig config = TacticalFactions.config();
        if (!config.tacticsEnabled) return;
        config.combatMode = on;
        config.save();
        if (!on) RetaliationMarkers.clear();
    }
}
