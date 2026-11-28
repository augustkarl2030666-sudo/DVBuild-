# R12/R13 – lokale Review-GUI und geometrischer Holdout (D06/D04a Teilumfang)

Basis: R11-Gesamtarchiv, unveränderte ursprüngliche Projektdateien, Masterloop V5.0 und ADR011–013. Keine Änderung der App, Engine, Android-Versionen oder Trainingsrechte. Kein Netzwerkdienst oder neues Paket installiert.

## R12: Tk-Review-Oberfläche

In einer isolierten Recovery-Arbeitskopie mit lokalem Python/Tk ausführen. Der R08-Plan und sein extern gesicherter SHA-256 sowie der separat gesicherte aktuelle Revisionskopf sind Pflicht; `NONE` ist ausschließlich für einen leeren Revisionsverlauf zulässig. Pseudonym statt Klarnamen. Vor Beginn muss die lokale Review des Bildmaterials tatsächlich autorisiert sein; das Tool kann Einwilligungen nicht unabhängig bestätigen.

```
python -B tools/review_gui.py --directory .local-tools/video-review/labels --plan-sha256 <plan> --head-sha256 NONE --reviewer pilot01
```

Vorher/Nachher werden gleichzeitig als Original-Luma angezeigt. Zoom 1/2/4 ist ganzzahlig, mit Scrollleisten in diesem separaten Desktop-Reviewwerkzeug (keine Änderung des scrollfreien Android-Spielbildschirms). Klick ausschließlich im Nachherbild; gespeicherter Punkt bezeichnet den Originalpixelindex, nicht eine transformierte Ansicht. Keine Übernahme als Kontakt- oder Wertungskoordinate in die Android-Engine. A = sichtbaren Kontakt ausdrücklich bestätigen; R = nicht beurteilbar; K = unbestätigte Punkte löschen; Pfeiltasten navigieren. Andere Zustände sind separate Schaltflächen. Ein nicht sichtbarer Zustand verlangt leere Punktliste. Ungewisse Intervalle verbleiben separat; fehlende Kandidaten sind nicht automatisch Negative. Kein automatischer Label-Entscheid, keine Modellvorhersagen, keine implizite Akzeptanz. Alle Kandidaten müssen explizit beurteilt werden; Schließen mit ungesicherten Labels erfordert Bestätigung. Speichern verwendet unverändertes R08-Append/CAS; alle vorherigen Revisionen bleiben erhalten. Bei Korrektur mit aktuellem extern gesichertem Head neu öffnen; die gesamte Revision wird bewusst neu bewertet. Nach erfolgreicher Speicherung den ausgegebenen neuen Head separat sichern. Zeitmessung ist lokale Betrachtungsdauer seit Navigation, keine unabhängige Zeitstudie.

Tests: `python -B -m unittest discover -s tools -p test_review_gui_recovery.py -v`. Synthetischer echter Tk/X11-Rundlauf: `xvfb-run -a python -B tools/review_gui_smoke.py` (auf lokalem Desktop ohne xvfb-run). Prüft Originalpixel bei 4x Zoom, tatsächlich ausgelösten Mausklick und Tastatur-Event, Sperre nach fehlgeschlagenem Render, Speichern und Revision. Die erste Tk-Formatprobe schlug fehl; `format='PPM'` ist der Tk-Decoder für P5-PGM. Fehlerprotokoll im Receipt-Ordner erhalten. Dialogantworten sind im Smoke kontrolliert simuliert, nicht in der produktiven GUI. Keine Windows-UI-Abnahme, kein echtes Pilotlabeling. Kein Kurzclip, keine Ring-/Sektoreingabe und keine grafische Korrektur einzelner früherer Labels; daher D06 nur Teilumfang.

## R13: Geometrische Referenzprüfung

`tools/geometry_holdout.py` verwendet die bestehende normierte Boardkonvention `board_crossing`, `fit_homography` und `project` aus `dartscribe_contact_reference.py`. Das ist eine Referenzprojektion aus deklarierten Punkten, keine Kameradetektion. Neues Manifest `normalized-board-holdout` (Schema 1): `image_path`, `image_sha256`, `width`, `height`, `normalized_radii` mit sechs strikt aufsteigenden Radien `bull_inner`, `bull_outer`, `treble_inner`, `treble_outer`, `double_inner`, `double_outer` (letzter exakt 1); `points` mit `ring`, `boundary` (0–19; null für `center`), `pixel_xy`; `provenance` = `synthetic-fixture` oder `declared-human-landmarks`. P5-PGM-Originalbytes und Dimensionen werden geprüft. Bullpunkte sind definierte radiale Referenzpunkte, keine behaupteten physischen Drahtkreuzungen. Der Ring-/Sektorindex verwendet die vorhandene `board_crossing`-Konvention; die Orientierung ist deklariert und nicht aus Ziffern erkannt. Keine Umrechnung in mm, kein Score und keine Ring-/Profil-Erkennung.

Fit: feste 20 Landmarken (gerade Slotnummern auf treble_inner und double_outer). Alle übrigen 101 semantischen Landmarken sind ausschließlich Holdout; fehlende Punkte werden im Nenner pro Ring ausgewiesen, keine Schätzung fehlender Punkte. Doppelte IDs und Pixel werden abgewiesen. Kontinuierlicher Nenner über normiertem Einheitskreis >0.20 gemäß der Grenze aus ADR013, für diese Homographie analytisch `1 - norm(g)`; keine Behauptung einer physischen Unsicherheitsschranke. Median, aufgerundeter empirischer P95 und Maximum in Pixeln. Die Prüfung trennt Fit und Kontrolle im selben Bild, nicht unabhängig erhobene Datensätze. Es gibt absichtlich keinen Genauigkeits-PASS-Grenzwert. Manipulierte Holdout-Punkte beeinflussen die Fit-Matrix nicht.

```
python -B tools/geometry_holdout.py --root <isolierter-ordner> --manifest geometry.json --manifest-sha256 <sha256> --output geometry-report.json
python -B -m unittest discover -s tools -p test_geometry_holdout_recovery.py -v
```

D04a nur Teilumfang: keine reale Geometrie, Masken-/Transformkette, Linsenvalidierung oder native Abnahme. D01/M00 weiterhin blockiert: Model- und Datensatzkarten sowie Modell-API von Hugging Face waren in diesem Lauf nicht abrufbar. Historisch gepinnter Datenstand in `tools/dartscribe_geometry.py` ist kein Nachweis aktueller Modellgewichte oder Trainingsrechte. Kein Download/Training und keine Verwendung von Reviewdaten zum Training. Kein neues Release-Gate; MARKET RELEASE ROT.
