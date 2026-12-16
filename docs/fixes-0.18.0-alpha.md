# Fixes 0.18.0-alpha (Branch `feat/player-menu-people-book`)

Stand: 2026-12-12. Alle Änderungen sind uncommitted im Arbeitsbaum. Basis ist `origin/fix/worldmap-api-banners`.

Dieses Dokument listet jeden Fehler mit Ursache und Lösung, die betroffenen Dateien und die Tests. Es ist die Grundlage für die Sicherheitsprüfung durch `security-fable` und `codex-astra`.

Nicht Teil dieser Änderungen sind die untracked Ailments-Dateien (`ailments/*`, `mixin/PlayerAilmentPoseMixin`, Assets, `AilmentPlanTest`, `AilmentPreviewTest`). Sie stammen aus einer anderen, unfertigen Arbeit.

---

## 1. Ressourcen-POIs lassen sich nicht abschalten

**Fehler:** Im Menü gab es keinen wirksamen Schalter für die Ressourcen-Funktion. Karten-POIs, HUD, Befehle und Tastenkürzel liefen immer.

**Ursache:** `resources.enabled` war nicht zentral geprüft.

**Lösung:**
- `ResourcesModule.available()` ist die zentrale Prüfung.
  - `mapResources()` gibt leer zurück, wenn die Funktion aus ist.
  - Die Overlay-Buttons sind dann ausgeblendet, und das HUD prüft `config.enabled`.
  - `onInteraction` bricht früh ab.
- Tastendrücke werden verworfen, solange die Funktion aus ist. So feuern sie nicht nachträglich, wenn sie wieder eingeschaltet wird.
- Befehle sind mit `.requires(source -> available())` registriert.

**Dateien:** `resources/ResourcesModule.java`, `ResourceMapOverlay.java`, `ResourceHud.java`

**Bekannte Restschwäche:** Die Tab-Vervollständigung bleibt bis zum Neuverbinden veraltet, weil Fabric den Befehlsbaum beim Empfang des CommandTree-Pakets einfriert. Die Ausführung wird live geprüft.

## 2. Oberfläche zeigt den Lehennamen statt des Gefolgenamens

**Fehler:** In der Oberfläche stand der Lehenname aus `RegionMessageService` statt des Gefolgenamens aus der API.

**Lösung:**
- `statisticsRegion` liest nicht mehr aus `RegionMessageService`.
- `ResourceTerritories.cleanFactionName` bevorzugt den vollen Namen aus dem Faction-Record der API.
- `ResourceEditScreen` bestimmt das Gefolge beim Öffnen neu aus der Zonenmitte (`ResourceTerritories.nameAt`).

**Dateien:** `ResourcesModule.java`, `ResourceTerritories.java`, `ResourceEditScreen.java`

**Zu klären:** Beim Speichern eines bestehenden Eintrags wird `territory` überschrieben. Hat die Zone seit dem Anlegen den Besitzer gewechselt, ändert sich der gespeicherte Name stillschweigend. Das ist so gewollt.

## 3. Ressourcen-POIs nicht im Menü löschbar

**Lösung:**
- `ResourceEditScreen` löscht mit zwei Klicks. Der erste Klick fragt „Wirklich löschen?“.
- `ResourceBookScreen` hat pro Zeile ein „×“, ebenfalls mit Bestätigung. Bei Einträgen ohne Schreibrecht erscheint ein Hinweis, dass der Eintrag nur lesbar ist.
- Gelöscht wird über Tombstones.

**Neue Lang-Keys:**
- `ottoextra.resources.edit.delete_sure`
- `ottoextra.resources.book.entry_delete_sure`
- `ottoextra.resources.book.entry_readonly`

**Tests:** `ResourcesModuleTest`, `ListMetaTest`

## 4. Rechtsklick auf Bienenstock zählt nicht

**Fehler:** Ein Rechtsklick auf `minecraft:bee_nest` oder `minecraft:beehive` löste den Ressourcen-Zähler nicht aus. Beim Ernten mit der Flasche öffnet sich kein GUI, und es gibt kein Item-Entity und oft keine Actionbar-Meldung.

