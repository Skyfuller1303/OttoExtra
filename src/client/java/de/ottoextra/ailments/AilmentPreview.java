package de.ottoextra.ailments;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import de.ottoextra.config.OttoExtraConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.command.CommandSource;
import net.minecraft.text.Text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Local-only character preview selection for the ailment display. */
public final class AilmentPreview {

    private record Selection(List<String> names, int variant, boolean normalTiming) {
    }

    private static final Selection NONE = new Selection(List.of(), 0, false);
    private static volatile Selection selection = NONE;

    private AilmentPreview() {
    }

    /** Canonical preview names, or an empty list when preview mode is inactive. */
    public static List<String> names() {
        return selection.names();
    }

    /** Fixed visual variant 1..3, or 0 for automatic cycling. */
    public static int variant() {
        return selection.variant();
    }

    static boolean normalTiming() {
        return selection.normalTiming();
    }

    public static boolean active() {
        return !selection.names().isEmpty();
    }

    /** Stops local preview mode. Does not read or write {@link Conditions}. */
    public static void clear() {
        selection = NONE;
    }

    static void registerCommand(com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> leiden) {
        leiden.then(ClientCommandManager.literal("test")
                .executes(context -> list(context.getSource()))
                .then(ClientCommandManager.argument("namen", StringArgumentType.greedyString())
                        .suggests((context, builder) -> suggestName(builder))
                        .executes(context -> select(context.getSource(),
                                StringArgumentType.getString(context, "namen")))));
    }

    private static int list(FabricClientCommandSource source) {
        source.sendFeedback(Text.translatable("ottoextra.conditions.preview.usage"));
        source.sendFeedback(Text.translatable("ottoextra.conditions.preview.available",
                String.join(", ", AilmentNames.ALL)));
        Selection current = selection;
        if (!current.names().isEmpty()) {
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.active",
                    String.join(", ", current.names())));
            if (current.normalTiming()) source.sendFeedback(Text.translatable("ottoextra.conditions.preview.timing"));
            if (current.variant() != 0) {
                source.sendFeedback(Text.translatable("ottoextra.conditions.preview.variant", current.variant()));
            }
        }
        return 1;
    }

    private static int select(FabricClientCommandSource source, String raw) {
        if (raw.strip().equalsIgnoreCase("aus")) {
            clear();
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.off"));
            return 1;
        }
        if (!activate(raw)) {
            List<String> unknown = unknownNames(raw);
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.invalid",
                    unknown.isEmpty() ? raw.replace(',', ' ') : String.join(", ", unknown)));
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.available",
                    String.join(", ", AilmentNames.ALL)));
            return 0;
        }
        OttoExtraConfig active = OttoExtraConfig.active();
        Selection current = selection;
        source.sendFeedback(Text.translatable("ottoextra.conditions.preview.on",
                String.join(", ", current.names())));
        if (current.normalTiming()) source.sendFeedback(Text.translatable("ottoextra.conditions.preview.timing"));
        if (current.variant() != 0) {
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.variant", current.variant()));
        }
        if (!active.conditions.effectAnimations) {
            source.sendFeedback(Text.translatable("ottoextra.conditions.preview.movement_off"));
        }
        return current.names().size();
    }

    static List<String> resolveNames(String raw) {
        Selection parsed = parseSelection(raw);
        return parsed == null ? List.of() : parsed.names();
    }

    static boolean activate(String raw) {
        Selection parsed = parseSelection(raw);
        if (parsed == null) return false;
        selection = parsed;
        return true;
    }

    private static Selection parseSelection(String raw) {
        List<String> parts = new ArrayList<>(tokens(raw));
        boolean normal = removeTiming(parts);
        if (parts.isEmpty()) return null;

        int variant = 0;
        String finalPart = parts.get(parts.size() - 1);
        if (finalPart.equals("1") || finalPart.equals("2") || finalPart.equals("3")) {
            variant = Integer.parseInt(parts.remove(parts.size() - 1));
        }

        LinkedHashSet<String> resolved = new LinkedHashSet<>();
        for (String token : parts) {
            Optional<String> match = matchName(token);
            if (match.isEmpty()) return null;
            resolved.add(match.get());
        }
        if (resolved.isEmpty()) return null;
        // Every successful command starts a new timeline, including repeats.
        return new Selection(Collections.unmodifiableList(new ArrayList<>(resolved)), variant, normal);
    }

    private static boolean removeTiming(List<String> parts) {
        if (parts.isEmpty() || !parts.getFirst().equalsIgnoreCase("normal")) return false;
        parts.removeFirst();
        return true;
    }

    private static List<String> unknownNames(String raw) {
        List<String> parts = new ArrayList<>(tokens(raw));
        removeTiming(parts);
        if (!parts.isEmpty() && List.of("1", "2", "3").contains(parts.get(parts.size() - 1))) {
            parts.remove(parts.size() - 1);
        }
        List<String> unknown = new ArrayList<>();
        for (String token : parts) if (matchName(token).isEmpty()) unknown.add(token);
        return unknown;
    }

    private static List<String> tokens(String raw) {
        String normalized = raw == null ? "" : raw.replace(',', ' ').trim();
        return normalized.isEmpty() ? List.of() : List.of(normalized.split("\\s+"));
    }

    private static Optional<String> matchName(String token) {
        Optional<String> canonical = AilmentNames.match(token);
        if (canonical.isPresent()) return canonical;
        String ascii = key(token);
        return switch (ascii) {
            case "unterkuehlung" -> Optional.of("Unterkühlung");
            case "uebermuedet" -> Optional.of("Übermüdet");
            case "muede", "mude" -> Optional.of("Übermüdet");
            default -> Optional.empty();
        };
    }

    private static String key(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private static List<String> suggestions(boolean first, boolean variantAllowed) {
        List<String> values = new ArrayList<>(AilmentNames.ALL);
        if (first) {
            values.add("aus");
            values.add("normal");
        }
        values.add("Unterkuehlung");
        values.add("Uebermuedet");
        values.add("Müde");
        values.add("Muede");
        if (variantAllowed) values.addAll(List.of("1", "2", "3"));
        return values;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>
    suggestName(SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        int offset = Math.max(remaining.lastIndexOf(' '), remaining.lastIndexOf(',')) + 1;
        SuggestionsBuilder current = builder.createOffset(builder.getStart() + offset);
        return CommandSource.suggestMatching(suggestionOptions(remaining.substring(0, offset)), current);
    }

    static List<String> suggestionOptions(String precedingInput) {
        List<String> preceding = new ArrayList<>(tokens(precedingInput));
        boolean normal = removeTiming(preceding);
        boolean variantAlreadySet = preceding.stream().anyMatch(List.of("1", "2", "3")::contains);
        if (variantAlreadySet) return List.of();
        boolean variantAllowed = !preceding.isEmpty()
                && preceding.stream().allMatch(token -> matchName(token).isPresent());
        return suggestions(!normal && preceding.isEmpty(), variantAllowed);
    }
}
