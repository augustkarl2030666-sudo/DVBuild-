# DARTVISION LIVE 0.7 – GESAMTMASTERPLAN R4
## Live-Positionssimulation, automatische Ausrichtung, sichere Kalibrierung und vollständige Integrationsprüfung

**Planstand:** 22.11.2026  
**Quellbasis:** `DartVision_LIVE_0_6_AUTO_KALIBRIERUNG_PERSPEKTIVE.zip` (50 Archiveinträge)  
**Änderungsstatus:** Nur Plan; Version 0.6 bleibt unverändert  
**Freigabestatus:** MARKET RELEASE ROT; Android-/Samsung-Hardwaretests und echte Treffererkennung offen  
**Zielgerät:** Samsung Galaxy A55 als erster realer Testfall  
**Zielnutzer:** Privater Spieleabend, Smartphone auf Tisch/Hocker/Stuhl ohne Spezialhalterung, möglichst 0 Berührungen während des Spiels

---

## A. VERBINDLICHES ZIEL UND KLARE GRENZEN

Die App soll sich **vor jeder automatischen Kalibrierung** wie ein intelligenter Kameramann verhalten: Sie erkennt im Livebild, wo sich die Scheibe befindet, zeichnet ihren tatsächlich beobachteten Umriss auf das Bild, gibt **genau einen nächsten Handlungshinweis**, prüft Zoom, Perspektive, Schärfe, Licht und Stabilität und wechselt erst dann in die automatische Kalibrierung. Anschließend zeigt sie die errechneten Ring- und Segmentgrenzen als sichtbare Überlagerung, prüft diese und startet bei ausreichender Sicherheit eigenständig den Spielbetrieb. Keine wiederholten Dialoge und kein ständiges Antippen eines „Erneut versuchen“-Buttons.

Die Spielernamen dienen ausschließlich der **Ansage nach Spielstart und tatsächlichem Spielerwechsel**: „Kevin, du bist dran!“. **Keine Personen-, Gesichts- oder Stimmerkennung.** Trefferansagen nennen nur den Treffer. Spielverlauf, Speicherung und Korrektur bleiben offline. Regel- und Kalibrierungssysteme werden unabhängig voneinander validiert.

**Unüberwindbare Grenzen einer Einzelkamera:** Ist die Scheibe gar nicht sichtbar, ein Wertungsfeld zu klein/unscharf abgebildet, eine Dartspitze vollständig verdeckt oder ein Fehlwurf außerhalb des Bildes, dürfen weder die Kameraausrichtung noch Treffer als sicher ausgegeben werden. Für diese Fälle existiert eine ruhige, nachvollziehbare Rückfallebene; keine Fantasiewerte.

---

## B. ZWEIFACHE IST-PRÜFUNG AM REALEN 0.6-QUELLCODE

### B1. Durchgang 1 – Architektur / tatsächlich bestehende Module

Das Paket wurde entpackt und gelesen; das Ergebnis ist **nicht** allein aus früheren Erzählungen übernommen.

| Datei / Bereich | Tatsächlicher 0.6-Stand | Änderungsbedarf |
|---|---|---|
| `MainActivity.kt` | 1.037 Zeilen; Setup, Kamera, OCR, TTS, UI, Kalibrierung und Speicherung in einer Activity | In Screens, ViewModels und Dienste zerlegen; Zustände entkoppeln |
| `OfflineBoardRecognizer.kt` | ML Kit Latin OCR aus Preview-Bitmap; nur Zahlen 20, 6, 3, 11 werden akzeptiert | Nicht mehr ausschließlich vier klar erkennbare Ziffern verlangen; Mehrbild-/Mehrsignal-Fusion |
| `AutomaticBoardCalibration.kt` | Sucht grob gesättigte Farbflächen, vier Zahlen und vier bunte Doppelringpositionen | Vollständiger Board-Locator, Ring-/Segmentmodell, geometrische Prüfungen, Messqualität |
| `MainActivity.automaticCalibration()` | Einmaliger Screenshot, Zoomversuch und OCR; bei Fehlschlag modaler Retry-Dialog | Kontinuierlicher, unterbrechungsfreier Aufstellassistent mit automatischer erneuter Analyse |
| `SquareCameraFrame.kt` | Erzwingt quadratische Ansicht | Quadratische Hülle behalten, vollständiges Kamera-Suchfeld zunächst ohne Crop anzeigen |
| `PreviewView` | `ScaleType.FILL_CENTER`, potenziell abgeschnittene Bildränder | Aufstellphase FIT_CENTER oder ausdrücklich identisch berechneter ViewPort; Crop dokumentieren |
| `BoardOverlay.kt` | Marker, Lupen-, Kandidaten- und Touch-Anzeige | Automatische Ellipse/Kontur, Suchrahmen, Richtungspfeil, Qualitätsanzeige, endgültiges Zielraster |
| `BoardGeometry.kt` | Homographie aus vier Doppelring-Kardinalpunkten + Bull-Offset und Jacobian-Auflösungsgate | Mehrpunkt-Homographie mit RANSAC/Robustheit, Reprojektionsfehler, Objektivkorrektur; Auflösung in **Sensorpixeln** prüfen |
| `CameraQualityAnalyzer.kt` | Durchschnittliche Helligkeit, Kontrast und Gradientenwarnung auf verkleinertem Bild | ROI-spezifische Schärfe, Blendung, Schatten, Zahl-/Ringlesbarkeit, Stabilität über Zeit |
| `MotionSignal.kt`, `DartCandidateDetector.kt` | Grobe 160×120-Bildänderung; keine Dartspitze | Als reine Ereignisvorerkennung belassen; neue präzise Tip-Erkennung separat entwickeln |
| `VisitCoordinator.kt` | Isolierte, lokal testbare Sicherheitslogik mit `TipProof`; Kamera liefert noch keinen solchen Nachweis | Erst bei validierter Tip-Pipeline integrieren; persistente Ereignis-IDs; sichere Wiederaufnahme |
| `GameJournal.kt`, `GameStorage.kt` | SQLite-Journal mit **vollständigen Zustands-Snapshots** und SHA-256-Prüfung, Legacy-Lesen | Echte Event-Semantik, Crash-/Restart-Tests, Snapshot-/Ereignis-Atomizität und Prozesswiederherstellung prüfen |
| `DartsCore.kt` | 17 implementierte Modi, 1–8 Spieler | Behalten und mit echten Regelprofilen + Regressionstests erweitern |
| TextToSpeech | Deutsche installierte Offline-Stimmen, 3 Moderatorenprofile, Spielername bei Wechsel | Priorisierung, hörbare aber sparsame Aufstellhilfe, keine Wiederholung pro Dart, natürlicheres Stimmenangebot geräteabhängig |
| `AndroidManifest.xml` | Nur `CAMERA`, keine `INTERNET`-/`RECORD_AUDIO`-Berechtigung; Hochformat festgelegt | Datenschutz beibehalten, optional Geräteformat-/Rotationstests ergänzen |

