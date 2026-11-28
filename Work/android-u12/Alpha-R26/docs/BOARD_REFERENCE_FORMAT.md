# Externe Board-Fotoreferenzen Schemata1/2

Dies ist ein lokales Entwicklungsformat fuer unveraenderte externe JPEGs. Eine
Referenz ist keine CameraX-Diagnoseaufnahme. Der bestehende Capture-/Replay-
Vertrag bleibt unveraendert und nimmt diese Referenzen absichtlich nicht an.
Es gibt keine Trainings-, Kalibrierungs-, Scoring- oder Releasefreigabe.

## Vorbedingungen und Herkunft

`tools/board_references.py` besitzt keinen Netzwerkzugriff. Vor einem Import
muessen offizielle Originalbytes heruntergeladen und ihre Herkunft geprueft
werden. Der Katalog verbindet einen konkreten Wikimedia-Dateinamen, die
Beschreibungsrevision, Urheber, ausgewaehlte Lizenz, Original-URL, von Wikimedia
publizierten SHA1 und einen lokal gepinnten SHA256. Die SHA256-Pruefung findet
vor dem JPEG-Headerlesen statt. SHA1 ist nur der zusaetzliche Vergleich mit dem
publizierten Herkunftsnachweis; er ersetzt nicht den SHA256-Lock.

Ein Katalog enthaelt ausschliesslich `schema=1`,
`kind=board-reference-catalog`, `source_evidence_file=source-evidence.json`,
`source_evidence_sha256` und `sources`. `source-evidence.json` ist die erhaltene
offizielle imageinfo-/Revision-API-Antwort. Jede Quelle hat exakt die Felder
`id`, `title`, `page_url`, `page_revision_id`, `author`, `license_id`,
`license_url`, `download_url`, `published_sha1`, `sha256`, `bytes`, `width`,
`height`, `visual_review`. Quelle, Revision, Dimensionen, publizierter Hash,
Urheber, Own-work-Angabe und Lizenz werden gegen diese Antwort abgeglichen.
In Schema1 sind die erlaubten Lizenzen explizit CC-BY-SA-4.0 und CC-BY-2.5. Ein anderer
Lizenztext oder eine fremde Download-Domain wird nicht automatisch akzeptiert.

`visual_review=AGENT_PERSON_FREE_OBSERVED` darf erst nach Sichtpruefung der
tatsaechlichen, SHA-gepinnten Datei gesetzt werden. Es benennt eine
unabhaengig noch nicht nachgepruefte Agentenbeobachtung, keine menschliche
Abnahme oder automatisch bewiesene Personenfreiheit. Fuer noch nicht
heruntergeladene/gesichtete Dateien darf kein freigegebener Katalog entstehen.
Ein editierter Katalog oder eine selbst erzeugte API-Antwort ist fuer sich
kein kryptografischer Nachweis von Urheberschaft oder Lizenzrechten; der
Nachweis bleibt an den dokumentierten Quellenreview gebunden.

## Vollstaendiger Import

Ein neues Referenzverzeichnis enthaelt genau vier Dateien:

- `original.jpg`: unveraenderte Originalbytes, keine Crops/Rotation/Skalierung.
- `source-evidence.json`: erhaltene, SHA-gebundene Herkunftsantwort.
- `ATTRIBUTION.md`: deterministischer Urheber-, Quellen-, Revisions-, Lizenz-
  und Unveraendert-Hinweis. Spaetere Bearbeitungen brauchen eigene Angaben
  und die jeweils erforderliche Lizenz; kein Endorsement behaupten.
- `manifest.json`: zuletzt geschriebener Veroeffentlichungsmarker mit UUID,
  Importzeit in UTC, Quelle und den Hash-/Groessenbindungen dieser Dateien.

Bestehende Ziele werden vor jeder Veroeffentlichung abgewiesen. Neue Dateien
werden exklusiv angelegt; alte Daten werden weder ueberschrieben noch
geloescht. Ein unterbrochener Import darf als unvollstaendiges neues
Verzeichnis zur Diagnose bestehen bleiben und wird vom Validator abgewiesen.
Symlinks/Junctions und Pfade ausserhalb dieses Projekts werden zurueckgewiesen.

Der Manifesttyp lautet `external-board-reference`, Herkunft
`external-reference-photo`, Pixelraum `jpeg-storage-edge-unrotated` und
Transformation `none-original-jpeg`. Koordinaten beziehen sich auf die
gespeicherte JPEG-Rasterorientierung, nicht eine EXIF-korrigierte Anzeige.
Es werden keine Kamera-ID, Sensorzeit, Frame-/Generation-ID, Intrinsics,
Zoomwerte oder CameraX-Transforms erfunden. Die Dimensionen werden mit den
JPEG-Markern abgeglichen. **Der Parser decodiert keine Pixel/Entropiedaten:**
`header_integrity=PASS` und `image_decode_verified=false` sind getrennte
Aussagen. Ein echter Decoder-/Detector-Lauf muss spaeter separat belegt werden.

