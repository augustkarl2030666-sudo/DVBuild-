# DartVision NEO Ultimate – Status

Stand: 28.11.2026. Arbeitsordner: `C:\DVBuild`. Release bleibt **ROT**.

Das Ergebnis ist ein lauffähiges Windows-Trainingswerkzeug mit geprüfter Geometrie, 17 Regel-Replays, Filmwiedergabe, lokaler Anleitung und einer gebauten Setup-EXE. Es ist kein fertiges automatisches Darterkennungssystem. Modellgewichte und eine Abnahme an einer echten Scheibe fehlen. Die Setup-EXE wurde nicht gestartet.

## Coverage

Definierte Menge in `Control/COVERAGE.csv`: 51 Quellen. Davon 23/23 Originale mit SHA-256. Von diesen 51 sind 17 gelesen, 19 teilgelesen, 3 große Forschungstexte nur über SHA-256 erfasst und 12 Binärdateien über Integrität erfasst. Das ist nicht „alles gelesen“.

## Umgebung

- Windows 10 Home 22H2, Build 19045, 64 Bit. Die Zielangabe Windows 11 trifft auf diesem Rechner nicht zu.
- Offizieller Build: Python 3.12.10 x64 in `C:\DVBuild\.venv`. Installer: `%LOCALAPPDATA%\Programs\Python\Python312`. Der Batch akzeptiert nur 3.12 oder 3.13 und hat die frühere 3.15-Umgebung ersetzt.
- Inno Setup 6.7.3. `ISCC.exe`: `%LOCALAPPDATA%\Programs\Inno Setup 6\ISCC.exe`.
- Microsoft Edge: `C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe`.
- Field Lab liegt als unsignierte Original-EXE vor und wurde nicht gestartet.

## Gates