### B2. Durchgang 2 – realer Nutzerweg und technische Übergänge

1. Setup: 1–8 Personen → Namen → Spielmodus funktioniert als Quellcodepfad, **aber** das Spiel wird schon vor vollständiger Kamera-Ausrichtung angelegt und der erste Name bereits angesagt. Neuer Zustand `GAME_CONFIGURED`, **noch nicht `READY_TO_THROW`**.
2. Kamerasuche: Die bisherige One-Shot-Farbsuche kann andere bunte Objekte oder schlechte Perspektiven falsch interpretieren. Mehrbildprüfung und echtes geometrisches Boardmodell nötig.
3. Quadratisches Preview: `FILL_CENTER` kann abgeschnittene Bildbereiche anzeigen. Kamera-Sensor, `ImageAnalysis`, Screenshot und Overlay müssen denselben ViewPort-/Rotations-/Crop-Vertrag teilen.
4. Automatischer Zoom: 0.6 zoomt aufgrund einer groben Farb-ROI, pausiert fix 1 s und versucht OCR; dies ist kein kontinuierliches, stabilisiertes Tracking. Neues schrittweises Autoframing mit Sicherheitsabständen und Hysterese.
5. Orientierung: Vier OCR-Ziffern sind aus schräger niedriger Position häufig nicht eindeutig sichtbar. Ring-/Segmentgeometrie, Zahlensequenz und alternative Orientierungshypothesen nötig. **Ohne zuverlässig bekannte 20er-Orientierung keine Freigabe.**
6. Perspektive: Die Homographie entzerrt nur die Scheibenebene, nicht die räumlich hervortretende Dartspitze. Das bestehende Pixelgüte-Gate ist **synthetisch**; reale Schärfe/Detailgrenzen noch nicht nachgewiesen.
7. Stabilität: Ein Smartphone auf Tisch/Hocker kann leicht verrutschen. Sensorik **und** Bildmerkmaldrift kontinuierlich prüfen, ohne bei jeder Kleinigkeit das Spiel zu unterbrechen.
8. Kalibrierungs-Lebensdauer: 0.6 speichert Overlaypunkte mit View-Breite/-Höhe und Seitenverhältnis; eine physische Neuaufstellung kann trotz identischer Abmessungen eine **alte, falsche Kalibrierung** wiederverwenden. Kamera-Fingerprint plus Re-Identifikation nötig.
9. Treffer: Noch kein vollständiger Pfeilspitzen-Nachweis; automatische Punktbuchung ist nicht sicher aktivierbar.
10. Spielerwechsel: Der isolierte `VisitCoordinator` genügt nicht, solange Wurf und leerer Dartboard-Zustand aus der Kamera nicht bestätigt werden. Unbeobachtete Fehlwürfe weiter absichern.
11. Speicher: SQLite-Schreibprüfungen sind kein Beweis für App-Neustart, Crashresistenz oder Wiederherstellung genau desselben unbestätigten Wurfs; Gerätetests ausführen.
12. UI: Der fixe Spielbildschirm darf keine Konfigurationsbuttons über das Kamerabild legen. Die Positionshilfe erhält einen **eigenen Vollbildscreen** und danach verschwindet sie.
13. Stimme: Positionierungs-Ansagen maximal sporadisch und nur bei Zustandswechsel; keine aufeinander folgenden Daueransagen in Gesellschaft.
14. Release: Echte Samsung-Aufnahmen und gemessene Grenzfälle bleiben Pflicht, unabhängig davon, wie gut die Overlay-Simulation aussieht.

**Lokale Prüfung während der Planrevision:** `28/28` statische Prüfungen; Kern-Checks `36/36`, Kalibrierung `7/7`, Ablaufarchitektur `13/13`, synthetischer Auto-Board-Detektor `7/7`; die Perspektivchecks wurden gesondert neu ausgeführt und bestanden `6/6`. Der vollständige sequentielle Prüflauf lief in ein Ausführungszeitlimit vor dem Abschlusstest; ein Android-APK-Build wurde hier nicht nachgewiesen. Diese Tests beweisen keine reale Kameraerkennungsgenauigkeit.

---

## C. NEUER NUTZERABLAUF – SO WENIG BERÜHRUNGEN WIE MÖGLICH

