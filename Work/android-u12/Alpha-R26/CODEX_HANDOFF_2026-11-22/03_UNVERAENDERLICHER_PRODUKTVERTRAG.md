# UNVERÄNDERLICHER PRODUKTVERTRAG – DARTVISION NEO
**Priorität:** Höher als spontane technische Vereinfachungen oder Design-Trends. Änderungen daran nur nach eindeutiger schriftlicher Benutzerfreigabe.

## Ein einziger, vollständiger Spielerabend
Benutzer installiert App → `Neues Spiel` → wählt **1–8 Spieler** → gibt **Namen** ein → wählt Spiel aus den **17 vorhandenen Modi** → legt das Smartphone auf eine sichere Ablage **ohne verpflichtende Halterung** → visuelle Livehilfe sagt nur den nächsten Positionsschritt, erkennt Board, prüft Licht/Zoom/Schärfe/Perspektive → App kalibriert automatisch → zeigt das reale Board mit überprüfbar deckungsgleichem digitalem Wertungsraster → Spiel startet → jeweils drei Würfe werden automatisch erkannt/gewertet → die Punkte werden einmalig persistiert und (sparsam) angesagt → Pfeilentnahme wird erkannt → genau beim echten Wechsel hört man „Kevin, du bist dran“ → nächster Spieler. Währenddessen wird **normalerweise nie das Telefon angefasst**. Ein Notfallkorrekturknopf ist kein Beleg für Automatik.

## Display und UI
- Am Karella E-Master orientierter LED-Automatenstil, schwarze/chromgraue Oberflächen, kontrastreiche rote/grüne/gelbe Anzeigen, klarer Kamerabereich.
- Kein vertikales Scrollen im aktiven Spielbildschirm. Feste Positionierung aller entscheidenden Elemente, auch bei kleinerem Display; skalieren statt verstecken.
- Aufstellung und Spiel dürfen die Dart-Zielpunkte nicht durch Layout-Resizing verschieben; Crop/Rotation/Zoom müssen geometrisch abgebildet sein.
- Dunkle Eingabefelder und kontrastreiche Spieler-/Spielmodi-Auswahl, niemals Weiß auf Weiß.
- Immer klare Statusanzeige: `SUCHE`, `AUSRICHTEN`, `STABIL`, `KALIBRIEREN`, `GEOMETRIE PRÜFEN`, `BEREIT`, `PAUSIERT`, `UNSICHER`; niemals grün nur weil Kandidat erkannt.
- Wiederholtes Scheitern führt zu weiterlaufender Livehilfe statt Dialogschleife.
- Positionswechsel löscht keine Partie; neue Kalibrierung ist notwendig, nur wenn tatsächlich verändert.

## Regeln und Spielmodi (Quellcode `DartsCore.kt`)
Die **17 vorhandenen Modi**: 301, 501, 701, 901, 1101, 1501, Cricket, Cut-Throat Cricket, Shanghai 1–7, Half-It 20–15/Bull, Count-Up (8 Runden), Around the Clock, Cricket ohne Punkte, Baseball (9 Innings), Bull Challenge (8 Runden), Around the Clock Doppel, Around the Clock Triple. Bestehende Varianten/Double-In/Out-Regeln erhalten und einzeln prüfen. Nicht als regelkonform ausgeben, bevor Tests/Regelreferenzen vorliegen.

## Universalität ohne falsche Allversprechen
- Unterschiedliche Räume, Licht, Entfernung, Kameras, Winkel und Boardgrößen **unterstützen lernen**; nicht auf ein Wohnzimmer trainieren.
- Standard-20-Segment-Steeldart als erste echte automatische Kategorie; abweichende Softdart-, Kinder-, Magnet-/Klettboards brauchen tatsächlich passende Profil-/Scoringmodelle und gesonderte Freigabe.
- Scheibengröße ist kein Beweis für gleichen Wertungsaufbau. Nur geometrisch validierte Scheiben automatisch bewerten.
- Ein Smartphone und eine Kamera sind Standardausstattung; ARCore/zweite Kamera/Mehrgerätesysteme optional und niemals Pflicht.
- Grenzen: verdeckte Kontaktpunkte, Abpraller und Offscreen-Würfe können optisch unmöglich werden; dann **sicher pausieren** und minimal-invasive Korrektur anbieten. Kein falscher Autonomieanspruch.

## Vision und AR
- `Automatisch`: Fähigkeit + Lauffähigkeit prüfen, zuverlässigsten technisch passenden Modus wählen.
- `Vision`: CameraX + Bildmodelle + perspektivisches 2D-Overlay, **kein ARCore benötigt**.
- `AR`: echter räumlicher ARCore-Modus, nur wenn kompatibel/installiert; zusätzlicher Kamerapfad, kein Schein-AR.
- Beide führen zu **derselben** Kalibrierungs-/Tip-/Game-/Event-Engine, gleichem Spielergebnis, persistiertem Moduswechsel. Bei AR-Ausfall zurück nach Vision ohne Punkteverlust.
- ARCore darf als optionales Paket installiert werden, der Offline-Standardbetrieb bleibt ohne Onlinezwang.

## Audio / soziale Erfahrung
- Gespeicherte Namen, nicht Gesichts-/Sprechererkennung.
- Deutsches Offline-TTS mit Stimmen-/Engine-Auswahl, Hörprobe und drei Ansageprofilen Turnier/Wohnzimmer/Party.
- Einen Spieler nur beim echten Beginn/Wechsel ansagen. Treffer nur passend/kurz, keine Dauerkommentare. Freude und Spielfluss erhalten.
- Keine Mikrofonberechtigung als Pflicht; keine Personendaten extern übertragen.

## Persistenz, Sicherheit, Veröffentlichung
- Jede automatische Buchung erfordert echten Frame-/Tip-/Kalibrier-Nachweis, eindeutiges Event und erfolgreichen transaktionalen Datenbankcommit **vor** Anzeige/Ansage. Undo/Korrektur nachvollziehbar und nach Neustart verfügbar.
- Auswählbare Diagnoseaufnahmen ausschließlich lokal nach Zustimmung; Schutz vor Aufnahme von Menschen im Bild und deren Daten.
- Alte DartVision-Repos und deren App-Daten unangetastet; eigener Dev-Paketname.
- Hauptziel kostenlos/ohne Abo, quelloffener eigener Code; externe SDKs nicht automatisch Open Source, Lizenzbericht Pflicht.
- Release nur nach realen Tests und dokumentierten Qualitätsgates, nicht aufgrund synthetischer Tests oder APK-Erfolg.

## Verstoß gegen den Produktvertrag
Jede Änderung, die dem Nutzer statt einer selbständigen Dartwertung dauerhaft Handwertung abverlangt, den AR-losen Standardbetrieb entfernt, neue Pflicht-Hardware einführt, Daten löscht oder aus einem 17-Modi-Produkt wenige Modes macht, ist **BLOCKED BY CONCEPT**. Solche Änderung nur als nicht umgesetzten Vorschlag zur ausdrücklichen Freigabe vorlegen.
