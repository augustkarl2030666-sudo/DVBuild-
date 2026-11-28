# ADR 003: Dauerhafter Setup-Entwurf mit eigenem Commit

Arbeitsdatum: 2026-11-22. Produktvertrag unverändert: 1–8 Spieler, 17 Modi, automatischer Vision-Betrieb als Ziel. Keine neue Pflichtaktion; Eingaben werden automatisch gesichert.

## Problem und Entscheidung

Zwei API36-Fail-Tests beweisen den bisherigen Datenverlust: Nach Activity-Neustart vor „Weiter“ fehlen alle acht Namensfelder; beim Verkleinern auf einen Spieler werden Plätze 2–8 verworfen. Rohbeleg: `evidence/2026-11-22/emulator-tests-191947-309567/`. Vor dem Upgrade wurde das tatsächliche Testjournal mit Schema 1, drei Partien und sieben Ereignissen gesichert (`setup-draft-cycle/schema1-before-upgrade.json`).

Der Entwurf wird als eigener versionierter Datensatz in `setup_drafts` gespeichert. Spielerzahl blendet Plätze lediglich ein/aus; acht rohe Namensplätze bleiben erhalten. Leerzeichen, Unicode und leere Eingaben werden für die Bearbeitung bewahrt. Erst das Erzeugen einer Partie übernimmt die bisherige Normalisierung der Spielnamen und die bestehenden Modus-/Out-Vorgaben. Unfertige Setups kehren nach erneutem Öffnen zum zuletzt gespeicherten Schritt zurück. Das Wiederherstellen der Spielauswahl erzeugt keine Partie.

Die vorhandene SQLite-Basis wird weiterverwendet; keine zusätzliche Bibliothek, Installation oder neue Berechtigung. Schema 1→2 führt ausschließlich `CREATE TABLE setup_drafts` aus. Bestehende `sessions`, `events`, Index und GameCodec-Schema 1 bleiben unverändert. Unbekannte Versionen/Downgrades werden abgewiesen; kein Drop, Wipe oder destruktiver Fallback. Beim bewussten Spielstart werden neue Partie/Ereignis und Abschluss des Entwurfs in derselben Transaktion bestätigt. Scheitert der Commit, bleibt der Entwurf zur Wiederaufnahme erhalten.

## Daten- und UI-Vertrag

- `engine/SetupDraft.kt`: reines Kotlin-Modell für acht Plätze, sichtbare Anzahl, Modus, Schritt und laufenden Entwurf.
- `SetupDraftCodec`: striktes JSON-Schema 1. Beschädigte/neuere Daten werden nicht durch Defaults überschrieben. Lesen ohne vorhandenen Entwurf schreibt keine Defaultpartie.
- `NeoRepository`: ein prozessweiter serieller IO-Worker. Laden, Entwurfsänderungen und neuer Partiestart laufen außerhalb des UI-Threads. Ein neuer Activity-Leseauftrag steht hinter bereits eingereihten Eingaben. Der Repository-Lebenszyklus ist vom Lebenszyklus einzelner Views/Activities getrennt.
- Die UI zeigt während offener Writes „Speichert Eingaben …“ und erst nach erfolgreichem Commit „Eingaben gespeichert“. Ein Schreibfehler bleibt sichtbar; er wird nicht als Erfolg dargestellt. Navigation/Spielstart warten auf ihren Commit. Alte View-Callbacks und abgeschlossene Activities dürfen keine Eingaben mehr publizieren.
- Abbrechen über Zurück bewahrt gespeicherte Plätze und Modus. Ein Entwurf schreibt keine Treffer und hängt keine Spielereignisse an. Eine bereits gespeicherte Partie samt Undo bleibt verfügbar.

Ein harter Kill vor der sichtbaren Speicherbestätigung kann eine noch unbestätigte Eingabe unterbrechen. Die externe Prozessprüfung verlangt daher den tatsächlichen Commit-Status; es wird keine Null-Verlust-Garantie für unbestätigte Writes oder defekten Speicher behauptet. Die Activity-Wiederöffnung ohne Weiter/Zurück wird zusätzlich unmittelbar nach Namensänderungen getestet. Legacy-Treffer/Undo/Spielerwechsel verwenden weiterhin den bisherigen synchronen Journalpfad; dessen weitere IO-/Ereignismodularisierung bleibt G07-Arbeit. TTS-/Kalibrierungs-/Wurfevidenz sind dadurch nicht fertig.

## Prüfung und Rücknahme

JVM: Slots 8→1→8, Rohwerte gegenüber Spielnamen, unzulässige Zustände und unveränderte Defaults aller 17 Modi. Android: strikter Codec, Wiederöffnung, Fehler-Injektion/Rollback/Retry, atomarer Partiestart/Entwurfsabschluss, Schema1-Upgrade mit erhaltenem Undo, fehlgeschlagenes Upgrade ohne Versionsfortschritt und abgewiesenes Downgrade. UI-Tests warten auf sichtbare Ergebnisse; keine Sleeps als Ersatz für einen Commit-Beleg. Die alten Sichtbarkeits-/Touchprüfungen bleiben erhalten.

Die Referenz-DDL in den Migrationstests stammt aus lokalem Commit `ced79d8`. Künftige Änderungen erhalten diese 1→2-Migration; neue Änderungen benötigen einen weiteren Schritt. Ein alter Alpha-Build mit Schema 1 kann Schema 2 nicht öffnen. Daten bleiben dabei erhalten; Rücknahme auf alte Binärdateien ist kein getesteter Migrationsweg. Bestehende Daten dürfen dafür nicht gelöscht werden.

## Primärquellen

[Android: Save UI states](https://developer.android.com/topic/libraries/architecture/saving-states) unterscheidet flüchtigen UI-Zustand und lokale Persistenz; Datenbankzugriffe gehören außerhalb des Main-Threads. Ein Bundle/ViewModel allein deckt dauerhaft beendete Tasks nicht ab.

[Android: SQLiteOpenHelper](https://developer.android.com/reference/android/database/sqlite/SQLiteOpenHelper) dokumentiert transaktionale Up-/Downgrades mit Rollback bei Exceptions und verlangt, ausgelieferte Migrationsschritte nicht rückwirkend zu verändern. Deshalb additive Migration und unabhängige Alt-Schema-Fixtures.

Konkrete Ausgaben/Hashes und noch offene Grenzen stehen im zugehörigen neuen Zyklusbericht. Weder JVM- noch Emulator-Ergebnisse ersetzen physische Geräte-, Echtkamera-, TTS-Hör- oder Dartwurftests. Release bleibt ROT.
