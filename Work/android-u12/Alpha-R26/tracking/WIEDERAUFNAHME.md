# DartVision NEO – exakter Wiederaufsetzpunkt

Gesichert am 22.11.2026 nach Nutzerauftrag zur Kontingentpause. Nutzer will die Entwicklung nach drei Stunden am selben Punkt fortsetzen. Diese Datei zusammen mit Git, Tracker und Rohbelegen ist der dauerhafte Arbeitsstand; nicht auf Chat-Erinnerung allein verlassen.

## Verbindlicher Kontext

Nur `C:\Projekte\DartVision-NEO-Codex-Ultimate`, Windows/PowerShell. Zuerst AGENTS.md und Handoff START_HIER/01/02/03 lesen, bei neuer Session restliche Handoff-Dateien gemäß START_HIER. Danach diese Datei, `tracking/ZIELE_STATUS.json`, letzte Protokollzeilen und die aktuellen Zyklusberichte. Geschützte Handoff-/reference-only-Dateien bleiben unverändert. Keine Änderungen anderer Projekte, keine Zahlungen, keine fremden Accounts/Apps, kein Git-Push, kein Deinstallieren oder Löschen von App-Daten. Kostenlose offizielle Tools sind autorisiert; Hash/Lizenz/Quellvertrauen prüfen. Samsung nur wenn verbunden und systemautorisiert; bisher kein physisches Gerät vorhanden.

Produktvertrag unverändert: vollautomatischer möglichst berührungsfreier Wohnzimmer-Dartabend, 1–8 Spieler, 17 Modi, Vision ohne ARCore plus optional echter AR, Live-Positionierung, automatische Kalibrierung und echte evidenzgeprüfte Treffer. Handwertung nur Alpha-/Notfallpfad. Keine Leistungszahl ohne reale unabhängige Daten. Release ROT.

## Aktuelle Artefakte und Tests

- Neueste APK: `DartVision-NEO-0.1-debug.apk`, Paket `de.dartvision.neo.dev`, VersionCode1 / 0.1.0-foundation-alpha.
- SHA256 **488f7e8ed17e65d43d4d5f73da12d8661169aff07ab1f8e01e41e6a49f6af54f**.
- Build `evidence/2026-11-22/build-201011-211831/`: PASS, 44 JVM-Tests; App-JVM NO-SOURCE=0. Android-Test-APK SHA256 `6858060656399031cd0e3c3a06084a4d20af2a9555ec28365ea9f9f076c901bf`.
- Android `evidence/2026-11-22/emulator-tests-201232-243591/`: PASS **25 Tests**, 70.735 s, API36 AOSP x86_64 virtuelle Kamera. Alle Quellen/APKs exakt in `frame-contract-cycle/final-checkpoint-audit.json` (33 Dateien, 19 geschützte Originale, kein Remote, physische Geräte 0).
- Berichte: `evidence/2026-11-22/frame-contract-cycle/CYCLE_REPORT.md` (neuester Frame-Schritt); `setup-draft-cycle/CYCLE_REPORT.md` (Setup/Migration/echte Prozessstopps mit vorheriger APK); ursprünglicher `evidence/2026-11-22/CYCLE_REPORT.md` (Build-/Emulatorbasis). Historische Rohlogs nicht überschreiben.
- Lokaler Ausgangscommit des Frame-Schritts: `af3249f` (Setup komplett gesichert). Frühere `ced79d8`, `27549d3`, Baseline `c6225bf`. Der neueste Sicherungscommit enthält diese Datei; beim Fortsetzen `git log -3 --oneline` / `git status --short` prüfen, keine Änderungen blind zurücksetzen. Keine Remotes.

## Bereits implementiert / geprüft

SetupDraft mit acht rohen Namensplätzen unabhängig von sichtbarer Anzahl, Schritt/Modus und asynchronem Prozess-FIFO-Repository. Strikter Codec, additive DB-Version1→2 nur CREATE setup_drafts. Partiestart/Entwurfsabschluss atomar. 8→1→8, sofortiger Activity-Neustart, bestehendes Spiel/Undo, fehlerhafte Daten, Rollback/Retry/Migration/Downgrade in Tests. Vorherige echte Prozessprüfung: acht Namen nach PID-Wechsel, alte drei Partien/sieben Ereignisse exakt erhalten; Punkte 20→Restart20→Undo0→Restart0; Kamera verweigert/Journal unverändert. Diese Host-Evidenz gehört **zur vorigen APK 9f2bc59c…**, nicht ungeprüft zur neuen übertragen.

Neuer FrameContract: Crop/Rotation nur Buffer→aufrechter normierter Crop, Metadaten ohne Pixelreferenzen, Frame-ID/Generationen/monotone Zeitstempel, korrekte Luma-Strides/Crop/Position, alte Ergebnisse bei Konfigurationswechsel verworfen. CameraX adaptiert Metadaten, stoppt/entkoppelt eigene UseCases, schließt Proxy. Zoom/Torch-Futures geprüft, keine Analyse während Steuertransition. Kamerastatus und Rundenstatus getrennt, feste Höhen; native Regression reproduzierte zuerst den Fehler und besteht jetzt. Virtuelle Metadaten: 640×480, Crop voll, 90°, Kamera1; Rebind Frame2→3/Generation2→5. **Kein** ViewPort-/Preview-/Linsen-/realer Zoombeweis, keine Scheibenerkennung oder automatische Wertung.

## Erster nächster Arbeitsschritt – hier fortsetzen

Keinen neuen Produktzweig starten. Zunächst die noch offenen **Host-Regressionen mit der aktuellen APK** abschließen, dann Bericht/Tracker ergänzen und lokal committen:

1. `git status --short`, `git log -3 --oneline`, Tracker/Protokoll und finalen Build-Receipt prüfen. Falls Quellen/APKs unverändert, **kein unnötiger Rebuild**. Bei Änderungen neu bauen und passend testen. Auditwerkzeug schreibt nur neue Evidenzdateien.
2. AVD ist nach Sicherung regulär beendet, Daten bleiben erhalten; keine laufenden Gradle-/Instrumentation-Aufträge. `python tools/start-emulator.py --api 36`. Nicht doppelt starten. Boot per Python `subprocess.run([adb,'-s','emulator-5554','shell','getprop','sys.boot_completed'],capture_output=True,timeout=8)` abfragen, bis stdout.strip()==b'1'; Warteabschnitte kurz/endlich halten und Fortschritt melden. Ad-hoc PowerShell null.Trim-Schleifen verursachten bei Offline-ADB unnötige Meldungen. Kein Wipe/Reset. Kein paralleler schwerer Gradle-Build während Emulator.
3. `python tools/run-emulator-tests.py --class de.dartvision.neo.SetupDraftSmokeTest#prepareEightPlayerDraftForExternalProcessRestart --grant-camera`, dann `python tools/smoke-setup-recovery.py`. Letzteres prüft alle acht sichtbaren Namen über echten Prozessstopp sowie sämtliche Journal-/Entwurfszeilen und die ursprünglichen drei Partien/sieben Ereignisse aus `setup-draft-cycle/schema1-before-upgrade.json`.
4. `python tools/smoke-process-recovery.py` erzeugt über UI eine frische isolierte Count-Up-Testpartie und prüft 20/Restart/Undo/Restart.
5. **Danach** `python tools/smoke-permission-denied.py`. Es erwartet die frische Count-Up-Partie mit 0 und verlangt jetzt zusätzlich getrennt sichtbaren Runden-/Dartstatus. Die verschärfte Host-Version ist noch nicht gelaufen. Bei Fehler XML/Receipt prüfen; keine blinden Retries, kein vorzeitiges PASS. Kameraerlaubnis wird im finally wiederhergestellt.
6. Ergebnis-/APK-Belege neuen Pfaden zuordnen, `tracking/ZIELE_STATUS.json`/Protokoll ergänzen; `python tools/codex_gate_check.py`, dann eigenen Emulator nach Namens-/QEMU-Prüfung regulär beenden und lokale Änderungen committen. Keine unveränderten Tests unnötig wiederholen.

## Danach priorisieren

G09 tatsächlicher gemeinsamer ViewPort/Analyse→Preview-Transform, Config-/Capture-Korrelation und Geräteprüfung vorbereiten; dann reale Board-/Kalibrierungsdaten und Detector. Kein Stempel PASS für synthetische oder virtuelle Geometrie auf realen Gates. G05/07/08/09 bleiben ACTIVE; G04 mangels Hardware BLOCKED. Hohe Schrift/Keyboard/kleine Displays, Legacy-Treffer/Undo/Wechsel noch synchron auf Main, typisierte Events/Export und persistente Audioidentität sind offen. Reale Kamera, TTS-Hörtest, echter AR, Datensätze/Blindtests, autonome Treffer/Entnahme/Wechsel und Langlauf fehlen.

## Umgebung / sichere Befehle

JDK `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.9-hotspot`, SDK `C:\Users\mir\AppData\Local\Android\Sdk`. Gradle8.13/AGP8.11.1/Kotlin2.2.21/SDK36/BuildTools35.0.0. `python tools/build-apk.py` lädt/prüft Gradle nativ ohne Windows-Richtlinienänderung. Offizielle Gradle-SHA256 `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78` bleibt aktiv. Caches/AVDs/Systemimage nur `.local-tools`, ignoriert. API36-Abbildquelle/Lizenz/Hashes in ADR002 und tools/emulator-image-api36.lock.json. API37-Google-Play-ANRs sind historisch ungelöst; nicht als repariert melden und nicht ohne Anlass dorthin wechseln.

Lokale Commits bei fehlender Git-Identität ohne globale Änderung: `git -c user.name=Codex -c user.email=codex@localhost commit -m "..."`. Persönliche Identität nicht erfinden. APK/Keystores/Toolcaches sind ignoriert; Original- und Evidenzdateien werden versioniert. Kein git push.

Bei Fortsetzung Nutzerpausenzeit respektieren. Die eingeplante Fortsetzung ist einmalig; keinen dauerhaften Drei-Stunden-Loop daraus machen. Goal nicht neu anlegen oder als komplett markieren; Gesamtprodukt ist noch unvollständig. Sämtliche offene Aufgaben und Evidenzgrenzen oben bleiben bestehen.

## Eingeplante Fortsetzung

Einmalige Fortsetzung im selben Chat über App-Zeitplanung erstellt: dartvision-neo-einmalig-fortsetzen, ACTIVE, ungefähr 22.11.2026 23:18 Europe/Berlin. Quell-/Evidenzsicherung dd873bc, danach nur diese Terminnotiz/Checkpoint-Metadaten ergänzt. Der Termin bedeutet keine garantierte Kontingentrücksetzung. Falls der Start nicht verfügbar ist, setzt ein späteres „Weiter“ anhand dieser Datei fort. Nutzerpause jetzt respektieren; kein weiterer Entwicklungsauftrag bis zum beauftragten Wiederbeginn.


## Neuer Stand der Zielverfolgung – 2026-11-22T22:00:01.869672+00:00

Auf Nutzerwunsch ausschliesslich ergaenzt. Alle bisherigen Abschnitte und Gate-Eintraege bleiben erhalten. Vollstaendiges Produktziel und bestehender pausierter Goal-Status unveraendert. Neuer zusammenhaengender Stand samt vollstaendigem beigefuegtem Wiederaufsetzpunkt: tracking/STAENDE/NEUER_STAND_20261122T215958Z.md. Maschinenlesbar als neuer Eintrag in tracking/ZIELE_STATUS.json unter progress_history. Keine neuen Laufzeittests und keine neue Fertigmeldung. Naechster Entwicklungsschritt bleibt die oben beschriebene Host-Regression mit der aktuellen APK.

## Neuer Stand nach Wiederaufnahme – 2026-11-22T23:07:21.689191+01:00

Nutzer hat das bestehende Goal aktiviert. Die im bisherigen Wiederaufsetzpunkt offenen drei Host-Regressionen bestehen jetzt mit APK488f: acht Namen/Prozessstopp/Altjournalerhalt, Punkte/Undo über zwei Prozessstopps und Kameraverweigerung mit getrenntem Rundenstatus. Belege: evidence/2026-11-22/resumed-host-cycle/CYCLE_REPORT.md. Historische Pausen-/Pending-Abschnitte bleiben erhalten. Neuer nächster Schritt: G09 gemeinsamer ViewPort und Analyse→Preview-Transform, zunächst mit Fail-Test und synthetischer/virtueller Prüfung.

## Neuester Stand – 2026-11-22T23:25:55.441614+01:00 – ViewPort und Preview-Abbildung

Gesamtziel weiterhin ACTIVE und unveraendert. Neueste APK SHA25635067f1628c31a7e12bd4f6ae475b5aaa1ccc2f911fb7aa0640fc9ef75be6c5b; Build evidence/2026-11-22/build-231755-051648/receipt.json mit50 JVM PASS. Gesamte Android-Suite25 PASS in evidence/2026-11-22/emulator-tests-231950-767060/receipt.json. Gemeinsamer ViewPort/Sensor-Matrixabbildung, Inverse, Letterbox und tatsaechlicher Resize720x1280->720x480 mit neuer Generation belegt. Ein echter Resize-Haenger wurde reproduziert und nach Layout gepostet repariert; Timeout unveraendert. Alle Host-Regressionen erneut mit dieser neuesten APK PASS: acht Namen/Prozessstopp/alte3Partien7Events exakt, Punkte20-Restart-Undo0-Restart0 und Kameraverweigerung mit getrenntem Spielstatus/unveraendertem Journal. Bericht evidence/2026-11-22/projection-cycle/CYCLE_REPORT.md.

Diese Ergaenzung ist der aktuelle Wiederaufsetzpunkt; saemtliche aelteren APK-/Pause-/Pending-Angaben bleiben Historie. AVD regulaer beendet, keine laufenden Tests/Builds. Bei unveraenderten Quellen keine unnoetige Wiederholung aller bestandenen Tests. Naechster Modulschritt: lizenzgepruefte reale Board-Daten/Profilbasis und sicherer Replay-/Erfassungsvertrag, dazu G09 physische Muster-/Zoom-/Rotation-/Fokus-/Torch-/Capture-Tests vorbereiten. Keine echte Board-/Tip-/Kalibrierung/Automatik fertig; TTS/AR/Blinddaten/Langlauf offen; Release ROT.


## Neuer aktiver Stand – 2026-11-22T23:51:46.716458+01:00

Ergänzung auf Nutzerwunsch. Vollständiges Gesamtziel unverändert und aktiv: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Neueste APK SHA256 f849674deeeeb0f1b46dc4f1577fcb2bc0d646230ed1da986519e95729452f65. Build evidence/2026-11-22/build-233834-142165/receipt.json:50 JVM PASS; evidence/2026-11-22/emulator-tests-234601-255770/receipt.json:33 Android-Tests PASS; sechs gesonderte synthetische Python-Vertragsfälle PASS. Unabhängige Setup-/Prozess-/Undo-/Kameraverweigerungsregressionen mit derselben APK PASS. Bericht: evidence/2026-11-22/capture-cycle/CYCLE_REPORT.md. Kein physisches Gerät, keine automatische Erkennung/Kalibrierung/Wertung; Release ROT.

Freiwillige lokale Diagnoseaufnahme mit Einzel-Einwilligung, PNG/Metadaten/Hash und klarer Emulatorherkunft integriert. Kein Bild ohne Zustimmung, kein Upload, keine Punktebuchung. Ein virtueller640x480-Buffer im ignorierten Cache ist strukturell unabhängig geprüft; weder Ground Truth noch Trainingsfreigabe. G11/G21 nun ACTIVE für Vorbereitung, nicht PASS. Reale Datenvalidierung mangels Rechte-/Annotations-/Hardwarebelegen blockiert. Lizenzwidersprüche und Bootstillstand dokumentiert, nicht verschwiegen.

Vorheriger Tracker vollständig bytegenau: evidence/2026-11-22/capture-cycle/tracker-before.json. Alle bisherigen progress_history-Einträge unverändert, alte Gate-Notizen als Präfix erhalten. Frühere Pausen-/Terminnotizen sind historische Stände; der aktuelle Goal-Status ist aktiv. Kein neues Goal, kein Gesamtabschluss, kein Push.

Beim Fortsetzen zuerst AGENTS/Handoff-Vertrag, aktuellen Tracker, diesen neuesten Stand und Zyklusbericht lesen. Git-Status/Log prüfen; keine Änderungen blind zurücksetzen. AVD-Daten bleiben erhalten. Kein neuer Build nötig, solange Quellen/APKs dem aktuellen Receipt entsprechen. Nächster Modulschritt: Annotation-/Replay-Datenvertrag für Board-Beobachtungen mit ausdrücklich synthetischen Fixtures vorbereiten, danach lizenzgeklärte reale Daten/Hardware einbeziehen. Keine fremden Gewichte/Daten ungeprüft übernehmen; keine synthetische Quote als real ausgeben. Capture-Timeout/Stop-Lastfälle, hohe Schrift/Keyboard, Legacy-IO/typisierte Events, echte Kalibrierung/Tip-Tracking/TTS/AR/Langlauf bleiben offen.