**Lösung:**
- **Ohne Zone:** Ein Klick erzeugt ein APIARY-Ziel `block:<id>`. Das passiert nur, wenn der Klick tatsächlich ernten kann (`hiveHarvestable`):
  - Honigstand ≥ 5,
  - Flasche oder Schere in der Hand, die Vanilla benutzt (`harvestItem`),
  - kein Schleich-Klick mit Item.
- **Flaschen-Ernte:** zählt direkt als Erfolg, mit einer Dedup von 250 ms pro Block.
  - Sie läuft über `ResourcePickupTracker.directSuccess`.
  - Eine spätere Server-Actionbar für dieselbe Ernte wird dadurch angehängt und nicht doppelt gezählt.
- **Off-Hand:** wird nur geprüft, wenn die Haupthand weder Flasche noch Schere hält (wie in Vanilla).

**Dateien:** `ResourcesModule.java` (`trackStatisticsInteraction`, `trackBottleHarvest`, `harvestItem`, `hiveHarvestable`), `ResourcePickupTracker.java`

**Test:** `ResourcesModuleTest.recognizesBeeBlocksAndBottleHarvest`

**Restrisiko:**
- Die Zählung ist optimistisch. Lehnt der Server eine Ernte ab, kann sie nach Ablauf der 250 ms erneut zählen.
- Strenger wäre es, die Ernte erst zu bestätigen, wenn der Honigstand auf 0 fällt.

## 5. Tierregister: Umbenennen und Tier zu Hof hinzufügen geht nicht

**Fehler:** Im Tierregister ließ sich ein Tier nicht umbenennen und keinem Hof zuordnen.

**Ursache:**
- Ein Refresh und ein fehlgeschlagener Refresh haben die Datenbank-Records und die Hofrechte verworfen.
- `saveName` brauchte eine Beobachtung des Tiers in der Welt.

**Lösung:**
- `HorseRegistry` behält die Daten bei einem Refresh und nach einem Fehlschlag.
- `saveName` arbeitet direkt aus dem Record (`renamed(...)`).
- Neue Fehlergründe über `FarmProblem` und `farmsState()`.
- Neue Lang-Keys `ottoextra.horses.farms.problem.*`:
  - `no_connection`, `record_missing`, `records_loading`, `no_animal_right`,
  - `farms_loading`, `farms_failed`, `farm_not_found`, `no_farm_right`.

**Dateien:** `horses/HorseRegistry.java`, `horses/ui/BasicHorseRecordScreen.java`, `BasicHorseOverviewScreen.java`, Core-Lang de/en

**Tests:**
- neu: `HorseRegistryRecordEditTest`;
- `HorseFarmTest.failedRefreshKeepsEarlierFarmsAndReportsFailure` ersetzt den alten Test `failedRefreshDiscardsEarlierFarmPermissions`.

**Restrisiko:**
- Die Rechte `canEdit` und `canManage` aus dem letzten erfolgreichen Laden bleiben nach Fehlschlägen bis zum Verbindungsende nutzbar. Der Server prüft die Rechte trotzdem selbst.
- Jedes Öffnen eines Record-Screens startet einen Refresh neu.
- Die Serverrechte für Höfe sind nicht live geprüft.

## 6. Personenfarben aktualisieren sich nicht automatisch

**Lösung:**
- `SettingsRegistry` und `SettingsSession` stoßen beim Ändern ein Neuzeichnen der Chat-Historie an.
- `ChatHistoryRefresh` bündelt diese Anstöße über ein `AtomicBoolean PENDING`. Aufrufe aus anderen Threads, etwa vom API-Import, werden zusammengefasst.
- `RpNamesPeopleBookScreen` aktualisiert beim Speichern.
- `LocalRpIdentityStore`: Ein leerer `apiState` überschreibt keinen bekannten mehr.

**Test:** `LocalRpIdentityStoreTest.blankApiStateDoesNotOverwriteKnownApiState`

## 7. Adlige verlieren die Adelsfarbe (kein Code-Fehler)

