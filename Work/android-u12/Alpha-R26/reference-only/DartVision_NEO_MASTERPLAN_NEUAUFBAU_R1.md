# DARTVISION NEO – Gesamtmasterplan für einen vollständigen, getrennten Neuaufbau

**Dokument:** Technische und funktionale Gesamtspezifikation, Revision 1  
**Prüfdatum:** 22. November 2026  
**Referenzstand:** tatsächlich geprüftes Archiv `DartVision_LIVE_0_8_ADAPTIVE_SCHEIBEN_ALPHA.zip`  
**Status:** Architektur- und Abnahmeplan; **noch keine neue App implementiert**  
**Release:** ROT – kein funktionsfähiges autonomes Scoring nachgewiesen

## 0. Auftrag, Grenzen und Produktvertrag

Das neue Projekt wird **vollständig separat** angelegt: neuer Quellordner, eigener Versionsverlauf, eigene Build- und Testartefakte. Bestehende Versionen 0.2–0.8 und sonstige Projekte werden nicht überschrieben. Einzelne bewährte Algorithmen dürfen nach Tests als portierte, ausdrücklich dokumentierte Komponenten übernommen werden; ein Copy-and-paste-Umbau der bisherigen `MainActivity` ist ausgeschlossen.

**Produktziel:** Ein Smartphone auf einer stabilen, sicheren Ablage außerhalb von Wurf-/Abprallbereich aufstellen, einmal 1–8 Spieler und ihre **nur getippten** Namen sowie die Spielart wählen, die Dartscheibe mit visueller Hilfe automatisch finden und kalibrieren, dann möglichst **ohne Berührung** spielen. Die App sagt „Kevin, du bist dran“ bei Turnbeginn bzw. tatsächlichem Spielerwechsel **genau einmal**, spricht Treffer/Ergebnisse, verwaltet Partien, erkennt Pfeilentnahmen und führt die Spielregeln aus. Sie identifiziert weder Gesichter noch Stimmen noch Personen.

**Zwei technische Kameraarten mit einem Spielkern:**
- **Vision:** eigene Kameraanalyse, Perspektivkorrektur und AR-ähnliches 2D-Overlay, **ohne ARCore**.
- **AR:** optionaler echter ARCore-Kamerapfad nur bei kompatiblen Geräten, benötigter Laufzeit und erfolgreichem Praxistest.
- **Automatisch:** überprüft Voraussetzungen, wählt eine *funktionierende* Variante und fällt ohne Spielverlust auf Vision zurück. Automatisch bedeutet nicht zwangsläufig „immer AR“.

Kein Pflichtabo, keine kostenpflichtigen Backend-Dienste, kein verpflichtender Netzwerkbetrieb nach einer gegebenenfalls nötigen Installation optionaler Gerätekomponenten. Die Anwendung selbst kann quelloffen veröffentlicht werden. Drittanbieterkomponenten, ihre Lizenzen und deren Offline-/Play-Services-Abhängigkeiten müssen ausdrücklich dokumentiert werden; insbesondere ARCore und Google-ML-Kit sind **nicht automatisch quelloffen**.

**Nicht versprechen:** Eine Kamera kann einen Dart außerhalb ihres Sichtfelds oder eine völlig verdeckte Einschlagstelle nicht herbeizaubern. Weder 100-%-Treffergenauigkeit noch zuverlässige Erkennung sämtlicher Kinder-/Spielzeugboards ist heute durch den Projektstand belegt. Im Zweifelsfall pausieren statt falsch buchen.

## 1. Zwei Prüfungen des bisherigen Systems

### 1A – Quellcode-/Integrationsprüfung (0.8)

Geprüft wurden u. a. `AndroidManifest.xml`, Gradle-Konfiguration, `MainActivity.kt`, `DartsCore.kt`, `VisitCoordinator.kt`, `GameJournal.kt`, `GameStorage.kt`, `AutomaticBoardCalibration.kt`, `OfflineBoardRecognizer.kt`, `BoardProfiles.kt`, `BoardGeometry.kt`, `BoardOverlay.kt`, `PositionGuideLogic.kt`, `DartCandidateDetector.kt`, vorhandene Testquellen und die Release-Gates.

**Verifizierte Ist-Befunde:**
1. `MainActivity.kt` hat **1.321 Zeilen** und bündelt UI, Kamera, Bildanalyse, Sprachausgabe, Spieleranlage, Persistenz und Kalibrierung. Keine angemessene Trennung der Verantwortlichkeiten.
2. `AndroidManifest.xml` fixiert Hochformat (`portrait`). Ein adaptives Gerätedesign für andere Formfaktoren und Bildschirmgrößen ist noch nicht ausreichend geprüft.
3. Die App implementiert noch **keine ARCore-Laufzeit und keinen ARCore-Kamerapfad**; AR ist bisher eine Planung.
4. Automatische Boardkalibrierung setzt eindeutig lesbare Zahlen **20, 6, 3, 11** und farbige Doppelringbereiche voraus. „Alle Scheibentypen automatisch“ ist damit nicht gelöst.
5. `PositionCandidateFinder` benutzt Farbsättigung als groben Hinweis; er erkennt eine Scheibe noch nicht anhand eines unabhängig verifizierten Modells.
6. `DartCandidateDetector` und `analyzeFrame` verwenden im Wesentlichen **160 × 120** Pixel für Änderungsregionen. Die Dartspitze wird nicht direkt erkannt.
7. `VisitCoordinator` verarbeitet `TipProof` und leere Scheiben als reine Logik. In `MainActivity` wird **kein `VisitCoordinator` instanziiert**: Der automatische Treffer- und Entnahmepfad ist nicht end-to-end verdrahtet.
8. `GameJournal` schreibt transaktionsbasiert **vollständige Spielzustände** mit Aktion, Prüfsumme und Ereignis-ID; es ist noch **kein vollständig typisiertes Wurfereignisprotokoll**, das jeden Kameranachweis, Commit und die Sprecheransage konsistent modelliert.
9. Bei manuellem Kalibrierungsabschluss ignoriert `MainActivity.acceptCalibrationPoint()` das Boolean-Ergebnis von `saveCalibration()` – dadurch könnte „gespeichert“ erscheinen, obwohl das Speichern scheiterte.
10. Die Aufstellhilfe löscht beim neuen Durchlauf die vorherige Kalibrierung; eine explizite **staging/commit/rollback**-Strategie für die letzte gültige Kalibrierung fehlt.
11. Auto-Profil für klassische Boards greift teilweise auf WDF-Ringverhältnisse zurück; abweichende Bull-Maße und Spielzeug-Wertungsschemata sind nicht selbstständig validiert.
12. Stimmenauswahl nutzt vorhandene deutsche nicht-netzwerkpflichtige Android-TTS-Stimmen; deren **natürlicher Klang** ist technisch nicht garantiert und hängt von Gerät und installierten Stimmen ab.
13. Der `release-gate.ps1`-Status ist bewusst ROT, solange echte Hardware-, KI- und Release-Nachweise fehlen.

