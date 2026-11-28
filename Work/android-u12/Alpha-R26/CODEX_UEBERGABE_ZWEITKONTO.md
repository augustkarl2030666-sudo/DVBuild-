# Übergabe an Codex auf anderem ChatGPT-Konto — DartVision NEO

Datum: 2026-11-22. Quelle: getrenntes DartVision NEO 0.1 Foundation Alpha. Diese Übergabe enthält einen Gradle-Download-Prüfsummen-Hotfix, aber keine Zusicherung eines erfolgreichen Android-Builds.

## Nutzerziel
Ein offlinefähiger, für Privatwohnungen geeigneter Android-Dartautomat: 1 bis 8 Spieler, Namen, 17 Spielvarianten, optische Aufstellhilfe, Scheiben- und Perspektiverkennung, geprüfte vollautomatische Dartspitzenwertung, sichere Speicherung, angenehme deutsche Offline-Stimmen; Vision ohne ARCore und optional echter ARCore-Modus. Alte DartVision-Versionen nicht verändern.

## Aktueller Stand und bewiesene Befunde
- Neue App-ID: `de.dartvision.neo.dev`, unabhängig von alten DartVision-Apps.
- Lokal bestanden waren 30 Kotlin-Logiktests und 32 statische Projektchecks. Kein erfolgreicher Android-Build und keine validierte Dartspitzenerkennung nachgewiesen.
- Windows-Buildversuch: Android SDK liegt unter `C:\Users\mir\AppData\Local\Android\Sdk`, JDK Temurin 17.0.21 gefunden; Abbruch bei Gradle 8.13 SHA-256.
- Offizielle Gradle-8.13-**bin** SHA256: `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78` (https://gradle.org/release-checksums/). Der Hotfix `tools/build-apk.ps1` verwendet diese fest verifizierte Prüfsumme und zeigt bei Mismatch erwarteten/erhaltenen Wert und Dateigröße an. SHA-Prüfung NICHT deaktivieren.
- Android SDK/Gradle-Plugins und neue Android dependencies können weitere Kompilations-/Auflösungsprobleme offenbaren. Erst bei `BUILD SUCCESSFUL` verifizierter APK von erfolgreichem Build reden.

## Start auf Windows / Codex-Desktop
1. Neuen Projektordner z.B. `C:\Projekte\DartVision-NEO-Codex` aus diesem Archiv entpacken (getrennt vom bestehenden NEO und allen Altprojekten).
2. Im anderen ChatGPT-Konto an ChatGPT Windows anmelden; Codex öffnen; `Add project` / lokales Projekt auswählen; Ordner auswählen.
3. Modus `This computer` / `Local`, nicht Cloud wählen, weil Android-SDK und angeschlossenes A55 nur lokal vorhanden sind.
4. `AGENTS.md` beachten. Zuerst `tools/build-apk.ps1` ausführen, dann Probleme reproduzieren und gezielt beheben.
5. Erst nach erfolgreichem APK-Build und Zustimmung `tools/device-smoke.ps1` verwenden. Die alte App darf nicht deinstalliert werden.

## Prüfschritte
```
Set-Location -LiteralPath 'C:\Projekte\DartVision-NEO-Codex'
Test-Path .\app\build.gradle.kts
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\build-apk.ps1
```
Bei erneutem SHA-Fehler die beiden Werte `ERWARTET` und `ERHALTEN` sowie `DATEIGROESSE` weitergeben. Von einer nicht verifizierten ZIP-Datei darf nichts ausgeführt werden.

## Offene technische Risiken
- CameraX-Preview, Bildanalyse-Koordinaten, Crop und Zoom müssen auf Gerät bestätigt werden.
- Vorerst keine echte KI-Scheiben- oder Dartspitzenerkennung, keine vollautomatische Trefferwertung.
- Echte ARCore-Kamera-Sitzung ist noch nicht implementiert; Gerätetauglichkeit prüfen.
- Speicherung/Undo und TTS müssen in Android-Instrumentation/auf Gerät geprüft werden.

## Kommunikation
Für den nahtlosen Chat-Kontext kann das vorhandene ChatGPT-Projekt gezielt mit dem zweiten Account geteilt werden; das überträgt aber nicht lokale Computerdateien und keine Konto-Anmeldedaten. Diese Datei plus Masterplan und Projektcode bilden die technische Referenz für Codex. Keine Credentials/API-Keys erforderlich, wenn Codex mit dem gewünschten ChatGPT-Konto angemeldet ist.
