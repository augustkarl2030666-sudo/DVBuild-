# Board-Diagnose-Replays Schema1

Entwicklungswerkzeug, kein manueller Pflichtschritt im Spiel. App-/Capture-Schema und APK bleiben unverändert. Alle Annotationen sind UNREVIEWED. Keine Trainings-, Scoring- oder Releasefreigabe.

## Dateien und unveränderliche Bindungen

- `captures/capture-UUID/image.png` und `manifest.json`: unveränderter Diagnosevertrag aus ADR006. Zusätzliche Labels gehören außerhalb dieses Verzeichnisses, damit der Capture-Validator weiterhin genau zwei Dateien erwartet.
- `labels/UUID.json`: schema1/kind board-annotation, capture_id, image_sha256 und manifest_sha256, coordinate_space buffer-edge-unrotated, source_kind identisch zum Capture. annotation_origin synthetic-generator für synthetische Pixel, sonst human-unreviewed. rights_review zwingend UNREVIEWED.
- `dataset.json`: schema1/kind board-replay-dataset, dataset_id UUID, experiment mit id/max_error_px/min_box_iou, samples mit capture_dir/annotation/**annotation_sha256**/split/groups. Nur relative Pfade innerhalb des Dataset-Verzeichnisses, keine Verknüpfungen. split train/validation/test. groups enthält echte gemeinsame room/camera/board-Gruppen; keine Personennamen/Gerätekennungen. Zusätzliche Sicherung über Capture-Sitzungs-ID und Bildhash verhindert weitere Überschneidungen.
- Vorhersagedatei: schema1/kind board-predictions, dataset_sha256 vom vollständigen Dataset-File, predictor_id, dieselbe coordinate_space, samples mit capture_id/image_sha256/manifest_sha256/status/profile_id/box/keypoints. Keine doppelten, fremden oder Nicht-Test-Capture-IDs. Fehlende IDs werden beim Auswerten als fehlende Vorhersagen erfasst.

Alle Files werden streng auf die definierten Felder geprüft, inklusive doppelter JSON-Schlüssel und nichtendlicher/Bool-Zahlen. Vorhersagen binden über den Dataset-Hash auch Annotationsbytes, Schwellen und Gruppenzuordnung. SHA schützt vor unbemerkter Änderung, beweist aber weder korrekte menschliche Annotation noch Nutzungsrechte. Dateien bleiben lokal; Report-Ausgabe muss eine neue Datei im Projekt sein und wird nie überschrieben.

## Geometrie und Sichtbarkeit

Buffer-Kantenkoordinaten sind kontinuierlich, Ursprung links oben, x nach rechts, y nach unten. Pixelzentrum der Rasterzelle x/y ist x+0,5/y+0,5. Crop-Grenzen sind inklusive als geometrische Kanten erlaubt. Es gibt keine stillschweigende Normalisierung, Exif-/Displayrotation oder Preview-Skalierung. Bild-/Manifest-Hash koppelt jede Annotation an Größe, Crop, Rotation und Frame-/Generations-ID.

board_state:

- PRESENT: profile_id als Label, box [left,top,right,bottom] der äußeren Doppelringgrenze als achsenparallele Buffer-Box. Alle fünf Landmarken mit id/x/y/visibility erforderlich: D20_OUTER, D6_OUTER, D3_OUTER, D11_OUTER (je Außenkante Doppelring auf Sektormittellinie) und BULL_CENTER. VISIBLE verlangt Koordinaten innerhalb Crop und Box. OCCLUDED/OUTSIDE verlangt x/y=null. Keine Koordinaten raten.
- ABSENT: sichere Annotation ohne Board, profile_id/box=null und keypoints=[].
- UNASSESSABLE: aus diesem Bild nicht zuverlässig beurteilbare Board-/Orientierungsgeometrie, etwa unvollständige Sicht; ebenfalls keine behauptete Geometrie. Diese Frames bleiben in Gesamtzahlen und bekommen einen separaten Found-Zähler.