**Startassistent mit exakt dieser Reihenfolge:**

1. **Spieleranzahl**: 1–8, große Ziffernkacheln, dunkle Kontraste.
2. **Spielernamen**: 1–8 Eingabefelder; vorhandene Namen optional wiederverwenden; gut lesbar; Zurück verliert keine Eingaben.
3. **Spielmodus**: 17 Grundmodi, nur zum jeweiligen Modus passende Optionen; große dunkle Auswahl; „WEITER ZUR KAMERA“.
4. **Handy positionieren**: Eigenständiger Screen mit vollständiger Kameraansicht, animierter Dartscheiben-Zielgrafik, **einem** großen Handlungshinweis und automatisch gemessener Qualität. Keine Fingerkalibrierung, kein Menü-Suchen, kein manuelles Retry.
5. **Automatische Kalibrierung**: Sobald die Scheibe stabil und ausreichend gut gesehen wird, Zoom, Fokus, Ringmodell, Zahlenorientierung, Perspektive, Raster und Güteprüfung. Nutzer stellt das Handy nicht erneut an; falls erforderlich genau ein verständlicher Positionshinweis.
6. **Bereit**: „Scheibe kalibriert – Kevin, du bist dran!“ Nur jetzt zum normalen Spielfeld wechseln und Wurfannahme freigeben (nach Prüfung des echten Tip-Modells). Bei noch nicht freigegebener Trefferautomatik klarer Hinweis „Treffer müssen bestätigt werden“.
7. **Spielbetrieb**: Treffer und notwendige Regelmeldungen, Name nur zu Spielbeginn / tatsächlichem Spielerwechsel; Korrektur als bewusster Ausnahmefall.

Wenn Kameraerlaubnis fehlt, wird **einmal** erklärt, warum sie gebraucht wird. Ein Abbruch löscht keine Spieler-/Spielmodusdaten. Nach Rückkehr setzt der Assistent beim **gleichen Schritt** fort.

---

## D. VISUELLE LIVE-POSITIONSHILFE – KONKRETES UI/UX-VERHALTEN

### D1. Bildschirmaufbau (Portrait; responsiv auf real verfügbare Höhe)

- **Kopf 56–72 dp:** `DARTVISION · KAMERA EINRICHTEN`, Fortschritt `Schritt 4/5`, kleines `?` für Hilfe.
- **Kamerafenster:** maximal groß, vorzugsweise quadratischer Container, **aber Suchbild komplett FIT_CENTER** mit neutralen Randstreifen; keine versteckte Scheibe durch Center-Crop.
- **AR-ähnliches Live-Overlay:** Sobald gefunden: wirklicher Scheibenumriss und Zentrum; transparentes Zieloval/Skalierungsrahmen, Projektion der Doppel-/Triple-Ringe, senkrechte 20er-Achse. Vor Erkennung erscheint nur eine deutlich als Orientierungshilfe bezeichnete Beispielmarkierung, niemals ein falscher gefundener Ring.
- **Ein großer Hinweisstreifen direkt unter dem Kamerabild**: `Scheibe noch nicht gefunden` / `Handy leicht nach rechts schwenken` / `Etwas näher` / `Winkel zu steil` / `Bitte ruhig abstellen` / `Optimierung läuft` / `Bereit`.
- **Eine einzige Hauptaktion**: Start der Ausrichtung erfolgt automatisch nach Wechsel zum Kameraschritt; eine Taste `ERNUT PRÜFEN` existiert nur als Notfalloption und wird im Normalfall nicht benötigt.
- **Sekundär**: `LICHT AUTO`, `HILFE`, `ZURÜCK`; nicht mehrere Reihen technischer Knöpfe.
- **Qualitätsliste als 4 diskrete Signale**: Sichtbarkeit, Perspektive, Bildschärfe/Licht, Standruhe; kein frei erfundener Prozentwert. Grün bedeutet Prüfung bestanden, Gelb nachbessern, Rot ungültig.

### D2. Was Nutzer ganz konkret sehen und hören

| Livezustand | Grafische Darstellung | Eine einzige Handlungsanweisung | Automatisches Verhalten |
|---|---|---|---|
| Nichts erkannt | Neutraler Suchrahmen, ohne fiktive Treffergrenze | „Richte die Rückkamera auf die Dartscheibe“ | Dauerhaft neu prüfen, kein Dialog |
| Scheibe teilweise im Bild | Teilkontur + Pfeil zur fehlenden Seite | „Handy etwas nach links/rechts/oben/unten schwenken“ – nur wenn Richtung aus Bild belegt | Zoom zunächst zurücknehmen |
| Scheibe zu klein | Vollständige Kontur, gestricheltes Zielmaß | „Etwas näher stellen“ oder „Zoom wird angepasst“ | Sanfter, beschränkter Autozoom |
| Winkel zu schräg | Projektive Kontur und Warnsymbol | „Kamera ein Stück mehr von vorn ausrichten“ | Geometrie neu bewerten, kein Fehlkalibrieren |
| Starke Reflexion/zu dunkel | Blendungs- oder Schattenbereiche markiert | „Licht einschalten“ / „Lichtquelle anders ausrichten“ | Unterstützte Belichtung/Torch regeln |
| Unruhige Kamera | Kontur gelb, Stabilitätssymbol | „Handy abstellen, nicht berühren“ | Mehrere ruhige Frames sammeln; keine harte Fehlermeldung |
| Board gut sichtbar | Grüne Kontur, vier Prüfmerkmale | „Gut positioniert – bitte nicht mehr bewegen“ | Fokus und Zoom stabilisieren, Kalibrierung starten |
| Geometrie erkannt | Reale Ring-/Segmentlinien über Scheibe | „Prüfe Ringe und Zahlen …“ (Status, keine Aktion) | Über mehrere Bilder Ringe und 20er-Achse validieren |
| Kalibrierung gültig | Raster deckt reale Felder, grüner Ring | „Bereit – Kevin, du bist dran“ | Geprüften Kalibrierungszustand speichern; Spielscreen öffnen |
| Unlösbare Verdeckung | Kein Fake-Grün; farbiger Problemsektor | „Teil der Scheibe verdeckt, bitte Sicht freimachen“ | Warten und erneut analysieren; kein stiller Wechsel |

