# DARTVISION LIVE – ULTIMATIVER GESAMTMASTERPLAN 0.5 / REVISION 3

**Datum:** 22.11.2026  
**Basis:** überprüftes Android-Quellpaket `DartVision_LIVE_0_4_Kalibrierung_und_Speicherfix.zip`, freigegebener Plan `DartVision_LIVE_0_5_MASTERPLAN_FREIGEGEBEN.md`, reale Rückmeldungen aus dem Samsung-Test und Referenzfoto des Karella E-Master.  
**Dokumentart:** Architektur-/Umsetzungs- und Abnahmeplan, **kein Implementierungsnachweis**.  
**Freigabe:** Alle elf vom Nutzer genehmigten Planpunkte bleiben erhalten. Ergänzung „möglichst kein Berühren beim Spielen“ und die ausdrückliche Korrektur: **KEINE Personen-, Gesichts-, Sprecher- oder Stimmerkennung. Ausschließlich eingetragene Namen werden aufgerufen.**  
**Market Release:** **ROT** bis die unten dokumentierten Gates anhand realer Nachweise bestanden sind. Bestehende Projekte und gespeicherte Daten bleiben unverändert, solange nicht gesondert eine Implementierung beauftragt wird.

## 1. Produktvertrag – was die Anwendung leisten soll

DartVision ist ein **offlinefähiger Steeldart-Automat für zu Hause**: Smartphone sicher seitlich und/oder tiefer als die Scheibe auf einem Tisch/Hocker/Stuhl abstellen, Spiel und Spieler einmal einrichten, Scheibe automatisch erkennen und kalibrieren, danach die Partie ohne ständige Bedienung führen. Die App erkennt Darts am **Einschlagpunkt**, berechnet gemäß aktivem Regelprofil, bucht jeden Wurf höchstens einmal, speichert transaktionssicher, spricht Treffer/Punktesummen und den nächsten **eingetragenen** Namen aus und erkennt die Entnahme der Pfeile. Die Benutzeroberfläche ist ein eigenständig gestalteter, Karella-E-Master-inspirierter elektronischer Dartautomat, **keine Nachbildung des Markenlogos oder unveränderte Übernahme des Automatenbilds**.

Pflichtfunktionen: 1–8 Spieler, 17 bestehende Modi als erhaltener Ausgangsbestand, schrittweise belegte Ergänzung herstellerspezifischer Spielvarianten und Turniere (Legs/Sets/Teams); vollständige deutsche Offline-TTS; Turnier/Wohnzimmer/Party-Moderation; lokale Spielhistorie; Punktkorrektur/Undo; Kameralicht, Zoom, Fokus, Belichtung und Bildqualitätsprüfung nach Gerätemöglichkeiten; eigenständige Bedienoberfläche für Spiel/Kalibrierung; manuelle Notfallbewertung. Kein Internetzwang, kein Abo, keine verpflichtende Zusatzhardware.

**Namen:** Die Eingaben „Kevin“, „Sascha“, „Christian“ werden in Spielreihenfolge vorgelesen: „Kevin, du bist dran“. Keine biometrische Identifikation, keine Zuordnung über Gesicht/Stimme, keine Personenprofile. Die optionale lokale Erkennung einzelner **Sprachbefehle** ist ausschließlich eine Eingabemethode und darf keine Sprecheridentität ableiten. Mikrofon standardmäßig AUS und für den normalen Ablauf nicht notwendig.

**Ehrlichkeitsgrenze:** Bei offscreen gelandeten Pfeilen, Bounce-Outs, unsichtbaren Spitzen oder starken Verdeckungen fehlen einer einzigen Kamera mitunter die nötigen Informationen. 100% korrekte vollautomatische Bewertung bei beliebigem Winkel, Licht und Wurfverhalten kann nicht zugesichert werden. Darum explizite Betriebsgrenzen, Konfidenzprüfung und ein sicht-/hörbarer Zustand `UNCERTAIN`, niemals geratene Treffer/Nullwürfe. „No Touch“ ist verbindliches Ziel im validierten Normalfall, **keine Garantie für jeden Sonderfall**.

## 2. Zweifacher technischer Gegencheck – tatsächliche Quelllage

### Durchgang A: Implementations-/Funktionsprüfung der 0.4-Dateien

| Befund | Codebasis 0.4 | Verbindliche Konsequenz |
|---|---|---|
| Scrollender Gesamtbildschirm | `MainActivity.kt`: `ScrollView` umfasst Kamera und alle Bedienelemente | Globale ScrollView vollständig auflösen, feste responsive Bereiche |
| Kamera quadratisch nur als Widget | `SquareCameraFrame`, `PreviewView` FILL_CENTER | Keine Verdrehung/Streckung oder Abschneidung der Scheibe; Anzeige-, Crop- und Analysekoordinaten gemeinsam testen |
| Bestätigung pro Kalibrierpunkt | `CalibrationSession.confirm()` bereits vorhanden | Im **eigenen** fixen Kalibrierungsbildschirm bewahren; große Knöpfe/Fadenkreuz/Lupe |
| Bildänderung statt Pfeilspitze | `DartCandidateDetector.kt` 160×120 px, größte Bewegungsregion | Als groben Ereignisdetektor behalten, nicht als Hit-Scorer verwenden |
| Manueller Spielablauf | Nach `throwDart` Hinweis und Referenzrücksetzung, explizites `nextPlayer()` | Autonomer, persistenter Zustandsautomat mit genau-einmal-Buchung |
| Kamera nur Standard-Back-Lens | `startCamera()` ohne Torch-/Zoom-/Fokus-/EV-Regelung | Capability-basierte CameraX-Steuerung neu einführen |
| Einfache Kalibrierung | `BoardGeometry.kt`: Vierpunkt-Homographie und zusätzliche Bull-Mitten-Heuristik | Mehrpunktkalibrierung, Objektivkorrektur, Fehlerprüfung und Board-/Wire-Unsicherheiten |
| Speichertechnik | `GameStorage.kt`: JSON/SharedPreferences, `.commit()`, Vorversion | Bei Erstladen Fehler explizit behandeln; Migration auf Room/SQLite mit Ereignisjournal testen |
| Datenverlustrisiko | `onCreate` kann bei Ladefehler Default-Spiel setzen; `onPause` ruft `persist()` | **Kein Überschreiben** nach Ladefehler, Recovery-Modus, gesonderte Validierung |
| Sprachausgabe | `TextToSpeech.QUEUE_FLUSH` | priorisierte Queue, Namen-Aussprache, Ausgabekontrolle bei Party/Musik |
| Portrait fixiert | `AndroidManifest.xml: screenOrientation="portrait"` | Zuerst Portrait-A55 optimieren; Rotation/anderes Format gesondert prüfen |
| Spielkatalog | `GameMode` hat 17 Einträge, nicht alle Varianten eines Karella-Automaten | 17 vorhandene Modi regressionsfest machen; Regelprofil exakt dokumentieren |
| Gate-Skript | `release-gate.ps1` akzeptiert Vorhandensein einer Textdatei mit `VERIFIED...` | automatisch erzeugte Artefakte, reproduzierbare Messdaten, Prüferidentität und stichprobenartige unabhängige Verifikation |
| APK | Ein lokaler Nutzer-Build von 0.3 war erfolgreich; die 0.4-Gerätefreigabe ist nicht belegt | Neuer APK/AAB-Build und erneuter Geräteabnahmetest erforderlich |

