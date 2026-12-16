package de.ottoextra.rpnames.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the server's own-player welcome line, never arbitrary chat text. */
public final class OwnJoinGreeting {

    private static final Pattern GREETING = Pattern.compile(
            "^Sei gegrüßt, ([\\p{L}\\p{M}][\\p{L}\\p{M} .’'\\-]{0,47})!$");

    private OwnJoinGreeting() {
    }

    public static String extractRpName(String message) {
        if (message == null) {
            return null;
        }
        String[] lines = message.split("\\R", -1);
        if (lines.length > 1 && !lines[1].startsWith("Für den heutigen Tag sind folgende")) {
            return null;
        }
        Matcher matcher = GREETING.matcher(lines[0].trim());
        if (!matcher.matches()) {
            return null;
        }
        String name = matcher.group(1).trim().replaceAll("\\s{2,}", " ");
        return name.isBlank() ? null : name;
    }
}