**Richtungshinweise müssen messbar sein:** `Scheibe rechts im Bild` bedeutet die Kamera muss nach rechts **geschwenkt** werden, nicht dass der Nutzer nach rechts gehen soll. Für physische Positionsänderungen wird ausdrücklich `Handy etwas weiter nach links/rechts stellen` geschrieben. Solange kein Board erkannt ist, darf das System **keine Richtung behaupten**.

### D3. Wichtige Gestaltungsregeln

- **Rote Phase:** Nicht sichtbar/ungültig. Kein Scoring.
- **Gelbe Phase:** Scheibe sichtbar, aber noch keine Freigabe; konkrete nächste Handlung.
- **Grüne Phase:** Board in der Kamera sicher kalibriert. Erst separate **Trefferautomatik-Gate** kann autonomes Scoring erlauben.
- Kontrast zum Karella-Dark-Design: Schwarz/Anthrazit, rote Automatenakzente, grüner Erfolgszustand, gelbe Hilfemarker, weiße Großschrift.
- Touch-Flächen ≥ 48 dp, adaptive Layouts und Systemleisten; wichtige Meldungen immer statisch sichtbar, keine ScrollView für Kamera und Aktionen.
- Ein einziges Hinweisfeld mit **Hysterese**: Nicht jede Frame-Änderung oder jedes OCR-Flackern sofort zeigen. Wechselt eine Empfehlung erst, wenn sie über mehrere Frames bestätigt ist.
- Optional sparsamer kurzer Ton beim ersten `BEREIT`; keine dauernde synthetische Stimme während des Ausrichtens. Die bestehende TTS bleibt frei wählbar.

---

## E. POSITIONS-SIMULATION / ERKENNUNGS-PIPELINE

### E1. Stufe 0: Sicherheit und Kamera-Bereitschaft

- Aufstellhinweis: nicht im erwarteten Wurf- oder Abprallbereich, stabil gegen Umkippen, Bildschirm zur Bedienperson, Rückkamera auf die Scheibe.
- Kameraberechtigung, verfügbare Objektive, Sensorgröße, Crop, Bilddrehung, Zoomgrenzen, Flash/Autofokus abfragen.
- Verschiedene Geräteformate und reale Display-Inset-Bereiche unterstützen; Hochformat als Startwert.

### E2. Stufe 1: Breite Suche, KEIN blindes Zoomen

- Kamera zunächst mit weiter, **vollständig sichtbarer Vorschau** starten (kein `FILL_CENTER`-Crop in der Suchphase).
- Auflösung für schnelle grobe Board-Lokalisierung reduzieren; alle von der Kamera erfassten Bereiche auswerten.
- Nicht bloß gesättigte Farbpixel: Kandidaten aus Ellipsen/kreisförmigen Grenzen, radialen Segmentlinien, konzentrischen Ringen und sichtbaren Zahlengruppen erzeugen.
- Detektor darf `NICHT GEFUNDEN` ausgeben; es gibt keinen vorgegebenen Trefferpunkt im Livebild.
- Mehrere Kandidaten und Hintergründe (bunte Bilder, Lampen, Fernseher) aktiv als Negativbeispiele testen.

### E3. Stufe 2: Positionierung / automatische Bildoptimierung

- Gefundenen Kandidaten über Frames verfolgen (Center X/Y, ROI-Größe, Ellipsenform, Drift, Sichtbarkeits-Ränder).
- Nur eine nächste Aktion: schwenken, Abstand ändern, stabilisieren, Licht anpassen. Die App kann die Kamera nicht physisch schwenken; die Texte müssen reale Nutzeraktionen bezeichnen.
- Autozoom nur bei vollständig erkannter, zentrierter Scheibe mit konservativem Rand (vorgeschlagener Entwicklungswert mindestens 10 % Puffer je Seite, real zu testen).
- Zoom mehrfach sanft verändern, Bildstabilisierung abwarten und **erneut** die Scheibe messen; niemals genau eine `postDelayed(1000)` als Gütenachweis.
- Schärfe, Beleuchtung und Perspektive **innerhalb der Scheiben-ROI**, nicht als Ganzbild-Durchschnitt messen.
- Lichtmodus AUS/AUTO/EIN; Warnung vor Reflexionen silberner Darts.
- Bewegung aus Bildpunkt-Tracking und optional Android-Beschleunigungs-/Gyroskopsensor ableiten; Sensorik erkennt Ruckler, aber nicht automatisch die echte Kameraposition im Raum.

### E4. Stufe 3: Geometrie und automatische Feldkalibrierung