**Erneut ausgeführte lokale Prüfungen im geprüften Archiv:** `python3 tools/verify-project.py` → **55/55 statische Assertions PASS**; `bash tools/check-core.sh` → Exitcode **0** (Kern-, Kalibrierungs-, Perspektiv-, Profil- und synthetische Positionsprüfungen erfolgreich). **Nicht** daraus ableiten: validierter Android-Build, echte Kameratrefferquote, AR-Funktion oder Marktfreigabe.

### 1B – Vollständige Nutzungs-/Machbarkeitsprüfung

Vom App-Start bis zum Spielende wurden die Übergänge als Anforderungsvertrag geprüft: Berechtigungen, Spieleranzahl, Namen, Modus, Geräteeignung, Kameraaufstellung, Boardtyp, Kalibrierung, Bildqualität, Trefferereignis, unklare Würfe, Spielregel, Datentransaktion, Ansage, Pfeilentnahme, Spielerwechsel, Neustart, Kameraumstellung, Offlinebetrieb und Release.

Hauptprobleme: (a) Scheibe wird aus unterschiedlichen Blickwinkeln nicht immer sichtbar genug; (b) 2D-Homographie entzerrt die **Ebene**, nicht die herausragende 3D-Dartspitze; (c) Bildveränderung ist kein nachgewiesener Wurf; (d) 3 sichtbare Darts entsprechen nicht zwingend 3 erfolgten Würfen; (e) unterschiedliche Kinderscheiben haben eigene Regeln; (f) fehlende/unklare Bildinformation darf nicht durch UI-Automatik verdeckt werden.

## 2. Neuaufbau statt Überarbeiten

**Neuer Projektname als Arbeitsbezeichnung:** `DartVision-NEO` (noch kein veröffentlichtes Produkt oder fertiger Build). **Vorgeschlagener PC-Pfad:** `C:\Projekte\DartVision-NEO`. Eigenes Git-Repository; keine ungefragten Änderungen an alten DartVision-, NEXO-, Cloud-Superbrain- oder anderen Repositories.

**Paketstrategie:** Entwicklungs-/Parallelversion mit eigenem `applicationId` (z. B. `de.dartvision.neo.dev`), damit sie neben 0.8 installiert werden kann. Für spätere Produktionsmigration auf `de.dartvision.live` ist eine explizite, signatur- und datensichere Übergabe notwendig. Android isoliert App-Daten unterschiedlicher Paketnamen: Die neue App kann **nicht** einfach auf die private Datenbank der alten App zugreifen. Zunächst getrennte Neuanlage; später geprüfter Export/Import oder nachweisbar kompatibler signierter Updatepfad. Kein Datenverlustversprechen ohne Migrationstest.

**Technologievorschlag:** Kotlin, Jetpack Compose für adaptive UI, Navigation/StateFlow/ViewModel, Room/SQLite, CameraX für Vision, ARCore optional als eigener Kamera-Adapter, on-device Bildmodelle mit evaluiertem Runtime-/Lizenzstatus; OpenCV oder eigene Geometrieverfahren nur nach Lizenz- und Leistungsprüfung. Gradle-/JDK-/SDK-Versionen vor Implementierung anhand offiziell kompatibler Versionen festlegen und sperren (Version Catalog/Lockfiles).

## 3. Zielarchitektur und klare Modulverantwortung

```text
DartVision NEO App
 ├── ui-setup / ui-camera-guide / ui-game / ui-settings / ui-results
 ├── domain-game (Spielregeln, Spieler, Aufnahme, Checkout)
 ├── domain-events (identifizierte Würfe, Sequenzen, Idempotenz)
 ├── domain-boards (Boardtypen, Profile, normierte Wertungsgeometrie)
 ├── domain-calibration (Landmarken, Homographie, Objektivkorrektur, Gültigkeit)
 ├── vision-core (Boardfinder, Keypoints, Ring-/Segmenterkennung, Dart-Tip, Tracking)
 ├── camera-contract (FrameSource, Zeitstempel, Sensor↔Bild↔Overlay-Transformation)
 │    ├── camera-vision (CameraX)
 │    └── camera-ar (ARCore/Camera2, OPTIONAL)
 ├── domain-safety (Confidence Gate, Unsicherheit, Bewegung, Pausen)
 ├── data-local (Room, Ereignisjournal, Snapshots, Migration, Export)
 ├── audio (TTS, Sprachprofile, Namen, Prioritäten, Duplikatschutz)
 ├── diagnostics (freiwillige lokale Ground-Truth-Aufnahme, Audit)
 └── tests (Unit, Integration, Kamera-Replay, Geräte, Regression, Freigabe)
```

