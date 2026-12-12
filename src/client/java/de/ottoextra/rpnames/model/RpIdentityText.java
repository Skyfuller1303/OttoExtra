package de.ottoextra.rpnames.model;

import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

/**
 * Bereinigt RP-Namen und Titel aus untrusted Quellen (Chat, Hover, Upload),
 * bevor sie gespeichert, hochgeladen oder in Signaturen eingesetzt werden.
 */
public final class RpIdentityText {

    public static final int MAX_CODE_POINTS = 64;

    private static final Pattern FORMAT_CODE = Pattern.compile("§.?");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s{2,}");

    private RpIdentityText() {
    }

    /**
     * Entfernt Formatcodes (§x), Steuerzeichen und Zeilenumbrueche, kuerzt
     * Leerraum und begrenzt die Laenge. Gibt bei null null zurueck, sonst
     * einen moeglicherweise leeren String.
     */
    public static @Nullable String sanitize(@Nullable String value) {
        return sanitize(value, MAX_CODE_POINTS);
    }

    /** Wie {@link #sanitize(String)}, aber mit eigener Laengengrenze in Codepoints. */
    public static @Nullable String sanitize(@Nullable String value, int maxCodePoints) {
        if (value == null) {
            return null;
        }
        String cleaned = FORMAT_CODE.matcher(value).replaceAll("");
        StringBuilder out = new StringBuilder(cleaned.length());
        cleaned.codePoints().forEach(cp -> {
            if (Character.isISOControl(cp)
                    || Character.getType(cp) == Character.FORMAT
                    || cp == ' ' || cp == ' ') {
                out.append(' ');
            } else {
                out.appendCodePoint(cp);
            }
        });
        String collapsed = WHITESPACE_RUN.matcher(out).replaceAll(" ").trim();
        if (collapsed.codePointCount(0, collapsed.length()) > maxCodePoints) {
            collapsed = collapsed.substring(0, collapsed.offsetByCodePoints(0, maxCodePoints)).trim();
        }
        return collapsed;
    }

    /** Wie {@link #sanitize(String)}, liefert aber null statt eines leeren Strings. */
    public static @Nullable String sanitizeOrNull(@Nullable String value) {
        String cleaned = sanitize(value);
        return cleaned == null || cleaned.isEmpty() ? null : cleaned;
    }
}