**Befund:** Die Daten sind korrekt. Salentin von Löwenfels hat den Titel „Freiherr“ und den API-Status „Adliger“, die `titleGroup` ist „Gemein“. In der Config des Nutzers steht `nobilityColorForAllTitles` auf `false`.

**Lösung:** Die Einstellung aktivieren. Der Code bleibt unverändert.

## 8. Absturz beim Bearbeiten oder Löschen der Brief-Signatur

**Fehler:** Das Spiel stürzt jedes Mal ab, wenn die Signatur bearbeitet oder gelöscht wird. Der Fehler wurde von einem Spieler gemeldet.

**Ursache, Verdacht und nicht bewiesen:** Ein `§` gelangt in ein Vanilla-`TextFieldWidget`, oder ein `§` steht am Ende ohne folgendes Formatzeichen. Lokal gibt es keinen passenden Crash-Report.

**Lösung, defensiv:**
- `SignatureExpander.toFieldText` und `fromFieldText`:
  - `§x` wird zu `&x` umgewandelt und zurück;
  - ein echter Zeilenumbruch wird zu `\n` und zurück;
  - verbleibende `§` werden entfernt, und der Text wird getrimmt.
- Ein echtes `&` wird als `&&` maskiert. Sonst würde aus „R&D“ oder „&Co“ nach erneutem Bearbeiten ein Formatcode.
- `stripDanglingSection` entfernt ein `§` am Ende. `expand` ist sicher bei `null` und leerem Text.
- `LetterEditorScreen.saveSelectionAsSignature` begrenzt die Auswahl auf den gültigen Bereich und entfernt ein `§` am Ende.

**Gefundene konkrete Absturzursache:** Diese Ursache hat die Sicherheitsprüfung (`security-fable`, F6) gefunden.
- **Ort:** `LetterEditorScreen.suggestPrefix` wird bei jedem gerenderten Frame aufgerufen.
- **Bedingung:** Der Cursor steht zwischen den beiden Klammern von `{{`, also z. B. in der Signatur `{{name}}`, wenn man dort hinklickt oder mit den Pfeiltasten hingeht.
- **Fehler:** `lastIndexOf` liefert dann `end - 1`, und `substring(end + 1, end)` wirft eine `StringIndexOutOfBoundsException`.
- **Fix:** Bei `open + 2 > end` wird `null` zurückgegeben.
- **Status:** Der Fix ist aus dem Code abgeleitet. Weder Absturz noch Fix sind im Spiel nachgestellt.

**Dateien:** `letter/placeholder/SignatureExpander.java`, `config/settings/SettingsRegistry.java`, `letter/ui/LetterEditorScreen.java`, Core-Lang `ottoextra.set.letter.signature.tip`

**Test:** `SignatureExpanderTest`, inklusive `literalAmpersandBeforeCodeCharSurvivesRoundTrip`

**Restrisiko:**
- Ein im Feld getipptes einzelnes `&` vor einem Code-Zeichen wird absichtlich zum Formatcode.
- Ein gespeichertes wörtliches `\n` wird zum Zeilenumbruch. Das war schon vorher so.

## 9. Pferde werden beim Anschauen automatisch angeleint

**Fehler:** Die automatische Tierinfo-Abfrage klickt das Tier auf dem Server tatsächlich an. Seit Minecraft 1.21.6 passiert bei `Entity.interact` Folgendes:
- Ein Schleich-Klick auf ein Leashable bindet alle Leashables im Umkreis von ±16 Blöcken neu an, deren Halter der Spieler ist.
- Ein Klick auf ein Ziel, das am Spieler angeleint ist, löst die Leine.

**Lösung:**
- `AnimalInfoService.leashStateBlocksQuery` blockiert die Abfrage in zwei Fällen:
  - das Ziel ist angeleint;
  - ein Leashable in der Bounding-Box des Ziels, erweitert um 17 Blöcke, hat den Spieler als Halter.
- Die Prüfung läuft im Tick-Pfad (dort wird `focusedSince` zurückgesetzt) und am Anfang von `request()`.
- Die reine Logik steckt in `AnimalInfoRequestPlan.leashStateBlocksQuery(boolean, boolean)`.