**Eine Quelle der Wahrheit:** `GameSessionRepository` enthält den bestätigten Spielzustand; UI und TTS sind Beobachter, nie eigenständige Punktezähler. Die Kamera liefert nur **Beobachtungen**, nicht direkt neue Punktestände.

**Verbindliche Datenverträge (beispielhaft):**
- `FramePacket { frameId, timestampNs, cameraId, lensModel, zoom, rotation, cropRect, sensorToImage, imageToView, sessionGeneration, image }`
- `BoardObservation { frameId, boardTypeCandidates, outline, landmarks, qualityMetrics, uncertainty }`
- `CalibrationEvidence { boardProfileId, imageGeometry, homography, inverse, distortionModel, residualsByRing, validForCameraConfig, revision }`
- `TipObservation { eventId, frameRange, tipPixel, segmentCandidates, visibility, motionContext, calibratedConfidence }`
- `ThrowDecision = CONFIRMED(hit) | UNCERTAIN(reason) | MISS_WITH_EVIDENCE | NO_THROW`
- `GameEvent { uniqueId, turnId, playerId, throwOrdinal, action, stateBefore, stateAfter, timestamp, evidenceRef }`
- `Announcement { utteranceId, gameEventId, priority, text, playOnlyOnce }`

Ein `frameId` oder `calibrationRevision` aus einer früheren Zoom-, Kamera- oder Aufstellkonfiguration darf **niemals** einen Wertungs-Commit in einer neueren Konfiguration auslösen. Monotone Zustandsversion und `generationId` verhindern veraltete Hintergrundresultate.

## 4. Vollständige Bedienungsreise – ohne Technik-Wirrwarr

**Pfad im Normalfall:**
1. **Startseite:** `NEUES SPIEL` / `FORTSETZEN` / `EINSTELLUNGEN`; kein unnötiges Menü.
2. **Spieleranzahl:** große, gut lesbare Kacheln `1` bis `8`; ein Tap.
3. **Spielernamen:** je Spieler ein gut sichtbares dunkles Textfeld, klare Schrift, `Weiter`; optional zuletzt benutzte Namen.
4. **Spielwahl:** eindeutige Modi (501/301/Cricket etc.), verständliche Kurzregel, Out-Regel und Teams optional unter `Mehr Regeln`.
5. **Kameraart:** Standard `AUTOMATISCH`; Modi `VISION` und `AR` in den Einstellungen auswählbar, nicht als störende Pflichtseite.
6. **Aufstellhilfe (Live):** `Stelle das Handy sicher auf einen Tisch`, live **vollständiges** Suchbild, gelbe Führung, **eine** konkrete Anweisung; kontinuierliche Suche ohne Dialogschleife.
7. **Automatische Kalibrierung:** Boardtyp, Ringe, Zahlenausrichtung, perspektivische Verzerrung, Bilddetailgrad und Standruhe prüfen. Digitales Overlay zeigt *nur geprüfte* Linien.
8. **Spielbereit:** Erst nach Geometrieprüfung; autonomes Scoring nur bei **gesondert freigegebenem Tip-Modell**. Sonst klar beschrifteter manueller Modus.
9. **Spiel:** Namensaufruf einmal zum Turnbeginn, Punkte/Ergebnisse ansagen, selbstständig rechnen und speichern; weniger wichtige Party-Kommentare optional.
10. **Entnahme/Wechsel:** Nach tatsächlich abgeschlossener Aufnahme und bestätigter Pfeilentnahme den nächsten Namen **einmal** aufrufen.
11. **Pause/Korrektur:** Einzige gut erreichbare Notfallaktion, klarer Status, kein automatisches Raten.
12. **Ergebnis:** Sieger, Runden, Statistik und nächstes Spiel.

Bei scheiternder Aufstellung bleiben **Spieler und Spielart vollständig erhalten**. Nach Kamerabewegung wird nur die Bildkalibrierung neu erstellt – nicht das Spiel neu begonnen.

## 5. Exakte Oberflächen- und Button-Spezifikation

**Design:** eigenständiger, an Karella E-Master *angelehnter* Dartautomaten-Look, keine Übernahme von Logo, Grafiken oder geschützten Produktassets. Tiefschwarz `#080808`, Anthrazit `#242424`, Chromgrau `#929292`, LED-Rot `#FF2525`, LED-Grün `#25DCA0`, Dunkelblau `#20439E`, Signalweiß `#F2F2F2`, Kalibrierungsgelb `#FFD43B`. Hoher Kontrast und gut lesbare Zahlen; keine weißen Standard-Spinner auf weißem Hintergrund. Getestete, zugängliche Textgrößen, große Touch-Flächen, TalkBack-Beschriftungen.

**Setup-Ansichten:** Nur notwendige Eingaben; Bildschirmtastatur darf ausschließlich Setup-Bereiche scrollen. `Weiter`/`Zurück` bleiben sichtbar; verlorene Eingaben sind ausgeschlossen.

**Aufstellhilfe:** Oben kurzer Fortschritt `4/5 · Handy ausrichten`; mittig maximal großes **vollständiges** Sensorbild im ggf. quadratischen Rahmen mit Letterboxing statt Strecken; eingeblendete reale Scheibenkontur (vorläufig GELB, geprüft GRÜN); unterhalb **eine** verständliche Aktion; vier kleine Statusindikatoren `Sicht | Perspektive | Licht | Ruhe`. Unten `LICHT AUTO`, `HILFE`, `ZURÜCK`. Kein `Kalibrieren` in Schleife. Beispielzeichnung und echte Erkennung müssen optisch eindeutig unterschieden werden.

