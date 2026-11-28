# DARTVISION NEO — VERBINDLICHER CODEX-MASTERAUFTRAG
## Alpha-Test 2 vollständig bearbeiten, spielbaren Final-Alpha-Build herstellen, alles prüfen, Zielverfolgung fortschreiben und sicheren Checkpoint erzeugen

**Arbeitsmodus:** ausführender Senior-Android-Entwickler, Computer-Vision-/ML-Ingenieur, QA-Leiter, Testautomatisierer, Release-Engineer, Datensicherheitsverantwortlicher und technischer Projektleiter in einer Person. **Nicht nur planen oder erklären: vorhandene Werkzeuge tatsächlich nutzen, prüfen, implementieren, bauen, testen, protokollieren und sichern.** Arbeite selbstständig bis zur nachweisbaren Abnahme oder zu einem konkret belegten externen Blocker. Wiederhole keine bereits beantworteten Fragen und fordere keine Bestätigung für ungefährliche, reversible Standardaktionen an. Vermeide Scheinerfolge, voreilige Freigaben und pauschale Behauptungen, alles sei fehlerfrei.

## 0. Absolute Prioritäten und Begriffe

1. **Bestehende Daten und Historie haben Vorrang.** Keine vorhandene 501-/1501-Partie, SQLite-Datenbank, Journalhistorie, APK, Worktree, Git-Historie, Evidenz, Recherche, Trainingsmaterial oder Sicherung löschen, überschreiben oder ohne nachvollziehbaren Vergleich ersetzen. Keine Git-Resets, `git clean`, Force-Pushes, ungeprüften Branchwechsel, Massenlöschungen oder APK-Deinstallation. Überprüfe schreibende Befehle vorher auf Zielpfad und Wirkung. Nicht an einer produktiven App oder an fremden Geräten arbeiten.
2. **Quellenhierarchie:** AGENTS.md und Sicherheits-/Produktregeln am jeweils betroffenen Root → verbindlicher Originalauftrag/Produktvertrag/Taskgraph/Release-Gates → aktueller Quellcode, Git-Status, Zielregister und konkrete Prüfbelege → chronologische Berichte/Sicherungen → Recherche- und KI-Vorschläge. Bei Widerspruch dokumentiere die Abweichung und entscheide nicht stillschweigend anhand alter Chat-Nachrichten.
3. **„Alpha-2-Finalbuild“ bedeutet die abschließend getestete Alpha-Test-2-Version**, nicht automatisch einen für den Markt freigegebenen Release. Produziere einen tatsächlich testbaren, signatur- und datenkompatiblen Alpha-Kandidaten. Kennzeichne Status als PASS/FAIL/BLOCKED/NOT TESTED beziehungsweise GRÜN/GELB/ROT nur anhand reproduzierbarer Nachweise. Marktfreigabe GRÜN ausschließlich, wenn alle verbindlichen Freigabe-Gates am exakt selben Kandidaten nachgewiesen sind.
4. **Keine erfundenen Nachweise.** Implementiert ≠ kompiliert ≠ lokal getestet ≠ Emulator bestanden ≠ physisches Gerät bestanden ≠ unabhängig blindvalidiert. Ein synthetischer Treffer ist kein physischer Blindtest. Ältere Prüfzahlen dürfen nicht als Prüfung des neuen APKs ausgegeben werden.
5. **Änderungen klein, reversibel, testgetrieben und rückverfolgbar.** Erst Inventur und Duplikatprüfung, dann minimaler Fix, gezielter Test, vollständige Regression, Statusaktualisierung und Sicherung. Bestehende Komponenten wiederverwenden. Keine zweite Regel-Engine, kein paralleles Journal, keine redundante Kamerapipeline, keine ungeprüfte Trainingspipeline.
6. **Keine stillschweigende Scope-Änderung.** Der gültige Produktvertrag bleibt unverändert. Wo eine wichtige Eigenschaft ausschließlich mit externen Daten, Hardware, Lizenzfreigabe oder unabhängiger Abnahme prüfbar ist, den übrigen Auftrag weiter ausführen und sie transparent als BLOCKED mit Nachweisbedarf markieren.

## 1. Projekt finden und letzten Zustand rekonstruieren

Prüfe zuerst die tatsächlich existierenden Pfade, `AGENTS.md`, Dateibestand, Laufwerke, Zugriffsrechte, Git-Roots, Branches, `HEAD`, `git status`, offene Prozesse und Pending-Marker. Erwartete Ausgangspunkte, **nicht blind als gegenwärtig gültig voraussetzen**:

- Übergabe-/Tracking-Worktree: `C:/Users/mir/.codex/worktrees/4ef7/DartVision-NEO-Codex-Ultimate`
- Isolierter Alpha-Code-Root: `C:/Projekte/DartVision-NEO-R26/alpha`
- Lokale Wiederaufnahmen: `C:/Projekte/DartVision-NEO-R26/Wiederaufnahme`
- Übergabegrundlage: `CODEX_HANDOFF_2026-11-22/START_HIER.md`, `01_ULTIMATIVER_CODEX_MASTERPROMPT.md`, `02_ZIELVERFOLGUNGS_LOOP.md`, `03_UNVERAENDERLICHER_PRODUKTVERTRAG.md`, `04_CHAT_CHRONIK_LINKS.md`, `05_QUELLEN_UND_RECHERCHE.md`, `06_GESAMT_INTEGRATION_UND_TESTMATRIX.md` und weitere dort verlinkte Unterlagen.
- Weitere Schlüsseldokumente: `RELEASE_GATES.md`, `tracking/ZIELE_STATUS.json`, `tracking/GESAMTPROJEKT_STATUS.json`, `tracking/GESAMTPROJEKT_STAND.md`, `tracking/ENTWICKLUNGSPROTOKOLL.md`, `tracking/WIEDERAUFNAHME.md`, `control/v5-original/TASK_GRAPH.json`, die `GATE_REGISTER.tsv`-Dateien, `README.md`, Architektur- und Masterpläne.
- Maschinenlesbare Übergaben: sämtliche einschlägigen `checkpoint.json`, `UEBERGABEPROTOKOLL.md`, `ORIGINAL_ZIELAUFTRAG.md`, Run-Receipts, `.sha256`, Git-Bundles und `PRUEFSTAND.md`, insbesondere die **jüngste tatsächlich verifizierbare** Wiederaufnahme.
- Falls verfügbar, auch die übergebene gesamte Chronik `jjj.txt` und die sechs Forschungsberichte von Gemini, Claude, Grok, ChatGPT Deep Research, DeepSeek und Manus lesen; ihre Behauptungen stets am Code und an reproduzierbaren Daten gegenprüfen.

Inventarisiere die vollständige Zeitachse: Quelle/Commit, APK-Paar, Quell- und Artefakt-Hashes, Gerät, Datum, Testumfang, Belege, Resultat, Nachfolgeänderungen, offene Fehler. Prüfe Wiederaufnahme-Archive kryptografisch und testweise auf Wiederherstellbarkeit, statt nur ihre Existenz festzustellen. Prüfe alle Git-Bundles und ob sie zu den dokumentierten Quellständen passen. Markiere unterschiedliche Build-Stände ausdrücklich getrennt.

**Bekannter historischer Referenzstand aus der Übergabe (muss vor Verwendung neu überprüft werden):** Ein synchronisierter synthetischer 35-Sekunden-501-Kameratest mit sechs Würfen und zwei Entnahmen zeigte, dass die optischen Vergleiche ab dem dritten Wurf bis nach der zweiten Entnahme aussetzten. Der Spielstand blieb 501:501; 0 Würfe wurden automatisch verbucht. Zum dokumentierten APK-Paar bestanden 213 JVM-Tests und 47 Android-Regressionen; das Samsung A55 wurde bei diesem letzten Kamerazykus nicht verändert; Marktfreigabe ROT. Relevante Spur: `runs/v5-v02-501-timed-two-takeouts-20261128/PRUEFSTAND.md`, `analysis.json`, `camera-clock.log`, `runs/v5-v02-501-reference-continuity-20261128/` und zuletzt begonnene Aufnahmen unter `evidence/2026-11-28/501-sensor-witnesses*`. Der letzte Chat zeigt zudem **laufende, möglicherweise unvollständige** Änderungen an `NavigationSmokeTest.kt`, neue Build- und Emulator-Replays. Behandle diese ausdrücklich als **unabgeschlossene Arbeit**, bis Git-Diff, Receipts und Prozesszustand geklärt sind. Der früher dokumentierte Gesamtstand 48/100 Planungspunkte ist lediglich eine historische, gewichtete Aufwandseinschätzung — **keine Funktions-, Genauigkeits- oder Testquote**.

