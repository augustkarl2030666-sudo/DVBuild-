# DARTVISION LIVE → NEO | PROJEKTCHRONIK MIT LINKS
**Zeitstand:** 22.11.2026 | **WICHTIGE OFFENLEGUNG:** Dies ist eine ausführliche, aus den zugänglichen Gesprächsbeiträgen und Original-Projektdateien rekonstruierte **inhaltliche Chronik**, **KEIN wortgetreuer Voll-Export sämtlicher Chatnachrichten**. Zitate sind nur dann als wörtlich gekennzeichnet, wenn sie aus dem vorliegenden Chat stammen. Nicht zugängliche Nachrichten werden nicht erfunden.

Für eine echte vollständige wortgetreue Kopie **selbst** ChatGPT-Datenexport in altem Account anfordern:
https://help.openai.com/de-de/articles/7260999-exporting-your-chatgpt-history-and-data
Darin sind die exportierten Unterhaltungen typischerweise als JSON enthalten, ältere Formate ggf. als `chat.html`. Nur den einschlägigen DartVision-Chat nach lokaler Datenschutzprüfung in den Projektordner übernehmen. **Kein öffentliches Teilen** nötig und keine Zugangsdaten exportieren.

## Zeitleiste und bestätigte Benutzerentscheidungen

### Ursprung – DartVision LIVE 0.2/0.3
- Android-Dartautomaten-App auf Samsung Galaxy A55, Kotlin/CameraX, visuelles Vorbild realer Dartautomat Karella E-Master, Dartscheibe **ist das reale Kamerabild**, nur die äußere Automatenoberfläche wird gezeichnet.
- Ursprünglicher Wunsch: gesamter Smartphone-Bildschirm ohne bewegliche Scrollposition, da sonst Kalibrierung scheitert.
- Test am Nutzer-Windows: 0.3 APK wurde gebaut (`BUILD SUCCESSFUL`, historischer Nachweis). Deutsch-TTS/Kamera wurden auf Nutzergerät getestet. Fehler: Speicher/Undo nach Neustart; schmale Double-/Triple-Ringe manuell schwer zu kalibrieren. Kein nachgewiesener autonomer Scoringbetrieb.

### 0.4 – Kalibrierung und Speicherfix
- Manuelle bestätigte Kalibrierpunkte, quadratische Kamerafläche, Speicherkorrektur; weiterhin zu viele Handgriffe.
- Historischer Google Drive ZIP-Link: https://drive.google.com/file/d/1w1VE8dvkqmajcWlfgGDsHM6rzULKu8y9/view?usp=drivesdk

### 0.5 / Masterplan Revision 3 – neuer No-Touch-Ansatz
- Der Nutzer verlangt Karella-inspirierten Echt-Automatenstil, automatische Dartwertung aus schräg positioniertem Smartphone auf Tisch/Hocker, offline ohne zusätzliche Hardware, Spieler nur über **eingetippte** Namen, Party-/Moderator-Ansagen, Speicherung und Testnachweise.
- R3-Masterplan (lokale Referenz im Paket): `reference-only/DartVision_LIVE_0_5_ULTIMATIVER_GESAMTMASTERPLAN_R3.md`.
- Drive-Plan: https://docs.google.com/document/d/1zMfszJA70EBoYqLDGXH0XsKh6NT8M7x7/edit?usp=drivesdk&ouid=110524334568031285289&rtpof=true&sd=true
- Alpha ZIP: https://drive.google.com/file/d/1Xs6pcsULXToVYB53XXh0Kcs5LTHWULL_/view?usp=drivesdk
- 0.5 vorhandene Teile: fester Bildschirm, `GameJournal`, `VisitCoordinator`-Logik, CameraQualityAnalyzer, Stimmenauswahl. Automatisches Tip-Modell noch nicht verbunden; Marktfreigabe ROT.