**Spielansicht:** oben aktive Person und LED-Punktestände; mittig verankertes Kamerabild/Overlay; unten die letzten Treffer, `PAUSE` und eine `KORREKTUR`-Taste. Fortgeschrittene Bedienelemente (manuelle Punktzahl, Stimmen, Statistiken, Kameraeinstellungen) ausschließlich in einem separaten ausklappbaren Menü. **Keine globale ScrollView**, keine mitwandernde Kamera oder Bestätigung. Bei 8 Spielern horizontal scrollbare oder umschaltbare **Score-Karten**, nicht die Livekamera. Vollbild mit korrekten WindowInsets; Android-Gestenbereiche dürfen keine Pflicht-Buttons überlagern. Portrait als primäres Design, responsive Ausführung und Layout-/Geräte-Tests für andere Formfaktoren.

**Manuelle Ersatzkalibrierung:** Nur wenn Automatikerkennung nicht genügend Evidenz liefert. Standbild, 4×-Lupe, frei versetzbares Fadenkreuz, große D-Pad-Tasten, explizites `PUNKT BESTÄTIGEN` und `ZURÜCK`. Der Bildausschnitt bleibt unbewegt; bestätigte Punkte können einzeln geändert werden. Speicherbestätigung nur nach erfolgreichem Commit.

**AR-Anzeige:** `Vision` zeigt 2D-Kameraraster; `AR` kann zusätzlich validierte räumliche Trackinginformationen nutzen. Beides optisch als `DartVision Vision` / `DartVision AR` gekennzeichnet. Das Raster ist Diagnose und Orientierung, **kein Beweis**, dass Pfeilspitzen erkannt wurden.

## 6. Kamera-, Perspektiv- und Koordinatenarchitektur

**Vision-Start:** CameraX mit Vollfeld-Suche und `FIT_CENTER`; konsistente `Preview`, `ImageAnalysis` und optional `ImageCapture`-Konfiguration. Transformationen über CameraX-`ViewPort`/OutputTransform oder gleichwertig dokumentierte Pipeline: Sensorsystem → Drehung → Crop → Zoom → Bildkoordinaten → UI-Overlay. Keine `image.x / view.width`-Schätzungen ohne dokumentierte Umrechnung. Jede Kameraauflösung, Rotation und Zoomstufe wird mit synthetischen Landmarken und realen Chartbildern geprüft. `ImageProxy.close()` nach jedem verarbeiteten Frame; Backpressure so gestalten, dass die UI nicht blockiert.

**Stufen:** (a) Weitwinkel-Vollbildsuche; (b) Scheibe grob finden; (c) Blickwinkel/Auflösung/Helligkeit messen; (d) nur bei vollständig sichtbarer Scheibe vorsichtig zoomen; (e) Kamera, Fokus und Belichtung stabilisieren; (f) Objektivverzerrung korrigieren; (g) Board-Landmarken und Geometrie ermitteln; (h) über mehrere Aufnahmen validieren; (i) gültige Kalibrierung atomar übernehmen.

**Mathematik:** Normierte Wertungsfläche (äußerer Doppelring `r=1` bei klassischer Geometrie) mit geschätzter Homographie; extrinsische Kameraausrichtung und perspektivische Verzerrung werden für die **Ebene** kompensiert. **Optische Unschärfe, nicht vorhandene Pixel und verborgene 3D-Pfeilspitzen sind nicht durch eine Homographie korrigierbar.** Residuenkarte nach Sektor und Ring, Grenz-/Wire-Unsicherheit in Bild- und Scheibenkoordinaten. Tiefblick von unten und schräge Ansicht erhalten eigenständige Abnahmetests. Jede Änderung an Gerät, Linse, Zoom oder Scheibenposition macht die alte Geometrie zunächst ungültig.

## 7. Universalität: Scheibengröße ist nicht gleich Scheibentyp

**Profil A – klassische Steeldart-20er:** unterschiedliche Hersteller und physische Durchmesser, sofern erkennbar kompatible Wertungsstruktur; keine manuelle Millimetereingabe nötig.

**Profil B – andere 20-Segment-Freizeitscheiben:** Ring- und Bull-Verhältnisse anhand echter Merkmale ermitteln, plus Regeldefinition validieren. Unbekannte Geometrie → kein automatisches Scoring.

**Profil C – elektronische Softdarts:** eigenes Material-/Spitzen-/Lochbildmodell; ggf. bestehende Elektronik nicht mit Kameratreffern verwechseln. Ohne Profilnachweis manuell.

**Profil D – Kinder-/Magnet-/Klettscheiben:** eigene Zielbilder und Wertungszonen, gegebenenfalls ohne 20 Sektoren / Triple / Double. Automatische Analyse erst nach separatem Datensatz und Regelprofil. Keine automatische Umdeutung in WDF-Steeldart.

**Profil E – unbekannt:** erkennbare Bildfläche, aber keine gültige Wertungsgeometrie → nur manuelle Eingabe und klarer Status.

**Erkennung:** geometrische Rund-/Ellipsenkandidaten, Linien und Farbsegmente, gelernte Keypoints und OCR als **zusätzliche** Orientierungshilfe. Eine einzige falsch erkannte oder nicht erkannte Zahl darf nicht durch willkürliche Feldnummer ersetzt werden. Eigenständige Konfidenz von `board_present`, `type`, `orientation`, `rings`, `field_geometry` und `tip` – ein einzelner Grünindikator reicht nicht.

## 8. Dartspitzen-KI und automatisches Scoring – die kritische Forschungsarbeit

