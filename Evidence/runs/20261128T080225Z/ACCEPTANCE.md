# Akzeptanz vor dem Patch

Run: 20261128T080225Z
Interpreter fuer Tests: C:\DVBuild\.venv (Python 3.15.2 x64). Offizieller BAT-Pin bleibt 3.12/3.13.

- U01 Nachzug: Calibration mit Skala <= 0 oder nicht endlicher Zahl wirft ValueError. Exakte Ringgrenzen: Bull innen/aussen, Triple, Doppel inklusive Aussenkante, unmittelbar dahinter MISS. Bestehende 77 Tests bleiben gruen.
- U02: Tk-Zentrale zeigt die festen Menüaktionen, 100/125/150-Prozent-Skalierung vergroessert ein Bedienelement, Fehlerdialog bei fehlender Datei, Field Lab startet bei Ablehnung nicht.
- U03: Edge ohne abgeschaltete Sicherheitsrichtlinie, lokale Datei und lokaler Server, 17 Modi, alle Szenarien, Video, Annotation.
- U04: Beide MP4s, Parser und Browser dieselbe Aufloesung, Start/Pause/Seek/Ende, Originaldateien unveraendert.
- U05: Unabhaengiger Python-Nachspieler der Kotlin-Regeln trifft jeden gespeicherten Schritt. Python-Spielmodi bleiben getrennt.
- U06: Jeder geforderte Kamerafall hat einen eigenen Sollablauf mit dem Hinweis, dass es keine reale Messung ist.
- U07/U08: Manuelle Labels sind keine synthetischen Soll-Labels. Dieselbe Aufnahme landet nicht in zwei Splits.