### Durchgang B: Realitäts-/Machbarkeitsprüfung

- **Scheibe seitlich von unten:** Projektive Geometrie der **Scheibenebene** korrigierbar, die 3D-Ausdehnung von Schaft/Flight aber **nicht** durch eine Homographie wegzurechnen. Die **Berührstelle der Spitze** an der Scheibe muss zuerst gefunden werden.
- **Silberne Darts:** Oberflächenfarbe allein ungeeignet; Konturen, Zeitdifferenz, Keypoints, Achse/Schattierung und lokale Bildqualität kombinieren. Reflexionen durch Torch können Erkennung sogar verschlechtern.
- **Bilddetails:** Volles HD im Kamerabuffer garantiert weder ausreichende Board-Pixel noch optischen Zoom; tatsächliche Pixel/mm bei verwendetem Blickwinkel und Zoom erfassen. Kein 100%-Versprechen aus 50-MP-Sensorwerbung.
- **Quadratische Darstellung:** Der Nutzer wünscht Breite=Höhe. Wenn ein FILL_CENTER-Crop Scheibenteile abschneidet, **FIT_CENTER/Letterboxing innerhalb des quadratischen Fensters** verwenden; Kamera-Rohdaten vollständig analysieren. Niemals die Scheibe zur Kreisform dehnen.
- **Vollbild auf kleinen Displays:** Der feste 1:1-Bereich plus Knöpfe passt nicht auf beliebig große Displays, Fontskalierung und Tastatur. Dynamisches Layout mit Min-/Max-Höhen; Buttons müssen gleichzeitig sichtbar bleiben, notfalls Kamera verkleinern oder Bedienelemente als Seiten-/Overlay-Menü organisieren. **Kein vertikales Scrollen des Kamerabilds.**
- **Spielende nach drei Darts:** Sichtbare Dartanzahl entspricht nicht zwingend tatsächlicher Wurfanzahl. Nur sichere Ereignisse zählen; unsichtbare Fehlwürfe verlangen zusätzliche unabhängige Evidenz oder pausierte Korrektur.
- **Dauerhafte Spracheingabe:** Androids allgemeiner `SpeechRecognizer` ist nicht für ununterbrochene Erkennung vorgesehen; optionale lokale Befehle gesondert evaluieren, standardmäßig deaktivieren und nicht als unverzichtbare Automatik voraussetzen.
- **Android-Hardware:** Zoom/Torch/EV/Fokus nur verwenden, wenn jeweilige Kamera sie tatsächlich unterstützt; Kamerawerte können nach Lifecycle-Neustart zurückfallen, daher erneut anwenden und Kalibrierung revalidieren.
- **Partyumgebung:** Gespräch/Musik beeinträchtigen ASR und Ansagen. TTS-Prioritäten, Lautstärke, Audiofokus, Pausen und eindeutige Wiederholung prüfen. Keine Spieleridentifikation aus Ton.
- **No-Touch:** Kein Tastenanschlag pro sicherem Wurf. Ein ungeklärter Fall darf nicht stillschweigend automatisch korrigiert werden.

## 3. Konkretes Design – Karella E-Master als Referenz

**Optik:** Eigenes DartVision-Branding, tiefschwarzes Automatengehäuse, mattes Anthrazit, kantige rote Tasten mit Chrom-/Stahlrahmen, LED-Rot/LED-Grün für Punktestände, hellweiße Beschriftung und sparsame Blau-/Grüntöne des Referenzboards; sieben-Segment-Optik für Zahlen, kontrastreiche Schrift für Namen. Keine Übernahme der Herstellerlogos, keine Münzschlitz-Funktion ohne Spielbedarf. Die echten Kamerafarben bleiben unmanipuliert.

**Bildschirm A – Start/Setup:** Letztes Profil, Spieler (1–8) eingeben/aus gespeicherten Namen auswählen, Modus und Regeln/Teams/Legs-Sets wählen, Sprecherprofil `Turnier | Wohnzimmer | Party`, Lautstärke, „Spiel starten“. Beim nächsten Abend voreingestellte Aufstellung und Spielernamen anbieten, **aber Reihenfolge bewusst bestätigen**. Sonderaktionen stehen unter „Einstellungen“, nicht auf der Hauptspielfläche.

