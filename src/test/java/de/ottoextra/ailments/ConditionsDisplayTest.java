package de.ottoextra.ailments;

import de.ottoextra.config.OttoExtraConfig;
import net.minecraft.text.Text;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ConditionsDisplayTest {
    @Test
    void oldConfigurationsKeepEffectsButNeedExplicitOptInForSymbols() {
        var config = new OttoExtraConfig();
        config.restoreFrom("""
                {"conditions":{"showOthers":true,"effects":true}}
                """);
        assertFalse(config.conditions.nametagSymbols);
        assertTrue(config.conditions.effects);
        config.restoreFrom("""
                {"conditions":{"showOthers":true,"nametagSymbols":true}}
                """);
        assertTrue(config.conditions.nametagSymbols);
    }

    @Test
    void nametagSymbolsRequireOptInAndDoNotChangeCharacterEffects() {
        var options = new OttoExtraConfig.Conditions();
        UUID uuid = UUID.randomUUID();
        Text name = Text.literal("Matthias");
        Conditions.putRemote(uuid, List.of(
                new Condition("Verwundet", List.of(), Condition.KIND_LEIDEN),
                new Condition("Erschöpft", List.of(), Condition.KIND_STATUS)), System.currentTimeMillis());
        try {
            assertSame(name, ConditionsDisplay.decorate(uuid, name, options));
            assertTrue(options.effects);
            options.nametagSymbols = true;
            assertEquals("Matthias ✚ ✦", ConditionsDisplay.decorate(uuid, name, options).getString());
            assertEquals("Matthias", name.getString());
            options.showOthers = false;
            assertSame(name, ConditionsDisplay.decorate(uuid, name, options));
        } finally {
            Conditions.removeRemote(uuid);
        }
    }
}
