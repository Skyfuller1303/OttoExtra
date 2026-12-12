# Technische Umsetzungswege (Fabric 1.21.11, Client)

## Implementierter Stand

- `AilmentPreview` hält nur die lokale Auswahl für `/ottoextra leiden test`.
  Die Freigabe und das HUD verwenden weiterhin ausschließlich `Conditions`.
- `AilmentEffects` liest pro Tick die bereits verfügbaren Zustände im Umkreis
  von 16 Blöcken. `AilmentPlan` regelt Konflikte, Gesten und Reaktionen auf
  Anhalten, Landen und Sprintende. Für die Standgesten und den Geist wird
  die nächste Pause separat ausgelost. Die schnelle Vorschau verwendet feste
  Intervalle. Der Zusatz `normal` schaltet lokal auf die Spielintervalle um.
  Beim Verlassen der Welt wird die Auswahl gelöscht.
- `PlayerEntityRendererMixin` übergibt die Daten mit einem Fabric-`RenderStateDataKey`.
  `PlayerAilmentPoseMixin` ergänzt die Pose am Ende von `PlayerEntityModel.setAngles`.
- `AilmentPoses` wählt pro Leid eine der drei Gesten. `AilmentFeature`
  zeichnet die zusätzlichen Modellteile aus `textures/entity/leiden.png`.
  `AilmentDirt` bezieht die Texturen für Stiefel und Staub direkt aus
  `minecraft:textures/block/` des aktiven Ressourcenpakets. Die drei
  Texturen sind `dirt.png`, `coarse_dirt.png` und `dirt_path_top.png`.
  Für Atem, Staub und Läuse werden kleine,
  an die Figur gebundene Würfel gezeichnet. Dadurch bleiben nach dem
  Ausblenden der Figur keine Partikel in der Welt zurück.
- Nur während der passenden Geste werden Requisiten aus temporären ItemStacks mit `ITEM_MODEL` über
  `ItemModelManager` aufgelöst. Die Pack-Modelle und Ersatzmodelle sind in der
  [Testanleitung](testen.md) aufgeführt.

## Ursprüngliche Optionen

| Baustein | Weg | Eignung |
| --- | --- | --- |
| Partikel | `ClientWorld.addParticleClient(...)` im `ClientTickEvents.END_WORLD_TICK`, Position aus `AbstractClientPlayerEntity` (Kopf/Brust/Füße) | Hauptweg, billig |
| Farbiger Staub | `DustParticleEffect(color, scale)` | Flecken, Tropfen, Dunst |
| Eigene Partikel | `FabricParticleTypes.simple()` + Sprite in `assets/ottoextra/particles` | Würfel, Läuse, Zzz, Münzen |
| Modell-Offsets | Mixin/Hook in `PlayerEntityModel#setAngles` bzw. `PlayerEntityRenderState` | Zittern, Schwanken, Gähnen |
| Overlays am Skin | `FeatureRenderer` (wie Rüstungsschicht) mit halbtransparenter Textur | Pocken, Dreck, Prellung, Verband |
| Symbole schwebend | bestehender Nametag-Pfad (`ConditionsDisplay`) oder Billboard-Quad über dem Kopf | Fallback, Fernbereich |
| Selbstansicht | eigener Spieler nur in 3rd Person / optional Bildschirmrand-Vignette | Unterkühlung, Übermüdet |

Hinweise:
- Ein zentraler `AilmentEffectScheduler` je Spieler-UUID mit Zufalls-Phase,
  damit nicht alle Betroffenen synchron „pulsieren“.
- Sichtbarkeit prüfen: `player.isInvisible()`, Spectator, Entfernung, Sichtlinie
  optional.
- Partikelbudget global deckeln (z. B. 60/s für alle Leiden zusammen).
- Testbar machen: reine Logik (Auswahl, Priorität, Takt) ohne Welt prüfen,
  analog `AilmentNames`-Tests.
