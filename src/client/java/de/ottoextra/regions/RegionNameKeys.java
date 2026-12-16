package de.ottoextra.regions;

import java.util.Locale;

public final class RegionNameKeys {

    private static final java.util.regex.Pattern NON_KEY = java.util.regex.Pattern.compile("[^a-z0-9]");
    private static final java.util.regex.Pattern UNSAFE_FILE = java.util.regex.Pattern.compile("[^A-Za-z0-9._-]+");
    private static final java.util.regex.Pattern REPEATED = java.util.regex.Pattern.compile("_{2,}");
    private static final java.util.regex.Pattern ENDS = java.util.regex.Pattern.compile("^_+|_+$");

    private RegionNameKeys() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String s = foldUmlauts(value);
        s = s.toLowerCase(Locale.ROOT);
        return NON_KEY.matcher(s).replaceAll("");
    }

    public static String sanitizeFileStem(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        String s = foldUmlauts(value);
        s = UNSAFE_FILE.matcher(s).replaceAll("_");
        s = REPEATED.matcher(s).replaceAll("_");
        s = ENDS.matcher(s).replaceAll("");
        return s.isBlank() ? "unknown" : s;
    }

    private static String foldUmlauts(String s) {
        return s

                .replace("ÃÂ¤", "ae")
                .replace("ÃÂ¶", "oe")
                .replace("ÃÂ¼", "ue")
                .replace("ÃÂ", "ss")

                .replace("Ã¤", "ae")
                .replace("Ã¶", "oe")
                .replace("Ã¼", "ue")
                .replace("Ã", "ss")
                .replace("Ã", "Ae")
                .replace("Ã", "Oe")
                .replace("Ã", "Ue")

                .replace("ä", "ae").replace("Ä", "Ae")
                .replace("ö", "oe").replace("Ö", "Oe")
                .replace("ü", "ue").replace("Ü", "Ue")
                .replace("ß", "ss");
    }
}