## Neuer aktiver Replay-Stand – 2026-11-23T00:09:32.059201+01:00

Gesamtziel vollständig unverändert: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Lokal aus a523996 weitergearbeitet. App-/Engine-/Android-Testquellen und Buildkonfiguration unverändert; Audit38 Dateien/beide APKs/19 Originale exakt. Aktuelle APK SHA256 f849674deeeeb0f1b46dc4f1577fcb2bc0d646230ed1da986519e95729452f65; bisherige50 JVM/33 Android-/Hostbelege aus capture-cycle gelten für exakt diesen unveränderten Stand und wurden in diesem Toolzyklus nicht neu ausgeführt. Neuer Prüfstand:24 Python-Tests PASS (18 Replay/6 Capture), fünf bewusst künstliche/virtuelle Einzelbild-Fixtures in .local-tools/board-replay-fixture-20261123-003. Exakte Nachweise: evidence/2026-11-22/board-replay-cycle/CYCLE_REPORT.md und Unterordner verified/.

Replay-Auswerter bindet Dataset, Annotation, Kamerametadaten und Bild per SHA; Einwilligungs-Captures bleiben unverändert. Sichtbarkeit/Abstention/Fehler/Missing-Output im Nenner, gleiche Raum-/Kamera-/Board-/Capture-Gruppen/identische Bilder nicht über Partitionen verteilt. Alle generierten Boardbilder sind dieselbe synthetische Familie und haben keine erkennbaren Ziffern. Oracle-/Fehlervorhersagen testen den Prüfer; kein BoardDetector gelaufen, keine reale Erkennungsquote. Das echte gespeicherte Emulator-Farbmuster ist nur ein visuell geprüfter virtueller Negativfall. Kein automatischer Ground-Truth-/Trainings-/Scoringstempel; Release ROT.

Beim Wiederaufsetzen AGENTS/Handoff-Vertrag/Tracker, neuesten Stand und Zyklusbericht lesen; git status/log prüfen. Keine laufenden Gradle-/Instrumentation-/Emulatorprozesse gestartet; AVD-Daten aus Vorzyklus erhalten. Kein neuer Build erforderlich solange APK/Quelldaten dem aktuellen Receipt entsprechen. Neuer Fixture-Generator und exakte Aufrufe in docs/BOARD_REPLAY_FORMAT.md/ADR007; ursprüngliche Diagnosepixel liegen im ignorierten Cache und privaten AVD, nicht im Git. Ältere Fixture001/002 und Zwischenreports bleiben historisch, aktueller Nachweis nur Fixture003/verified.

Nächster konkreter Modulschritt: tatsächlicher pixelbasierter Board-Kandidatenpfad (zunächst explizit unbekannte Orientierung/Profile, Ablehnung statt erzwungener Wertung) mit Fail-Test auf den vorbereiteten Bildreplays; dann Adapter in Android integrieren und bauen/testen. BoardDetector/automatische Kalibrierung/Tip-Tracking/Spielerwechsel/TTS/AR/Langlauf/hohe Schrift und echte unabhängige Daten fehlen weiterhin. Keine manuelle Kalibrierpflicht als Produktänderung einführen. Reale Daten-/Rechte-/Hardwarevalidierung bleibt blockiert, andere lokale Arbeit möglich; Goal aktiv. Keine neuen Tools/Modelle/Bilder fremder Anbieter installiert, kein Push oder anderer Projektzugriff.

Bisheriger kompletter Tracker: evidence/2026-11-22/board-replay-cycle/tracker-before.json. Vier bisherige Historieneinträge und alte Notizen unverändert erhalten; dieser fünfte Stand ergänzt. Frühere Pausen-/Termine sind historische Einträge, keine neue Pause.


## Neuer aktiver Pixel-Stand – 2026-11-23T00:56:47.444896+01:00

Gesamtziel vollständig unverändert: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Ausgangscommit19f0765. Aktuelle Debug-APK SHA256 5cd720b819cfad2194804bce32337a5946d8642b37396b146aee610990681057; Test-APK8e2555f73ad735ba48248561e5d171ef7590296c96125274a99a6552d197f3a3. Build evidence/2026-11-23/build-004311-939250/receipt.json;55 JVM/36 Android/28 Python PASS, aktuelle Host-Setup-/Prozess-/Undo-/Kameraverweigerung ebenfalls PASS. Bericht evidence/2026-11-23/board-candidate-cycle/CYCLE_REPORT.md, letzte verifizierte Native-Ausgaben final-native/;116 aktuelle Build-/Quelldateien/beide APKs/19 Originale exakt, kein Remote/physisches Gerät0.

Neu: echter OpenCV4.14.0-Farbring-Kandidatenpfad, typed BoardObservation, Kopplung an Live-CameraX-Frame/Generation/PreviewProjection und gelbe Kontur ohne Resize. Beide synthetischen positiven Bilder werden lokalisiert, sichere Negative/Teilansicht abgewiesen. Reproduzierten Perspektivfehler durch getrennte Innen-/Außenkoniken repariert, Schwellen unverändert. Ausgaben haben immer UNKNOWN-Profil, keine belegte D20-Orientierung und scoringReady=false; unabhängiger Replay zählt0/10 Landmarken und0 Kalibrierungen. Keine reale Erkennungsquote oder autonome Buchung.

OpenCV-AAR123MB/SDK319MB aus offiziellen Quellen im ignorierten Cache, Version/SHA/Lizenzen geprüft. Alle8 gepackten nativen Bibliotheken byteidentisch;53 Original-Lizenzhinweise, auch Intel-/andere Bedingungen. Unerwartetes Netzwerkstatusrecht entfernt, gepackte Rechte/Signatur/16KiB-ZIP-/ELF-Struktur geprüft; kein echter16KiB-/A55-Test. Universal-APK153MiB/4 ABIs; Verteilung/Performance/Langlauf offen. Build verwendet tools/prepare_opencv.py und Locks automatisch; direkter Gradle-Weg verlangt bereits geprüften Cache. Hashgebundene Assets/Lizenzbytes per .gitattributes -text bewahrt. Frischer Noticecache ohne Netzwerk getestet. Gesamt-Lizenz/SBOM/Projektlizenz bleibt offen.

Beim Fortsetzen AGENTS/Handoff-Vertrag, Tracker und neuesten Stand/Zyklusbericht lesen; git status/log prüfen, keine Änderungen blind zurücksetzen. Alle fehlgeschlagenen Zwischenbuilds/-tests bleiben historische Rohbelege. Finale APK ist5cd…, nicht befd/fbaf/8d aus früheren Zwischenständen. Alte Resume-/Pausen-/Terminabschnitte bleiben historisch, aktuelles Goal ist aktiv. Eigene Projekt-AVD wird nach Abschluss regulär beendet; Daten bleiben erhalten. Kein neuer Build/Test nötig solange Quellen/APKs dem finalen Receipt entsprechen. Präzise Tool-/Download-/Licence-Bindungen in ADR008.

Nächster konkreter Schritt: reale, rechtlich nachweislich nutzbare personenfreie Board-Fotos als klar getrennte Referenzquelle recherchieren/importieren und annotieren (bestehendes Diagnose-Schema nicht als echten Sensorbeleg umetikettieren), Kandidaten daran testen/verbessern. Danach automatische Orientierung/Profil, unabhängige Kalibrierungsresiduen/Linsen-/Zoombelege; Dartspitzen/Tracking/Entnahme/Wechsel/TTS/AR/hohe Schrift/Langlauf weiter offen. Keine fremden Gewichte ohne eigene Rechteprüfung, keine verpflichtende Handkalibrierung als Produktänderung. G04 mangels Hardware BLOCKED; lokale Arbeit möglich; Release ROT.

Fünf bisherige Historieneinträge und alte Gate-Notizen/Protokollpräfixe erhalten; kompletter vorheriger Tracker unter evidence/2026-11-23/board-candidate-cycle/tracker-before.json. Dieser sechste Stand ergänzt den vollständigen Auftrag; kein neues Goal/kein Gesamtabschluss/kein Push.


## NUTZERPAUSE UND ZWEI AUTORISIERTE STARTS – 2026-11-23T01:01:45.926606+01:00

Nutzer meldet erneut7% Kontingent und verlangt JETZT Sicherung/Stopp sowie einmalige Wiederaufnahme nach3,5 und6 Stunden. Keine weitere Featurearbeit bis zum beauftragten Start. Gesamtziel unverändert, nicht komplett. Die Pausenanforderung wird nach Sicherung über das Goal-System auf paused gesetzt; dies ist keine Fertigmeldung. Geplante Starts am23.11.2026 um04:28:27 und06:58:27 Europe/Berlin, Bezug erste Erfassung der Anfrage00:58:27. App-Terminannahme und IDs werden im nächsten Abschnitt ergänzt. Keine dauerhaften Wiederholungen anlegen.

Exakter technischer Stand im vorherigen Abschnitt und board-candidate-cycle/CYCLE_REPORT.md: finale APK5cd720b819cfad2194804bce32337a5946d8642b37396b146aee610990681057;55 JVM/36 Android/28 Python PASS, alle Hostregressionen mit aktueller APK PASS. Alle Tests/Builds terminal. Eigene neo-api36-VM samt Launcher/QEMU regulär beendet, AVD/Journaldaten erhalten (final-shutdown.txt). 116 Build-/Quelldateien/beide APKs/19 Originale exakt; kein Remote/Push und kein physisches Gerät.

Bei Wiederaufnahme zuerst AGENTS + verbindliche Handoff-Dateien, aktuellen Tracker, die jüngsten Wiederaufsetzabschnitte und aktuellen Zyklusbericht lesen. Gitstatus/log prüfen; neuere Arbeit bewahren. Kein unnötiger Build oder Emulatorstart. Nächster Gate-Schritt sind rechtlich geklärte personenfreie reale Board-Bildreferenzen und korrekt deklarierter Import/Annotationsvertrag; dann Kandidaten daran verbessern, anschließend Orientierung/Profil/Kalibrierung. Die synthetischen Raster haben keine Ziffern, ihr D20 ist Generatorwissen. Keine echte Erfolgsquote/Hardware-/Scoringfreigabe daraus ableiten.

Bei jedem autorisierten Start die vollständige bestehende Zielverfolgung prüfen und additiv aktualisieren. Erstes Lebenszeichen/Audit vor neuem Arbeitszyklus. Wenn der erste Start noch läuft, beim zweiten Termin keine zweite VM/keinen parallelen Gradle-Lauf und kein neues Goal anlegen: aktuellen Stand prüfen/aktualisieren und laufenden Loop fortführen. Keine weitere Zeitplanung selbst erzeugen. System-/Kontingentgrenzen respektieren, kein Resetkredit ohne gesonderte ausdrückliche Zustimmung. Die Termine garantieren keine Kontingentrücksetzung. Bei fehlendem automatischem Start genügt späteres „Weiter“ anhand dieses Standes.


## AUTOMATISCHER START 1 / ZEITPLAN NACHGEWIESEN - 2026-11-23T04:43:02.537259+01:00

Der gesamte Entwicklungsstand wurde vor der Kontingentgrenze lokal als Commit536593a gesichert. Dieser neue Abschnitt ergaenzt alle alten Abschnitte. Das vollstaendige Produktziel bleibt unveraendert und unerreicht; kein neues Goal, keine Fertigmeldung und kein Push.

Zeitlicher Ablauf: Nach der ausdruecklichen Stoppanforderung00:58:27 CET waren alle eigenen Emulator-/Build-/Testprozesse beendet und alle Daten erhalten. Vor Abschluss der administrativen Pausen-/Terminmeldung setzte das System das bestehende Goal automatisch auf usageLimited. Der oben angekuendigte manuelle Wechsel auf paused wurde daher nicht ausgefuehrt; der damalige Eintrag bleibt als historische Absicht erhalten. Der erste beauftragte Einzelstart dartvision-neo-einmalig-fortsetzen wurde am23.11.2026 um04:28:27.953 Europe/Berlin tatsaechlich ausgeloest. Dessen einmaliger Zeitplan wurde nach Ausfuehrung mit der Automationsfunktion geloescht; Konfiguration zu Beweiszwecken im Projekt archiviert. Kein weiterer erster Start ist offen.

Beim ersten Start: aktuelle Projektdateien und unveraenderte Buildbelege auditiert. Audit04:32:50 CET PASS:116 Build-/Quelldateien, beide APKs und19 geschuetzte Originale exakt, keine Remotes, physische Geraete0. Kein neuer Build, kein Emulatorstart, keine wiederholten JVM-/Android-/Python-Laufzeittests und keine neue reale Bildreferenz in diesem Wiederaufnahme-Audit. Die bestehenden bestandenen55 JVM/36 Android/28 Python plus Hostregressionen bleiben an die aktuelle APK5cd720b819cfad2194804bce32337a5946d8642b37396b146aee610990681057 gebunden. Belege: evidence/2026-11-23/resume-start1/checkpoint-audit.json sowie board-candidate-cycle/CYCLE_REPORT.md.

Der zweite und letzte autorisierte Start ist vom App-Werkzeug angenommen und ACTIVE: dartvision-neo-zielverfolgung-start-2, am23.11.2026 voraussichtlich06:58:51.340 Europe/Berlin (etwa06:59; sechs Stunden nach der urspruenglichen Anfrage, Rundungsdifferenz24s). Derselbe Chat/Projektordner, genau ein noch zukuenftiger Termin; kein unbegrenzter Wiederholungsplan. Prompt liest den jeweils neuesten Wiederaufsetzpunkt und erhaelt bestehenden Goal-/Trackinginhalt. Falls bereits gearbeitet wird, keine zweite VM/Gradle-Instanz. Dateien first-fired-automation.toml und second-scheduled-automation.toml dokumentieren die angenommenen Konfigurationen. Keine weiteren Termine erzeugen.

Offener Laufzeitstatus: get_goal lieferte beim ersten Start wiederholt usageLimited, trotz ordinaryUsageAllowed=true und98% freiem Fuenfstunden-/26% freiem Wochenkontingent in der aktuellen Nutzungsabfrage. Ursache nicht nachgewiesen; keine Aktivierung des nativen dauerhaften Goal-Loops behaupten. Die angebotene Goal-API kann diesen Status nicht auf active setzen; System-/Benutzerfortsetzung abwarten. Keine Resetkredite gekauft/verwendet und keine internen App-/Goaldateien editiert. UI-Fallback wurde vor einer Bedienaktion beendet: Computer-Use-SKILL verweist zwingend auf guidance.md; dessen Zeile241 verbietet ausdruecklich die Automatisierung der ChatGPT-Desktopoberflaeche. Die aufgelistete Ziel-App heisst ChatGPT. Keine UI-Taste gedrueckt/kein Goal umgangen. Der beauftragte Weckruf und lokale Zielverfolgungs-Audit haben stattgefunden; eine dauerhaft aktive native Goal-Verfolgung ist damit nicht belegt.

Naechster Entwicklungsauftrag bleibt: rechtlich nachweisbar nutzbare personenfreie reale Board-Bildreferenzen recherchieren, korrekt als externe Referenzen importieren/annotieren, Kandidaten daran pruefen; danach Orientierung/Profil/Kalibrierung. Kein Foto als physischer CameraX-Sensorbeleg umetikettieren. Profil/Orientierung unbekannt und Scoring gesperrt; Release ROT. Bei naechstem Start zuerst diesen Abschnitt, AGENTS/Handoff/Tracker und die neueren Gitcommits lesen. Vor Fortsetzung Goal-/Kontingentstatus erneut pruefen; Grenzen respektieren, Daten erhalten. Dieser administrative Lauf endet nach Sicherung; Gesamtziel bleibt erhalten.


## ZWEITER AUTORISIERTER START / REFERENZVERTRAG - 2026-11-23T07:13:11.022621+01:00

Gesamtziel unveraendert: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Ausgangscommit65f6dee, gesicherter Android-Stand536593a. Zweiter und letzter beauftragter Weckruf empfangen mit2026-11-23T05:54:30.772Z (=06:54:30 CET); urspruengliche Sollzeit06:58:51 ist kein Beleg fuer sekundengenaues Ausloesen. Der lokale dokumentierte Zielverfolgungsloop wurde ausgefuehrt, Tracker additiv aktualisiert. Nativer App-Goal-Status bei erneuter Abfrage weiterhin usageLimited, normale Nutzungsabfrage erlaubte Arbeit (am Wiederbeginn86% Fuenfstunden-/24% Wochenrest). Keine native Aktivierung oder laufende Dauerfortsetzung behaupten; kein neues Goal/kein Gesamtabschluss/kein Resetkredit/keine Backenddateien editiert. Der verbrauchte letzte Einzelzeitplan wurde ueber automation_update geloescht, Konfiguration im Zyklusordner erhalten. Jetzt kein weiterer beauftragter Termin offen und keine neue Zeitplanung erzeugen.

