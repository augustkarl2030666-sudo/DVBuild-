# DARTVISION NEO | START HIER | Codex-Zweitkonto
**Stichtag:** 22.11.2026 | **Stand:** ausführliches Handoff, kein verifiziertes autonomes Dart-Scoring | **Release:** ROT

## 1. Ein einziger Startauftrag
Öffne in **Codex Local / This computer** genau diesen Projektordner. Lies zuerst `AGENTS.md`, danach
`CODEX_HANDOFF_2026-11-22/01_ULTIMATIVER_CODEX_MASTERPROMPT.md`, `02_ZIELVERFOLGUNGS_LOOP.md`,
`03_UNVERAENDERLICHER_PRODUKTVERTRAG.md`, `04_CHAT_CHRONIK_LINKS.md`, `05_QUELLEN_UND_RECHERCHE.md`,
`06_GESAMT_INTEGRATION_UND_TESTMATRIX.md`, `docs/MASTERPLAN_NEUAUFBAU_R1.md`, `README.md`, `RELEASE_GATES.md`.

**Kopierbarer Kurzbefehl für den Codex-Chat:**
> Übernimm das DartVision-NEO-Projekt aus diesem lokalen Ordner. Lies AGENTS.md und alle Dateien in CODEX_HANDOFF_2026-11-22 in der dort festgelegten Reihenfolge vollständig. Der Produktvertrag ist eingefroren. Du hast Freigabe für kostenloses, sicherheitsgeprüftes Herunterladen/Installieren aller im Projekt benötigten Entwicklungswerkzeuge und für lokale Builds, Emulatoren und reproduzierbare Tests. Arbeite ausschließlich in diesem Projekt, niemals in anderen Repositories. Stelle zuerst den Windows-APK-Build her und arbeite danach selbständig den dokumentierten Zielverfolgungsloop mit echten Nachweisen ab. Kein Git-Push, keine kostenpflichtigen Dienste und keine stillschweigende Änderung des vollautomatischen, möglichst berührungsfreien Spielerlebnisses. Melde jedes Gate als PASS, FAIL oder OPEN mit überprüfbarer Evidenz. Starte jetzt mit Bestandsaufnahme und Build.

## 2. Welches Projekt ist das?
- Dieses ZIP enthält den **wirklichen Quellstand NEO 0.1.1** als lokalen Ausgangspunkt, mit `app/`, `engine/`, `tools/`, `docs/`.
- Die alte Anwendung DartVision LIVE 0.2–0.8 ist nicht umzubauen. Ihr Code ist nur im Archiv unter `reference-only/` als Vergleichsquelle enthalten.
- NEO besitzt `applicationId=de.dartvision.neo.dev`, derzeit nur Alpha-Funktionalität.
- `AGENTS.md` ist die für Codex bindende lokale Arbeitsregeldatei.
- `tracking/ZIELE_STATUS.json` und `tracking/ENTWICKLUNGSPROTOKOLL.md` sind die kontrollierten Fortschrittsdateien.
- `python tools/codex_gate_check.py` zeigt den Status und verhindert unbelegte PASS-Markierungen.

## 3. Erster Windows-Auftrag
```powershell
Set-Location -LiteralPath 'C:\Projekte\DartVision-NEO-Codex-Ultimate'
Test-Path .\app\build.gradle.kts
python .\tools\codex_gate_check.py
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\build-apk.ps1
```
Danach Gradle-/Android-Fehler reparieren, erneut bauen, Testprotokolle mit Gerät/Buildhash erstellen.
Kein APK-Build ist in dieser Übergabe als erfolgreich ausgewiesen. Echte USB-Gerätetests hängen vom verbundenen und freigegebenen Smartphone ab.

## 4. Keine öffentliche Chat-Freigabe nötig
Das lokale ZIP plus die Handoff-Dokumente reichen zum Beginnen. Die chronologische Zusammenstellung ist **kein wörtlicher Export** aller Nachrichten. Wer einen Wort-für-Wort-Verlauf benötigt: in ChatGPT `Einstellungen → Datenkontrollen → Daten exportieren`; offizielle Anleitung: https://help.openai.com/de-de/articles/7260999-exporting-your-chatgpt-history-and-data .

## 5. Schutz
Die ausdrücklich erlaubten Downloads sind **keine Erlaubnis**, an anderen Repositories zu arbeiten, Geld auszugeben, gespeicherte Daten zu löschen, Sicherheitsprüfungen zu deaktivieren oder Zugangsdaten zu exfiltrieren. Dialoge/Schutzmechanismen der Codex-Umgebung werden respektiert.