**Bildschirm B – Aufstellen:** Kamera-Test, Board-Finder und Sicherheitsprüfung, Aufstellanweisung (Smartphone seitlich außerhalb Wurfbereich), automatisch kompatible Rückkamera, Fokus/Belichtung, Bildqualität, Torch AUS/AUTO/EIN, Autozoom, ggf. manuelle Zoomkorrektur. Rot/Gelb/Grün der Aufnahmequalität bezieht sich nur auf tatsächlich gemessene Merkmale, nicht auf unbewiesene Erkennungsgenauigkeit. Aufstellprofil lokal speichern, bei Veränderung nicht blind weiterverwenden.

**Bildschirm C – Kalibrierung:** **Eigenständiger fester Screen**, oben „Kalibrierung [Schritt/Status]“, quadratische Live-Vorschau oder eingefrorenes hochauflösendes Bild, frei verschiebbares Fadenkreuz, abseits platziertes Lupenfenster, große 48dp+-Pfeiltasten/Schrittweite, **großer fixierter „DIESEN PUNKT BESTÄTIGEN“**-Button und „Zurück/Abbrechen“. Jeder Punkt wird einzeln bestätigt. Reihenfolge bei manueller Fallback-Kalibrierung: D20 oben, D6 rechts, D3 unten, D11 links, Bull-Mitte. Eine korrigierte Stelle darf nicht erfordern, alle anderen neu zu setzen. Die Auto-Kalibrierung versucht den Ablauf ohne Berührung, zeigt Raster/Randabweichung und lässt Korrektur nur bei Bedarf zu.

**Bildschirm D – Live-Spiel:** Vollbild (Insets/Statusleiste sicher berücksichtigt), **kein globales Scrollen**:

1. Oben: 2 große LED-Punktestände für aktiven/nächsten Spieler; bei 3–8 Spielern wechselbare kompakte Übersicht. Aktiver Spieler mit Name und klarer Markierung.
2. Unterzeile: Modus, Leg/Set, Aufnahme, Dart 1/3 … 3/3, verbleibende Zahl/Cricket-Status.
3. Mitte: **quadratischer**, unverzerrter Kamerabereich so groß wie möglich; digitale Treffer- und Kalibrierungsmarkierungen korrekt auf das Sensorbild transformiert. Kamera-Overlay darf die echte Scheibe nicht verdecken. Optional „Zahlen-Großanzeige“ statt Dauer-Preview, Kamera läuft weiter, solange App aktiv ist.
4. Unterer fixer Status: `BEREIT | WURF | WERTUNG | PFEILE ENTFERNEN | NÄCHSTER SPIELER | PAUSE/UNKLAR`. Trefferfolge der Aufnahme als kleine Chips.
5. Nur drei primäre Notfallsteuerungen dauerhaft sichtbar: `PAUSE`, `KORREKTUR`, `MENÜ`. `ZOOM/LICHT` als schnell aufrufbare Overlay-Steuerung; keine Bildschirmberührung im Normalspiel.
6. Freie Bildschirmfläche wird adaptiv verteilt: Kamera im Setup/Kalibrieren priorisiert, Spielanzeige im reinen Punkte-Modus priorisiert. Keine Pflichtschaltfläche unter einer Navigation/Geste verborgen, kein Mitscrollen des Livebilds.

**Bildschirm E – Korrektur/Spielende:** Aktuelle Aufnahme mit allen Darts, ein Treffer austauschen/0 setzen, Undo/Redo, Protokolleinsicht. Bei unklarer Zuordnung Ansage „Wurf unklar – bitte korrigieren“, Score bleibt gesperrt, kein unbegründeter Wechsel. Spielende mit tatsächlichem Namen, Leg/Set und Statistiken.

**Layouts/Tests:** A55 Portrait als Referenz; kleine 360dp-Displays, Displayzoom/200% Schrift, Android-Systemleisten, Notch, Tastatur, Navigationsgesten, Dunkelmodus, TalkBack und ggf. Landscape getrennt testen. Akzeptanz: kein abgeschnittener Bestätigungsbutton, kein Scrollen der gesamten Spiel- oder Kalibrierungsansicht, effektive Touchflächen >=48dp.

## 4. Kamera-Hardware und Wohnzimmerposition

- Zwingend nur **ein** Smartphone, bevorzugt vorhandenes Samsung Galaxy A55 als Referenzgerät. Keine Halterung nötig, **aber stabile rutschfeste Ablage** außerhalb realistischer Wurf-/Abprallzonen; weder das Gerät noch Kabel dürfen gefährlich stehen.
- Aufstellprüfmatrix: unterschiedliche Tisch-/Hockerhöhen (z. B. 40–120 cm), seitliche Winkel (15–60°), Abstand (0,8–3 m), links/rechts, niedrige Beleuchtung, LED-Raumlicht, silberne Darts. **Testwerte, keine garantierte Reichweite**.
- Kamerasteuerung über `CameraX Preview`, `ImageAnalysis`, gegebenenfalls `ImageCapture` und `CameraControl`; Runtime-Abfrage der tatsächlich unterstützten Merkmale; Capability-Fallback pro Telefon.
- Autozoom auf größte **vollständig sichtbare** Scheibe mit Sicherheitsrand, niemals automatisches Nachzoomen mitten in einer Aufnahme; manuelles Feinzoom als Notfall. Zoom, Fokussierung, Belichtung und Objektivwahl sind Bestandteil des Kalibrierungsprofils. Nach Änderungen alte Transformationsmatrix nicht ungeprüft verwenden.
- `Torch AUS | AUTO | EIN`: Auto bewertet Dunkelheit und Highlights/Reflexionen; Rückspiegelungen prüfen; nicht zwanghaft einschalten. Fixierte Belichtung/AWB nach stabiler Einstellung prüfen und bei wechselndem Licht kontrolliert neu bewerten.
- Kameraanalyse zweistufig: sparsamer Trigger mit niedrig aufgelösten Frames, danach hochauflösende ROI-/zeitliche Präzisionsauswertung. Frame-Drops, Geräteerwärmung, CPU/GPU-Verbrauch und Batteriestand messen. Frontkamera bleibt keine Voraussetzung.
- Bild-/Touch-/Modellkoordinaten in **einheitlichem Sensorreferenzsystem** halten und mit den offiziellen CameraX-Crop-/Rotation-/Transformationsdaten umrechnen. Kein frei erfundenes `PreviewView`-Scaling.
- Bei Fokusverlust, Kamerabewegung, Board-Verschiebung, starker Beleuchtungsänderung oder Überhitzung **Auto-Buchen sperren** und Warnung sprechen. Kein Drift in die Punktetabelle.