| Gate | Status | Ergebnis | Beleg | Offen |
|---|---|---|---|---|
| U00 | PASS-WINDOWS | 23/23 Originale, Größe und SHA-256 stimmen. Sechs ZIP-Archive CRC-geprüft. Beide MP4s entpackt. | `Evidence/runs/20261128T073901Z/u00-originals.json`, Abschlussprüfung 23/23 | Betriebssystem ist Windows 10, nicht 11. |
| U01 | PASS-WINDOWS | 82 Testergebnisse, darunter Bull, Ringgrenzen, 20-Ausrichtung, Skalierung, Homographie, MISS und ungültige Kalibrierung. | Offizieller Lauf auf Python 3.12.10: `Evidence/windows-trainer-tests.log`, 82 passed in 19.22s | — |
| U02 | PASS-WINDOWS | Menüpunkte vorhanden. Darstellung 100/125/150 vergrößert die Schaltflächen. Fehlende Datei öffnet einen Fehlerdialog. Field Lab startet bei Ablehnung nicht. | `Build/test_gui_smoke.py` | Kein Installer-Start. |
| U03 | PASS-WINDOWS | Edge, lokale Datei und lokaler Server. 17 Partien, 23 Sollabläufe, Zoom 100/125/150, keine JavaScript-Ausnahme. | `python Build\test_html.py`, `Evidence/HTML-Vorschau.png` | Favicon fehlt, das ist kein Funktionsfehler. |
| U04 | PASS-WINDOWS | Beide Filme 1920×1080, H.264, ohne Ton. Szenenfilm 383,4 s, Wertungsfläche 1513,4 s. Start, Pause, Sprung und Ende. Export auf die Videoauflösung. Archiv und Kopie bytegleich. | `Build/test_video.py`, HTML-Lauf | Keine manuellen Kontakt-Ground-Truths aus den Filmen. |
| U05 | PASS-WINDOWS | 17 Kotlin-Replays stimmen mit einem unabhängigen Python-Nachspieler überein. Jedes X01-Replay endet per Checkout auf 0. Spielerwechsel sind enthalten. | `Evidence/windows-replay-report.json` | Diese Replays enthalten keinen BUST-Schritt. BUST ist in den Python-Regeln separat geprüft. Die 8 Python-Modi sind nicht die 17 Android-Modi. |
| U06 | PASS-WINDOWS | 23 Kamera-Sollabläufe, jeder mit Status, Erwartung und dem Hinweis, dass er nicht real gemessen wurde. | HTML-Lauf, `Docs/guide.js` | Simulation, kein Kameranachweis. |
| U07 | PARTIAL | Synthetische Datensätze und manuelle Annotation sind getrennte Schemata. Herkunft und Grenzen sind geprüft. | `Trainer/tests/test_quality.py` | Kein Import aller MP4-Frames. Kein ffmpeg. |
| U08 | PARTIAL | Dieselbe Aufnahme darf nicht in zwei Splits liegen. Der Negativtest bricht ab. | `Trainer/tests/test_quality.py` | Kein eingefrorenes reales Testset, weil keine unabhängigen Kontaktlabels vorliegen. |
| U09 | BLOCKED | Im Android-Archiv gibt es keine Gewichte. Der Gerätevergleich erwartet ONNX, SHA-256 `ddc167227e98365192d8864682704216d52fc1b18614c1e5c5980cd41ee93725`, Eingabe 1280, Farbe durch 255, Ausgabe 1×5×33600. | `Work/android-audit/.../ReferenceTipModelDeviceTest.kt` | Kein Scheintraining ausgeführt. |
| U10 | BLOCKED | Ohne Modell und ohne eingefrorenes reales Testset keine unabhängige Tip-Evaluation. | Gate U09 | Heuristische Geometrietests ersetzen das nicht. |
| U11 | BLOCKED | Schnittstelle ist beschrieben. Export und Desktop/Android-Vergleich gibt es nicht. | Gate U09 | Modell allein wäre keine Kamerafreigabe. |
| U12 | PARTIAL | Arbeitskopie `Alpha-R26` aus dem Projektstand-ZIP, 450 Dateien. `tools/build-apk.py` Exitcode 0. Engine-JVM: 203 Tests, 0 Fehler. Debug-APK `de.dartvision.neo.dev`, 159250585 Bytes, SHA-256 `d3cc4b633fe3affc943860189b79c0bd0b8dd0490022b896ad362419337273de`. Signatur v2 und Ausrichtung geprüft. App-Unit-Tests: NO_SOURCE. | `Work/android-u12/Alpha-R26/evidence/2026-11-28/build-101026-573299-879ad2dad91c455886eeca0b1fae4aea/receipt.json` | androidTest-APK nur gebaut. Kein Emulator, kein Gerät. `device_smoke.py` verlangt ein USB-Galaxy A55. H01–H15 im Originaldokument sind nicht dieser Lauf. `hardware_validated` ist false. |
| U13 | BLOCKED | Keine dokumentierte Scheibe, kein Operator, kein Gerätetest. | — | Feldabnahme offen. |
| U14 | PASS-WINDOWS | `Output\DartVision-NEO-Ultimate-Setup.exe`, 708044041 Bytes. SHA-256 `fc82a0d0d0d7f8b660ab149eeebf6960431c6e1600a98b2879a244c46dc96de9`, identisch mit `Output\SHA256.txt`. Build-Exitcode 0. | `Evidence/runs/20261128T085147Z/windows-build.log` | `prepare.py` packt `Control/` nicht mit. Die HTML-Fassung in der EXE ist der Stand vor dem Satz über die vorhandene Setup-Datei. Maßgeblich für den Abschluss ist `C:\DVBuild\Control`. |
| U15 | BLOCKED | Keine Installation ausgeführt. Das Standardziel `C:\Projekte\DartVision-NEO-Ultimate` existiert nicht. | Build mit `DV_BUILD_ONLY=1`, kein Setup-Prozess | Start nur durch den Besitzer, nur in einen neuen leeren Ordner. |
| U16 | ROT | Die Windows-Trainingszentrale inklusive Setup-EXE ist belegt. Die zwingenden Gates U09, U13 und U15 sind nicht bestanden. | dieses Dokument | Kein Release. |

## Geänderte Dateien

