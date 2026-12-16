package de.ottoextra.rpnames.chat;

import de.ottoextra.rpnames.title.TitleRegistry;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;
import net.minecraft.text.TranslatableTextContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class HoverIdentityParser {

    public record ParsedIdentity(String accountName, String rpName, String title, String titleGroup) {
    }

    private static final java.util.regex.Pattern MC_NAME =
            java.util.regex.Pattern.compile("[A-Za-z0-9_]{3,16}");

    private final TitleRegistry titles;

    public HoverIdentityParser(TitleRegistry titles) {
        this.titles = titles;
    }

    public List<ParsedIdentity> parseMessage(Text message, boolean hoverHasAccount) {
        List<ParsedIdentity> out = new ArrayList<>(2);
        try {
            walk(message, out, hoverHasAccount);
        } catch (Throwable ignored) {

        }
        return out;
    }

    public List<ParsedIdentity> parseMessage(Text message) {
        return parseMessage(message, false);
    }

    private void walk(Text node, List<ParsedIdentity> out, boolean hoverHasAccount) {
        Style style = node.getStyle();
        if (style != null && style.getHoverEvent() instanceof HoverEvent.ShowText shown) {
            String visible = stripSpeakerSeparator(plainOwnText(node));
            if (!visible.isEmpty() && visible.length() <= 48) {
                Optional<ParsedIdentity> id = hoverHasAccount
                        ? parseHoverWithAccount(visible, shown.value())
                        : parseHover(visible, shown.value());
                id.ifPresent(out::add);
            }
        }
        if (node.getContent() instanceof TranslatableTextContent translated) {
            // Server wraps chat lines in "%s" translations; their arguments hold the name nodes.
            for (Object argument : translated.getArgs()) {
                if (argument instanceof Text text) {
                    walk(text, out, hoverHasAccount);
                }
            }
        }
        for (Text sibling : node.getSiblings()) {
            walk(sibling, out, hoverHasAccount);
        }
    }

    Optional<ParsedIdentity> parseHoverWithAccount(String visibleName, Text hover) {
        List<Segment> segments = firstLineSegments(hover);
        if (segments.isEmpty()) {
            return Optional.empty();
        }
        String firstLine = join(segments).trim();
        if (firstLine.isEmpty()) {
            return Optional.empty();
        }

        int lastSpace = firstLine.lastIndexOf(' ');
        String account = lastSpace >= 0 ? firstLine.substring(lastSpace + 1).trim() : firstLine;
        String rawTitle = lastSpace >= 0 ? firstLine.substring(0, lastSpace).trim() : "";
        if (!MC_NAME.matcher(account).matches()) {
            return Optional.empty();
        }
        String title = null;
        String group = null;
        if (!rawTitle.isEmpty()) {
            Optional<TitleRegistry.ResolvedTitle> known = titles.findPrefix(rawTitle);
            if (known.isPresent()) {
                title = known.get().title();
                group = known.get().groupKey();
            } else {
                title = rawTitle;
            }
        }

        String rpName = visibleName;
        Optional<TitleRegistry.ResolvedTitle> visTitle = titles.findPrefix(rpName);
        if (visTitle.isPresent()) {
            rpName = stripPrefixWords(rpName, visTitle.get().title());
        } else if (title != null && startsWithWord(rpName, title)) {
            rpName = stripPrefixWords(rpName, title);
        }
        rpName = rpName.trim();
        if (rpName.isEmpty() || rpName.equalsIgnoreCase(account)) {
            return Optional.empty();
        }
        return Optional.of(new ParsedIdentity(account, rpName, title, group));
    }

    private static boolean startsWithWord(String text, String prefix) {
        return text.length() > prefix.length()
                && text.regionMatches(true, 0, prefix, 0, prefix.length())
                && text.charAt(prefix.length()) == ' ';
    }

    /** Removes the chat separator when the server styles "Name: " as one node. */
    static String stripSpeakerSeparator(String text) {
        String trimmed = text == null ? "" : text.trim();
        // Nur den einen Trenner entfernen; weitere Doppelpunkte gehoeren zum Namen.
        if (trimmed.endsWith(":")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    private static String plainOwnText(Text node) {
        StringBuilder sb = new StringBuilder();
        node.getContent().visit(s -> {
            sb.append(s);
            return Optional.empty();
        });
        return sb.toString();
    }

    Optional<ParsedIdentity> parseHover(String accountName, Text hover) {
        List<Segment> segments = firstLineSegments(hover);
        if (segments.isEmpty()) {
            return Optional.empty();
        }
        String firstLine = join(segments).trim();
        if (firstLine.isEmpty()) {
            return Optional.empty();
        }
        String title = null;
        String group = null;
        String rpName;

        Optional<TitleRegistry.ResolvedTitle> known = titles.findPrefix(firstLine);
        if (known.isPresent()) {
            title = known.get().title();
            group = known.get().groupKey();
            rpName = stripPrefixWords(firstLine, title);
        } else if (segments.size() >= 2 && differentColors(segments.get(0), segments.get(1))) {

            String candidate = segments.get(0).text.trim();
            String rest = join(segments.subList(1, segments.size())).trim();
            if (!candidate.isEmpty() && !rest.isEmpty() && candidate.split(" ").length <= 2) {
                title = candidate;
                rpName = rest;
            } else {
                rpName = firstLine;
            }
        } else {
            rpName = firstLine;
        }

        rpName = rpName == null ? "" : rpName.trim();
        if (rpName.isEmpty() || rpName.equalsIgnoreCase(accountName)) {
            return Optional.empty();
        }
        return Optional.of(new ParsedIdentity(accountName, rpName, title, group));
    }

    private static String stripPrefixWords(String line, String title) {

        int words = title.split(" ").length;
        String[] parts = line.split(" ");
        if (parts.length <= words) {
            return "";
        }
        return String.join(" ", java.util.Arrays.copyOfRange(parts, words, parts.length));
    }

    private record Segment(String text, TextColor color) {
    }

    private static boolean differentColors(Segment a, Segment b) {
        if (a.color == null && b.color == null) {
            return false;
        }
        return a.color == null || !a.color.equals(b.color);
    }

    private static String join(List<Segment> segments) {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) {
            sb.append(s.text);
        }
        return sb.toString();
    }

    private static List<Segment> firstLineSegments(Text hover) {
        List<Segment> out = new ArrayList<>(4);
        boolean[] stop = {false};
        hover.visit((style, content) -> {
            if (stop[0]) {
                return Optional.of(true);
            }
            int nl = content.indexOf('\n');
            String part = nl >= 0 ? content.substring(0, nl) : content;
            if (!part.isEmpty()) {
                TextColor color = style != null ? style.getColor() : null;
                if (!out.isEmpty() && !differentColors(
                        out.get(out.size() - 1), new Segment(part, color))) {
                    Segment last = out.remove(out.size() - 1);
                    out.add(new Segment(last.text + part, last.color));
                } else {
                    out.add(new Segment(part, color));
                }
            }
            if (nl >= 0) {
                stop[0] = true;
                return Optional.of(true);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
