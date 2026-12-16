# Sperren im Personenbuch

**Speichern** und **Ja, kenne ich** übernehmen den eingetragenen Titel.
Beide Schaltflächen lassen die Sperrhäkchen so, wie du sie gesetzt hast.
Das gilt auch beim Speichern durch Schließen des Personenbuchs.

- **Titel fest** schützt nur den Titel. Du kannst damit auch einen leeren Titel festlegen.
- **Gesperrt** schützt das ganze Profil einschließlich RP-Name und Titel.
  Die Mod erfasst weiterhin API-Metadaten wie den zuletzt gemeldeten Stand.
- Sind beide Häkchen aus, kann die Mod den Titel aus Chat, Spielerliste,
  Servermenü und API aktualisieren. Persönliche Namen, Farben und Notizen bleiben erhalten.

## Einmalige Umstellung in Alpha 03

Ältere Versionen haben **Titel fest** teilweise beim Bearbeiten selbst gesetzt.
In den alten Daten lässt sich das von einem absichtlich gesetzten Häkchen
nicht unterscheiden. Beim Umstieg auf das Dateiformat 2 entfernt die Mod
deshalb einmalig alle separaten Titelsperren. **Gesperrt** bleibt wirksam.
Der Titeltext bleibt sichtbar, bis ein neuer Titel gemeldet wird.

Enthält die alte Datei separate Titelsperren, legt die Mod vor dem Überschreiben
eine Kopie von `known-players.json` im Sicherungsordner des Personenbuchs ab.
Der Ordner trägt einen Zeitstempel und die Endung `-titelsperren`.
Die Umstellung gilt auch für wiederhergestellte Dateien im alten Format.
Neu gesetzte Sperren bleiben bei späteren Starts erhalten.