**Test:** `AnimalInfoRequestPlanTest`

## 10. Chat-Lernen gehärtet (frühere Runde)

`RpNamesServices.trustedIdentities`: In RP-Sprechkanälen gilt nur noch die Hover-Identität des Sprechers aus der Kopf-Komponente.

**Nebenwirkung:** Im Text erwähnte andere Spieler verlieren ihre Hover-Identität.

---

## 11. Taste „Ressourcen-Nutzung bestätigen“ (R) kollidiert mit Hotbar-Slot

**Fehler:** Liegt Hotbar-Slot 5 auf R, meldet jeder Slotwechsel „Keine offene oder noch bestätigbare Ressourcen-Nutzung“. Zusätzlich beendet jeder Druck einen laufenden Minengang (`finishRun`).

**Ursache:** `confirm()` reagierte auf jeden Tastendruck, auch wenn nichts offen war.

**Lösung:** Teilt sich die Taste ihre Belegung mit einer anderen (`KeyBinding.equals` über `options.allKeys`), wirkt sie nur noch, wenn eine bestätigbare Nutzung offen ist. Dann gibt es keine Meldung und kein Rundenende. Die Taste ist weiterhin unter Optionen → Steuerung → Tastenbelegung → Sonstiges umbelegbar. Der Standard bleibt R.

**Dateien:** `resources/ResourcesModule.java` (`confirm`, `sharesBinding`, `hasConfirmablePending`)

**Restrisiko:** Bei einem Konflikt bestätigt R eine offene Nutzung und wechselt zugleich den Hotbar-Slot.

## 12. „Kennenlernen“-Button im Server-Spielermenü

**Fehler:** Personen mussten im Personenbuch von Hand eingetragen werden. Ein alter, von Hand gesetzter Eintrag mit falschem Titel blieb bestehen, weil der automatische GUI-Import Nutzerwerte nicht überschreibt.

**Lösung:** Unter dem Personenbuch-Button neben dem Shift-Rechtsklick-Menü erscheint „Kennenlernen“. Der Button speichert Name, Titel und Stand aus dem Kopf-Item als manuellen Eintrag (`updateManual`) und ersetzt einen falschen älteren Eintrag. Er ist deaktiviert, solange der manuelle Eintrag schon mit dem Kopf übereinstimmt.

**Dateien:** `rpnames/ServerProfileHeadClick.java`, Sprachdateien `ottoextra.rpnames.player_menu.meet*`

**Restrisiko:** Der Button erscheint nur, wenn das Menü erkannt wird (siehe Abschnitt 14).

## 13. Klick auf „Unbekannt“ im Chat

**Fehler:** Der Klick auf „Unbekannt“ tat nur etwas, wenn „Proaktives Kennenlernen“ aktiv war.

**Lösung:** Der Unbekannt-Abschnitt trägt immer den Account (`ChatMeetLink.decorate`). Ein Linksklick öffnet den Kennenlernen-Dialog oder, wenn dieser aus ist, den Personenbuch-Eintrag. Shift+Klick auf bekannte Namen funktioniert wie bisher (Einstellung `openBookOnClick`).

**Dateien:** `mixin/ChatPlayerClickMixin.java`, `rpnames/chat/ChatNameRewriter.java`, Sprachschlüssel `ottoextra.meet.chat.hint`

## 14. Fremder Container wird als Spielermenü erkannt (Astra-Befund)

**Fehler:** Die Erkennung prüfte nur einen Spielerkopf in Slot 10 und ob der Menütitel dem RP-Namen entspricht. Ein beliebiger Container mit passendem Kopf konnte deshalb den automatischen Import (`importServerGui`, Zustand KNOWN) auslösen. Seit Abschnitt 12 konnte er auch über „Kennenlernen“ einen manuellen Eintrag schreiben.

