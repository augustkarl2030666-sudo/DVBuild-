# Recovery R08 – versionierte Review-Daten (D03a/D06/D02 Teilnachweis)

R08 ergänzt R07 ausschließlich für lokale Review-Daten. Keine Freigabe zum Training, kein Score, kein Auto-Label. Die Dateien stammen aus optischen Kandidaten; fehlende Kandidaten und ungewisse Zeitfenster sind keine Negativbeispiele. Für vollständige Ereignis-Recall-Messung weiterhin das getrennte R07-Referenzprotokoll verwenden. Diese CLI ist keine grafische Oberfläche und kein unabhängiger Ground-Truth-Nachweis.

Alle Befehle in einer isolierten Recovery-Kopie ausführen. Die SHA-256-Werte zuvor separat berechnen und sichern. Pfade relativ zum Projekt, Elternordner vorhanden, keine Links. Beispiel:

```
python -B tools/video_label_review.py init --source .local-tools/video-review/clip.mkv --manifest .local-tools/video-review/result/manifest.json --manifest-sha256 <hash> --output .local-tools/video-review/labels
```

`init` bindet Rohvideo und R07-Manifest, validiert Originalpixel-Luma, Indizes, PTS und die exakte Frame-Inventarliste. Die ausgewählten PGM-Dateien werden unter `blobs/<sha256>` gespeichert; gleiche Bytes werden innerhalb dieses Review-Ordners dedupliziert. `plan.json` enthält Vorher-/Nachher-Frames, Zeitstempel, Herkunft und separate unsichere Intervalle. Es werden keine Labels automatisch erzeugt. `template.json` ist ein unausgefüllter Entwurf. Ausgangsplan-Hash aus dem CLI-Receipt separat aufbewahren.

Kopie der Vorlage als `submission.json` erstellen. `reviewer_id` pseudonym, `annotation_origin` entweder `human-observation` (echte, lokal zur Review autorisierte Quelle) oder `synthetic-fixture`. Die Erklärung ist kein Beweis der Einwilligung oder menschlicher Unabhängigkeit. Für jeden Kandidaten eine explizite Entscheidung: `VISIBLE_CONTACT` (1–3 eindeutige Originalpixel-Kontaktkoordinaten), `NO_NEW_CONTACT`, `OCCLUDED_CONTACT`, `OUTSIDE_FRAME`, `MISS`, `BOUNCE`, `REMOVAL` oder `UNASSESSABLE` (jeweils leere Punktliste). `review_ms` deklarierte Dauer in Millisekunden. Keine geratenen Kontaktpunkte. Keine automatische Umdeutung von UNASSESSABLE zu negativ. Die Vorlage enthält keine Ring-/Sektorwerte; die Geometrie-/Score-Verträge bleiben ausstehend.

```
python -B tools/video_label_review.py append --directory .local-tools/video-review/labels --plan-sha256 <plan> --parent-sha256 NONE --submission .local-tools/video-review/submission.json --submission-sha256 <submission>
python -B tools/video_label_review.py verify --directory .local-tools/video-review/labels --plan-sha256 <plan> --head-sha256 <head>
```

Für jede Korrektur vollständige neue Vorlage/Revision mit `parent_sha256` gleich dem zuvor separat gesicherten Head. Derselbe Head wird `--parent-sha256` übergeben. Veralteter Head sperrt den Schreibvorgang. Frühere Revisionen werden nicht überschrieben. Verifikation prüft die vollständige Kette und extern angegebenen Head. Ohne externen vertrauenswürdigen Head ist eine abgeschnittene Kette nicht sicher erkennbar. Atomare Veröffentlichung einer Revision unter kooperativem lokalen Lock, kein Nachweis physischer Stromausfalldauerhaftigkeit, keine Absicherung gegen bösartige parallele Dateisystemänderungen. Maximal 64 Revisionen pro Plan.

## Split-Freeze (Review-Inventar, kein Trainingsdatensatz)

```
{"schema":1,"kind":"video-review-split-plan","reviews":[{"directory":".local-tools/video-review/labels","plan_sha256":"<plan>","head_sha256":"<head>","split":"train"}]}
```

```
python -B tools/video_label_review.py freeze --manifest .local-tools/video-review/splits.json --manifest-sha256 <split-plan> --output .local-tools/video-review/frozen.json
```

Prüft vollständige Revisionen, doppelte Pläne, Herkunfts-, Session-, Raum-, Board-, Geräte-Gruppen und exakte Bildhashes über `train`, `validation`, `calibration`, `blind`. Synthetik nur in `train`; trotzdem bleibt **training_permitted=false**. Gruppennamen sind deklarativ, keine technische Prüfung ihrer realen Identität. Nahe Duplikate, ursprüngliche Videoabstammung über verschiedene Teilclips, Wurf-/Turn-ID, vollständige Transform-/Kalibrierkette, echte Consent- und Lizenzprüfung, sichere Blindverwaltung und unabhängige Label-Erhebung fehlen. Ein Kandidatenreview ist nicht automatisch eine echte Wurfstichprobe. Der Freeze schreibt nur einen neuen Bericht; vorhandene Berichte bleiben unverändert. Keine Trainingsdaten werden exportiert.

## Grenzen

Pilotgrenzen von R07, lokale vertrauenswürdige Daten, keine Netzanforderung. R08-Tests verwenden synthetische Fixtures; ein echter FFmpeg-Rundlauf verwendet ein künstliches 32x32-Video. Simulierte Owner-Deklarationen in Negativtests stellen keine echte Einwilligung dar. Kein Training und keine Modellgewichte importiert. Kein Android-/Windows-Gerätetest. Die D06-GUI, unabhängige echte Labels und M00 bleiben offen; kein Release-Gate-Fortschritt.