**Eigene, lizenzgeprüfte lokale Inferenz:** Ein Modell soll Kontaktpunkte (Tip-Keypoints), Dartachse, Dartsegmentierung, Schatten/Reflexe und gegebenenfalls Mehrbildtracking kombinieren. Die grobe 160×120-Änderungserkennung dient nur als schneller Bewegungssensor. Präzisionsanalyse nutzt hochaufgelöste, ungestreckte Regionen; die Eingangsqualität und Leistungsgrenzen werden gemessen. Silberne Pfeile, kurze/langen Schäfte, verschiedene Flights, schräger Blick, Lichtwechsel, Überlappung, schon steckende Darts, Abpraller und Handentnahme müssen im Datensatz enthalten sein.

**Ausgabe niemals direkt `Score += x`:** `TipObservation` → Evidenzfusion → kalibrierte Trefferunsicherheit → `ThrowDecision` → Spielregelprüfung → Datenbank-Commit → TTS-Ausgabe. Unklare Fälle pausieren. `tipVisible=false` oder `boardAligned=false` kann keinen bestätigten Treffer erzeugen. Gewichte/Modelle werden nur nach echter Blindvalidierung im „Auto“-Modus aktiviert.

**Unsichtbare Fehlwürfe:** Ein Dart, der nie im Bild auftaucht, ist optisch möglicherweise nicht von „kein Wurf“ unterscheidbar. Für Null-Berührung bei *allen* solchen Fällen kann eine einzelne stationäre Kamera keine Garantie liefern. Optional zusätzliche Beweissignale (z. B. lokal bestätigter Sprachbefehl, zweite Kamera als Zukunftsoption), ansonsten klare Korrektur/Pause. Es wird kein Phantomtreffer und kein Phantom-Spielerwechsel gebucht.

## 9. Zustandsautomat: genau ein Ablauf, keine Doppelbuchungen

```text
SETUP -> CAMERA_CHECK -> BOARD_SEARCH -> POSITION_GUIDE
 -> CALIBRATING -> GEOMETRY_VALID -> READY_MANUAL oder READY_AUTO
 -> TURN_ACTIVE -> THROW_OBSERVED -> THROW_VALIDATION
 -> (UNCERTAIN -> RESOLUTION -> TURN_ACTIVE)
 -> (THROW_COMMITTED -> TURN_ACTIVE)
 -> VISIT_COMPLETE -> WAITING_FOR_REMOVAL -> BOARD_EMPTY_VERIFIED
 -> NEXT_TURN -> TURN_ACTIVE -> ... -> GAME_FINISHED
```

Zusatz: `PAUSED_CAMERA_MOVED` / `PAUSED_APP_INTERRUPTED` / `PAUSED_STORAGE_ERROR`; Wiederaufnahme **derselben Partie** erst nach Recovery und aktueller Geometrieprüfung. Nach App-Neustart wird kein offener Wurf aus alten Kameraframes nachgebucht.

**Idempotenz:** Jede eindeutige Wurfidentität wird nur einmal akzeptiert, auch nach Retry, App-Pause oder Prozessneustart. Abschluss einer Aufnahme ist eine fachliche Regelentscheidung, nicht „drei sichtbare Darts“. Pfeilentnahme über eine dauerhaft plausible, stabile Veränderung der *kalibrierten* Scheibe; kein Spielerwechsel aufgrund einer einzelnen dunklen Aufnahme. Spieler wird genau **einmal pro `turnId`** namentlich angekündigt. Trefferansagen nennen nur Treffer/Ergebnis; Party-Kommentare niedrigere Priorität.

## 10. Spiel-Engine, Spielregeln und Karella-Vorbild

Bestehende 17 Spieloptionen **fachlich neu spezifizieren** und in ein unabhängig testbares Regelmodul überführen; vorhandene Engine ggf. mit Gleichheitstests portieren. 1–8 Spieler, x01, Double-In, Straight-/Double-/Master-Out, Bust, Cricket-Varianten, Shanghai, Half-It, Count-Up, Around, Baseball, Bull Challenge; Teamspiele, Legs/Sets, Best-of/First-to, Checkout und Statistik als gesondert freizugebende Erweiterungen.

Es gibt **kein universelles Automaten-Regelwerk**: Vor jeder Behauptung „wie Karella E-Master“ konkretes dokumentiertes Herstellerprofil und dessen Varianten/Softdart-Bullregeln abgleichen. Der Stil des Karella-Automaten ist visuelle Inspiration, nicht die Übernahme seines Markenauftritts oder eine stillschweigende Gleichsetzung von Soft- und Steeldart.

## 11. Sprachsystem: natürlich, sparsam, nur Namen aus der Liste

`SpeechService` filtert lokal vorhandene deutsche, offlinefähige Stimmen. Stimmenwahl mit Hörprobe, kurzer Vorschau, Geschwindigkeit/Pitch, Lautstärke und gespeicherter Auswahl. Bei natürlicher klingenden optionalen Stimmen: Download/Installation mit Nutzerentscheidung, Lizenz und späterer Offlineverfügbarkeit klären; **niemals** von hoher Sprachqualität auf allen Geräten ausgehen.

`TurnStart(turnId)` → „Kevin, du bist dran“ **einmal**. `ThrowCommitted` → „Triple 20“ (ohne Namen). `VisitCommitted` → „85 Punkte“ und bei Bedarf Pfeilentnahmehinweis. `TurnChanged` → nächster Name. `GameWon` → Siegeransage. Prioritäten: Kritisches > Spielregeln > Treffer > Party-Sprüche; Duplikatsschutz auch nach Neustart. Partyprofil Turnier/Wohnzimmer/Party, Sprüche begrenzt und abschaltbar. Keine Stimm- oder Personenerkennung. Sprachbefehle höchstens optional, mikrofonfrei im Standardmodus und niemals als zuverlässiges Dauerhören vorausgesetzt.

## 12. Speicherung, Migration und Wiederherstellung

