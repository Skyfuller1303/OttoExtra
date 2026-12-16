# Leiden am eigenen Charakter testen

Eine lokale Welt oder einen Server betreten. Mit F5 zur Vorderansicht wechseln,
eine Hand freihalten und nach dem Befehl für zwei Sekunden stehen bleiben.
Die Vorschau funktioniert auch bei deaktivierter Selbstansicht. Sie ist nur
auf dem eigenen Client sichtbar und ändert weder Inventar noch gespeicherte
oder geteilte Zustände. Ein neuer Test ersetzt die vorige Auswahl.

```text
/ottoextra leiden test
/ottoextra leiden test normal Verwundet Magenleiden Heimsuchung
/ottoextra leiden test normal Lausbefall Pocken 2
/ottoextra leiden test Verdreckt 2
/ottoextra leiden test Spielsucht 3
/ottoextra leiden test Verwundet Unterkuehlung
/ottoextra leiden test Verwundet Wundbrand
/ottoextra leiden test Spielsucht Trinksucht
/ottoextra leiden test Heimsuchung
/ottoextra leiden test Muede
/ottoextra leiden test Heimsuchung 3
/ottoextra leiden test Müde 2
/ottoextra leiden test Heimsuchung Müde
/ottoextra leiden test aus
```

Ohne Namen zeigt der Befehl alle verfügbaren Leiden und die aktive Auswahl.
Tab vervollständigt einzelne Namen. Umlaute und die Schreibweisen
`Unterkuehlung` und `Uebermuedet` funktionieren. Ein unbekannter Name lässt die
bisherige Vorschau bestehen. Beim Verlassen der Welt endet der Test.
`/ottoextra leiden check` liest weiterhin die echten Zustände auf Ottonien.

## Wechselnde Varianten

Alle 13 Leiden haben je drei Varianten. Ohne Nummer wechseln die Gesten
automatisch. Eine Zahl am Ende des Testbefehls wiederholt die gewählte Variante.
Bei einer Kombination gilt die Zahl für alle genannten Leiden. Derselbe Befehl
startet die Vorschau erneut. Auch `Müde` und `Muede` stehen für Übermüdet.

| Leid | 1 | 2 | 3 |
| --- | --- | --- | --- |
| Heimsuchung | Der Geist schaut über eine Schulter. | Er schwebt mit einem Funkenschweif zur anderen Seite. | Augen erscheinen, der Geist formt sich und zerfällt in Lichtpunkte. |
| Übermüdet | Einnicken mit „z Z z“ | Gähnen mit einem großen „Z“ | Sekundenschlaf mit zwei Schlafzeichen und Hochschrecken |
| Verdreckt | Erde von der Kleidung klopfen | Grobe Erde, eine Fliege verscheuchen | Staubige Stiefel betrachten, trockene Erde fällt ab |
| Verwundet | Den verbundenen Arm schützen | Lose Leinenlasche, tief durchatmen | Breiter Verband, den Arm schonen |
| Wundbrand | Schmerzkrampf | Fieberschauer und Dunst | Eine Schulter sinkt, eine Fliege kreist am Verband. |
| Pocken | Fieberzittern | Zweimal husten | Schweiß von der Stirn wischen |
| Prellung | Linken Arm schonen | Unterarm vorsichtig anheben | Zusammenzucken und den Arm kurz anziehen |
| Unterkühlung | Arme anziehen | Bibbern mit fallenden Eiskristallen | In die Hände hauchen, dichterer Atem |
| Lausbefall | Am Kopf kratzen | Läuse abschütteln | Seitlich durchs Haar streichen |
| Magenleiden | Eine Hand vor den Bauch legen | Zweimal würgen | Mit Schweißtropfen nach vorn krümmen |
| Trunken | Schwanken | Schluckauf und Bläschen | Seitlich kippen, Bierbecher an der Hüfte |
| Trinksucht | Zur Flasche am Gürtel greifen | Zitternde Hand und leerer Becher | Die Flasche anheben |
| Spielsucht | Würfel in der Hand drehen | Einen Groschen hochwerfen | Goldenen Söldnerwürfel zweimal schütteln |

## Dauerhafte Merkmale und Pausen

Verbände, blaue Flecken, Pocken, Läuse, Erde und Raureif sind sofort sichtbar.
Diese Merkmale bleiben zwischen den Animationen erhalten. Auch bei deaktivierten
Bewegungen sind sie sichtbar, soweit Skin und Rüstung die Körperstelle freilassen.
Wundbrand ersetzt den hellen Verband. Trunken unterdrückt Trinksucht.

Mit `/ottoextra leiden test normal Verwundet Magenleiden Heimsuchung` lässt sich
der Ablauf im normalen Spieltempo lokal prüfen. Der Verband erscheint sofort.
Beim Stehen wechseln sich die Gesten der Verletzung und des Magenleidens ab.
Der Geist hat seinen eigenen Zeitplan und kann auch beim Laufen erscheinen.