Aktuelle APK5cd720b819cfad2194804bce32337a5946d8642b37396b146aee610990681057 und App-/Engine-/Buildquellen unveraendert: Audit116 Build-/Quelldateien, beide APKs/19 geschuetzte Originale PASS, keine Remotes/physische Geraete0. Bestehende55 JVM/36 Android sowie Hostregressionen aus build004311/board-candidate-cycle unveraendert belegt, in diesem Schritt nicht erneut ausgefuehrt. Kein Emulator/Gradle gestartet; gespeicherte Daten erhalten. Neue Python-Tooldateien separat perSHA in test-receipt.json gebunden.

Neu lokal getestet: tools/board_references.py und18 Vertragsfaelle. Offline-Import/Readback fuer externe JPEG-Originalreferenzen, konkrete Quellenrevision/Urheber/Lizenz/Hash und Attribution gebunden; keine Kamera-/Trainings-/Hardwarefreigabe moeglich. Vorhandene Capture-/Replay-Vertraege bleiben streng getrennt. JPEG-Headerpruefung ist keine Pixeldekodierung. Reale projektlokale NTFS-Junction im Test abgewiesen und nur die Verknuepfung entfernt, Ziel-Sentinel erhalten. Finale46 Python-Tests PASS/0 Fehler/Failures/Skipped,1.932s;32 Strukturchecks PASS. Fehlender-API-Fail und spaeterer Testcode-NameError sind unveraenderte historische Fehlerbelege, danach repariert und retestet. CLI-Import/Validate0, Kollisionsversuch1 mit bytegleichem Bestand, alter Capture-Validator lehnt Referenz ab1; ausdruecklich synthetischer Header, kein echter Fotoimport.

Drei konkrete Wikimedia-Quellen mit Autoren/Own-work-/Lizenz-/Revisions-/Dateigroessen-/publiziertemSHA1 geprueft. source-review.json bleibt PENDING: Der erste Originaldownload und ein normaler Retry an exakt derselben offiziellen URL nach497s lieferten HTTP429, zuletzt Retry-After120. Danach keine weiteren Anfragen/Hosts/Proxy-/Toolumgehungen.0 heruntergeladene reale Fotos,0 Sichtpruefungen/Imports/Annotationen/Detector-Laeufe; kein freigegebener Katalog/kein Foto-SHA256 erfunden. Die vorhandenen leeren Cache-Verzeichnisse unter .local-tools/board-photo-references-20261123 erhalten, nicht blind neu anlegen oder loeschen. Quellenmetadaten im Evidenzordner, Herkunft/Schema/Sicherheit in docs/BOARD_REFERENCE_FORMAT.md und ADR009.

Naechster exakter Arbeitspunkt: aktuellen Goal-/Kontingent- und Gitstand lesen, Quellen-/Netzbeleg download-retry.json respektieren; beim regulaeren spaeteren Wiederbeginn offizielle Original-URL begrenzt erneut pruefen, keine blinden429-Schleifen. Erst nach echten Bytes SHA/Sichtpruefung/Katalog vervollstaendigen und neuen Import wirklich daran ausfuehren. Danach expliziter JPEG-Decoder/Native-Detector-Adapter und ehrlich gekennzeichnete unreviewte Referenzannotation; weder Sensor-ID/Geometrie erfinden noch Agentenlabels als menschlich validiert ausgeben. Bekannte externe Entwicklungsfotos sind kein Blindtest; Unabhaengigkeitsgruppen unbekannt halten. Dann Orientierung/Profil/Kalibrierungsresiduen. Kein Scoring aus dem UNKNOWN-Ringkandidaten; alle No-touch-/17-Modi-/Vision-ohne-AR-/optionaler-AR-Pflichten bleiben. Reale Kamera/TTS/AR/Dart-/Langlaufgates offen, Release ROT.

Aktueller Zyklus: evidence/2026-11-23/board-reference-cycle/CYCLE_REPORT.md. Acht alte Historieneintraege und Gate-Notizpraefixe sowie beide Markdown-Praefixe bleiben erhalten; vorheriger kompletter Tracker im Zyklusordner. Dieser neunte Eintrag ergaenzt, er ersetzt keinen alten Auftrag.


## AKTIVES GOAL / ERSTER ECHTER REFERENZBILDLAUF - 2026-11-23T09:04:11.277660+01:00

Benutzer hat das bestehende Goal wieder aktiviert; get_goal bestaetigt active. Das ist der aktuelle Laufzeitstatus, fruehere usageLimited-/Pausen-/Terminabschnitte bleiben historische Eintraege. Kein neues Goal/kein neuer Timer/kein Push/keine Quoten-Resets. Voriger Goal-Turn war Fortschritt; aktueller Zyklus ebenfalls Fortschritt, kein Gesamtabschluss. Vollstaendiges Ziel unveraendert: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Ausgangscommitd2db022. Aktuelle wirklich gebaute APK a9fbc3acb7d0f0e6c1bf25235128fb7d4eee963aab86f99f88a803e1c0c4bcb7; Test-APK1f28ca11a8fcd18049342ec69c519d6872811c3b252f6ca76038af0bcf959899. Build085016-357902 BUILD SUCCESSFUL mit59 JVM/0 Fehler/Skipped;38 Android-Tests/API36 AOSP PASS41.665s;54 Python/0 Fehler/Skipped PASS. Aktuelle8-Namen-/Prozess-/Undo-/Kameraverweigerungs-Hostregressionen ebenfalls PASS. Audit123 Build-/Quelldateien/beide APKs/19 Originale exakt, kein Remote/physische Geraete0. Bericht evidence/2026-11-23/reference-native-cycle/CYCLE_REPORT.md.

Neu: BoardImageObservation ohne Kameraidentitaet; gleicher BoardCandidateDetector-Pixelalgorithmus mit Bildgeometrie oder echtem FramePacket. Kamera-Frame/Generation bleiben erhalten, Native-Kontur-/Coveragevergleich am positiven eigenen Raster identisch. Keine Schwelle gesenkt; Profil/Orientierung/Scoring weiterhin gesperrt. Vier neue JVM-/zwei neue Android-Faelle; alle bisherigen Regressionen erhalten. Anfangs fehlende Bild-API fuehrte zum dokumentierten Testkompilierungs-Fail. Ein zu frueher Emulatoraufruf wurde vom Boot-Guard vor Installation/Tests abgewiesen, danach dieselbe nachweislich lebende VM weiterbenutzt, kein zweiter Start.

WMF-Originale trotz5654s Abstand weiter429/Retry-After120. Keine Umgehung. Eine andere unabhaengige Autorenquelle erfolgreich: Flickr-Foto3202965544 von friggy_30, offizielle oEmbed-Antwort CC BY2.0; publizierte1024x972-Rendition310813Bytes, SHA256e8f542abd8801f527346d8cb83aea1157f457b26fb8205ee7fa0dc725c22e4ef. Tatsachlich nach Hashpruefung gesichtet, keine Personen sichtbar; abgenutzte fast einfarbige Scheibe mit Dart. Agentenbeobachtung, keine menschliche Annotation. Expliziter Schema2-Publishervertrag, keine erfundenen Commons-Revisions-/SHA1-/Kamerawerte. JSON-Embed-HTML wird nicht ausgefuehrt. Quelle/Lizenz/Attribution samt Foto liegen bytegebunden nur im Test-APK unter app/src/androidTest/assets/reference-photos/flickr-3202965544; Haupt-APK enthaelt das Foto nicht. Alle4 Dateien inpackaged-reference-Beleg exakt. Vollstaendige Daten jetzt offline im Repo verfuegbar; nicht erneut herunterladen/duplizieren oder alte Meta-Caches loeschen.

Echter Android-Decoder und nativer Pixelpfad liefern fuer dieses Foto NO_COLOR_PATTERN,0 Kandidaten/0 Landmarken/keine Kalibrierung. Ergebnisexportnative-reference-analysis.json gegen Log-SHA geprueft. Dieses konkrete Nichterkennen ist naechster Entwicklungsantrieb, keine Erkennungsquote. Keine Sensor-Kamera-/Hardware-/Trainings-/Blinddatenfreigabe. Einzelne27.232ms im Emulator kein Telefon-/P95-Benchmark. Referenzformat docs/BOARD_REFERENCE_FORMAT.md und ADR010 beachten; Schema1-Capture bleibt unveraendert.

Exakter naechster Schritt: farbunabhaengigen Strukturkandidaten an eigenen grauen Positiv-/Negativfixtures und dieser echten bekannten Entwicklungsreferenz entwickeln; zusaetzliche unabhaengige rechtlich dokumentierte Referenzen sammeln. Keine Schwellenblindabsenkung/Standardprofilvermutung/Geometrie aus Handlabels als Automatik ausgeben. Danach Ziffern/Orientierung/Profil/Kalibrierungsresiduen; Dartspitzen/Tracking/Commit/Entnahme/Wechsel/TTS/AR/hohe Schrift/Langlauf weiter offen. No-touch und universeller Vision-ohne-AR-Standard bleiben Ziel, kein Ersatz durch dauerhafte Handwertung. Release ROT, Gesamtgates4 PASS/9 ACTIVE/11 OPEN/1 BLOCKED.

Eigene API36-AVD wurde einmal gestartet (Launcher18848/QEMU24980); alle aktuellen Build-/Testjobs terminal. Vor jeder weiteren AVD-Aktion echte Prozess-/ADB-Lage und AVD-Namen frisch pruefen, nicht aus einer alten Statusdatei Lebenszeichen ableiten; keine parallele VM/Gradle-Instanz. Aktueller VM-Zustand wird am Zyklusende separat gesichert. Alte Nutzerdaten unangetastet, Kamera-Testberechtigung restauriert. Neun alte Historieneintraege/Notizpraefixe/Markdownpraefixe erhalten, vorheriger kompletter Tracker im Zyklusordner. Dieser zehnte Stand ergaenzt und erhaelt den gesamten Auftrag.


## KONTINGENTPAUSE / STRUKTURPFAD / EXAKTER WIEDERAUFSETZPUNKT – 2026-11-23T09:50:32.593910+01:00

Dieser neue Stand ergänzt sämtliche alten Inhalte. Aktueller Nutzerauftrag: JETZT sichern/stoppen, zwei einmalige Starts in3,5 und6 Stunden, dabei jeweils bestehende Zielverfolgung lesen/additiv aktualisieren/fortführen. Historische Timer sind verbraucht; die jetzt neu beauftragten Termine werden separat nach Annahme dokumentiert. Bestehendes Goal nicht neu anlegen/abschließen oder verkleinern. Runtime beim Sichern active; explizite Pause wird am Ende gesetzt, tatsächliches Ergebnis separat festhalten. Zeitpläne sind keine Kontingentgarantie; keine Resetkredite/Bezahlung.

Vollständiges unverändertes Hauptziel: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Arbeitswurzel ausschließlich C:\Projekte\DartVision-NEO-Codex-Ultimate, Windows/PowerShell. Zuerst AGENTS und Handoff START_HIER/01/02/03 sowie übrige verbindliche Dokumente, aktuellen Tracker/neueste Protokoll- und Wiederaufsetzabschnitte lesen. Alte Abschnitte sind Geschichte; neueste Belege/Git sind maßgeblich. Aktueller Ausgangscommit d78e2c3cf4559a07697af519f9a4a83537a7d3d0; der nächste lokale Sicherungscommit enthält diesen Stand. Kein Push/Remote,19 Originale geschützt, keine App-Deinstallation/Datenbereinigung/fremde Projekte. Eigene App de.dartvision.neo.dev. Physisches Gerät0, reale Tests nicht behaupten.

Aktuelle APK DartVision-NEO-0.1-debug.apk SHA256 9191f6f43309fc9c041c4bc96bab88d50746878b1bd1e2fdab4332dad5c8b349; Test-APK 6b230a4cca583f354d5acf77311f0fae4dae78ea3238e086117cbe1c4c3be758. evidence/2026-11-23/build-093528-201487/receipt.json:68 JVM PASS. evidence/2026-11-23/emulator-tests-093742-717942/receipt.json:41 Android API36 AOSP PASS. Alle drei Hostregressionen mit DIESER APK PASS;8 Namen/alle alten Daten erhalten,20→Restart20→Undo0→Restart0 und Kameraverweigerung/Journalschutz geprüft, Berechtigung restauriert.132 Build-/Quelldateien/beide APKs/19 Originale exakt;32 Strukturchecks PASS.54 Python PASS historisch vom vorherigen Zyklus, aktuell nicht erneut ausgeführt. Keine unnötigen Builds bei unverändertem Quell-/APK-Audit.

Technik: Farbpfad bleibt; neuer begrenzter Graustruktur-Fallback mit nativem Canny/Hough und purem Kotlin-RadialBoardFinder, typisierte Unterstützung und neue echte Pixeltests. Bekannte reale Flickr-Referenz3202965544 nun CANDIDATE/RADIAL_STRUCTURE, ProfilUNKNOWN, Orientierungfalse, scoringReadyfalse,0 Landmarken. Foto/Attribution bereits vollständig offline in Testassets; keine erneute Beschaffung nötig. Ein einzelner Emulatorlauf335,8881ms, kein Telefon-/P95-Beweis. Das72-Punkt-Affinemodell ist am Doppelring sichtbar ungenau; reference-outline.png + outline-review.json dokumentieren das. Kein exaktes Boardraster/Auto-Kalibrierung/Tip-/Score-Nachweis. Alle alten und Zwischen-Fails unverändert gesichert. Vollständige Datei-/Befehls-/Test-/Fehler-/Risikomatrix: evidence/2026-11-23/structure-cycle/CYCLE_REPORT.md.

Genauer Wiedereinstieg: erst Gitstatus/log, native Goal-/Kontingentlage und aktuelle Belege prüfen. Tracker additiv ergänzen; kein neues Goal. Bei noch laufendem ersten Termin am zweiten Termin keine zweite VM/Gradle-Instanz starten, aktuellen Arbeitsstand prüfen und denselben Loop fortführen. Während dieser Pause KEIN neuer Entwicklungsschritt. Nach autorisiertem Start zuerst Architektur-/Release-Dokumentation des bestandenen Moduls ergänzen, dann tatsächliche Ringkanten/projektive Geometrie und Residuen mit Fail-first-Tests erarbeiten. Grobe affine Kontur niemals als deckungsgleiches Scoringraster freigeben. Zusätzliche unabhängige lizenzierte Referenzen, Ziffern/Orientierung/Profil folgen; komplette autonome Treffer-/Entnahme-/Wechsel-/TTS-/AR- und reale Geräte-/Langlauftests bleiben offen. Release ROT;4PASS/9ACTIVE/11OPEN/1BLOCKED.

Eigene VM neo-api36/5554 wurde nach frischer Namens-/Prozessprüfung regulär geschlossen (Launcher19788/QEMU8420), kein Wipe; shutdown-request.json und abschließender Prozessbeleg prüfen. Alle Builds und Tests bereits terminal, keine offenen Testjobs. Beim nächsten Bedarf zuerst tatsächliche Prozesslage prüfen; genau einmal python tools/start-emulator.py --api 36 verwenden, Boot abwarten, keine Parallel-VM. JDK/SDK/pinnedGradle/OpenCV unverändert, Pfade im Bericht/älteren Wiederaufsetzabschnitten. Quellenprüfung python tools/audit-checkpoint.py --build-receipt evidence/2026-11-23/build-093528-201487/receipt.json --output NEUE_DATEI_UNTER_evidence; niemals bestehende Evidenz überschreiben.


## TERMINBESTÄTIGUNG UND TATSÄCHLICHE PAUSE – 2026-11-23T09:53:22.288261+01:00

Erste lokale Sicherung b503071 auf d78e2c3. Dieser Abschnitt ergänzt alle alten Inhalte. Beide neuen App-Zeitpläne erfolgreich ACTIVE im selben Chat angenommen: dartvision-neo-zielverfolgung-wiederstart-1 erwartet 2026-11-23T13:16:38.659000+01:00; dartvision-neo-zielverfolgung-wiederstart-2 erwartet 2026-11-23T15:46:47.854000+01:00. Europe/Berlin. Je ein zukünftiger Start, kein dauerhafter Wiederholungsauftrag. Die Konfigurationen sind unverändert im Projekt archiviert.

