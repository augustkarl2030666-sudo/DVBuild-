# DartVision NEO · Beta-Testphase 1

[Android-Test-APK](DartVision-NEO-Beta-1-Test.apk) · [Build- und Prüfbeleg](evidence/2026-11-24/beta-1-testpackage/receipt.json)

Das Testpaket enthält den signierten Entwicklungsstand `0.1.0-foundation-alpha` für Android 8.0 oder neuer. Die Paket-ID `de.dartvision.neo.dev` kennzeichnet die parallele NEO-Entwicklung. Lade die APK auf dein Android-Gerät und öffne die Datei zum Installieren. Falls Android wegen einer bereits installierten Variante einen Signaturkonflikt meldet, lasse deren Daten und Installation bestehen.

## Testablauf

1. Starte ein neues Spiel. Prüfe die Namen für mehrere Spieler und die Auswahl der 17 vorhandenen Spielmodi.
2. Erlaube den Kamerazugriff. Richte das Gerät auf eine klassische 20-Segment-Dartscheibe aus und beobachte Vorschau und Aufstellhilfe. Falls du zwei Standardboards unterschiedlicher Größe hast, notiere den Unterschied in der Erkennung.
3. Öffne zum Testen des Spielstands die manuelle Alpha-Wertung. Trage in Count-Up eine einfache 20 ein. Schließe die App, öffne die gespeicherte Partie erneut, prüfe den Stand 20 und kontrolliere Undo.
4. Öffne **Stimme & Einstellungen**. Prüfe die Hörproben für Turnier, Wohnzimmer und Party mit einer installierten deutschen Offline-Stimme. Die App erlaubt die Wahl einer bevorzugten Android-Sprachausgabe.

## Stand der Abnahme

Der Windows-Build bestand 141 JVM-Tests. Im Android-Emulator liefen 53 Standardtests erfolgreich. Die projektlokale Python-Suite bestand 84 Tests. Der Gerätetest auf einem physischen Smartphone, die Abnahme verschiedener tatsächlicher Scheibengrößen, die automatische Trefferwertung mit Pfeilentnahme und Spielerwechsel sowie der echte ARCore-Kameramodus stehen aus. Die Marktfreigabe bleibt ROT. [Android-Testbericht](evidence/2026-11-24/speech-engine-selection-cycle/CYCLE_REPORT.md)
