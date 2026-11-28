# Recovery R07 – lokale Videokandidaten (D03a Teilnachweis)

Erweitert die vorhandene Review-Kette, ohne das Verbot der Trainingsnutzung alter Diagnoseaufnahmen zu ändern. Keine automatische Wertung. Keine Android-Dateien oder Versionslocks geändert.

## Pilot-CLI
In einer isolierten Projektkopie eine **explizit zur lokalen Review autorisierte** Videoaufnahme unter `.local-tools/video-review/` bereitstellen; Pfade relativ zum Projekt, keine Links/Junctions. Der Zielordner darf nicht existieren, sein Elternordner muss existieren. Metadaten (pseudonyme Gruppennamen, keine Personenidentitäten):

```json
{"source_kind":"owner-authorized-review","local_review_authorized":true,"session_id":"s01","room_id":"r01","board_id":"b01","device_id":"d01","pose_id":"p01","light_id":"l01"}
```

`local_review_authorized` ist eine Erklärung, keine technische Einwilligungsprüfung. `synthetic-test` ist für synthetische Fixtures reserviert. Datei-Hash unabhängig berechnen (PowerShell `Get-FileHash -Algorithm SHA256`); Hex in Kleinbuchstaben übergeben.

```
python -B tools/video_slice.py --source .local-tools/video-review/clip.mkv --source-sha256 <sha256> --metadata .local-tools/video-review/meta.json --output .local-tools/video-review/result --dry-run
```

Ohne `--dry-run` werden FFprobe-Präsentationszeitpunkte und dekodierte Graubilder in Originalauflösung ohne Rotation genutzt. Kandidaten sind stabile optische Änderungen. Ausgabe enthält PTS in Mikrosekunden, Quellhash, Parameter, FFmpeg/ffprobe-Version und Binärhash, ausgewählte PGM-Dateien und deren Hashes. PGM ist eine verlustfreie Speicherung der **dekodierten Luma**, keine ursprüngliche Farbaufnahme. Rohvideo bleibt unverändert. Entnahme und Schatten können Kandidaten sein, verdeckte/unsichtbare Würfe können fehlen. Globale Änderungen, Zeitlücken und instabiles Ende werden als ungewiss markiert; keine echte Handklassifikation. Die Funktion `compare_events` vergleicht Kandidaten mit einer separat gelieferten, streng sortierten Referenzzeitliste mittels vorab gewählter Toleranz und eindeutiger Zuordnung; die Referenz ist nicht automatisch unabhängig.

Pilotlimits: 600 Frames, 30 s PTS-Spanne, maximal 1920x1080 Pixel, 128 MiB Datei und dekodierte Luma, 30 s Probe-/45 s Dekodierzeit. Lange Aufnahmen noch nicht automatisch in Teilclips überführen; kein Training oder Auto-Label. FFmpeg/ffprobe müssen lokal installiert sein, keine automatischen Downloads. Native Windows-Abnahme und Pinning der Tooldistribution ausstehend; Linux-Test nutzt vorhandene FFmpeg 7.1.5 und NumPy. Lokale Toolhashes sind kein offizieller Signaturnachweis. Kein OS-Sandbox-/vollständiger Ressourcenbeweis; nur vertrauenswürdige lokale Medien, kein automatischer Netzwerkzugriff beabsichtigt. Split-/Trainingsvertrag für neue Videos, Kalibrierung, vollständige Transformkette, unabhängige Ereignislabels und echter Pilot fehlen. PTS-Zuordnung setzt gleiche Darstellungsreihenfolge von FFprobe/FFmpeg voraus; unterschiedliche Decoder, beschädigte Dateien und VFR auf Windows noch nicht separat abgenommen.

## Getrenntes Referenzprotokoll (R07-Erweiterung)

Eine unabhängige Person protokolliert die gesamte Zeitspanne vor Einsicht in die Kandidaten. Format:

```json
{"schema":1,"kind":"video-independent-event-reference","source_sha256":"<Video-SHA256>","annotation_origin":"human-observation","reviewer_id":"review01","start_pts_us":0,"end_pts_us":700000,"coverage_complete":true,"events":[{"event_id":"e01","pts_us":300000,"state":"CONTACT"}]}
```

Zulässige Zustände: `CONTACT`, `MISS_OR_BOUNCE`, `REMOVAL`, `UNKNOWN`. Für synthetische Videos ausschließlich `synthetic-fixture` als Herkunft. Start und Ende entsprechen erster/letzter PTS des Videos, keine nachträgliche Auswahl günstiger Zeitbereiche. Ereignisse müssen strikt zeitlich sortiert sein und IDs eindeutig sein. Leere Liste ist eine deklarierte vollständig überprüfte Negativsequenz. Gleichzeitige Ereignisse mit identischer PTS werden noch nicht unterstützt. SHA-256 des Referenzprotokolls separat vor Auswertung sichern; eine Erklärung zur Unabhängigkeit ist kein Nachweis tatsächlich unabhängiger menschlicher Arbeit.

```
python -B tools/video_slice.py evaluate --source .local-tools/video-review/clip.mkv --manifest .local-tools/video-review/result/manifest.json --manifest-sha256 <hash> --reference .local-tools/video-review/reference.json --reference-sha256 <hash> --tolerance-us 100000 --output .local-tools/video-review/timing-report.json
```

Der Toleranzwert ist nur ein CLI-Beispiel; vor dem Versuch festlegen, nicht nachträglich optimieren. Der Bericht zählt zugeordnete, fehlende und zusätzliche optische Ereignisse und trennt Referenzzustände. Das ist kein Kontaktpunktmodell, kein Score, keine Klassifikationsgenauigkeit und kein Trainingslabel. Es bindet die extrahierten Bildbytes, das Quellvideo und die zwei Manifeste, beweist aber nicht, dass die Manifestdaten von einem vertrauenswürdigen unabhängigen Prozess erzeugt wurden.