- `Trainer/trainer/board.py`: Kalibrierung mit Skala kleiner oder gleich 0 oder mit unendlichen Zahlen wird abgelehnt.
- `Trainer/tests/test_board.py`: Ringgrenzen und ungültige Kalibrierung.
- `Trainer/tests/test_background.py`: Pixelvergleich ohne veralteten Pillow-Zugriff.
- `Trainer/trainer/gui.py` und `launcher.py`: Darstellung 100, 125 und 150 Prozent.
- `Trainer/trainer/quality.py` und `Trainer/tests/test_quality.py`: Herkunft und Split-Trennung.
- `Build/mp4info.py`, `Build/test_video.py`: Filmdaten und Archivvergleich.
- `Build/kotlin_replay.py`, `Build/test_replays.py`: unabhängiger Regelvergleich.
- `Build/test_gui_smoke.py`: Startzentrale.
- `Build/test_html.py`: Edge-Prüfung ohne abgeschaltete Sicherheitsrichtlinie.
- `Docs/guide.js`: zusätzliche Sollabläufe und Annotationsfelder.
- `Docs/START-HIER.html`: Ablauf für den Einstieg und sichtbarer Simulationshinweis.
- `BUILD-UND-SETUP.bat`: Python 3.12, sonst 3.13. Eine Umgebung außerhalb dieser Versionen wird ersetzt. Bleibt sie nach dem Löschen liegen, bricht der Build ab. `DV_BUILD_ONLY=1` überspringt die Pause und startet das Setup nicht.
- `Build/test_integration.py`: Vertragstest für diese Batch-Regeln. Im Build-Lauf 9 passed in 2.90s.
- `Docs/START-HIER.html`: der erste Ablaufschritt nennt die gebaute Setup-EXE. Der Edge-Lauf wurde danach nicht wiederholt.
- `Control/*`: dieser Abschluss.

`Originale/` wurde nicht verändert. Die Abschlussprüfung ergab 23/23 SHA-256.

## Reproduktion

```powershell
cd C:\DVBuild
$env:DV_BUILD_ONLY = '1'
cmd /c "BUILD-UND-SETUP.bat"
```

Der Batch prüft die Originale, erzeugt bei Bedarf die 3.12-Umgebung neu, testet, baut die EXE und schreibt `Output\SHA256.txt`. Er startet das Setup nicht, solange `DV_BUILD_ONLY=1` gesetzt ist. Ein Doppelklick fragt weiterhin, ob das Setup starten soll.

Einzeltests mit der vorhandenen 3.12-Umgebung:

```powershell
cd C:\DVBuild
.\.venv\Scripts\python.exe -m pytest Trainer\tests -q
.\.venv\Scripts\python.exe -m pytest Build\test_integration.py Build\test_video.py Build\test_replays.py Build\test_gui_smoke.py -q
.\.venv\Scripts\python.exe Build\test_html.py
```

Die Trainer-Tests müssen aus einem Pfad laufen, der das Paket `trainer` findet. Der Batch startet sie im Ordner `Trainer`.

## Was der Besitzer noch tun muss

1. `C:\DVBuild\Output\DartVision-NEO-Ultimate-Setup.exe` selbst starten. Der Build hat das nicht getan.
2. Einen neuen, noch nicht vorhandenen Ordner wählen. Das Installationsprogramm lehnt einen bestehenden Ordner ab. Das Standardziel `C:\Projekte\DartVision-NEO-Ultimate` ist derzeit nicht vorhanden.
3. Ein validiertes ONNX-Modell mit dem genannten SHA-256 bereitstellen, bevor eine Android-Integration behauptet wird.
4. Die reale Abnahme an Scheibe und Kamera selbst durchführen.

## Risiken

- Der Rechner ist Windows 10, die Zielangabe ist Windows 11.
- Die Setup-EXE enthält den Kontrollstand von vor diesem Abschluss. Hash und Gate U14 stehen in `Output\SHA256.txt` und in diesem Dokument.
- Die 17 Spiele sind gespeicherte Regelabläufe, keine Android-Feldtests.
- Die Kameraszenen sind Sollabläufe.
- Field Lab ist unsigniert und bleibt eine separate Originaldatei.