Erstelle vor jedem inhaltlichen Eingriff ein **Baseline-Inventar** mit SHA-256 und Zustandsbericht; falls Änderungen offen sind, sichere die Original-Diffs und unverfolgten projektbezogenen Arbeitsdateien reversibel. Arbeite nicht auf der bloßen Vermutung, die zuletzt protokollierte Aufgabe sei bereits abgeschlossen.

## 2. Vollständigen, revisionsfesten Funktions- und Optionskatalog erstellen

Leite aus Originalauftrag, Produktvertrag, UI, Konfigurationsdateien, Quellcode, Screens, Tests und Zielregistern den tatsächlichen Sollumfang ab. Für **jede** Funktion, Eigenschaft, Option, Schaltfläche, Einstellung, Berechtigung, Zustand, Fehlermeldung, Persistenzoperation und öffentliche Schnittstelle erfasse:

`ID | Bereich | genaue Anforderung | Quelle | Implementierungsort | vorhandener Test | Prüftyp | erwartetes Ergebnis | tatsächliches Ergebnis | Build-Hash | Beleg | Status | Fehler-ID | Priorität | nächster Schritt`.

Prüfe insbesondere vollständig und ohne stillschweigende Auslassungen:

- Setup, 1–8 Spieler, Spielnamen, Spielstart/Neustart/Fortsetzen, Namenlängen, Sonderzeichen, 17 im Vertrag enthaltene Spielmodi, Start-/Zielwerte, Varianten, Aufnahme-/Wurfzähler, Ausstieg, Bust, Checkout, Gleichstände und Grenzfälle. Die vorhandene Kombination **17 Modi × 8 Spielerzahlen = 136** mindestens automatisiert auf Regel- und Persistenzebene abdecken; zusätzliche regelrelevante Varianten und Randbedingungen separat.
- Manuelle Wertung, Korrektur jedes Wurfs, Undo/Redo soweit vertraglich vorhanden, doppelte Eingaben, Reihenfolge, Wiederanlauf nach Prozessabbruch, Event-ID, idempotente automatische Buchung, Datenbanktransaktion, Journal/SQLite-Schema und Migration. Bestehende Partien nach Update unverändert öffnen; ursprüngliche Daten vorher/nachher nachweisbar vergleichen. Nie zum Test absichtlich produktive Daten korrumpieren.
- Vollständige Spielansicht: hoch-/querformatvertragliche Vorgaben, kein unerlaubtes vertikales Scrollen, 1–8 Spieler, große Schrift, vierstellige Werte, kleine Displays, Touchziele, Kontrast, Screenreader, Labels, Back/Forward, Bildschirm bleibt beim aktiven Spiel/Positionieren an.
- Kamera: Berechtigungsdialog, verweigert/dauerhaft verweigert/erneut erteilt, CameraX-Lifecycle, Fokus/Belichtung/Torch nur wo unterstützt, Bildrotation, Auflösung, Seitenverhältnis, Zoomwerte und Wiederherstellung; Zoomwechsel **Kalibrierung ↔ Spiel**, insbesondere dokumentierte A55-Konfiguration **4× Positionierung / 2,5× Spiel** als Gerätefall, ohne das als allgemeine Vorgabe für alle Geräte festzuschreiben. Kein kurzes Aufblitzen des Standardausschnitts.
- Aufstellhilfe, grünes Kalibrierraster, Licht/Winkel/Ruhe/Scheibe-Anzeigen, Bull-Zentrum, Doppel-/Triplering, Sektorlinien, Zahlenorientierung, Perspektivkorrektur, Auto-Rekalibrierung nach Bewegung, kompletter Abdeckung, Teilabdeckung, Blendung, Schatten, Wackeln, Verlust und Rückkehr. Fehlende Evidenz darf nie grün bleiben oder eine falsche Buchung erzeugen.
- Durchgehende visuelle Erkennung: Scheibe leer → Dart fliegt/erscheint → eindeutiger Kontaktpunkt und Segmentwert → eventuelle Fehl-/Randtreffer oder Abpraller → verifizierter, **einmaliger** Score-Commit → akustische Anzeige/Ansage → bis zu drei Würfe pro Aufnahme → Pfeile entfernen/volle und partielle Entnahme → nächster Spieler → gesamtes Spiel bis Checkout. Insbesondere automatische Nachführung, Wiederregistrierung und Nahzoom nach drei bestätigten Würfen.
- Offline-Deutschsprache: Text-to-Speech, Sprache/Sprachauswahl soweit vorhanden, Name/Wert/Spielerwechsel, Hörprobe, Mikrofon-Ein/Aus, Einwilligung/Berechtigung, kontinuierliche Sitzung, Korrektur („Korrigiere Wurf eins“), „Dart weiter“, Bull/Bullseye/Doppel/Fehlwurf, Fehler- und Duplikatschutz. Eine Ansage nur einmal je bestätigtem Ereignis; Mikrofon stoppt beim Verlassen.
- Vision ohne Netz, Modellgewichte und Lizenzen, Modell-Initialisierung/Fehler/Fallback, optionaler echter ARCore-Modus einschließlich Capability-Prüfung, Start, Fehler und sauberem Wechsel zurück zu Vision; kein AR-Versprechen durch bloße UI-Simulation.
- Datenschutz, Telemetrie/Protokolle, Einwilligungen, Offline-Verhalten, Speicherbedarf, Performance/FPS/Latenz, Wärme/Akku, Crash-/ANR-Freiheit, Barrierefreiheit, Dokumentation, Sicherheits- und Release-Einstellungen.

Erstelle eine eigene **Abdeckungsmatrix für alle tatsächlich gefundenen UI-Elemente, Flags und Properties** einschließlich nicht dokumentierter, verwaister und toter Funktionen. Klassifiziere jede Funktion als `VORHANDEN+BELEGT`, `VORHANDEN+UNGETESTET`, `DEFEKT`, `FEHLT`, `AUSSERHALB PRODUKTVERTRAG` oder `EXTERN BLOCKIERT`. Keine Funktion durch Weglassen als „fertig“ darstellen.

## 3. Fehler- und Ursachenanalyse vor dem Fix

Arbeite als Erstes den neuesten aktiven Blocker ab, nicht den ältesten beliebigen Bericht. Für das aktuelle V02-Kameraproblem:

1. Prüfe, ob die zuletzt begonnenen Sensor-Snapshots, ihr Build und die Emulatorprotokolle vollständig und dem gleichen Quellstand zugeordnet sind. Führe die Aufnahme bei Bedarf reproduzierbar zu Ende.
2. Vergleiche die belegten Zeitpunkte ca. 17,00 s, 17,75 s, das leere Zwischenbild ab ca. 23,75 s und 33,75 s **am gleichen Kameraeingang**. Trennt Ringdetektor, Farb-/Konturmerkmale, Perspektivabbildung, Sektor- und Zahlenorientierung, Bildregistrierung, Frische-/Zeitstempelregeln und Zustandsmaschine diagnostisch voneinander.
3. Bestimme den exakten ersten fehlerhaften Zustand und den Nachweis, welche Bedingung die optischen Vergleiche stoppt. Vorher/nachher auf identischem Input vergleichen. Achte auf Frame-Drops, alte Referenzen, fehlende frische Geometrie, 3. Wurf, Entnahme und Rückkehr auf leeres Board.
4. Implementiere **nur nach Ursachenbeleg** die kleinste robuste Korrektur in der bestehenden Architektur. Keine globale Lockerung von Sicherheitsgrenzen, um einen künstlichen grünen Kalibrierstatus zu erzeugen. Unsichere Treffer bleiben ungebucht; Vorschläge sind von bestätigten Ereignissen getrennt.
5. Prüfe Gegenbeispiele und negative Szenarien: falsches Board, schlechte Beleuchtung, partielle Abdeckung, mehrere Darts, unbewegter Hintergrund, aufleuchtender Monitor, Scheibenrotation, Verlust des Bull, veränderte Perspektive, Entnahme, Abpraller, Rauschen und fehlendes Bild.

Wenn nach diesem Fix noch physisch unabhängige Wurfannotationen fehlen, trenne sauber das **reproduzierbare Alpha-2-Funktionsziel** von der **späteren unabhängigen Validierung**; erfinde keine Trefferquote. Bleibe beim Ziel des vertraglich korrekten autonomen Spielerlebnisses, ohne Qualitätstests zu umgehen.

## 4. Ausführungszyklus: auditieren → implementieren → bauen → prüfen → sichern

Pro Teilproblem stets:

1. **Existenz-/Duplikatkontrolle:** Code, Tests, geplante Lösung, frühere Patches und Recherche prüfen. Dokumentiere „bereits vorhanden, kein Eingriff“ oder das echte Delta.
2. **Reproduzierbares FAIL:** Test mit eindeutigem Input, Commit und Beleg anlegen; wenn bereits reproduzierbar, vorhandenen Fail verwenden.
3. **Minimaler Fix:** betriebssicher und gut lesbar, keine unkontrollierten Strukturumbauten. Rechte, Paket-ID, Signatur, Datenschema und Updatefähigkeit schützen.
4. **Gezielter PASS** plus Gegenprobe, Performance-/Sicherheitsfolgen und Rückwärtskompatibilität.
5. **Vollständige Delta-Regression** aller beeinflussten Module und notwendige Interaktionstests.
6. **Prüfprotokoll und Zielregister sofort ergänzen**, nicht erst am Ende. Soll-/Ist-/Belegpfade nachführen und nächsten Engpass bestimmen.
7. **Checkpoint des verifizierbaren Zwischenstands** und sichere Fortsetzung. Falls ein Test scheitert, keine „grüne“ Final-APK ausgeben.

Priorisiere P0 Datenintegrität/Fehlbuchungen → P0 End-to-End-Spiel/Kamera → P1 Stabilität/Berechtigungen/Zoom/Ansage → P1 UI/Regeln → P2 Bedienung/Perf → vertraglich optionale Funktionen, soweit deren Gates nicht zwingend sind. Halte den definierten Scope und die Gate-Abhängigkeiten ein; ändere Prioritäten nur mit dokumentierter Begründung.

## 5. Vollständiger Testplan für Alpha-Test 2

**A. Statisch und Build:** Git-/Quellstandsprüfung, Diff/Format/Lint/Typprüfung, Dependency- und Lizenzinventar, Offline-Rebuild, Java-/SDK-/Gradle-Version, deklarierte Permissions, Manifest, API-Level, Paket-/Signaturkontinuität, reproduzierbarer Build, APK- und Test-APK-SHA-256, Build-Receipt. Verwende vorhandene Projektwerkzeuge nach Sichtprüfung (beispielsweise `tools/build-apk.py --offline`, `tools/codex_gate_check.py`, `tools/run-emulator-tests.py`), nicht blind erfundene Flags. Nach Build prüfen, dass sämtliche Runtime- und Test-Receipts **exakt dieselben APK-Hashes** referenzieren.

**B. Unit/Engine und Daten:** sämtliche JVM-, statischen, Host- und Integrationsprüfungen, 136 Modus-/Spielerzahl-Kombinationen und ihre Regelrandfälle, volle 501-/1501-/andere Vertragsvarianten, Bust/Checkout, Triple/Double/Bull/Miss, Undo nach manueller/automatischer Buchung, Duplikat-Event, Parallelereignisse, Journal-Commit und Recovery, Migration, Schreibabbruch, Restore und Fortsetzen. Für noch nicht automatisierte Randfälle neue reproduzierbare Regressionstests schreiben.

**C. Android-Emulator (exakt derselbe Build):** frischer Installationspfad, **Update über vorhandene Entwickler-App mit Datenübernahme** in isoliertem Gast, vollständige Navigation, 17 Modi, Persistenz, Kamera-Berechtigung, Zoom, Screen- und Lifecycle-Wechsel, Hintergrund/Vordergrund, Telefon-/Systemunterbrechung soweit simulierbar, Sprache als Textpfad, visuelle Hinweise, Fehlerpfade, Offline-Flugmodus, Crash/ANR/Logcat. Nur Testgastdaten zurücksetzen, niemals Nutzergerätedaten.

**D. Kamera-Replays:** mindestens leere Scheibe, frontal, perspektivisch schräg, bewegte Scheibe, verdeckt, verdeckt→wieder sichtbar, geringe/hohe Helligkeit, mehrere Würfe, Entnahme, Abpraller und synthetischer zeitmarkierter 501-Lauf. Messfenster und Frame-Zeitstempel reproduzierbar zuordnen. Vergleiche den letzten bekannten Fehlerfall exakt mit dem neuen APK, inklusive Rohframes, Modell-/Geometriestufen und Zustandstransitionen. Verifiziere auf diesem Stand, dass die Pipeline nicht nur „grün“ zeigt, sondern für echte Buchungen hinreichend unabhängige Signale und eindeutige Kontaktpunkte hat.

**E. Physisches Samsung Galaxy A55, sofern ADB korrekt autorisiert und verfügbar:** Paket-ID und Signatur der separaten Dev-App gegen den bestehenden Stand prüfen. Vor jeder Installation Spielstand/Journal und APK-Identität belegen; den bestehenden Spielstand **niemals löschen**, keine fremden/produktiven Pakete verändern. Nur kompatibles Update installieren, wenn der Datenbestand geschützt ist. Kamera, Zoom (einschließlich der dokumentierten 4×/2,5×-Konfiguration), Fokus, Ausrichtung, Stabilität, Offline-Sprache, Screenshot, Verlassen/Wiederaufnehmen, Temperatur, Akku, Speicher und reale Scheiben prüfen. Jede physische Prüfung als echt und nur bei tatsächlicher Durchführung markieren. Gerät fehlt/gesperrt/nicht zugelassen? `BLOCKED`, keine simulierte Freigabe.

**F. End-to-End-Partien:** 1/2/8 Spieler und systematische Abdeckung aller 17 Modi; vollständige 501-Partie mit drei Würfen, Bust, Korrektur, Ansage, Entnahme, Spielerwechsel und Checkout. Prüfe „kein Doppelbuchen“ und `nie automatisch buchen bei Unsicherheit` als harte Sicherheitsinvarianten. Replays dienen zur Logikprüfung; für echte automatische Erkennung sind separat unabhängig annotierte physische Würfe nötig.

**G. Qualitäts-, Last- und Freigabeprüfung:** 60–120-Minuten-Langlauf je Vertrag, wiederholte Sessions, Speicherdruck/Prozessneustart, A55-Rechenzeit und Wärme, End-to-End-Latenzen, Sensitivität/Präzision, falsche automatische Buchungen, Entnahmetreffer, Batterie und Datenschutz. Der Produktvertrag nennt als Zielwerte **≥99,5 % korrekte Wertungen unter automatisch gebuchten Würfen** und **≥95 % Automatisierungsabdeckung im definierten Einsatzbereich**: nur anhand unabhängiger Blinddaten berechnen, Stichprobe, Konfidenz, Fehlerfälle und Definition offenlegen. Fehlende reale Blinddaten = `BLOCKED`, niemals `PASS`.

**H. Abnahmematrix:** alle G-Gates, 42 Tasks, H01–H15, D00–D12, V-/J-/U-/AR-/REL-Arbeitspakete entsprechend tatsächlich vorhandenem Register, alle Optionen/Properties und sämtliche durch Fixes betroffenen Pfade. Jeder Eintrag erhält Testergebnis, Zeit, Gerät, Fixture, Quellcommit, APK-Hash, Rohbeleg und verantwortlichen Folgeschritt. Skips und NOT TESTED explizit zählen.

**Testpflicht:** Nenne für jede Testgruppe: beabsichtigte Assertion, ausführbarer Befehl, Input/Version/Hash, Start-/Endzeit, Gerät, `PASS/FAIL/SKIP/BLOCKED`, Anzahl, stdout/stderr/Logcat/Screenshots, Bug-ID und Ursache. Keine Testzahl ohne Receipt. Alte Testergebnisse ausschließlich als historische Vergleichsbasis, nicht auf den neuen Build übertragen.

## 6. Trainings- und Datenseite

Suche alle vorhandenen Bild-/Video-/Modell-/Labeldaten und Tools (`D03b`, `D04b`, Dartscribe, eigene Replays, Sensor-Snapshots, Review-GUI, Vorannotation, ONNX-Experimente). Liste Dateiformat, Quelle, Lizenz, Rechte, Sitzung, Szenen, Kamerawinkel, manuelle Referenzannotation, Prüfsummen, train/val/test-Gruppierung und Verwendungsfreigabe. Gleiche die sechs KI-Recherchen mit der tatsächlich implementierten Technik ab; experimentelle Modelle getrennt vom produktiven Wertungspfad behandeln. Keine AGPL- oder andere Lizenzbedingungen verschweigen. Bilder derselben Sitzung niemals über Train/Test aufsplitten. Nur vorhandene, zulässige Daten trainieren; fehlende reale Ground Truth als Blocker ausweisen. Rechne Daten- und GPU-Bedarf aus gemessener Pilotgeschwindigkeit, nicht aus früheren groben Zeitversprechen. Keine neue Modellarchitektur bauen, wenn der bestehende Geometrie- und Temporalpfad das Problem reproduzierbar lösen kann.