## 5. Automatische Scheibenfindung und Geometrie

1. Standardscheibe als Objekt im Kamerabild lokalisieren (nicht nur Mittelpunkt erahnen).
2. Sichtbare Referenzen: äußeren Doppelring, inneren Triple-Ring, Bull, Sektorgrenzen und Orientierungszahl 20 anhand eines spezialisierten Segment-/Keypoint-Detektors prüfen.
3. Kameraobjektivverzerrung, Rotation, Cropping und Perspektive über mehrere Landmarken optimieren; robuster Fit einschließlich Ausreißerbehandlung. `H` transformiert **Punkte auf der Scheibenebene**.
4. Kalibrierungsresiduen auf mehreren unabhängigen Stellen messen; Fehlerkarte in Millimeter, insbesondere an Doppel-/Triple-Drähten. Unzureichende Kalibrierung führt zu `NICHT AUTOMATIKFÄHIG`, nicht zu erzwungenem „Grün“.
5. Kontinuierliche Driftprüfung über feste Board-Landmarken; Kalibrierung nur übernehmen, wenn Objektiv/Zoom/Ausrichtung noch passen. Profile für „Tisch links“, „Hocker rechts“ usw. lokal verwalten.
6. Manuelle fünf Punkte als Fallback, zusätzlich Wire-/Segmentfeinkorrektur. Bild einfrieren, Lupe/Schrittjustierung beibehalten; explizite Bestätigung nach jedem Punkt.
7. **Scheibe bleibt als Ellipse im echten schrägen Kamerabild sichtbar**; optional entzerrte Zusatzansicht, aber keine künstliche Kreisverzerrung der Liveaufnahme.

Mathematische Beziehung (homogene Koordinaten): `p_board ~ H · p_image`. Das gilt nur für Punkte in der Board-Ebene. Ein herausragender Schaft ist ein 3D-Objekt; er muss vor der Projektion zur **Einschlagstelle am Board** zurückverfolgt werden. Reine Segmenterkennung oder der Mittelpunkt des Schaftes wäre physikalisch falsch.

## 6. Dartspitzenerkennung – eigentliche Kernentwicklung

**Altcode nicht als echte Darterkennung etikettieren.** `DartCandidateDetector` erkennt nur geänderte Bildflächen. Geplanter zweistufiger Hybrid:

1. `FrameHistory`: Zeitpuffer und Referenz des bislang unveränderten Boards; Zeitstempel konsistent, ringförmiger Speicher.
2. `MotionGate`: stabiler Szenenwechsel vs. Schatten/Hand/Kamera-Wackeln unterscheiden.
3. `BoardROI`: im entzerrbaren Boardbereich relevanten hochauflösenden Bildausschnitt bestimmen.
4. `ObjectAndTipModel`: spezialisierte lokal ausgeführte KI-Keypoints für Schaft, Spitze/Kontaktstelle und Board-Landmarken; Trainingsdaten in realen Positionen.
5. `TemporalTracker`: Einzelereignisse über Vorher-/Nachher-Bilder, neue vs. vorhandene Darts, verdeckte Spitzen, Entnahme erfassen.
6. `GeometryScorer`: nur nach tatsächlich lokalisiertem Einschlagpunkt auf Board-Ebene auf 1–20, Single/Double/Triple/Bull/Miss abbilden.
7. `UncertaintyEstimator`: Unsicherheit in **mm und Feldübergangswahrscheinlichkeit** statt nur frei gewählter KI-Prozentzahl; Nähe zum Draht und widersprüchliche Modelle berücksichtigen.
8. `DecisionGate`: nur bei validierter Zuverlässigkeit automatisch buchen, sonst `UNCERTAIN` + einfache Korrektur. Keine Doppelbuchungen trotz Standbildern/Handbewegungen.
9. `TruthRecorder` optional: freiwillige, lokal gespeicherte Diagnose-Sequenzen und dazu manuell verifizierte Ground-Truth-Werte. Keine automatische unbegrenzte Videoarchivierung.

**Datensatz:** mindestens 3.000 unabhängig gelabelte reale Wurfereignisse als initiale Zielgröße, zusätzlich genügend gezielt erhobene Sonderfälle (offscreen, Bounce-Out, verdeckte Spitzen, silberne reflektierende Pfeile, schwaches Licht, unterschiedliche Breiten/Winkel). Strikt getrennte Spieler-/Setup-/Licht-Splits für Training, Validierung und blindes Testset. Nicht nur Gesamtquote, sondern stratumspezifische Fehlerraten, Konfidenzintervalle und Fehlerbilder berichten.

**Abnahmeziele (noch nicht erreicht):** >=99,5 % korrekt unter den **automatisch gebuchten** Treffern und >=95 % automatisierbar unter allen **Würfen des definierten und getesteten Betriebsbereichs**; keine stillen Doppelbuchungen oder falschen Spielerwechsel im Abnahmesatz. Endliche Tests beweisen keine universelle 100%-Garantie. Die Entscheidungsschwellen werden erst nach realem Datensatz und Kalibrierung der Konfidenz festgelegt.

## 7. Vollautomatische Spielsteuerung – No-Touch-Zustandsmaschine

**Spielerdaten:** Nur eingegebener `displayName` (z. B. Kevin) und optionaler `spokenName` für die Aussprache. Aktiver Spieler = definierte Turn-/Leg-Reihenfolge, niemals biometrisch geschätzt.

Zustände:
`SETUP → BOARD_SEARCH → CALIBRATION_VALIDATION → READY → THROW_DETECTED → SETTLING → TIP_LOCALIZATION → VERIFIED_HIT → COMMIT_SCORE → SPEAK → READY` (bis drei zuverlässig gezählte Würfe oder regelbedingter Abschluss) `→ VISIT_COMPLETE → WAIT_DART_REMOVAL → BOARD_CLEAR → NEXT_PLAYER → READY`.