- Ein auf verschiedene Board-Designs trainierter **Board-Keypoint-Detektor** ist das Primärziel. ML Kit OCR bleibt ein Zusatzsignal, nicht die einzige Voraussetzung.
- Radiale Separationslinien, Doppel- und Triple-Ringe, Bull sowie Nummernkranz mit mehreren Frames ermitteln.
- 20er-Orientierung anhand OCR- und Segmentfolge prüfen. Sind die Zahlen nicht eindeutig lesbar, nicht einfach die Scheibe um 18° verdrehen und falsch kalibrieren.
- Objektivverzeichnung auf tatsächlich verfügbarer Kamera-Intrinsik aufbauen; andernfalls per Daten-/Kamera-Profil prüfen.
- Mehrpunkt-Homographie robust schätzen (z. B. RANSAC), Bull und Ringkreise als unabhängige Restfehlerkontrolle.
- Reprojektionsfehler pro Sektor, Ring- und Drahtgrenzen prüfen; besonders die dünnen 8-mm-Ringe.
- Perspektivgüte in **originalen Kamera-Analyse-Pixeln**, nicht in skalierten Preview- oder interpolierten Zoom-Pixeln messen; vorläufiger Grenzwert dokumentiert und später empirisch justiert.
- Kandidat muss über aufeinanderfolgende Frames stabil sein; bei Fehlzuordnung erneut schätzen, ohne modale Fehlermeldung.

### E5. Stufe 4: Sichtbare Verifikation, erst dann Freigabe

- Vollständiges Overlay mit den tatsächlich berechneten 20 Segmenten, Bull, Doppel- und Triplegrenzen unmittelbar auf **dem realen Livebild** zeigen.
- Overlay-Farben differenzieren **erkannte Ringe** von **mathematisch projizierten Hypothesen**, bis der Fit bestätigt ist.
- Mindestens zwei zeitlich unabhängige Messungen mit konsistenten Transformationen; Prüfschärfe und numerische Grenzwerte werden im Testdatensatz kalibriert.
- Geometriegrün nur bei erfüllten Prüfgates; **kein** unmittelbarer Schluss auf autonome Erkennung einzelner Darts.
- Beim erneuten Verschieben des Smartphones: Pause, automatische Re-Lokalisierung und Neuvalidierung, danach Spiel fortsetzen, ohne die Spieler noch einmal anzumelden.

### E6. Stufe 5: echte Dartspitzenerkennung (separate Entwicklung)

- Grobe Bewegung als Trigger; hochauflösende ROI als präzise Analyse; spezielles Keypoint-Modell für tatsächlichen Eintrittspunkt; zeitliche Tracking- und Plausibilitätsprüfung.
- Keine Buchung eines Schaftmittelpunktes, keiner reinen Farbänderung und keines verdeckten unbekannten Pfeils.
- Reale Ground Truth auf verschiedenen Steeldart-Scheiben, Silberpfeilen, Winkeln und Licht; messbare Konfidenz-/Fehlerraten.
- Automatik bleibt GESPERRT, bis die Kamera diese `TipProof`-Nachweise tatsächlich liefert. Unsichere Würfe in nachvollziehbare Korrektur bringen.

---

## F. GEMEINSAMER DATENVERTRAG – DAMIT ALLE SYSTEME ZUSAMMENPASSEN

**Kritischer Designentscheid:** Es gibt einen autoritativen, versionierten `CameraFrameTransform`, nicht separate ad-hoc Umrechnungen zwischen `PreviewView.bitmap`, `ImageProxy`, Touch/Overlay und Speicherung.

Pro Frame: `timestamp`, `cameraId`, `sensorImageSize`, `analysisImageSize`, `rotation`, `cropRect`, `previewRect`, `zoomRatio`, `cameraTransformId`, `focusState`, `torchState`. Daraus folgt transformierbar:

`Sensorpixel → Analysebild → View/Crop/Rotation → Overlay`  
`Sensorpixel → entzerrte Board-Ebene [mm] → Segment / Ring`

**Die Kalibrierung (`CalibrationProof`) speichert:** `boardModel`, `boardOrientation`, `homography`, `lensProfile`, `zoom`, `cameraId`, `transformId`, `reprojectionError`, `ringPixelsMin`, `stabilityEvidence`, `imageQuality` und `timestamp`. Nur eine aktuell gültige `CalibrationProof` erlaubt einen Wertungsversuch.

**Das Wurfereignis (`TipProof`) speichert:** `uniqueEventId`, `cameraFrameId`, `calibrationId`, `tipPointSensor`, `tipPointBoardMm`, `segment`, `ring`, `confidence/uncertainty`, `occlusionFlag`. Das Spieljournal nimmt ein Ereignis **höchstens einmal** an. Ein unbestätigter Kandidat wird nicht zum Score.

**Zustandsautomat:**

`SETUP_COUNT → SETUP_NAMES → SETUP_MODE → POSITION_SEARCH → POSITION_GUIDANCE → AUTO_OPTIMIZE → AUTO_CALIBRATE → VERIFY_BOARD → READY → PLAYING → REMOVE_DARTS → NEXT_PLAYER`

Pausen- und Fehlerzustände: `CAMERA_PERMISSION`, `INSUFFICIENT_VIEW`, `MOVEMENT_RECHECK`, `LOW_IMAGE_QUALITY`, `AMBIGUOUS_GEOMETRY`, `TIP_UNCERTAIN`, `OFFSCREEN_MISS`, `STORAGE_ERROR`. **Zurücksetzen nur des betroffenen Subsystems** – niemals zurück zu Spielernamen oder komplett neuem Spiel, wenn nur die Kamera verrutscht.

Alle Zustandswechsel werden UI-seitig und im Diagnoseprotokoll mit Ursache dokumentiert. Keine endlosen Pop-up-Schleifen. Keine heimliche Kalibrierung aus alten Koordinaten.

---

## G. GESAMTE OBERFLÄCHE / ALLE BUTTONS

### G1. Bildschirm für Spielerzahl

- Titel `WER SPIELT?`, acht große Kacheln 1–8; eine große Taste `WEITER`; Setup-Daten persistent.
- Keine unnötige Kamera- oder Kalibrierungsfunktion in diesem Schritt.