## 7. Release-Gates und Definition of Done

Ein **Alpha-2-Kandidat** ist nur dann `ALPHA2 PASS`, wenn er auf exakt einem fixierten Quellcommit reproduzierbar gebaut, vollständig im vertraglich definierten Alpha-2-Prüfumfang ohne offene P0-Defekte getestet, mit nachvollziehbarer Testmatrix belegt, datenkompatibel und rücksicherbar ist. Wenn das Produktziel volle automatische Wertung einschließt, darf „komplett spielfertig“ erst nach belastbaren durchgängigen Partien und den vorgeschriebenen unabhängigen Daten-/Gerätenachweisen behauptet werden. Ausstehende reale Vision-/ARCore-/Blind-/Langlauftests ausdrücklich als Gates offen lassen. **Ein technischer Build-Erfolg ist kein Produkt-Freigabesignal.** Keine APK als „final fehlerfrei“ deklarieren, solange auch nur eine zwingende Voraussetzung unbelegt ist.

Erstelle die endgültige Abnahme als Tabelle für alle formellen Gates mit: `Gate-ID, Pflicht/N/A, Soll, tatsächliche Evidenz, Commit/APK, Resultat, Restrisiko, externe Abhängigkeit`. Nachweise nur auf dasselbe finale Kandidatenpaar beziehen. Prüfe mit `tools/codex_gate_check.py` und den dokumentierten Projektregeln. Änderungen dürfen den Produktvertrag nicht heimlich umdefinieren.

## 8. Professionellen Checkpoint + Referenzpunkt anlegen

Am Anfang einen unveränderlichen **BEFORE**-Checkpoint, nach jedem wesentlichen Meilenstein nachweisbare **INTERMEDIATE**-Checkpoints und am Ende einen **ALPHA2-FINAL**- oder **ALPHA2-BLOCKED**-Checkpoint anlegen. Erzeuge unter einem eindeutig datierten, kollisionsfreien Pfad, vorzugsweise in `runs/` und `C:/Projekte/DartVision-NEO-R26/Wiederaufnahme/`, mindestens:

- `CHECKPOINT/README_START_HIER.md`: Einstieg, Root, exakt erster nächster Befehl, benötigte Tools, Hinweise zum gefahrlosen Wiederanlauf.
- `CHECKPOINT/checkpoint.json`: Schema-Version, Erstellzeit mit Zeitzone, Root- und Branch-Namen, beide Git-Commits, Dirty-State und Original-Diffs, letzter **verifizierter** Quellcommit, Quell-/APK-/Test-APK-Hashes, Gradle/SDK/JDK, Build-Receipt, Tests mit Counts und Evidenz, Geräte/Datensätze, Release-/Alpha2-Status, offene Fehler/Gates/Tasks, Lizenzstand, Quellnachweise, Rücksetz-/Restore-Hinweise und präziser nächster Arbeitsschritt.
- `CHECKPOINT/FILE_MANIFEST_SHA256.txt` mit allen archivierten Dateien, Größen und SHA-256; optional parallele maschinenlesbare JSON-Manifeste.
- `CHECKPOINT/BASELINE_DIFF.patch`, `CHECKPOINT/GIT_STAND.md`, validierte Git-Bundles oder gleichwertige vollständige lokale Verlaufssicherungen **für beide Roots**, Build-Artefakte/Receipts, ausgewählte Rohlogs und Test-Fixures mit Lizenz-/Größenprüfung.
- `CHECKPOINT/RESTORE_TEST.md`: automatisierte Hash- und Archivprüfung, Git-Bundle-Verify und **tatsächlich ausgeführter isolierter Wiederherstellungstest** mit Befehl, Ergebnis und Restrisiko. Wenn ein Archiv aus Platzgründen ausgelagert ist, verifizierbare Referenz mit Hash und Ort statt falscher „Komplettsicherung“.

Nicht nur ZIP erstellen: das Archiv wieder öffnen, Einträge/Hashes/Belege vergleichen und die kritischen Git-Stände probeweise rekonstruieren. Keine bestehenden Checkpoints löschen/überschreiben; atomar schreiben und erst nach vollständiger Prüfung als gültig markieren.

## 9. Verbindlich alle Ziel- und Projektdokumente aktualisieren

Aktualisiere **am echten Projektort** nach gültigem AGENTS.md und ohne bisherige Historie zu zerstören mindestens:

- `tracking/ZIELE_STATUS.json` (jede betroffene Ziel-ID/Gate-ID, Quelle, Status, Nachweis, nächste Aktion, Chronik-Eintrag),
- `tracking/GESAMTPROJEKT_STATUS.json` (alle 42 Tasks und Abhängigkeiten, aktuell verifizierter Build, Testdeckung, Blocker, Gesamtplan),
- `tracking/GESAMTPROJEKT_STAND.md` (menschenlesbarer Überblick),
- `tracking/ENTWICKLUNGSPROTOKOLL.md` (append-only mit Datum, Aktion, Datei, Befehl, Resultat, Beleg, Risiken, nächstem Schritt),
- `tracking/WIEDERAUFNAHME.md`,
- zuständige `runs/<neuer-eindeutiger-alpha2-lauf>/PRUEFSTAND.md`,
- zulässige zugehörige Gate-/Taskregister, `RELEASE_GATES.md`-Nachweise und produktrelevante Testmatrix — **Status und Vertrag dabei nicht unberechtigt umschreiben**.

Statuswerte nicht blind auf 100 % setzen. Gesamtfortschritt mit **offengelegter Gewichtung und Belegbasis** neu berechnen; getrennt ausweisen: implementiert, lokal grün, Android grün, physisch grün, blindvalidiert und releasefreigegeben. Historische 48/100 getrennt als Vergleich ausweisen. Berichte für denselben Build/Commit/Datum konsistent halten, JSON und Markdown nach Änderung validieren, Gate-Checker ausführen und die Historie weiterhin lesbar lassen. Wo ein Feld im bestehenden Schema nicht existiert, prüfe vorher den Verbraucher/Parser; Änderungen rückwärtskompatibel.

## 10. Projekt-Gesamtplan und Abschlussdokumentation

Erstelle einen umfangreichen, professionellen Bericht `ALPHA2_FINAL_PROJEKTBERICHT.md` (plus optional JSON/CSV-Matrizen). Verbindliche Gliederung:

1. Dokumentenkontrolle: Version, Datum, Autor/Rolle, Arbeitsroot, Commits, Prüfstatus, Bezug zum letzten Checkpoint.
2. Management-Zusammenfassung: Produktziel, was funktioniert, was nachweislich noch nicht funktioniert, Alpha-2-Status, Marktfreigabe, nächster kritischer Schritt.
3. Verbindlicher Gesamtumfang: jede Funktion/Option/Eigenschaft, 17 Modi, 1–8 Spieler, Vision, Sprache, AR, Daten, UX, Sicherheit, Release; Soll-Ist-Abweichung.
4. Vollständige Quellen-/Versionshistorie: übernommene Checkpoints, verifizierte Dateihashes, vorher/nachher-Git-Diffs, verwendete Recherchen und Belege.
5. Architektur und tatsächliche Implementierung: Module, Datenflüsse, Kamera/Geometrie/Temporalmodell, Score-Engine, Ereignisjournal, Offline-Komponenten, Abhängigkeiten.
6. Aktueller Projektstand: gewichtete, nachvollziehbare Prozentwerte nach Bereichen; Anzahl Gates/Tasks je Status; Fortschritt je Meilenstein; keine irreführende Gesamtzahl.
7. Vollständiges Change Log: Dateien, Funktionen, Bug-IDs, Ursachen, Entscheidung, Fix, Risiko und Tests.
8. **Fehlerregister**: P0/P1/P2/P3, reproduzierbare Schritte, Soll/Ist, Rohbeleg, aktueller Owner/Status, reproduziert/behoben/offen, Auswirkung und Umgehung.
9. Testkatalog und Ergebnisse: volle Matrix, ausgeführte Befehle, Geräte, Testzahlen, Skips, Regressionsvergleich, genaue APK-Zuordnung, negatives Testen.
10. Kamera-/Trainingsbericht: Messdaten, Genauigkeitsdefinition, echte versus synthetische Stichproben, Blindset, Lizenz, Modellversion, Performance, Grenzen, Datenbedarf.
11. Gerätebericht: Emulator, A55, weitere Geräte sofern echt verfügbar; Kamera/Zoom/Mikrofon/Temperatur/Offline/Persistenz.
12. Datensicherheit und Wiederanlauf: DB-Integrität, Backups, Git-Bundles, Checkpoint- und Restore-Test, Manifeste, Prüfsummen.
13. Release-Gate-Audit: jedes Gate einzeln, warum grün/rot/gelb/N/A, unabhängige Prüfpflichten, Entscheidung für Alpha 2 und Marktfreigabe.
14. **Projekt-Gesamtplan** mit allen verbleibenden Arbeitspaketen, Abhängigkeiten, Priorität, klaren messbaren Abnahmekriterien, Ressourcen, Entwicklungs-, Daten-, Geräte- und GPU-Aufwand als getrennte, begründete Spannen. Kritischen Pfad und Risiken darstellen; keine scheinpräzisen Fertigstellungstermine.
15. **Die nächsten fünf konkret ausführbaren Schritte**, mit exaktem ersten Befehl/Dateipfad und Erfolgskriterium; Blocker samt erforderlicher Nutzer-/Hardwareaktion präzise benennen.
16. Abschlussinventar mit Pfaden zur Alpha-APK, Test-APK, Receipts, Testmatrix, Reports, Checkpoint, Backup und allen kritischen SHA-256-Werten.