| Effekt | Erster Auftritt | Dauer | Pause bis zum nächsten Auftritt |
| --- | --- | --- | --- |
| Gesten im Stand | nach 4–9 Sekunden | 2 Sekunden | 8–18 Sekunden |
| Geist | nach 6–14 Sekunden | 3,2 Sekunden | 12–25 Sekunden |

Die Pausen werden nach jedem Auftritt neu ausgelost. Die Gesten teilen sich
ein Zeitfenster pro Figur. In den Pausen verschwinden auch Flasche, Becher,
Würfel, Groschen, Fliegen, Atemwolken und Schlafzeichen. Der Geist verschwindet
vollständig. Ohne Bewegungseffekte gibt es weder Gesten noch Geist.
Bei einer Prellung kann die Figur direkt nach der Landung kurz zusammenzucken.
Bei einer Wunde reagiert sie kurz auf das Sprintende.

Ohne `normal` startet die schnelle Vorschau. Die Gesten beginnen im Stand
alle 3,8 Sekunden, der Geist alle 4,5 Sekunden. Die optionale Variantennummer
funktioniert in beiden Modi.

## Unterbrechungen prüfen

1. Mit `/ottoextra leiden test Magenleiden Spielsucht` beide Gesten aktivieren.
   Während der ersten Geste kurz loslaufen und wieder stehen bleiben. Danach
   folgt bei freier Hand die Würfelgeste. Die Reihenfolge bleibt auch nach
   dem Benutzen eines Gegenstands erhalten.
2. Mit `/ottoextra leiden test Verwundet Pocken Lausbefall` einen Block abbauen.
   Die Merkmale bleiben sichtbar. Auf Ottonien lösen Schaden und Angriffe
   auf lebende Ziele weiterhin die Kampfpause aus.
3. Mit `/ottoextra leiden test aus` die lokale Vorschau beenden. Ist die
   Selbstansicht eingeschaltet, erscheinen wieder die echten Leiden der Figur.

## Skins und Ressourcenpaket

Die Effekte folgen den Modellteilen normaler und schmaler Spielerskins.
Ein Helm verdeckt die Pocken am Kopf. Hände mit echten Gegenständen bleiben
frei von zusätzlichen Requisiten. Die Mod verändert den Skin und das Inventar
nicht. Die Testbefehle starten auch ohne installiertes Ottonien-Paket.

Die Erde an den Stiefeln und die aufgewirbelten Erdkrümel verwenden die
Blocktexturen des aktiven Ressourcenpakets. Die drei Varianten beziehen sich auf
[Erde](https://github.com/Ottonien/ottonien-reformed/blob/main/assets/minecraft/textures/block/dirt.png),
[grobe Erde](https://github.com/Ottonien/ottonien-reformed/blob/main/assets/minecraft/textures/block/coarse_dirt.png)
und [Trampelpfad](https://github.com/Ottonien/ottonien-reformed/blob/main/assets/minecraft/textures/block/dirt_path_top.png).
Die Farben der eigenen Verbandsmuster orientieren sich an den leichten,
schweren und improvisierten Verbänden des Pakets.

Die [Itemmodelle des Ottonien-Pakets](https://github.com/Ottonien/ottonien-reformed/tree/main/assets/ottonien/items/item)
werden über `ottonien:item/` aufgelöst. Verwendet werden `flasche`, `becher`,
`becher_mit_bier`, `wuerfel`, `groschen` und `goldener_soeldnerwuerfel`.
Ohne das Paket erscheinen stattdessen Glasflasche, Goldklumpen und der
mitgelieferte Würfel. Nach einem Paketwechsel mit F3+T erneut prüfen.

## Einstellungen und Grenzen

Unter **Allgemein** im Abschnitt für Zustände lassen sich die Darstellung,
die eigene Außenansicht und Bewegungen separat schalten. Standardmäßig sind
Darstellung und Bewegungen aktiv, die eigene Ansicht ist aus. Ohne Bewegungen
entfallen rein gestische Symptome. Die Vorschau respektiert diese Einstellung.

Im normalen Spiel erscheinen die Effekte anderer nur bei aktivierter Anzeige
fremder Zustände, erlaubten Online-Diensten und bereits geteilten Leiden.
Die Darstellung löst keine zusätzliche Abfrage aus. Sie endet nach 16 Blöcken,
bei Unsichtbarkeit, im Zuschauermodus der betroffenen Figur und während der
Kampfsperre. Die Vorschau nutzt kürzere Pausen zwischen Gesten. Bei mehreren
Leiden wechseln sich die Gesten im Stand ab.
