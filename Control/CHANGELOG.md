# Änderungsprotokoll

## 28.11.2026

- Fünf fehlende Originale nach SHA-256-Prüfung nach `Originale/` kopiert. Beide Filme nach `Docs/media/` entpackt, bytegleich zum Archiv.
- Ungültige Kalibrierung wird abgelehnt. Ringgrenzen sind als Test festgehalten.
- Startzentrale und Trainer haben die Darstellung 100/125/150.
- Die Anleitung zeigt den Einstieg, 15 zusätzliche Kamera-Sollabläufe und getrennte manuelle Annotationsfelder. Jede Simulation bleibt gekennzeichnet.
- Filmmetadaten, Regel-Nachspieler, Datenherkunft und der Edge-Lauf sind als Tests vorhanden.
- Kein Modelltraining und keine Änderung an `Originale/`.
- Python 3.12.10 und Inno Setup 6.7.3 benutzerweit installiert. `BUILD-UND-SETUP.bat` mit `DV_BUILD_ONLY=1` erzeugt `Output\DartVision-NEO-Ultimate-Setup.exe` (708044041 Bytes, SHA-256 `fc82a0d0d0d7f8b660ab149eeebf6960431c6e1600a98b2879a244c46dc96de9`). Exitcode 0. Setup nicht gestartet. Gate U14 ist PASS-WINDOWS. Release bleibt ROT.
- Android-Arbeitskopie `Work/android-u12/Alpha-R26` aus dem Projektstand-ZIP. `tools/build-apk.py` Exitcode 0. Debug-APK SHA-256 `d3cc4b633fe3affc943860189b79c0bd0b8dd0490022b896ad362419337273de`. Engine-JVM 203 Tests ohne Fehler. Gate U12 ist PARTIAL. Kein Gerät, kein Emulator, kein Modell.
- Projekt, Docs und der Chatverlauf liegen im Git-Repository. Die fünf Dateien über 100 MB liegen im Release `lieferung-2026-11-28`. Das Zugangstoken ist nicht enthalten.