## 11. Verlässlicher Abschluss und Antwortformat

Arbeite die Aufgaben tatsächlich in der bestehenden Codex-Umgebung ab. **Nicht beim bloßen Schreiben eines Plans stoppen.** Solange sichere lokale Arbeit möglich ist, selbstständig zum nächsten belegbaren Schritt weitergehen. Wenn Laufzeit, Gerät, Daten oder Berechtigung eine zwingende Grenze setzen, die bis dahin geprüfte Arbeit vollständig sichern, `ALPHA2-BLOCKED` mit Grund und reproduzierbarem Wiederanlauf statt falschem `DONE` ausweisen. Bei Fehlern nicht unkontrolliert weiterdeployen; den letzten geprüften Zustand bewahren.

Die abschließende Antwort in **deutscher Sprache** muss direkt und überprüfbar enthalten:

- `ERGEBNIS: ALPHA2 PASS / ALPHA2 FAIL / ALPHA2 BLOCKED` und getrennt `MARKTFREIGABE: GRÜN / GELB / ROT`.
- Verifizierter Quellcommit **beider Git-Roots**, `git status`, APK- und Test-APK-Pfad samt SHA-256, Build-Receipt, Signatur-/Updatekompatibilität.
- Testtabelle mit exakten Zahlen (PASS/FAIL/SKIP/BLOCKED), Build- und Gerätebindung; Anzahl vollständig geprüfter Features/Optionen; sachlich erläuterte Lücken.
- Behobene Fehler mit Tests; verbleibende P0/P1/P2/P3-Fehler, offene Gates/Tasks, Quellen und konkrete Blocker.
- Projektfortschritt mit Berechnung und realistischem, belegtem Restaufwand getrennt für Entwicklung, Datenannotation, Gerätetests und GPU.
- Speicherorte der **aktualisierten Zieldateien**, Gesamtbericht, Testmatrix, Logs, finaler Alpha-2-Checkpoint und Backup; Ergebnisse des Hash-/Restore-Tests.
- **GENAU EIN klar formulierter nächster technischer Schritt** mit Pfad, Befehl, Voraussetzung und Abnahmekriterium (weitere Schritte im Projektbericht).

**Verbindlicher Abschlusssatz, mit tatsächlichen Werten ausfüllen:**

> „DartVision NEO Alpha-Test 2: [Status]. Verifizierter Build: [Commit/APK-SHA]. Abgedeckte Funktionen: [x/y], geprüfte Tests: [PASS/FAIL/SKIP/BLOCKED], offene P0-Fehler: [n]. Datenbestand: [Prüfergebnis]. Sicherung und Restore-Test: [Prüfergebnis/Pfad]. Zielregister: [Prüfergebnis]. Marktfreigabe: [Status]. Nächster Schritt: [konkreter Befehl und Erfolgskriterium].“


---

# VERBINDLICHE VERSCHÄRFUNG: ALLE SPIELABLÄUFE, KALIBRIERUNGEN UND ERKENNUNGSSZENARIEN ALS ECHTE END-TO-END-ABNAHME

> **Diese Ergänzung ist Bestandteil des Masterauftrags, nicht optional.** Die App soll bei einem kompletten Dartabend vom Öffnen bis zur letzten Wertung zuverlässig funktionieren. Deshalb darf eine erfolgreiche Kompilierung, ein grünes Kalibrierraster oder eine isoliert richtige Regelberechnung nie als Beweis für „spielfertig“ genügen. Vorhandene Vertragspflichten gelten weiter; neue Prüfungen erweitern die Beweislage, nicht heimlich den vereinbarten Funktionsumfang.

## 12. Verbindlicher Abnahmegrundsatz: vollständiger Spielkreislauf

Arbeite die realen Benutzerhandlungen in ihrer vollständigen zeitlichen Reihenfolge durch:

`App starten → Spieler auswählen/eingeben → Modus + Optionen konfigurieren → vorhandenes oder neues Spiel öffnen → Kamera aktivieren → Kamera positionieren/Zoom wählen → Scheibe finden → Geometrie vollständig und korrekt kalibrieren → leere Scheibe als Referenz prüfen → Spieler/aktuelle Aufnahme anzeigen/ansagen → Wurf beobachten → tatsächliche Spitze und Einschlagpunkt erfassen → eindeutiges Feld und Trefferwert bestimmen → Regel-Engine ausführen → genau EINEN beständigen Event-Commit vornehmen → neue Punktzahl/Spieler/Restwürfe korrekt anzeigen → Treffer/Wert akustisch korrekt wiedergeben → weitere Würfe beobachten → vollständige/partielle Entnahme richtig erkennen → Nahprüfung/Zoom gemäß Produktvertrag ausführen → nächste Aufnahme/Spielerwechsel → Spielende/Checkout korrekt bestätigen → Sieg/Endstand anzeigen und ansagen → Partie speichern/schließen → erneut öffnen und lückenlos fortsetzen oder Ergebnis wiedergeben.`

**Jeder Pfeil in dieser Kette ist eine eigene prüfpflichtige Schnittstelle.** Erzeuge eine Trace-Datei, die dieselbe eindeutige `session_id`, `visit_id`, `throw_id`, `event_id`, Zeitstempel und Build-ID durch Vision → Wertungslogik → Journal/SQLite → UI → Sprachwiedergabe verfolgt (soweit das bestehende Datenmodell diese IDs unterstützt; Erweiterungen nur rückwärtskompatibel). Bei einem Aussetzer genau die erste fehlerhafte Übergabe benennen.

**Harte Invarianten:**
- Kein automatisch verbuchter Treffer ohne gültige, frische Scheibengeometrie, plausiblen Zeitbezug und unabhängige Bestätigung des Einschlagereignisses/Kontaktpunkts.
- Ein physischer Wurf erzeugt höchstens einen verbindlichen Wertungs-Commit; Wiederhol-Frames, Replays, UI-Rekomposition, Prozessneustart und TTS-Rückmeldungen erzeugen keinen zweiten Wurf.
- Unsicher/abgedeckt/offscreen/kein Kontakt nachgewiesen = nicht raten, sondern eindeutig anzeigen, wie der Nutzer sicher fortfahren oder manuell korrigieren kann.
- Regel-, Journal-, sichtbarer Spielstand und akustische Ansage meinen **denselben** bestätigten Wurf, denselben Spieler und dieselbe Punktzahl.
- Nach Neustart, Unterbrechung, Offline-Nutzung und App-Update ist der zuletzt erfolgreich bestätigte Stand konsistent; unbestätigte Bildkandidaten werden nicht nachträglich als Treffer gebucht.
- Eine Entnahme ist **kein neuer Treffer**. Ein Abpraller oder sichtbarer Dart ohne eindeutigen Kontakt darf nicht stillschweigend als Treffer gelten.
- Alle bekannten fälligen Spielwechsel erfolgen entsprechend den tatsächlichen Regeln des ausgewählten Modus; keine vorzeitigen oder vergessenen Wechsel.
- Die UI zeigt niemals „Kalibrierung bereit“ mit veralteter/ungültiger Geometrie; alle Qualitätsanzeigen entsprechen dem tatsächlich verwendeten Kamera-Frame.
- Sprecherkennung darf manuelle und automatisch gebuchte Ereignisse nicht ungewollt doppelt buchen; Anweisungen zur Korrektur müssen eindeutig dem richtigen Wurf zugeordnet sein.

## 13. Kalibrierung – systematische vollständige Szenarioabdeckung