**Lösung:** Ein `UseEntityCallback` merkt sich UUID, Accountnamen und Zeitpunkt des letzten Shift-Rechtsklicks auf einen Spieler.
- Ein Container zählt nur dann als Spielermenü, wenn er höchstens 5 s danach öffnet und das Profil des Kopfs in Slot 10 genau diesen Spieler zeigt. Verglichen wird die UUID. Hat der Kopf keine UUID (oder die Nil-UUID), entscheidet der Accountname.
- Der Klick wird beim Öffnen des Containers verbraucht, ein späterer Container kann ihn nicht erben.
- Das Ergebnis wird pro Screen-Instanz gespeichert, damit es nach dem Zurückkehren aus dem Personenbuch erhalten bleibt.
- Import, beide Buttons und der Kopfklick laufen alle über dieselbe Prüfung.
- Die Bedingung „Menütitel = RP-Name“ entfällt.

**Dateien:** `rpnames/ServerProfileHeadClick.java` (`register`, `newImportState`, `matchesInspection`, `verified`, `resolveTarget`)

**Test:** `ServerProfileHeadClickTest.headMustShowTheInspectedPlayer`

**Restrisiko:** Öffnet der Server das Menü auf anderem Weg, zum Beispiel per Befehl, wird es nicht erkannt. Dann gibt es weder Import noch Buttons.

## 15. „Keine offene oder noch bestätigbare Ressourcen-Nutzung“ ohne eingetragene Ressource

**Fehler:** Die Meldung kam bei jedem Druck auf die Bestätigen-Taste ohne offene Nutzung. Das galt auch dort, wo gar keine Ressource eingetragen ist, und klang dann nach einem Fehler.

**Wann eine Nutzung offen ist:**
- Man baut in einer eingetragenen, beschreibbaren Ressourcen-Zone ab oder interagiert dort.
- Die Ressource ist startbar oder darf neu gestartet werden.
- „Automatisch beim Abbauen starten“ ist aus.
- Erst dann erscheint der Hinweis-Toast und die Taste bestätigt.

**Lösung:** `confirm()` unterscheidet jetzt zwei Fälle.
- Außerhalb jeder eingetragenen Zone: „Hier ist keine Ressource eingetragen – es gibt nichts zu bestätigen.“ (`ottoextra.resources.no_resource_here`).
- In einer Zone ohne offene Nutzung: „Hier gibt es gerade nichts zu bestätigen. Erst an der Ressource abbauen oder ernten, dann bestätigen.“
- Die Meldung zum Rundenende (`stats.run_finished`) bleibt unverändert.

**Dateien:** `resources/ResourcesModule.java` (`noPendingKey`), `assets/ottoextra_resources/lang/{de_de,en_us}.json`

## 16. Chat-Namenszuordnung gehärtet (Sicherheitsbefunde Fable/Astra)

**Fehler:** Beim Lernen aus dem Chat und beim Upload konnten fremde oder präparierte Namen eine falsche Zuordnung Name→Account erzeugen.

Diese Wege waren betroffen:

- Klartext-Token im Kopf der Nachricht;
- unscharfe Suche über `findProfileByAnyName`;
- erster Hover als Rückfall;
- RP-Namen mit „:“ oder Klammern;
- Formatcodes und Steuerzeichen in Namen.

Außerdem wurde eine Zeile beim Zurückstellen in `deferIncoming` und dem späteren `formatIncoming` doppelt gelernt.

**Lösung:**

- Lernen, Import, Titel-Update und Upload laufen nur noch mit dem Account aus der strukturierten Kopf-Komponente (`PlayerTextObjectContents`). Der Sprecherbereich muss außerdem eindeutig sein (`speakerZoneAmbiguous`).
- Klartext-Token, die Namenssuche und der Hover-Rückfall dienen nur noch der Anzeige.
- Das Kennenlernen (gesehen, Vorschlag, im RP-Chat gehört) läuft weiter über alle vertrauenswürdigen Hover. Es schreibt keinen RP-Namen fest.
- Das neue `RpIdentityText.sanitize` entfernt §-Codes, Steuer- und Formatzeichen sowie Zeilenumbrüche, fasst Leerraum zusammen und begrenzt die Länge. Es wird auf allen Schreibwegen angewendet:
  - Chat;
  - Server-GUI;
  - API-Import;
  - Upload.