### 0.6 – Automatische Kalibrierung und Perspektive
- Nutzer kritisiert manuelle Kalibrierung; verlangt in dieser Reihenfolge: 1–8 Spieler → Namen → Spielart → Automatenansicht → Kamera hinstellen → automatische Scheibenerkennung/Zoom/Ringe/Felder → Punkte. Namen nicht vor jedem Wurf, nur bei Spielerwechsel; natürlichere auswählbare deutsche Stimmen, dunkle lesbare Eingabefelder.
- Weitere Anforderung „denk an die positionsverzehrung“: schräg von Seite/unten, Homographie, lokale Bildauflösung und Prüfung der Doppel-/Triple-Ringbreite; Messungen synthetisch, keine echte Hardware-Garantie.
- 0.6 ZIP: https://drive.google.com/file/d/1VAjNSG4GJAnueIBasmgOIXs8A3E0IUOP/view?usp=drivesdk

### 0.7 / Masterplan R4 – visuelle Kamerapositionierung
- Nutzer will **vor** Kalibrierung eine Live-Simulation, die die korrekte Position zeigt, ohne wiederholte Abbrüche und Fehlermeldungen.
- Entscheidung: vollständige Suchansicht (zunächst `FIT_CENTER`), Board-Kandidatensuche, Live-Kreis/-Pfeil, verständliche Einzelanweisung, Stabilität, Geometrieprüfung, reale Kalibrierungsfreigabe getrennt.
- R4 lokal: `reference-only/DartVision_LIVE_0_7_ULTIMATIVER_UMBAUPLAN_POSITIONIERUNG_R4.md`.
- R4 Drive: https://docs.google.com/document/d/19FrZwQy18jvdgUGG4bybVJ0Q-lV_s--0/edit?usp=drivesdk&ouid=110524334568031285289&rtpof=true&sd=true
- 0.7 ZIP: https://drive.google.com/file/d/19H6ReWq2_j1_HQzKyHWpu59ajK2fh6Hl/view?usp=drivesdk
- Status: PositionGuide/Heuristiken und Overlay-Grundlage synthetisch getestet, keine unabhängige Erkennungsgüte.

### 0.8 – wechselnde Wohnungen und unterschiedlich große/artige Dartscheiben
- Nutzer stellt klar: verschiedene Wohnzimmer, Kamerastellungen, Scheibengrößen; auch preiswerte Freizeit- und Kinderscheiben; keine Profi-Turnierkonfiguration voraussetzen.
- Architekturentscheidung: normierte Ringgeometrie, echte Profilprüfung; Standard-20-Segmente zuerst, andere Soft-/Magnet-/Klett-Scheiben nur mit jeweils geprüftem Profil; keine unsichere Standardwertung im falschen Schema.
- 0.8 ZIP: https://drive.google.com/file/d/1mJtw0GzYPX6Q5dtYCCohfidTVKh6RInm/view?usp=drivesdk
- Historisch 117/117 Kotlin und 55/55 statische Checks berichtet, **keine** validierten realen Kamera-Treffermessungen.

### AR-Diskussion
- Nutzer will **beides** auswählbar: Vision-Modus mit Kamera/AR-ähnlichem 2D-Raster **ohne ARCore**; echten ARCore-Modus, wenn Smartphone unterstützt; `Automatisch` als Default.
- Samsung Galaxy A55 5G: offiziell ARCore-kompatibel, Depth API gelistet: https://developers.google.com/ar/devices/
- ARCore Shared Camera ist kein einfacher `CameraX`-Schalter: https://developers.google.com/ar/develop/java/camera-sharing
- ARCore optional: https://developers.google.com/ar/develop/java/enable-arcore
- Gleiche Game-Engine/DB in beiden Pfaden, ohne versteckte Neuwertung bei Moduswechsel.

