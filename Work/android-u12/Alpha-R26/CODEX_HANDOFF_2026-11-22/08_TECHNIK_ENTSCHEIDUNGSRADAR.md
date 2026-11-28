# ENTSCHEIDUNGSRADAR | ALS RECHERCHEARBEIT AN CODEX
Stand 22.11.2026, noch keine finale Technologieauswahl ohne Benchmarks.

| Problem | Zu prüfende Verfahren | Test/Entscheid |
|---|---|---|
| Board im Raum finden | Klassische Konturen + trainierter Keypoint/Segmentation-Detector, OCR sekundär | Erkennung bei Licht/Winkel/Boardtyp, Verwechslungen |
| Homographie | ≥4 korrespondierende Punkte, bevorzugt viele Ring-/Segment-Keypoints, RANSAC, Residual | reprojection px / mm-Äquivalent nach Profil |
| Linsenverzerrung | Camera intrinsics/Lens distortion, kalibrierte Kameramodelle | real gemessene Randabweichung vor/nach Korrektur |
| Ringbreite | relative Geometrie, reale Farb-/Drahtkanten, sichtbare Segment-Keys | kein frei erfundener standardisierter Ring bei Kinderscheiben |
| Dartspitze | Dartpose, Schaftachse, Sichtbarkeitsmaske, zeitliche Differenz, Kontaktpunkt | Blindtest inkl. silberne Darts/Überlagerung/3D-Parallaxe |
| Würfe | stabile Pre-/Post-Frames, Statusmodell, event IDs, Abnahme/Entnahme | false throw, double book, Bounce-Out/Offscreen |
| Modell | Mobile Inference Runtime, quantization mit Accuracy-Messung, CPU/GPU/NPU | Thermik, Akku, Latenz, Lizenz und binäre Größe |
| ARCore | Verfügbarkeit + echte Session + SharedCamera oder eigenständiger Adapter | Vision weiterhin korrekt, kein Kamera-Fight |
| Audio | installierte TTS-Engines/offline Voice Pack, optional freie lizenzierte Voicemodelle | Qualität subjektiv (Testpanel), offline, kein Namen-Spam |
| Daten | SQLite/Room mit typisiertem Eventlog, transactions, migration tests | Crash während Commit/Undo/Spielerwechsel |
| UX | stateful Live-Aufstellguide, Preview ohne unerwarteten Crop, absolute Layout-Koord. | Spielabend ohne Handykontakt, klarer Error-/Recovery-Pfad |

**Auswahlkriterium:** reproduzierbare reale Genauigkeit und No-Touch-Bedienung bei kostenloser Offline-Nutzung. Nicht die neuesten Bibliotheken automatisch übernehmen: stabile kompatible Versionen und Tests bevorzugen.