### G2. Namen

- Anzahl gleich der gewählten Spieler, große dunkle Textfelder, eindeutige Namen, sichtbare Eingabeschrift; `ZURÜCK`, `WEITER` feststehend.
- Bei acht Namen darf ausschließlich die Formularliste scrollen, nicht die untere Bedienleiste.

### G3. Spielmodus

- Großes dunkles Auswahlfeld; nur passende Ein-/Aus-Regeln; `ZURÜCK` und `WEITER ZUR KAMERA`; keine Namensansage vor fertiger Kameraprüfung.

### G4. Positionshilfe – wichtigste Neuerung

- Große LIVE-Rückkamera; transparenter Ring/echte Kontur; dynamischer Hilfepfeil; ein Statusstreifen; max. drei kleine Nebenfunktionen `LICHT`, `HILFE`, `ZURÜCK`.
- Auto-Kalibrierung beginnt selbstständig, sobald die Aufstellung stabil und geeignet ist.
- Keine `MANUELL 5 PUNKTE` im Vordergrund. Sie existiert in `ERWEITERTE HILFE`, für Ausnahmefälle und Diagnose.
- Bei Nichterkennung bleibt der Screen offen, gibt **eine neue konkrete Handlung** und läuft weiter, anstatt abzubrechen.

### G5. Automatische Kalibrierung/Prüfung

- Dasselbe Livebild, zusätzlich ermittelte Linien, Bull-Markierung, Ringmodell und 20er-Orientierung. Fortschrittsstatus ohne modale Dialoge.
- Nach Güteprüfung selbstständig zu Spiel wechseln; nicht vorab das erste Spiel vor dem Nutzer aufrufen.

### G6. Spielbildschirm

- Oben: Spieler und LED-Punktestände im Karella-Stil (1–8). Mitte: quadratisches Livebild oder kompakte Boardanzeige. Unten: `Letzte Würfe`, aktueller Status, `KORREKTUR`, `PAUSE` und `MENÜ` als wenige große Ausnahmen.
- Zoom/Fokus/Licht im laufenden Normalspiel **nicht** als große primäre Steuerleiste; bei Bedarf unter `KAMERA` und vollautomatisches Re-Alignment.
- Nur beim tatsächlichen Wechsel „Kevin, du bist dran!“; pro Dart ausschließlich Trefferansage. TTS-Profil Turnier/Wohnzimmer/Party und Offline-Stimmenwahl in Einstellungen.
- Automatische Dartwertung erst, wenn echte Tip-Proofs validiert sind. Ungeklärter Wurf verhindert falsch weiterlaufendes Scoring.

### G7. Spielkorrektur

- Letzten Wurf anzeigen und eindeutige Korrektur erlauben; keine neue Partie beginnen, keine alten richtigen Würfe verlieren. Bei bestätigter Korrektur SQLite-Ereignisjournal konsistent aktualisieren.

### G8. Einstellungen/Statistik

- Kameraaufstellprofil, Stimmenprobe, Ansagelautstärke, Spieldauerstatistik, Datenschutz, Debug-Export; per Menü zugänglich, nicht als laufend sichtbare Buttons.

**UI-Regel:** Alle primären Buttons mindestens 48dp, keine weißen, schlecht lesbaren Spinnerflächen, keine schwebenden Dialoge bei häufiger Kamera-Nachprüfung, nutzbar auch bei aktivierter großer Android-Schrift.

---

## H. FACHLICHE KOMPATIBILITÄT / REGELN / SPRACHE

- Die vorhandene 17-Modi-Engine bleibt unverändert, bis jede Erweiterung durch Referenztests nachgewiesen ist.
- Spieleinrichtung wird unabhängig vom Kamera-Zustand gespeichert; ein Kamera-Neustart zerstört die Namen nicht.
- Speichern: getrennte Journal-Ereignisse für `GAME_STARTED`, `CALIBRATION_ACCEPTED`, `DART_ACCEPTED`, `DART_CORRECTED`, `VISIT_COMPLETED`, `PLAYER_CHANGED`, `GAME_FINISHED` mit Idempotenzschlüsseln.
- TTS: Namen genau einmal beim Start und bei tatsächlichem Wechsel; technisch bedingtes Re-Alignment darf den Namen nicht erneut ansagen.
- Optional reduzierte akustische Positionierung, um Gespräche nicht zu stören: „Noch etwas nach rechts“, „Ruhig halten“, „Kamera bereit“. Kurzer Ton statt Sprachdauerschleife.
- Keine Gesichts-/Sprechererkennung, keine Mikrofonpflicht.

---

## I. IMPLEMENTIERUNGSREIHENFOLGE MIT ECHTEN GATES

**Phase 0 – Baseline:** 0.6 archivieren, Debugbuild/Version/Hashes erfassen, vorhandene Gerätedaten sichern, gültige/ungültige Beispielbilder sammeln.

**Phase 1 – Screen Architecture:** Setup-Sequenz, eigenständiger Position-Screen, feste Kamerafenster, Karella-Design, responsive Systemleisten; UI-Gate.

**Phase 2 – Gemeinsame Kameratransformation:** `PreviewView` FIT-/ViewPort-Suchphase, Analyzer, Crop/Rotation/Zoom, Overlay, versionierter Framevertrag, kalibriertes Testgitter; mathematisches Integrationsgate.

**Phase 3 – Board-Locator:** Kontur + Ring + Segment + OCR-Hypothesen; Fehlkandidaten-Detektion; Tracking und Bereit-/Unsicherzustände; synthetischer und echter Bildtest.

