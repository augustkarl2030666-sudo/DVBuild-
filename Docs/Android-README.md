# DARTVISION NEO – eigenständiger Android-Neuaufbau

**Stand 24.11.2026 – 0.1.0-foundation-alpha – MARKET RELEASE ROT**

**Aktuell belegt auf Windows:** Debug-APK 18871f8e… gebaut und signiert. 101 JVM-Tests und 46 Android-Emulatortests bestanden. Auf dem Drahtgitter-Foto findet die App vier Farbbandkanten mit gemeinsamer projektiver Geometrie, auch bei verkleinertem Bildmaßstab desselben Fotos. Ringzuordnung, Orientierung, Profil und physische Kalibrierung bleiben offen. [Zyklusbericht](evidence/2026-11-24/structural-color-span-cycle/CYCLE_REPORT.md)

Die automatische Erkennung zielt auf **klassische Standardscheiben mit 20 Segmenten in unterschiedlichen Größen**. Die Ring- und Segmentgeometrie wird im Bild bestimmt und normalisiert. Der reale Größenbereich wird über die Geräte- und Bildabnahme belegt. [Freigegebener Produktumfang](docs/PRODUKTUMFANG.md)

Dies ist **kein Update der alten App**. Neu angelegte, unabhängige Projektstruktur unter `DartVision-NEO`, andere Android-App-ID (`de.dartvision.neo.dev`). Frühere DartVision-0.2-bis-0.8-Projekte und deren Daten bleiben unverändert.

## Was in dieser ersten neuen Codebasis tatsächlich vorhanden ist

- Drei Setup-Seiten: 1–8 Spieler, Namen, 17 Spielmodi; kontrastreiches schwarz-rotes Design mit passenden Eingaben.
- Eigener dauerhafter Setup-Entwurf: acht rohe Namensplätze bleiben auch bei kleinerer Spielerzahl erhalten. Eingaben werden automatisch gespeichert; „Eingaben gespeichert“ erscheint erst nach dem Commit. Wiederöffnung setzt einen unfertigen Setup-Schritt fort, ohne eine neue Partie anzulegen.
- Getrennter, feststehender Spielbildschirm mit Punkteständen, Kameravorschau und großen Schaltflächen.
- Vision-Kamera auf CameraX mit vollständiger `FIT_CENTER`-Vorschau, Fokus über CameraX-Automatik, Zoom +/−, Torch an/aus sowie grober Helligkeits-/Detailprüfung.
- Live-Positionierhilfe **als Zielrahmen und verständlicher Qualitätsstatus**, nicht als behauptete automatische Scheibenerkennung.
- Isolierte 17-Modi-Regellogik (aus 0.8 nach Kotlin-JVM portiert), neue unabhängige normierte Scheibengeometrie und Homographie.
- Lokale SQLite-Ereignistransaktionen, Spielerzustand und 100 Undo-Snapshots mit Wiederherstellung.
- Manuelle Wertung als **ehrlicher und bedienbarer Alpha-Rückfallmodus**; Treffer werden erst gespeichert, dann angesagt.
- Deutsche Offline-TTS-Stimmenauswahl je nach installierten Android-Stimmen; Name nur zum tatsächlichen Beginn einer Spieleraufnahme.
- ARCore als **AR Optional deklariert und Kompatibilitätsprüfung**, aber **noch KEIN echter AR-Kameramodus**. Die AR-Auswahl zeigt korrekt, dass dieser Kamerapfad noch nicht fertig ist.
- Keine Internet-/Mikrofonberechtigung, keine Gesichts- oder Sprechererkennung. Freiwilliges Diagnosebild nur nach Einzel-Einwilligung im Positionsguide; nur die Scheibe ohne Personen aufnehmen. Privates PNG/JSON, kein Upload/automatischer Treffer und noch kein App-Export. Emulatorbilder sind ausdrücklich keine realen Trainings-/Validierungsdaten.

## Was NICHT fertig ist