### Komplettneubau und NEO-R1
- Nutzer will gesamten funktionalen und technischen Aufbau doppelt prüfen und anschließend unabhängig **von Grund auf** neu aufbauen, nicht in alte `MainActivity` hineinschreiben.
- Neuer NEO-Masterplan R1 lokal: `docs/MASTERPLAN_NEUAUFBAU_R1.md`.
- Drive: https://docs.google.com/document/d/17_YBtsyDakuSP3fRfPfAGanlb7iRWB6P/edit?usp=drivesdk&ouid=110524334568031285289&rtpof=true&sd=true
- NEO 0.1 Foundation Alpha: getrennte App-ID `de.dartvision.neo.dev`; neue UI, Kotlin-Engine, EventStore, Kamera/TTS-Grundlage. 30/30 JVM, 32/32 statische Checks nur lokal.
- NEO 0.1 ZIP: https://drive.google.com/file/d/1g84HNzlh_7LzaegLOHYvHLbyMb4hFclH/view?usp=drivesdk

### Windows-Fehler, Hotfix, zweites ChatGPT-/Codex-Konto
- Nutzer-PowerShell: `Set-Location 'C:\Projekte\DartVision-NEO'`, `Test-Path .\app\build.gradle.kts` → `True`; `build-apk.ps1` sah Android-SDK `C:\Users\mir\AppData\Local\Android\Sdk`, Temurin JDK `17.0.21`; Gradle 8.13 SHA-256-Mismatch, **kein APK-Build**.
- Die korrigierte Builddatei prüft offizielle Gradle-8.13-Binär-Prüfsumme `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78`:
  https://gradle.org/release-checksums/
- Basispaket Hotfix: `DartVision_NEO_0_1_1_CODEX_HANDOFF_GRADLE_FIX.zip` (bereits lokal in dieses vollständige Paket eingearbeitet). Bis dato kein nachgewiesener erfolgreicher Windows-APK-Build der NEO-Version.
- Benutzer hat zweites ChatGPT-Konto mit Codex/Work-Kontingent; will in **Codex Local auf Windows** mit Werkzeugdownloads/Android-SDK/ADB/Emulator arbeiten. Keine öffentliche Projektfreigabe, lokale ZIP-Übergabe statt Chat-Sharing.

## Wichtigster Produktvertrag aus allen Gesprächen
**Ein schöner Abend mit der Gesellschaft**: Das Smartphone steht stabil, die App kalibriert und wertet selbst, ohne laufende Berührung. Spieleranzahl/Namen/Spielwahl am Anfang, Sprachansage beim Wechsel statt vor jedem Dart, schöne verständliche Automatenansicht. Sowohl Vision ohne AR als auch optional echter AR-Modus. Schutz der gespeicherten Partie bei Kameraverrutschen. Ohne ständige Wiederholung fehlgeschlagener Kalibrierungsdialoge.

## Links zur ursprünglichen technischen Basis
- Kamera/Koordinaten: https://developer.android.com/media/camera/camerax/transform-output
- CameraX ViewPort: https://developer.android.com/reference/androidx/camera/core/ViewPort
- CameraX Analyse: https://developer.android.com/media/camera/camerax/analyze
- AR Optional: https://developers.google.com/ar/develop/java/enable-arcore
- ARCore SharedCamera: https://developers.google.com/ar/develop/java/camera-sharing
- DeepDarts (CVPR2021): https://openaccess.thecvf.com/content/CVPR2021W/CVSports/html/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.html
- ML Kit Offline OCR: https://developers.google.com/ml-kit/vision/text-recognition/v2/android
- Android TTS: https://developer.android.com/reference/android/speech/tts/TextToSpeech
- Datenmigration: https://developer.android.com/training/data-storage/room/migrating-db-versions
- Gradle Checksums: https://gradle.org/release-checksums/

**Schlussfolgerung:** Originalentscheidungen vollständig in Dokumenten, Links und Versionen übertragen, aber KEINE wortgetreue Kompletttranskription; für diese ist der offizielle ChatGPT-Export notwendig. Bei Widerspruch hat `03_UNVERAENDERLICHER_PRODUKTVERTRAG.md` Vorrang vor alten Alpha-Implementierungen, nicht vor der Realität der API/Physik.
