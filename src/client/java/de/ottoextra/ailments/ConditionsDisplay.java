package de.ottoextra.ailments;

import de.ottoextra.config.OttoExtraConfig;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.UUID;

/** Symbols next to name tags: one per kind, no tooltip. */
public final class ConditionsDisplay {

    public static final String SYMBOL_LEIDEN = "✚"; // heavy Greek cross
    public static final String SYMBOL_STATUS = "✦"; // black four pointed star

    private ConditionsDisplay() {
    }

    /** The name with a condition symbol appended, or the name itself if nothing is shared or shown. */
    public static Text decorate(UUID uuid, Text name) {
        try {
            return decorate(uuid, name, OttoExtraConfig.active().conditions);
        } catch (RuntimeException e) {
            return name;
        }
    }

    static Text decorate(UUID uuid, Text name, OttoExtraConfig.Conditions options) {
        if (options == null || !options.showOthers || !options.nametagSymbols) return name;
        boolean leiden = Conditions.has(uuid, Condition.KIND_LEIDEN);
        boolean status = Conditions.has(uuid, Condition.KIND_STATUS);
        if (!leiden && !status) return name;
        var out = name.copy();
        if (leiden) out.append(Text.literal(" " + SYMBOL_LEIDEN).formatted(Formatting.RED));
        if (status) out.append(Text.literal(" " + SYMBOL_STATUS).formatted(Formatting.AQUA));
        return out;
    }
}
