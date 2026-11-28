# R14/R15 – Offline-Modellinventar und Review-Leakage-Audit

Basis: R13-Gesamtstand, vollständiges SHA256SUMS-Manifest und Masterloop V5.0 D01/D02. Nur additive Host-Werkzeuge und Tests. Keine Änderungen an App, Engine, Android-Versionslocks oder bestehenden Tests. Keine neuen Abhängigkeiten oder kostenpflichtigen Dienste.

## R14: Modellartefakte vor jeder Ausführung inventarisieren

`tools/model_intake.py` verarbeitet ein lokal bereitgestelltes, extern SHA-256-gepinntes JSON-Dokument:

- `schema`: 1; `kind`: `offline-model-candidate`; `candidate_id`: lokale ID.
- `sources`: `model`, `code`, `dataset`, jeweils `{url, revision}`; HTTPS ohne Anmeldeinformationen, genau 40 hexadezimale Zeichen als deklarierter Git-Commit (kein `main`).
- `licenses`: separate deklarierte Lizenzkennungen für `model`, `code`, `dataset`.
- `artifacts`: je `{role, path, sha256, bytes}`; Rollen: `weights`, `model-card`, `model-license`, `code-license`, `dataset-card`, `dataset-license`, `preprocessing`. Alle sieben Rollen erforderlich, 7–32 Dateien, insgesamt höchstens 512 MiB. Lokale relative Pfade ohne Links/Reparse-Punkte. Gewichtsdateisuffixe `.onnx`, `.safetensors`, `.tflite`, `.pt`; Datei wird ausschließlich als Bytes gelesen, nicht als Modell oder Pickle geladen. Pfade dürfen nicht wiederholt werden.

```
python -B tools/model_intake.py --root <isolierter-eingabeordner> --manifest candidate.json --manifest-sha256 <hash> --output intake.json
```

Exit 0 besagt ausschließlich, dass die lokal deklarierten Dateien in diesem Lauf hash- und größengleich waren. Der Bericht setzt `upstream_origin_verified`, `license_compatibility_verified`, `format_validated`, `weights_loaded`, `training_permitted`, `baseline_permitted`, `release_permitted` ausdrücklich auf false. Keine behauptete Lizenzprüfung, Herkunftsauthentifizierung, Loader-Sicherheit oder Modellqualität. Ein Git-Hash in einem selbst erstellten Manifest beweist keinen Upstream-Ursprung; keine Verbindung zwischen Revisions-ID und den Bytes wird unabhängig nachgewiesen. Ein .pt-Suffix bedeutet nicht, dass eine Datei sicher deserialisierbar ist. Output existierend: kein Überschreiben. Kein OS-Sandbox- oder konkurrierender Schreibschutz zugesichert.

Öffentliches Dartscribe-Quellenregister: https://huggingface.co/geforcefan/dartscribe und https://huggingface.co/datasets/geforcefan/dartscribe ; beide URLs wurden durch Websuche gefunden. Die direkten Seitenabrufe schlugen mit Cache miss fehl. Kein Modell heruntergeladen, keine Revision oder tatsächliche Gewichtsdatei neu verifiziert. Historische Lizenzmetadaten sind kein Nachweis der Rechte an zukünftigen Artefakten. D01/M00 bleiben blockiert.

## R15: Ähnlichkeit und deklarierte Abstammung über Splitgrenzen

`tools/review_leakage_audit.py` benutzt die vorhandenen R08-Review-Verträge, Plan- und Head-Prüfsummen und Original-PGM-Blobs. Eingabe `schema:1`, `kind:review-leakage-audit`, `split_manifest` (R08-Splitplan), `split_manifest_sha256` und `lineage`: Liste `{source_sha256,parent_sha256}`; `null` für deklarierte Wurzeln. Alle im Split vorkommenden Quellen und alle deklarierten Eltern müssen vorhanden sein, Zyklen werden abgewiesen. Gemeinsamer deklarierter Vorfahr über Splitgrenzen wird gemeldet. Keine automatische Rekonstruktion der tatsächlichen Videoabstammung und keine Prüfung der Elternvideo-Bytes.

Alle Review-Revisionsköpfe müssen aktuell und eindeutig sein. Gleiche deklarierte Session-/Raum-/Board-/Geräte-ID oder identisches Quellvideo über Splitgrenzen führen zum Abbruch; synthetische Reviewdaten sind nur im Train-Split zulässig. Identische Bildhashes werden als exakte Konflikte ausgegeben. Für unterschiedliche Bildbytes: deterministisches 16×16-Raster mit Zellmittelwerten; mittlere absolute Luma-Differenz <=4 auf 0–255 als bewusst provisorischer Hinweis auf Ähnlichkeit. Keine zugesicherte Robustheit gegenüber Ausschnitt, Rotation, Linsenfehlern, starker Belichtungsänderung oder sehr kleinen Darts. Auch optisch ähnliche, aber unabhängige Bilder können markiert werden. Keine automatische Löschung, Labeländerung oder Quarantäne. Kein Treffer ist kein Beweis, dass Leakage fehlt.

```
python -B tools/review_leakage_audit.py --root <isolierter-eingabeordner> --manifest audit.json --manifest-sha256 <hash> --output leakage.json
```

Exit 0 = keine Konflikte mit diesen Prüfmethoden entdeckt; Exit 2 = Ähnlichkeits-/Exakt-/Abstammungskonflikt mit JSON-Bericht. Ungültige oder unvollständige Eingaben führen zu einem Fehler ohne neuen Bericht. Budget: bis 500 Reviews, 1200 Bild-Split-Einträge, 256 MiB zusätzlich gelesene einzigartige Bild-Split-Bytes, 300000 Vergleichspaare, 2000 deklarierte Abstammungsknoten. Diese Grenzen umfassen nicht sämtliche wiederholten Lesevorgänge der vorgeschalteten R08-Revisionprüfung. Keine Abnahme an realen Dartdaten, keine unabhängige Ground Truth, kein Trainingsdatenexport, keine automatische Trainingsfreigabe.

## Abnahme und Grenzen

Gezielte Modultests: `python -B -m unittest discover -s tools -p test_model_intake_recovery.py -v` (10) und `python -B -m unittest discover -s tools -p test_review_leakage_recovery.py -v` (12). Beide enthalten CLI-Tests mit temporären synthetischen Dateibeständen. Die Tests mit `owner-authorized-review` nutzen ausschließlich simulierte Deklarationen, keine tatsächlichen Owner-Aufnahmen. D02 Teilumfang erweitert; keine Release-Gate-Freigabe. Native Android-Abnahme, reale freigegebene Trainingsdaten, Original-TL042M und verifizierte Gewichte weiterhin fehlend. MARKET RELEASE ROT.