1. Zuverlässige automatische Erkennung der Standardgeometrie bei unterschiedlichen physischen Scheibengrößen.
2. Automatische Kalibrierung aller Ringe und Sektoren anhand echter Kamera-Landmarken.
3. Ein trainiertes Dartspitzenmodell einschließlich realer, unabhängiger Erkennungsmesswerte.
4. Echte automatische Punktebuchung und autonome Pfeilentnahme/Spielerwechsel.
5. Vollständige ARCore-Session + eigener AR-Kamerapfad samt Tiefentracking.
6. Room statt direkter SQLite-API; die neue SQLite-Speicherung ist bereits transaktional, aber der geplante Room-Umbau bleibt offen.
7. Finale UX, Stimmeffekte, Party-Ansagen, Referenzprüfung der vorhandenen Spielregeln und Veröffentlichung.
8. Reale Geräte-/Kamera-/TTS- und Blinddatentests; der erfolgreiche Windows-Build und die Emulatorprüfungen ersetzen diese nicht.

Die Android-Regressionen prüfen unter anderem alle 20 sichtbaren Korrekturfelder, überlappungsfreie Spielerzahl-Touchflächen auf 360×640 dp und Setup-Wiederherstellung. Schreibfehler, atomarer Partiestart und nichtdestruktive Migration sind mit Fehler-Injektion geprüft. Andere Displays/hohe Schrift, physische Geräte und sämtliche Vision-/AR-Erkennungsgates bleiben offen. Das ursprüngliche API-37-Google-Play-Abbild zeigte System-ANRs; diese sind dokumentiert und nicht durch die bestandenen API-36-Tests als behoben erklärt.

## Windows-Schritt-für-Schritt (Samsung A55)

**A. Vorbereitung**

1. Projektordner `C:\Projekte\DartVision-NEO-Codex-Ultimate` verwenden. Der Pfad muss direkt `settings.gradle.kts` enthalten. Alte DartVision-Projekte unverändert lassen.
2. Optional in Android Studio **File → Open** genau diesen Ordner wählen.
3. In Android Studio **Tools → SDK Manager → SDK Platforms** Plattform **Android 16 / API 36** installieren; unter **SDK Tools** außerdem die SDK Build-Tools und Platform-Tools.
4. Für diesen reproduzierbaren Stand JDK 17 wählen. Python 3.11 oder neuer wird für den Build-Einstieg benötigt (hier mit vorhandenem Python 3.15.2 geprüft).

**B. Projekt bauen**

PowerShell öffnen und Zeilen nacheinander ausführen:

```powershell
Set-Location -LiteralPath 'C:\Projekte\DartVision-NEO-Codex-Ultimate'
Test-Path .\app\build.gradle.kts
python tools/build-apk.py
```

`True`, `BUILD SUCCESSFUL` und `result: PASS` im neuen Receipt sind Voraussetzungen für den nächsten Schritt. Der Einstieg lädt **Gradle 8.13 aus der offiziellen Distribution mit fest gepinntem SHA-256** und prüft das Archiv vor jeder Extraktion. Gradle-/Android-Nutzercaches liegen unter `.local-tools`. Die Android-/Kotlin-Abhängigkeiten kommen aus Google Maven, Maven Central und dem offiziellen Gradle-Pluginportal. Eine Windows-Richtlinienänderung ist nicht notwendig. Details und Primärquellen: `docs/decisions/ADR-001-WINDOWS-BUILD.md`.

Bei Erfolg steht die APK unter `C:\Projekte\DartVision-NEO-Codex-Ultimate\DartVision-NEO-0.1-debug.apk`. Jeder Lauf erhält ein eigenes Beweisverzeichnis `evidence/<Datum>/build-<Zeit>/` mit Rohlog, Receipt, Quellhashes und JUnit-XML. `python tools/build-apk.py --rerun-tasks` führt die Tasks erneut aus. App-JVM `NO-SOURCE` wird ausdrücklich als null Tests ausgewiesen. Eine Test-APK wird gebaut, aber erst ein echter Instrumentation-Lauf belegt ihre Tests.

**C. Smartphone verbinden**

Samsung → Einstellungen → Telefoninfo → Softwareinformationen → siebenmal Buildnummer; danach Einstellungen → Entwickleroptionen → USB-Debugging aktivieren. Smartphone per USB-Datenkabel anschließen, entsperren und Debugging erlauben.

