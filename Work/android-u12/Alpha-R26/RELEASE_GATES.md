# DartVision NEO – unabhängige Release-Gates

**Stand: 24.11.2026 · RELEASE ROT.** Eine bestandene Quellcode- oder synthetische Prüfung ist keine Marktfreigabe.

| Gate | Nachweis notwendig | Status |
|---|---|---|
| H01 | Regel-Engine auf JVM kompiliert | PASS lokal |
| H02 | Neue Homographie, normalisierte Geometrie, Idempotenz-Policy | PASS synthetisch |
| H03 | Vollständige Android-APK kompilierbar | PASS Windows, 142 JVM-Tests und signierte Debug-APK. [Build-Beleg](evidence/2026-11-24/build-142603-322050/receipt.json) |
| H04 | Spielstand, Wiederherstellung, Undo im Android-Gerätetest | Emulator PASS mit 53 ausgeführten Tests und belegten Smokes für Entwurf, Neustart, Undo und Kameraverweigerung. Physisches Gerät OFFEN. [Testbelege](evidence/2026-11-24/return-after-camera-cover-cycle/CYCLE_REPORT.md) |
| H05 | Kamera/Zoom/Torch auf realen Geräten | OFFEN |
| H06 | Aufstellhilfe auf verschiedenen Bildschirmen und Blickwinkeln | OFFEN |
| H07 | Automatische Erkennung und Kalibrierung von 20-Segment-Standardscheiben mit unterschiedlichen physischen Durchmessern | Ein vollständiger Vorschlag aus 20 unveränderten Dartscribe-Bildern mit 80 geprüften Kreuzungen. Stabile CameraX-Kalibrierung, Vorschauprojektion und Wiederherstellung nach vollständiger Abdeckung im Emulator belegt. Physische Abnahme unterschiedlicher Größen OFFEN. [Bild- und Kamerabelege](evidence/2026-11-24/refined-board-region-cycle/CYCLE_REPORT.md) · [Abdeckungsversuch](evidence/2026-11-24/camera-occlusion-cycle/CYCLE_REPORT.md) |
| H08 | Echte, trainierte Dartspitzen-KI und Ground Truth | Lokale Bildfolgen, Kontaktpunkt-Annotierung und ein getrenntes trainiertes Versuchsmodell sind belegt. Unabhängige reale Kontaktpunkte und die Integration eines validierten Modells in die App bleiben OFFEN. [Lokale Prüfschnittstelle](evidence/2026-11-24/contact-review-cycle/CYCLE_REPORT.md) · [Modellversuch](evidence/2026-11-24/rectified-contact-ranker-cycle/CYCLE_REPORT.md) |
| H09 | Vollautomatische Treffer und Spielerwechsel | Zwei Emulatordurchläufe erfassten die optische Rückkehr zu derselben Referenz nach vollständiger Abdeckung und neuer Kalibrierung. Validierte Treffer, physische Pfeilentnahme und selbständige Spielerwechsel bleiben OFFEN. [Kameraversuch](evidence/2026-11-24/return-after-camera-cover-cycle/CYCLE_REPORT.md) |
| H10 | ARCore Session und Vision-Fallback | NICHT IMPLEMENTIERT |
| H11 | 17 Modi mit Referenzregeln auf Gerät | OFFEN |
| H12 | TTS, Stimmenauswahl und Namen genau einmal pro Wechsel | Deutsche Offline-Synthese, drei Ansageprofile und die wählbare eSpeak-Engine sind im Emulator belegt. Physische Hörprobe und autonome Spielerwechsel OFFEN. [Engine-Auswahl](evidence/2026-11-24/speech-engine-selection-cycle/CYCLE_REPORT.md) · [Ansageprofile](evidence/2026-11-24/speech-profiles-cycle/CYCLE_REPORT.md) |
| H13 | Adaptive Darstellung, Navigation, Screenreader | OFFEN am Gerät |
| H14 | Datenschutz, Lizenzen und Langzeittest | OFFEN |
| H15 | Signiertes AAB, Marktanforderungen, Storefreigabe | OFFEN |

Jedes reale Gate benötigt Gerät/OS, APK-Hash, Testfälle, Zeitpunkt, Testergebnis. Skript `tools/release-gate.ps1` meldet ausdrücklich **ROT**, auch wenn eine APK kompiliert.
