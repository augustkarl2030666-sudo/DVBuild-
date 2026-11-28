# ZIELVERFOLGUNGS-LOOP – TECHNISCHER CODEx-BETRIEBSVERTRAG
**Stand:** 2026-11-22 | **Loop = wiederholbare Arbeitsmethode während aktiver Codex-Sitzungen, kein dauerhaft im Hintergrund laufender Dienst.**

## Leitregel
Das bereits genehmigte Produktkonzept ist ein FIXPUNKT. Jeder Zyklus muss das Gesamtziel stärker erfüllen und darf keine bislang bestandene Funktion verschlechtern. Manuelles Tippen ist nur ein Debug-/Notfallmodus, **nie das finale Produkterlebnis**.

## Schleife pro Arbeitseinheit
```
LIES KONZEPTVERTRAG + ZIELE_STATUS + LETZTE FEHLER
  ↓
GEWICHTE BLOCKER: Build > Datensicherheit > Vision-Basis > echte Erkennung > UX > AR-Mehrwert
  ↓
PRÜFE REALE QUELLE/VERWENDE GEEIGNETE FREE-TOOLS, PINNE VERSION/PRÜFSUMME
  ↓
LEITE KONKRETE TESTBARE TEILAUFGABE AB, ERSTELLE FAIL-TEST
  ↓
IMPLEMENTIERE KLEINEN MODULSCHRITT (DOMAIN ↔ ADAPTER ↔ UI)
  ↓
HORIZONTAL [Unit, Geometrie, Schema, OCR, Keypoint, Event-ID]
  ↓
VERTIKAL [Geräte-/End-to-End-Fluss, Kamera, Treffer, Punkte, Sprache]
  ↓
DELTA [17 Modi, Undo, Daten, TTS, Vision-Fallback, No-Scroll]
  ↓
MESSEN [Konfusionsmatrix, Latency, Energie, Abstürze, Unsicherheit]
  ↓
FEHLER? → Log + Reproduktion + gezielte Reparatur → RETEST
  ↓
EVIDENZ? → belegtes PASS; KEINE EVIDENZ? → OPEN/BLOCKED
  ↓
COMMIT NUR LOKAL; AKTUALISIERE TRACKER/PROTOKOLL → NÄCHSTES GATE
```

## Dokumentationspflicht
Nach JEDEM Zyklus in `tracking/ENTWICKLUNGSPROTOKOLL.md` eine Zeile:
`Datum ISO | Gate | Änderung | Dateien | Testbefehl | Ausgang | Evidenzpfad | Risiko | Nächster Schritt`.
Bewahre `evidence/` mit unveränderten Rohlogs und bei Erfolg APK-Hash. Kein fiktiver Testlauf. Kennzeichne Tests als `synthetic`, `JVM`, `android-emulator`, `physical-device`, `recorded-camera-replay`, `blind-dataset`, `AR-hardware`.

`tracking/ZIELE_STATUS.json` ist das maschinenlesbare Register. Status sind `OPEN`, `ACTIVE`, `BLOCKED`, `FAIL`, `PASS`, `N/A` (letzteres nur mit genehmigter dokumentierter Scope-Änderung). `PASS` verlangt vorhandenen Beweis; führe `python tools/codex_gate_check.py` aus.

