# R19 – Frischer Gradle-Nachweis und Offline-Build

R18-Basis, kein Versionswechsel. `build-apk.py` erzwingt bei jeder neuen Receipt-Erstellung `--rerun-tasks --no-build-cache`. Die alte Option `--rerun-tasks` bleibt kompatibel. Engine-Testtask muss im Plain-Console-Log genau einmal als ausgeführt vorkommen; frische, nicht verlinkte JUnit-XMLs müssen tatsächliche eindeutige Testfälle und konsistente Zähler ohne Fehler/Skips enthalten. Vorhandene App-JVM-Testquellen in `app/src/test` oder `app/src/testDebug` dürfen kein NO-SOURCE erhalten. Im vorhandenen R18-Quellstand existiert keine App-JVM-Testquelle. NO-SOURCE wird daher explizit protokolliert, niemals als bestandene App-Suite gewertet. Instrumentation und Geräteprüfung sind separat. Reports werden in Modul-Unterordnern mitsamt SHA-256 erhalten. Mtime-Prüfung und Logparsing sind Plausibilitätskontrollen, keine manipulationssichere Attestation; keine Android-Abnahme aus historischen XMLs.

`prepare_opencv.py --cache-only` darf keine HTTP-Downloads mehr auslösen. `build-apk.py --offline` verweigert fehlende OpenCV-/Gradle-Cacheartefakte und übergibt Gradle `--offline`. Dies ist kein OS-Netzwerk-Sandbox. Der Standardbuild behält die bereits genehmigte kostenlose Bezugsroute. Bei fehlenden SDKs, Versionskonflikt oder unvollständiger Evidenz abgebrochen; keine Freigabe.

## Lokal durch Codex ausführen (Windows, isoliertes extrahiertes `project/`)

```powershell
python -B tools/build-apk.py --offline
```

Bei fehlendem Cache darf Codex gemäß AGENTS.md und Masterloop nach Prüfung der offiziellen kostenlosen Quellen ohne `--offline` bauen; keine fremde Projektcache-Verknüpfung und keine Änderung der Versionslocks. Emulator erst mit nachgewiesener AVD-Prozesszugehörigkeit, API 36, Port 5556 und Hashschutz. Kein Port 5554, keine Löschung/Überschreibung vorhandener Apps, kein physischer Gerätetest ohne passende Freigabe. `NO_SOURCE` ist eine offene App-Unit-Testlücke; der reine Buildstatus darf nicht mit G02 oder Marktfreigabe gleichgesetzt werden. Der alte Release-Auditor bleibt historischer Nachweisverknüpfungscheck, kein neuer Freigabeauditor.