**Phase 4 – Live-Positionshilfe:** Ein-Hinweis-System, statische Symbole, Pfeile, Zoom-/Belichtungsregler, Sensorstabilität, no-popup-retry; UX-Abnahmetest ohne Halterung.

**Phase 5 – Auto-Kalibrierung:** RANSAC-Homographie, Objektivprofile, 20er-Orientierung, Qualitätsmetriken und vollständiges Raster. **Kalibrierung grün ≠ Trefferautomatik grün.**

**Phase 6 – Speichersicherung:** Journal- und Restart-Korrekturen, alte Kalibrierung bei Kameraverschiebung invalidieren, kein doppeltes Scoring nach Prozessabbruch.

**Phase 7 – Präzise Tip-Erkennung:** Spezialisierter, lokal integrierter Keypoint-Detektor, reale annotierte Daten, Unsicherheitsmessung und robuste temporale Prüfung.

**Phase 8 – Autonomer Spieleabend:** TipProof mit VisitCoordinator verbinden, echte Dartentnahme, Spielerwechsel, Namenansage nur beim Wechsel, Offline-Moderator, Miss-/Bounce-Out-Handling.

**Phase 9 – Regression:** Alle 17 Modi, 1–8 Spieler, Update 0.6→0.7, Gerätebreiten, Nachtlicht, silberne Darts, Rotations-/Zoomwechsel, CPU-/GPU-Wärme, Akkulaufzeit.

**Phase 10 – Release:** Signierte AAB, reale Datenschutz- und Store-Gates. Kein Market Release bei fehlender Dartspitzenvalidierung.

---

## J. VERTIKALE / HORIZONTALE / DELTA TESTS

### Horizontal

H01 Bildschirmgrößen: 320dp bis große Geräte, keine Scroll-Kamera, keine versteckten Buttons.  
H02 Kamera: Sensor → Preview, Analyse, Crop, Rotation, Zoom, Torch und Fokus müssen übereinstimmen.  
H03 Kandidatensuche: Dartboard vs. Fernseher, Lampen, Bilder, farbige Teppiche.  
H04 Position: der Hinweis zeigt die richtige Schwenk-/Standkorrektur; bei Nichtwissen ehrlich.  
H05 Perspektive: schräg von beiden Seiten und von unten; Bull, Ring und 20er-Sektor korrekt.  
H06 Schärfe/Belichtung: über mehrere Frames stabil, keine falschen grünen Zustände.  
H07 Text/OCR: eine, mehrere oder keine lesbaren Zahlen; keine erfundene Orientierung.  
H08 Automatischer Zoom: alle Wertungsringe mit Sicherheitsabstand sichtbar; keine Oszillation.  
H09 Drift: Handyeinstellbewegungen führen zum Pausieren/Neuprüfen, nicht zu alten Wertungskoordinaten.  
H10 Game-Engine: Regel- und Roundtrip-Tests, 1–8 Spieler, Undo.  
H11 Speicherung: Crash, Prozesskill, Update, Recovery, Ereignis-Deduplikation.  
H12 Sprache: Name nur beim Wechsel; mehrere deutsche Stimmen soweit installiert; keine Endlosschleifen.

### Vertikal / Ende zu Ende

V01 2 Spieler → Namen → 501 → Handy niedriger Tisch → Guide → grüne Kalibrierung → Spielansicht, ohne wiederholtes Tippen.  
V02 Kein Board im Bild → Suchstatus bleibt offen → Scheibe erscheint → automatischer Fortschritt.  
V03 Teilweise abgeschnittenes Board → konkrete Korrektur → kompletter Sichtbereich → richtige Orientierung.  
V04 Unschärfe/silberne Darts/Glanz → nicht falsch grün → Licht/Fokus verbessern → erneute Messung.  
V05 Handy leicht verrutscht im Spiel → Scoring pausiert → neue Kalibrierung → Fortsetzung derselben Partie.  
V06 Extreme Perspektive → keine Freigabe → alternative Position; keine falschen Punkte.  
V07 Normale Drei-Dart-Aufnahme → jede Spitze richtig → Spielerwechsel nach sicherer Entnahme → Name genau einmal.  
V08 Unsichtbarer Fehlwurf/Bounce-Out → keine erfundene Zahl, keine automatische Spielerweitergabe.  
V09 App-Kill/Neustart und Android-Update → gleiche Spieler, gleicher Score, kein Doppelwurf.  
V10 8 Spieler mit Namen und Party-TTS → lesbarer Screen, Ansagefolge korrekt, kein UI-Sprung.

### Delta 0.6 → nächste Version

D01 Neu: Live-Aufstellhilfe vor Kalibrierung.  
D02 Neu: kontinuierlicher Board-Locator statt One-Shot-OCR.  
D03 Neu: FIT_CENTER-Suche und einheitlicher Pixel-Transform statt blindem Screenshot-Skalieren.  
D04 Neu: selbstständiger Positions-/Zoom-/Fokus-/Licht-Regelkreis.  
D05 Neu: geometrische Mehrpunktvalidierung und real sichtbares Segmentraster.  
D06 Geändert: Setup startet **kein** Scoring und keinen Spieleraufruf vor Kamera-READY.  
D07 Geändert: Kamera-Revalidierung bewahrt Partie und Spielernamen.  
D08 Behalten: Engine, Undo, Offline-TTS, SQLite-Legacy-Migration; Regression messen.  
D09 Weiter offen: echte automatische Dartspitzen-Ground-Truth bis nach Implementation.  
D10 Freigabe: keine bloßen Evidence-Dateien ohne Geräte- und Testprotokolle als PASS akzeptieren.