## Stop/Weiter-Regeln
- Arbeite ohne unnötige Rückfragen weiter, solange Projektdateien, Ressourcen und Toolfreigaben ausreichen.
- Wiederholter Buildfehler: nach spätestens drei identischen Blindversuchen Ursache/Netzwerk/Versionen analysieren und alternative korrekte Lösung suchen; kein Hash-Bypass.
- Nicht verfügbares Trainingsmaterial: verwende **explizit synthetische** Tests als Algorithmusvorbereitung, lege realen Ground-Truth-Erfassungsmodus an; markiere die echte Validierung BLOCKED. Niemals synthetic als real tarnen.
- Kamera auf Gerät nicht verbunden: Emulator und Replays arbeiten; Gerätetest BLOCKED bis Gerät da. Keine Phantombelege.
- Bei 3D-Verdeckung/Offscreen: sichere Ausnahmebehandlung; erkennbare Grenzen benennen. Niemals Scores erzwingen.
- Konzeptkonflikt/Lizenzproblem/Kostenpflicht/unerlaubter Datenzugriff: STOP für betroffene Entscheidung, anderen zulässigen Gate-Schritt bearbeiten, konkrete Frage vorbereiten.
- Verbessere Fehlerdiagnose, bevor du dieselbe Prüfung ohne Änderung wiederholst.

## Definition of Done – 4 Stufen statt Greenwashing
**IMPLEMENTIERT:** Code ist da, kein Testnachweis. **LOKAL GETESTET:** Unit/Static erfolgreich, nicht Hardware. **GERÄTEGETESTET:** echte APK auf konkretem Gerät, Logs/Reproduktion. **VALIDIERT:** unabhängige reale Daten und End-to-End-Akzeptanz bestanden. Market Release nur nach gesamtem Abnahmeplan.

## Messgrößen für echte autonomen Betrieb
- Korrekte automatische Wertungen / automatisch gebuchte Würfe, separat Abdeckungsrate aller tatsächlich geworfenen Darts.
- Präzision/Recall für Wurfereignisse und Dartspitzen, Fehlbuchungsrate je 100 Würfe, Segment- und Ring-Konfusion, Doppel-/Triple-Randfehler.
- False positives, double count, unknown/offscreen/bounce-outs, Kalibrierungs-Residual in px und normierten Radien, Recalibration nach Bewegung.
- E2E-Latenz, P50/P95, Echtzeitbilder/s, P95 CPU/GPU/Temperatur/Akku, Crash- und Wiederherstellungsfälle.
- TTS: mindestens ein und maximal ein Namensruf bei jeder echten Turnänderung, nicht bei jedem Wurf.
- Oberflächen-Review für Galaxy A55 und kleinere Displays: keine vertikale Spiel-Scrollfläche, alle Controls bedienbar, Eingabefarben kontrastreich.

**Qualitätsziele** des R1-Masterplans (noch NIE gemessen): ≥99,5% richtige Wertungen unter automatisch gebuchten Treffern und ≥95% korrekte Automatisierung innerhalb eines **vorab definierten und benannten** unterstützten Betriebsbereichs. Stichprobengröße/Fehlergrenzen/Unabhängigkeit vor Evaluation festlegen. Nie den Nenner durch stille Verwerfung schwieriger Würfe verbessern.

## Werkzeuge und Lizenzcheck (nicht blind installieren)
Android Studio, Android SDK/Build-Tools/Platform-Tools, ADB, Emulator, JDK17, Gradle, Kotlin, JUnit, AndroidX Test, UI Automator/Espresso, optional Macrobenchmark, CameraX, Camera2, ARCore SDK, OpenCV, on-device ML (z. B. LiteRT/MediaPipe; APIs/Runtime-Stand nachprüfen), Python mit isoliertem venv, Open-Source Trainingsbibliotheken, Git. Bindende Vorgaben: **offizielle Bezugsquelle, kostenlose Nutzung, Lizenzkompatibilität, Prüfsumme/Signatur, Versionslock, minimale Berechtigungen, reproduzierbare Buildumgebung**.

## Kein Datenverlust
Für alle technischen Änderungen zum vorhandenen Dateibaum `git diff`/lokale Sicherung; alte Versionen read-only; neue Dev-App-ID; kein `adb uninstall`, kein `pm clear` für Nutzerdaten, kein destruktiver Room-Fallback, keine Formatierung, keine Änderung an anderen Apps. Testdaten in separatem Testprofil oder isolierter Datenbank. Lokale Git-Commits erlaubt; Push nur auf explizite Nutzerweisung.