**Beispiel:** „Kevin, du bist dran.“ → erster Dart: „Triple zwanzig“ → zweiter: „Einfach fünf“ → dritter: „Doppel zehn“ → „Kevin, fünfundachtzig Punkte. Bitte Pfeile ziehen.“ → nach nachgewiesener Entfernung und ruhiger Scheibe „Sascha, du bist dran.“ Alles ohne Touch **bei verifizierten normalen Würfen**.

**Sicherheitsinvarianten:**
- Jede beobachtete Wurfereignis-ID höchstens einmal in derselben Partie buchen (`gameId`, `visitId`, `throwId`, Kameraereignisfingerprint / Deduplication).
- Punkteänderung, Spielerzuordnung, Undo-Historie, Aufnahmezustand und Ansageauftrag in einer Datenbanktransaktion festschreiben; keine Ansage vor erfolgreichem Commit.
- Spielerwechsel nur bei bekannter regelgerechter Aufnahme-Endbedingung **und** bestätigtem Entfernen der Darts. Bei Finish/Bust spezielle Regelwege.
- Keine automatische Schlussfolgerung „3 Darts“ allein aus 3 sichtbaren Schäften oder einer Pause; Bounce-Out/Offscreen müssen erkannt **oder als ungeklärt markiert** werden.
- Entnahme einer vorhandenen Spitze / Hand vor Scheibe ist kein neuer Treffer.
- Bei Licht-/Zoom-/Kameraänderungen oder nach Prozessneustart Wiedereinstieg zunächst im **Revalidierungszustand**, ohne erneute Buchung bereits vorhandener Darts.
- Bei unklarer Wurfanzahl keine automatische Nullbuchung und kein stiller nächster Spieler.

**Konfliktlösung ohne ständiges Tippen:** normaler erkannter Wurf automatisch; bei Ausnahme „Wurf nicht sicher erkannt“ mit deutlicher Ansage. Optional kurzer, ausdrücklich aktivierter **lokaler** Sprachbefehl „Fehlwurf“, „Wiederholen“, „Aufnahme Ende“, „Pause“/„Weiter“; wenn Sprache nicht verfügbar oder Partygeräusch zu hoch, große Notfalltaste. Weder Gesicht noch Sprecheridentität ermitteln. Allgemeiner Android `SpeechRecognizer` ist nicht als dauerhafter Always-On-Listener ausgelegt; separate zulässige Offline-Wakeword-Technik wäre unabhängig zu evaluieren, nicht blind als Voraussetzung einzuplanen.

## 8. Party-Moderator und deutsche Namensansagen

- Drei Profile: `Turnier` = kurze Faktenansagen, `Wohnzimmer` = locker, `Party` = gelegentlich humorvoll. Optional Humor aus, einstellbare Häufigkeit, niemals beleidigend oder unpassend, niemals wichtigere Ansagen übertönen.
- Pflichtansagen: „[Name] ist dran“, Treffer, Aufnahmegesamtpunkte, Bust, Checkout, Dart ziehen, Unsicherheit/Kameraproblem, Leg-/Set-Sieg und Spielende. Namens- und Score-Anzeige konsistent.
- Aussprachevorschau bei der einmaligen Namenseingabe; lokaler `spokenName`, keine automatische Biometrie.
- Priorisierte TTS-Queue: höchste Stufe für Fehler/Unsicherheit und Spielerwechsel, danach Scores, dann Humor. Mehrfachduplikate entfernen. Android AudioFocus/`CONTENT_TYPE_SPEECH` beachten, TTS-Status und Sprachausgabe testen, Ausgaben nicht unbemerkt verwerfen.
- Offline verfügbare deutsche TTS-Stimme verifizieren; bei fehlender Stimme klarer Hinweis. Keine verpflichtende Internet-TTS.
- **Mikrofon/Sprachbefehle separat, opt-in** mit `RECORD_AUDIO`-Berechtigung; beim Abschalten keine Aufnahme. Bei Party-Musik keine verbindlichen Spielzustandsänderungen aus unklaren Sprachsignalen.

## 9. Regeln, Spiele und Steeldart-Abgrenzung

- Bestehende 17 auswählbare Modi erhalten: 301, 501, 701, 901, 1101, 1501; Cricket, Cut-Throat, Cricket ohne Punkte; Shanghai 1–7, Half-It 20–15/Bull, Count-Up 8 Runden, Around the Clock/Double/Triple, Baseball 9 Innings und Bull Challenge 8 Runden. Das sind **17 Menüeinträge**, nicht 17 unabhängig zertifizierte Turnierregelwerke.
- Regel-Kern von Kameradetektion strikt trennen; `Hit` enthält verifizierte Ring-/Sektordaten plus Ground-Truth-/Konfidenzquelle und einzigartige Event-ID.
- Karella E-Master-Regelprofil anhand der **konkreten** Geräte-Bedienungsanleitung vollständig erfassen: Varianten, Bull-Regeln, Start/Ende, Round/Turn, Team und Sondermodi; Softdart-Hardware ist **nicht** die Wertungsgeometrie einer Steeldart-Bristlescheibe.
- Legs/Sets, Best-of, Checkout-Empfehlungen, Average, Tagesstatistik, Wurfsummen und Spielerreihenfolge als eigenständige, testbare Module.
- Regelsimulation über Grenzfälle und Vergleichstabellen je Profil: insbesondere Double-In/Out, Master-Out, Bust, Cricket-Schlussbedingungen, Bull, Tiebreak, vorzeitiges Finish, Reihenfolge/Ende.

## 10. Crash-sichere Speicherung, Undo und Datenmigration

