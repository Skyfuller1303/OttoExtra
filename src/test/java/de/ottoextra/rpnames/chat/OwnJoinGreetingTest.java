package de.ottoextra.rpnames.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OwnJoinGreetingTest {

    @Test
    void recognizesOnlyTheExactServerGreeting() {
        assertEquals("Matthias", OwnJoinGreeting.extractRpName("Sei gegrüßt, Matthias!"));
        assertEquals("Matthias", OwnJoinGreeting.extractRpName(
                "Sei gegrüßt, Matthias!\nFür den heutigen Tag sind folgende Ereignisse verzeichnet:"));
        assertEquals("Éléonore von Auen", OwnJoinGreeting.extractRpName(
                "Sei gegrüßt, Éléonore von Auen!"));
        assertNull(OwnJoinGreeting.extractRpName("[Sprechen] Matthias: Sei gegrüßt, Olaf!"));
        assertNull(OwnJoinGreeting.extractRpName("Sei gegrüßt, Matthias! willkommen"));
        assertNull(OwnJoinGreeting.extractRpName(
                "Sei gegrüßt, Matthias!\n[Sprechen] Olaf: Grüße!"));
        assertNull(OwnJoinGreeting.extractRpName("Sei gegrüßt, !"));
    }
}
