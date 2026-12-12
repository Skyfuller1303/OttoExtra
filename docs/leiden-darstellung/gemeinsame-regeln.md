# Gemeinsame Regeln für alle Leiden-Effekte

## Datenquelle und Datenschutz
- Nur Leiden anzeigen, die der Spieler über „Zustände teilen“ freigegeben hat
  (`Conditions.has(uuid, …)`). Nie aus Vermutungen ableiten.
- Eigene Leiden: separat schaltbar (Selbstansicht in 3rd Person, optional im HUD).
- Rein clientseitig: Andere ohne OttoExtra sehen nichts; kein Serververkehr.

## Dosierung
- **Dezent als Standard.** RP-Server: Effekte sollen Szenen unterstützen, nicht
  überdecken. Richtwert: ≤ 1 Partikel/Sekunde im Ruhezustand je Leid,
  kurze „Akzente“ (Burst von 3–6) alle 8–20 s mit Zufallsjitter.
- Stärke 3-stufig: *Aus / Dezent / Deutlich*.
- Keine Effekte im Kampfmodus (`combat-mode-hud`) und bei Unsichtbarkeit.
- Entfernung: volle Effekte bis ~16 Blöcke, darüber nur Symbol, ab ~32 nichts.

## Mehrere Leiden gleichzeitig
- Max. **2 aktive Partikeleffekte** pro Spieler; Rest nur als Symbol.
- Priorität (schwer → leicht): Wundbrand, Pocken, Verwundet, Heimsuchung,
  Unterkühlung, Magenleiden, Trunken, Prellung, Übermüdet, Trinksucht,
  Lausbefall, Verdreckt, Spielsucht.
- Akzent-Animationen wechseln sich ab, nie gleichzeitig.

## Animationen am Modell
- Nur kleine, additive Offsets (Kopfneigung, Armzittern, Schwanken ≤ 3°).
- Nie Laufanimation/Hitbox/Kamera anderer verändern. Eigene Kamera nur
  optional (z. B. Trunken-Wanken) und standardmäßig aus.
- Barrierefreiheit: Option „Keine Bewegungseffekte“, Flackern < 3 Hz.

## Einstellungen (Vorschlag)
- `conditions.effects.enabled` (an)
- `conditions.effects.strength` (Dezent)
- `conditions.effects.self` (aus)
- `conditions.effects.modelAnimations` (an)
- `conditions.effects.maxDistance` (16)
- Pro Leid ein/aus in einer aufklappbaren Liste.