- Gespeicherte Namen sind auf 64 Codepoints begrenzt. Der Upload behält die Grenze des API-Vertrags von 120.
- `HoverIdentityParser` entfernt nur noch einen abschließenden Doppelpunkt.
- `ChatMessagePipeline` verwendet die in `deferIncoming` vorbereiteten Teile in `formatIncoming` wieder. Das geschieht nur bei identischem `Text`-Objekt, sodass jede Zeile genau einmal gelernt wird.
- Tests: `RpNamesChatHardeningTest`.

**Restrisiko:** Die Anzeige kann ohne Kopf-Komponente weiterhin einen Hover aus dem Nachrichtentext als Sprecher zeigen. Lernen und Upload sind davon nicht betroffen.

## 17. AnimalInfo: Auto-Abfrage löst ungewollte Interaktionen aus

**Fehler:** Die automatische Tierabfrage per Rechtsklick konnte mit bestimmten Items oder Tieren echte Server-Aktionen auslösen, zum Beispiel:

- Färben;
- Rüstung anlegen;
- Truhe anbringen;
- Bürsten;
- Anleinen;
- eigenes zahmes Tier anfassen.

**Lösung:** `AnimalInfoRequestPlan` bekommt einen `HeldItemTraits`-Datensatz. `AnimalInfoService` überspringt die Abfrage in diesen Fällen:

- eigenes zahmes Tier in einer Hand;
- Farbstoff;
- ausrüstbares Item (`EQUIPPABLE`);
- Truhe;
- Pinsel;
- angeleintes Ziel.

Die bisherigen Schutzregeln bleiben bestehen.

Tests: `AnimalInfoRequestPlanTest`.

**Restrisiko:** Die Sperre ist bewusst breit. Auch an einem Zaun angebundene Pferde werden nicht automatisch abgefragt.

## Prüfung

- `sh gradlew --no-daemon test`: 1639 Tests, alle grün. Der bekannte Wackel-Test `RegionDataServiceBootstrapTest` („Failed to delete temp directory“) war im Lauf davor rot.
- `sh gradlew --no-daemon assemble` war erfolgreich und hat `build/libs/ottoextra-0.18.0-alpha.jar` gebaut.
- Unabhängiger Code-Review der Abschnitte 14–17: Die Befunde sind eingearbeitet, und zwar:
  - Kennenlernen wieder ohne Kopf-Komponente;
  - Befehl `/ores confirm` unabhängig von der Tastenbelegung;
  - einheitliches Bereinigen beim API- und GUI-Import.
- Nichts davon ist im Spiel getestet.

## Fokus für die Sicherheitsprüfung (`security-fable`, `codex-astra`)

Die Prüfung ist rein statisch und defensiv.

1. **Namenszuordnung aus dem Chat:** Betroffen sind `RpNamesServices.java` (`speakerFromVisibleChat`, das Lernen des sichtbaren Sprechers und der Upload-Pfad) und die Speicherung mit `LEARNED_FROM_CHAT`.
   - Frage: Kann ein Spieler mit einem präparierten Anzeigenamen eine falsche Name→Account-Zuordnung lokal einschleusen oder an die API hochladen? Beispiele sind ein RP-Name mit „:“ oder unscharfes Namens-Matching über `findProfileByAnyName`.
2. **Signatur-Umwandlung:** Betroffen sind `SignatureExpander` und `LetterEditorScreen`.
   - Frage: Gibt es Eingaben, die beim Rendern oder beim Senden des Briefs abstürzen oder fremde Formatierung einschleusen?
3. **Ressourcen löschen:** Betroffen sind `ResourceBookScreen` und `ResourceEditScreen`.
   - Frage: Wird `writable()` vor dem Löschen und Speichern konsequent geprüft?
4. **Tierregister:** Betroffen ist `HorseRegistry`.
   - Frage: Kann der Client mit veralteten Rechten Aktionen ausführen, die der Server nicht abfängt?
5. **Auto-Interaktion:** Betroffen ist `AnimalInfoService`.
   - Frage: Gibt es weitere Fälle, in denen die automatische Abfrage ungewollte Server-Interaktionen auslöst (Sattel, Futter, Namensschild, Eimer)?
