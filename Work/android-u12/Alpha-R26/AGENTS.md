# DartVision NEO — Codex-Arbeitsregeln

## Geltungsbereich und Schutz
- Arbeitswurzel ist ausschließlich dieses DartVision-NEO-Projekt. Keine Änderungen an DartVision LIVE 0.2–0.8, NEXO, Cloud Superbrain, Manager-System oder anderen Ordnern/Repos.
- Niemals ohne ausdrückliche Benutzerfreigabe pushen, Dateien anderer Projekte löschen, alte DartVision-Apps deinstallieren, Android-App-Daten bereinigen oder Projekte/Accounts verbinden.
- Wenn neue Tools oder Pakete benötigt werden: aus offiziellen Quellen beziehen, Versions-/SHA-256-Prüfung beibehalten, Änderungen und Lizenz dokumentieren. Keine bezahlten Dienste aktivieren.
- Keine sensiblen Zugangsdaten in Dateien/Logs oder Chat kopieren. Gerätetest nur mit Zustimmung.

## Realer Stand
- Dies ist **DartVision NEO 0.1 Foundation Alpha** mit dem Hotfix für die Gradle-Prüfung. Keine fertige automatische Punktewertung.
- Im Quellcode sind Setup, Kamera-Vorschau, Spielansicht, regelbasierte Engine, SQLite-Spieljournal und TTS-Grundlage vorgesehen. Der echte Android-Build ist noch NICHT als erfolgreich nachgewiesen.
- ARCore: nur Unterstützung/Verfügbarkeit geprüft; kein echter ARCore-Livekameramodus. Dartspitzenerkennung: nicht vorhanden/verifiziert. Keine gegenteiligen Release-Aussagen.
- Bekannter Windows-Buildabbruch: SHA-256-Vergleich des Gradle-8.13-Downloads. Das Buildskript nutzt jetzt den unabhängig auf https://gradle.org/release-checksums/ veröffentlichten SHA-256-Wert. Bei erneuter Abweichung Download/Netzwerk untersuchen, niemals Prüfsumme ausschalten.

## Arbeitsreihenfolge
1. Lies README.md, docs/ARCHITEKTUR.md, docs/MASTERPLAN_NEUAUFBAU_R1.md und RELEASE_GATES.md. Verifiziere den tatsächlichen Quellstand, keine Annahmen.
2. Stelle über Windows + JDK 17 + Android SDK 36 + Gradle 8.13 den reproduzierbaren Build her. Behebe sämtliche Kompilations- und Unit-Testfehler. Notiere exakte Befehle, Ausgaben und APK-SHA256.
3. Starte eine Debug-APK zuerst mit Emulator, dann nach Freigabe auf verbundenem Samsung. Führe einen echten Smoke-Test von Navigation, Kamera, Speicher/Undo und TTS durch. Bei fehlendem Gerät nicht als erfolgreich melden.
4. Implementiere in kleinen, testbaren Modulen Vision-Kamerapfad, echte Scheibenerkennung, Kalibrierung und schließlich Dartspitzenerkennung. Prüfe jedes Release-Gate. Nutze echte Daten, keine erfundenen Erkennungsquoten.
5. Ergänze später echten optionalen ARCore-Modus. Vision ohne ARCore bleibt lauffähig; beide Kameramodi liefern Daten an exakt dieselbe Scoring-Engine. Andere Dartboard-Typen nur mit nachgewiesenem Profil.
6. Bewahre Spielerdaten. Keine unerwarteten App-ID-Wechsel oder Deinstallationen. Keine automatischen Punktebuchungen ohne echten, überprüften Trefferbeweis.

## Dokumentation
- Pro Änderung: betroffene Dateien, Testbefehl, Testausgabe und offene Risiken.
- Release-Status bleibt ROT, bis reale Geräte-, Kamera- und Dartwurftests belegt sind.


## ULTIMATE-HANDOFF-ADDENDUM – 2026-11-22 (verbindlich)
- Lies vor jeder Änderung vollständig `CODEX_HANDOFF_2026-11-22/01_ULTIMATIVER_CODEX_MASTERPROMPT.md`, `02_ZIELVERFOLGUNGS_LOOP.md`, `03_UNVERAENDERLICHER_PRODUKTVERTRAG.md` und `tracking/ZIELE_STATUS.json`.
- **PRODUKTKONZEPT EINGEFROREN:** selbständiger, möglichst berührungsfreier Wohnzimmer-Dartabend, 1–8 Spieler, 17 Modi, Vision ohne ARCore plus optional echter ARCore, Live-Positionierung, automatische Kalibrierung und echte nachgewiesene Dartwertung. Kein Ersatz durch verpflichtende manuelle Treffer.
- Benutzer erlaubt eigenständige kostenlose offizielle Werkzeug-Downloads/Installationen und lokale Builds/Emulator/Projekt-Tests; vorher Lizenz, Signatur/SHA und Quellvertrauen prüfen; keine Zahlungen, kein Sicherheits-Bypass, keine Änderung fremder Projekte, kein Git-Push oder Löschen alter Apps. Laufzeit-/Systemfreigaben respektieren.
- Fortschrittsloop und Evidenzpflicht ausführen; `python tools/codex_gate_check.py` nutzen. Produktänderungen erfordern explizite schriftliche Freigabe.
- Der historische Chat in `04_CHAT_CHRONIK_LINKS.md` ist eine quellenbasierte Chronik, KEIN wörtlicher Voll-Export.