Bestehendes natives Goal auf ausdrücklichen Nutzerauftrag tatsächlich pausiert (update_goal paused); vollständiges Objective erhalten, kein neues Goal und kein Gesamtabschluss. Die vereinbarten Termine autorisieren das Ende dieser Pause. Bei jedem Start neueste Dateien/Belege lesen, Tracker additiv aktualisieren und denselben vollständigen Zielverfolgungsloop fortführen. Wenn der erste Start noch läuft, beim zweiten keine zweite VM/Gradle-Instanz. Verbrauchte Einzelzeitpläne über App-Zeitplanung entfernen; keine weiteren Termine erzeugen. Kontingent/Host können den Start verzögern, keine garantierte Rücksetzung/kein Resetkredit.

Eigene VM/Launcher/QEMU/Java sind beendet, Daten erhalten, keine offenen Build-/Testjobs. Kein weiterer Entwicklungszyklus vor Wiederbeginn. Belege evidence/2026-11-23/structure-cycle/scheduled-restarts.json und goal-pause-result.json. Technischer Wiederaufsetzpunkt: vorheriger Abschnitt sowie tracking/STAENDE/NEUER_STAND_20261123T085032Z.md und structure-cycle/CYCLE_REPORT.md.


## AKTIV WIEDER AUFGENOMMEN / GEMESSENE ANONYME RINGKANTEN – 2026-11-23T12:24:21.395068+01:00

Benutzer hat das bestehende Goal jetzt wieder aktiviert; get_goal active ist belegt. Dies ergänzt alle alten Pausen-/Timer-/Fortschrittsabschnitte. Keine neue Zielanlage/Verkleinerung/Gesamtfertigmeldung/Pause. Die beiden zuvor beauftragten Einzelstarts13:16/15:46 CET sind noch zukünftig; nicht löschen/als verbraucht ausgeben oder weitere erzeugen. Falls ein Termin bei bereits laufendem Loop eintrifft, neuesten Stand additiv prüfen/aktualisieren; keine zweite VM/Gradle-Instanz.

Vollständiges unverändertes Ziel: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Arbeitswurzel ausschließlich C:\Projekte\DartVision-NEO-Codex-Ultimate, Windows/PowerShell. AGENTS/Handoff/Vertrag/Tracker/neueste Protokoll- und Wiederaufsetzabschnitte lesen; Git und neueste Belege sind maßgeblich. Ausgangscommit 4fa9a57649859ccc95ada34a895dc3ccabfc93f7; nächster lokaler Commit sichert diesen Zyklus, git log/status prüfen. Keine fremden Projekte/Apps, Datenlöschungen/Push/Remotes/Zahlungen/Resetkredite.19 Originale geschützt,0 physische Geräte, Release ROT. Alte Inhalte/12 Historieneinträge bleiben erhalten, dieser Stand ist der13.

Aktuelle APK e0391a096a1126d6b5d9e9f277830cc0c421895a0f510988ba7a3bdd04866e3c, Test-APK 59044319db931460e6346631db14a2a6836241cd503b8363cc1af1f7afc5b55e. evidence/2026-11-23/build-121320-212505/receipt.json:76 JVM PASS/0 Fehler/Skipped; evidence/2026-11-23/emulator-tests-121457-263135/receipt.json:42 Android API36 PASS/46.859s. Alle drei aktuellen Hostregressionen ebenfalls PASS:8 Namen/Altjournal/Entwurf erhalten PID2647→2758;20→Restart20→Undo0→Restart0 PID2865→3257→3448;Kameraverweigerung ohne Datenänderung/Berechtigung restauriert.134 Quellen/Buildinputs/beide APKs/19 Originale exakt,32 statische PASS. Bestehende54 Python nicht erneut ausgeführt; aktuelle separate Replay-CLI2 synthetische TP/0FP/FN/1TN/1unassessable,Emulator1TN/0FP;0/10 Landmarken/0 vollständige Geometrien.

Neu: RingEdgeFinder/EllipseEdgeFitter misst tatsächliche Graustufenkanten mit freiem Ellipsenzentrum, kontrolliert Abdeckung/Quadranten/Lücken und getrennte gerade Fit-/ungerade Kontrollstrahlen. BoardCandidate.measuredRings kopiert bis2 RingEdgeEvidence mit Restfehlern in320px-Analyseeinheiten und rawBuffer-Kontur. Grobe Suchkontur unverändert, RingidentitätUNKNOWN/ProfilUNKNOWN/Orientierungfalse/Scoringfalse. Beide Adapter erhalten echte Framebindung bzw. reine Fotogeometrie. Keine Game-/DB-/TTS-/AR-Buchung. Neuer Predictor opencv-radial-with-measured-ring-edges-v3. Farbpfad unverändert.8 neue JVM-/1 zusätzlicher Android-Test, bestehende positiv/negative native Regressionen erhalten.

Bekanntes lizenziertes Flickr-Bild3202965544 bereits vollständig offline, keine Neubeschaffung nötig. Nun2 anonyme Kantengeometrien:29/36 und26/36 gestützte Kontrollstrahlen, P951.2101 und0.7425 ANALYSEpixel. Keine Ringzuordnung/Kalibrierung. Eine einzelne Emulatoranalyse723.3072ms, kein Telefon-/P95-Beweis. Grüne Diagnosekurven sehen plausibler aus als grobe gelbe Kontur, Agentenreviewunreviewt; fehlende7/10 Richtungen nicht verschweigen. Kein menschliches Ground Truth/Blindtest/reale Erfolgsquote. Bericht evidence/2026-11-23/ring-geometry-cycle/CYCLE_REPORT.md, ADR011, native-reference-analysis.json + Log-SHA, measured-ring-diagnostic.png mit Attribution/outline-review.json.

Exakter nächster Arbeitspunkt: aktuelle Goal-/Git-/Quellen-/APK-Lage prüfen, keine unveränderten erfolgreichen Tests blind wiederholen. Projektive Konsistenz mehrerer Koniken und Linienkonvergenz vorbereiten, tatsächliche Ringzuordnung/Profil-/Ziffernevidenz und sichere Gegenbeispiele entwickeln; Daten-/Linsen-/Config-/Bewegungs-/Residuenprüfung und Laufzeitmessung offen. Eine anonyme Kante nicht als äußeren Doppelring oder fertige Kalibrierung verwenden. Zusätzliche unabhängige lizenzierte Referenzen/humanGT folgen; gesamte autonome Tip-/Commit-/Entnahme-/Wechsel-/TTS-/AR-/physische UX-/Langlaufkette bleibt verbindlich offen. Nicht auf Pflicht-Handwertung umstellen. G11ACTIVE/G12OPEN/G22OPEN;4PASS/9ACTIVE/11OPEN/1BLOCKED.

Alle Builds/Tests terminal, eigene neo-api36-VM Launcher18580/QEMU22844 regulär beendet (shutdown-Belege prüfen), Daten erhalten. Vor Bedarf tatsächliche Prozesslage/AVD-Namen frisch prüfen; python tools/start-emulator.py --api 36 genau einmal, Boot1 ABWARTEN, erst dann Tests. Ein zu früher Aufruf wurde diesmal vor Tests abgewiesen; nicht wiederholen. Keine Parallel-VM/Gradle-Instanz, kein Wipe. JDK17/Gradle8.13/SDK36/OpenCV4.14 unverändert gepinnt. Quellenvergleich: python tools/audit-checkpoint.py --build-receipt evidence/2026-11-23/build-121320-212505/receipt.json --output NEUE_DATEI_UNTER_evidence. Kein Überschreiben alter Belege.


## AKTIVES GOAL / PROJEKTIVE RINGPAAR-KONSISTENZ – 2026-11-23T12:48:58.498718+01:00

Dieser Stand ergänzt alle13 alten Historieneinträge und sämtliche alten Texte. Bestehendes Goal active, kein neues Ziel/Pause/Gesamtabschluss. Vollständiges unverändertes Hauptziel: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Arbeitswurzel nur C:\Projekte\DartVision-NEO-Codex-Ultimate, Windows/PowerShell; AGENTS/Handoff/Produktvertrag/Tracker/neuesten Wiederaufsetzstand zuerst lesen, Git/aktuelle Belege prüfen. Ausgangscommit aaaa7fc428a5a38164b726c43f6c310b6a8001bc; nächster lokaler Commit enthält diesen Zyklus. Keine fremden Projekte/Apps, Datenbereinigung/Deinstallation/Push/Remotes/Zahlungen/Resetkredite.19 Originale geschützt,0 physische Geräte. Beide bereits beauftragten zukünftigen Einzelstarts13:16/15:46 CET nicht als verbraucht ausgeben oder weitere erzeugen. Bei laufendem Loop keine zweite VM/Gradle-Instanz.

Aktuelle APK 4df8527950f3d4b73fbefba4eeaceeacca1c076fb66da13523bae6751854ffbe, Test-APK b91b6ac2a314b37316787c802bde6bb922de3ee9a438a778dc3c7d0b404fc474; evidence/2026-11-23/build-123757-658252/receipt.json:82 JVM/0 Fehler/Skipped PASS; evidence/2026-11-23/emulator-tests-124012-361831/receipt.json:42 Android/API36 PASS44.385s.6 zusätzliche JVM-Fälle und erweiterte native Paar-/Crop-Prüfungen. Alle aktuellen Hostregressionen PASS:8 Namen PID2678→2786, Entwurf/Journal/alte3Partien7Events erhalten;20→Restart20→Undo0→Restart0 PID2893→3277→3468;Kameraverweigerung ohne Datenänderung/Recht restauriert.136 Quellen/Buildinputs/beide APKs/19 Originale exakt;32 statische PASS.54 Python historisch nicht erneut ausgeführt, aktuelle getrennte Replay-CLI2synthetischeTP/0FP/FN/1TN/1unassessable,Emulator1TN/0FP;0/10 Landmarken/0 vollständige Wertungsgeometrien.

Neu: RadialBoardHypothesis.lineCenter explizit aus tatsächlichem Linienkonsens. ProjectiveRingPair kontrolliert zwei anonyme gefittete Kanten auf gemeinsame Polare/Fluchtlinie/Metrik, verschiedene/nestende Ringe, Horizontabstand und Modellrest. Ein relatives reines UnorientedRingModel hat KEINE Scoring-API; Android transportiert nur getypte RingPairEvidence-Metriken und korrektes rawBuffer-Zentrum. Widersprüchlicher Konsistenzstatus/Bildraum abgewehrt. Predictor opencv-projective-ring-pair-v4. Keine Game-/DB-/TTS-/AR-Buchung, grobe Kontur unverändert/kein grünes Raster.

Bekanntes CC-BY-Flickr-Foto3202965544 bereits offline in Testassets.2 Kanten nun CONSISTENT_UNORIENTED, relatives UNKNOWN-Radienverhältnis0.6619241879570535, Polarmismatch0.0029159831/Formmismatch0.0040476470/maxnorm.MODELL-Radialrest0.0026979355. Das sind KEINE unabhängigen Pixel-/Kalibrierungsfehler oder echte Erkennungsquote. Ringrollen, D20/Profil/Linsen-/Bewegungs-/Config-Gültigkeit unbewiesen; scoringReadyfalse. Einzelner Emulatorlauf823.503ms, kein Telefon/P95-Benchmark. evidence/2026-11-23/ring-pair-cycle/CYCLE_REPORT.md, ADR012, source-review.json und actual native-reference-analysis.json + Log-SHA lesen. Primärrelation geprüft, eigene Zentrum-konditionierte Implementierung, keine Reproduktion fremder Kalibrierungsergebnisse.

Exakter nächster Schritt: neue aktuelle Goal-/Git-/Quellen-/APK-Lage prüfen; keine erfolgreichen unveränderten Tests blind wiederholen. Zusätzliche unabhängige lizenzierte reale Referenzen und tatsächliche Ringrollen-/Profil-/Ziffern-Pixelbelege. Relatives Verhältnis nur als Hypothese; zusätzliche Kanten/Ringbreiten/Linsen-/Bewegungs-/Restfehlerprüfung für automatische Kalibrierung. Danach echte Dartspitzen/Tracking/Evidence→Commit→Entnahme→Wechsel/TTS/AR und restliche UX-/Modi-/Langlauftests. Vollständiges No-touch-Produkt unverändert, G11ACTIVE/G12OPEN/G22OPEN, Gesamt4PASS/9ACTIVE/11OPEN/1BLOCKED, Release ROT.

Alle aktuellen Jobs terminal. Eigene neo-api36-VM regulär beendet, AVD-/Nutzerdaten erhalten; shutdown-Belege prüfen. Bei Bedarf erst echte Prozesslage/AVD-Namen, dann genau einmal python tools/start-emulator.py --api 36 und Boot1 ABWARTEN; keine parallele VM/schwerer Build. Quellenvergleich: python tools/audit-checkpoint.py --build-receipt evidence/2026-11-23/build-123757-658252/receipt.json --output NEUE_DATEI_UNTER_evidence. JDK17/Gradle8.13/SDK36/OpenCV4.14 unverändert gepinnt. Keine Belege überschreiben.


Präzisierung/nächster kleiner Geometrieschritt: Die aktuelle Paarprüfung kontrolliert Horizontnenner und radialen Modellrest an72 Stützpunkten je Ellipse, keine analytischen kontinuierlichen Extrema. Vor einer späteren Kalibrierungsweitergabe analytische Nenner-Untergrenze über die volle Ellipse mit gezieltem Extremfalltest ergänzen. Einzelpunktabbildung verweigert bereits jeden Nenner≤0.20. Das ist ein lokaler nächster Arbeitsschritt, kein physischer Blocker und keine Wertungsfreigabe. Danach zusätzliche reale Referenzen/Ringrollen-/Profil-/Ziffernevidenz wie oben.


## AKTIVES GOAL / KONTINUIERLICHER NENNER / ZWEITES REFERENZFOTO – 2026-11-23T13:17:52.364368+01:00

Dieser Stand ergänzt sämtliche14 alten Historieneinträge und Dokumentationspräfixe. Bestehendes Goal active; kein neues Ziel/Pause/Gesamtabschluss. Vollständiges unverändertes Ziel: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Nur C:\Projekte\DartVision-NEO-Codex-Ultimate, Windows/PowerShell. AGENTS/Handoff/Vertrag/Tracker/neuesten Stand zuerst lesen, Gitstatus/log/aktuelle Belege prüfen. Ausgangscommit 3d974e80c38b0f3b62fa9c4f40210e87b4b2bc58, nächster lokaler Commit enthält diesen Zyklus. Kein Push/Remote/fremdes Projekt/alteApps/Datenbereinigung/Zahlung/Resetkredit.19 Originale geschützt,0 physische Geräte. Beauftragte Einzelstarts13:16/15:46 CET nicht ohne tatsächlich empfangenen Weckruf als ausgeführt werten; keine neuen Termine/zweite VM/Gradle-Instanz erzeugen. Bei laufendem Loop neuesten Stand additiv prüfen/aktualisieren und denselben Loop fortführen.

Aktuelle APK e34a5c84133f436eef17ba369ec2abd8f471feb3ffa405d819047c2f8f681a13, Test-APK 3b5fa56254eaa063341db7e9332ee2ff4c3fccbd6dc69c6aa1063af4500aab82; evidence/2026-11-23/build-130256-918080/receipt.json:84 JVM/0 Fehler/Skipped PASS; evidence/2026-11-23/emulator-tests-130628-517599/receipt.json:43 Android/API36 PASS44.166s. Alle aktuellen Hostregressionen PASS:8 Namen PID2659→2764/Entwurf/alle Journalzeilen/alte3Partien7Events erhalten;20→Restart20→Undo0→Restart0;Kameraverweigerung ohne Datenänderung/Recht restauriert.140 Quellen/Buildinputs/beide APKs/19 Originale exakt;32 statische PASS.54 Python historisch nicht erneut ausgeführt, aktueller echter Schema2-Fotoimport und Replay-CLI separat. Replay2synthetischeTP/0FP/FN/1TN/1unassessable,Emulator1TN/0FP;0/10 Landmarken/0 vollständige Geometrien.

Neu: ImageEllipse.minimumProjectiveDenominator berechnet volle kontinuierliche Grenze C-hypot(U,V) mit32-ULP-Abzugsreserve. ProjectiveRingPair nutzt das Minimum beider tatsächlicher gefitteter Ellipsen; Nenner>0.20 unverändert.2 neue mathematische Regressionen/84gesamt. Nur radialer Modellrest noch72-stützpunktweise; Export benennt beide Bereiche. Keine physische Unsicherheits-/Kalibrierungs-/Scoringfreigabe. Predictor opencv-continuous-ring-denominator-v5. Keine Game-/DB-/TTS-/AR-/Rechte-/Tools-/Dependencyänderung. Erstfail83/1Fehler/Soll0.82214322647 statt0.82222616629 tatsächlich belegt; danach repariert/final84PASS.

