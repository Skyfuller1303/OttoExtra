# Heimsuchung

**Leitmotiv:** Etwas Unsichtbares folgt der Person.

## Umgesetzte Varianten

1. Der Geist lehnt sich über eine Schulter und zieht sich zurück.
2. Er gleitet mit einem Schweif aus Funken von einer Seite zur anderen.
3. Ein Augenpaar erscheint, der Geist formt sich und löst sich in Lichtpunkte auf.

Mit `/ottoextra leiden test Heimsuchung` durchläuft die Vorschau alle drei
Varianten. Eine angehängte Zahl von 1 bis 3 wiederholt die gewählte Variante.
Im normalen Spiel erscheint der Geist nach 6–14 Sekunden für 3,2 Sekunden.
Zwischen zwei Auftritten verschwindet er vollständig für jeweils 12–25 Sekunden.
Bei deaktivierten Bewegungseffekten bleibt der Geist ausgeblendet.
Mit `/ottoextra leiden test normal Heimsuchung` lässt sich das im Spieltempo prüfen.

Die folgenden Abschnitte halten die ursprünglichen Ideen fest.

## Dauer-Effekt (dezent)
- Gelegentlich `SOUL` oder `SCULK_SOUL` Partikel, die hinter der Schulter
  aufsteigen und langsam verblassen (1 alle 3–5 s).
- Leichter dunkler Dunst (`DustParticleEffect` dunkelviolett, Größe 0.6) um
  die Füße.

## Akzent-Animation (alle 15–25 s)
- „Über die Schulter blicken“: Kopf dreht kurz 20° zur Seite und zurück (0,6 s).
- Gleichzeitig ein Wisp (`SOUL_FIRE_FLAME`, klein) kreist einmal um den Kopf.

## Variante „Deutlich“
- Schemenhafter Schatten 1 Block hinter dem Spieler (halbtransparente,
  verzerrte Silhouette, folgt mit Verzögerung).
- Sehr leises Flüstern (Sound optional, standardmäßig aus).

## Aufwand: mittel (Schatten-Silhouette hoch)