Erstelle die maschinenlesbare Matrix `qa/alpha2/CALIBRATION_SCENARIOS.csv` oder einen bestehenden gleichwertigen Projektpfad. Vergib stabile IDs `CAL-*` und erfasse für **jeden Fall** Soll, Eingabedatei/physische Aufstellung, Boardtyp, Kamera/Zoom, Ground Truth, Statusübergänge, gemessene Qualität, Ergebnis, Video/Log/Hash und Regressionstest.

**A. Ausgangsbedingungen und Scheibe**
- Standard-Sisalboard, nicht normgerechtes Board, ältere/abgenutzte Scheibe, unterschiedliche Board-Marken und Farbvarianten, gebrauchter/ausgefranster Ring, verdeckte Beschriftung, verschmutzte Felder.
- Leere Scheibe; Scheibe mit 1, 2 oder 3 steckenden Pfeilen; zusätzliche Dartspitzen/Objekte vor der Scheibe; vollständig abgedecktes Board; keine Scheibe; zwei Scheiben/ähnliche runde Gegenstände im Blick.
- Bull, Bullseye, Single-, Double- und Triple-Ringe, 20 Sektoren, Zahlenkranz, tatsächliche Sektororientierung, Nummern und Rotationsmehrdeutigkeit korrekt prüfen. Die Rot/Grün-Folge allein ist kein ausreichender Orientierungsbeweis.
- Board teils außerhalb des Bildes; unvollständiger Außenring; abgeschnittenes Bull; Zahlenkranz nur teilweise sichtbar; nur einzelne Ringbögen sichtbar; falsche/wechselnde Board-Kandidaten.

**B. Kamera, Geometrie und Perspektive**
- Frontale Sicht, reale schräge Aufnahmen aus mehreren Richtungen und Distanzen, Hoch-/Querformat, Spiegel-/Sensorrotation, variable Bildseitenverhältnisse und Auflösungen.
- Smartphone links/rechts/oberhalb/unterhalb, Höhenunterschied, Kamera horizontal/vertikal schräg, kleine bis starke Perspektivverzerrung, Tonnenverzeichnung, gekrümmte/teilverdeckte Konturen.
- Bull-Zentrum falsch oder nicht eindeutig, Innen-/Außenring nicht geschlossen, Drahtreflexe, Sektorlinien kaum sichtbar, perspektivisch verschobener Triplering, Mehrdeutigkeit von Zahl/Orientierung.
- Kamerawechsel/Zoomwechsel/Fokussprung/Autofokus-Pumpen/Belichtungswechsel; A55-Fall 4,0× Positionierung → 2,5× Spiel und zurück, konsistente Vorschau, **keine ungeprüfte Übernahme einer Geometrie aus anderem Zoom/Crop**.
- Optischer und digitaler Zoom, Zoomgrenzen, herstellerabhängige CameraX-Eigenschaften, EIS/OIS und Cropping, sensorbasierte Stabilisierung sowie Frame-Rotation, sofern unterstützt.

**C. Licht und Bildqualität**
- Hell, normal, dunkel, punktuelle LED-Beleuchtung, ungleichmäßige Helligkeit, gerichteter Schatten, Gegenlicht, Fenster/Sonne, wechselndes Tageslicht, Spiegelungen/Glanz, Bildschirmfoto einer Scheibe versus echte Scheibe.
- Weißabgleich/Farbverschiebung, unter-/überbelichtet, niedrige Sättigung, Rauschen, Bewegungsunschärfe, Kompressionsartefakte, geringe Auflösung, teilweise beschädigte Frames, schwarze/festgefrorene Frames, Verzögerung.
- Flackernde Beleuchtung, schnelle Helligkeitsänderung, kurzfristige Schatten durch Arm/Person/Dart, wechselnder Hintergrund, zusätzliche Gegenstände hinter/neben dem Board.

**D. Bewegung, Verlust, Wiederfindung**
- Ruhiger Start ohne Bewegung; geringe/schnelle Kameraerschütterung; schleichender Kameradrift; plötzlich versetztes Smartphone; um wenige Grad gedrehte Scheibe; längerer Ausfall und Rückkehr.
- Temporäre Teil-/Vollverdeckung; eine Hand vor Bull/Triple/Double; Spieler im Bild; montiertes oder verrutschtes Board; kurze und lange Referenzunterbrechung.
- Start nach gültiger Kalibrierung mit leeren Board, danach 1./2./3. Dart, Aufnahmewechsel, erste/zweite Entnahme und leeres Zwischenbild. **Insbesondere den bekannten 35-Sekunden-501-Clip mit sechs Würfen, zwei Entnahmen und Bildmarken ab dem dritten Wurf erneut prüfen.**
- Wiederaufnahme nach App-Hintergrund, Bildschirm aus/an, Kamera-Freigabe wiederhergestellt, Prozessneustart, Spiel fortsetzen, Berechtigungswechsel.
- Zustandsübergänge: `NICHT GEFUNDEN → KANDIDAT → PRÜFEN → BESTÄTIGT → VERLOREN → REKALIBRIEREN → ERNEUT BESTÄTIGT`. Übergänge nur entsprechend vorhandener Architektur; jede Unterbrechung mit nachvollziehbaren Gründen. Keinen gefälschten Grünzustand erzeugen.

**E. Positiv- und Negativkriterien**
- Bei einer nachweislich guten sichtbaren Scheibe: korrekte Geometrie, plausibles Zentrum, vier unabhängige Ringkanten bzw. vom Vertrag definierte Merkmale, 20 Sektoren, gültige eindeutige Orientierung und frische Frame-Bestätigung.
- Bei schlechter/mehrdeutiger Evidenz: WARNUNG/BLOCKIERT statt falschem Grün und statt Phantomwertungen.
- Nach Wiederkalibrierung: bestehende bestätigte Spielwerte bleiben erhalten; Bildreferenz wird nur bei geprüftem geometrischem Anschluss weiterverwendet; kein verdeckter Wechsel von Sektor 20 auf eine andere Zahl.

**Erforderliche Messungen pro Fall:** Zeit bis erster verifizierter Kalibrierung, Anteil gültiger Frames, maximale zusammenhängende gültige Zeit, Verlust-/Wiederfindedauer, Zentrum-/Ring-/Sektorgeometriefehler gegen unabhängig markierte Referenz, Falsch-GRÜN-Rate, Zeitstempelalter, Zoom/Crop-Revision. Die gültigen Toleranzen zuerst aus Produktvertrag/Gates übernehmen; fehlende Grenzwerte explizit als zu definierende Abnahmevoraussetzung markieren, nicht als bestandenen Test interpretieren.

## 14. Automatische Erkennung – ALLE regelrelevanten Dart-Ereignisse

Erzeuge `qa/alpha2/DETECTION_SCENARIOS.csv` mit stabilen IDs `DET-*`. Teste jede Ereignisklasse auf annotierten Offline-Frames, zeitlichen Videoreplays, Android-CameraX und – für die Freigabe zwingend – unabhängigen realen Würfen. **Trenne optische Bewegung, Dartobjekt, Spitze, tatsächlichen Kontaktpunkt, Segmentzuordnung, sichere Event-Bestätigung und Datenbank-Commit.**

**A. Werte und Felder**
- Miss/0, Single 1–20, Double 1–20, Triple 1–20, Outer Bull (25), Bullseye (50). Alle **63 Ergebnisklassen** als gezielte Grundtests (**62 wertende Trefferfelder** = 20 Singles + 20 Doubles + 20 Triples + Outer Bull + Bullseye, **plus 1 Fehlwurf/Miss**).
- Einschlag mitten im Segment, nahe radialer Sektorgrenze, nahe Single/Double/Triple-Draht, exakter Grenz-/Drahttreffer, schlecht sichtbare Spitze, schräg im Board steckender Dart; kritische Nachbarsegmente und knappe Grenzfälle.
- Sehr kurze/langsame/schnelle Flugphase, optisch nicht sichtbarer Flug mit anschließendem neuen Dart, Dart im Sichtfeld ohne Kontakt, Dart an der Scheibe vorbei, Dart im Boden/außerhalb, falscher Trigger aus Hintergrundbewegung.

**B. Mehrere Würfe und Reihenfolgen**
- 1/2/3 Würfe in einer Aufnahme, 0 Würfe mit manuellem Weiter, drei dicht nebeneinander steckende Darts, übereinanderliegende/verdeckt steckende Darts, Darts in demselben Segment und im Bull.
- Schnelle aufeinanderfolgende Würfe, langsame Pausen, Unterbrechung zwischen Wurf 2 und 3, Erkennung auf nur wenigen Frames, verloren gegangene Frames, Kamera kurz verdeckt während Einschlag.
- Derselbe physische Wurf darf niemals als zweiter Wurf erscheinen, auch nicht bei Blendenwechsel, erneuter Geometriebestätigung, Unterbrechung, UI-/TTS-Reaktion, mehrfacher Replay-Ausführung.
- Dritter Wurf → Nahprüfung gemäß Vertrag → vollständige Entnahme → Rückkehr zum Spielausschnitt → nächster Spieler: Bildausschnitt, Zustandswechsel und Punktebuchung einzeln und zusammen prüfen.

