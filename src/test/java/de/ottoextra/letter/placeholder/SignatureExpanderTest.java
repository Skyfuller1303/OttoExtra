package de.ottoextra.letter.placeholder;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SignatureExpanderTest {

    private static final RpIdentityResolver KNOWN = new RpIdentityResolver() {
        @Override
        public Optional<String> rpName(String playerName) {
            return Optional.of("Ansgar");
        }

        @Override
        public Optional<String> title(String playerName) {
            return Optional.of("Ritter");
        }

        @Override
        public boolean accountKnown(String playerName) {
            return true;
        }
    };

    private static final RpIdentityResolver UNKNOWN = new RpIdentityResolver() {
        @Override
        public Optional<String> rpName(String playerName) {
            return Optional.empty();
        }

        @Override
        public Optional<String> title(String playerName) {
            return Optional.empty();
        }

        @Override
        public boolean accountKnown(String playerName) {
            return false;
        }
    };

    @Test
    void defaultSignatureResolvesOwnFullNameAndResetsFormatting() {
        assertEquals("§oHochachtungsvoll,\n§lRitter Ansgar§r",
                SignatureExpander.expand(SignatureExpander.DEFAULT_SIGNATURE, "Mattis", KNOWN));
    }

    @Test
    void unknownIdentityFallsBackToResolvableTabPlaceholder() {
        assertEquals("§oHochachtungsvoll,\n§l{{full:Mattis}}§r",
                SignatureExpander.expand(SignatureExpander.DEFAULT_SIGNATURE, "Mattis", UNKNOWN));
    }

    @Test
    void plainSignatureWithoutFormattingGetsNoReset() {
        assertEquals("Gruß {{mc}}", SignatureExpander.expand("Gruß {{mc}}", "", KNOWN));
        assertEquals("Gruß Mattis", SignatureExpander.expand("Gruß {{ MC }}", "Mattis", KNOWN));
    }

    @Test
    void emptyAndNullTemplatesExpandToEmpty() {
        assertEquals("", SignatureExpander.expand("", "Mattis", KNOWN));
        assertEquals("", SignatureExpander.expand(null, "Mattis", KNOWN));
        assertEquals("", SignatureExpander.expand("   ".substring(3), "", UNKNOWN));
    }

    @Test
    void danglingSectionSignIsDropped() {
        assertEquals("", SignatureExpander.expand("§", "Mattis", KNOWN));
        assertEquals("Gruß", SignatureExpander.expand("Gruß§", "Mattis", KNOWN));
        assertEquals("§lGruß§r", SignatureExpander.expand("§lGruß§", "Mattis", KNOWN));
    }

    @Test
    void blankTemplateStaysBlank() {
        assertEquals(" ", SignatureExpander.expand(" ", "Mattis", KNOWN));
    }

    @Test
    void fieldTextShowsAmpersandCodesAndEscapedNewline() {
        assertEquals("&oHochachtungsvoll,\\n&l{{full}}",
                SignatureExpander.toFieldText(SignatureExpander.DEFAULT_SIGNATURE));
        assertEquals("", SignatureExpander.toFieldText(null));
        assertEquals("", SignatureExpander.toFieldText("§"));
        assertEquals("Hallo", SignatureExpander.toFieldText("Hallo§"));
        assertEquals("azb", SignatureExpander.toFieldText("a§zb"));
    }

    @Test
    void fieldTextNeverContainsSectionSign() {
        for (String stored : new String[] {"§", "§§", "a§", "§zx", "§l§", "x§\ny§r§"}) {
            assertEquals(-1, SignatureExpander.toFieldText(stored).indexOf('§'), stored);
        }
    }

    @Test
    void fromFieldTextConvertsBackAndAllowsClearing() {
        assertEquals(SignatureExpander.DEFAULT_SIGNATURE,
                SignatureExpander.fromFieldText("&oHochachtungsvoll,\\n&l{{full}}"));
        assertEquals("§6Gold§r", SignatureExpander.fromFieldText("&6Gold&R"));
        assertEquals("", SignatureExpander.fromFieldText(""));
        assertEquals("", SignatureExpander.fromFieldText(null));
        assertEquals("", SignatureExpander.fromFieldText("§"));
        assertEquals("Tom &Jerry", SignatureExpander.fromFieldText("Tom &Jerry"));
        assertEquals("§lFett&", SignatureExpander.fromFieldText("&lFett&"));
        assertEquals("ab", SignatureExpander.fromFieldText("a§b"));
    }

    @Test
    void literalAmpersandBeforeCodeCharSurvivesRoundTrip() {
        for (String stored : new String[]{"R&D", "&Co KG", "§aGrün &amp §lFett", "&&a"}) {
            assertEquals(stored, SignatureExpander.fromFieldText(SignatureExpander.toFieldText(stored)));
        }
        assertEquals("R&&D", SignatureExpander.toFieldText("R&D"));
    }

    @Test
    void fieldRoundTripIsStable() {
        String field = SignatureExpander.toFieldText(SignatureExpander.DEFAULT_SIGNATURE);
        assertEquals(SignatureExpander.DEFAULT_SIGNATURE, SignatureExpander.fromFieldText(field));
    }
}