Zweite echte lizenzierte Referenz jetzt offline: app/src/androidTest/assets/reference-photos/flickr-400463556, Autorrossination/CCBY2.0, veröffentlichte600x800-Rendition196677Bytes/SHA5126272e836b5229ff6834e432367811814296c68274bad6a518bb05e884dab2. Angeschnittene schräge elektronische/plastikartige blau/weiße Scheibe mit Darts, keine sichtbaren Personen beobachtet. Schema2/Attribution/Quellhash strikt importiert, keine Fake-Kamera-ID. Native echte Pixelanalyse NO_SUPPORTED_RINGS/0Kandidaten,304.0151msEinzellauf. Das ist eine Entwicklungsgrenze, kein Detector-/Profil-PASS oder humanGT/Blindtest/Trainingsbeweis. Bekannte erste Holzscheibe weiter1UNKNOWN-Kandidat/2Kanten/CONSISTENT_UNORIENTED/Ratio0.661924, kontinuierliches Minimum0.94144751043,536.4305msEinzellauf. Keine Telefon/P95-/Geschwindigkeitsbehauptung. Beide native Exporte am aktuellen Log-SHA gebunden. Alle8 Quelldateien bytegleich nur im Test-APK, nicht Haupt-APK.

Weitere Quellen: Flickr12392311/oEmbed404/0Bildbytes,345155709 CC BY-NC-ND2.0 im aktuellen strikten Katalog nicht zugelassen/nicht heruntergeladen,5596030960 CC BY-SA2.0 nur Metadaten. Keine erneute Anfrage/Umgehung alter WMF429-Originale. Nächster konkreter Schritt: zusätzliche VOLLSTÄNDIG sichtbare reale Scheibe mit aktueller Provenienz beschaffen (Commons-retained Original oder andere freie Quelle), keine Blind-/429-Retries/Lizenzlockerung. Dann Ringrollen-/Profil-/Ziffernevidenz/zusätzliche Pixelkanten und Teilansichts-/Verdeckungsausnahmen; keine Standardrolle nur aus Ratio freigeben. Reale Kalibrierung/Linsen/Bewegung/Config/Unabhängigkeit und komplette autonome Tip→Commit→Entnahme→Wechsel/TTS/AR-/UX-/Modi-/Langlaufkette weiter offen. Release ROT;4PASS/9ACTIVE/11OPEN/1BLOCKED. evidence/2026-11-23/horizon-reference-cycle/CYCLE_REPORT.md, ADR013/source-review.json/native-reference-*.json und reference-packaging.json lesen.

Alle aktuellen Jobs terminal, eigene neo-api36-VM regulär beendet/Daten erhalten (shutdown-Belege prüfen). Vor neuer VM echte Prozess-/AVD-Lage prüfen; python tools/start-emulator.py --api 36 genau einmal und Boot1 ABWARTEN. Keine Parallel-VM/schwerer Build. Quellenvergleich python tools/audit-checkpoint.py --build-receipt evidence/2026-11-23/build-130256-918080/receipt.json --output NEUE_DATEI_UNTER_evidence. JDK17/Gradle8.13/SDK36/OpenCV4.14 unverändert gepinnt. Keine alten Belege überschreiben/keine unnötigen unveränderten Tests wiederholen.


## WIEDERAUFSETZPUNKT /2%-KONTINGENTPAUSE – 2026-11-23T13:30:26.885269+01:00

Vollständiges unverändertes Hauptziel: Vollstaendige Entwicklung von DartVision NEO zum vollautomatischen, moeglichst beruehrungsfreien, offlinefaehigen Wohnzimmer-Dartautomaten: 1-8 Spieler, alle 17 Spielmodi, Vision ohne ARCore plus optional echter ARCore-Modus, Live-Positionierung, automatische Scheibensuche und Kalibrierung, echte evidenzgepruefte Dartspitzen-/Trefferwertung, einmalige transaktionale Punktebuchung, autonome Pfeilentnahme und Spielerwechsel mit einmaliger Namensansage. Produktvertrag, Datenerhalt, kostenlose offizielle Tools, Projektisolation und Test-/Evidenzpflicht bleiben verbindlich; kein Git-Push und kein Ersatz durch verpflichtende manuelle Wertung.

Neue Quelle: https://www.flickr.com/photos/anantablamichhane/1502289625/ , veröffentlichter Autorname anantal, aktuelle offizielle Flickr-oEmbed-Antwort CC BY2.0, https://creativecommons.org/licenses/by/2.0/ . Commons File:Dartboard_(1502289625).jpg korroboriert die historische Herkunft; aktuelle Publisherantwort/Hash/Attribution sind gebunden. Originale veröffentlichte768x1024-Rendition227118Bytes, SHA25674a22d82e6db129640c2998d36dbf86857845a8aab160881bbe7ffa0c28cf14c, KEIN behauptetes Kameraoriginal. Nach Hashprüfung tatsächlich gesichtet: vollständige äußere Scheibengrenze, schwarz/weiße Sektoren, rote/grüne Ringe, Zahlen, Darts links; keine sichtbaren Personen beobachtet. Exaktes Material/Profil/Ringmaße/Kontaktpunkte nicht verifiziert. Agentenbeobachtung UNLABELLED, kein humanGT/Blindtest/Training/physischer Sensorbeweis.

Neue Dateien nur unter evidence/2026-11-23/additional-reference-cycle und ignoriertem lokalen Downloadcache. Quellen-/Download-/Sichtprüfungs-/Katalogbelege in candidate-flickr-1502289625. Vier exakte importierte Dateien und manifeste ReferenzUUID0d4891e3-01e8-4277-bf68-7af3c0d92449 unter reference-flickr-1502289625. Das Bild liegt noch NICHT in Android-Testassets und wurde noch NICHT vom Android-Decoder/Native-Detector analysiert. Keine neue APK/Erkennungsquote/Profil-/Kalibrierungsfreigabe behaupten.

Tatsächlich ausgeführte Befehle: python tools/board_references.py import --catalog evidence/2026-11-23/additional-reference-cycle/candidate-flickr-1502289625/reviewed-catalog.json --source-id flickr-1502289625 --image .local-tools/board-photo-references-20261123-additional/1502289625.jpg --output evidence/2026-11-23/additional-reference-cycle/reference-flickr-1502289625 ; danach python tools/board_references.py validate --input evidence/2026-11-23/additional-reference-cycle/reference-flickr-1502289625 . Beide Exit0, actual-import.json/actual-validate.json. Der Python-Importer prüft JPEG-Header/Hashes/Rechtevertrag, kein Pixeldecoder. Host-Sichtprüfung ist Agentenbeobachtung, kein neuer Android-Test.

App-/Engine-/Build-/Testquellen und beide APKs unverändert: aktuelle wirklich kompilierte Debug-APKe34a5c84133f436eef17ba369ec2abd8f471feb3ffa405d819047c2f8f681a13, Test-APK3b5fa56254eaa063341db7e9332ee2ff4c3fccbd6dc69c6aa1063af4500aab82; build-130256-91808084JVM/0 Fehler/Skipped PASS, emulator-tests-130628-51759943Android/API36 PASS44.166s und aktuelle Hostregressionen aus horizon-reference-cycle PASS. Diese Laufzeittests diesmal NICHT wiederholt. Bestehende54Python ebenfalls nicht wiederholt, Toolquellen unverändert. Audit140Buildinputs/beide APKs/19 Originale/keineRemotes/physischeGeräte0 PASS. Kein Emulator/Gradle-/Instrumentationlauf in diesem Schritt und keine offenen Jobs. Eigene zuletzt benutzte VM regulär beendet, Daten erhalten.

Beide beauftragten Zeitplankonfigurationen wurden über App-view und unveränderte TOML-Sicherung geprüft: weiterhin ACTIVE im selben Chat. Erster Solltermin13:16 CET ist zeitlich vorbei; ein tatsächlicher separater Weckruf wurde hier noch nicht beobachtet, daher nicht als ausgeführt/gelöscht ausgegeben. Zweiter Solltermin15:46 CET bleibt zuvor beauftragt. Keine neuen/verschobenen Termine erzeugt. Neue Stände haben Vorrang vor den älteren statischen APK-Angaben der gespeicherten Prompts. Bei jeder Wiederaufnahme Kontingent zuerst lesen: bei≤2% nur kurz auditieren/sichern und auf Nutzerauftrag wieder pausieren; keine langen Entwicklungs-/Buildläufe, keine bezahlten Resetkredite. App meldet Wochenreset2026-11-27T13:31:03+01:00, Fünfstundenreset2026-11-23T14:29:59+01:00. Ein Zeitplan garantiert kein verfügbares Kontingent.

Exakter nächster Entwicklungsschritt bei ausreichendem Kontingent: die vier vollständigen Dateien aus reference-flickr-1502289625 kopieren nach app/src/androidTest/assets/reference-photos/flickr-1502289625, nur falls Ziel noch nicht existiert, keine Originale überschreiben. Eine eigene Testmethode im bestehenden BoardReferenceDeviceTest mit analyzeLicensedReference und festem Bild-SHA74a22... ergänzen. Dann python tools/build-apk.py und bei Bedarf nach tatsächlicher Prozess-/AVD-Prüfung genau einmal python tools/start-emulator.py --api 36, Boot1 ABWARTEN, python tools/run-emulator-tests.py --grant-camera. Echte neue Ausgabe/Log-SHA/ProfilUNKNOWN/Orientierungfalse/scoringReadyfalse prüfen, keinen Kandidaten erzwingen. Aufnahmegruppen/humanGT/Training bleiben ungeklärt. Bei identischer Main-APK bisherige Hostbelege korrekt wiederverwenden, keine unnötigen unveränderten Laufzeittests; bei Main-Änderung passende Regressionen erneut. Audit/Gatecheck/Tracking additiv/lokaler Commit. Weitere Rollen-/Profil-/Ziffern-/Linsen-/Bewegungs-/Config-/Dart-/Commit-/Entnahme-/Wechsel-/TTS-/AR-/UX-/Modi-/Langlaufgates bleiben bindend offen.


## TATSÄCHLICHE PAUSENBESTÄTIGUNG – 2026-11-23T13:32:57.142246+01:00

Bestehendes natives Goal auf ausdrückliche Nutzergrenze bei2% Wochenrest tatsächlich auf paused gesetzt, Objective unverändert erhalten. Kein Gesamtabschluss/neuesGoal/Push. Quell-/Daten-/Wiederaufsetzsicherung b5d63c7, anschließend nur administrative Pausenbestätigung. Keine offenen eigenen Build-/Test-/Emulatorjobs, keine Entwicklung nach Pause. App-Beleg evidence/2026-11-23/additional-reference-cycle/goal-pause-result.json. Wochenreset lautApp27.11.2026 13:31:03CET;Fünfstundenreset23.11.2026 14:29:59CET. Bestehender Termin15:46CET garantiert kein Wochenkontingent. Bei autorisiertem Weckruf zuerst Kontingent/neueste Dateien prüfen;bei≤2% nur kurz auditieren/sichern und Nutzerpause respektieren. Keine neuen Zeitpläne/Resetkredite. Exakter nächster Entwicklungspunkt: vier vollständige importierte Dateien1502289625 in Android-Testassets und eigene Native-Analysemethode, erst bei ausreichendemKontingent. Bild bisher NICHT Android-/Detector-getestet.


# Erster tatsächlicher Einzelstart – Kontingentprüfung

Stand 2026-11-23T13:36:29.240043+01:00. Tatsächlicher Scheduler-Weckruf2026-11-23T12:34:07.342Z (=13:34:07CET), zuvor geplanter Solltermin ungefähr13:16. Damit ist der erste Weckruf jetzt belegt; alte Einträge ohne Startbeleg bleiben historisch erhalten. Die bestehende Zielverfolgung wurde gelesen und additiv aktualisiert, keine zweite VM/kein paralleler Build/kein neues Goal. Ursprung b9fbf30, vollständiges Produktziel und alle17 früheren Historieneinträge erhalten.

Aktuelle Kontingentabfrage1% Wochenrest/12% Fünfstundenrest liegt unter der ausdrücklich angeordneten2%-Stoppschwelle. get_goal tatsächlichpaused. Deshalb nur kurzer Quellen-/APK-/Tracker-Audit, kein Entwicklungs-/Build-/Emulator-/Laufzeittest gestartet. Kein bezahlter Reset oder App-Backend-Eingriff. App-/Engine-/Testquellen und beide APKs/140Inputs/19 geschützte Originale exakt, eigener Root/keine Remotes/physische Geräte0; checkpoint-audit.json PASS. Bestehende84JVM/43Android/Hostregressionen der APKe34a5c84133f436eef17ba369ec2abd8f471feb3ffa405d819047c2f8f681a13 bleiben historisch aktuell, nicht wiederholt. Release ROT.

Verbrauchter erster Einzelzeitplan über offizielle App-Zeitplanung gelöscht, Konfiguration und tatsächliches Löschergebnis im Projekt gesichert. Zweiter beauftragter Zeitplan unverändert gesichert, weiterhin Soll15:46:47CET; keine neuen Termine erzeugt. Ein Zeitplan garantiert kein Kontingent. Wochenreset laut letzter Appmeldung27.11.2026 13:31:03CET; bei≤2% erneut nur kurz prüfen/sichern und Nutzerpause respektieren. Kein unerlaubtes Aktivieren oder neues Goal.

Exakter nächste Entwicklungspunkt bleibt vollständig in tracking/WIEDERAUFNAHME.md/zusätzlicher Referenzbericht gesichert: vier Dateien aus evidence/2026-11-23/additional-reference-cycle/reference-flickr-1502289625 in neue Android-Testassets kopieren, eigene analyzeLicensedReference-Testmethode mit Bild-SHA74a22d82e6db129640c2998d36dbf86857845a8aab160881bbe7ffa0c28cf14c, erst danach Build/native Analyse/Gatecheck. Bild bisher NICHT unter Android/Native-Detector getestet, keine neue Erkennung/Kalibrierung/Scoringfreigabe. Vollständiges No-touch/1–8/17Modi/Vision ohne AR plus optional echterAR/echte Tip-/Commit-/Entnahme-/Wechsel-/TTS-/Geräte-/Langlaufziel unverändert. Alle alten Texte und Belege erhalten.


## Drittes Referenzfoto unter Android geprüft (2026-11-24T06:59:46.365835+01:00)

Das bestehende Ziel ist wieder aktiv. Commitbasis `69fbf3f`. Das dritte Referenzfoto liegt mit Herkunft und Lizenz im Test-APK. Android meldet einen Kandidaten `COLOR_ANNULI`, Profil UNKNOWN und null exportierte Ringkanten. Die vollständige Suite besteht mit 44 Tests auf API 36. Der Build bestätigt dieselbe Haupt-APK und 84 bestehende JVM-Prüfungen. Der Emulator ist beendet.

Nächster Einstieg ist die Übergabe der bereits im Farbpfad gefitteten inneren und äußeren Bandgrenzen mit expliziter Herkunft. Die Messung an unabhängigen Bildstellen und die projektive Konsistenz kommen vor Ringidentität, Profil und Ausrichtung. Fotos und Rohbelege sind offline verfügbar. Release ROT. Zyklusbericht `evidence/2026-11-24/full-reference-native-cycle/CYCLE_REPORT.md`.


## Vier Farbbandgrenzen aus der ursprünglichen Maske (2026-11-24T07:09:35.960731+01:00)

Der Farbpfad liefert auf der Referenz 1502289625 vier kontrollierte Kanten. Profil UNKNOWN. Build und 86 JVM-/44 Android-Tests bestanden. Die separaten Neustart-, Undo- und Kameraberechtigungsprüfungen bestanden mit derselben APK. Der Emulator ist beendet.

Nächster Einstieg ist der projektive Vergleich der vier Kanten mit einem separat geschätzten Zentrum und Gegenbeispielen für falsche Ringpaare. Den Aufwand der vier Fits separat messen. Der aktuelle Einzelaufruf im Emulator dauerte 352,532 ms. Das vollständige Ziel ist aktiv. Release ROT. Zyklusbericht `evidence/2026-11-24/color-band-evidence-cycle/CYCLE_REPORT.md`.


## Gemeinsame Projektion der vier Farbbandkanten (2026-11-24T07:22:13.610086+01:00)

Das Ziel ist aktiv. Ausgangscommit `30a8c3d`. Das Farbfoto 1502289625 liefert mit einem separaten Linienzentrum vier gemeinsam projektiv konsistente Kanten. Das graue Foto und die elektronische Teilansicht liefern dieselben bisherigen Kandidatenfelder. Alle Profile bleiben UNKNOWN.

90 JVM- und 44 Android-Tests bestanden. Separate Setup-, Neustart-/Undo- und Kameraberechtigungsprüfungen bestanden. 146 Build-Eingaben, beide APKs und 19 geschützte Originale sind geprüft. Die eigenen Emulatorprozesse sind beendet. Release ROT.