Room/SQLite mit **echten strukturierten Ereignissen**, Zustands-Snapshots und transaktionaler Verarbeitung. Entitäten: Spieler, Partie, Regelprofil, Aufnahme, Wurf, Kalibrierungsreferenz, Kommentar/Änderung, TTS-Status, Gerät/Optik-Konfiguration und optional anonymisierte Diagnosemetadaten. Keine dauerhaften Bilder standardmäßig. Datenbankmigrationen mit Schematests. Kein `fallbackToDestructiveMigration` für echte Spielstände.

**Commit-Disziplin:** Ergebnis aus Spielregelmaschine und einzigartiger `eventId` in **einer Datenbanktransaktion** persistieren. Erst danach UI/Ansage aktualisieren. Korrigieren durch nachvollziehbare Gegen- oder Korrekturereignisse statt stiller Manipulation. Nach Crash/Prozesskill wird der bestätigte Spielstand exakt rekonstruiert; offene unbestätigte Bildbeobachtungen werden verworfen. Kein Datenverlust durch Gerätewechsel und keine ungeprüfte Übernahme privater Alt-App-Daten. Export/Import auf Wunsch und mit Test.

## 13. AR Optional – nicht zwei konkurrierende Dartautomaten

**Technische Trennung:** `FrameSource`-Schnittstelle. `CameraXFrameSource` im Vision-Modus und `ARCoreFrameSource` im AR-Modus liefern kompatible Bild- und Trackingdaten. `BoardFinder`, `CalibrationEngine`, `TipDetector`, `GameEngine` und `EventRepository` werden **geteilt**. Beim Moduswechsel Kamerasession sauber schließen, Frames/Zoomrevision wechseln, dann Kalibrierung neu prüfen – **nicht CameraX und ARCore blind gleichzeitig um die Rückkamera konkurrieren lassen**.

ARCore offiziell als `AR Optional` deklarieren, zur Laufzeit `checkAvailability` und `requestInstall` prüfen, AR-Bedienelement bei Nichtverfügbarkeit deaktivieren. ARCore kann zusätzliche Lage-/Trackinginformationen liefern, ist aber nicht die Dartspitzenerkennungs-KI. Für ein stationär abgestelltes Smartphone ist sein Zusatznutzen **erst zu messen**. Wenn ARCore kein messbares Plus liefert, bleibt Vision uneingeschränkte Hauptlösung. Eine echte ARCore-Implementierung darf nicht durch ein bloßes grünes 2D-Overlay vorgetäuscht werden.

## 14. Performance, Betrieb und Schutz

Backpressure/Frame-Dropping für die Liveansicht, schnelle Grobsuche und separate Detailanalyse. Profile für schwächere und leistungsfähigere Hardware; FPS, Inferenzlatenz, Batterieverbrauch, Speichernutzung, Akkutemperatur, Torch und optische Qualität überwachen. Bildschirm bleibt im aktiven Spiel an. App-Pause, Sperrbildschirm, Anruf und Kamera-Berechtigungsentzug führen zu kontrolliertem Pause-/Resume-Verhalten. Aufnahmen von Kindern/Wohnzimmer dürfen nicht heimlich gespeichert oder hochgeladen werden. Keine `INTERNET`-Berechtigung im reinen Offline-Paket, sofern technisch möglich; eventuelle optionale Modelldownloads und AR-Dienste transparent vom Offline-Kern trennen.

**Physische Sicherheit:** Nicht vor der Dartscheibe, nicht in Wurfbahn oder plausibler Abprallzone aufstellen; ein aufrecht angelehntes Handy ist nicht mechanisch gesichert. Aufstellhilfe zeigt nur Bildqualität, nicht die Sicherheit einer bestimmten Ablage. Bei Kindern nur alters- und materialgeeignete Pfeile und Aufsicht; Software ist kein Schutz vor Verletzungen.

## 15. Qualitätsziele und dokumentierte Messmethoden

**Gültige Erkennungskennzahlen:**
- Geometrie: Pixel- und ggfs. mm-Abweichungen auf unabhängigen markierten Punkten, getrennt nach Ring/Sektor/Blickwinkel.
- Trefferpräzision: `korrekt automatisch gebucht / alle automatisch gebuchten`, **keine** Vermischung mit Recall.
- Automatisierungsquote: `ohne Rückfrage korrekt erledigte Würfe / alle Ground-Truth-Wurfereignisse` inklusive dokumentierter Fehlwürfe.
- Falschbuchungen ohne Wurf pro Stunden Testlauf und Doppelbuchungen pro Partie.
- Unsicherheits-/Manuellquote, Kalibrierungsabbrüche, Wiederanlauf nach Handybewegung.
- Statistische 95-%-Konfidenzintervalle, insbesondere für seltene Fehlbuchungen; kein „0 in N“ als garantierte Nullrate.

**Vorläufige Zielwerte, keine erreichten Ergebnisse:** mindestens 99,5 % korrekt unter automatisch gebuchten Würfen; mindestens 95 % korrekt automatisierte Würfe **innerhalb eines vorher definierten validierten Betriebsbereichs**; keine kritischen doppelt gebuchten oder verlorenen Würfe in den formellen Abnahmeläufen. Vor einer Veröffentlichung werden Grenzwerte je Profil und Gerät festgelegt, nicht nachträglich passend gewählt.

**Datensatz:** mehrere Räume, Geräte, Boardgrößen und Boardmaterialien, Tages-/Kunstlicht, Kamera links/rechts/von unten, silberne/schwarze Darts, ein/zwei/drei steckende Pfeile, Verdeckung, Bounce-out, Offscreen-Miss, Herausziehen, Spiegelungen und Bildbewegung. Trainings-, Validierungs- und blinde Testsätze strikt nach **Raum/Gerät/Scheibe/Personenabend** getrennt, damit die App nicht dieselbe Umgebung „auswendig lernt“. Ground-Truth-Aufnahme optional und nach Zustimmung; anonymisierbar, exportierbar, löschbar.