- Room/SQLite als lokale Quelle der Wahrheit: `Game`, `Player`, `RuleProfile`, `Visit`, `ThrowEvent`, `ScoreCommit`, `UndoAction`, `CalibrationProfile`, `AppSetting`, `SpeechQueue` bzw. passende normalisierte Tabellen.
- Atomare Transaktionen für jede Wertung, Aufnahmeabschluss und Spielerwechsel; idempotente Event-IDs verhindern wiederholte Buchung nach CameraX-Wiederholung oder Prozessneustart.
- Eventlog + rekonstruierbarer Snapshot, Undo **auch nach Neustart**, Wiederherstellung genau derselben Spieler-, Regel- und Aufnahmezustände; Korrektur eines einzelnen Darts mit nachfolgender korrekter Neuberechnung.
- Migrationspfad aus SharedPreferences/JSON der Schemas 2 und 3, zunächst lesend, Backup erstellen, validieren, erst dann auf Room umschalten. **Niemals Default-Spiel automatisch über unlesbaren Altspielstand schreiben**; Recovery-Screen mit Backup-Rettung.
- Lifecycle: Activity-Neuanlage, Force-Stop, echter Prozesskill, Gerät-Neustart, App-Update und Low-Storage testen. Test `StorageDeviceTest` aus 0.4 deckt nur neue Speicherinstanzen ab und beweist keinen Prozessneustart.
- Optionaler lokaler Export/Import von Spielen über Android-Dateiauswahl; keine Cloud-Voraussetzung. Der Nutzer kann eigene Spielstände vor Updates sichern.

## 11. Architektur / konkreter Umbau der Android-App

**Paketkennung** `de.dartvision.live` für datenverträgliche Updates erhalten; Versionsnummer und Signatur konsistent. Projekt **von NEXO getrennt** halten.

```text
app/src/main/java/de/dartvision/live/
  app/             MainActivity (nur Entry/Lifecycle), AppNavigation, DartVisionApp
  ui/setup/        SetupScreen, PlayerNameEditor, RuleSelector
  ui/placement/    PlacementScreen, CameraQualityStatus
  ui/calibration/  CalibrationScreen, CalibrationViewModel, LoupeOverlay
  ui/game/         GameScreen, LedScoreboard, CameraViewport, GameControls
  ui/recovery/     RecoveryScreen, SingleDartCorrection
  camera/          CameraController, CameraCapabilities, CameraFrameMapper,
                   CameraQualityAnalyzer, LensZoomFocusTorchController
  vision/          BoardLocator, BoardLandmarks, PerspectiveSolver,
                   TipDetector, TemporalDartTracker, UncertaintyGate
  domain/          DartsCore (bestehende Engine als Startpunkt), GameOrchestrator,
                   VisitStateMachine, RuleProfiles, EventDeduplicator
  data/            GameDatabase, DAOs, GameRepository, MigrationAdapters
  audio/           SpeechController, SpeechQueue, ModeratorProfiles
  diagnostics/     EvidenceRecorder, DeviceTestMatrix, ReleaseVerifier
```

Datenfluss: `CameraX → Frame/Quality → Board/Tip/Tracking → ConfidenceGate → GameOrchestrator → atomare DB → UI + TTS`. Kein CameraX-Callback schreibt direkt Punkte oder ändert Spieler. Eine unveränderliche UI-Zustandsquelle (`ViewModel`/`StateFlow`) hält alle Anzeigen synchron. Kameraanalyse erfolgt im Hintergrund, UI-Zeichnung auf Main-Thread.

**UI-Technik:** Bestehenden imperativen 553-Zeilen-Mix in `MainActivity.kt` schrittweise in eigenständige Screens/Komponenten auslagern. Jetpack Compose ist möglich, aber kein Selbstzweck; entscheidend sind feste adaptierbare Layouts, zuverlässige Frame-Koordinaten und testbare Zustandslogik. Bei Compose-Migration eigene Layout-Instrumentierungstests und Versionskompatibilität prüfen.

**Rückwärtskompatibilität:** Der neue 0.5-Code darf 0.3/0.4-Spielstände nicht absichtlich löschen. Alle bestehenden Tests und Neuinstallations-/Update-Tests erneut ausführen; Paket-ID beibehalten, keystore-/Signaturwechsel verhindern oder eigenen Migrationspfad erstellen.

## 12. Release- und Teststrategie (Horizontal / Vertikal / Delta)

**H – Module**: H01 Layout/Insets, H02 CameraX-Funktionen, H03 Crop/Zoom/Koordinaten, H04 Board-Landmarken, H05 Homographie/Fehlerkarte, H06 echte Dartspitze, H07 temporales Tracking, H08 regelbasierte Wertung, H09 idempotente Persistenz/Undo/Migration, H10 Ansagen/Namen/Audiofokus, H11 Privacy/Security, H12 Build/Reproducibility.

**V – End-to-End**: V01 Einrichten→Spielen→3 sichtbare Würfe→Ansagen→Entnahme→nächster Name ganz ohne Berührung; V02 Bust/Checkout vor 3 Darts; V03 Fehlwürfe, Bounce-Outs und offscreen; V04 Verdecken/Hand im Bild; V05 1/2/8 Spieler und 17 Modi; V06 Restart/Kill/Update mit Undo; V07 Kamera/Torch/Zoom/Objektiv/Rotation; V08 helle/dunkle Räume, silberne Darts, tiefe seitliche Winkel; V09 Party-Audio und offline TTS; V10 Zeit-/Speicher-/Hitze-Dauerlast.

**D – Regression gegen 0.4**: bestehende 43 lokalen Kern-/Kalibrierungschecks und 12 statischen Checks als Ausgangspunkt reproduzieren, danach erweitern. Alle 0.4-Aussagen sind historische lokale Checks, **keine** 0.5-Laufzeitfreigabe. Test der 0.4-Spielstände vor und nach Migration, Kalibrierprofil-Übernahme nur bei gültigen Geräte-/Zoommerkmalen.

**Freigabe-Gates (jeweils echter Nachweis):**