Die Farbaufnahme benötigt im Median 313,954 ms pro Detektoraufruf mit 259,628 ms für beide Bandmessungen zusammen. Grundlage sind acht Aufrufe nach zwei Aufwärmaufrufen auf dem API-36-Emulator. Physische Laufzeitdaten sind offen.

Nächster Einstieg. EllipseEdgeFitter optimieren und die identische Geometrie sowie acht Laufzeitmessungen unter denselben Android-Bedingungen gegen v7 prüfen. Die wiederholte Gruppierung der Messpunkte nach Strahl und die wiederholten Normalabstandsberechnungen im Hypothesenlauf prüfen. Verteilte Kontrollrichtungen und genaue Ergebnisschwellen erhalten. Profil, Orientierung, automatische Kalibrierung, reale Dartwertung und Vertrag bleiben bindend.

Zyklusbericht `evidence/2026-11-24/color-band-projection-cycle/CYCLE_REPORT.md`.


## Ellipsenanpassung beschleunigt (2026-11-24T07:31:11.733752+01:00)

Das Ziel ist aktiv. Ausgangscommit `b346b29`. Die drei externen Referenz-JPEGs ergeben dieselben Kandidaten und Geometriewerte. Synthetische und virtuelle Vorhersagen stimmen ebenfalls überein. Auf 1502289625 bleibt die Projektion der vier geordneten Kanten eindeutig.

91 JVM- und 44 Android-Tests bestanden. Separate Setup-, Neustart-/Undo- und Kameraberechtigungsprüfungen bestanden, Emulator beendet. Release ROT.

Der Median des gesamten Detektors auf 1502289625 sank im API-36-Emulator von 313,954 auf 104,248 ms, der Median beider Bandmessungen zusammen von 259,628 auf 54,721 ms. Acht Aufrufe je Version nach jeweils zwei Warmups. Echtgerät und Langlauf bleiben offen.

Nächster Einstieg. Separates Grauwertsignal der Ringdrähte bei bekannten Farbgrenzen messen und mit einem synthetischen Gegenbeispiel ohne Draht prüfen. Die Rohbilder um die vier Kanten in ihrem ursprünglichen Ausschnitt mit den 320-Pixel-Analysedaten vergleichen. Aus den DDV-Varianten mit nominal 8 und 10 mm Innenbreite und aus den modellierten HSV-Radien allein kein Profil ableiten. Spätere Rollenbestätigung braucht Drahtsignale oder alternative überprüfbare geometrische Merkmale und anschließend Ausrichtung. Erst getrennte kontrollierte Tests und Rohbelege, dann Änderungen der Kalibrierfreigabe.

Zyklusbericht `evidence/2026-11-24/ellipse-fit-performance-cycle/CYCLE_REPORT.md`.


## Grauwertgrate an den vier Farbbandgrenzen (2026-11-24T07:42:11.915426+01:00)

Das Ziel ist aktiv. Ausgangscommit `ca316ad`. In Referenz 1502289625 stützen 4/13/10/0 Strahlen am Analyseausschnitt und 13/19/8/4 Strahlen im Original einen hellen Grat. Der Grenzwert liegt bei 36 räumlich verteilten Strahlen. Die bestehenden vier Farbbandkanten und deren Projektion sind identisch zur Vorversion. Physische Ringdrähte bleiben zu validieren.

94 JVM- und 44 Android-Tests sowie drei separate Setup-, Neustart-/Undo- und Kameraberechtigungsprüfungen bestanden. Emulator beendet. Median der zusätzlichen Grauwertmessung 14,665 ms auf dem Referenzfoto. Release ROT.

Nächster Einstieg. Ein vollständig sichtbares 20-Segment-Nahfoto mit Drahtgitter lizenzgeprüft importieren und helle sowie dunkle Drahtprofile mit Bildbelegen gegenprüfen. Die Commons-Datei `Dart-WinMau.jpg` (Jens-Dirk Sommer, CC BY-SA 3.0) zeigt in der lokal gehashten Vorschau eine vollständige Winmau-Diamond-Scheibe. Originalabruf einmal HTTP 429. Die bisherige Lizenzprüfung braucht einen gezielten Test und eine lizenzgebundene Erweiterung für diese Fassung. Dokumentation und Alternativquellen in `evidence/2026-11-24/ring-luma-ridge-cycle/external-reference-screening.json`. Anschließend Drahtnachweis, Profil und Orientierung weiter prüfen. Das Produktziel gilt vollständig.

Zyklusbericht `evidence/2026-11-24/ring-luma-ridge-cycle/CYCLE_REPORT.md`.


## Drahtgitter-Referenz mit beiden Grauwertpolaritäten (2026-11-24T07:56:25.540655+01:00)

Das Ziel ist aktiv. Ausgangscommit `690a2b0`. Flickr 5144219908 (The Local People Photo Archive, CC BY 2.0) liegt mit überprüfter Herkunft im Android-Test-APK. Der Farbpfad bildet auf diesem Foto keine geschlossenen Farbbandvorschläge. Der Strukturpfad misst zwei anonyme Kanten. An der äußeren Kontur stützen im Original 71 von 72 Richtungen den hellen Grat, medianer Normalversatz −1,0 Analysepixel. Die innere kommt auf 23. Die Projektivprüfung meldet POLAR_MISMATCH, während die vorherigen Geometrien aller drei anderen Referenzen identisch bleiben.

96 JVM-, 45 Android- und 54 Python-Tests bestanden. Separate Setup-, Neustart-/Undo- und Kameraberechtigungsprüfungen bestanden. Der eigene Emulator ist beendet, Release ROT.

Nächster Einstieg. Die Luma-Scheitel als Bildpunkte führen, zunächst die starke äußere Kontur neu fitten und den Versatz an zurückgehaltenen Winkeln prüfen. Die Normalversatzschätzung bei Bedarf zwischen Analyse- und Originalpixelraum mit Pixelmittelpunkten umrechnen. Starke Einzelkontur von gemeinsamer Geometrie unterscheiden. Dann die innere Kante und Linienzentrum prüfen und den Farbpfad unabhängig von geschlossenen Maskenkonturen untersuchen. Keine Freigabe der Kalibrierung ohne eindeutige Ringrollen, Profil und Orientierung.

Zyklusbericht `evidence/2026-11-24/ring-luma-polarity-cycle/CYCLE_REPORT.md`.


## Äußere Grauwertkontur an Prüfstrahlen verbessert (2026-11-24T08:06:58.783496+01:00)

Ausgangscommit `cdd84c1`. Auf Foto 5144219908 nutzen 35 gerade Richtungen die Luma-Scheitel der 1024 × 1013 Pixel großen Bildfassung. Der Median auf 36 ungeraden Richtungen fällt von 1,257 auf 0,157 Analysepixel und P95 von 1,510 auf 0,449. Der Strukturpfad gibt die Zusatzkontur in Bildkoordinaten aus. Das gemeinsame Modell bleibt POLAR_MISMATCH. Die bisherigen vier Bildbefunde bleiben identisch.

99 JVM- und 45 Android-Tests sowie die drei getrennten Hostprüfungen bestanden. Eigener Emulator beendet. Physische Kalibrierung und reale Würfe offen. Release ROT.

Nächster Einstieg. Die schwache innere Kante mit gepaarten lokalen HSV-Übergängen aus Strukturvorschlägen messen und an unterbrochenen Farbbögen prüfen. Bericht `evidence/2026-11-24/ring-luma-refinement-cycle/CYCLE_REPORT.md`.


## Nutzerfreigabe zum Scheibenumfang (2026-11-24T08:10:04.026174+01:00)

Aktives Ziel für klassische Standardscheiben mit 20 Segmenten in unterschiedlichen physischen Durchmessern. Eigenständige Sonderprofile entfallen. Der ursprüngliche Handoff bleibt als geschützte Quelle verfügbar, der gültige Zusatz ist `docs/PRODUKTUMFANG.md`. G20 ist mit der ausdrücklichen Nutzerfreigabe als N/A erfasst. Standardgrößen werden über G11/G12/G23 nachgewiesen. Beleg `evidence/2026-11-24/standard-board-scope-cycle/user-scope-decision.json`.

Quell- und APK-Stand aus `1ccfad9` mit 99 JVM- und 45 Android-Tests. Die Regel- und Vision-Ziele einschließlich 1–8 Spielern, 17 Modi, optionalem AR und automatischer Wertung sind aktiv. Marktstatus ROT.

Nächster Einstieg. Auf Standardscheiben die innere Kante aus gepaarten lokalen Farbübergängen bei unterschiedlichen Bildmaßstäben prüfen und anschließend reale physische Größen validieren.


## Unterbrochene Farbbänder am Drahtgitter gemessen (2026-11-24T08:23:33.994661+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit `9cbcc4a`. Auf Foto 5144219908 ergibt die Suche um die Grauwertvorschläge zwei Bänder und vier gemeinsam projektiv konsistente Farbgrenzen. Gemeinsame Prüfstrahlen innen/außen 30/23 im Original und 31/23 bei 80 Prozent Bildmaßstab desselben JPEGs. Die beiden zuvor separaten Grauwertkanten behalten POLAR_MISMATCH. Profil und Orientierung offen.

101 JVM- und 46 Android-Tests sowie alle drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Release ROT. Die Skalierung ändert den Bildmaßstab; reale Größenvalidierung steht aus.

Nächster Einstieg. Im gemeinsamen Ringmodell die 20 radialen Sektorgrenzen auf projektiv entzerrte Winkelabstände prüfen und Gegenbeispiele mit falscher Sektorzahl oder Lücken testen. Verwende echte Farbbandgeometrie als Ebene und vorhandene Linienmengen als separate Beobachtung. D20, Ringrollen und physische Kalibrierung bleiben bis zu eindeutigen Belegen gesperrt.

Zyklusbericht `evidence/2026-11-24/structural-color-span-cycle/CYCLE_REPORT.md`.


## Zwanzig Sektorgrenzen im Originalbild belegt (2026-11-24T08:36:32.391687+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 6db0e69. Auf dem Referenz-JPEG 5144219908 wurden nach Entzerrung alle 20 Grenzen an zwei radialen Bereichen gemessen. In der mittig auf 80 Prozent verkleinerten Fassung reicht die Linienphase nicht aus. Reale Scheibendurchmesser sind noch zu prüfen. Auf dem zweiten Foto mit projizierbaren Farbbandkanten reicht die Linienphase ebenfalls nicht. Die übrigen Kandidatenbefunde stimmen mit v12 überein.

105 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Die bei 80 Prozent Bildmaßstab verlorene Linienphase reproduzierbar untersuchen. Hough-Linien und die Stützzahl nach Projektion vergleichen. Eine bildmaßstabsangepasste Linienextraktion gegen unveränderte Grauwertnachweise und Gegenbeispiele prüfen. Anschließend Orientierung und Ringrollen mit separaten Merkmalen prüfen.

Zyklusbericht `evidence/2026-11-24/rectified-sector-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `5298213d378c74c18d639b359f92b4fe676636f816c00d15c3aa6af1c7634dd6`.


## Sektorgrenzen auch bei 80 Prozent Bildmaßstab belegt (2026-11-24T08:44:54.037226+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit e54d97c. Referenz 5144219908 liefert im Original und bei 80 Prozent Bildmaßstab je 20 nachgewiesene Grenzen. Die Zusatzsuche trägt im kleineren Bild 344 Hough-Vorschläge zur Phase bei. Die Zahl der gestützten Richtungen steigt von 8 auf 17. Reale Scheibendurchmesser sind noch zu prüfen. Foto 1502289625 stützt ebenfalls alle 20 Grenzen mit 17 passenden Linienrichtungen. Die übrigen Kandidaten- und Konturbefunde stimmen mit v13 überein.

106 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Im entzerrten Zahlenring eine eindeutige D20-Ausrichtung aus gelesenen Feldnummern prüfen. Ringsichtbarkeit und Regelreihenfolge mit mehreren unabhängigen Ziffern und dem Drahtgitter abgleichen. Reale Größen-, Kalibrierungs- und Wurfnachweise bleiben eigene Gates.

Zyklusbericht `evidence/2026-11-24/scaled-sector-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `015648348553cc29b30efa3481ff5b08ccb53908a404f7fc969ff8d932864247`.


## D20 auf gedrucktem Zahlenkranz lokalisiert (2026-11-24T08:54:36.973174+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 7614863. Das Druckzahlenfoto 1502289625 liefert zehn verteilte Zahlen für die eindeutige D20-Drehung. Auf dem Drahtzahlenfoto 5144219908 reichen die Lesungen für eine Drehung noch nicht aus. Die bisherigen Sektor- und Ringbefunde sind gleich. Der bildbezogene Bezugspunkt an der äußeren Farbkante liegt bei (384,97, 296,50) Bildpixeln. Die Vergleichsfotos und Replay-Daten wurden unverändert ausgewertet.

108 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Die Zahlenerkennung für den Drahtzahlenkranz mit separaten Bildmessungen prüfen. Die Abtastung und Schwellwertbildung ohne Änderung vorhandener Lesergebnisse beschleunigen und separat messen. Danach Ringrollen und Kalibrierung mit getrennten Residualprüfungen belegen.

Zyklusbericht `evidence/2026-11-24/number-orientation-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `d458ce4f3126f3110bc877666161939d1a4e2ef68443f12676a21bc81d39bdde`.


## Zahlenerkennung beschleunigt und Drahtzahlenfenster vermessen (2026-11-24T09:03:10.740694+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 32f55ed. Die isolierte Zahlenerkennung auf 1502289625 sinkt im direkten Emulatorvergleich im Median von 174,852 auf 67,193 ms. Alle Zahlenfenster beider Referenzen sind bytegleich. Auf 5144219908 berühren helle Komponenten in allen 20 radialen Fenstern den Bildrand. Die Drahtzahlen bleiben ungelesen. Die zehn Druckzahlen und der bildbezogene D20-Punkt bleiben im Vergleich identisch.

108 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Im entzerrten radialen Zahlenfenster die helle Metallschiene als separaten äußeren Bogen messen und lokal ausblenden. Dünne Drahtstriche und ihre Ausrichtung mit neuen Vergleichsmasken prüfen und die bereits belegten Druckzahlen vergleichen. Danach Ringrollen und Kalibrierung mit separaten Residualprüfungen belegen.

Zyklusbericht `evidence/2026-11-24/number-perf-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `38b314d37747d543714b18ae32513f99ca209d76fad3a7727ff4c5b7e2d3bb10`.


## Äußere Metallschiene separat gemessen (2026-11-24T09:13:49.642668+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit dd3619b. Die äußere Metallschiene wurde auf 5144219908 in allen 20 radialen Fenstern vermessen. Nach der Maskierung erreichen 19 Fenster den Formvergleich. Von vier Zahlvorschlägen stimmt die 2 mit dem sichtbaren Bild überein. Die Drahtzahlenfolge ergibt weiterhin keine verlässliche Drehung. Die zehn Druckzahlen und der bildbezogene D20-Punkt bleiben im Vergleich identisch.

110 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Die gemessenen roten und grünen Farbbandinnenräume in der Scheibenebene über die Sektoren vergleichen. Bull-Ringe separat messen und die Rollen der Wertungsringe mit prüfbaren Geometriedaten abgleichen. Die Drahtzahlenerkennung braucht robustere Vergleichsformen und zusätzliche Referenzen.

Zyklusbericht `evidence/2026-11-24/wire-rail-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `f7bc28abf02f1407e39b1f0748e1909bde9d43819cb9d4bc308febc64a7c76a7`.


## Farbfolge und zentrale Bull-Farbgrenzen vermessen (2026-11-24T09:21:33.296103+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit f1e817c. Beide Referenzen liefern 20 gleichfarbige und alternierende Sektoren innen und außen. Auf 5144219908 stützen 35 angepasste und 34 getrennte Richtungen die Bull-Farbgrenzen bei 0,0435 und 0,0915 normiertem Radius. Auf 1502289625 bleibt das Bull offen. Ausrichtung, Ring- und Sektorbefunde des vorigen Stands sind im Vergleich identisch.

112 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Den fehlenden Bull-Nachweis im Druckzahlenfoto anhand exportierter radialer Farbprofile eingrenzen. Für kleine Bull-Zonen die höher aufgelösten Farbproben nutzen und Messfehler gegenüber unveränderten Sektor- und Ringbefunden prüfen. Danach vollständige geometrische Kalibrierungsnachweise und den Kamera-Transformationsvertrag implementieren.

Zyklusbericht `evidence/2026-11-24/ring-role-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `d30ced1b4c94e8ecbf83fe9fc686926104efadcae8ab9b82438deca13445389a`.