```powershell
$neoAdb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
& $neoAdb devices -l
# Mit Freigabe des Eigentümers, USB-Seriennummer aus der Geräteliste und APK-Hash aus dem Build-Receipt:
.\tools\device-smoke.ps1 -Serial '<USB-Seriennummer>' -ApkSha256 '<SHA-256>'
```

Der Test erwartet ein Galaxy A55 als einziges USB-Android-Gerät und eine Bestätigung mit `JA` vor dem Start. Vor und nach der Bestätigung werden der USB-Transport, das Modell, der Android-Nutzer und das Paket geprüft. Bei einer bestehenden Installation wird nur dieselbe APK gestartet. Eine fehlende Installation verwendet Androids Option `-R` gegen Ersetzen. Der Startbeleg enthält den APK-Hash und die Prüfung des App-Prozesses nach vier Sekunden. Die Geräteprüfungen für Kamera, Berechtigung, Navigation, Speichern, Undo und TTS folgen in Abschnitt D.

**D. Testen**

1. Spieleranzahl wählen, Namen eingeben, Spielart auswählen.
2. Smartphone sicher außerhalb der Wurf-/Abprallzone abstellen. Kamera erlauben; Bild prüfen; Zoom und Licht ausprobieren.
3. „Weiter: manuelle Wertung (Alpha)“ wählen – automatische Kalibrierung und Dartspitzenerkennung sind noch nicht aktiviert.
4. Im Spiel auf **TREFFER EINTRAGEN**: Ring wählen, Zahl wählen; Punktestand und Ansage prüfen.
5. Nach drei Darts auf **WEITER**: Der nächste eingetragene Name muss einmal angesagt werden.
6. **UNDO**, App schließen und neu öffnen, **SPIEL FORTSETZEN** prüfen.
7. Einstellungen: deutsche Offline-Stimme auswählen und anhören; bei nicht vorhandenem Sprachpaket Android-TTS-Einstellungen überprüfen.

Fehlermeldungen aus dem jeweiligen `build.log` verwenden. Bei Geräteproblemen `tools/diagnose.ps1` verwenden und die Protokolle **vor der Weitergabe auf persönliche Inhalte prüfen**.

## Prüfen und nachvollziehen

Aktueller Windows-Weg (eigene Projekt-AVDs, keine alten Apps/Daten verändern):

```powershell
python tools/build-apk.py --rerun-tasks
python tools/install-emulator-image.py
python tools/start-emulator.py --api 36
# Erst nach Emulator-Start mit sys.boot_completed=1:
python tools/run-emulator-tests.py --grant-camera
python tools/smoke-process-recovery.py
python tools/smoke-permission-denied.py
python tools/codex_gate_check.py
```

Der Recovery-Test erzeugt über die normale UI eine neue Count-Up-Testpartie ausschließlich in der isolierten AVD. Er tätigt ausdrücklich manuelle Alpha-Testeingaben und bestätigt keine automatische Dartwertung. Die anschließende Kameraverweigerung prüft den unveränderten Nullstand und das Journal und stellt die Testberechtigung wieder her. Für den unabhängigen Setup-Prozessneustart zuerst `python tools/run-emulator-tests.py --class de.dartvision.neo.SetupDraftSmokeTest#prepareEightPlayerDraftForExternalProcessRestart` und danach `python tools/smoke-setup-recovery.py` ausführen. Beide Host-Werkzeuge verweigern Eingriffe außerhalb der eigenen Projekt-AVDs. Installationsquelle, Lizenz, publizierte Prüfsumme und zusätzlicher SHA-256-Lock des API-36-Abbilds stehen in `docs/decisions/ADR-002-EMULATOR-BASIS.md`.

```bash
bash tools/check-engine.sh
python3 tools/verify-project.py
```

Die beiden älteren Prüfläufe benötigen kein Android-SDK. Eine lokale Engine-Kompilierung ist **kein Ersatz** für Android-Build, Emulator, reale Kamera und unabhängige Erkennungsstatistik.

## Grundlagen und Quellen