| Gate | Sperrbedingung/Erfolgskriterium |
|---|---|
| G01 Bildschirm | Jeder Pflichtknopf sichtbar, keine Bewegung von Preview beim Bedienen, A55 + kleine Displays + große Schrift |
| G02 Kamera | Freigabe/Verweigerung, Torch/Zoom/Fokus/EV, Bildqualität, Rotation und Frame→View-Koordinaten gemessen |
| G03 Aufstellung | Mindestens definierte sichere Tisch-/Hocker-Szenarien mit echtem Steeldart, keine Abschneidung |
| G04 Kalibrierung | Soll-/Ist-Positionen über das gesamte Board, Randfehler in mm, keine ungeprüften Transformationswechsel |
| G05 Hit-Erkennung | Blindes Ground-Truth-Set, automatische Präzision, Abdeckung und 95%-Konfidenzintervalle nach Winkel/Licht/Material |
| G06 Autonom | Drei sichere Würfe, Bounce-/Offscreen-Fehlerzustände, Entnahme, kein falscher Spielerwechsel |
| G07 Namen/TTS | Nur gespeicherte Namen, offline gesprochen, keine Ansageverluste bei schnellen Ereignissen/Musik |
| G08 Spiele | Exakte freigegebene Profilvarianten inklusive Legs/Sets mit automatisierten Referenzprüfungen |
| G09 Speicher | Crash/Kill/Neustart/Update/Migration/Undo und exactly-once nachgewiesen, keine verlorenen bestätigten Punkte |
| G10 Datenschutz | Offline ohne Internet, optionales Mikrofon nur nach Einwilligung, opt-in Diagnoseaufnahmen |
| G11 Stabilität | Auflösung/FPS/Temperatur/Batterie, Dauerbetrieb und reproduzierbare Crash-/ANR-Berichte |
| G12 Artefakte | signiertes APK/AAB, Hashes, reproduzierbarer Build, Play- oder andere Store-Freigaben separat |
| G13 Delta | alle früher bestandenen Tests weiterhin grün und neue Regressionen ausgeschlossen |

**Evidenzformat:** Testlauf-ID, UTC-Zeit, Gerät und Android-Version, Build-Hash, Quellcommit, Profil/Winkel/Licht/Dartart, Ground Truth, Vorhersage, Fehlermetrik, Toolversion und Prüfer/Manuell-vs-automatisch. Prüfskripte kontrollieren Artefakte und tatsächliche Testergebnisse, nicht nur den Text „VERIFIED“. Definition für „100% grün“ = alle vereinbarten Gates mit realen Nachweisen bestanden, **nicht** universelle Fehlerfreiheit.

**Stichproben/Ziele:** anfängliches unabhängiges Testset mindestens 3.000 real annotierte Wurfereignisse; mindestens 10 vollständige Normalpartien ohne Berührung, plus gezielte Sonderfalltests. Mindestens 8 Namen. Schwellen >=99,5% richtige **autogebuchte** Treffer, >=95% Automationsquote im **freigegebenen Betriebsbereich**; gesondert False-Positives/False-Switches/Bounce-Out/Offscreen, Wilson-Binomialintervalle. Unterhalb der Schwellen: Release ROT, nicht Kriterien „wegrechnen“.

## 13. Implementierungsphasen und harte Stop-/Go-Entscheidungen

**P0 – Baseline sichern:** 0.4 unverändert archivieren, lokalen Build und Testlage reproduzieren, bestehende Speicherstände sichern, Testinstrumentierung auf Samsung vorbereiten. **Go nur mit sauberem Ausgangsvergleich.**

**P1 – UI/Design:** Vollbild-/Edge-to-edge, feste Layouts, Hauptdisplay nach Referenzfarbe, kompakte Knöpfe, getrennte Kalibrierungsansicht; keine globale ScrollView. **Gate G01.**

**P2 – Persistenz vor Autonomie:** Room-Eventjournal, idempotente Buchungen, Undo/Restore/Migration. **Gate G09 vor unbeaufsichtigter Automatik.**

**P3 – Kamera/Platzierung:** CameraX Capability-Checks, Torch/Zoom/EV, sichere Position, Crop-/Sensortransformationen, Qualitätssperren. **G02/G03.**

**P4 – Auto-Kalibrierung:** Board- und Ring-Landmarken, robuste Homographie und manuelle Rückfallebene. **G04.**

**P5 – echte visuelle Trefferlogik:** temporale Frameanalyse, Modelle, Datensatz, Einschlagpunkt, Feldrand-Unsicherheit; unabhängig evaluieren. **G05.**

**P6 – autonomer Orchestrator:** state machine, eindeutige Wurf-IDs, Entnahme und Wechsel, sichere Ausnahmebehandlung; No-Touch-Test. **G06.**

**P7 – Audio und Party:** echte Namen per TTS, Aussprachehilfe, priorisierte Ansagen, optional Offline-Kommandos; keine Personen-/Sprechererkennung. **G07/G10.**

**P8 – Regelwerksvollständigkeit:** 17 Modi gegen belegte Sollregeln, Karella-Profil, Legs/Sets, Teams/Checkout/Stats. **G08.**

**P9 – harte Integrationsphase:** Android-Gerät, A55, Unterbrechungen, 1–8 Spieler, Licht, Silberpfeile, Ausfälle, Training/Test sauber getrennt. **G11/G13.**

**P10 – Marktfreigabe:** signiertes Release, privacy/quality policy, Play Console oder alternative Verteilung. Play-Console-Registrierung kann eine einmalige Gebühr auslösen; für rein kostenlose Verbreitung als signierte APK ist Google Play **nicht** zwingend nötig. **G12.**

**Kein geheimer „Parallel-Fertig“-Status:** P5/P6 bleiben experimentell, solange echte Messdaten fehlen. Es darf einen funktionierenden manuellen Beta-Modus geben, aber keinen vorgetäuschten autarken Turniermodus.

## 14. Festgelegte Grenzen / offene technische Untersuchungen