Vorhersagestatus FOUND benötigt Profil-Label und gültige Box; Keypoints dürfen teilweise fehlen, werden aber gegen den gesamten sichtbaren Sollumfang gewertet. NOT_FOUND/UNCERTAIN haben profile_id/box=null, keypoints=[]. Profil UNKNOWN kann Kandidat sein, nie als passende vollständige Geometrie zählen. Schema1 unterstützt ein Board pro Bild; Mehrfachkandidaten-/Outline-Polygone benötigen eine spätere explizite Schemaerweiterung.

## Zähler und korrekte Interpretation

Nur als test deklarierte Frames werden ausgewertet; sämtliche Partitionen werden auf Überschneidungen geprüft. Jede Herkunft erhält ein eigenes by_source-Ergebnis. Kein gemischter Synthetic-/Emulator-/Device-Erfolgswert.

TP verlangt PRESENT+FOUND und mindestens die deklarierte Box-IoU. Ein falscher Ort auf positivem Frame erzeugt einen FP und einen FN. Fehlende/unsichere/negative Vorhersage auf positivem Frame erzeugt FN. FOUND auf ABSENT erzeugt FP. Ohne Fund auf ABSENT entsteht TN, fehlende Ausgabe bleibt zusätzlich als missing_predictions sichtbar. UNASSESSABLE wird nicht als korrektes Negativ getarnt. Alle Frames/Abstentionen/fehlenden Ausgaben/unsichtbaren Sollpunkte und doppelte Bilder werden separat gezählt.

keypoint_fraction_all_visible teilt korrekte Punktabstände durch **alle sichtbaren Sollpunkte**, einschließlich fehlender Vorhersagen. rmse_matched_visible_px beschreibt dagegen ausdrücklich nur verglichene Punkte; ohne Vergleich null, niemals fiktiv0. Vollständige Geometrie braucht alle fünf sichtbaren Sollpunkte innerhalb max_error_px, ausreichend passende Box und passendes von UNKNOWN verschiedenes Profil-Label. Diese Diagnosezahlen belegen keine Kalibrierung oder Punktewertung. result COMPUTED bedeutet ausschließlich erfolgreiche Auswertung; Daten-/Scoringfreigaben bleiben false.

## Reproduzierbare lokale Befehle

Aus Projektwurzel, Zielpfade jeweils neu:

```powershell
python -m unittest discover -s tools -p test_*.py -v
python tools/make_board_replay_fixture.py --output .local-tools/replay-neu
python tools/board_replay.py --dataset .local-tools/replay-neu/dataset.json --predictions .local-tools/replay-neu/oracle-contract-only.json --output evidence/replay-neu-oracle.json
python tools/board_replay.py --dataset .local-tools/replay-neu/dataset.json --predictions .local-tools/replay-neu/missing-all.json --output evidence/replay-neu-fehlend.json
python tools/board_replay.py --dataset .local-tools/replay-neu/dataset.json --predictions .local-tools/replay-neu/false-positive-contract-only.json --output evidence/replay-neu-fehlalarm.json
```

Der eigene Renderer erzeugt vier Raster: frontal, perspektivisch, leer und abgeschnitten. Alle gehören zu einer gemeinsamen Generator-/Pattern-Familie und dürfen nicht über Trainings-/Testpartitionen verteilt werden. Oracle-Punkte sind aus derselben Generatorgeometrie übernommen; perfekte Oracle-Zähler sind ein Prüfertest, kein gemessenes Erkennungsresultat. Bilder enthalten keine Ziffern; ihre Sektororientierung ist aus Pixeln allein nicht belegt.

Optional akzeptiert --emulator-capture ausschließlich das bereits visuell geprüfte Farbmuster mit SHA cdaed3988c4d389214ebd65d80e11495992f83244d123d1b294f7ee66bc4d88a. Andere Bilder erhalten keine automatische Abwesenheitsannotation. Aktuell verifizierte gemischte Fixture liegt in .local-tools/board-replay-fixture-20261123-003; Hashes/Labels und genaue Befehle unter evidence/2026-11-22/board-replay-cycle/verified. Images bleiben im ignorierten Cache/privaten AVD; keine Fotos oder Rohdaten neuer realer Nutzer im Git. Schema1 ist kein zeitlicher Replayplayer, Annotationeditor oder Detector.
