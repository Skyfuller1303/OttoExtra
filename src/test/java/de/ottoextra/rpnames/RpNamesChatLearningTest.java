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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lernen aus RP-Sprechnachrichten im realen Serverformat: Kopf-Komponente mit
 * Account, sichtbarer Titel + RP-Name, Hover ohne Account im ersten Wort.
 */
class RpNamesChatLearningTest {
    private static final String ACCOUNT = "Yuyine";

    private final Map<Field, Object> saved = new LinkedHashMap<>();
    private LocalRpIdentityStore store;
    private OttoExtraConfig.RpNames config;

    @BeforeEach
    void setUp() throws Exception {
        for (String name : List.of("store", "active", "config", "titles", "hoverParser", "rewriter",
                "cachedLocalAccount", "cachedLocalProfile")) {
            Field field = RpNamesServices.class.getDeclaredField(name);
            field.setAccessible(true);
            saved.put(field, field.get(null));
        }
        var constructor = LocalRpIdentityStore.class.getDeclaredConstructor(boolean.class);
        constructor.setAccessible(true);
        store = constructor.newInstance(false);
        TitleRegistry titles = new TitleRegistry();
        config = new OttoExtraConfig.RpNames();
        config.enabled = true;
        config.proactiveMeet = false;
        set("store", store);
        set("titles", titles);
        set("hoverParser", new HoverIdentityParser(titles));
        set("rewriter", new ChatNameRewriter(store, titles));
        set("config", config);
        set("active", true);

        LocalRpProfile nerea = new LocalRpProfile();
        nerea.accountName = ACCOUNT;
        nerea.rpName = "Nerea Valeri";
        nerea.apiRpName = "Nerea Valeri";
        nerea.title = "Schreiberin";
        nerea.knowledgeState = KnowledgeState.API_IMPORTED;
        nerea.source = RpNameSource.API_IMPORTED;
        store.insert(nerea);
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

    private static Text sprechen(HoverEvent hover) {
        Text head = MutableText.of(new ObjectTextContent(new PlayerTextObjectContents(
                ProfileComponent.ofDynamic(ACCOUNT), true)));
        Style nameStyle = Style.EMPTY.withColor(0xD6B16E).withInsertion(ACCOUNT);
        if (hover != null) {
            nameStyle = nameStyle.withHoverEvent(hover);
        }
        return Text.translatable("%s", Text.literal("[Sprechen] ").append(head)
                .append(Text.literal(" Schreiberin Nerea Valeri: ").setStyle(nameStyle))
                .append(Text.literal("Guten Abend.")));
    }

    private LocalRpProfile nerea() {
        return store.findByName(ACCOUNT).orElseThrow();
    }

    @Test
    void speechWithoutAccountInHoverLearnsSpeakerFromHeadComponent() {
        RpNamesServices.processChatMessage(sprechen(new HoverEvent.ShowText(Text.literal("Spielerprofil"))));

        assertEquals(KnowledgeState.HEARD_NAME, nerea().knowledgeState);
        assertEquals("Nerea Valeri", nerea().rpName);
        assertTrue(store.findByName("Spielerprofil").isEmpty(),
                "Hovertext must not become a fake account");

        RpNamesServices.processChatMessage(sprechen(new HoverEvent.ShowText(Text.literal("Spielerprofil"))));
        assertEquals(KnowledgeState.KNOWN, nerea().knowledgeState);
        assertTrue(RpNamesServices.isKnownForNametag(nerea(), false));
    }

    @Test
    void speechWithoutHoverLearnsSpeakerFromHeadComponent() {
        RpNamesServices.processChatMessage(sprechen(null));

        assertEquals(KnowledgeState.HEARD_NAME, nerea().knowledgeState);
        assertEquals("Nerea Valeri", nerea().rpName);
    }

    @Test
    void speechWithAccountHoverStillLearnsFromHover() {
        RpNamesServices.processChatMessage(sprechen(
                new HoverEvent.ShowText(Text.literal("Schreiberin " + ACCOUNT))));

        assertEquals(KnowledgeState.HEARD_NAME, nerea().knowledgeState);
        assertEquals(RpNameSource.LEARNED_FROM_HOVER, nerea().source);
        assertEquals("Nerea Valeri", nerea().rpName);
    }

    @Test
    void oocAndMeetModeDoNotLearn() {
        config.proactiveMeet = true;
        RpNamesServices.processChatMessage(sprechen(null));
        assertEquals(KnowledgeState.API_IMPORTED, nerea().knowledgeState);
        config.proactiveMeet = false;

        Text head = MutableText.of(new ObjectTextContent(new PlayerTextObjectContents(
                ProfileComponent.ofDynamic(ACCOUNT), true)));
        RpNamesServices.processChatMessage(Text.literal("[OOC] ").append(head)
                .append(Text.literal(" Schreiberin Nerea Valeri: hallo")));
        assertEquals(KnowledgeState.API_IMPORTED, nerea().knowledgeState);
        assertFalse(RpNamesServices.isKnownForNametag(nerea(), false));
    }
}
