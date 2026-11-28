# ADR 002: Isolierte API-36-Basis für Android-Tests

Datum: 2026-11-22. Geltung: Testumgebung; keine Einschränkung des Produktvertrags oder der späteren Geräteabnahme.

Das bereits installierte API-37.0-Google-Play-Abbild Revision 7 löste auf diesem Windows-10-Host wiederholt Android-System-/System-UI-/Telefon-/Google-Dienste-ANRs aus. Acht App-Tests konnten bestehen, während echte Touch-Tests durch Systemdialoge blockiert wurden. Deshalb ist ein vollständiger Emulator-Smoke-Nachweis weiterhin unbewiesen. Die bisherigen fehlgeschlagenen Läufe und die gesamte AVD mit Testdaten bleiben erhalten. Vier CPU-Kerne und Host-GPU verkürzten einen Boot auf 50490 ms, beseitigten das Infrastrukturproblem aber nicht nachweisbar.

Zusätzlich wird eine separate AOSP-AVD `neo-api36` passend zur Compile-/Target-SDK-36-Basis eingerichtet. Sie benötigt keine Google-Play-/AR-Dienste. Das erlaubt auch eine gesonderte Integrationsprüfung des obligatorischen Vision-Pfads ohne diese Dienste. Die API-37-Probleme werden dadurch nicht als behoben erklärt. Physische Android-Geräte, AR und echte Kamerabilder bleiben eigene Gates.

Bezugsquelle und Lizenz wurden vor Download geprüft:

- [Offizielles Google-Repository für Android-Systemabbilder](https://dl.google.com/android/repository/sys-img/android/sys-img2-3.xml), lokal unverändert als `evidence/2026-11-22/aosp-system-images.xml` erhalten.
- Paket `system-images;android-36;default;x86_64`, stabile Revision 2, Extension 17, Mindest-Emulator 35.4.9. Vorhandener Emulator: 37.3.10.
- [Archiv aus dem offiziellen Repository](https://dl.google.com/android/repository/sys-img/android/x86_64-36_r02.zip), 844217077 Bytes.
- Das Repository veröffentlicht für dieses Archiv **SHA-1**, nicht SHA-256: `829c076e8ff448a336097ae25a355b495ba36e2c`. Größe und veröffentlichter Wert wurden vor dem Entpacken erfolgreich verglichen. Zusätzlich berechneter, projektseitig gesperrter SHA-256: `e1b9d9fb665001ef27b16e57d8762a2d54aec6bff617e17506edb8676667b9da`. Dieser SHA-256 wird ausdrücklich nicht als unabhängig von Google veröffentlichter Referenzwert bezeichnet. Die feste offizielle Gradle-SHA-256-Prüfung bleibt unverändert aktiv.
- Das Paket verweist auf die **Android SDK License Agreement**, lokal vollständig gelesen und unter `evidence/2026-11-22/android-sdk-license.txt` erhalten. Nutzung hier ausschließlich zur lokalen Entwicklung einer Android-App; kein kostenpflichtiger Dienst, Account und keine Weitergabe des Systemabbilds als App-Bestandteil. Enthaltene Komponenten behalten ihre Hinweise/Lizenzen.

Installation nur unter `.local-tools/android-sdk/`; keine Änderung des vorhandenen SDK oder fremder Projekte. Archiv und Images sind nicht in Git enthalten. `tools/install-emulator-image.py` prüft Archivgröße, publizierten Prüfsummenwert, den zusätzlichen SHA-256-Lock bei Folgeläufen und sichere Archivpfade. Receipt: `evidence/2026-11-22/sdk-image-api36-install.json`; Versions-/Prüfsummenlock: `tools/emulator-image-api36.lock.json`.

`python tools/start-emulator.py --api 36` startet die separate Test-AVD; `--api 37` bleibt zur Reproduktion verfügbar. Der Testläufer akzeptiert ausschließlich die beiden benannten Projekt-AVDs und prüft `ro.kernel.qemu`, bevor er Dev-APKs installiert. Kein Wipe, keine Deinstallation und keine Änderung bestehender App-Daten. Rücknahme bedeutet ausschließlich einen anderen Testadapter auswählen; vorhandene AVDs werden nicht gelöscht.

Primärquellen zur Ausführung: [AVD-Verwaltung](https://developer.android.com/studio/run/managing-avds), [Emulator-Kommandozeile](https://developer.android.com/studio/run/emulator-commandline), [Grafik-/WHPX-Beschleunigung](https://developer.android.com/studio/run/emulator-acceleration).