## Bull am kleineren Druckzahlenbild vermessen (2026-11-24T09:29:30.484465+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit e3ae154. Im Druckzahlenfoto liefert der 90 × 93 Pixel große Quellausschnitt Bull-Farbgrenzen bei 0,0390 und 0,0945 relativ zum Außenring. 29 Richtungen passen die Radien an, 22 getrennte Richtungen stützen sie. Die Bull-Messung am Drahtfoto und die zehn Druckzahlen bleiben identisch. Ausrichtung, Ring- und Sektorbefunde des vorigen Stands sind im Vergleich identisch.

112 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Die gemessenen Ringradien und nummerierten Sektorgrenzen in einen bildgebundenen Kalibrierungsvorschlag überführen. Pixel-, Crop- und Drehtransformation sowie Enthaltung an unklaren Sektor- und Ringgrenzen testen. Weiterhin keine Punkte allein aus einem einzelnen Standbild buchen.

Zyklusbericht `evidence/2026-11-24/bull-refinement-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `2041bdd26fad5b98f2516038b03fc17e1108faff7e657ab491238a8a6131111c`.


## Bildkalibrierung und Punktzuordnung geprüft (2026-11-24T09:38:34.543058+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit a28306d. Auf dem Druckzahlenfoto 1502289625 entsteht eine bildgebundene Kalibrierung aus Messradien und nummerierter Sektorfolge. Bullseye, Triple 20 und Double 20 werden an festen Bildpunkten getrennt. Am Ringdraht und außerhalb ist die Ausgabe gesondert. Der Drahtzahlenreferenz fehlt weiterhin die sichere Orientierung. Ausrichtung, Ring- und Sektorbefunde des vorigen Stands sind im Vergleich identisch.

115 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Mehrere aufeinanderfolgende, übereinstimmende Bildkalibrierungen an Kamerageneration, Ausschnitt, Zoom und Zeit binden. Bei Bewegung oder Verlust der Evidenz sofort sperren und erneut messen. Danach geprüfte Geometrie in der Positionshilfe darstellen und physische Abnahme durchführen.

Zyklusbericht `evidence/2026-11-24/image-calibration-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `f976b4351dde9530a9ff3e6e95308c343c58867f29dbbe28fe46e8ae7325d481`.


## Mehrbildprüfung an Kamerageneration und Vorschau gebunden (2026-11-24T09:47:35.082120+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 9445610. Die Bildkalibrierung wird über drei übereinstimmende Bilder und mindestens 400 ms an Konfiguration und Generation gebunden. Das Android-Testbild zeigt das Raster nach Bestätigung und entfernt es bei Wechsel der Generation. Die virtuelle Kamera lieferte 640 × 480 Pixel. Ausrichtung, Ring- und Sektorbefunde des vorigen Stands sind im Vergleich identisch.

117 JVM- und 46 Android-Tests sowie die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde beendet. Ausrichtung des Drahtzahlenkranzes, Ringrollen, physische Scheibengrößen und Wertungsnachweise stehen aus. Release ROT.

Nächster Einstieg. Bildänderungen in der stabilen Scheibenebene zeitlich verfolgen. Bildfolgen mit Einzelwurf, Mehrfachpfeilen, Händen, Reflexen und Pfeilentnahme zur getrennten Treffer- und Bewegungsprüfung vorbereiten. Die Geräteabnahme erfordert Kamera- und reale Wurfaufnahmen.

Zyklusbericht `evidence/2026-11-24/live-calibration-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `823ddec271ba0f3d1a1c6f0a657c0b9c89764f319c0de046128c4468a3db101e`.


## Zeitliche Grauwertdiagnose und erste reale Videodateien (2026-11-24T10:01:53.154681+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 3c41968. Lokale Bildänderungen werden an Bild und Kalibrierungsrevision gebunden und über Zeit geprüft. Die Rückkehr zum Referenzbild belegt noch keine Pfeilentnahme.

120 JVM-Tests, 46 Android-Tests und drei separate Hostprüfungen bestanden. Das eigene AVD wurde regulär beendet. Zwei öffentlich veröffentlichte DartScore-Videos liegen byteverifiziert und dekodierbar im ignorierten Projektcache. 556 Frames mit ursprünglicher Bildrate, keine Trefferlabels. Release ROT.

Nächster Einstieg. Die tatsächlichen NEO-Kalibrierungs- und Bewegungsalgorithmen auf zeitgebundenen Pixelbildern beider DartScore-Sequenzen prüfen und Kalibrierungsabbrüche, falsche Änderungen und unbeobachtbare Spitzen ausweisen. Anschließend Kontaktpunkt-Evidenz, unabhängige Annotationen und physische Abnahme weiterführen.

Zyklusbericht `evidence/2026-11-24/rectified-change-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `f4a32a1bbd06deef595219363021e57e393a38295131029df651c329f066d6cd`.


## Vollständiger Android-Replay zweier realer Dartvideos (2026-11-24T10:12:54.184550+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 91b49f6. Android verarbeitete alle 556 externen Bilder mit Originalzeitbasis. 10 beziehungsweise 270 radiale Scheibenkandidaten. 0 Kalibrierungsvorschläge, 0 stabile Kalibrierungen.

Produktions-APK bytegleich zum vorigen Stand. 120 JVM-Tests im Build-Beleg, 46 Android-Regressionen, 59 Python-Tests und drei explizite Replay-Läufe. Das eigene AVD wurde regulär beendet. Release ROT.

Nächster Einstieg. Lichtfarbstich auf echten Bildern mit getrennt belegten Scheibenregionen prüfen. Eine begrenzte Beleuchtungskorrektur mit unveränderten Ring-, Sektor- und Orientierungsprüfungen gegen die 556 Replay-Bilder und bisherige Positiv- und Negativreferenzen testen. Reale Kontaktpunktlabels und Geräteabnahme bleiben erforderlich.

Zyklusbericht `evidence/2026-11-24/recorded-video-replay-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `f4a32a1bbd06deef595219363021e57e393a38295131029df651c329f066d6cd`.


## Farbbandmessung unter Farbstich (2026-11-24T10:25:56.296459+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit dfe6ef3. Über zwei echte Entwicklungssequenzen wurden 556 Bilder mit Originalzeitbasis ausgewertet. 82 Bilder liefern nun eine konsistente Projektion aus zwei korrigiert gemessenen Farbbändern. Sechs davon liefern zudem alle Sektorgrenzen und passende Ringfarben. Die Drahtziffern reichen weiterhin für 0 vollständige Kalibrierungsvorschläge.

122 JVM-Tests, 46 Android-Regressionen, elf fokussierte Tests und drei separate Hostprüfungen bestanden. Das Projekt-AVD wurde regulär beendet. Release ROT.

Nächster Einstieg. Die Drahtziffern der sechs geometrisch vollständigen Videobilder untersuchen, bevor der Orientierungsalgorithmus geändert wird. Die deutsche Offline-TTS-Ausgabe lässt sich parallel als unabhängiges Gate auf dem isolierten Emulator mit einer verifizierten Stimme prüfen. Reale Größen-, Kamera- und Wurfabnahme stehen weiter aus.

Zyklusbericht `evidence/2026-11-24/board-illuminant-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `5ca00461b86469407ea06be0f1e6086c62ed1ea8e08455b7d2d218a86e55c71d`.


## Deutsche Offline-Synthese im Emulator (2026-11-24T10:33:40.968511+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 58d1ac4. Der Controller wählt eine installierte deutsche Stimme ohne Netzwerkpflicht. Die geprüfte Emulator-Engine lieferte ein Startsignal und 62.340 PCM-Bytes. Die Spielbuchung bleibt von der anschließenden Audio-/UI-Ausgabe getrennt.

122 JVM, 48 Android und die drei separaten Hostprüfungen bestanden. Der eigene Emulator wurde regulär beendet. Release ROT.

Nächster Einstieg. Die Drahtziffern der sechs vollständig strukturierten Videobilder anhand von Schienen-, Glyphen- und Ziffernbelegen untersuchen. Danach die Ausrichtung mit der bekannten Sektorfolge und vorhandenen Positiv- und Negativbildern testen. Stimmenprofile, echter Spielerwechsel und physische Abnahme bleiben offen.

Zyklusbericht `evidence/2026-11-24/offline-speech-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `6fa8feb305430838dc059b29e9e4ae0c0794a9b4e940e7b50633857868bb34a6`.


## Drahtziffern in 240 Videofenstern eingegrenzt (2026-11-24T10:40:42.911133+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 3594b94. Die sechs Bilder mit vollständiger Geometrie liefern alle 240 erwarteten Fenster. Fünf Bilder erreichen zu wenig verteilte Schienen für den Drahtziffernpfad. Das sechste liefert eine falsche Einzelziffer. Helle Druckschrift liegt in denselben Fenstern wie die Drahtziffern. Keine vollständige Ausrichtung im Videoreplay.

Produktions-APK bytegleich. 122 JVM, 48 Android, 60 Python und vier zeitgebundene Replay-Abschnitte geprüft. Der eigene Emulator wurde regulär beendet. Release ROT.

Nächster Einstieg. Drahtziffern anhand ihrer Lage und Verbindung zur Schiene von aufgedruckten Zeichen isolieren. Zuerst mit echter Referenz und Originalzeitbereichen testen. Die Mindestzahl verteilter, widerspruchsarmer Ziffern für eine Orientierung beibehalten.

Zyklusbericht `evidence/2026-11-24/wire-number-replay-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `6fa8feb305430838dc059b29e9e4ae0c0794a9b4e940e7b50633857868bb34a6`.


## Schienennahe Drahtziffern geprüft (2026-11-24T10:55:55.614240+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit f639800. Vier zusätzliche schienenbezogene Lesungen in Videobild 111, eine visuell passend. Die beiden vollständigen Replays mit 556 Bildern liefern weiterhin 0 vollständige Kalibrierungen.

124 JVM-Tests, 48 Android-Tests, drei separate Hostprüfungen und alle Replays belegt. Ein AVD-ANR mit blockiertem Fokus wurde durch Neustart umgangen und mit Rohdaten festgehalten. Eigenes AVD regulär beendet. Release ROT.

Nächster Einstieg. Isolierte Drahtglyphen in einzeln stehende und zusammengesetzte Ziffern unterscheiden. Typische getrennte Striche, Druckzahlen und die bekannten realen Fenster gezielt prüfen. Den Kalibrierungskonsens unverändert auf mehrere verteilte, widerspruchsarme Ziffern stützen.

Zyklusbericht `evidence/2026-11-24/wire-glyph-isolation-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `10173d4b2f45e4be303f36cf4878fd84d89f9f80f32e65969ff3d708189825bf`.


## Zusammengesetzte Drahtziffern geprüft (2026-11-24T11:08:41.282100+01:00)

Das Ziel für 20-Segment-Standardscheiben verschiedener physischer Größen ist aktiv. Ausgangscommit 5498292. Eine zusätzliche zusammengesetzte Lesung in Videobild 111, die der lokalen visuellen Beurteilung entspricht. Die beiden vollständigen Replays mit 556 Bildern liefern weiterhin 0 vollständige Kalibrierungen.

126 JVM-Tests, 48 Android-Tests, drei separate Hostprüfungen und alle Replays belegt. DeepDarts nennt CC BY 4.0 und schützt den Archivdownload mit IEEE-DataPort-Zugang. Eigenes AVD regulär beendet. Release ROT.

Nächster Einstieg. Für annotierbare Kontaktpunkte kurze Kamera-Bildfolgen nach expliziter Einwilligung lokal sichern. Kamerageneration, Bilddaten und tatsächliche Framezeitstempel zusammen prüfen. Die Bildfolge soll die unabhängige Annotation von Kontakt, Abprall und Entnahme vorbereiten.

Zyklusbericht `evidence/2026-11-24/wire-digit-composition-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `09ea418f6e1d2d8883db54fc29de841e18637c6e3a1eed3df3b622f2ae497967`.


## Kamera-Bildfolgen und neue Datenquelle (2026-11-24T11:23:14.791650+01:00)

Ausgangscommit c290c60. Eine bestätigte Diagnose-Bildfolge mit zwölf CameraX-Bildern desselben Emulator-Streams wurde zweimal gespeichert. Die exportierte Folge mit 1,923 s Dauer enthält SHA-256-gebundene PNGs und Kamera-Zeitstempel. An bestehendem Spielstand und Ereignissen änderte sich dabei nichts. 128 JVM-Tests, 51 Android-Tests, 63 Python-Tests und drei Host-Smoke-Prüfungen bestanden. Release ROT.

Dartscribe von Ercan Akyürek steht unter CC BY-SA 4.0. Die geprüfte Revision enthält markierte Ring-/Sektorkreuzungen. Automatische Trefferkoordinaten aus den Quellen benötigen eine unabhängige Prüfung.

Nächster Einstieg. Dartscribe-Originalbilder und die vom Autor markierten Kreuzungen für einen reproduzierbaren Geometrievergleich aufnehmen. Aufnahmen nach Sammlung und Sitzung gruppieren, Kamerapositionen einzeln auswerten und automatisch erzeugte Trefferkoordinaten bei der unabhängigen Bewertung ausschließen.

Zyklusbericht `evidence/2026-11-24/diagnostic-sequence-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `9a5eac63eeb460baf53b1d702cdefcc9b9beae5d407962d5f0e7ff211d810ac1`.


## Originalbilder mit markierten Ring-/Sektorkreuzungen (2026-11-24T11:35:02.919429+01:00)

Ausgangscommit e5ffae2. Dartscribe von Ercan Akyürek. 20 Bilder, 12 getrennt ausgewiesene Aufnahmegruppen, 1.592 Autorenmarkierungen. Zwei ermittelte Bildkandidaten, null Kalibrierungsvorschläge. Der Emulator erhielt allein die JPEG-Daten und deren Maße. Die Referenzkoordinaten wurden auf Windows verglichen. Alle Metadaten nennen dieselben Scheibenmaße. Keine physische Abnahme. Release ROT.

128 JVM-Tests, 51 Android-Tests, 66 Host-Tests sowie 20 Foto- und vier Video-Replays belegt. App-APK bytegleich zum Funktionszyklus für lokale Kamera-Bildfolgen. Eigener AVD beendet.

Nächster Einstieg. Die festen Originalaufnahmen zusätzlich mit aus Autorenmarkierungen abgeleiteten Diagnoseausschnitten prüfen. Ausgaben und Rohbeobachtungen je Ringstufe, Zoom der Rechenauflösung und Bildausschnitt vergleichen. Bei positivem Geometriebefund eine eigenständige, zur Vorschau korrekt abgebildete Regionssuche implementieren.

Zyklusbericht `evidence/2026-11-24/dartscribe-geometry-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `9a5eac63eeb460baf53b1d702cdefcc9b9beae5d407962d5f0e7ff211d810ac1`.


## Referenzausschnitt für die optische Geometrie (2026-11-24T11:41:46.459854+01:00)

Ausgangscommit 4dba6c9. Dartscribe von Ercan Akyürek. 20 identische JPEGs vollständig und mit aus Autorenmarkierungen erstellten Ausschnitten geprüft. Im Ausschnitt gab es sechs Kandidaten, vier konsistente Ringpaare und einen vollständigen Geometrievorschlag. An 80 Kreuzungen betrug die Abweichung im Median 0,74 px und am 95. Perzentil 2,03 px. Release ROT.

128 JVM-Tests, 51 Android-Tests, 67 Host-Tests sowie zwei Replays mit je 20 Bildern belegt. App-APK bytegleich zum Funktionszyklus für lokale Kamera-Bildfolgen. Eigener AVD beendet.

Nächster Einstieg. Eine zusätzliche Suchregion aus der Farbverteilung und vorhandenen Konturen im Vollbild vorschlagen. Bei Prüfung und Darstellung Bildkoordinaten der Aufnahme und Suchausschnitt getrennt abbilden. Mit den unveränderten Dartscribe-Originalbildern und Gegenbeispielen ausführen.

Zyklusbericht `evidence/2026-11-24/analysis-crop-diagnostic-cycle/CYCLE_REPORT.md`.

Debug-APK SHA-256 `9a5eac63eeb460baf53b1d702cdefcc9b9beae5d407962d5f0e7ff211d810ac1`.


## Automatische Kamera-Suchregion (2026-11-24T11:56:51.477911+01:00)

Ausgangscommit 1be11b4. Vier von 20 Dartscribe-Originalbildern liefern mit selbst berechnetem Ausschnitt die Ringprojektion, 20 Sektorgrenzen und übereinstimmende Ringfarben. Vollständige Ausrichtung in dieser Stichprobe offen. 556 Originalvideobilder und vier Fotoreferenzen reproduzieren ihre vorherigen Geometrieausgaben.

131 JVM-Tests, 51 Android-Tests, 67 Python-Tests und drei Hostprüfungen bestanden. Eigenes AVD beendet. Release ROT.

