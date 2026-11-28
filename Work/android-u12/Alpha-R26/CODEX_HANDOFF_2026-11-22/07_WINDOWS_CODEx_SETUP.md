# WINDOWS / ZWEITES KONTO | CODEx STARTANLEITUNG

1. Dieses vollständige ZIP auf Windows herunterladen; in einen **NEUEN** Ordner entpacken: `C:\Projekte\DartVision-NEO-Codex-Ultimate` (enthält direkt `app/`, `engine/`, `AGENTS.md`, `CODEX_HANDOFF_2026-11-22/`). Nicht alte NEO-Dateien ersetzen.
2. Codex/ChatGPT-Windows-App starten und auf dem zweiten ChatGPT-Konto anmelden. **Codex Local / This computer** wählen, nicht Cloud Work, wenn Java/Android SDK/USB-Samsung benutzt werden sollen.
3. In Codex den Ordner `C:\Projekte\DartVision-NEO-Codex-Ultimate` öffnen. Als Startnachricht den Kurzbefehl aus `START_HIER.md` einfügen oder sagen: `Lies 01_ULTIMATIVER_CODEX_MASTERPROMPT.md und starte den ZIELVERFOLGUNGS_LOOP`.
4. Tools: Fehlendes Android-SDK/Build Tools/Platform Tools/Gradle/Emulator darf Codex im Rahmen des Konzeptvertrags aus offiziellen Quellen selbständig installieren, ohne deine wiederholte Genehmigung des Arbeitsauftrags. Die Software kann trotzdem System-Freigaben verlangen.
5. Ersten Build ansehen: `powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\build-apk.ps1`. Bei SHA-Fehler keine Checksums deaktivieren. Ergebnis samt `evidence/windows-build.log` dokumentieren.
6. Emulator-Smoke und Instrumentation, dann das **separate** `de.dartvision.neo.dev` auf freigegebenem A55 testen. Alte DartVision-App nicht löschen.
7. Regelmäßig `python .\tools\codex_gate_check.py` und `tracking/ENTWICKLUNGSPROTOKOLL.md` ansehen. Nur tatsächlich belegte Gates können PASS werden.

**Projektfreigabe:** Kein öffentliches Teilen notwendig. Diese ZIP-Datei enthält Projektcode und Kontextchronik. Der volle Originalchat ist nur über ChatGPT-Datenexport erhältlich (siehe `04_CHAT_CHRONIK_LINKS.md`).

**Codex Grenzen:** Exakte UI/Tool-Namen können je nach App-Version und Kontoplan abweichen. Wenn keine lokale Computer-/Terminalausführung verfügbar ist, muss Codex das offen nennen, statt einen APK-Build zu fingieren.
