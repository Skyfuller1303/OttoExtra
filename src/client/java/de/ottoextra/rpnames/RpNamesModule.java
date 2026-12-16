package de.ottoextra.rpnames;

import de.ottoextra.OttoExtra;
import de.ottoextra.OttoExtraContext;
import de.ottoextra.OttoExtraModule;
import de.ottoextra.config.OttoExtraConfig;
import de.ottoextra.logging.DebugLog;
import de.ottoextra.logging.FailureLogGate;
import de.ottoextra.rpnames.model.RpNameSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RpNamesModule implements OttoExtraModule {

    private static final int SEEN_SYNC_INTERVAL_TICKS = 100;

    private static final int TITLE_SYNC_INTERVAL_TICKS = 600;
    private static final String COMBAT_BOSS_BAR_TEXT = "im kampf";

    private int tickCounter = 0;
    private int titleTickCounter = 0;
    private long tablistBaseline;
    private final java.util.Map<de.ottoextra.rpnames.model.LocalRpProfile, String> tablistTitles =
            new java.util.WeakHashMap<>();
    private int historyRefreshTicks = -1;
    private net.minecraft.client.option.KeyBinding peopleKey;
    private final java.util.Set<String> pendingMeetApiRequests =
            ConcurrentHashMap.newKeySet();
    private final FailureLogGate seenSyncFailureLog = new FailureLogGate();
    private final FailureLogGate titleSyncFailureLog = new FailureLogGate();

    @Override
    public String id() {
        return "rpnames";
    }

    @Override
    public boolean enabled(OttoExtraConfig config) {
        return config.rpnames.enabled;
    }

    @Override
    public void onInitializeClient(OttoExtraContext context) {
        RpNamesServices.init(context.config().rpnames);

        registerHoverDebugCommand();

        boolean legacyPresent = FabricLoader.getInstance().isModLoaded("ottochat_rpnames")
                || FabricLoader.getInstance().isModLoaded("ottotalk")
                || FabricLoader.getInstance().isModLoaded("ottonames");
        if (legacyPresent) {
            OttoExtra.LOGGER.warn(
                    "[rpnames] Legacy-Mod (ottochat_rpnames/ottotalk/ottonames) erkannt - "
                            + "OttoExtra-RP-Namen bleiben deaktiviert (Mixin-Konflikte).");
            return;
        }

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (peopleKey != null && peopleKey.wasPressed()) {
                if (client.currentScreen == null && RpNamesServices.store() != null) {
                    client.setScreen(new de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen(null));
                }
            }
            if (client.player == null || client.getNetworkHandler() == null
                    || !RpNamesServices.isActive()) {
                return;
            }
            if (historyRefreshTicks > 0 && --historyRefreshTicks == 0) {
                de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
            }
            if (++titleTickCounter >= TITLE_SYNC_INTERVAL_TICKS) {
                titleTickCounter = 0;
                syncTitlesFromTablist(client);
            }
            if (++tickCounter < SEEN_SYNC_INTERVAL_TICKS) {
                return;
            }
            tickCounter = 0;
            syncSeenPlayers(client);
        });

        peopleKey = new net.minecraft.client.option.KeyBinding(
                "key.ottoextra.rpnames_people",
                net.minecraft.client.util.InputUtil.Type.KEYSYM,
                org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,
                net.minecraft.client.option.KeyBinding.Category.MISC);
        net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(peopleKey);

        RpNamesServices.setChatMeetHandler((parent, profile) ->
                openMeet(context, parent, profile.accountName, profile.uuid));

        // Shift + right-click on a player is handled by the server's own GUI; the client no longer
        // intercepts it with the people book or the meet dialog.

        ServerProfileHeadClick.register();
        MeetMarkerRenderer.register();
        de.ottoextra.rpnames.inspect.InspectMode.register(context.config().rpnames);

        DebugLog.debug("[rpnames] initialisiert (lokales Bekanntschaftssystem, {} Personen).",
                RpNamesServices.store().size());
    }

    private void openMeet(OttoExtraContext context, Screen parent, String account, String uuid) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null || client.currentScreen != parent
                || !RpNamesServices.proactiveMeetEnabled() || isCombatBossBarActive(client)) return;
        if (uuid == null || uuid.isBlank()) {
            var entry = client.getNetworkHandler() == null ? null : client.getNetworkHandler().getPlayerListEntry(account);
            if (entry != null) uuid = entry.getProfile().id().toString();
        }
        var profile = RpNamesServices.displayProfile(uuid, account).orElse(null);
        if (profile != null && RpNamesServices.isKnownForDisplay(profile)) return;
        if (hasLocalMeetPrefill(profile, RpNamesServices.meetSuggestion(account)) || uuid == null || uuid.isBlank()) {
            openLocalMeetScreen(client, parent, account, uuid);
        } else {
            requestCurrentIdentityAndOpenMeetScreen(context, parent, account, uuid);
        }
    }

    /**
     * Lädt beim Kennenlernen ohne lokale Namensdaten den aktuellen Spielerstand über
     * die authentifizierte v2-Spielerabfrage. Erst nachdem die
     * Antwort vorliegt, wird das Kennenlernfenster geöffnet.
     */
    private void requestCurrentIdentityAndOpenMeetScreen(
            OttoExtraContext context, Screen parent, String account, String uuidText) {
        if (account == null || account.isBlank() || uuidText == null || uuidText.isBlank()) {
            showMeetLookupError("Spieler-UUID fehlt");
            return;
        }

        final UUID uuid;
        try {
            uuid = UUID.fromString(uuidText);
        } catch (IllegalArgumentException e) {
            showMeetLookupError("Ungültige Spieler-UUID");
            return;
        }

        String requestKey = uuid.toString().toLowerCase(Locale.ROOT);
        if (!pendingMeetApiRequests.add(requestKey)) {
            return;
        }

        DebugLog.debug(
                "[rpnames] Lade aktuellen API-Stand für {} ({}) vor dem Kennenlernen.",
                account, uuid);

        var requestedWorld = MinecraftClient.getInstance().world;
        var requestedStore = RpNamesServices.store();
        long requestRevision = requestedStore == null ? 0 : requestedStore.beginTitleRequest();

        context.api().player(uuid).whenComplete((profile, error) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            client.execute(() -> {
                pendingMeetApiRequests.remove(requestKey);

                if (client.world == null || client.player == null
                        || client.world != requestedWorld || client.currentScreen != parent
                        || !RpNamesServices.proactiveMeetEnabled()
                        || isCombatBossBarActive(client)) {
                    return;
                }

                if (error != null) {
                    DebugLog.debug(
                            "[rpnames] Aktueller API-Stand nicht verfügbar — nutze lokale Daten ({}).",
                            summarizeError(error));
                    openLocalMeetScreen(client, parent, account, uuid.toString());
                    return;
                }
                if (profile == null) {
                    DebugLog.debug(
                            "[rpnames] API-Spielerprofil leer — nutze lokale Daten.");
                    openLocalMeetScreen(client, parent, account, uuid.toString());
                    return;
                }

                String apiUuid = cleanApiText(profile.uuid());
                if (apiUuid != null && !apiUuid.equalsIgnoreCase(uuid.toString())) {
                    DebugLog.debug(
                            "[rpnames] Fremde UUID in API-Antwort — nutze lokale Daten.");
                    openLocalMeetScreen(client, parent, account, uuid.toString());
                    return;
                }

                String apiAccount = cleanApiText(profile.minecraft_name());
                if (apiAccount != null && !apiAccount.equalsIgnoreCase(account)) {
                    DebugLog.debug(
                            "[rpnames] Fremder Account in API-Antwort — nutze lokale Daten.");
                    openLocalMeetScreen(client, parent, account, uuid.toString());
                    return;
                }

                String responseUuid = firstNonBlank(apiUuid, uuid.toString());
                String rpName = firstNonBlank(
                        cleanApiText(profile.rp_name()),
                        fallbackProfileName(profile, account));
                String title = cleanApiText(profile.title());
                String apiState = cleanApiText(profile.state());

                var store = RpNamesServices.store();
                if (store != null && store == requestedStore) {
                    var current = store.ensureSeen(account, responseUuid, RpNameSource.SEEN_ONLINE);
                    store.importApi(account, responseUuid, rpName, title, apiState, requestRevision);
                    if (current.titleRevision > requestRevision || current.isTitleProtected()) {
                        title = current.title;
                    }
                }

                // Direkte API-Werte werden an das Fenster übergeben. Dadurch
                // kann kein älterer lokaler Chat-Vorschlag die Anzeige ersetzen.
                // The people book replaces the old meet dialog; it shows the API values unsaved.
                de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen.openForMeet(
                        parent, account, responseUuid, rpName, title);

                DebugLog.debug(
                        "[rpnames] API-Spielerprofil geladen: account={}, rpName={}, title={}",
                        account, rpName == null ? "<leer>" : rpName,
                        title == null ? "<leer>" : title);
            });
        });
    }

    static boolean hasLocalMeetPrefill(
            de.ottoextra.rpnames.model.LocalRpProfile profile,
            RpNamesServices.MeetSuggestion suggestion) {
        return (profile != null && profile.hasRpName())
                || (suggestion != null && de.ottoextra.rpnames.model.LocalRpProfile
                .isKnownRpName(suggestion.rpName()));
    }

    private static void openLocalMeetScreen(
            MinecraftClient client, Screen parent, String account, String uuid) {
        if (client == null || client.world == null || client.player == null
                || client.currentScreen != parent || !RpNamesServices.proactiveMeetEnabled() || isCombatBossBarActive(client)) {
            return;
        }
        de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen.openForMeet(parent, account, uuid);
    }

    static boolean isCombatBossBarName(String displayName) {
        return displayName != null
                && displayName.toLowerCase(Locale.ROOT).contains(COMBAT_BOSS_BAR_TEXT);
    }

    public static boolean isCombatBossBarActive(MinecraftClient client) {
        if (client == null || client.inGameHud == null) {
            return false;
        }
        try {
            var bossBarHud = client.inGameHud.getBossBarHud();
            if (bossBarHud == null) {
                return false;
            }
            var bossBars = ((de.ottoextra.mixin.BossBarHudAccessor) (Object) bossBarHud)
                    .ottoextra$bossBars();
            if (bossBars == null || bossBars.isEmpty()) {
                return false;
            }
            return bossBars.values().stream()
                    .anyMatch(bar -> bar != null && bar.getName() != null
                            && isCombatBossBarName(bar.getName().getString()));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String fallbackProfileName(
            de.ottoextra.api.model.PlayerRecord profile, String targetAccount) {
        String value = cleanApiText(profile.name());
        if (value == null || value.equalsIgnoreCase(targetAccount)) {
            return null;
        }
        String apiAccount = cleanApiText(profile.minecraft_name());
        return apiAccount != null && value.equalsIgnoreCase(apiAccount) ? null : value;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String cleanApiText(String value) {
        if (value == null) {
            return null;
        }
        String fixed = value;
        for (int i = 0; i < 2
                && (fixed.indexOf('Ã') >= 0 || fixed.indexOf('Â') >= 0); i++) {
            String decoded = new String(
                    fixed.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
            if (decoded.indexOf('�') >= 0) {
                break;
            }
            fixed = decoded;
        }
        fixed = fixed.trim();
        return fixed.isEmpty() ? null : fixed;
    }

    private static String summarizeError(Throwable error) {
        Throwable current = error;
        while ((current instanceof java.util.concurrent.CompletionException
                || current instanceof java.util.concurrent.ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return current.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
    }

    private static void showMeetLookupError(String detail) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(net.minecraft.text.Text.literal(
                    "§c[RP-Namen] §7Aktuelle Personendaten konnten nicht geladen werden"
                            + (detail == null || detail.isBlank() ? "." : ": " + detail)), true);
        }
    }

    private void registerHoverDebugCommand() {
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT
                .register((dispatcher, access) -> dispatcher.register(
                        net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                .literal("ottoextra")
                                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                        .literal("rpnames")
                                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                                .literal("buch")
                                                .executes(c -> openPeopleBook(null))
                                                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                                        .argument("spieler", com.mojang.brigadier.arguments
                                                                .StringArgumentType.word())
                                                        .executes(c -> openPeopleBook(com.mojang.brigadier.arguments
                                                                .StringArgumentType.getString(c, "spieler")))))
                                        .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                                .literal("hoverdebug")
                                                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                                        .literal("on")
                                                        .executes(c -> {
                                                            de.ottoextra.rpnames.chat.HoverDebug.setEnabled(true);
                                                            feedback("§a[OttoExtra]§7 Debug-Logs §aAN§7 — "
                                                                    + "Ausgabe: logs/debug.log. Neuer Command: "
                                                                    + "/ottoextra debug on");
                                                            return 1;
                                                        }))
                                                .then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
                                                        .literal("off")
                                                        .executes(c -> {
                                                            de.ottoextra.rpnames.chat.HoverDebug.setEnabled(false);
                                                            feedback("§a[OttoExtra]§7 Debug-Logs §cAUS§7. "
                                                                    + "Neuer Command: /ottoextra debug off");
                                                            return 1;
                                                        }))))));
    }

    /**
     * Opens the people book, optionally with a player selected. Deferred to the next tick
     * because the chat screen closes right after the command runs.
     */
    private static int openPeopleBook(String player) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.send(() -> {
            if (player == null || player.isBlank()) {
                client.setScreen(new de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen(null));
            } else {
                de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen.openFor(null, player, null);
            }
        });
        return 1;
    }

    private static void feedback(String text) {
        var client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(net.minecraft.text.Text.literal(text), false);
        }
    }

    private void syncSeenPlayers(MinecraftClient client) {
        try {
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                var profile = entry.getProfile();
                if (profile == null || profile.name() == null || profile.name().isBlank()) {
                    continue;
                }

                de.ottoextra.chat.SkinCache.remember(profile);
                if (client.player != null) {
                    var ownProfile = client.player.getGameProfile();
                    boolean ownUuid = profile.id() != null
                            && profile.id().equals(client.player.getUuid());
                    boolean ownAccount = ownProfile != null && ownProfile.name() != null
                            && profile.name().equalsIgnoreCase(ownProfile.name());
                    if (ownUuid || ownAccount) {
                        continue;
                    }
                }
                String uuid = profile.id() != null ? profile.id().toString() : null;
                var canonical = RpNamesServices.concurrentTablistAlias(
                        uuid, profile.name()).orElse(null);
                if (canonical != null) {
                    RpNamesServices.store().removeSyntheticTablistAlias(
                            profile.name(), uuid, canonical);
                    continue;
                }
                RpNamesServices.store().ensureSeen(profile.name(),
                        uuid,
                        RpNameSource.SEEN_TABLIST);
            }
            de.ottoextra.chat.SkinCache.flush();
            seenSyncFailureLog.onSuccess();
        } catch (Throwable t) {
            if (seenSyncFailureLog.onFailure()) {
                DebugLog.debug("[rpnames] Tablist-Sync-Fehler: {}", t.toString());
            }
        }
    }

    private void syncTitlesFromTablist(MinecraftClient client) {
        if (!RpNamesServices.config().tablistTitlesAlways) {
            tablistTitles.clear();
            return;
        }
        try {
            boolean changed = false;
            for (PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                var profile = entry.getProfile();
                if (profile == null || profile.name() == null || profile.name().isBlank()) {
                    continue;
                }

                net.minecraft.text.Text display =
                        ((de.ottoextra.mixin.PlayerListEntryAccessor) (Object) entry)
                                .ottoextra$rawDisplayName();
                if (display == null) {
                    continue;
                }

                String title = de.ottoextra.rpnames.tablist.TablistNameFormatter
                        .extractServerTitle(display, profile.name());
                String uuid = profile.id() == null ? null : profile.id().toString();
                var store = RpNamesServices.store();
                var person = store.find(uuid, profile.name()).orElse(null);
                if (person != null && changedTablistTitle(person, title)) {
                    changed |= store.updateTitleIfChanged(profile.name(), uuid, title);
                }
            }
            tablistBaseline = RpNamesServices.store().currentTitleRevision();
            if (changed) de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
            titleSyncFailureLog.onSuccess();
        } catch (Throwable t) {
            if (titleSyncFailureLog.onFailure()) {
                DebugLog.debug("[rpnames] Titel-Sync-Fehler: {}", t.toString());
            }
        }
    }

    /** Re-reading an unchanged tab entry must not roll back a newer chat or GUI observation. */
    boolean changedTablistTitle(de.ottoextra.rpnames.model.LocalRpProfile person, String title) {
        if (person.isTitleProtected()) {
            // Re-evaluate the current server title on the first poll after explicit unlock.
            tablistTitles.put(person, "");
            return false;
        }
        if (title.isBlank()) {
            tablistTitles.remove(person);
            return false;
        }
        String previous = tablistTitles.put(person, title);
        // Until the first poll, the raw entry may predate a chat or GUI update.
        if (previous == null && person.titleRevision > tablistBaseline) return false;
        return !title.equals(previous);
    }

    @Override
    public void onServerJoin(OttoExtraContext context) {
        tablistTitles.clear();
        RpNamesServices.setActive(true);
        RpNamesServices.expectOwnJoinGreeting();
        // MoreChatHistory stellt alte Zeilen erst nach dem Join wieder her.
        // Der verzögerte Lauf aktualisiert auch diese Nachrichten mit den
        // inzwischen manuell geänderten RP-Profilen.
        historyRefreshTicks = 100;
        de.ottoextra.rpnames.upload.RpNameUploadService.resetObservedSession();

        var store = RpNamesServices.store();
        if (store != null && RpNamesServices.isActive()) {
            de.ottoextra.rpnames.importer.RegionsApiRpNameImporter.runAuto(store)
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            DebugLog.debug("[rpnames] Auto-API-Abgleich fehlgeschlagen: {}",
                                    error.toString());
                        } else {
                            store.saveNow();
                            de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
                            DebugLog.debug("[rpnames] Auto-API-Abgleich: {}", result);
                        }
                    });
            tablistBaseline = store.currentTitleRevision();
            titleTickCounter = TITLE_SYNC_INTERVAL_TICKS - 1;
        }
    }

    @Override
    public void onDisconnect(OttoExtraContext context) {
        tablistTitles.clear();
        RpNamesServices.setActive(false);
        historyRefreshTicks = -1;
        de.ottoextra.rpnames.upload.RpNameUploadService.resetObservedSession();
        de.ottoextra.chat.SkinCache.flush();
        if (RpNamesServices.store() != null) {
            RpNamesServices.store().saveNow();
        }
    }

    @Override
    public void onClientStop(OttoExtraContext context) {
        RpNamesServices.shutdown();
        de.ottoextra.rpnames.upload.RpNameUploadService.shutdown();
    }
}
