package de.ottoextra.rpnames;

import de.ottoextra.config.OttoExtraConfig;
import de.ottoextra.rpnames.chat.ChatNameRewriter;
import de.ottoextra.rpnames.chat.HoverIdentityParser;
import de.ottoextra.rpnames.model.KnowledgeState;
import de.ottoextra.rpnames.model.LocalRpProfile;
import de.ottoextra.rpnames.model.RpNameSource;
import de.ottoextra.rpnames.store.LocalRpIdentityStore;
import de.ottoextra.rpnames.title.TitleRegistry;
import net.minecraft.component.type.ProfileComponent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.ObjectTextContent;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.object.PlayerTextObjectContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import de.ottoextra.chat.ChatMessagePipeline;
import de.ottoextra.rpnames.model.RpIdentityText;
import net.minecraft.network.message.MessageSignatureData;
import java.util.ArrayList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lernen aus RP-Sprechnachrichten im realen Serverformat: Kopf-Komponente mit
 * Account, sichtbarer Titel + RP-Name, Hover ohne Account im ersten Wort.
 */
class RpNamesChatHardeningTest {
    private static final String ACCOUNT = "Yuyine";
    private static final String OTHER = "Mallory";

    private final Map<Field, Object> saved = new LinkedHashMap<>();
    private LocalRpIdentityStore store;
    private final List<String> uploads = new ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        for (String name : List.of("store", "active", "config", "titles", "hoverParser", "rewriter",
                "cachedLocalAccount", "cachedLocalProfile", "observedUploader", "catalog")) {
            Field field = RpNamesServices.class.getDeclaredField(name);
            field.setAccessible(true);
            saved.put(field, field.get(null));
        }
        var constructor = LocalRpIdentityStore.class.getDeclaredConstructor(boolean.class);
        constructor.setAccessible(true);
        store = constructor.newInstance(false);
        TitleRegistry titles = new TitleRegistry();
        OttoExtraConfig.RpNames config = new OttoExtraConfig.RpNames();
        config.enabled = true;
        config.proactiveMeet = false;
        set("store", store);
        set("titles", titles);
        set("hoverParser", new HoverIdentityParser(titles));
        set("rewriter", new ChatNameRewriter(store, titles));
        set("config", config);
        set("active", true);
        RpNamesServices.ObservedUploader recorder =
                (account, uuid, rpName) -> uploads.add(account + "=" + rpName);
        set("observedUploader", recorder);
        store.ensureSeen(ACCOUNT, null, RpNameSource.SEEN_ONLINE);
    }

    @AfterEach
    void tearDown() throws Exception {
        for (var entry : saved.entrySet()) {
            entry.getKey().set(null, entry.getValue());
        }
        store.shutdown();
    }

    private static void set(String name, Object value) throws Exception {
        Field field = RpNamesServices.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }

    private static Text head(String account) {
        return MutableText.of(new ObjectTextContent(new PlayerTextObjectContents(
                ProfileComponent.ofDynamic(account), true)));
    }

    private static Text sprechen(String zone) {
        return Text.translatable("%s", Text.literal("[Sprechen] ").append(head(ACCOUNT))
                .append(Text.literal(" " + zone + ": ")).append(Text.literal("Guten Abend.")));
    }

    private LocalRpProfile profile() {
        return store.findByName(ACCOUNT).orElseThrow();
    }

    private void assertNothingLearnedOrUploaded() {
        assertFalse(profile().hasRpName(), "rpName: " + profile().rpName);
        assertEquals(KnowledgeState.SEEN, profile().knowledgeState);
        assertTrue(uploads.isEmpty(), uploads.toString());
    }

    @Test
    void visibleCatalogTitleIsNotPartOfTheObservedRpName(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        var catalog = new de.ottoextra.rpnames.title.TitleCatalogStore();
        var file = dir.resolve("catalog.json");
        try (var bundled = getClass().getResourceAsStream("/assets/ottoextra/rpnames/title-catalog-default.json")) {
            java.nio.file.Files.copy(bundled, file);
        }
        var load = catalog.getClass().getDeclaredMethod("reloadAfterRestore", java.nio.file.Path.class);
        load.setAccessible(true);
        load.invoke(catalog, file);
        set("catalog", catalog);
        RpNamesServices.processChatMessage(sprechen("Prior Olaf Tost"));
        assertEquals("Olaf Tost", profile().rpName);
        assertEquals("Prior", profile().title);
        assertEquals(List.of(ACCOUNT + "=Olaf Tost"), uploads);
        RpNamesServices.processChatMessage(sprechen("Pilger " + ACCOUNT));
        assertEquals(1, uploads.size());
    }

    @Test
    void structuredHeadLearnsAndUploads() {
        RpNamesServices.processChatMessage(sprechen("Nerea Valeri"));
        assertEquals("Nerea Valeri", profile().rpName);
        assertEquals(RpNameSource.LEARNED_FROM_CHAT, profile().source);
        assertEquals(List.of(ACCOUNT + "=Nerea Valeri"), uploads);
    }

    @Test
    void plainTextHeadTokenNeverLearnsOrUploads() {
        RpNamesServices.processChatMessage(Text.literal("[Sprechen] [" + ACCOUNT + " head] Nerea Valeri: Hallo"));
        assertNothingLearnedOrUploaded();
    }

    @Test
    void storedNameMatchWithoutHeadNeverLearnsOrUploads() {
        profile().rpName = "Nerea Valeri";
        profile().knowledgeState = KnowledgeState.API_IMPORTED;
        profile().source = RpNameSource.API_IMPORTED;
        RpNamesServices.processChatMessage(Text.literal("[Sprechen] Nerea Valeri: Hallo"));
        RpNamesServices.processChatMessage(Text.literal("[Sprechen] Dame Nerea Valeri: Hallo"));
        assertEquals(KnowledgeState.API_IMPORTED, profile().knowledgeState);
        assertEquals(RpNameSource.API_IMPORTED, profile().source);
        assertTrue(uploads.isEmpty(), uploads.toString());
    }

    private static Text hilfe(String hoverAccount, boolean withHead) {
        Style hover = Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(Text.literal("Schreiberin " + hoverAccount)));
        MutableText line = Text.literal("[Hilfe] ");
        if (withHead) {
            line.append(head(ACCOUNT));
        }
        return line.append(Text.literal(" ")).append(Text.literal("Schreiberin Nerea Valeri").setStyle(hover))
                .append(Text.literal(": Wo ist die Bank?"));
    }

    @Test
    void hilfeHoverLearnsOnlyWhenAccountMatchesStructuredHead() {
        RpNamesServices.processChatMessage(hilfe(OTHER, true));
        assertTrue(store.findByName(OTHER).isEmpty(), "foreign hover account must not create a profile");
        assertNotEquals(RpNameSource.LEARNED_FROM_HOVER, profile().source,
                "foreign hover must not be learned");
        assertTrue(store.findByName("Schreiberin").isEmpty());
    }

    @Test
    void hoverWithoutStructuredHeadLearnsNothing() {
        RpNamesServices.processChatMessage(hilfe(ACCOUNT, false));
        RpNamesServices.processChatMessage(hilfe(OTHER, false));
        assertTrue(store.findByName(OTHER).isEmpty());
        assertNothingLearnedOrUploaded();
    }

    @Test
    void learnableIdentitiesHaveNoFirstHoverFallback() {
        var a = new HoverIdentityParser.ParsedIdentity(ACCOUNT, "Eins", null, null);
        var b = new HoverIdentityParser.ParsedIdentity(ACCOUNT, "Zwei", null, null);
        var foreign = new HoverIdentityParser.ParsedIdentity(OTHER, "Drei", null, null);
        assertTrue(RpNamesServices.learnableIdentities(List.of(a, b, foreign), null).isEmpty());
        assertEquals(List.of(a, b), RpNamesServices.learnableIdentities(List.of(a, b, foreign), ACCOUNT));
        assertEquals(List.of(a, b), RpNamesServices.learnableIdentities(List.of(a, b, foreign), "yUYINE"));
    }

    @Test
    void ambiguousSpeakerZoneSkipsLearningAndUpload() {
        assertTrue(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea:Valeri: Hallo"));
        assertTrue(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea [Valeri: Hallo"));
        assertTrue(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea] Valeri: Hallo"));
        assertTrue(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea:: Hallo"));
        assertTrue(RpNamesServices.speakerZoneAmbiguous("[Sprechen] kein Trenner"));
        assertFalse(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea Valeri: Hallo: Welt"));
        assertFalse(RpNamesServices.speakerZoneAmbiguous("[Sprechen] Nerea [Valeri] Valeri: Hallo"));

        RpNamesServices.processChatMessage(sprechen("Nerea:Valeri"));
        RpNamesServices.processChatMessage(sprechen("Nerea [Valeri"));
        assertNothingLearnedOrUploaded();
    }

    @Test
    void controlCharactersAndFormatCodesNeverReachStoreOrUpload() {
        String dirty = "\u00a7cNerea\u0007 Va\nleri " + "x".repeat(200);
        RpNamesServices.processChatMessage(sprechen(dirty));
        String stored = profile().rpName;
        assertFalse(stored == null || stored.isBlank());
        assertTrue(stored.codePointCount(0, stored.length()) <= RpIdentityText.MAX_CODE_POINTS, stored);
        assertFalse(stored.contains("\u00a7") || stored.contains("\n") || stored.contains("\u0007"), stored);
        assertEquals(1, uploads.size());
        assertFalse(uploads.get(0).contains("\u00a7") || uploads.get(0).contains("\n"), uploads.get(0));
    }

    @Test
    void sanitizeStripsAndCaps() {
        assertEquals("Nerea Valeri", RpIdentityText.sanitize("  \u00a7aNerea\r\n\tValeri\u0000 "));
        assertEquals("", RpIdentityText.sanitize("\u00a7"));
        assertEquals(null, RpIdentityText.sanitize(null));
        assertEquals(null, RpIdentityText.sanitizeOrNull(" \n "));
        assertEquals(64, RpIdentityText.sanitize("y".repeat(500)).length());
    }

    @Test
    void storeSanitisesLearnedValues() {
        store.learnIdentity(ACCOUNT, "\u00a7cEvil\nName", "Ti\u0000tel", null, RpNameSource.LEARNED_FROM_CHAT);
        assertEquals("Evil Name", profile().rpName);
        assertEquals("Ti tel", profile().title);
    }

    @Test
    void identityResolverSanitisesStoredValues() {
        profile().rpName = "\u00a7cNerea\nValeri";
        profile().title = "Dame\u0007";
        var resolver = new de.ottoextra.letter.placeholder.OttoExtraRpIdentityResolver();
        assertEquals("Nerea Valeri", resolver.rpName(ACCOUNT).orElseThrow());
        assertEquals("Dame", resolver.title(ACCOUNT).orElseThrow());
    }

    @Test
    void oneIncomingLineLearnsOnce() {
        MessageSignatureData signature = new MessageSignatureData(new byte[256]);
        Text line = sprechen("Nerea Valeri");

        boolean deferred = ChatMessagePipeline.deferIncoming(line, signature, null, () -> { });
        assertFalse(deferred);
        ChatMessagePipeline.formatIncoming(line, signature, null);

        assertEquals(KnowledgeState.HEARD_NAME, profile().knowledgeState,
                "a single observation must not promote to KNOWN");
        assertEquals(1, uploads.size(), uploads.toString());

        // A genuinely repeated message is a second observation.
        Text again = sprechen("Nerea Valeri");
        ChatMessagePipeline.deferIncoming(again, signature, null, () -> { });
        ChatMessagePipeline.formatIncoming(again, signature, null);
        assertEquals(KnowledgeState.KNOWN, profile().knowledgeState);
    }
}