Nächster Einstieg. Eine im ersten Suchausschnitt belegte äußere Ringkontur für genau eine engere Messung verwenden, wenn die erste Messung die Ringkanten noch nicht vollständig trennt. Den unveränderten Bildsatz erneut vergleichen und die Zuordnung zum CameraX-Livebild über die offizielle Bildquelle des Emulators prüfen.

Zyklusbericht `evidence/2026-11-24/automatic-board-region-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `30d04163e06c620025fff62e71ac7e5213732a5c68ecad26034c0b4491e13869`.


## Vollständiger Geometrievorschlag und stabile CameraX-Kalibrierung (2026-11-24T12:20:05.341076+01:00)

Ausgangscommit 819e750. Ein automatisch nochmals eingegrenzter Bereich liefert erstmals einen vollständigen Vorschlag auf einem der 20 unveränderten Dartscribe-Bilder. Die 80 Drahtkreuzungen weichen im Median 1,18 Pixel ab. Durch die Berücksichtigung der CameraX-Bilddrehung ist eine stabile Kalibrierung mit synchronisierter Vorschau am virtuellen Rear-Sensor belegt.

132 JVM-Tests, 51 Android-Standardtests, ein separat aktivierter CameraX-Test, zwei Video-Replays über 556 Bilder und 67 Python-Tests liefen erfolgreich. Die drei Host-Smokes und beide verwendeten AVD-Konfigurationen sind protokolliert. Release ROT.

Nächster Einstieg. Stabilisierung, Verlust und Neuerwerb einer Kalibrierung über den CameraX-Livepfad mit einer zeitlich definierten virtuellen Abdeckung prüfen. Danach die Publisher-Sequenzen nach Kontaktpunkt-Herkunft und unabhängigen Testmöglichkeiten bewerten.

Zyklusbericht `evidence/2026-11-24/refined-board-region-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Kalibrierung bei vorübergehender Abdeckung (2026-11-24T12:31:24.096908+01:00)

Ausgangscommit 9c3b464. Ein kontrolliertes Video lief über die virtuelle CameraX-Rückkamera. Bei vollständiger Abdeckung verschwand die Kalibrierung; nach Freigabe bestätigten drei neue Frames eine frische Revision ohne Neustart der Kamera. Der Foto-Test bestand separat. App-APK bytegleich, Test-APK neu gebaut.

132 JVM-Tests, 51 Android-Standardtests, zwei getrennte Kamerafixtures, 67 Python-Tests und 32 statische Prüfungen belegt. 88 Dartscribe-Wurfstandbilder in vier Gruppen sind lokal per Hash geprüft. Publisherwerte sind Entwicklungsreferenzen. Physischer Gerätetest, echte Kontaktpunkte und Auswertung bleiben offen. Release ROT.

Nächster Einstieg. Aus den markierten Drahtkreuzungen und veröffentlichten Scheibenkoordinaten eine getrennte Entwicklungsreferenz für die 88 Standbilder berechnen. Die hergeleitete Position gegen die Pixeländerung prüfen. Sichtbarkeitsprüfung und unabhängige Kontaktpunktmarkierungen getrennt halten.

Zyklusbericht `evidence/2026-11-24/camera-occlusion-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Dartscribe-Wurfpositionen als Entwicklungsreferenz (2026-11-24T12:38:20.943100+01:00)

Ausgangscommit c3ab82e. 39 Kamerabildpaare von zwölf Würfen liefern eine projizierte Publisher-Position. Der Median des P95-Abstands an 520 zurückgehaltenen Drahtkreuzungen beträgt pro Kamerasicht 0,41 Pixel. 30 der 39 projizierten Positionen befinden sich höchstens zwei Pixel neben einer gemessenen Bildänderung. Bei den radialen Vergleichspunkten sind es 21 von 705. Die Nähe belegt keinen tatsächlich sichtbaren Kontaktpunkt.

72 Python-Tests bestanden. Der Publisher-Report ist bis auf den Zeitstempel reproduzierbar. NumPy und PyYAML sind projektlokal gepinnt. Die App entspricht bytegenau der zuletzt im Emulator geprüften APK. Release ROT.

Nächster Einstieg. Eine lokale, trainierbare Kontaktpunktsuche auf zeitlichen Bildänderungen erproben. Kamerabilder eines Wurfs und komplette Publisher-Gruppen zusammenhalten. Gegen ein untrainiertes Verfahren messen und die schwachen Publisher-Koordinaten ausdrücklich als Entwicklungsreferenz führen.

Zyklusbericht `evidence/2026-11-24/publisher-contact-reference-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Trainiertes Kontaktpunkt-Ranking in der Entwicklungsstichprobe (2026-11-24T12:44:42.692853+01:00)

Ausgangscommit 9693ccd. Der lokale Ranker erreichte bei 28 von 39 Bildpaaren höchstens zwölf Pixel Abstand zur Publisher-Position. Der untrainierte Kontrastvergleich erreichte 12 von 39. Drei iPhone-Bilder liegen 138 bis 141 Pixel entfernt. Kontrollierte Drahtpunktmessung weist höchstens etwa einen Pixel medianen Versatz aus. Die Publisher-Koordinaten sind keine unabhängige Kontaktannotation.

77 Python-Tests bestanden. Berichte und Gewichte aus zwei Trainingsläufen sind jeweils bytegleich. Die experimentellen Gewichte liegen im ignorierten Projektcache. Die App entspricht bytegenau der zuletzt im Emulator geprüften APK. Release ROT.

Nächster Einstieg. Vergleich mit positions- und maßstabsnormierter Differenzanalyse durchführen. Den großen iPhone-Fehler als Regression behalten. Zusätzliche Publisher-Gruppen vor Änderungen der Schwellen getrennt sichern und unabhängige menschliche Kontaktlabels weiterhin gesondert führen.

Zyklusbericht `evidence/2026-11-24/contact-ranker-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Rohbild- und entzerrter Kontaktpunktversuch (2026-11-24T12:51:04.398101+01:00)

Ausgangscommit f46cb59. Auf 51 zusätzlichen Bildpaaren aus fünf getrennten Publisher-Sitzungen erreichte der Rohbild-Ranker 28 Positionen binnen zwölf Pixeln, die entzerrte Variante 23. Die Rohbildvariante bleibt die Vergleichsbasis. Die Stichprobe verwendet schwach abgeleitete Referenzen.

79 Python-Tests bestanden. Die beiden Varianten wurden jeweils bytegleich wiederholt. Ein überlappender Evaluationssatz wurde abgewiesen. Die App entspricht dem zuletzt nachgewiesenen Android-Build. Release ROT.

Nächster Einstieg. Eine lokale Prüfschnittstelle für unabhängige, sichtbarkeitsbezogene Dartkontakt-Annotationen vorbereiten und den vollständigen Ablauf an einem kontrollierten Beispieldatensatz belegen. Die Rohbildvariante bleibt die Vergleichsbasis für weitere Modellarbeit.

Zyklusbericht `evidence/2026-11-24/rectified-contact-ranker-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Lokale Kontaktpunktprüfung (2026-11-24T12:56:57.303533+01:00)

Ausgangscommit cba4776. Bildpaare, Prüferangaben, Sichtbarkeit und Vorhersagen sind mit dem unveränderten CameraX-Diagnoseordner verbunden. Eine Folge aus zwölf Emulatorbildern wurde vorbereitet; die Fälle bleiben unmarkiert. Elf synthetische Fälle prüfen sichtbare Punkte, falsche oder fehlende Vorhersagen, verdeckte Treffer und Prüfgrenzen.

84 Python-Tests liefen. Die App entspricht dem zuletzt nachgewiesenen Android-Build. Release ROT. Nach unabhängiger Kontaktannotation kann dieselbe Schnittstelle ein reales Modell auswerten.

Nächster Einstieg. Eine gezielte virtuelle Kamerasequenz für lokal stabile Pixeländerungen und Rückkehr zur Referenz bauen. Dabei neue und alte Änderungen beim gleichen Kalibrierungsstand unterscheiden, ohne geometrische Änderungen schon als echten Kontakt zu behandeln.

Zyklusbericht `evidence/2026-11-24/contact-review-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `3d9139eeb68b672e24b921bec5a9e7e401be990dd26cbafac7013a0e0308af34`.


## Lokale Live-Bildänderungen und stabile Geometrie (2026-11-24T13:17:40.455254+01:00)

Ausgangscommit 4101c8b. Die ursprüngliche Kamera-Routine verlor bei einer lokalen Veränderung ihren Geometrienachweis. Eine verteilte Kontrolle zuvor gemessener Kanten bestätigt auf frischen Frames die bereits belegte Abbildung. Im Emulator wurden zwei getrennte Änderungen einzeln hinzugefügt und wieder entfernt, während vollständige Abdeckung die Kalibrierung weiterhin unterbrach.

137 JVM-Tests, 51 Android-Standardtests, zwei separate Kamera-Videotests, 84 Python-Tests und drei Host-Smokes belegt. 20 originale Fotos und 556 abgespielte Videobilder zeigen gleiche Geometrieausgaben wie zuvor. Release ROT.

Nächster Einstieg. Die Abtastrate für zeitliche Bildänderungen bei stabilem Kamerabild messen und die leichte Luma-Auswertung zwischen die aufwendigen Neuberechnungen der Scheibengeometrie legen. Eine kürzere virtuelle Änderung soll im Kamera-Livepfad separat geprüft werden.

Zyklusbericht `evidence/2026-11-24/live-regional-change-cycle/CYCLE_REPORT.md`. Debug-APK SHA-256 `0b56fcc07732ff65f9c5ad6456cc14afd0f2d727fb5bc3c10b5bc04434313eca`.


## Kurze CameraX-Bildänderungen bei stabiler Registrierung (2026-11-24T13:37:48.825557+01:00)

Ausgangscommit d7d8232. Zusätzliche Stichproben beobachten kalibrierte Scheibenregionen zwischen den vollständigen Geometrieprüfungen. Ein alter Build verfehlte die 400-ms-Änderungen im kontrollierten Fixture. Zwei neue Läufe bestätigten je zwei vollständige Einblendungen und Rückkehr zur Referenz. Längere Teiländerungen und Wiederherstellung nach kompletter Abdeckung bestanden ebenfalls.

137 JVM-Tests, 51 Android-Standardtests, vier gezielte Kamera-Videoläufe, 84 Python-Tests, drei Host-Smokes, 20 Originalfotos und 556 Replay-Videobilder belegt. Release ROT. Physische Kontakte, Erholung nach tatsächlichem Kamerawechsel und echte Spielerwechsel bleiben offen.

Nächster Einstieg. Turnier, Wohnzimmer und Party als tatsächlich unterschiedliche deutsche Offline-Ansageprofile umsetzen und über echte Audiosynthese prüfen. Die Engine-Auswahl und optionale ARCore-Sitzung anschließend separat belegen. Reale Kontaktpunktdaten bleiben ein eigenes Gate.

Zyklusbericht evidence/2026-11-24/fast-camera-luma-cycle/CYCLE_REPORT.md. Debug-APK SHA-256 1732e74fdf9db06b8d7633b81a00e4b1cf0604e354e74e4ca92d263fe8a16df9.


## Deutsche Offline-Ansageprofile (2026-11-24T13:48:55.618122+01:00)

Ausgangscommit 96d2902. Turnier, Wohnzimmer und Party verwenden unterschiedliche Treffertexte und Hörproben. Party ergänzt beim ersten Triple 20 oder Bullseye einer Aufnahme einen kurzen Kommentar. Fokussierter Audiotest und Android-Suite bestätigten jeweils PCM-Ausgabe für alle Profile. Die Auswahl bleibt beim Zurückkehren in die Partie und erneuter Activity-Erstellung gespeichert.

141 JVM-Tests, 52 Android-Standardtests, drei fokussierte Android-Sprachtests, 84 Host-Tests in der wissenschaftlichen Umgebung und drei Host-Smokes bestanden. Release ROT.

Nächster Einstieg. Bevorzugte Android-TTS-Engine aus der installierten Liste wählbar machen. Auswahl und sichere deutsche Offline-Stimmenprüfung auf dem Projekt-Emulator belegen. Danach ARCore-Laufzeit und unabhängige Dartspitzen-Evidenz weiter prüfen.

Zyklusbericht evidence/2026-11-24/speech-profiles-cycle/CYCLE_REPORT.md. Debug-APK SHA-256 a9eb6d40dcd5c90c17f08855a8b4213e9cac1057730ea1cc9fd51700d2246d84.


## Bevorzugte Engine der Offline-Sprachausgabe (2026-11-24T14:00:03.306119+01:00)

Ausgangscommit 110e41f. Der Projekt-Emulator bestätigte die eSpeak-Auswahl und die erneute Android-Bindung nach Activity-Neuerstellung. Die Rückkehr zum Systemstandard und die unveränderte Partie wurden geprüft. Die Android-Systemvoreinstellung blieb ungesetzt.

141 JVM-Tests, 53 Android-Standardtests, eine fokussierte Android-Navigation, 84 Host-Tests und drei Host-Smokes bestanden. Release ROT. Physische Hörprobe und autonome Wechsel offen.

Nächster Einstieg. Pfeilentnahme-Rückkehr und Handverdeckung mit veröffentlichten Originalbildfolgen nachprüfen. Anschließend ARCore-Verfügbarkeit im VirtualScene-Emulator prüfen und den unabhängigen Kontaktpunktnachweis weiterführen.

Zyklusbericht evidence/2026-11-24/speech-engine-selection-cycle/CYCLE_REPORT.md. Debug-APK SHA-256 d5957aebccea1214e7a026f7de42ebbd2b55111aba624656b20282ec45326b67.


## Beta-Testphase 1 und Wiederaufnahme (2026-11-24T14:04:37.456721+01:00)

Signierte Testdatei DartVision-NEO-Beta-1-Test.apk. SHA-256 d5957aebccea1214e7a026f7de42ebbd2b55111aba624656b20282ec45326b67. 141 JVM-Tests, 53 tatsächlich ausgeführte Android-Emulatortests und 84 Python-Tests. Die angebotene Datei entspricht bytegenau der getesteten Foundation Alpha. Paketkennung de.dartvision.neo.dev. Marktfreigabe ROT. Testanleitung BETA-1-TESTHINWEISE.md. Nachweis evidence/2026-11-24/beta-1-testpackage/receipt.json.

Der letzte Entwicklungsschritt ist ein reproduzierbarer Startvergleich zur Pfeilentnahme. Vier veröffentlichte Serien wurden aus zwölf Kameraperspektiven mit dem gebauten Kotlin-Tracker abgespielt. Zwei Serien lieferten in je drei Ansichten die Rückkehr zur Referenz. Die Beta-APK enthält den zuvor geprüften Code. Ausstehend sind automatische Treffer und Spielerwechsel, physische Tests unterschiedlicher Standardboardgrößen, echter ARCore und die physische Hörprobe.

Nächster Einstieg. Nach neuem Kontingent den Originalbild-Replay bei Handverdeckung aus weiteren Kameraperspektiven prüfen und danach das Rückkehrsignal bei tatsächlichem Kalibrierungsverlust im Livepfad testen. Echte Kontaktpunktprüfung, Samsung-Abnahme und ARCore bleiben offen.


## Optische Rückkehr nach Abdeckung (2026-11-24T14:37:30.156907+01:00)

Ausgangscommit 1f25cfa. Die Kalibrierung unterbricht bei grauer Vollabdeckung und baut danach eine neue Revision auf. Der neue Pfad prüft ursprüngliche Abtastpositionen und verteilte Luma-Kanten. Zwei CameraX-Läufe meldeten die Rückkehr. In unveränderten Standbild-Replays über vier Originalserien und zwölf Ansichten blieben die 252 Tracker-Beobachtungen identisch. Ein 400-ms-Regressionstest benötigte eine isolierte Wiederholung.

142 JVM-Tests, 53 ausgeführte Android-Standardtests, 84 Python-Tests und drei getrennte Host-Smokes bestanden. Release ROT. Gerät, tatsächliche Dartkontakte, freie Scheibe und selbständiger Spielerwechsel bleiben offen.

Nächster Einstieg. Die Kalibrierung bei blassen, weit außen oder steil dargestellten Standardscheiben an den markierten Originalbildern untersuchen. Eine Stichprobe aus zwölf realen Kameraperspektiven zeigt schwache Farbsättigung mitten in den Wertungsringen. Den Ansatz von der Wertungsfreigabe trennen, gegen unveränderte Referenzen prüfen und die Kontaktpunkt-Evidenz weiterführen.

Zyklusbericht evidence/2026-11-24/return-after-camera-cover-cycle/CYCLE_REPORT.md. Debug-APK SHA-256 75709cfad87485ce8b004c895d388f7350860ec9dff6721f722f29fffbfc294c.
