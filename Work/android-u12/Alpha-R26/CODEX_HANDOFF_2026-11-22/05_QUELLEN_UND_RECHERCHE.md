# PRIMÄRQUELLEN, FORSCHUNGSREGISTER UND ENTSCHEIDUNGEN
**Recherche-Stichtag:** 2026-11-22. Webinhalte wurden zum Stichtag nachgeschlagen; nicht als dauerhaft aktuelle Versionsnummern übernehmen. URLs sind Quellen, **keine automatischen Installationsbefehle**. Drittcode vor Nutzung Lizenz/Sicherheit prüfen.

## A. Offiziell dokumentierte technische Fakten

| Thema | URL | Fakt / Verwendung | Wichtige Grenze |
|---|---|---|---|
| CameraX Bild-/UI-Matrix | https://developer.android.com/media/camera/camerax/transform-output | `ImageAnalysis`- und Preview-Transformationen müssen dieselbe Crop-/Rotationsebene haben | Falsche Viewport-Koordinaten führen zu falschem Scoring |
| CameraX ImageAnalysis | https://developer.android.com/media/camera/camerax/analyze | Backpressure/Analyzer/ImageProxy, real time | Frames close/Entkopplung, kein endloses Buffering |
| CameraX ViewPort | https://developer.android.com/reference/androidx/camera/core/ViewPort | konsistente Sensor-Teilbilder für UseCases | `FIT_CENTER` im UI allein beweist keine identischen Bildkoordinaten |
| Kamera-Konfiguration | https://developer.android.com/media/camera/camerax/configuration | geräteabhängige Auflösung/UseCase-Zuschnitt | Pixel- und Zoom-Nachweis auf Gerät nötig |
| ARCore optional | https://developers.google.com/ar/develop/java/enable-arcore | ARCore-Verfügbarkeit prüfen, benötigte Installation anstoßen, vor Session prüfen | nicht alle Geräte, Play Services AR separat |
| ARCore SharedCamera | https://developers.google.com/ar/develop/java/camera-sharing | ARCore/Camera2 teilen Kamera mit definierter API | **nicht** unbesehen CameraX und ARCore gleichzeitig Kamera öffnen |
| ARCore Liste | https://developers.google.com/ar/devices/ | Samsung Galaxy A55 5G mit Depth API gelistet | Depth bedeutet nicht millimetergenaue Dartspitzenmessung |
| ML Kit Text Recognition | https://developers.google.com/ml-kit/vision/text-recognition/v2/android | bundelbarer Latein-OCR-Pfad offline | OCR-Zahlen allein nicht genug für unbekannte Scheiben |
| OpenCV RANSAC | https://docs.opencv.org/3.4.17/javadoc/org/opencv/calib3d/Calib3d.html | `findHomography()`/robuste geometrische Ausreißerprüfung | Homographie entzerrt **eine Ebene**, nicht den 3D-Schaft |
| Android Speech Voice | https://developer.android.com/reference/android/speech/tts/Voice | `isNetworkConnectionRequired()` für Offline-Stimmen | natürliche Stimme hängt von Engine/Paket ab |
| Android TTS | https://developer.android.com/reference/android/speech/tts/TextToSpeech | Stimmenauswahl/Async/Audioqueue | `QUEUE_ADD` alleine garantiert keinen einmaligen Turnnamen |
| Datenbankmigration | https://developer.android.com/training/data-storage/room/migrating-db-versions | Schema-Export, Migrations-Tests | destruktive Fallbacks dürfen keine Daten löschen |
| Gradle Prüfsummen | https://gradle.org/release-checksums/ | 8.13 bin SHA256 `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78` | Wert gilt exakt für 8.13-bin, nicht beliebige Distribution |
| Android SDK ADB | https://developer.android.com/tools/adb | USB-/Emulator Debugging, Install/Logs | reale Gerätedaten nicht löschen |
| Emulator CLI | https://developer.android.com/studio/run/emulator-commandline | reproduzierbare AVD-Starts | Emulator allein ist kein echter Kamera-Beweis |
| Codex Windows Sandbox | https://openai.com/index/building-codex-windows-sandbox/ | lokale Isolation und Workspace-Rechte | vorab erteilte Freigabe hebt Systemfreigaben nicht auf |
| OpenAI Datenexport | https://help.openai.com/de-de/articles/7260999-exporting-your-chatgpt-history-and-data | Wort-für-Wort-Chatdaten können offiziell exportiert werden | Export enthält auch persönliche Daten, vor Import prüfen |

## B. Primärforschung: DeepDarts (2021)
Titel: **McNally et al., DeepDarts: Modeling Keypoints as Objects for Automatic Scorekeeping in Darts Using a Single Camera**, CVPR Workshops 2021.
Quelle: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/html/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.html
PDF: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/papers/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.pdf
**Fakten:** Modell erkennt Dart- und Kalibrierungspunkte; auf frontalem Bilddatensatz mit ungefähr 15.000 Bildern korrekte Gesamtpunktzahl in 94,7% der Testbilder; im erheblich schwierigeren Datensatz mit 830 Trainingsbildern aus verschiedenen Perspektiven 84,0% Testgenauigkeit. **Nicht:** DartVision-Messergebnisse; nicht gleichbedeutend mit durchgehender fehlerfreier Livepartie; Modell-/Datensatzlizenz gesondert prüfen.