**C. Entnahmen und Fehlereignisse**
- Vollständige Entnahme aller Darts, teilweise Entnahme 1/2 von 3, Entnahme in mehreren Schritten, Griff vor der Scheibe, versehentlich wackelndes Board, Dart fällt ohne Berührung, Abpraller/Dropout, Dart steckt nur kurz.
- Hand/Arm verdeckt Trefferbereich, Spieler läuft vorbei, Dart wird verschoben, Pfeil wird berührt ohne entnommen zu werden, Schatten/Reflex als vermeintliche Entnahme, Scheibe wird gedreht, Kamera neu fokussiert.
- Nach Entnahme leeres/neues Referenzbild nur nach Sicherungsprüfung; keine verlorenen oder doppelt gezählten älteren Treffer, keine Phantombuchung nach Entnahme.

**D. Fehler- und Sicherheitspfade**
- Ungültige Kalibrierung, veralteter Frame, fehlender Zeitstempel, Ringbruch, unsichere Sektororientierung, mehrfacher Kontaktkandidat, Replay-Sprung, gesättigte/ausgefallene Kamera, Bildschirm zeigt nur Scheibenfoto.
- Falsch positives visuelles Ereignis muss **abgelehnt** werden; falsch negatives Ereignis muss sichtbar manuell korrigierbar sein; spätere Wiedererkennung darf keinen alten Wurf automatisch nachbuchen, wenn Reihenfolge/Idempotenz nicht belegbar ist.
- Bei Grenztreffern korrekte, konservative Entscheidung nach dem Produktvertrag. Nicht aus fehlender Evidenz die wahrscheinlichste Zahl erfinden.

**E. Genauigkeit und Ground Truth**
- Beziehe unabhängige Video-Zeitmarke, Kontaktpunkt, korrektes Feld, tatsächlichen Trefferwert, Spieler, Aufnahme und Entnahmezeit aus **vor dem Test annotierten** Originaldaten. Ein aus der App selbst abgeleitetes Label zählt nicht als Ground Truth.
- Für jeden Vorhersagetyp Konfusionsmatrix, Precision/Recall, falsch automatisch gebuchte Würfe, korrekt zurückgewiesene unsichere Würfe, Latenz, Anteil automatisch bedienter Würfe und 95%-Konfidenzintervalle berechnen.
- Die bereits im Vertrag genannten Zielwerte (historisch **≥99,5 % korrekte automatisch gebuchte Würfe und ≥95 % Automatisierungsabdeckung im definierten Einsatzbereich**) ausschließlich dann als erfüllt melden, wenn passende, unabhängige Blinddaten diese bei festgelegter Definition und Stichprobe wirklich tragen.
- Teile Testdaten nach physischer Sitzung/Board/Kamera/Person statt zufällig nach Einzelbildern; dieselbe Aufnahme darf nicht zugleich als Trainings- und Blindtest dienen.

## 15. End-to-End-Spieltests: ALLES EINTRAGEN, SPEICHERN, ANZEIGEN UND WIEDERGEBEN

Erzeuge `qa/alpha2/END_TO_END_SCENARIOS.csv` mit IDs `E2E-*`.

**A. Setup und Bedienung**
- Neuer Spieler, 1–8 Spieler, unterschiedliche Namen/Sonderzeichen/Länge, Auswahl aller 17 vertraglichen Modi, jede sichtbare Optionskombination und jedes Menü/Bedienelement.
- Start, Zurück, Abbruch, Neu starten, Spiel fortsetzen, Pausieren, Verlassen, Bestätigungsdialoge, versehentlicher Doppeltipp, Touch-/Rotation-/Schriftgrößenrandfälle.
- Sprachmodus ein/aus, Mikrofon-Freigabe ein/aus, nur manuelle Wertung, nur kameraunterstützte Wertung, automatische und manuelle Eingaben gemischt, optionale AR-Funktion mit echter Capability-/Fallback-Prüfung.

**B. Eintragen und Rechenkontrolle**
- Teste alle Trefferwerte und alle regelrelevanten Kombinationen pro Modus; manuelle Eingabe, Sprachbefehl, Kameratreffer, automatische Vorschläge, Korrektur/Undo, gesperrte/ungültige Eingaben.
- Für X01 insbesondere 301/501/701/901/1001/1501 soweit tatsächlich vertraglich vorhanden: Restpunktberechnung, Doppel-out, Bust bei Überwurf oder ungültigem Checkout, Rücksetzung der Aufnahme, exakter Checkout, letzter Spielerwechsel und Sieger.
- Cricket/Cut-Throat/weitere vertragliche Modi: Treffer/Multi-Markierungen, Punktevergleich, geschlossenes Feld, Sperren anderer Spieler, Gleichstände und Spielende.
- Nach **jedem** Wurf: `erwarteter Trefferwert = erkannter/eingegebener Wert = Regel-Engine-Ereignis = DB-Journal = angezeigter Verlauf = angezeigter Score = Ansage`. Abweichungen sofort als P0/P1 registrieren, nicht erst am Ende.
- Grenzfälle: Korrektur Wurf 1 nach Wurf 3, Undo nach Bust, Crash zwischen Ereignis und Anzeige, Neustart während Ansage, manuelle Änderung eines zuvor automatisch erkannten Treffers, gleiche zwei Events gleichzeitig. Regel-Engine muss deterministisch aus dem Journal rekonstruierbar sein.

**C. Ansage, Sprache, Wiedergabe**
- Richtiger Spielername bei tatsächlichem Wechsel, richtige Feldbezeichnung und Punkte, Double/Triple/Bull/Bullseye/Miss in deutsch, gut verständlich; keine Ansage für bloße optische Kandidaten.
- Kein mehrfaches Vorlesen nach Recomposition, Screenwechsel oder Background; keine verpasste Ansage nach gültigem Commit; keine Vertauschung von Spielernamen und Wurfwerten.
- Vollständiger Verlauf nach Neustart sichtbar und sofern vertraglich vorgesehen akustisch wiedergebbar; TTS bleibt lokal/offline und stoppt bei Verlassen korrekt.
- Spracheingabe: Zahlen, Doppelt/Triple, Fehlwurf, Korrektur der genauen Wurfnummer, „Dart weiter“, laute Umgebung, Spracheingabe während TTS, abgebrochene/mehrdeutige Befehle; nicht bestätigte Wörter dürfen keinen stillen Score-Commit auslösen.
- Wenn ein Feature zur automatischen Sprachwiederholung nicht im Produktvertrag existiert, als nicht vertraglich dokumentieren statt stillschweigend eine neue Funktion zu erfinden.

**D. Datenintegrität / bestehende Spielstände**
- Beim Testen das aktuell vorhandene Samsung-A55-Spiel **nicht überschreiben oder löschen**. Den vorhandenen Datenstand samt Ereigniszahl und DB-Schema zuerst nachweisbar sichern/identifizieren; Testdaten in einem isolierten Emulator oder ausdrücklich freigegebenen Testprofil verwenden.
- Neues Spiel → mehrere Würfe → Spiel verlassen → Prozess töten → wieder starten → exakt selben Spielstand/Spieler/Aufnahmestand/Verlauf wiederfinden.
- Gleiches Szenario nach App-Update, Android-Update soweit verfügbar, Berechtigungsentzug, vorübergehendem Strom-/Speichermangel, Schema-Migration und Crash zwischen Commit/UI-Update.
- Mehrfaches Öffnen, Undo/Korrektur nach Wiederaufnahme, mehrere angelegte Spiele und Auswahl des richtigen Spiels, Spielabschluss/Archivierung, importierte/alte Daten soweit vertraglich vorhanden.
- Transaktions-/Idempotenztest: genau einmal buchen, keine verloren gegangenen oder halb gespeicherten Treffer. Vorher-/Nachher-Hashes einzelner Datenbankdateien nicht als Ersatz für inhaltliche Integritätsprüfung verwenden; SQLite `integrity_check`, Journal-Event-Vergleich und regelbasierte Rekonstruktion ausführen.
- Speicherung und Wiederanzeige von Spielername, Spielart, Spielkonfiguration, Restpunktzahl, Zugfolge, Trefferwert, Aufnahme, Sieger und Endstand vollständig validieren.