- Offizielle Gradle-/Kotlin-Kompatibilität: https://kotlinlang.org/docs/gradle-configure-project.html
- Android Gradle Plugin/Gradle: https://developer.android.com/build/releases/about-agp
- CameraX Bildkoordinaten: https://developer.android.com/media/camera/camerax/transform-output
- CameraX Preview und Analyse: https://developer.android.com/media/camera/camerax/analyze
- AR Optional: https://developers.google.com/ar/publish
- Room und Datenmigration: https://developer.android.com/training/data-storage/room/migrating-db-versions
- Android TTS: https://developer.android.com/reference/android/speech/tts/TextToSpeech

**Herkunft der Spielregeln:** `engine/src/main/kotlin/.../DartsCore.kt` ist die einzige bewusst übertragene, zuvor lokal getestete Regel-Engine aus der nutzereigenen Version 0.8. Die Android-App, Oberfläche, Datenbank, Homographie und Adapter sind neu erstellt und nicht in die alte App zurückgeschrieben.


## Entwicklungsnachweis23.11.2026: Board-Replay

App/APK unverändert zur oben belegten Capture-Version. Der neue unabhängige Board-Annotations-/Replay-Prüfer bindet Sollpunkte, Bild und Kamerametadaten per SHA, verhindert Gruppen-/Pixelleakage und zählt auch fehlende Vorhersagen.24 Python-Tests bestanden; fünf eigene synthetische/virtuelle Frames prüfen Oracle-, Auslassungs- und Fehlalarmfälle, keine Detector-Leistung. Schema/Befehle: docs/BOARD_REPLAY_FORMAT.md, Entscheidung ADR007, Belege evidence/2026-11-22/board-replay-cycle/CYCLE_REPORT.md. Ergebnis COMPUTED ist keine Erkennungs-/Kalibrierungsfreigabe. Reale Daten/Detector/Hardwaretests und autonome Wertung bleiben offen; vollständiges Goal aktiv.


## Pixelbasierter Ringkandidat und geprüfte Abhängigkeit

OpenCV4.14.0 wird aus offiziellen, SHA-gepinnten Bytes im Projektcache verwendet. Bild-/Frame-/Generationsdaten bleiben gekoppelt; gelbe Kandidaten sind weder Profil- noch Sektor-/Scoringbelege. Unabhängiger Replay bestätigt2 synthetische Boxen,0/10 Landmarkenvorhersagen und0 Kalibrierungen. Native Bibliotheken unverändert,53 Original-Lizenzhinweise im APK; kein zusätzliches Netzwerk-/Audio-/Medienrecht. Universal-Debug-APK mit4 ABIs etwa153MiB. Reale Validierung, Verteilung/Performance und Gesamt-SBOM/Projektlizenz bleiben offen. ADR008 und aktueller Zyklusbericht dokumentieren auch den reproduzierten Perspektivfehler und die Reparatur ohne Schwellenabsenkung.

## Entwicklungsnachweis23.11.2026: externer Fotoreferenzvertrag

Der zweite beauftragte Wiederanlauf hat den bestehenden Stand geprueft und
einen getrennten Offline-Import fuer externe JPEG-Referenzen ergaenzt. Aktuell
46 Python-Tests PASS (28 bisherige plus18 neue Vertragsfaelle mit eigenen
synthetischen JPEG-Headern sowie einer echten projektlokalen NTFS-Junction).
App/Engine und APK5cd720b8 bleiben unveraendert;55 JVM-/36 Android-Tests sind
die vorhandenen Belege des Builds004311, keine neuen Laufzeittests dieses
Schritts. Quelle, Urheber, Lizenz, Revision, Originalhash und Attribution
werden gebunden; externe Fotos koennen keine CameraX-/Trainings- oder
Hardwarefreigabe beanspruchen. JPEG-Headerpruefung ist keine Pixeldekodierung.
Bei drei Wikimedia-Quellen wurden die veroeffentlichten Metadaten geprueft;
Originalabruf und ein zeitversetzter Retry scheiterten mit HTTP429. Deshalb
weiterhin0 reale Fotoimports/0 Sichtpruefungen/0 echte Erkennungsmessungen,
kein freigegebener Katalog. Schema/Befehle und Grenzen:
`docs/BOARD_REFERENCE_FORMAT.md`, ADR009 und
`evidence/2026-11-23/board-reference-cycle/CYCLE_REPORT.md`. Gesamtziel erhalten,
automatische Kalibrierung/Dartwertung und Release weiter offen/ROT.