`annotation_status=UNLABELLED`, `training_permitted=false` und
`physical_validation_proof=false` sind unveraenderliche Formatgrenzen.
Ein erfolgreicher Import erzeugt weder Landmarken noch Boardprofil oder
Erkennungsquote. Fuer spaetere Agentenlabels muss ein expliziter, ehrlich
benannter Annotations-/Replay-Vertrag ergaenzt werden; nicht als menschlich
gepruefte Annotation oder als Sensor-Capture umetikettieren. Die ausgewaehlten
Fotos sind bereits bekannte Entwicklungsreferenzen und kein unberuehrter
Blinddatensatz. Unbekannte Raum-/Kamera-/Board-Gruppen nicht als unabhaengig
ueber Trainings-/Testpartitionen verteilen.

## Befehle nach erfuellten Vorbedingungen

Nach Quellenreview/Sichtpruefung einen Katalog samt source-evidence.json im
ignorierten Projektcache ablegen. Beispiel mit dann tatsaechlich vorhandenen
Dateien (fuer die gedrosselten Wikimedia-Originale ist weiterhin kein realer
Schema1-Katalog freigegeben; die neue Flickr-Referenz verwendet Schema2):

```powershell
python tools/board_references.py import --catalog .local-tools/board-photo-references-20261123/reviewed/catalog.json --source-id commons-darts-2016 --image .local-tools/board-photo-references-20261123/commons-darts-2016/original.jpg --output .local-tools/board-photo-references-20261123/imported/commons-darts-2016
python tools/board_references.py validate --input .local-tools/board-photo-references-20261123/imported/commons-darts-2016
python -m unittest discover -s tools -p test_*.py -v
```

Die 18 neuen Vertragsfaelle verwenden eigene synthetische JPEG-Header und
kuenstliche Herkunftsantworten. Das ist kein Import-/Dekodierbeweis fuer ein
reales Foto. Der separate CLI-Beleg ist ebenfalls ausdruecklich synthetisch.
Aktueller Netz-/Quellenstand: `evidence/2026-11-23/board-reference-cycle/`.

## Schema2: explizite Flickr-Publikation statt Wikimedia-Original

Eine neue unabhaengige Autorenquelle ist hinzugekommen. Schema2 erlaubt
ausschliesslich `publisher=flickr-oembed`, `rendition=provider-published-jpeg`
und die explizit gepruefte CC-BY-2.0-Lizenz. Die Quellenfelder sind exakt
`id title page_url author license_id license_url download_url sha256 bytes
width height visual_review publisher photo_id rendition`. Commons-Revisions-
IDs oder ein vom Anbieter nicht gelieferter SHA1 werden nicht erfunden.
Der lokale SHA256 bindet die erhaltenen Bytes vor jedem Headerlesen.

`source-evidence.json` ist die unveraenderte offizielle Flickr-oEmbed-Antwort.
Provider, Foto-ID in Seite/CDN-Pfad, Titel, Autor, Lizenz, Abmessungen und
Download-URL muessen uebereinstimmen. Im JSON enthaltenes Embed-HTML bleibt
uninterpretierte Metadaten; es wird weder gerendert noch ausgefuehrt.
Schema1 akzeptiert keine Schema2-Quelle als stillen Fallback. Alle bisherigen
Grenzen (keine CameraX-/Trainings-/Hardwarefreigabe, keine Ueberschreibung,
Projektpfade, ungepruefte Annotation) bleiben bestehen.

Das JPEG ist eine vom Anbieter publizierte Bildgroesse. `original.jpg`
bezeichnet die bei uns unveraendert erhaltenen Downloadbytes, nicht eine
Kameraoriginaldatei. Deshalb steht im Manifest Schema2 explizit
`pixel_transform=none-published-rendition-jpeg`, einschliesslich entsprechendem
Attributionshinweis. Keine EXIF-/Crop-/Rotationskorrektur wird unterstellt.

Aktuell tatsaechlich vorhanden: `app/src/androidTest/assets/reference-photos/
flickr-3202965544/`,1 personensichtgepruefte Agentenreferenz von friggy_30,
1024x972,310813Bytes. Keine menschliche Abnahme/keine Ground Truth. Alle vier
Dateien einschliesslich Lizenz/Quellenbeleg liegen bytegenau nur im Test-APK;
die Haupt-APK enthaelt das Foto nicht. Readback:

```powershell
python tools/board_references.py validate --input app/src/androidTest/assets/reference-photos/flickr-3202965544
```

Android hat dieses echte JPEG nachweislich dekodiert und mit dem gemeinsamen,
kamera-ID-freien BoardImageObservation-Pfad analysiert. Der Farbdetektor
findet auf dieser abgenutzten fast einfarbigen Scheibe keinen Kandidaten
(`NO_COLOR_PATTERN`). Kein bestandener Erkennungs-/Kalibrierungsbeleg und
keine aus1 bekannten Entwicklungsbild abgeleitete Erfolgsquote. Die acht
neuen Publisher-Vertragsfaelle sind synthetisch; gesamte Python-Suite54 PASS.
Aktuelle Belege: `evidence/2026-11-23/reference-native-cycle/`, ADR010.