| Bestandteil | Umsetzbarkeit | Verbindliche Behandlung |
|---|---|---|
| Karella-inspiriertes Offline-UI, Namen ansagen, fixierte Screens | Technisch klar umsetzbar | Programmieren und testen |
| Punktverwaltung/17 bestehende Menümodi/Migration | Technisch umsetzbar, Regelumfang noch zu prüfen | Referenztests/Geräte-Restart |
| CameraX Torch/Zoom/Fokus/EV | Vom Android-Framework bereitgestellt, hardwareabhängig | Feature-Probes und Fallbacks |
| Perspektivenkorrektur der Board-Ebene | Mathematisch möglich bei guter Sicht und Landmarken | Board-Fehlerkarte und Transformationsgate |
| Schräger tiefer Einzelkamera-Dartspitzenkontakt | Forschungs-/Validierungsrisiko | Datensatz, spezialisierte Erkennung, Betriebsgrenzen |
| 100% Fehlerfreiheit unter jeder Wohnzimmersituation | Nicht beweisbar und physikalisch teils unmöglich | Kein entsprechendes Versprechen |
| Bounce-Out/offscreen ohne sichtbares Signal | Nicht zuverlässig aus dem Boardbild rekonstruierbar | `UNCERTAIN`, optionaler freigegebener Eingabeweg |
| Stets berührungsfreier Spielabend | Realistisches Ziel für nachgewiesene Normalfälle | Ausnahmen dürfen sichere Bedienung erfordern |
| Offline-Sprachbefehle bei Musik | Hardware/Engine/Geräuschkulisse abhängig | Optional, kein Basiskriterium für Hauptfunktion |
| Geräteübergreifende Marktreife | Erst nach Geräte- und Storeprüfungen | ROT bis evidenzbasierter Freigabe |

## 15. Noch einmal gegen die Nutzerwünsche überprüft

- [x] Namen ausschließlich eingetragen/angesagt, **keine Personenerkennung**.
- [x] Einmaliger Setup, ansonsten möglichst 0 Touchs; App moderiert Darts, Party, Gespräche.
- [x] Foto als Designvorlage: Schwarz/Rot/Blau/LED, eigene DartVision-Markenoptik.
- [x] Samsung-Vollbild, Quadratkamera, feststehende Bedienung, nicht mitschrollende Scheibe.
- [x] Touchfreundliche Kalibrierung, Lupe, Verschieben, jeder Punkt ausdrücklich bestätigt; Auto-Kalibrierung als Ziel.
- [x] Tisch/Hocker/Stuhl, seitlicher und niedriger Winkel, Schutz im Wurfbereich.
- [x] Automatischer Zoom, Kamera-Torch, Fokus, Belichtung, schwaches Licht und silberne Pfeile.
- [x] Tatsächlicher Einschlagpunkt statt bloßer Bildänderungsfläche.
- [x] Automatische Wurfzählung, Ansage, Puffern, drei Würfe, Entnahme, nächste Person.
- [x] Unsichtbare Fehlwürfe/Abpraller/Verdeckungen nicht blind raten.
- [x] Alle bestehenden Spielvarianten erhalten, Karella-Regelprofile ausdrücklich prüfen, Teams/Legs/Sets ergänzen.
- [x] Transaktionsspeicher, Undo/Redo und Migration ohne Datenverlust.
- [x] Offline, kostenlos nutzbar ohne verpflichtende Cloud/Abos; optionale Store-Gebühr benannt.
- [x] Thermik, Akku, Anruf, Kameradrift, Bildschirm-, Sprache- und Datenschutzfälle berücksichtigt.
- [x] Horizontale, vertikale, Delta- und reale Geräteprüfungen, striktes Release-Gate.

**Ergebnis dieses Dokuments:** Der Umfang ist vollständig beschrieben und sachlich nach Machbarkeit getrennt. **Die neue Version 0.5 ist dadurch noch nicht implementiert, die automatische Treffererkennung nicht validiert und der Market Release bleibt ROT.**

## 16. Primärquellen und technische Nachschlagewerke

1. Überprüfte DartVision-0.4-Quellen (lokales ZIP) und freigegebener Plan Revision 2 (beide Nutzerdaten).
2. DeepDarts, CVPR Workshops 2021, Einzelkamera-Ergebnisse: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/html/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.html
3. Autodarts Lens-Dokumentation: https://docs.autodarts.com/getting-started/detection/lens/
4. Android CameraX Konfiguration, Torch, Zoom, Focus, EV: https://developer.android.com/media/camera/camerax/configuration
5. Android CameraX ViewPort und Koordinaten: https://developer.android.com/reference/androidx/camera/core/ViewPort
6. Android Edge-to-edge und Insets: https://developer.android.com/develop/ui/views/layout/edge-to-edge
7. Android Sprachsynthese: https://developer.android.com/reference/android/speech/tts/TextToSpeech
8. Android SpeechRecognizer (kein Dauerbetrieb): https://developer.android.com/reference/android/speech/SpeechRecognizer
9. Android Room Migration: https://developer.android.com/training/data-storage/room/migrating-db-versions
10. Android Architektur/Single Source of Truth: https://developer.android.com/topic/architecture
11. Google Play 2026 target API: https://developer.android.com/google/play/requirements/target-sdk
12. Google Play Entwicklerregistrierung/Gebühr: https://support.google.com/googleplay/android-developer/answer/6112435/
13. F-Droid Open-Source-Aufnahmekriterien: https://f-droid.org/docs/Inclusion_Policy/
14. Samsung Galaxy A55 5G Kameraspezifikation: https://www.samsungmobilepress.com/media-assets/galaxy-a55-5g?tab=specs
15. Karella E-Master Regel- und Gerätespezifikation (Bedienungsanleitung): https://manualzz.com/doc/68072386/karella-dartautomat--e-master--bedienungsanleitung

**Unterscheidung:** Tatsächlich beobachtete 0.4-Codeeigenschaften, Hersteller-/Forschungsquellen und zukünftige Architektur/Testerwartungen werden im Dokument bewusst getrennt. Keine Aussage über die künftige Erkennungsgenauigkeit ist bereits ein Messergebnis.
