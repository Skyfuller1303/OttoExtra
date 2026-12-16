package de.ottoextra.letter.placeholder;

import de.ottoextra.letter.format.LetterFormattingCodes;
import de.ottoextra.letter.model.LetterPlaceholder;
import de.ottoextra.letter.model.PlaceholderResolveResult;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Setzt die Absender-Platzhalter der Signatur ein. Die Signatur verwendet die kurze Form
 * {@code {{name}}}, {@code {{title}}}, {@code {{full}}} und {@code {{mc}}} ohne Spielername;
 * sie steht für den eigenen Account. Beim Versand werden Platzhalter nicht automatisch
 * ersetzt, daher wird hier sofort aufgelöst. Ist der Wert unbekannt, bleibt die reguläre Form
 * {@code {{full:Account}}} stehen, die im Editor mit Tab aufgelöst werden kann.
 */
public final class SignatureExpander {

    public static final String DEFAULT_SIGNATURE = "§oHochachtungsvoll,\n§l{{full}}";

    private static final Pattern SELF_PLACEHOLDER = Pattern.compile(
            "\\{\\{\\s*(name|title|full|mc)\\s*}}", Pattern.CASE_INSENSITIVE);

    /** Platzhalter für ein maskiertes {@code &&} während der Umwandlung. */
    private static final char LITERAL_AMPERSAND = '\uE000';

    private SignatureExpander() {
    }

    /**
     * Wandelt die gespeicherte Signatur in den Text des Einstellungsfelds um. Formatcodes erscheinen
     * als {@code &}-Codes und Zeilenumbrüche als {@code \n}, damit nie ein {@code §} im Textfeld
     * landet.
     */
    public static String toFieldText(String stored) {
        String clean = stripDanglingSection(stored);
        // Literal '&' is doubled so it is not read back as a format code.
        String amp = LetterFormattingCodes.sectionToAmpersand(clean.replace("&", "&&"));
        return amp.replace(String.valueOf(LetterFormattingCodes.SECTION), "")
                .replace("\r", "").replace("\n", "\\n");
    }

    /** Gegenstück zu {@link #toFieldText}; eine leere Eingabe ergibt eine leere Signatur. */
    public static String fromFieldText(String field) {
        if (field == null) {
            return "";
        }
        String noSection = field.replace(String.valueOf(LetterFormattingCodes.SECTION), "")
                .replace("&&", String.valueOf(LITERAL_AMPERSAND));
        return stripDanglingSection(LetterFormattingCodes.ampersandToSection(
                noSection.replace("\\n", "\n"))).replace(LITERAL_AMPERSAND, '&').trim();
    }

    /** Entfernt ein einzelnes, abschließendes {@code §} ohne Formatzeichen. */
    public static String stripDanglingSection(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String s = text;
        while (!s.isEmpty() && s.charAt(s.length() - 1) == LetterFormattingCodes.SECTION) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    public static String expand(String template, String accountName, RpIdentityResolver resolver) {
        String source = stripDanglingSection(template);
        String account = accountName == null ? "" : accountName.trim();
        PlaceholderResolveService service = new PlaceholderResolveService(resolver);
        Matcher matcher = SELF_PLACEHOLDER.matcher(source);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String type = matcher.group(1).toLowerCase(Locale.ROOT);
            String replacement;
            if (account.isEmpty()) {
                replacement = matcher.group();
            } else {
                LetterPlaceholder placeholder = new LetterPlaceholder(
                        "{{" + type + ":" + account + "}}", type, account, 0, 0);
                PlaceholderResolveResult result = service.resolve(placeholder);
                replacement = result.ok() ? result.resolved() : placeholder.raw();
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        String expanded = out.toString();
        // Formatierung der Signatur soll den folgenden Text nicht einfärben.
        if (!expanded.isEmpty()
                && !LetterFormattingCodes.activePrefixBefore(expanded, expanded.length()).isEmpty()) {
            expanded += LetterFormattingCodes.SECTION + "r";
        }
        return expanded;
    }
}
