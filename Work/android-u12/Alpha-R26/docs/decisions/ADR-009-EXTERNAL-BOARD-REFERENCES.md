# ADR009 - Externe Fotoreferenzen von Sensorbelegen trennen

Datum: 23.11.2026. Status: lokaler Importvertrag implementiert/getestet;
reale Bilddateien, Sichtpruefung, Annotation und Detector-Auswertung offen.
Keine Aenderung des Produktvertrags. Vision ohne ARCore, 1-8 Spieler,
17 Modi und beruehrungsfreie Automatik bleiben das Gesamtziel; Release ROT.

## Anlass und Entscheidung

Der native Ringkandidat aus ADR008 ist nur an eigenen Rastern und einem
virtuellen Negativbild geprueft. Die naechste Arbeit braucht echte Bildpixel.
Das bisherige Capture-Schema verlangt ImageProxy-Buffer, Kamera-/Frame-IDs
und Geometrie. Ein Wikimedia-Foto hat diese Provenienz nicht. Statt Werte
zu erfinden oder den Capture-Validator aufzuweichen, wird ein eigener
externer Referenztyp mit Original-JPEG, erhaltenen Quellenmetadaten und
ausdruecklichen Nichtfreigaben eingefuehrt. Die App/APK bleibt unveraendert.

Der Import ist offline und laesst nur im Projekt liegende, vorher gepruefte
Bytes zu. Er prueft SHA256 und publizierten SHA1, Dimensionen, konkrete
Beschreibungsrevision, Urheber und ausgewaehlte Lizenz gegen die aufbewahrte
offizielle API-Antwort. Urheberhinweis und Quellenantwort werden ebenfalls
gebunden. Der JPEG-Parser prueft nur Header; echte Dekodierung und Erkennung
bleiben separate Nachweise. Details: `docs/BOARD_REFERENCE_FORMAT.md`.

## Gepruefte Primaerquellen und konkrete Kandidaten

Am 23.11.2026 wurden Beschreibungsseiten und die offizielle Wikimedia-API
gelesen. Alle drei Seiten behaupten Own work; diese Selbstauskunft ist keine
unabhaengige Rechtegarantie. Die publizierten Datei-SHA1, Groessen,
Dimensionen und Beschreibungsrevisionen sind in `source-review.json` und
der unveraenderten `commons-api.json` erhalten.

- [Dartboard with darts](https://commons.wikimedia.org/wiki/File:Dartboard_with_darts.jpg):
  Santeri Viinamaki (Originalcredit mit Diakritika im Rohbeleg),
  CC BY-SA 4.0, Revision1165253712, 4000x3000, 9387811Bytes.
- [Dartboard (Exeter 2016)](https://commons.wikimedia.org/wiki/File:Dartboard_(Exeter_2016).jpg):
  Jakob Gottfried, CC BY-SA 4.0, Revision1165253696,
  3113x3114, 3637629Bytes.
- [Electronic dart board](https://commons.wikimedia.org/wiki/File:Electronic_dart_board.jpg):
  Krzysztof Szymanski (Originalcredit mit Diakritika im Rohbeleg),
  ausgewaehlte angebotene CC BY 2.5, Revision1246092143,
  2816x2112, 1209459Bytes. Ein elektronisches Board wird dadurch nicht zum
  bestaetigten Steeldart-/Standardprofil.

Die Original-Lizenzen wurden beim Herausgeber geprueft:
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) und
[CC BY 2.5](https://creativecommons.org/licenses/by/2.5/). Beide erfordern
passende Attribution; Bearbeitungen und Weitergabe muessen die jeweiligen
Bedingungen erfuellen, bei BY-SA auch ShareAlike. Kein Foto wurde in App-
Assets kopiert, keine Foto-/Modell-/Trainingsrechte pauschal freigegeben.
Ein Bildlizenzhinweis legt nicht automatisch die Lizenz des gesamten
Softwareprojekts oder kuenftiger Modelle fest. Gesamt-SBOM/Lizenzgate offen.

## Tatsaechlicher Netzstatus und offene Schritte

Der erste Originalabruf des elektronischen Boards lieferte HTTP429 vom
offiziellen Wikimedia-Bildserver. Es wurde keine Datei importiert, kein
Photo-SHA256 erfunden und keine Personenfreiheit bestaetigt. Die zwei
weiteren Originale wurden nach dieser Drosselung nicht einfach angefordert.
Keine alternative Domain, Proxy-/Tool-Umgehung oder kostenpflichtige Quelle.
`source-review.json` bleibt ausdruecklich PENDING/NOT_DOWNLOADED; kein
freigegebener Katalog ist vorhanden. Ein spaeterer, begrenzter regulaerer
Retry darf erst nach angemessener Wartezeit erfolgen und muss seine
Retry-After-Angabe respektieren; bei erneuter429 abbrechen/protokollieren.

Ergaenzung07:07:45 CET: ein begrenzter Retry an exakt derselben offiziellen
Original-URL nach497Sekunden seit der ersten Fehlerdokumentation lieferte
erneut429, diesmal mit `Retry-After: 120`. Dieser Zyklus beendet die
Originalabrufe; die weiteren zwei Dateien wurden weiterhin nicht angefragt.
Rohstatus in `download-retry.json`;0 Bilddateien/0 Sichtpruefungen/0 Imports.

Nach erfolgreichem offiziellen Download: publizierten Hash vergleichen,
SHA256 pinnen, die tatsaechlichen Bytes auf Personen pruefen, Katalog
veroeffentlichen, importieren und mit unabhaengigem Validator lesen.
Danach Decoder-/Native-Detector-Adapter und ehrlich benannte unreviewte
Referenzannotation; nicht als aktuellen CameraX-/Hardware-/Blindtest
ausgeben. Orientierung/Profil/Kalibrierung bleiben nachfolgende Gates.

## Nachweise und Grenzen

17 neue synthetische Vertragsfaelle plus bisherige28 =45 Python-Tests PASS.
Fail-first belegt zuerst die fehlende API. Ein spaeterer NameError durch
falsch eingeordnete zwei Testzeilen wurde im Testcode repariert; der
fehlgeschlagene45er-Lauf bleibt erhalten. Keine Produktschwelle gesenkt.
Im Abschlussreview wurde der Junction-Schutz auf die bereits in Python3.11
verfuegbaren lstat-/st_file_attributes-Reparseflags umgestellt, damit der
neue Import kein Path.is_junction aus Python3.12 voraussetzt. Primaerquelle:
https://docs.python.org/3.11/library/stat.html#stat.FILE_ATTRIBUTE_REPARSE_POINT .
Eine echte projektlokale NTFS-Junction wurde zusaetzlich im Test erstellt,
abgewiesen und als Verknuepfung entfernt; der Ziel-Sentinel blieb erhalten.
Final daher18 neue/46 gesamte Python-Tests PASS,0 Fehler/Failures/Skipped
unter dem vorhandenen Python3.15.2. Kein echter Python3.11-Lauf behauptet.
CLI-Import/Readback mit synthetischem Header, Kollisionsschutz mit
bytegenauem Bestand und Ablehnung durch den unveraenderten Capture-
Validator sind separat belegt. Das ist weder Bilddekodierung noch
Erkennungsvalidierung. Aktuelle Android-/JVM-Belege stammen weiterhin
aus dem unveraenderten Build004311 (55JVM/36Android); kein Rebuild noetig.

Rollback: Neues Referenzwerkzeug nicht verwenden; bisheriger Capture-/
Replay-/CameraX-Pfad und alle Nutzerdaten bleiben unabhaengig davon.
