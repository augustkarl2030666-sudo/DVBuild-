# Recovery R09–R11: gebündelter Host-Fortschritt

Basis: R08-Snapshot, SHA-256 `7dc8f6e9f1f527524d3bcf0e78b2ea79a2c240b52e42e19df23885232578674d`. Arbeitskopie, kein Original-TL042M und keine native Integration. Maßgeblich: MASTERLOOP V5.0, §§5.1, 5.3, 6.2, Aufgaben D01/D05/D07/J01.

## J01: Host-Rekonstruktion (Teilumfang)
- `tools/DurablePendingHost.kt`: eine ausstehende Anfrage je isoliertem Verzeichnis, Event-ID, Session, Vorrevision, genaue Payload und Evidenz-SHA. Begrenztes checksummiertes Binärformat, Datei-fsync, atomare Umbenennung, Verzeichnis-fsync, kooperatives OS-Lock. Erst danach Transport. Bei bestehendem Pending ausschließlich Read-only-Abfrage; kein Resubmit, kein Löschen. COMMITTED nur bei exakt passender Anfrage und höherer Revision; ABSENT, CONFLICT, UNKNOWN getrennt.
- `tools/j01_host_server.py`: separate SQLite-Referenzprozesse, CAS, UNIQUE-ID, Transaktion und unveränderter Receipt, `mode=ro` für Query. Nur Testfixture; kein Import in Android.
- `tools/RunDurablePendingHost.kt`: tatsächlicher DartsGame-Spielstand und Undo-Parität innerhalb des Hostprozesses, Payload als Host-Textfixture; keine Android-GameCodec-Serialisierung oder Wiederherstellung eines realen Spiels aus der Payload. Keine Kamerabuchung.
- `tools/run_j01_host.py`: lokaler Reproduktionsrunner (POSIX; kotlinc, Java vorausgesetzt). Der äquivalente explizite Compile-Befehl und Tests wurden ausgeführt, der Wrapper selbst nicht separat ausgeführt.
- 12 gezielte Prozessprüfungen: Hostserver-Abbruch vor/nach COMMIT, verlorene Antwort, Coordinator-Halt/echtes Kill vor Versand, Lock, doppelte/fremde ID, stale revision, beschädigtes Pending, fehlende DB, blockierter Pending-Pfad, Read-only-Reconciliation. Kein physischer Stromausfall, echtes ENOSPC, Coordinator-Abbruch nach Reply, vollständige Zustandsrekonstruktion aus persistierter Android-JSON-Payload oder Windows-Dauerhaftigkeitsnachweis. Keine TL043-Abnahme. Lokale Referenz: kotlinc 1.9.0 / JRE21, JVM-Target 17; Produktversionslocks unberührt.

## D05: Review-Priorisierung (Teilumfang)
`tools/review_priority.py` bindet R08-Splitmanifest und eingefrorene Inventarliste an SHA-256, überprüft die aktuellen Train-Revisionsköpfe und erzeugt deterministische Review-Worklists aus deklarierten schwierigen Zuständen, Mehrfachkontakten und Korrekturen. Diversität wird anhand deklarierter Gruppen bevorzugt; identische Bildpaare werden unterdrückt. Keine Validierungs-/Blind-/Kalibrierungsordner geöffnet. Keine Teacher-Inferenz, kein Training, kein Auto-Accept, keine neuen Labels, keine Nähe-Duplikat- oder unabhängig validierte Herkunftsprüfung. Die acht Tests prüfen Hauptverträge, nicht alle möglichen Diversitätsverteilungen. Manifest/Freeze müssen aus vertrauenswürdigem R08-Prozess stammen; neu gehashte selbstbehauptete Metadaten sind keine Datenrechte.

## D07: synthetischer Checkpoint-Smoke (Teilumfang)
`python tools/train_checkpoint_smoke.py` erzeugt ausschließlich 32 winzige synthetische Punktbilder; 4 Epochen CPU, Vergleich ununterbrochen vs. 2+2 Epochen in separaten Prozessen. Modell-, Optimizer-, RNG-Zustand und Loss-Verlauf exakt identisch; falscher Checkpoint-Hash abgewiesen. Checkpoint nur im temporären Fixtureverzeichnis, kein Modellprodukt im Paket. Keine reale Leistungsmetrik, echte Validierung oder Blindabnahme. Keine Annahme von GPU, kein kostenpflichtiger Compute. Dieses Experiment ist kein Transfer-Pilot, kein M00 und keine D07-Abnahme.

## D01: weiterhin blockiert
Öffentlich auffindbare Kandidaten: https://huggingface.co/geforcefan/dartscribe und https://huggingface.co/datasets/geforcefan/dartscribe (Websuchergebnisse). HF-Connector schlug fehl; die direkten Modell-/Datensatzseiten und API-Endpunkte konnten nicht abgerufen werden. Revisionsgebundene Lizenzbytes, Gewichtshash, Nutzungsrechte und konkrete Splits wurden in diesem Durchlauf nicht verifiziert. Keine Gewichte heruntergeladen, keine externen Jobs gestartet. Review-Daten aus R07/R08 sind nicht für Training freigegeben. D01, M00, tatsächliches Training, Teacher-Inferenz und unabhängige reale Abnahme bleiben gesperrt.

## Reproduktion
```bash
python tools/verify-project.py
python tools/codex_gate_check.py
python tools/run_j01_host.py
python tools/train_checkpoint_smoke.py
```
Für die vollständig ausgeführte gemeinsame Host-Suite wurde der lokal kompilierte temporäre Host-JAR über `J01_HOST_JAR` gesetzt; ohne diesen werden die zwölf JVM-Prozesstests ausdrücklich übersprungen. Rohlogs und Exit-Codes im Paket. Historische G-Gates nicht verändert, MARKET RELEASE ROT. Kein Android-Build, keine ADB-/Geräteausführung, keine Native-JSON-/SQLite-Migration, kein reales Training.
