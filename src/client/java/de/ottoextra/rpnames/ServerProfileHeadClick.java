package de.ottoextra.rpnames;

import com.mojang.authlib.GameProfile;
import de.ottoextra.config.OttoExtraMenuButton;
import de.ottoextra.logging.DebugLog;
import de.ottoextra.mixin.HandledScreenAccessor;
import de.ottoextra.rpnames.ui.RpNamesPeopleBookScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The server opens its own container GUI when a player is shift + right-clicked. Its slot 10 holds
 * the player's head named "[title] [rp name]". A left click on that head opens the RP name editor
 * for the player instead of being sent to the server. Once the GUI is recognised, an OttoExtra
 * button next to its right edge opens the people book as well.
 *
 * <p>A container only counts as this GUI when it opens shortly after the user shift + right-clicked
 * a player and its head slot shows that same player (profile UUID, or the name when the head has
 * no id). Any other container with a similar head is ignored, so it cannot import or save data.
 */
final class ServerProfileHeadClick {

    private static final int HEAD_SLOT = 10;
    private static final int BUTTON_SIZE = 22;
    private static final int BUTTON_GAP = 4;
    private static final int MEET_BUTTON_WIDTH = 90;
    private static final int MEET_BUTTON_HEIGHT = 20;

    /** Title and RP name as shown on the server GUI's head item. */
    record HeadName(String title, String rpName) {
    }

    private ServerProfileHeadClick() {
    }

    /** Data parsed from the head's lore lines. Missing entries are empty strings. */
    record HeadLore(String state, String gender, String age, String description) {
    }

    /** Identity and head data of a recognised server player GUI. */
    private record Target(String account, String uuid, HeadName head, HeadLore lore) {
    }

    /** Stop polling for the head after this many ticks (the GUI content arrives right after opening). */
    private static final int MAX_IMPORT_TICKS = 200;

    /** The GUI has to open within this time after the shift + right-click on the player. */
    static final long INSPECTION_WINDOW_MS = 5_000L;

    /** The player the user last shift + right-clicked. */
    private record Inspection(UUID uuid, String name, long atMillis) {
    }

    private static volatile Inspection lastInspection;

    private static final class ImportState {
        boolean done;
        int ticks;
        /** Inspection that was fresh when this screen opened; null when there was none. */
        Inspection inspection;
        /** Null until the head slot was checked; then whether it shows the inspected player. */
        Boolean verified;
    }