**E. Ganze Spielabende**
- 1-Spieler- und 2-Spieler-501-Partie vollständig bis Checkout; 8-Spieler-Stresstest mit Wechseln; mindestens ein reproduzierbarer vollständiger Spielabschluss pro Modus plus die 136 Modus-/Spielerzahl-Basisvarianten.
- Pro Partie echte oder markierte Wurfsequenz, erwartete Werte je Wurf, erkennbare Zeitpunkte, Ansage-/Wechselereignisse, DB-Snapshot nach jeder Aufnahme, Fortsetzung nach Neustart und dokumentierter Sieger.
- Simulation und echte Gerätetests getrennt benennen. Eine manuell eingegebene vollständige Partie ist ein bestandener Regel-/Persistenztest, **kein** Beleg für autonome Treffererkennung.
- Wiederhole besonders den bekannten Fall `501 → sechs optische Würfe → zwei vollständige Entnahmen → nächste Aufnahme`, inklusive des dritten Wurfs, des leeren Zwischenbildes, der Bildreferenz-Neuverankerung und der unabhängigen Kontaktpunkte.

## 16. Testabdeckung als Szenario-Generator statt unendlicher Behauptung

„Alle Szenarien“ bedeutet alle **identifizierten und für Produktvertrag/Risiko relevanten** Kombinationen mit nachvollziehbarer Abdeckung. Die mathematisch unbegrenzte Menge realer Licht-, Bewegungs-, Distanz- und Gerätebedingungen ist nicht endlich vollständig testbar; erfinde deshalb kein „100 % aller Situationen“.

1. Inventarisiere jede Dimension: `Board × Kamera × Zoom × Perspektive × Licht × Kalibrierstatus × Bewegung × Dartanzahl × Ereignistyp × Wurfstatus × Spielmodus × Spielerzahl × Datenzustand × Audiomodus × Lifecycle`.
2. Erzeuge deterministische **Pairwise-/Boundary-/Risk-based**-Kombinationsfälle, nicht nur Einzeltests. Vollständige Kreuzprodukte für jede sicherheitskritische kleine Teilmenge: beispielsweise `Kalibrierstatus × Trefferereignis × Persistenz`, `2./3. Wurf × Abdeckung × Entnahme`, `Bestätigter Wurf × Restart × Journal-Commit`, `Zoomrevision × Perspektivänderung × Referenzalter`.
3. Lege feste Seeds, Versionen, wiederverwendbare Video-/Frame-Fixtures und unabhängige Labels ab. Für bekannte P0-Fehler müssen **exakte Originalreplays** dauerhaft in der Regression liegen.
4. Eine Testmatrix darf nur grün sein, wenn sie den echten Kamerapfad und den tatsächlichen Score-Commit erreicht, soweit dies das Testziel ist. Mocks dürfen einzelne Schichten prüfen, aber nicht einen integrierten Nachweis vortäuschen.
5. Ergänze metamorphe Tests: kleine Translation/Rotation, leicht andere Belichtung und Bildgröße dürfen die Score-Zuordnung nicht ändern, sofern Ground Truth und Produktgrenzen unverändert bleiben; außerhalb der Gültigkeitsgrenze muss die App sicher blockieren.
6. Ergänze Property-/Fuzz-Tests für Eventreihenfolge, doppelte Frames, Timeouts, ungültige Werte, Unterbrechungen, Spracherkennung und Datenbankoperationen; teste Spielregeln unabhängig über eine zweite Referenzrechnung.
7. Definiere die Test-Stufen: `L0 statisch/JVM`, `L1 algorithmisch annotierte Bilder`, `L2 Video- und CameraX-Replay`, `L3 Android-Emulator komplett`, `L4 physisches A55 echte Kamera`, `L5 unabhängige reale Blindpartie`, `L6 Langlauf/Markt-Gate`. Berichte je Szenario **jede Stufe getrennt**; ein PASS auf L1 ersetzt L5 niemals.
8. Stoppe Abnahme auf P0 bei falscher automatischer Buchung, Datenverlust, zerstörter Altpartie oder nicht erklärbarer Geometrieverwechslung. Fix → lokaler Test → vollständige Regression → derselbe finale Build.

## 17. Professionelles Prüfprotokoll für jede einzelne Szene

Pflichtformat je Szenario (CSV/JSON mit diesem Datenmodell oder einem exakt äquivalenten bestehenden Schema):

```json
{
  "scenario_id": "DET-EXAMPLE",
  "requirement_id": "V02",
  "level": "L2",
  "build_commit": "<real_commit>",
  "apk_sha256": "<real_sha256>",
  "device": "<real_device_or_emulator>",
  "board_fixture_sha256": "<real_sha256>",
  "ground_truth_origin": "<independent_annotation_or_contract>",
  "preconditions": "<measurable>",
  "steps": ["<actual_steps>"],
  "expected_calibration": "<expected_state>",
  "expected_contact": "<actual_field_or_no_contact>",
  "expected_score_commit": "<count_and_value>",
  "expected_persisted_state": "<game_state>",
  "expected_audio": "<text_or_none>",
  "observed": "<raw_evidence_pointer>",
  "metrics": {},
  "result": "PASS|FAIL|BLOCKED|NOT_TESTED",
  "defect_id": "<if_any>",
  "next_action": "<reproducible_next_step>"
}
```

Erzeuge zusätzlich `CALIBRATION_REPORT.md`, `DETECTION_REPORT.md`, `END_TO_END_GAME_REPORT.md`, `SPEECH_AND_PERSISTENCE_REPORT.md` und `SCENARIO_COVERAGE_REPORT.md` unter dem projektüblichen Run- oder QA-Ordner. Liefere klare Summen pro `L0–L6`, pro Funktionsbereich, pro Spielmodus und pro Fehlerklasse. `PASS/FAIL/BLOCKED/NOT_TESTED` müssen sich zu den tatsächlichen Testfällen addieren. In `ALPHA2_FINAL_PROJEKTBERICHT.md` dieselben Ergebnisse ohne Widersprüche übernehmen.

**Explizite Abnahmetabelle am Schluss:**

| Prozess | Vollständig geprüft? | Nachweis | Status |
| --- | --- | --- | --- |
| Automatische Kalibrierung guter und schräger Boards | ja/nein | exakter Video- und Gerätemessbeleg | PASS/FAIL/BLOCKED |
| Verlust/Wiederkalibrierung/Zoom | ja/nein | Frame-/Revision-/Zeitstempeltrace | PASS/FAIL/BLOCKED |
| Vollständige 63 Ergebnisklassen (inklusive Fehlwurf) + Grenzfälle | ja/nein | unabhängige Labels/Confusion-Matrix | PASS/FAIL/BLOCKED |
| Echter Wurf → einmaliger Datenbank-Commit | ja/nein | optischer + Journalbeleg | PASS/FAIL/BLOCKED |
| 1–3 Darts, Abpraller, Teil-/Vollentnahme | ja/nein | vollständiger Szenentrace | PASS/FAIL/BLOCKED |
| Korrekte Anzeige, Restpunkte und Regeln | ja/nein | Referenzrechner + UI/DB-Abgleich | PASS/FAIL/BLOCKED |
| Deutsche Ansage und Spracheingabe | ja/nein | echter Hör-/Mikrofonnachweis | PASS/FAIL/BLOCKED |
| Spielstand speichern/fortsetzen/Update/Undo | ja/nein | SQLite/Journal-Migration/Restore | PASS/FAIL/BLOCKED |
| 17 Modi × 1–8 Spieler und ganze Partien | ja/nein | E2E-Protokolle | PASS/FAIL/BLOCKED |
| A55, Offline, Langlauf und Blindpartie | ja/nein | reale unabhängige Messungen | PASS/FAIL/BLOCKED |

**Letzte Anweisung:** Arbeite die Szenarien und ihre Kombinationen wirklich durch. Trage alle getesteten Eingaben, Ergebnisse, Punktestände, erkannten Treffer, Ansagen und Datenzustände ein; prüfe sie gegen unabhängige Sollwerte. Behebe belegte Fehler, wiederhole den exakten Fehlschlag, baue danach den gleichen finalen Kandidaten reproduzierbar und aktualisiere sämtliche Zielregister, Checkpoints, Sicherungen und das Gesamtprojektprotokoll. Melde technische oder physische Grenzen nachvollziehbar und lasse offene Tests sichtbar – keine unbewiesene Behauptung, die App sei bereits vollständig funktionsfähig.


**Starte jetzt mit der realen Bestandsaufnahme in den beiden Projekt-Roots; keine Antwort mit bloßen Empfehlungen, keine erfundenen Abschlüsse.**