## 16. Vollständige Testpyramide und Release-Gates

**Horizontal:** UI-Komponenten, Rule-Engine, Profile, Perspektive, Kalibrierung, Tip-Modell, Tracking, event IDs, Speichertransaktionen, TTS, Vision-Adapter, AR-Adapter, Datenschutz/Permissions.

**Vertikal:** `1–8 Spieler → Namen → Modi → Kamera → gültiges Board → 3 Darts → Punkte → Sprache → Entnahme → nächster Name`; Fehlwurf/Bounce/offscreen; ungültige Perspektive; Kamera bewegt; App-Kill; Bildschirm dreht; andere Boardart; AR verfügbar/nicht verfügbar; Rückfall Vision; Neustart mit Undo und identischen Ergebnissen.

**Delta/Regression:** Alle nachweisbar bestandenen 0.8-Kernregeln mit festen Referenzvektoren, importierte Spielstände, Gesten, Bildschirmgrößen, Sprachprofile und Kamera-Überlagerung. Ein neuer grüner Test darf nicht alte Rot-Gates als bestanden ersetzen.

**Freigabesystem:** Jedes Gate besitzt Test-ID, Gerät/OS, Build-Hash, Datensatz-ID, exakte Testausführung, Ergebnisdatei und Prüfperson/-prozess. Der Gate-Runner liest maschinenprüfbare Logs und Testmanifest, nicht die bloße Existenz von `PASS.txt`. Kritische Defekte oder nicht erfüllte Validierungsqualität → **MARKET RELEASE ROT**.

## 17. Umsetzung in kontrollierten Etappen – ohne ein weiteres endloses Alpha-Versprechen

**P0 – Sicherung und Bestandsreferenzen:** Altarchiv unverändert sichern, SHA-256, Regeltestvektoren, reproduzierbare Testumgebung, Risikoregister. **Gate:** Herkunft und Ausgangsergebnisse belegbar.

**P1 – Leere neue App + Grundstruktur:** Eigenes Repository, Gradle, Package, Compose-Designsystem, Navigation, abhängigkeitenfreie Rule-Domain, CI und echte Debug-APK. **Gate:** Build + Start auf Smartphone.

**P2 – Setup/Display vollständig:** 1–8 Spieler, Namen, Modi, responsive Karella-inspiriertes Design, Dark-Controls, klare Buttons, keine globale Spiel-ScrollView. **Gate:** UI-/Accessibility-/Gerätetests.

**P3 – Persistenz zuerst:** Room-Ereignismodell, Undo, Prozesskill, Datenexport, korrekte Neustartlogik. **Gate:** wiederholte echte Neustart- und Crash-Tests.

**P4 – Vision-Kamera und Positionshilfe:** Kameraaufnahme, Transformationen, vollständiges Suchbild, Licht/Zoom/Fokus, Overlay, laufende Nutzerführung. **Gate:** reale Winkel-/Bildauschnitt-/Ressourcentests.

**P5 – Geometrie & Board-Profile:** Modellbasierte Scheibensuche, OCR/Keypoints als Evidenz, robustes Raster, unbekannte Boards fail-closed. **Gate:** real gemessene Registrierungsfehler je Profil.

**P6 – Dartspitzenmodell:** Datensätze, Modelltraining, lokale Inferenz, temporal tracking, calibration confidence. **Gate:** unabhängige Trefferstatistik erfüllt Freigabeschwellen.

**P7 – Automatischer Spielabend:** Kamera→Proof→Regeln→Transaktion→Ansage→Pfeilentnahme→nächster Name. **Gate:** komplette Berührungsfrei-Tests und sichere Abbruchfälle.

**P8 – Optionaler echter ARCore-Pfad:** Geräteprüfung, Frame-Adapter, Tracking, fallback und AR-vs.-Vision-Messung. **Gate:** kein Daten-/Statusverlust beim Moduswechsel; AR bringt nachweisbaren Nutzen.

**P9 – Erweiterte Spielprofile/Party/Kinderscheiben:** nur nach jeweils eigenem Modell-/Regel-/Gerätegate. **Gate:** Feature für diese Scheiben ausdrücklich verifiziert oder nur manuell.

**P10 – Gesamtvalidierung und Release:** lange Spielsitzungen, Datenschutzprüfung, SBOM/Lizenzen, signierter Build, passende Distributionsfreigaben. **Gate:** ROT bis nachgewiesen freigabefähig.

Etappen sind **Akzeptanzmeilensteine**, keine Zusage eines zeitlichen Fertigstellungstermins. Kein vorschnelles Umbenennen in „fertig“, nur weil sich eine APK installieren lässt.

## 18. Risikoregister – kritische Fehler, die nicht übersehen werden dürfen