    private static final java.util.Map<Object, ImportState> IMPORT_STATES =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    static void register() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            try {
                if (world.isClient() && player != null && player.isSneaking()
                        && entity instanceof PlayerEntity target && target != player) {
                    lastInspection = new Inspection(target.getUuid(), target.getGameProfile().name(),
                            Util.getMeasuringTimeMs());
                }
            } catch (Throwable t) {
                DebugLog.debug("[rpnames] Spieler-Rechtsklick nicht gemerkt: {}", t.toString());
            }
            return ActionResult.PASS;
        });
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof GenericContainerScreen container)) {
                return;
            }
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    return true;
                }
                return !handleClick(MinecraftClient.getInstance(), container);
            });
            // AFTER_INIT fires again whenever this screen instance is re-initialised, for example
            // when the people book closes and returns to it. The import state therefore lives
            // outside the listener, so a forgotten or edited profile is not overwritten again.
            ImportState state = IMPORT_STATES.computeIfAbsent(screen, k -> newImportState());
            // Widgets are rebuilt on every init, so the button is tracked per init.
            boolean[] buttonAdded = {false};
            int[] buttonTicks = {0};
            ButtonWidget[] meetButton = {null};
            ScreenEvents.afterTick(screen).register(s -> {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (!buttonAdded[0] && ++buttonTicks[0] <= MAX_IMPORT_TICKS) {
                    meetButton[0] = addButtons(mc, container, scaledWidth);
                    buttonAdded[0] = meetButton[0] != null;
                }
                if (meetButton[0] != null) {
                    updateMeetButton(mc, container, meetButton[0]);
                }
                if (state.done || ++state.ticks > MAX_IMPORT_TICKS) {
                    return;
                }
                state.done = importFromGui(mc, container);
            });
        });
    }

    /**
     * Creates the state of a newly opened container and binds it to a fresh inspection. The
     * inspection is used up, so a later container cannot pick it up again.
     */
    private static ImportState newImportState() {
        ImportState state = new ImportState();
        Inspection inspection = lastInspection;
        if (inspection != null
                && Util.getMeasuringTimeMs() - inspection.atMillis() <= INSPECTION_WINDOW_MS) {
            state.inspection = inspection;
            lastInspection = null;
        } else {
            state.verified = false;
        }
        return state;
    }

    /**
     * True when the head shows the inspected player: the UUIDs match, or, when the head has no
     * id, the account names match (case-insensitive).
     */
    static boolean matchesInspection(UUID inspectedUuid, String inspectedName, UUID headUuid,
            String headName) {
        if (headUuid != null && !Util.NIL_UUID.equals(headUuid)) {
            return headUuid.equals(inspectedUuid);
        }
        return inspectedName != null && headName != null && !headName.isBlank()
                && inspectedName.equalsIgnoreCase(headName);
    }

    /** Decides once per screen whether its head slot belongs to the inspected player. */
    private static boolean verified(GenericContainerScreen screen, GameProfile game) {
        ImportState state = IMPORT_STATES.get(screen);
        if (state == null) {
            return false;
        }
        synchronized (state) {
            if (state.verified == null) {
                Inspection inspection = state.inspection;
                state.verified = inspection != null && matchesInspection(inspection.uuid(),
                        inspection.name(), game.id(), game.name());
                if (!state.verified) {
                    DebugLog.debug("[rpnames] Container-Kopf passt nicht zum angeklickten Spieler.");
                }
            }
            return state.verified;
        }
    }

    /**
     * Looks for the player head in the container part; null when this is not the player GUI of
     * the player the user just shift + right-clicked.
     */
    private static Target resolveTarget(MinecraftClient client, GenericContainerScreen screen, Slot slot) {
        if (client.player == null || slot == null || slot.inventory == client.player.getInventory()
                || slot.id != HEAD_SLOT) {
            return null;
        }
        ItemStack stack = slot.getStack();
        if (!stack.isOf(Items.PLAYER_HEAD)) {
            return null;
        }
        HeadName head = parseHeadName(stack.getName());
        if (head == null) {
            return null;
        }
        ProfileComponent profile = stack.get(DataComponentTypes.PROFILE);
        GameProfile game = profile == null ? null : safeProfile(profile);
        if (game == null || !verified(screen, game)) {
            return null;
        }
        UUID uuid = game.id();
        String account = game.name();
        if ((account == null || account.isBlank()) && uuid != null
                && client.getNetworkHandler() != null) {
            var entry = client.getNetworkHandler().getPlayerListEntry(uuid);
            account = entry == null ? null : entry.getProfile().name();
        }
        if (account == null || account.isBlank()) {
            return null;
        }
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        return new Target(account, uuid == null ? null : uuid.toString(), head,
                parseLore(lore == null ? List.of() : lore.lines()));
    }

    private static Slot headSlot(GenericContainerScreen screen) {
        var slots = screen.getScreenHandler().slots;
        return slots.size() > HEAD_SLOT ? slots.get(HEAD_SLOT) : null;
    }

    /** Imports the head data once its slot is filled. Returns true when the GUI was handled. */
    private static boolean importFromGui(MinecraftClient client, GenericContainerScreen screen) {
        try {
            if (!RpNamesServices.isActive() || RpNamesServices.store() == null) {
                return false;
            }
            Target target = resolveTarget(client, screen, headSlot(screen));
            if (target == null) {
                return false;
            }
            RpNamesServices.store().importServerGui(target.account(), target.uuid(),
                    target.head().rpName(), target.head().title(), target.lore().state());
            return true;
        } catch (Throwable t) {
            DebugLog.debug("[rpnames] Server-GUI-Import fehlgeschlagen: {}", t.toString());
            return true;
        }
    }

    /** Returns true when the click was consumed and the editor opened. */
    private static boolean handleClick(MinecraftClient client, GenericContainerScreen screen) {
        try {
            Slot slot = ((HandledScreenAccessor) (Object) screen).ottoextra$focusedSlot();
            return openBook(client, screen, slot);
        } catch (Throwable t) {
            DebugLog.debug("[rpnames] Server-GUI-Kopfklick fehlgeschlagen: {}", t.toString());
            return false;
        }
    }

    /** Opens the people book for the player shown in the head slot. True when it opened. */
    private static boolean openBook(MinecraftClient client, GenericContainerScreen screen, Slot slot) {
        if (client.player == null || !RpNamesServices.isActive()
                || RpNamesServices.store() == null || RpNamesModule.isCombatBossBarActive(client)) {
            return false;
        }
        Target target = resolveTarget(client, screen, slot);
        if (target == null) {
            return false;
        }
        RpNamesServices.store().importServerGui(target.account(), target.uuid(),
                target.head().rpName(), target.head().title(), target.lore().state());
        RpNamesPeopleBookScreen.openFor(screen, target.account(), target.uuid());
        return client.currentScreen != screen;
    }

    /**
     * Adds the people book button and the "meet" button beside the GUI once the head slot
     * identifies a player. Returns the meet button, or null while the GUI is not recognised yet.
     */
    private static ButtonWidget addButtons(MinecraftClient client, GenericContainerScreen screen,
            int scaledWidth) {
        try {
            if (client.currentScreen != screen || !RpNamesServices.isActive()
                    || resolveTarget(client, screen, headSlot(screen)) == null) {
                return null;
            }
            HandledScreenAccessor acc = (HandledScreenAccessor) (Object) screen;
            int right = acc.ottoextra$x() + acc.ottoextra$backgroundWidth() + BUTTON_GAP;
            boolean leftSide = right + MEET_BUTTON_WIDTH > scaledWidth;
            int x = leftSide ? Math.max(0, acc.ottoextra$x() - BUTTON_GAP - BUTTON_SIZE) : right;
            int meetX = leftSide ? Math.max(0, acc.ottoextra$x() - BUTTON_GAP - MEET_BUTTON_WIDTH) : right;
            int meetY = acc.ottoextra$y() + BUTTON_SIZE + BUTTON_GAP;
            ButtonWidget meet = ButtonWidget.builder(
                            Text.translatable("ottoextra.rpnames.player_menu.meet"), b -> {
                                try {
                                    meetFromGui(MinecraftClient.getInstance(), screen);
                                    updateMeetButton(MinecraftClient.getInstance(), screen, b);
                                } catch (Throwable t) {
                                    DebugLog.debug("[rpnames] Server-GUI-Kennenlernen fehlgeschlagen: {}",
                                            t.toString());
                                }
                            })
                    .dimensions(meetX, meetY, MEET_BUTTON_WIDTH, MEET_BUTTON_HEIGHT)
                    .tooltip(net.minecraft.client.gui.tooltip.Tooltip.of(
                            Text.translatable("ottoextra.rpnames.player_menu.meet.tooltip")))
                    .build();
            Screens.getButtons(screen).add(meet);
            Screens.getButtons(screen).add(new OttoExtraMenuButton(x, acc.ottoextra$y(), BUTTON_SIZE,
                    Text.translatable("ottoextra.rpnames.player_menu.open_book"), () -> {
                        try {
                            openBook(MinecraftClient.getInstance(), screen, headSlot(screen));
                        } catch (Throwable t) {
                            DebugLog.debug("[rpnames] Server-GUI-Button fehlgeschlagen: {}", t.toString());
                        }
                    }));
            updateMeetButton(client, screen, meet);
            return meet;
        } catch (Throwable t) {
            DebugLog.debug("[rpnames] Server-GUI-Button konnte nicht angelegt werden: {}", t.toString());
            return null;
        }
    }

    /**
     * Saves the head's name, title and state as the user's own entry, so the person counts as met
     * and an older wrong entry (for example a wrong title) is replaced. Returns true when saved.
     */
    private static boolean meetFromGui(MinecraftClient client, GenericContainerScreen screen) {
        if (client.player == null || !RpNamesServices.isActive() || RpNamesServices.store() == null) {
            return false;
        }
        Target target = resolveTarget(client, screen, headSlot(screen));
        if (target == null || target.head().rpName().isBlank()) {
            return false;
        }
        var previous = RpNamesServices.displayProfile(target.uuid(), target.account()).orElse(null);
        boolean lock = previous != null && (previous.locked
                || previous.knowledgeState == de.ottoextra.rpnames.model.KnowledgeState.MANUAL_LOCKED);
        String rpName = target.head().rpName();
        String title = target.head().title();
        String state = target.lore().state();
        RpNamesServices.store().updateManual(target.account(),
                previous == null ? target.uuid() : previous.uuid, p -> {
                    p.rpName = rpName;
                    p.title = title;
                    if (!state.isBlank()) {
                        p.apiState = state;
                    }
                }, lock);
        RpNamesServices.store().updateTitleIfChanged(target.account(),
                previous == null ? target.uuid() : previous.uuid, title);
        client.player.sendMessage(Text.translatable("ottoextra.rpnames.player_menu.meet.done",
                title.isBlank() ? rpName : title + " " + rpName).formatted(Formatting.GRAY), false);
        return true;
    }

    /** The meet button is only active while the stored entry differs from the head or is unknown. */
    private static void updateMeetButton(MinecraftClient client, GenericContainerScreen screen,
            ButtonWidget button) {
        try {
            Target target = resolveTarget(client, screen, headSlot(screen));
            if (target == null) {
                button.active = false;
                return;
            }
            var profile = RpNamesServices.displayProfile(target.uuid(), target.account()).orElse(null);
            boolean manual = profile != null
                    && (profile.knowledgeState == de.ottoextra.rpnames.model.KnowledgeState.MANUAL
                    || profile.knowledgeState == de.ottoextra.rpnames.model.KnowledgeState.MANUAL_LOCKED);
            boolean matches = manual
                    && target.head().rpName().equals(profile.rpName)
                    && target.head().title().equals(profile.title == null ? "" : profile.title);
            button.active = !matches;
        } catch (Throwable t) {
            button.active = false;
        }
    }

    private static GameProfile safeProfile(ProfileComponent profile) {
        try {
            return profile.getGameProfile();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Parses the lore lines "Stand: X", "Geschlecht: X", "Alter: X" and the description, which
     * starts after a "Beschreibung:" line and runs until the next blank line.
     */
    static HeadLore parseLore(List<Text> lines) {
        String state = "";
        String gender = "";
        String age = "";
        StringBuilder description = new StringBuilder();
        boolean inDescription = false;
        for (Text line : lines) {
            String text = line == null ? "" : line.getString().trim();
            if (inDescription) {
                if (text.isEmpty()) {
                    inDescription = false;
                } else {
                    if (description.length() > 0) {
                        description.append(' ');
                    }
                    description.append(text);
                }
                continue;
            }
            if (text.equalsIgnoreCase("Beschreibung:")) {
                inDescription = true;
                continue;
            }
            String value;
            if ((value = valueAfter(text, "Stand:")) != null) {
                state = value;
            } else if ((value = valueAfter(text, "Geschlecht:")) != null) {
                gender = value;
            } else if ((value = valueAfter(text, "Alter:")) != null) {
                age = value;
            }
        }
        return new HeadLore(state, gender, age, description.toString());
    }

    private static String valueAfter(String line, String prefix) {
        return line.regionMatches(true, 0, prefix, 0, prefix.length())
                ? line.substring(prefix.length()).trim() : null;
    }

    /**
     * Splits the head's custom name into title (first part) and RP name (last part). A single part
     * is the RP name without a title. Returns null when no name text is present.
     */
    static HeadName parseHeadName(Text name) {
        if (name == null) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        String root = name.copyContentOnly().getString().trim();
        if (!root.isEmpty()) {
            parts.add(root);
        }
        for (Text sibling : name.getSiblings()) {
            String s = sibling.getString().trim();
            if (!s.isEmpty()) {
                parts.add(s);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        String rpName = parts.get(parts.size() - 1);
        String title = parts.size() > 1 ? parts.get(0) : "";
        return new HeadName(title, rpName);
    }
}