**Akzeptanzbedingungen:** Jede Phase hat reproduzierbare Tests, Screenshots, echte Geräteprotokolle, Fehlerraten und explizites PASS/FAIL. 100 % grüne *Gates* kann man nach vollständiger Prüfung anstreben; eine universelle 100-%-Treffererkennung bei jedem physikalischen Fall ist nicht garantierbar.

---

## K. RISIKEN, FALLBACKS UND OFFENE FORSCHUNGSFRAGEN

1. **Geringe Scheibengröße**: Hohe digitale Zoomstufen erzeugen keine verlorenen Bilddetails. Es muss früh erkennbar sein, ob die Kamera überhaupt genug echte Pixel liefert.
2. **Reflexionen der Stahlspitzen**: Gleichmäßige diffuse Beleuchtung kann besser sein als direkter Torch; Aufnahme aus mehreren Belichtungen evaluieren.
3. **Extrem von unten**: Projektive Entzerrung korrigiert kein stark verdecktes Segment. Keine Freigabe für nicht sichtbare Felder.
4. **Alle aufgeklebten Ziffern nicht lesbar**: Vollautomatische Segmentorientierung kann unentscheidbar sein. Optionale einmalige „20 oben“-Orientierung als **Notfalllösung** zulassen; keine fünf Punkte verlangen.
5. **Linsenwechsel/optische Stabilisierung**: Android kann Bildausschnitt verändern. Kamera-ID, FOV/Crop und Kalibrierungsfingerprint prüfen.
6. **Zahl der Fehlwürfe**: Eine reine Board-Kamera kann Abpraller/Offscreenwürfe nicht immer erkennen; separate optionale Ereignisquelle erforschen, keine verpflichtenden Extras.
7. **Dartkörper statt Spitze**: Richtige Einschlagposition ist ein 3D-Objekt-Schätzproblem; Keypoint plus temporale Sequenz, nie nur Homographie eines Schaftpunktes.
8. **CPU/GPU-Last**: Adaptive Analyse-Frequenzen, ROI, thermische Warnung, keine Hochauflösungs-Vollbild-Inferenz in jedem Frame.
9. **Nutzer ohne Halterung**: Standsicherheit ist Voraussetzung; die App erkennt Bewegung, stabilisiert aber nicht physisch.
10. **API-/Modelllizenzen**: Nur legal und offline verwendbare ML-Bibliotheken/Datensätze; keine stillen Cloud-Abhängigkeiten.

---

## L. BELEGTE TECHNISCHE QUELLEN / PRIMÄRQUELLEN

- Autodarts Lens: Live-Geräteaufstellung und klare Anweisungen bei abgeschnittener Scheibe/zu steilem Winkel: https://docs.autodarts.com/getting-started/detection/lens/
- Autodarts DIY: Notwendigkeit vollständiger Sicht auf die Pfeile: https://autodarts.diy/getting-started/camera-positioning/
- Dartsmind: Ein-Gerät-Autoscoring als Herstelleransatz; Hardware-/Licht- und Winkelabhängigkeiten: https://www.dartsmind.com/ und https://www.dartsmind.com/index.php/faq/
- DeepDarts, CVPR 2021: Keypoints und perspektivische Einzelkamera-Kalibrierung: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/html/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.html
- Google ML Kit bundled Offline OCR und Auflösungseinfluss: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- CameraX Preview/ViewPort vs. Crop: https://developer.android.com/reference/kotlin/androidx/camera/view/PreviewView.ScaleType.html
- CameraX Transformation: https://developer.android.com/media/camera/camerax/transform-output
- CameraX Zoom/Torch/Focus/Exposure: https://developer.android.com/media/camera/camerax/configuration
- Android Sensorik: https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion
- OpenCV robuste Homographie/RANSAC: https://legacy-docs.opencv.org/4.x/d9/d0c/group__calib3d.html
- Android Touchziele ≥48 dp: https://support.google.com/accessibility/android/answer/7101858
- Android adaptive Layouts: https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views
- Tatsächlicher DartVision-0.6-Quellstand in `DartVision_LIVE_0_6_AUTO_KALIBRIERUNG_PERSPEKTIVE.zip` und dokumentierte Samsung-Fehler aus dem Projektgespräch.

**Quellenabgrenzung:** Herstellerseiten belegen deren dokumentierte Funktionen, nicht die Genauigkeit von DartVision. Die hier vorgeschlagene UX, Datenarchitektur und Entwicklungsreihenfolge sind technische Entwurfsentscheidungen. Sensitivitäten, Bildqualitätswerte und Erfolgsschwellwerte müssen mit echtem Bildmaterial überprüft werden.

---

## M. FINALE ENTSCHEIDUNG / BEGINN DER ENTWICKLUNG

Version 0.7 wird **nicht** zuerst als weiterer aufwendiger Menüscreen gebaut. Ausgangspunkt wird der geschlossene Ablauf `Aufstellen → Echtzeit-Hilfe → selbstständiges Erkennen → Zoom/Fokus/Licht → Perspektive/Orientierung → erkennbar richtige Ringüberlagerung → READY`.

**Nur wenn dieser Ablauf reproduzierbar aus realen Wohnzimmerpositionen funktioniert**, ist der nächste Schritt die automatisch buchende Dartspitzenerkennung sinnvoll. Ohne nachgewiesene Dartspitzen-Güte bleibt Market Release ROT und die manuelle Korrektur sichtbar als Rückfallebene.

**Planstatus:** Vollständige Neubewertung und Integrationsplanung abgeschlossen. **Keine Änderungen an der 0.6-App in dieser Planungsphase vorgenommen.**