| ID | Risiko | Konsequenz | Gegenmaßnahme / Gate |
|---|---|---|---|
| R01 | Kamera zeigt Board nur wenige Pixel groß | Fehlwertung | Qualitätsgate und konkrete Positionshilfe |
| R02 | Starke Unter-/Seitenperspektive | übergroßer geometrischer Fehler | Objektiv-/Homographie-Residualgate |
| R03 | Spitze vollständig verdeckt | nicht beobachtbar | Unsicherheitsmodus, keine Phantomwertung |
| R04 | Offscreen-Miss / Bounce-out | Wurfzahl unbekannt | gesonderte Wurfevidenz oder Korrektur |
| R05 | Reflexion der silbernen Darts | falsche Kontur | unabhängige Daten, mehrere Merkmale |
| R06 | Kameraverschiebung/Zoomwechsel | altes Raster falsch | Invalidation, Recalibration, kein Spielreset |
| R07 | ARCore bei statischer Kamera nicht hilfreich | Aufwand ohne Nutzen | getrennte A/B-Messung, Vision-Fallback |
| R08 | unbekanntes Kinder-/Magnetboard | falsche Ringwertung | manuelles Profil, keine implizite WDF-Wertung |
| R09 | Race zwischen Kamera-Threads / UI | doppelte/alte Würfe | frameId/generationId, Eventdedup, single writer |
| R10 | Crash zwischen Treffer/Ansage | Verlust/Doppelansage | Commit zuerst, persistente Ansagen-ID |
| R11 | Update/App-Paketänderung | Datenverlust | paralleler Dev-Paketname, getesteter Migrationsweg |
| R12 | zu kleine Anzeige / große Schrift | versteckte Buttons | responsive Insets, feste Kamerafläche |
| R13 | unnatürliche TTS-Stimme | schlechte UX | Hörprobe, Offline-Option, optionales Voice-Pack |
| R14 | Torch macht Glanzflecken | niedrigere Erkennung | Qualitätsoptimierung, Auto-Aus bei Reflexion |
| R15 | lauter Spieleabend | Sprachbefehle falsch | standardmäßig aus, keine akustische Pflichtfunktion |
| R16 | Paket-/Modelllizenz unvereinbar mit Open Source | Verteilungsproblem | SBOM und License-Review vor Übernahme |
| R17 | Kind spielt mit spitzen Darts | Verletzungsrisiko | klare Warnungen, altersgerechte Ausstattung |
| R18 | reine synthetische Tests als Marktbeweis | falscher Release | echte Blinddaten und Gerätetests nötig |

## 19. Konkrete Ergebnisse, die ein Entwicklerteam liefern muss

1. Neues eigenständiges Android-Studio-Projekt einschließlich vollständiger Quellen und Lockfiles.
2. Designsystem, Bildschirmfluss und gerätegetestete UI einschließlich vollständiger Button-Matrix.
3. Zwei austauschbare Kameraadapter (Vision verpflichtend, AR optional).
4. Geometrie- und Profilengine mit unabhängiger Scheibenkalibrierung.
5. Lokale Dartspitzen-KI einschließlich Modellgewichten, Modellkarte, Lizenz- und Training-/Testbeschreibung.
6. Ereignisbasierte Spiel- und Persistenzlogik mit Wiederherstellung.
7. Deutsche offlinefähige Stimmenauswahl und vollständiger Ansagenvertrag.
8. Reproduzierbare automatisierte Testberichte, echte Ground-Truth-Auswertung, Fehlerregister.
9. Installierbare Debug- und signierte Release-Artefakte **erst nach** entsprechend bestandenem Gate.
10. Verständliche Installations- und Nutzungsanleitung, Gerätetroubleshooting und Datenschutzdokumentation.

## 20. Endgültige Architekturentscheidung

**Neubau: JA.** Neuer isolierter Quellbaum und eigene App-ID für Entwicklung. Keine unkontrollierte Übernahme des alten monolithischen Codes. **Vision als robuste Basis**, echter ARCore-Modus als optionales, unabhängig verifiziertes Zusatzsystem, gleiche Regellogik und Datenbasis. Die neue App muss erstens verlässlich kalibrieren, zweitens tatsächliche Einschlagpunkte nachweisbar erkennen, drittens jede Buchung transaktional speichern und viertens nur bestätigte Resultate/Spielerwechsel sprechen. Unbekannte Scheiben, optisch nicht beobachtbare Würfe und fehlende Gerätefunktionen erhalten ehrliche, verständliche Fallbacks.

**Keine Codeimplementierung in dieser Planungsfreigaberunde.** Der Plan ist die verbindliche Arbeitsgrundlage für den nachfolgenden separat auszuführenden Neuaufbau.

## 21. Nachprüfbare externe Primärquellen

- Android CameraX Bild-/UI-Koordinaten: https://developer.android.com/media/camera/camerax/transform-output
- CameraX ViewPort: https://developer.android.com/reference/androidx/camera/core/ViewPort
- CameraX Bildanalyse/Backpressure: https://developer.android.com/media/camera/camerax/analyze
- CameraX Zoom/Fokus/Torch/Belichtung: https://developer.android.com/media/camera/camerax/configuration
- Google ARCore „AR Optional“: https://developers.google.com/ar/publish
- ARCore-Verfügbarkeit und Installation: https://developers.google.com/ar/develop/java/enable-arcore
- ARCore Java Frame/Kamerabild: https://developers.google.com/ar/reference/java/com/google/ar/core/Frame
- ARCore Shared Camera (Camera2): https://developers.google.com/ar/reference/java/com/google/ar/core/SharedCamera
- DeepDarts, CVPR 2021 (Erkennbarkeit/Datensatz): https://openaccess.thecvf.com/content/CVPR2021W/CVSports/html/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.html
- ML Kit – gebündelte Offline-Texterkennung: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- Android Room-Migrationen: https://developer.android.com/training/data-storage/room/migrating-db-versions.html
- Android Window Insets: https://developer.android.com/develop/ui/compose/system/insets
- Android TextToSpeech: https://developer.android.com/reference/android/speech/tts/TextToSpeech

**Interne Belege:** `DartVision_LIVE_0_8_ADAPTIVE_SCHEIBEN_ALPHA.zip` und darin `README.md`, `RELEASE_GATES.md`, `MainActivity.kt`, `GameJournal.kt`, `VisitCoordinator.kt`, `AutomaticBoardCalibration.kt`, `BoardProfiles.kt`, `tools/check-core.sh` und `tools/verify-project.py`. Primärquellen beschreiben die API-Eignung, aber **nicht** den noch fehlenden Realbetrieb von DartVision NEO.
