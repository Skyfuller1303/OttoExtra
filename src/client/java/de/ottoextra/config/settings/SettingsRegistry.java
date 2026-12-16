package de.ottoextra.config.settings;

import de.ottoextra.config.OttoExtraConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class SettingsRegistry {

    public enum Type { BOOL, INT, FLOAT, COLOR, STRING, COMMAND, ACTION, CYCLE, SLIDER }

    public static final class Option {
        public final String labelKey;
        public final String tooltipKey;
        public final Type type;
        public final String configKey;
        public final Supplier<String> get;
        public final Consumer<String> set;
        public final double min;
        public final double max;
        public final Runnable action;
        public final String[] cycleValues;
        public final boolean dangerous;

        private Option(String labelKey, String tooltipKey, Type type, String configKey,
                       Supplier<String> get, Consumer<String> set, double min, double max,
                       Runnable action, String[] cycleValues, boolean dangerous) {
            this.labelKey = labelKey;
            this.tooltipKey = tooltipKey;
            this.type = type;
            this.configKey = configKey;
            this.get = get;
            this.set = set;
            this.min = min;
            this.max = max;
            this.action = action;
            this.cycleValues = cycleValues;
            this.dangerous = dangerous;
        }

        public static Option bool(String labelKey, String configKey,
                                  Supplier<Boolean> get, Consumer<Boolean> set) {
            return new Option(labelKey, null, Type.BOOL, configKey,
                    () -> String.valueOf(get.get()), v -> set.accept(Boolean.parseBoolean(v)),
                    0, 0, null, null, false);
        }

        public Option tooltip(String key) {
            return new Option(labelKey, key, type, configKey, get, set, min, max,
                    action, cycleValues, dangerous);
        }

        public Option danger() {
            return new Option(labelKey, tooltipKey, type, configKey, get, set, min, max,
                    action, cycleValues, true);
        }

        public static Option intVal(String labelKey, String configKey,
                                    Supplier<Integer> get, Consumer<Integer> set,
                                    int min, int max) {
            return new Option(labelKey, null, Type.INT, configKey,
                    () -> String.valueOf(get.get()), v -> {
                int parsed = Integer.parseInt(v.trim());
                set.accept((int) Math.max(min, Math.min(max, parsed)));
            }, min, max, null, null, false);
        }

        public static Option slider(String labelKey, String configKey,
                                    Supplier<Integer> get, Consumer<Integer> set,
                                    int min, int max) {
            return new Option(labelKey, null, Type.SLIDER, configKey,
                    () -> String.valueOf(get.get()), v -> {
                int parsed = (int) Math.round(Double.parseDouble(v.trim().replace(',', '.')));
                set.accept((int) Math.max(min, Math.min(max, parsed)));
            }, min, max, null, null, false);
        }

        public static Option floatVal(String labelKey, String configKey,
                                      Supplier<Float> get, Consumer<Float> set,
                                      double min, double max) {
            return new Option(labelKey, null, Type.FLOAT, configKey,
                    () -> String.valueOf(get.get()), v -> {
                float parsed = Float.parseFloat(v.trim().replace(',', '.'));
                set.accept((float) Math.max(min, Math.min(max, parsed)));
            }, min, max, null, null, false);
        }

        public static Option doubleVal(String labelKey, String configKey,
                                       Supplier<Double> get, Consumer<Double> set,
                                       double min, double max) {
            return new Option(labelKey, null, Type.FLOAT, configKey,
                    () -> String.valueOf(get.get()), v -> {
                double parsed = Double.parseDouble(v.trim().replace(',', '.'));
                set.accept(Math.max(min, Math.min(max, parsed)));
            }, min, max, null, null, false);
        }

        public static Option color(String labelKey, String configKey,
                                   Supplier<String> get, Consumer<String> set) {
            return new Option(labelKey, null, Type.COLOR, configKey, get, v -> {
                String s = v.trim().replace("#", "");
                if (s.matches("[0-9a-fA-F]{6}")) {
                    set.accept("#" + s.toUpperCase(Locale.ROOT));
                } else if (s.isEmpty()) {
                    set.accept("");
                } else {
                    throw new IllegalArgumentException("Hex #RRGGBB erwartet");
                }
            }, 0, 0, null, null, false);
        }

        public static Option string(String labelKey, String configKey,
                                    Supplier<String> get, Consumer<String> set) {
            return new Option(labelKey, null, Type.STRING, configKey, get,
                    v -> set.accept(v.trim()), 0, 0, null, null, false);
        }

        public static Option command(String labelKey, String configKey,
                                     Supplier<String> get, Consumer<String> set) {
            return new Option(labelKey, null, Type.COMMAND, configKey, get, v -> {
                String s = v.trim();
                set.accept(s.startsWith("/") ? s.substring(1) : s);
            }, 0, 0, null, null, false);
        }

        public static Option action(String labelKey, String configKey, Runnable run) {
            return new Option(labelKey, null, Type.ACTION, configKey,
                    () -> "", v -> { }, 0, 0, run, null, false);
        }

        public static Option cycle(String labelKey, String configKey,
                                   Supplier<String> get, Consumer<String> set,
                                   String... values) {
            return new Option(labelKey, null, Type.CYCLE, configKey, get,
                    v -> set.accept(v), 0, 0, null, values, false);
        }
    }

    public record Card(String titleKey, String descKey, List<Option> options) {
    }

    public record Tab(String titleKey, List<Card> cards) {
    }

    public record ModulePage(String id, String titleKey, String descKey, List<Tab> tabs) {
    }

    private final List<ModulePage> modules = new ArrayList<>();

    public List<ModulePage> modules() {
        return modules;
    }

    public ModulePage module(String id, String titleKey, String descKey) {
        ModulePage m = new ModulePage(id, titleKey, descKey, new ArrayList<>());
        modules.add(m);
        return m;
    }

    public static Tab tab(ModulePage module, String titleKey) {
        Tab t = new Tab(titleKey, new ArrayList<>());
        module.tabs().add(t);
        return t;
    }

    public static Card card(Tab tab, String titleKey, String descKey, Option... options) {
        Card c = new Card(titleKey, descKey, new ArrayList<>(List.of(options)));
        tab.cards().add(c);
        return c;
    }

    public record SearchHit(ModulePage module, int tabIndex, Card card, Option option) {
    }

    public List<SearchHit> search(String query, java.util.function.Function<String, String> translate) {
        List<SearchHit> hits = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) {
            return hits;
        }
        for (ModulePage m : modules) {
            for (int t = 0; t < m.tabs().size(); t++) {
                for (Card c : m.tabs().get(t).cards()) {
                    for (Option o : c.options()) {
                        String hay = (translate.apply(o.labelKey) + " " + o.configKey + " "
                                + translate.apply(c.titleKey) + " "
                                + translate.apply(m.titleKey)).toLowerCase(Locale.ROOT);
                        if (hay.contains(q)) {
                            hits.add(new SearchHit(m, t, c, o));
                        }
                    }
                }
            }
        }
        return hits;
    }

    public static SettingsRegistry build(OttoExtraConfig c, Runnable openPeopleBook,
                                         Runnable openGroupColors, Runnable openBannerEdit,
                                         Runnable openLetterEditor, Runnable openRegionThemes,
                                         Runnable openActivityHudEdit,
                                         Runnable openFollowing, Runnable openChatColors,
                                         Runnable openAnimalInfoEdit) {
        SettingsRegistry r = new SettingsRegistry();

        var privacy = r.module("privacy", "ottoextra.module.privacy",
                "ottoextra.set.privacy.desc");
        var privacyBase = tab(privacy, "ottoextra.set.tab.base");
        card(privacyBase, "ottoextra.set.privacy.card", "ottoextra.set.privacy.card.desc",
                Option.bool("ottoextra.consent.setting.online", "consent.onlineServices",
                        () -> de.ottoextra.privacy.ConsentPolicy.allowed(c, de.ottoextra.privacy.ConsentPolicy.Purpose.ONLINE_SERVICES),
                        v -> de.ottoextra.privacy.ConsentDetailsScreen.change(c, de.ottoextra.privacy.ConsentPolicy.Purpose.ONLINE_SERVICES, v)),
                Option.bool("ottoextra.consent.setting.resourcepacks",
                        "consent.automaticResourcePackDownloads",
                        () -> de.ottoextra.privacy.ConsentPolicy.allowed(c, de.ottoextra.privacy.ConsentPolicy.Purpose.RESOURCE_PACKS),
                        v -> de.ottoextra.privacy.ConsentDetailsScreen.change(c, de.ottoextra.privacy.ConsentPolicy.Purpose.RESOURCE_PACKS, v)),
                Option.bool("ottoextra.consent.setting.images",
                        "consent.externalImageDownloads",
                        () -> de.ottoextra.privacy.ConsentPolicy.allowed(c, de.ottoextra.privacy.ConsentPolicy.Purpose.EXTERNAL_IMAGES),
                        v -> de.ottoextra.privacy.ConsentDetailsScreen.change(c, de.ottoextra.privacy.ConsentPolicy.Purpose.EXTERNAL_IMAGES, v)),
                Option.bool("ottoextra.consent.setting.updates",
                        "consent.updateChecks",
                        () -> de.ottoextra.privacy.ConsentPolicy.allowed(c, de.ottoextra.privacy.ConsentPolicy.Purpose.UPDATE_CHECKS),
                        v -> de.ottoextra.privacy.ConsentDetailsScreen.change(c, de.ottoextra.privacy.ConsentPolicy.Purpose.UPDATE_CHECKS, v)),
                Option.bool("ottoextra.consent.setting.rpUpload",
                        "consent.communityRpNameUploads",
                        () -> de.ottoextra.privacy.ConsentPolicy.allowed(c, de.ottoextra.privacy.ConsentPolicy.Purpose.COMMUNITY_UPLOADS),
                        v -> de.ottoextra.privacy.ConsentDetailsScreen.change(c, de.ottoextra.privacy.ConsentPolicy.Purpose.COMMUNITY_UPLOADS, v)));

        var rp = r.module("resourcepack", "ottoextra.module.resourcepack", "ottoextra.set.rp.desc");
        var rpBase = tab(rp, "ottoextra.set.tab.base");
        card(rpBase, "ottoextra.set.rp.card", "ottoextra.set.rp.card.desc",
                Option.bool("ottoextra.config.rp.enabled", "resourcepack.enabled",
                        () -> c.resourcepack.enabled, v -> c.resourcepack.enabled = v),
                Option.bool("ottoextra.config.rp.autoEnable", "resourcepack.autoEnable",
                        () -> c.resourcepack.autoEnable, v -> c.resourcepack.autoEnable = v),
                Option.bool("ottoextra.config.rp.checkOnStartup", "resourcepack.checkOnStartup",
                        () -> c.resourcepack.checkOnStartup, v -> c.resourcepack.checkOnStartup = v)
                        .tooltip("ottoextra.set.rp.respect.tip"));
        var rpAdv = tab(rp, "ottoextra.set.tab.advanced");
        card(rpAdv, "ottoextra.set.rp.net", "ottoextra.set.rp.net.desc",
                Option.string("ottoextra.adv.manifestUrl", "resourcepack.manifestUrl",
                        () -> c.resourcepack.manifestUrl, v -> c.resourcepack.manifestUrl = v),
                Option.string("ottoextra.adv.assetName", "resourcepack.assetName",
                        () -> c.resourcepack.assetName, v -> c.resourcepack.assetName = v),
                Option.intVal("ottoextra.adv.connectTimeoutMs", "resourcepack.connectTimeoutMs",
                        () -> c.resourcepack.connectTimeoutMs, v -> c.resourcepack.connectTimeoutMs = v,
                        1000, 120000),
                Option.intVal("ottoextra.adv.requestTimeoutMs", "resourcepack.requestTimeoutMs",
                        () -> c.resourcepack.requestTimeoutMs, v -> c.resourcepack.requestTimeoutMs = v,
                        1000, 300000));

        var chat = r.module("chat", "ottoextra.module.chat", "ottoextra.set.chat.desc");
        var chatBase = tab(chat, "ottoextra.set.tab.base");
        card(chatBase, "ottoextra.set.chat.channel", "ottoextra.set.chat.channel.desc",
                Option.bool("ottoextra.config.module.chat", "chat.enabled",
                        () -> c.chat.enabled, v -> c.chat.enabled = v),
                Option.bool("ottoextra.config.chat.autoSprechen", "chat.autoSprechenOnJoin",
                        () -> c.chat.autoSprechenOnJoin, v -> c.chat.autoSprechenOnJoin = v)
                        .tooltip("ottoextra.set.chat.autoSprechen.tip"),
                Option.bool("ottoextra.config.chat.shiftTab", "chat.shiftTabCycleChannels",
                        () -> c.chat.shiftTabCycleChannels, v -> c.chat.shiftTabCycleChannels = v)
                        .tooltip("ottoextra.set.chat.shiftTab.tip"));
        card(chatBase, "ottoextra.set.chat.bang", "ottoextra.set.chat.bang.desc",
                Option.bool("ottoextra.config.chat.bang", "chat.offtopicBangEnabled",
                        () -> c.chat.offtopicBangEnabled, v -> c.chat.offtopicBangEnabled = v),
                Option.intVal("ottoextra.config.chat.bangCount", "chat.offtopicBangCount",
                        () -> c.chat.offtopicBangCount, v -> c.chat.offtopicBangCount = v, 1, 3));
        card(chatBase, "ottoextra.set.chat.longchat", "ottoextra.set.chat.longchat.desc",
                Option.bool("ottoextra.config.chat.longchat", "chat.longChatEnabled",
                        () -> c.chat.longChatEnabled, v -> c.chat.longChatEnabled = v)
                        .tooltip("ottoextra.set.chat.longchat.tip"),
                Option.intVal("ottoextra.config.chat.longchatChunk", "chat.longChatChunk",
                        () -> c.chat.longChatChunk, v -> c.chat.longChatChunk = v, 64, 256),
                Option.intVal("ottoextra.config.chat.longchatInput", "chat.longChatMaxInput",
                        () -> c.chat.longChatMaxInput, v -> c.chat.longChatMaxInput = v, 256, 32500),
                Option.string("ottoextra.config.chat.longchatMarker", "chat.longChatMarker",
                        () -> c.chat.longChatMarker, v -> c.chat.longChatMarker = v));
        card(chatBase, "ottoextra.set.chat.rpformat", "ottoextra.set.chat.rpformat.desc",
                Option.bool("ottoextra.config.chat.rpformat", "chat.rpFormattingEnabled",
                        () -> c.chat.rpFormattingEnabled, v -> c.chat.rpFormattingEnabled = v)
                        .tooltip("ottoextra.set.chat.rpformat.tip"),
                Option.color("ottoextra.config.chat.emoteColor", "chat.rpEmoteColor",
                        () -> c.chat.rpEmoteColor, v -> c.chat.rpEmoteColor = v)
                        .tooltip("ottoextra.set.chat.emoteColor.tip"),
                Option.color("ottoextra.config.chat.oocColor", "chat.rpOocColor",
                        () -> c.chat.rpOocColor, v -> c.chat.rpOocColor = v)
                        .tooltip("ottoextra.set.chat.oocColor.tip"),
                Option.bool("ottoextra.config.chat.emoteItalic", "chat.rpEmoteItalic",
                        () -> c.chat.rpEmoteItalic, v -> c.chat.rpEmoteItalic = v)
                        .tooltip("ottoextra.set.chat.emoteItalic.tip"),
                Option.bool("ottoextra.config.chat.oocItalic", "chat.rpOocItalic",
                        () -> c.chat.rpOocItalic, v -> c.chat.rpOocItalic = v)
                        .tooltip("ottoextra.set.chat.oocItalic.tip"));
        var chatAdv = tab(chat, "ottoextra.set.tab.advanced");
        card(chatAdv, "ottoextra.set.chat.colors", "ottoextra.set.chat.colors.desc",
                Option.action("ottoextra.config.chat.colors.open", "chat.channelColors",
                        openChatColors));
        card(chatAdv, "ottoextra.set.chat.longchat", "ottoextra.set.chat.longchat.desc",
                Option.intVal("ottoextra.config.chat.longchatDelayMs", "chat.longChatDelayMs",
                        () -> c.chat.longChatDelayMs, v -> c.chat.longChatDelayMs = v, 500, 1500)
                        .tooltip("ottoextra.set.chat.longchatDelayMs.tip"));

        var reg = r.module("regions", "ottoextra.module.regions", "ottoextra.set.regions.desc");
        var regBase = tab(reg, "ottoextra.set.tab.base");
        card(regBase, "ottoextra.set.regions.toast", "ottoextra.set.regions.toast.desc",
                Option.bool("ottoextra.config.regions.enabled", "regions.enabled",
                        () -> c.regions.enabled, v -> c.regions.enabled = v),
                Option.bool("ottoextra.config.regions.hideActionbar", "regions.hideOriginalActionbar",
                        () -> c.regions.hideOriginalActionbar, v -> c.regions.hideOriginalActionbar = v),
                Option.bool("ottoextra.config.regions.sound", "regions.playEnterSound",
                        () -> c.regions.playEnterSound, v -> c.regions.playEnterSound = v),
                Option.bool("ottoextra.config.regions.banner", "regions.showBanner",
                        () -> c.regions.showBanner, v -> c.regions.showBanner = v),
                Option.bool("ottoextra.config.regions.showFaction", "regions.showFaction",
                        () -> c.regions.showFaction, v -> c.regions.showFaction = v),
                Option.bool("ottoextra.config.regions.showLeader", "regions.showLeader",
                        () -> c.regions.showLeader, v -> c.regions.showLeader = v),
                Option.bool("ottoextra.config.regions.showLeaderRpName", "regions.showLeaderRpName",
                        () -> c.regions.showLeaderRpName, v -> c.regions.showLeaderRpName = v)
                        .tooltip("ottoextra.set.regions.showLeaderRpName.tip"),
                Option.bool("ottoextra.config.regions.showCoordinates", "regions.showCoordinates",
                        () -> c.regions.showCoordinates, v -> c.regions.showCoordinates = v),
                Option.cycle("ottoextra.config.regions.position", "regions.overlayPosition",
                        () -> c.regions.overlayPosition, v -> c.regions.overlayPosition = v,
                        "TOP_CENTER", "TOP_RIGHT", "TOP_LEFT", "CENTER"),
                Option.cycle("ottoextra.config.regions.zoneBannerStyle", "regions.zoneBannerStyle",
                        () -> c.regions.zoneBannerStyle == null ? "plakette" : c.regions.zoneBannerStyle,
                        v -> c.regions.zoneBannerStyle = v,
                        de.ottoextra.regions.zonebanner.ZoneBannerStyles.ids()),
                Option.action("ottoextra.config.regions.themes", "regions.themes", openRegionThemes),
                Option.action("ottoextra.config.regions.refreshData", "regions.refreshData",
                        de.ottoextra.regions.RegionsServices::refreshToChat),
                Option.action("ottoextra.config.preview", "regions.preview",
                        de.ottoextra.config.OttoExtraConfigScreen::triggerPreview));
        var regAdv = tab(reg, "ottoextra.set.tab.advanced");
        card(regAdv, "ottoextra.set.regions.badgeLayout", "ottoextra.set.regions.badgeLayout.desc",
                Option.bool("ottoextra.config.regions.hintText", "regions.hintTextEnabled",
                        () -> c.regions.hintTextEnabled, v -> c.regions.hintTextEnabled = v),
                Option.intVal("ottoextra.adv.maxTextWidth", "regions.maxTextWidth",
                        () -> c.regions.maxTextWidth, v -> c.regions.maxTextWidth = v, 50, 800),
                Option.intVal("ottoextra.adv.minToastWidth", "regions.minToastWidth",
                        () -> c.regions.minToastWidth, v -> c.regions.minToastWidth = v, 50, 800),
                Option.intVal("ottoextra.adv.maxToastWidth", "regions.maxToastWidth",
                        () -> c.regions.maxToastWidth, v -> c.regions.maxToastWidth = v, 50, 1000),
                Option.intVal("ottoextra.adv.screenTopMargin", "regions.screenTopMargin",
                        () -> c.regions.screenTopMargin, v -> c.regions.screenTopMargin = v, 0, 200),
                Option.intVal("ottoextra.adv.iconSize", "regions.iconSize",
                        () -> c.regions.iconSize, v -> c.regions.iconSize = v, 8, 64),
                Option.intVal("ottoextra.adv.iconGap", "regions.iconGap",
                        () -> c.regions.iconGap, v -> c.regions.iconGap = v, 0, 32),
                Option.intVal("ottoextra.adv.paddingLeft", "regions.paddingLeft",
                        () -> c.regions.paddingLeft, v -> c.regions.paddingLeft = v, 0, 40),
                Option.intVal("ottoextra.adv.paddingRight", "regions.paddingRight",
                        () -> c.regions.paddingRight, v -> c.regions.paddingRight = v, 0, 40),
                Option.intVal("ottoextra.adv.paddingTop", "regions.paddingTop",
                        () -> c.regions.paddingTop, v -> c.regions.paddingTop = v, 0, 40),
                Option.intVal("ottoextra.adv.paddingBottom", "regions.paddingBottom",
                        () -> c.regions.paddingBottom, v -> c.regions.paddingBottom = v, 0, 40),
                Option.intVal("ottoextra.adv.regionDuration", "regions.displayDurationMs",
                        () -> c.regions.displayDurationMs, v -> c.regions.displayDurationMs = v,
                        1500, 15000),
                Option.action("ottoextra.config.preview", "regions.preview",
                        de.ottoextra.config.OttoExtraConfigScreen::triggerPreview));
        card(regAdv, "ottoextra.set.regions.badgeText", "ottoextra.set.regions.badgeText.desc",
                Option.floatVal("ottoextra.adv.baseTextScale", "regions.baseTextScale",
                        () -> c.regions.baseTextScale, v -> c.regions.baseTextScale = v, 0.2, 3.0),
                Option.floatVal("ottoextra.adv.titleScale", "regions.titleScale",
                        () -> c.regions.titleScale, v -> c.regions.titleScale = v, 0.2, 3.0),
                Option.floatVal("ottoextra.adv.regionScale", "regions.regionScale",
                        () -> c.regions.regionScale, v -> c.regions.regionScale = v, 0.2, 3.0),
                Option.floatVal("ottoextra.adv.hierarchyScale", "regions.hierarchyScale",
                        () -> c.regions.hierarchyScale, v -> c.regions.hierarchyScale = v, 0.2, 3.0),
                Option.floatVal("ottoextra.adv.hintScale", "regions.hintScale",
                        () -> c.regions.hintScale, v -> c.regions.hintScale = v, 0.1, 3.0));

        var tags = r.module("nametags", "ottoextra.module.nametags", "ottoextra.set.tags.desc");
        var tagsBase = tab(tags, "ottoextra.set.tab.base");
        card(tagsBase, "ottoextra.set.tags.visibility", "ottoextra.set.tags.visibility.desc",
                Option.bool("ottoextra.config.module.nametags", "nametags.enabled",
                        () -> c.nametags.enabled, v -> c.nametags.enabled = v),
                Option.cycle("ottoextra.config.nametags.mode", "nametags.mode",
                        () -> c.nametags.mode.name(), v ->
                                c.nametags.mode = de.ottoextra.nametags.NameTagMode.valueOf(v),
                        "NORMAL", "REALISTIC", "HIDE_ALL"));
        card(tagsBase, "ottoextra.set.tags.lines", "ottoextra.set.tags.lines.desc",
                Option.bool("ottoextra.config.nametags.showTitle", "nametags.showTitle",
                        () -> c.nametags.showTitle, v -> c.nametags.showTitle = v),
                Option.bool("ottoextra.config.nametags.showRpName", "nametags.showRpName",
                        () -> c.nametags.showRpName, v -> c.nametags.showRpName = v),
                Option.bool("ottoextra.config.nametags.showPlayerName", "nametags.showPlayerName",
                        () -> c.nametags.showPlayerName, v -> c.nametags.showPlayerName = v),
                Option.bool("ottoextra.config.nametags.showApiNames", "nametags.showApiNames",
                        () -> c.nametags.showApiNames, v -> c.nametags.showApiNames = v)
                        .tooltip("ottoextra.opt.nametags.showApiNames.help"));
        var tagsAdv = tab(tags, "ottoextra.set.tab.advanced");
        card(tagsAdv, "ottoextra.set.tags.scale", "ottoextra.set.tags.scale.desc",
                Option.floatVal("ottoextra.adv.tagTitleScale", "nametags.titleScale",
                        () -> c.nametags.titleScale, v -> c.nametags.titleScale = v, 0.4, 2.5),
                Option.floatVal("ottoextra.adv.tagNameScale", "nametags.nameScale",
                        () -> c.nametags.nameScale, v -> c.nametags.nameScale = v, 0.4, 2.5),
                Option.floatVal("ottoextra.adv.tagAccountScale", "nametags.accountScale",
                        () -> c.nametags.accountScale, v -> c.nametags.accountScale = v, 0.4, 2.5),
                Option.intVal("ottoextra.adv.tagLineSpacing", "nametags.lineSpacing",
                        () -> c.nametags.lineSpacing, v -> c.nametags.lineSpacing = v, 4, 30),
                Option.color("ottoextra.adv.tagAccountColor", "nametags.accountColor",
                        () -> c.nametags.accountColor, v -> c.nametags.accountColor = v));

        var map = r.module("map", "ottoextra.module.map", "ottoextra.set.map.desc");
        var mapBase = tab(map, "ottoextra.set.tab.base");
        card(mapBase, "ottoextra.set.map.visibility", "ottoextra.set.map.visibility.desc",
                Option.bool("ottoextra.config.module.map", "map.enabled",
                        () -> c.map.enabled, v -> c.map.enabled = v),
                Option.bool("ottoextra.config.map.borders", "map.showBorders",
                        () -> c.map.showBorders, v -> c.map.showBorders = v),
                Option.bool("ottoextra.config.map.names", "map.showNames",
                        () -> c.map.showNames, v -> c.map.showNames = v),
                Option.bool("ottoextra.config.map.banners", "map.showBanners",
                        () -> c.map.showBanners, v -> c.map.showBanners = v),
                Option.bool("ottoextra.config.map.painted", "map.paintedMap",
                        () -> c.map.paintedMap, v -> c.map.paintedMap = v),
                Option.bool("ottoextra.config.map.political", "map.politicalFill",
                        () -> c.map.politicalFill, v -> c.map.politicalFill = v),
                Option.bool("ottoextra.config.map.paintedFullCover", "map.paintedFullCoverZoomOut",
                        () -> c.map.paintedFullCoverZoomOut, v -> c.map.paintedFullCoverZoomOut = v)
                        .tooltip("ottoextra.set.map.paintedFullCover.tip"),
                Option.bool("ottoextra.config.map.parchment", "map.parchmentMode",
                        () -> c.map.parchmentMode, v -> c.map.parchmentMode = v),
                Option.bool("ottoextra.config.map.clickInfo", "map.clickInfoPanel",
                        () -> c.map.clickInfoPanel, v -> c.map.clickInfoPanel = v),
                Option.bool("ottoextra.config.map.activity", "map.showActivity",
                        () -> c.map.showActivity, v -> c.map.showActivity = v),
                Option.bool("ottoextra.config.map.npcVillages", "map.showNpcVillages",
                        () -> c.map.showNpcVillages, v -> c.map.showNpcVillages = v),
                Option.bool("ottoextra.config.map.onlyOttonien", "map.onlyOnOttonien",
                        () -> c.map.onlyOnOttonien, v -> c.map.onlyOnOttonien = v)
                        .tooltip("ottoextra.set.map.onlyOttonien.tip"),
                Option.action("ottoextra.config.map.following", "map.following", openFollowing));
        var mapMini = tab(map, "ottoextra.set.tab.minimap");
        card(mapMini, "ottoextra.set.map.minimap", "ottoextra.set.map.minimap.desc",
                Option.bool("ottoextra.config.map.minimap", "map.minimapBorders",
                        () -> c.map.minimapBorders, v -> c.map.minimapBorders = v),
                Option.bool("ottoextra.config.map.minimapPainted", "map.minimapPainted",
                        () -> c.map.minimapPainted, v -> c.map.minimapPainted = v),
                Option.bool("ottoextra.config.map.minimapPolitical", "map.minimapPolitical",
                        () -> c.map.minimapPolitical, v -> c.map.minimapPolitical = v),
                Option.bool("ottoextra.config.map.worldMapOpenAnimation", "map.worldMapOpenAnimation",
                        () -> c.map.worldMapOpenAnimation, v -> c.map.worldMapOpenAnimation = v));
        card(mapMini, "ottoextra.set.map.hud", "ottoextra.set.map.hud.desc",
                Option.bool("ottoextra.config.map.minimapBanner", "map.minimapBanner",
                        () -> c.map.minimapBanner, v -> c.map.minimapBanner = v),
                Option.bool("ottoextra.config.map.bannerName", "map.minimapBannerShowName",
                        () -> c.map.minimapBannerShowName, v -> c.map.minimapBannerShowName = v),
                Option.bool("ottoextra.config.map.bannerState", "map.minimapBannerShowState",
                        () -> c.map.minimapBannerShowState, v -> c.map.minimapBannerShowState = v),
                Option.bool("ottoextra.config.map.bannerFaction", "map.minimapBannerShowFaction",
                        () -> c.map.minimapBannerShowFaction, v -> c.map.minimapBannerShowFaction = v)
                        .tooltip("ottoextra.set.map.bannerFaction.tip"),
                Option.bool("ottoextra.config.map.liegeTop", "map.minimapLiegeTop",
                        () -> c.map.minimapLiegeTop, v -> c.map.minimapLiegeTop = v)
                        .tooltip("ottoextra.set.map.liegeTop.tip"),
                Option.action("ottoextra.config.map.bannerEdit", "map.bannerEdit", openBannerEdit),
                Option.action("ottoextra.config.map.groupColors", "map.groupColors", openGroupColors));
        var mapAdv = tab(map, "ottoextra.set.tab.advanced");
        card(mapAdv, "ottoextra.set.map.style", "ottoextra.set.map.style.desc",
                Option.color("ottoextra.adv.borderColor", "map.borderColor",
                        () -> c.map.borderColor, v -> c.map.borderColor = v),
                Option.bool("ottoextra.config.map.dashed", "map.dashedBorders",
                        () -> c.map.dashedBorders, v -> c.map.dashedBorders = v),
                Option.doubleVal("ottoextra.adv.nameMinScale", "map.nameMinScale",
                        () -> c.map.nameMinScale, v -> c.map.nameMinScale = v, 0.005, 4),
                Option.doubleVal("ottoextra.adv.bannerMinScale", "map.bannerMinScale",
                        () -> c.map.bannerMinScale, v -> c.map.bannerMinScale = v, 0.005, 8),
                Option.doubleVal("ottoextra.adv.politicalMaxScale", "map.politicalMaxScale",
                        () -> c.map.politicalMaxScale, v -> c.map.politicalMaxScale = v, 0.01, 8),
                Option.intVal("ottoextra.adv.parchmentMargin", "map.parchmentMarginPx",
                        () -> c.map.parchmentMarginPx, v -> c.map.parchmentMarginPx = v, 2, 30),
                Option.doubleVal("ottoextra.adv.walkSpeed", "map.walkBlocksPerSecond",
                        () -> c.map.walkBlocksPerSecond, v -> c.map.walkBlocksPerSecond = v, 0.5, 20.0),
                Option.doubleVal("ottoextra.adv.horseSpeed", "map.horseBlocksPerSecond",
                        () -> c.map.horseBlocksPerSecond, v -> c.map.horseBlocksPerSecond = v, 0.5, 30.0),
                Option.slider("ottoextra.config.map.politicalOpacity", "map.politicalOpacity",
                        () -> c.map.politicalOpacity, v -> c.map.politicalOpacity = v, 0, 100)
                        .tooltip("ottoextra.set.map.politicalOpacity.tip"),
                Option.slider("ottoextra.config.map.politicalOpacityNight", "map.politicalOpacityNight",
                        () -> c.map.politicalOpacityNight, v -> c.map.politicalOpacityNight = v, 0, 100)
                        .tooltip("ottoextra.set.map.politicalOpacityNight.tip"),
                Option.bool("ottoextra.config.map.calibrationArrows", "map.showCalibrationArrows",
                        () -> c.map.showCalibrationArrows, v -> c.map.showCalibrationArrows = v)
                        .tooltip("ottoextra.set.map.calibrationArrows.tip"),
                Option.bool("ottoextra.config.map.paintedSimple", "map.paintedMapSimple",
                        () -> c.map.paintedMapSimple, v -> c.map.paintedMapSimple = v)
                        .tooltip("ottoextra.set.map.paintedSimple.tip"));
        card(mapAdv, "ottoextra.set.map.hudAdv", "ottoextra.set.map.hudAdv.desc",
                Option.intVal("ottoextra.adv.nameHudWidth", "map.nameHudWidth",
                        () -> c.map.nameHudWidth, v -> c.map.nameHudWidth = v, 20, 400),
                Option.intVal("ottoextra.adv.stateHudWidth", "map.stateHudWidth",
                        () -> c.map.stateHudWidth, v -> c.map.stateHudWidth = v, 20, 400),
                Option.intVal("ottoextra.adv.nameHudHeight", "map.nameHudHeight",
                        () -> c.map.nameHudHeight, v -> c.map.nameHudHeight = v, 0, 160)
                        .tooltip("ottoextra.adv.hudHeight.tip"),
                Option.intVal("ottoextra.adv.stateHudHeight", "map.stateHudHeight",
                        () -> c.map.stateHudHeight, v -> c.map.stateHudHeight = v, 0, 160)
                        .tooltip("ottoextra.adv.hudHeight.tip"),
                Option.floatVal("ottoextra.adv.nameHudScale", "map.nameHudScale",
                        () -> c.map.nameHudScale, v -> c.map.nameHudScale = v, 0.5, 3),
                Option.floatVal("ottoextra.adv.stateHudScale", "map.stateHudScale",
                        () -> c.map.stateHudScale, v -> c.map.stateHudScale = v, 0.5, 3),
                Option.color("ottoextra.adv.nameHudColor", "map.nameHudColor",
                        () -> c.map.nameHudColor, v -> c.map.nameHudColor = v),
                Option.color("ottoextra.adv.stateHudColor", "map.stateHudColor",
                        () -> c.map.stateHudColor, v -> c.map.stateHudColor = v),
                Option.intVal("ottoextra.adv.factionHudWidth", "map.factionHudWidth",
                        () -> c.map.factionHudWidth, v -> c.map.factionHudWidth = v, 20, 400),
                Option.intVal("ottoextra.adv.factionHudHeight", "map.factionHudHeight",
                        () -> c.map.factionHudHeight, v -> c.map.factionHudHeight = v, 0, 160)
                        .tooltip("ottoextra.adv.hudHeight.tip"),
                Option.floatVal("ottoextra.adv.factionHudScale", "map.factionHudScale",
                        () -> c.map.factionHudScale, v -> c.map.factionHudScale = v, 0.5, 3),
                Option.color("ottoextra.adv.factionHudColor", "map.factionHudColor",
                        () -> c.map.factionHudColor, v -> c.map.factionHudColor = v));

        var rpn = r.module("rpnames", "ottoextra.module.rpnames", "ottoextra.set.rpn.desc");
        var rpnBase = tab(rpn, "ottoextra.set.tab.base");
        card(rpnBase, "ottoextra.set.rpn.people", "ottoextra.set.rpn.people.desc",
                Option.action("ottoextra.config.rpnames.people", "rpnames.people", openPeopleBook));
        card(rpnBase, "ottoextra.set.rpn.chat", "ottoextra.set.rpn.chat.desc",
                Option.bool("ottoextra.config.module.rpnames", "rpnames.enabled",
                        () -> c.rpnames.enabled, v -> c.rpnames.enabled = v),
                Option.bool("ottoextra.config.rpnames.showInOoc", "rpnames.showInOocChats",
                        () -> c.rpnames.showInOfftopic && c.rpnames.showInHilfe,
                        v -> {
                            c.rpnames.showInOfftopic = v;
                            c.rpnames.showInHilfe = v;
                        })
                        .tooltip("ottoextra.set.rpn.ooc.tip"),
                Option.bool("ottoextra.config.rpnames.unknown", "rpnames.showUnknownAsUnknown",
                        () -> c.rpnames.showUnknownAsUnknown, v -> c.rpnames.showUnknownAsUnknown = v),
                Option.bool("ottoextra.config.rpnames.unknownAccount", "rpnames.unknownShowAccount",
                        () -> c.rpnames.unknownShowAccount, v -> c.rpnames.unknownShowAccount = v),
                Option.cycle("ottoextra.config.rpnames.unknownPlaceholder", "rpnames.unknownPlaceholder",
                        () -> c.rpnames.unknownPlaceholder, v -> c.rpnames.unknownPlaceholder = v,
                        "Unbekannt", "???"));
        card(rpnBase, "ottoextra.set.rpn.colors", "ottoextra.set.rpn.colors.desc",
                Option.color("ottoextra.config.rpnames.playerNameColor", "rpnames.globalPlayerNameColor",
                        () -> c.rpnames.globalPlayerNameColor, v -> {
                            c.rpnames.globalPlayerNameColor = v;
                            de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
                        })
                        .tooltip("ottoextra.set.rpn.playerNameColor.tip"),
                Option.color("ottoextra.config.rpnames.rpNameColor", "rpnames.globalRpNameColor",
                        () -> c.rpnames.globalRpNameColor, v -> {
                            c.rpnames.globalRpNameColor = v;
                            de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
                        })
                        .tooltip("ottoextra.set.rpn.rpNameColor.tip"),
                Option.bool("ottoextra.config.rpnames.nobilityColorForAllTitles", "rpnames.nobilityColorForAllTitles",
                        () -> c.rpnames.nobilityColorForAllTitles, v -> {
                            c.rpnames.nobilityColorForAllTitles = v;
                            de.ottoextra.rpnames.chat.ChatHistoryRefresh.request();
                        })
                        .tooltip("ottoextra.set.rpn.nobilityColorForAllTitles.tip"));
        card(rpnBase, "ottoextra.set.rpn.click", "ottoextra.set.rpn.click.desc",
                Option.bool("ottoextra.config.rpnames.openBookOnClick", "rpnames.openBookOnClick",
                        () -> c.rpnames.openBookOnClick, v -> c.rpnames.openBookOnClick = v)
                        .tooltip("ottoextra.set.rpn.click.tip"),
                Option.bool("ottoextra.config.rpnames.proactiveMeet", "rpnames.proactiveMeet",
                        () -> c.rpnames.proactiveMeet, v -> c.rpnames.proactiveMeet = v)
                        .tooltip("ottoextra.set.rpn.meet.tip"));
        card(rpnBase, "ottoextra.set.rpn.inspect", "ottoextra.set.rpn.inspect.desc",
                Option.bool("ottoextra.config.rpnames.inspect", "rpnames.inspectEnabled",
                        () -> c.rpnames.inspectEnabled, v -> c.rpnames.inspectEnabled = v)
                        .tooltip("ottoextra.set.rpn.inspect.enabled.tip"),
                Option.bool("ottoextra.config.rpnames.inspectPlayerHands", "rpnames.inspectShowPlayerHands",
                        () -> c.rpnames.inspectShowPlayerHands,
                        v -> c.rpnames.inspectShowPlayerHands = v)
                        .tooltip("ottoextra.set.rpn.inspect.playerHands.tip"),
                Option.bool("ottoextra.config.rpnames.inspectPlayerArmor", "rpnames.inspectShowPlayerArmor",
                        () -> c.rpnames.inspectShowPlayerArmor,
                        v -> c.rpnames.inspectShowPlayerArmor = v)
                        .tooltip("ottoextra.set.rpn.inspect.playerArmor.tip"),
                Option.bool("ottoextra.config.rpnames.inspectZoom", "rpnames.inspectZoomEnabled",
                        () -> c.rpnames.inspectZoomEnabled, v -> c.rpnames.inspectZoomEnabled = v),
                Option.doubleVal("ottoextra.config.rpnames.inspectZoomDegrees", "rpnames.inspectZoomDegrees",
                        () -> c.rpnames.inspectZoomDegrees, v -> c.rpnames.inspectZoomDegrees = v,
                        3.0, 18.0).tooltip("ottoextra.set.rpn.inspect.zoom.tip"),
                Option.bool("ottoextra.config.rpnames.inspectBlur", "rpnames.inspectEdgeBlurEnabled",
                        () -> c.rpnames.inspectEdgeBlurEnabled, v -> c.rpnames.inspectEdgeBlurEnabled = v),
                Option.bool("ottoextra.config.rpnames.inspectRoleplayPhrases", "rpnames.inspectRoleplayPhrasesEnabled",
                        () -> c.rpnames.inspectRoleplayPhrasesEnabled,
                        v -> c.rpnames.inspectRoleplayPhrasesEnabled = v)
                        .tooltip("ottoextra.set.rpn.inspect.phrases.tip"),
                Option.doubleVal("ottoextra.config.rpnames.inspectRoleplayPhraseSeconds", "rpnames.inspectRoleplayPhraseSeconds",
                        () -> c.rpnames.inspectRoleplayPhraseSeconds,
                        v -> c.rpnames.inspectRoleplayPhraseSeconds = v,
                        0.5, 2.0).tooltip("ottoextra.set.rpn.inspect.phraseSeconds.tip"),
                Option.doubleVal("ottoextra.config.rpnames.inspectRevealSeconds", "rpnames.inspectRevealSeconds",
                        () -> c.rpnames.inspectRevealSeconds, v -> c.rpnames.inspectRevealSeconds = v,
                        0.5, 2.0).tooltip("ottoextra.set.rpn.inspect.reveal.tip"));
        card(rpnBase, "ottoextra.set.rpn.marker", "ottoextra.set.rpn.marker.desc",
                Option.bool("ottoextra.config.rpnames.markerGlow", "rpnames.meetMarkerGlow",
                        () -> c.rpnames.meetMarkerGlow, v -> c.rpnames.meetMarkerGlow = v)
                        .tooltip("ottoextra.set.rpn.marker.glow.tip"),
                Option.doubleVal("ottoextra.config.rpnames.markerHeight", "rpnames.meetMarkerHeight",
                        () -> c.rpnames.meetMarkerHeight, v -> c.rpnames.meetMarkerHeight = v,
                        -1.0, 3.0).tooltip("ottoextra.set.rpn.marker.height.tip"),
                Option.doubleVal("ottoextra.config.rpnames.markerSize", "rpnames.meetMarkerSize",
                        () -> c.rpnames.meetMarkerSize, v -> c.rpnames.meetMarkerSize = v,
                        0.1, 5.0).tooltip("ottoextra.set.rpn.marker.size.tip"),
                Option.doubleVal("ottoextra.config.rpnames.markerSpin", "rpnames.meetMarkerSpinSpeed",
                        () -> c.rpnames.meetMarkerSpinSpeed, v -> c.rpnames.meetMarkerSpinSpeed = v,
                        0.0, 10.0).tooltip("ottoextra.set.rpn.marker.spin.tip"));
        card(rpnBase, "ottoextra.set.rpn.tablist", "ottoextra.set.rpn.tablist.desc",
                Option.bool("ottoextra.config.rpnames.tablist", "rpnames.tablistEnabled",
                        () -> c.rpnames.tablistEnabled, v -> c.rpnames.tablistEnabled = v),
                Option.bool("ottoextra.config.rpnames.tablistSortByRegion", "rpnames.tablistSortByRegion",
                        () -> c.rpnames.tablistSortByRegion,
                        v -> c.rpnames.tablistSortByRegion = v)
                        .tooltip("ottoextra.set.rpn.tablistSortByRegion.tip"),
                Option.bool("ottoextra.config.rpnames.tablistTitles", "rpnames.tablistShowTitle",
                        () -> c.rpnames.tablistShowTitle, v -> c.rpnames.tablistShowTitle = v)
                        .tooltip("ottoextra.set.rpn.tablistTitles.tip"),
                Option.bool("ottoextra.config.rpnames.tablistTitlesAlways", "rpnames.tablistTitlesAlways",
                        () -> c.rpnames.tablistTitlesAlways, v -> c.rpnames.tablistTitlesAlways = v)
                        .tooltip("ottoextra.set.rpn.tablistTitlesAlways.tip"));

        var letter = r.module("letter", "ottoextra.module.letter", "ottoextra.set.letter.desc");
        var letterBase = tab(letter, "ottoextra.set.tab.base");
        card(letterBase, "ottoextra.set.letter.editor", "ottoextra.set.letter.editor.desc",
                Option.bool("ottoextra.config.module.letter", "letter.enabled",
                        () -> c.letter.enabled, v -> c.letter.enabled = v),
                Option.cycle("ottoextra.config.letter.sendMode", "letter.sendMode",
                        () -> c.letter.sendMode, v -> c.letter.sendMode = v,
                        "LEGACY", "PAGE", "V2")
                        .tooltip("ottoextra.set.letter.sendMode.tip"),
                Option.string("ottoextra.set.letter.triggerItem", "letter.triggerItemName",
                        () -> c.letter.triggerItemName, v -> c.letter.triggerItemName = v)
                        .tooltip("ottoextra.set.letter.triggerItem.tip"),
                Option.bool("ottoextra.set.letter.openRecipientAfterWrite", "letter.openRecipientAfterWrite",
                        () -> c.letter.openRecipientAfterWrite, v -> c.letter.openRecipientAfterWrite = v)
                        .tooltip("ottoextra.set.letter.openRecipientAfterWrite.tip"),
                Option.bool("ottoextra.set.letter.exportSubfoldersByPlayer", "letter.exportSubfoldersByPlayer",
                        () -> c.letter.exportSubfoldersByPlayer, v -> c.letter.exportSubfoldersByPlayer = v)
                        .tooltip("ottoextra.set.letter.exportSubfoldersByPlayer.tip"),
                Option.action("ottoextra.config.letter.open", "letter.open", openLetterEditor));
        card(letterBase, "ottoextra.set.letter.formatting", "ottoextra.set.letter.formatting.desc",
                Option.bool("ottoextra.config.letter.formattingEnabled", "letter.formattingEnabled",
                        () -> c.letter.formattingEnabled, v -> c.letter.formattingEnabled = v)
                        .tooltip("ottoextra.set.letter.formatting.tip"),
                Option.bool("ottoextra.config.letter.formattingSidebar", "letter.formattingSidebarVisible",
                        () -> c.letter.formattingSidebarVisible,
                        v -> c.letter.formattingSidebarVisible = v),
                Option.bool("ottoextra.config.letter.formattingPaste", "letter.formattingConvertAmpersandOnPaste",
                        () -> c.letter.formattingConvertAmpersandOnPaste,
                        v -> c.letter.formattingConvertAmpersandOnPaste = v)
                        .tooltip("ottoextra.set.letter.formattingPaste.tip"),
                Option.bool("ottoextra.config.letter.preview", "letter.previewEnabled",
                        () -> c.letter.previewEnabled, v -> c.letter.previewEnabled = v),
                Option.string("ottoextra.config.letter.signature", "letter.signature",
                        () -> de.ottoextra.letter.placeholder.SignatureExpander
                                .toFieldText(c.letter.signature),
                        v -> c.letter.signature = de.ottoextra.letter.placeholder.SignatureExpander
                                .fromFieldText(v))
                        .tooltip("ottoextra.set.letter.signature.tip"));
        var letterAdv = tab(letter, "ottoextra.set.tab.advanced");
        card(letterAdv, "ottoextra.set.letter.commands", "ottoextra.set.letter.commands.desc",
                Option.command("ottoextra.set.letter.letterCommand", "letter.letterCommand",
                        () -> c.letter.letterCommand, v -> c.letter.letterCommand = v),
                Option.command("ottoextra.set.letter.postCommand", "letter.postCommand",
                        () -> c.letter.postCommand, v -> c.letter.postCommand = v),
                Option.command("ottoextra.set.letter.submitCommand", "letter.announcementSubmitCommand",
                        () -> c.letter.announcementSubmitCommand,
                        v -> c.letter.announcementSubmitCommand = v)
                        .tooltip("ottoextra.set.letter.submitCommand.tip"));
        card(letterAdv, "ottoextra.set.letter.layout", "ottoextra.set.letter.layout.desc",
                Option.bool("ottoextra.set.letter.autoOptimize",
                        "letter.announcementAutoOptimizeEnabled",
                        () -> c.letter.announcementAutoOptimizeEnabled,
                        v -> c.letter.announcementAutoOptimizeEnabled = v)
                        .tooltip("ottoextra.set.letter.autoOptimize.tip"),
                Option.intVal("ottoextra.set.letter.safeLines", "letter.announcementSafeLinesPerPage",
                        () -> c.letter.announcementSafeLinesPerPage,
                        v -> c.letter.announcementSafeLinesPerPage = v, 4, 12),
                Option.intVal("ottoextra.set.letter.safeChars", "letter.announcementSafeCharsPerLine",
                        () -> c.letter.announcementSafeCharsPerLine,
                        v -> c.letter.announcementSafeCharsPerLine = v, 8, 18),
                Option.intVal("ottoextra.set.letter.delayMin", "letter.letterSendDelayMinMs",
                        () -> c.letter.letterSendDelayMinMs,
                        v -> c.letter.letterSendDelayMinMs = v, 500, 10000),
                Option.intVal("ottoextra.set.letter.delayMax", "letter.letterSendDelayMaxMs",
                        () -> c.letter.letterSendDelayMaxMs,
                        v -> c.letter.letterSendDelayMaxMs = v, 500, 10000),
                Option.intVal("ottoextra.config.letter.pageModeDelay", "letter.pageModeSendDelayMs",
                        () -> c.letter.pageModeSendDelayMs,
                        v -> c.letter.pageModeSendDelayMs = v, 200, 5000)
                        .tooltip("ottoextra.set.letter.pageModeDelay.tip"));

        var animalInfo = r.module("animalinfo", "ottoextra.module.animalinfo",
                "ottoextra.set.animalinfo.desc");
        var animalInfoBase = tab(animalInfo, "ottoextra.set.tab.base");
        card(animalInfoBase, "ottoextra.set.animalinfo.toast",
                "ottoextra.set.animalinfo.toast.desc",
                Option.bool("ottoextra.config.animalinfo.enabled", "animalInfo.enabled",
                        () -> c.animalInfo.enabled, v -> c.animalInfo.enabled = v),
                Option.bool("ottoextra.config.animalinfo.hideChat", "animalInfo.hideAutomaticChat",
                        () -> c.animalInfo.hideAutomaticChat,
                        v -> c.animalInfo.hideAutomaticChat = v)
                        .tooltip("ottoextra.set.animalinfo.hideChat.tip"),
                Option.bool("ottoextra.config.animalinfo.hideOwnMount", "animalInfo.hideOwnMount",
                        () -> c.animalInfo.hideOwnMount,
                        v -> c.animalInfo.hideOwnMount = v)
                        .tooltip("ottoextra.set.animalinfo.hideOwnMount.tip"),
                Option.action("ottoextra.config.animalinfo.layout",
                        "animalInfo.layout", openAnimalInfoEdit));
        card(animalInfoBase, "ottoextra.set.animalinfo.style", "ottoextra.set.animalinfo.style.desc",
                Option.cycle("ottoextra.config.animalinfo.toastStyle", "animalInfo.toastStyle",
                        () -> c.animalInfo.toastStyle().id(), v -> c.animalInfo.toastStyle = v,
                        de.ottoextra.animalinfo.AnimalToastStyle.ids())
                        .tooltip("ottoextra.set.animalinfo.style.tip"));
        card(animalInfoBase, "ottoextra.set.animalinfo.nametag",
                "ottoextra.set.animalinfo.nametag.desc",
                Option.bool("ottoextra.config.animalinfo.nametagShowGender", "animalInfo.nametagShowGender",
                        () -> c.animalInfo.nametagShowGender, v -> c.animalInfo.nametagShowGender = v)
                        .tooltip("ottoextra.set.animalinfo.nametagShowGender.tip"),
                Option.bool("ottoextra.config.animalinfo.nametagGenderColor", "animalInfo.nametagGenderColor",
                        () -> c.animalInfo.nametagGenderColor, v -> c.animalInfo.nametagGenderColor = v)
                        .tooltip("ottoextra.set.animalinfo.nametagGenderColor.tip"),
                Option.bool("ottoextra.config.animalinfo.nametagIncludeUnregistered", "animalInfo.nametagIncludeUnregistered",
                        () -> c.animalInfo.nametagIncludeUnregistered, v -> c.animalInfo.nametagIncludeUnregistered = v)
                        .tooltip("ottoextra.set.animalinfo.nametagIncludeUnregistered.tip"));
        card(animalInfoBase, "ottoextra.set.animalinfo.glow", "ottoextra.set.animalinfo.glow.desc",
                Option.bool("ottoextra.config.animalinfo.genderGlowEnabled", "animalInfo.genderGlowEnabled",
                        () -> c.animalInfo.genderGlowEnabled, v -> c.animalInfo.genderGlowEnabled = v)
                        .tooltip("ottoextra.set.animalinfo.glow.tip"),
                Option.bool("ottoextra.config.animalinfo.breedingGlowEnabled", "animalInfo.breedingGlowEnabled",
                        () -> c.animalInfo.breedingGlowEnabled, v -> c.animalInfo.breedingGlowEnabled = v)
                        .tooltip("ottoextra.set.animalinfo.breedingGlow.tip"),
                Option.bool("ottoextra.config.animalinfo.shearGlowEnabled", "animalInfo.shearGlowEnabled",
                        () -> c.animalInfo.shearGlowEnabled, v -> c.animalInfo.shearGlowEnabled = v)
                        .tooltip("ottoextra.set.animalinfo.shearGlow.tip"));
        var animalInfoAdvanced = tab(animalInfo, "ottoextra.set.tab.advanced");
        card(animalInfoAdvanced, "ottoextra.set.animalinfo.localCache", "ottoextra.set.animalinfo.localCache.desc",
                Option.bool("ottoextra.config.animalinfo.rememberAnimalIdentities", "animalInfo.rememberAnimalIdentities",
                        () -> c.animalInfo.rememberAnimalIdentities, v -> c.animalInfo.rememberAnimalIdentities = v)
                        .tooltip("ottoextra.set.animalinfo.localCache.tip"),
                Option.action("ottoextra.config.animalinfo.forgetAnimals", "animalInfo.forgetAnimals",
                        de.ottoextra.horses.HorseRegistry::forgetLocalAnimals)
                        .tooltip("ottoextra.set.animalinfo.forgetAnimals.tip"));
        card(animalInfoAdvanced, "ottoextra.set.animalinfo.overview", "ottoextra.set.animalinfo.overview.desc",
                Option.bool("ottoextra.horses.filter.cows", "animalInfo.overviewShowCows",
                        () -> c.animalInfo.overviewShowCows, v -> c.animalInfo.overviewShowCows = v),
                Option.bool("ottoextra.horses.filter.chickens", "animalInfo.overviewShowChickens",
                        () -> c.animalInfo.overviewShowChickens, v -> c.animalInfo.overviewShowChickens = v),
                Option.bool("ottoextra.horses.filter.pigs", "animalInfo.overviewShowPigs",
                        () -> c.animalInfo.overviewShowPigs, v -> c.animalInfo.overviewShowPigs = v),
                Option.bool("ottoextra.horses.filter.goats", "animalInfo.overviewShowGoats",
                        () -> c.animalInfo.overviewShowGoats, v -> c.animalInfo.overviewShowGoats = v),
                Option.bool("ottoextra.horses.filter.sheep", "animalInfo.overviewShowSheep",
                        () -> c.animalInfo.overviewShowSheep, v -> c.animalInfo.overviewShowSheep = v));
        card(animalInfoAdvanced, "ottoextra.set.animalinfo.timing",
                "ottoextra.set.animalinfo.timing.desc",
                Option.intVal("ottoextra.config.animalinfo.hoverDelay",
                        "animalInfo.hoverDelayMs",
                        () -> c.animalInfo.hoverDelayMs, v -> c.animalInfo.hoverDelayMs = v,
                        100, 2000),
                Option.intVal("ottoextra.config.animalinfo.cacheDuration",
                        "animalInfo.cacheDurationMs",
                        () -> c.animalInfo.cacheDurationMs,
                        v -> c.animalInfo.cacheDurationMs = v, 1000, 60000),
                Option.intVal("ottoextra.config.animalinfo.responseTimeout",
                        "animalInfo.responseTimeoutMs",
                        () -> c.animalInfo.responseTimeoutMs,
                        v -> c.animalInfo.responseTimeoutMs = v, 1000, 10000));

        var tweaks = r.module("tweaks", "ottoextra.module.tweaks", "ottoextra.set.tweaks.desc");
        var tweaksBase = tab(tweaks, "ottoextra.set.tab.base");
        card(tweaksBase, "ottoextra.set.tweaks.chatLog", "ottoextra.set.tweaks.chatLog.desc",
                Option.bool("ottoextra.config.tweaks.chatLog", "tweaks.chatLog",
                        () -> de.ottoextra.privacy.LocalPrivacy.chatAllowed(c, true),
                        v -> de.ottoextra.privacy.LocalChatConsentScreen.change(c, v))
                        .tooltip("ottoextra.set.tweaks.chatLog.tip"),
                Option.cycle("ottoextra.privacy.chat.scope", "tweaks.chatLogScope",
                        () -> c.tweaks.chatLogScope, v -> {
                            c.tweaks.chatLogScope = v;
                            de.ottoextra.privacy.LocalPrivacy.reconcile(c);
                            c.save();
                        }, "OTTONIEN", "ALL"));
        card(tweaksBase, "ottoextra.set.tweaks.combatMode", "ottoextra.set.tweaks.combatMode.desc",
                Option.bool("ottoextra.config.tweaks.combatModeHud", "tweaks.combatModeHud",
                        () -> c.tweaks.combatModeHud, v -> c.tweaks.combatModeHud = v)
                        .tooltip("ottoextra.set.tweaks.combatMode.tip"));
        card(tweaksBase, "ottoextra.set.tweaks.craftingHud", "ottoextra.set.tweaks.craftingHud.desc",
                Option.bool("ottoextra.config.tweaks.craftingHud", "tweaks.craftingHud",
                        () -> c.tweaks.craftingHud, v -> c.tweaks.craftingHud = v)
                        .tooltip("ottoextra.set.tweaks.craftingHud.tip"),
                Option.bool("ottoextra.config.tweaks.craftingHudSounds", "tweaks.craftingHudSounds",
                        () -> c.tweaks.craftingHudSounds, v -> c.tweaks.craftingHudSounds = v)
                        .tooltip("ottoextra.set.tweaks.craftingHudSounds.tip"));
        card(tweaksBase, "ottoextra.set.crafting.werkstatt", "ottoextra.set.crafting.werkstatt.desc",
                Option.bool("ottoextra.config.crafting.werkstattEnabled", "crafting.werkstattEnabled",
                        () -> c.crafting.werkstattEnabled, v -> c.crafting.werkstattEnabled = v)
                        .tooltip("ottoextra.config.crafting.werkstattEnabled.tip"),
                Option.bool("ottoextra.config.crafting.werkstattAutoRun", "crafting.werkstattAutoRun",
                        () -> c.crafting.werkstattAutoRun, v -> c.crafting.werkstattAutoRun = v)
                        .tooltip("ottoextra.config.crafting.werkstattAutoRun.tip"),
                Option.bool("ottoextra.config.crafting.werkstattLockView", "crafting.werkstattLockView",
                        () -> c.crafting.werkstattLockView, v -> c.crafting.werkstattLockView = v)
                        .tooltip("ottoextra.config.crafting.werkstattLockView.tip"),
                Option.bool("ottoextra.config.crafting.werkstattHud", "crafting.werkstattHud",
                        () -> c.crafting.werkstattHud, v -> c.crafting.werkstattHud = v),
                Option.bool("ottoextra.config.crafting.werkstattStopOnUnfocus", "crafting.werkstattStopOnUnfocus",
                        () -> c.crafting.werkstattStopOnUnfocus, v -> c.crafting.werkstattStopOnUnfocus = v));
        card(tweaksBase, "ottoextra.set.conditions", "ottoextra.set.conditions.desc",
                Option.bool("ottoextra.config.conditions.autoCheck", "conditions.autoCheck",
                        () -> c.conditions.autoCheck, v -> c.conditions.autoCheck = v),
                Option.bool("ottoextra.config.conditions.hiddenCheck", "conditions.hiddenCheck",
                        () -> c.conditions.hiddenCheck, v -> c.conditions.hiddenCheck = v),
                Option.intVal("ottoextra.config.conditions.intervalMinutes", "conditions.intervalMinutes",
                        () -> c.conditions.intervalMinutes, v -> c.conditions.intervalMinutes = v, 1, 60),
                Option.bool("ottoextra.config.conditions.share", "conditions.share",
                        () -> c.conditions.share, v -> c.conditions.share = v),
                Option.bool("ottoextra.config.conditions.showOthers", "conditions.showOthers",
                        () -> c.conditions.showOthers, v -> c.conditions.showOthers = v),
                Option.bool("ottoextra.config.conditions.nametagSymbols", "conditions.nametagSymbols",
                        () -> c.conditions.nametagSymbols, v -> c.conditions.nametagSymbols = v),
                Option.bool("ottoextra.config.conditions.hud", "conditions.hud",
                        () -> c.conditions.hud, v -> c.conditions.hud = v),
                Option.bool("ottoextra.config.conditions.effects", "conditions.effects",
                        () -> c.conditions.effects, v -> c.conditions.effects = v),
                Option.bool("ottoextra.config.conditions.effectsSelf", "conditions.effectsSelf",
                        () -> c.conditions.effectsSelf, v -> c.conditions.effectsSelf = v),
                Option.bool("ottoextra.config.conditions.effectAnimations", "conditions.effectAnimations",
                        () -> c.conditions.effectAnimations, v -> c.conditions.effectAnimations = v),
                Option.string("ottoextra.config.conditions.baseUrl", "conditions.baseUrl",
                        () -> c.conditions.baseUrl, v -> c.conditions.baseUrl = v),
                Option.bool("ottoextra.config.debug.ailmentTrace", "debug.ailmentTrace",
                        () -> c.debug.ailmentTrace, v -> c.debug.ailmentTrace = v));
        card(tweaksBase, "ottoextra.set.regions.activityHud",
                "ottoextra.set.regions.activityHud.desc",
                Option.bool("ottoextra.config.regions.activityHudEnabled",
                        "regions.activityHudEnabled",
                        () -> c.regions.activityHudEnabled,
                        v -> c.regions.activityHudEnabled = v)
                        .tooltip("ottoextra.set.regions.activityHudEnabled.tip"),
                Option.bool("ottoextra.config.regions.activityHudShowClock",
                        "regions.activityHudShowClock",
                        () -> c.regions.activityHudShowClock,
                        v -> c.regions.activityHudShowClock = v),
                Option.bool("ottoextra.config.regions.activityHudShowLastUpdated",
                        "regions.activityHudShowLastUpdated",
                        () -> c.regions.activityHudShowLastUpdated,
                        v -> c.regions.activityHudShowLastUpdated = v),
                Option.cycle("ottoextra.config.regions.activityHudPosition",
                        "regions.activityHudPosition",
                        () -> c.regions.activityHudPosition,
                        v -> c.regions.activityHudPosition = v,
                        "MIDDLE_LEFT", "TOP_LEFT", "BOTTOM_LEFT",
                        "MIDDLE_RIGHT", "TOP_RIGHT", "BOTTOM_RIGHT", "CUSTOM"),
                Option.intVal("ottoextra.config.regions.activityHudMaxEntries",
                        "regions.activityHudMaxEntries",
                        () -> c.regions.activityHudMaxEntries,
                        v -> c.regions.activityHudMaxEntries = v, 1, 20),
                Option.floatVal("ottoextra.config.regions.activityHudScale",
                        "regions.activityHudScale",
                        () -> c.regions.activityHudScale,
                        v -> c.regions.activityHudScale = v, 0.5, 2.0),
                Option.action("ottoextra.config.regions.activityHudEdit",
                        "regions.activityHudEdit", openActivityHudEdit));
        card(tweaksBase, "ottoextra.set.tweaks.toolprotect", "ottoextra.set.tweaks.toolprotect.desc",
                Option.bool("ottoextra.config.tweaks.toolprotect", "tweaks.toolProtect.enabled",
                        () -> c.tweaks.toolProtect.enabled, v -> c.tweaks.toolProtect.enabled = v),
                Option.intVal("ottoextra.config.tweaks.toolprotect.blockAtUses", "tweaks.toolProtect.blockAtUses",
                        () -> c.tweaks.toolProtect.blockAtUses,
                        v -> c.tweaks.toolProtect.blockAtUses = v, 1, 50)
                        .tooltip("ottoextra.set.tweaks.toolprotect.blockAtUses.tip"),
                Option.intVal("ottoextra.config.tweaks.toolprotect.warnPercent", "tweaks.toolProtect.warnBelowPercent",
                        () -> c.tweaks.toolProtect.warnBelowPercent,
                        v -> c.tweaks.toolProtect.warnBelowPercent = v, 1, 50)
                        .tooltip("ottoextra.set.tweaks.toolprotect.warnPercent.tip"));
        card(tweaksBase, "ottoextra.set.tweaks.vote", "ottoextra.set.tweaks.vote.desc",
                Option.bool("ottoextra.config.tweaks.vote.enabled", "tweaks.vote.enabled",
                        () -> c.tweaks.vote.enabled, v -> c.tweaks.vote.enabled = v),
                Option.intVal("ottoextra.config.tweaks.vote.resetHour", "tweaks.vote.resetHour",
                        () -> c.tweaks.vote.resetHour, v -> c.tweaks.vote.resetHour = v,
                        0, 23),
                Option.intVal("ottoextra.config.tweaks.vote.joinDelay", "tweaks.vote.joinDelaySeconds",
                        () -> c.tweaks.vote.joinDelaySeconds,
                        v -> c.tweaks.vote.joinDelaySeconds = v, 0, 60),
                Option.intVal("ottoextra.config.tweaks.vote.toastDuration",
                        "tweaks.vote.toastDurationSeconds",
                        () -> c.tweaks.vote.toastDurationSeconds,
                        v -> c.tweaks.vote.toastDurationSeconds = v, 2, 60),
                Option.intVal("ottoextra.config.tweaks.vote.reminderInterval",
                        "tweaks.vote.reminderIntervalMinutes",
                        () -> c.tweaks.vote.reminderIntervalMinutes,
                        v -> c.tweaks.vote.reminderIntervalMinutes = v, 1, 1440));
        card(tweaksBase, "ottoextra.set.tweaks.litematica",
                "ottoextra.set.tweaks.litematica.desc",
                Option.bool("ottoextra.config.tweaks.litematica.localizedBlockNames",
                        "tweaks.litematica.localizedBlockNames",
                        () -> c.tweaks.litematica.localizedBlockNames,
                        v -> c.tweaks.litematica.localizedBlockNames = v)
                        .tooltip("ottoextra.set.tweaks.litematica.localizedBlockNames.tip"),
                Option.bool("ottoextra.config.tweaks.litematica.fachwerkAutoTune",
                        "tweaks.litematica.fachwerkAutoTune",
                        () -> c.tweaks.litematica.fachwerkAutoTune,
                        v -> c.tweaks.litematica.fachwerkAutoTune = v)
                        .tooltip("ottoextra.set.tweaks.litematica.fachwerkAutoTune.tip"));
        card(tweaksBase, "ottoextra.set.tweaks.lowhealth", "ottoextra.set.tweaks.lowhealth.desc",
                Option.bool("ottoextra.config.tweaks.lowhealth", "tweaks.lowHealth.enabled",
                        () -> c.tweaks.lowHealth.enabled, v -> c.tweaks.lowHealth.enabled = v),
                Option.bool("ottoextra.privacy.lowhealth.reduced", "tweaks.lowHealth.reducedMotion",
                        () -> c.tweaks.lowHealth.reducedMotion, v -> c.tweaks.lowHealth.reducedMotion = v),
                Option.bool("ottoextra.config.tweaks.lowhealth.vignette", "tweaks.lowHealth.vignetteEnabled",
                        () -> c.tweaks.lowHealth.vignetteEnabled, v -> c.tweaks.lowHealth.vignetteEnabled = v),
                Option.bool("ottoextra.config.tweaks.lowhealth.heartbeat", "tweaks.lowHealth.heartbeatEnabled",
                        () -> c.tweaks.lowHealth.heartbeatEnabled, v -> c.tweaks.lowHealth.heartbeatEnabled = v),
                Option.bool("ottoextra.config.tweaks.lowhealth.blur", "tweaks.lowHealth.blurEnabled",
                        () -> c.tweaks.lowHealth.blurEnabled, v -> c.tweaks.lowHealth.blurEnabled = v)
                        .tooltip("ottoextra.set.tweaks.lowhealth.blur.tip"),
                Option.floatVal("ottoextra.config.tweaks.lowhealth.blurHearts", "tweaks.lowHealth.blurStartHearts",
                        () -> c.tweaks.lowHealth.blurStartHearts, v -> c.tweaks.lowHealth.blurStartHearts = v, 1.0, 10.0)
                        .tooltip("ottoextra.set.tweaks.lowhealth.blurHearts.tip"),
                Option.floatVal("ottoextra.config.tweaks.lowhealth.blurStrength", "tweaks.lowHealth.blurStrength",
                        () -> c.tweaks.lowHealth.blurStrength, v -> c.tweaks.lowHealth.blurStrength = v, 0.0, 3.0)
                        .tooltip("ottoextra.set.tweaks.lowhealth.blurStrength.tip"),
                Option.bool("ottoextra.config.tweaks.lowhealth.fov", "tweaks.lowHealth.fovEnabled",
                        () -> c.tweaks.lowHealth.fovEnabled, v -> c.tweaks.lowHealth.fovEnabled = v)
                        .tooltip("ottoextra.set.tweaks.lowhealth.fov.tip"),
                Option.floatVal("ottoextra.config.tweaks.lowhealth.fovMax", "tweaks.lowHealth.fovMaxDegrees",
                        () -> c.tweaks.lowHealth.fovMaxDegrees, v -> c.tweaks.lowHealth.fovMaxDegrees = v, 0.0, 25.0)
                        .tooltip("ottoextra.set.tweaks.lowhealth.fovMax.tip"),
                Option.floatVal("ottoextra.config.tweaks.lowhealth.startHealth", "tweaks.lowHealth.startHealth",
                        () -> c.tweaks.lowHealth.startHealth, v -> c.tweaks.lowHealth.startHealth = v, 2.0, 40.0)
                        .tooltip("ottoextra.set.tweaks.lowhealth.startHealth.tip"),
                Option.floatVal("ottoextra.config.tweaks.lowhealth.intensity", "tweaks.lowHealth.intensityScale",
                        () -> c.tweaks.lowHealth.intensityScale, v -> c.tweaks.lowHealth.intensityScale = v, 0.3, 2.0),
                Option.bool("ottoextra.config.tweaks.lowhealth.calm", "tweaks.lowHealth.calmAfterNoDamage",
                        () -> c.tweaks.lowHealth.calmAfterNoDamage, v -> c.tweaks.lowHealth.calmAfterNoDamage = v)
                        .tooltip("ottoextra.set.tweaks.lowhealth.calm.tip"));
        var tweaksAdvanced = tab(tweaks, "ottoextra.set.tab.advanced");
        card(tweaksAdvanced, "ottoextra.set.regions.activityHudPosition",
                "ottoextra.set.regions.activityHudPosition.desc",
                Option.intVal("ottoextra.config.regions.activityHudOffsetX",
                        "regions.activityHudOffsetX",
                        () -> c.regions.activityHudOffsetX,
                        v -> c.regions.activityHudOffsetX = v, -1000, 1000),
                Option.intVal("ottoextra.config.regions.activityHudOffsetY",
                        "regions.activityHudOffsetY",
                        () -> c.regions.activityHudOffsetY,
                        v -> c.regions.activityHudOffsetY = v, -1000, 1000));

        return r;
    }

}