## C. Aktueller Stand November 2026 – praxisnahe Alternativen als Vergleich, keine ungeprüften Dependencies
1. **2026 – Optical Flow + Kalman Dart Trajectory** (online 23.10.2026): https://journals.sagepub.com/doi/full/10.3233/FAIA260875 . Vom Artikel behauptete Genauigkeit 77,02% bei Trajektorienabschätzung an einer konkreten Raspberry-Pi-Single-Camera-Anordnung; **kein** Beleg für DartVision-Feldwertung. Ansatz zur Untersuchung zeitlicher Filterung, nicht voreilig übernehmen.
2. **Dart Scorer (Leuphana-Minor-AI, GitHub)**: https://github.com/Leuphana-Minor-AI/Dart_Scorer . Projektdokumentation beschreibt automatische Wire-/Double-Ring-Kalibrierung anhand mehrerer Punkte, Homographie, YOLO-Dartdetection, Bewegungserkennung und Unsicherheit. Eigenangaben/Quellprüfung nötig; Kamera-/Laptop-Konfiguration nicht notwendigerweise Smartphone-only.
3. **ThrowVision (GitHub)**: https://github.com/kashiwagiren/ThrowVision . Dokumentiert verschiedene Kameras, stateful `WAIT → MOTION → STABLE → DART → TAKEOUT`, Dartspitzenverfeinerung, Bildprofilabgleich; **Mehrkameraansatz darf DartVision nicht zur Pflicht werden.** Lizenz und tatsächliche Modellgewichte prüfen.
4. **Darts Counter (GitHub, Smartphonebrowser)**: https://github.com/Gleinkaa/darts-counter . Dokumentiert 1-Kamera-Differenz-/Schaftlinien-Ansatz, jedoch vier manuelle Kalibrierpunkte und wesentliche Grenzen bei verdeckten Tips/Abprallern. Eigenangegebene Resultate überwiegend synthetisch; für uns algorithmische Referenz, **nicht** akzeptiertes finales UX.
5. **InstaDarts (GitHub)**: https://github.com/Instadarts/instadarts . Dokumentiert Open-Source-KI-Dartwertung via Smartphone, AGPL-3.0. Architekturreferenz; Übernahme von AGPL-Code nur nach Lizenzfolgenprüfung (starkes Copyleft).
6. **Single-Camera Darts Prototype (GitHub)**: https://github.com/LucasYaskowich/Darts . Dokumentiert mit Keypoints (5/16) und Homographie; Referenz für reichhaltigere Landmarken und synthetische Datenerzeugung.

Hinweis: öffentliche Repo-READMEs sind **Selbstauskünfte** der Projekte, keine unabhängigen wissenschaftlichen Benchmarks. Bei Nutzung von Gewichten/Trainingsdaten Open Source/Lizenz und Provenienz nachprüfen; keine Daten fremder Entwickler einfach übernehmen.

## D. Forschungshypothesen für unsere Implementation (noch nicht gemessen)
- Geometrie: Keypoints/Segmente + RANSAC auf einer planar lokalisierten Scheibe, relative Ringkoordinaten je geprüftem Profil; zusätzliche Objektivkorrektur und adaptives Unsicherheitsband nahe Drähten.
- Tip: neue Bewegung + stabiles Nachher-Bild, Dart-/Schaftdetektor + Endpunkt/Boardoberflächenkontakt; Planar-Parallaxe herausragender Darts separat behandeln.
- No-touch: State Machine `EMPTY→READY→IN_FLIGHT→IMPACT_CANDIDATE→STABLE→TIP_VERIFIED→COMMIT→AWAIT_NEXT` und nach drei Würfen `AWAIT_REMOVAL→EMPTY_VERIFIED→SWITCH`. Fehlwurf/Bounce/Offscreen bleiben eigener evidenzbasierter Pfad.
- Positionierung: dynamische Suchansicht mit vollständigem Bild vor Zoom, dann Schärfe/Licht/Perspektive/Ringauflösung prüfen, keine Dialogschleife.
- AR: nur wenn Geräte-/SharedCamera-/Leistungs-E2E-Tests einsetzbar, **nicht** als Garantie besserer Scores. Derselbe Scoring-Code.
- Modell: `CPU/GPU/NPU` und offlinefähige, lizenzgeprüfte Mobile-Runtime nur nach Benchmark auf Zielhardware; kein pauschal „neuestes Modell = bestes Modell“.
- Datensatz: reale unabhängige Räume/Geräte/Boards/Aufstellwinkel train/val/test trennen, Randzonen und verdeckte Dartspitzen absichtlich überrepräsentieren; synthetische Ergänzungen nicht als Realtest ausweisen.

## E. Sorgfalt bei „neuestem Stand“
Nicht nur Bibliotheksdatum prüfen. Unterschiede: Veröffentlichungszeitpunkt, experimenteller Aufbau, reale Testdaten, Datensatz-Bias, Laufzeit auf einem A55, Quelloffenheit und reale Lizenzen. Nicht 100% Treffer versprechen. Für jede wichtige technische Entscheidung eine ADR-Datei (`docs/decisions/ADR-NNN.md`) mit Primärquelle, Datum, Messdaten, Grund, Alternativen, Rollback anlegen.
