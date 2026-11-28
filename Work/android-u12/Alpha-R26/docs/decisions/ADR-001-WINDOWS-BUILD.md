# ADR 001: Reproduzierbarer Windows-Build der Foundation

Stand: 2026-11-22. Geltung: Build, keine Freigabe von Kameraerkennung oder Release.

Die bestehende Kombination bleibt erhalten: Temurin JDK 17, Gradle 8.13, Android Gradle Plugin 8.11.1, Kotlin 2.2.21, compile/target SDK 36. Build-Tools werden explizit auf die vorhandene Version 35.0.0 gepinnt. Die offizielle AGP-Matrix nennt Gradle 8.13, JDK 17, Build-Tools 35.0.0 und maximal API 36; die Kotlin-Matrix deckt diese Kombination ab.

Primärquellen, am Arbeitsdatum geprüft:

- [AGP 8.11 / 8.11.1 und Kompatibilität](https://developer.android.com/build/releases/agp-8-11-0-release-notes)
- [Kotlin-Gradle-Kompatibilität](https://kotlinlang.org/docs/gradle-configure-project.html)
- [Unabhängige Gradle-Prüfsummenliste, Eintrag 8.13](https://gradle.org/release-checksums/)
- [Gradle 8.13 Lizenz](https://github.com/gradle/gradle/blob/v8.13.0/LICENSE)

Gradle kommt ausschließlich von `https://services.gradle.org/distributions/gradle-8.13-bin.zip`. Erwarteter SHA-256: `20f1b1176237254a6fc204d8434196fa11a4cfb387567519c61556e8710aed78`. Die tatsächlich geladene Datei hat genau diesen Wert und 136983045 Bytes; Rohbeleg: `evidence/2026-11-22/gradle-download.txt`. Gradle steht unter Apache-2.0; die Distribution enthält weitere Lizenzhinweise. Android-SDK/Emulator unterliegen eigenen Android-SDK- und enthaltenen Komponentenbedingungen. Es wurde kein kostenpflichtiger Dienst eingerichtet. Für den ersten APK-Build war kein zusätzlicher SDK-Download nötig; das später ergänzte Test-Systemabbild ist in ADR 002 dokumentiert. Der vorhandene Emulator 37.3.10 verwendete zunächst das bereits installierte offizielle API-37.0-x86_64-Abbild Revision 7; das ist keine Abdeckung aller Android-Versionen oder physischer Kameras.

Das ursprüngliche PowerShell-Skript wird wegen Markierung als heruntergeladene, unsignierte Datei unter RemoteSigned blockiert. Die Systemrichtlinie bleibt unverändert. Der unabhängige Einstieg `python tools/build-apk.py` verwendet die geprüfte offizielle Gradle-Binärdatei direkt. Das PS1 delegiert ebenfalls an diesen Einstieg, sofern seine Ausführung lokal zulässig ist. Es wird kein beliebiges `gradle` aus PATH übernommen.

Der neue Einstieg protokolliert ab dem Preflight in einem eigenen Verzeichnis pro Lauf, prüft das Archiv vor jeder Extraktion, isoliert Gradle-/Android-Nutzerdateien unter `.local-tools`, prüft JDK 17 und SDK 36 und baut zusätzlich die Instrumentation-APK. Erfolgsbelege benötigen fehlerfreie JVM-XML-Berichte, unveränderte Quellhashes während des Builds, den tatsächlichen APK-Paketnamen und eine erfolgreiche APK-Signaturprüfung. Die Testberichte werden neben den Receipt kopiert. Ein Task mit `NO-SOURCE` wird nicht als App-Unit-Test gezählt. Debug-Schlüssel werden weder veröffentlicht noch ins Git aufgenommen.

Alternative: sofortiges Versionsupgrade. Verworfen für diesen Schritt, weil zunächst der dokumentierte Ausgangsstand reproduzierbar gebaut werden muss. Alternative: Prüfsummenprüfung abschalten oder Ausführungsrichtlinie ändern. Nicht erforderlich und nicht zulässig. Rücknahme: lokale Git-Baseline `c6225bf`, ohne Änderungen an Altprojekten oder App-Daten.

Offen: vollständige Abhängigkeitsprüfsummen/SBOM, unabhängiger frischer Cache-Build, echte Geräte-/Kamera-/TTS-Nachweise und alle Vision-/AR-Gates. Ein erfolgreicher APK-Build erfüllt diese Gates nicht.

Nachtrag Emulator: Der erste Versuch mit zwei virtuellen Kernen und SwiftShader verursachte Android-System-/System-UI-/Google-Dienste-ANRs. Rohlogs und fehlgeschlagene UI-Recovery-Receipts wurden erhalten. Nach regulärem Beenden, ohne Wipe/Deinstallation, wird dieselbe Projekt-AVD mit vier Kernen, 4096 MB und der vorhandenen Host-GPU gestartet. Ein Boot dauerte danach laut Emulatorlog 50490 ms, anschließend bestanden acht Android-Tests. Das ist eine Beobachtung dieses Hosts, keine allgemeine Leistungs- oder Stabilitätsgarantie. Während UI-Retests läuft kein Gradle-Build. Neue Starts bekommen eigene Kernel-/Startlogs. Grundlage: [offizielle Emulator-Grafik- und WHPX-Dokumentation](https://developer.android.com/studio/run/emulator-acceleration). Weitere Hintergrunddienst-ANRs bleiben als Infrastrukturauffälligkeit zu untersuchen.
