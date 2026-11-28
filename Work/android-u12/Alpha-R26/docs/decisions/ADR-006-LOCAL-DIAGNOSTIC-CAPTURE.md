# ADR 006: Lokale Diagnoseaufnahme als nachvollziehbare Datenvorbereitung

Datum 2026-11-22. Vollständiges automatisches Produktziel unverändert. Dies ist ein optionaler Entwicklungspfad für spätere Annotation/Replays; keine verpflichtende manuelle Spielhandlung, kein Detector und keine Kalibrierungsfreigabe.

## Quellen-/Rechtebefund

[DeepDarts, Autoren-Repository](https://github.com/wmcnally/deep-darts) verweist für Bilder und Modelle auf IEEE Dataport. Die offizielle GitHub-API liefert aktuell license=null und für den License-Endpunkt HTTP404; der rekursive Dateibaum enthält keinen Lizenzdateinamen. Metadaten/Hashes sind unter evidence/2026-11-22/data-source-review gesichert (Tree d064a823f04476b13b036511bbf21be2d541ec68). Das belegt einen ungeklärten Nutzungsumfang, keine pauschale Rechtefreigabe. IEEE Dataport war für das Recherchewerkzeug durch robots.txt nicht zugänglich. Keine Umgehung, kein Konto und keine Daten-/Modelldownloads.

[DeepDarts, Autorenfassung](https://arxiv.org/abs/2105.09880) belegt den Forschungsansatz. Publizierte Messwerte anderer Systeme sind keine NEO-Ergebnisse; eine Paperlizenz ist kein Nachweis für Code-/Bild-/Gewichtsrechte.

[Dart Sense, Originalautor](https://github.com/bnww/dart-sense) nennt im README persönliche, nichtkommerzielle und nicht weiterverteilbare Nutzung. Die [LICENSE.md desselben Repositories](https://github.com/bnww/dart-sense/blob/main/LICENSE.md) nennt dagegen CC BY-NC 4.0 mit bedingtem Teilen und Bearbeiten. Diese widersprüchlichen Angaben klären den Nutzungsumfang der einzelnen Gewichte und Daten noch nicht. Deshalb keine Gewichte oder Code in die APK übernommen. Andere gefundene Uploader-Datensätze mit angegebenem CC-BY ersetzen noch keine Prüfung von Originalherkunft, Rechten, Annotationen und unabhängigem Split. Quellenprüfung bleibt offen; keine kostenpflichtige Cloud-Inferenz oder fremden Accounts aktivieren.

## Entscheidung und Datenvertrag

Eine ausdrücklich bestätigte Einzelaufnahme aus dem vorhandenen Vision-Pfad liefert kopierte Bildpixel und Frame-Metadaten. Die Kamera schreibt ohne diese Bestätigung keine Bilddatei. Abbrechen, fehlende Kamera, Stop/Neubindung, Kontrolltransition und Timeout dürfen keine unbeabsichtigte Aufnahme veröffentlichen. Ein bereits kopierter Frame gehört zur damaligen Generation; er wird nicht als aktuelle Kalibrierung wiederverwendet.

Der Nutzer bestätigt pro Aufnahme, nur die Scheibe ohne Personen aufzunehmen. Die App speichert ausschließlich im internen privaten Diagnoseordner. Keine Internet-/Mikrofon-/Medienberechtigung und kein Teilen/Upload. Ein begrenztes Speicherbudget verhindert unbegrenzte Sammlung; bei Erreichen wird die Aufnahme abgewiesen, keine bestehenden Dateien automatisch löschen.

PNG und versioniertes JSON werden in einem neuen temporären Verzeichnis geschrieben, mit Hash verknüpft und erst zusammen per Verzeichnis-Rename sichtbar. Bestehende Captures/Journaldaten werden nicht überschrieben. Die Speicherung läuft außerhalb Main. PNG enthält den unrotierten vollständigen CameraX-Buffer; Größe, Crop, Rotation, Zeitstempel, Frame-/Generations-ID und Steuer-Zoomzustand stehen ausdrücklich daneben. Profil bleibt UNKNOWN, Annotation UNLABELLED, Split UNASSIGNED und Trainingsfreigabe false. Keine Spielernamen oder Spiel-/Account-IDs übernehmen.

Herkunft wird als ANDROID_EMULATOR, ANDROID_DEVICE_UNVERIFIED oder SYNTHETIC_TEST gekennzeichnet. Geräteklassifikation allein ist kein physischer Testnachweis. Eine Gruppierungs-ID bleibt innerhalb der Capture-Sitzung gleich; reale Raum-/Board-Gruppen und Nutzungsrechte müssen vor Training/Evaluation separat geprüft werden. Diagnosebilder sind kein fertiger Ground-Truth-Datensatz. Emulatorbilder dürfen nie in eine reale Erkennungsquote eingehen.

## Technische Primärquellen

- [CameraX ImageProxy.toBitmap](https://developer.android.com/reference/androidx/camera/core/ImageProxy#toBitmap()): vorhandene API seit1.3 für YUV420/JPEG/RGBA, mit Fehlern für nicht unterstützte Formate. Im tatsächlich vorhandenen1.6.2-AAR per javap überprüft. Bitmap-Kopie entsteht vor ImageProxy.close; Disk-IO danach auf eigenem Worker.
- [Android app-specific storage](https://developer.android.com/training/data-storage/app-specific): interne App-Dateien benötigen keine zusätzliche Speicherberechtigung; sie sind App-Daten, keine öffentliche Medienablage. Deinstallation entfernt sie. Ein späterer Export benötigt eine eigene bewusste Aktion.

Keine neue Dependency/Installation und keine ungeprüften Gewichte. Eigener Adapter/Codec, bestehende CameraX-/Android-APIs. Test zuerst: UI-Diagnoseaktion fehlt im bisherigen Build; tatsächlicher Fail-Lauf vor Implementierung. Danach Android-Tests für Einwilligung/Abbruch, PNG/Metadaten/Hash, Emulatorherkunft, Journal-Unverändertheit, ungültige Eingaben und Schreibfehler. Rohbelege und tatsächlicher Status werden im Capture-Zyklusbericht ergänzt. Reale Aufnahmen, Annotationen, lizenzgeklärte Daten, blinde Splits und Erkennungsvalidierung bleiben offen; Release ROT.

## Lesender Austauschvalidator und aktuelle Evidenz

`python tools/validate-captures.py --input <Projektordner-mit-capture-UUID-Unterordnern> --output <neue-Evidenz.json>` prüft ausschließlich den Diagnosevertrag: exakte Schemafelder, Einwilligung, unveränderte Herkunft, unbeschrifteten Status, fehlende Trainings-/Physikfreigabe, UUIDs, UTC, Frame-/Generations-ID, Crop/Rotation/Zoom, feste Bilddatei, SHA256, Dateigröße, PNG-Header/Chunk-CRC und Dimensionen. Verknüpfte Pfade, zusätzliche/persönliche Felder, doppelte JSON-Schlüssel, unvollständige Verzeichnisse und Pfadabweichungen werden abgewiesen. Es schreibt keine Eingabedateien und überschreibt keine Belege. Der PNG-Teil ist eine Struktur-/Integritätsprüfung, kein allgemeiner Bilddecoder. Android prüft im Capture-Test zusätzlich die tatsächliche Bitmap-Dekodierung.

Schema1 liefert immer real_ground_truth_ready=false und training_permitted=false, auch bei android-device-unverified. Das Werkzeug vergibt keine Annotation, Datenrechte, Trainings-/Testsplits oder Erkennungsquote. Es ist noch keine zeitliche Replay-/Detector-Engine. Neue Abhängigkeiten sind dafür nicht nötig; Python-Standardbibliothek genügt.

Aktueller Nachweis: Build233834, 50 JVM-Tests; vollständige API36-Suite234601 mit33 Android-Tests, darunter zwei Capture-UI- und sechs Store-Fälle; sechs gesonderte synthetische Python-Vertragsprüfungen. Ein ausdrücklich bestätigtes virtuelles640x480-Bild wurde aus der eigenen AVD in den ignorierten Projektcache kopiert und vom unabhängigen Python-Validator akzeptiert. Bild-/Manifest-Hashes, Ursprung und Negativfreigaben bleiben erhalten. Siehe `evidence/2026-11-22/capture-cycle/CYCLE_REPORT.md`. Capture-Timeout/Stop-Rennen unter Last, physische Pixelkorrelation, reale Datensammlung/Annotation und Rechteklärung bleiben gesondert offen.

## Ergänzung vom 24.11.2026

Die Aufstellhilfe bietet zusätzlich eine ausdrücklich bestätigte Bildfolge. CameraX kopiert 12 unrotierte Analysebilder aus einer Kamerageneration. Zwischen zwei gespeicherten Bildern liegen nach dem Kamera-Zeitstempel 150 bis 450 Millisekunden. Ein Kamerakonfigurationswechsel, eine längere Lücke oder ein Abbruch beendet die Erfassung. Die CPU-intensive Scheibensuche pausiert während der Aufnahme und setzt danach mit der Liveanalyse fort. [CameraX-Bildanalyse](https://developer.android.com/media/camera/camerax/analyze) · [CameraX-Zeitstempel](https://developer.android.com/reference/androidx/camera/core/ImageInfo#getTimestamp())

Das Verzeichnis `sequence-UUID` erscheint erst nach vollständiger Speicherung. Sein Manifest bindet jedes bestehende Schema-1-Einzelbildmanifest an Reihenfolge, Kamera-Zeitstempel, Frame-ID und SHA-256. Bilder und Metadaten liegen im privaten App-Verzeichnis und zählen zum gemeinsamen 50-MiB-Budget. Der Python-Validator prüft beide Verzeichnisarten, vergleicht alle Hashes und identifiziert die tatsächlich gemessenen Bildabstände. Ablauf, Schreibgrenze und Datenerhalt sind im Emulator und mit synthetischen Gegenbeispielen belegt. [Android-App-Speicher](https://developer.android.com/training/data-storage/app-specific) · [Zyklusbericht](../../evidence/2026-11-24/diagnostic-sequence-cycle/CYCLE_REPORT.md)

## Lokale USB-Übernahme für den A55-Entwicklungsprüfstand

In der Aufstellhilfe **BILD → Bildfolge → Bildfolge aufnehmen** wählen. Kamera ausschließlich auf die Scheibe richten. Die Eigentümerfreigabe für das Gerät und die per Build-Receipt gebundene Debug-APK sind Voraussetzung. Auf dem Windows-Prüfstand zunächst die UUID der freigegebenen Bildfolge ermitteln und dann ausschließlich diese übernehmen. Beide Aktionen verlangen eine eigene Bestätigung.

```powershell
python -B tools/device_smoke.py --serial '<USB-Seriennummer>' --apk-sha256 '<SHA-256>' --list-sequences
python -B tools/device_smoke.py --serial '<USB-Seriennummer>' --apk-sha256 '<SHA-256>' --copy-sequence '<UUID ohne sequence->'
```

Die Übernahme ist eine lesende ADB-Aktion auf der eigenen Debug-App. Sie verwendet den bestehenden A55-Transportcheck und Androids `run-as`. Der Windows-Transfer sendet binäre Ausgaben über `exec-out`. Er prüft Größe, Herkunft, Einwilligung, PNG und die Manifest- und Bildhashes. Vollständig geprüfte Bildfolgen erscheinen in der ignorierten Projektablage `.local-tools/usb-diagnostics`. Die Quelle am Gerät bleibt erhalten. Die Diagnose enthält weiterhin unbeschriftete 12 Bilder. Die separat geführte echte Wurf- und Entnahmeannotation und die Nutzungsfreigabe sind Voraussetzung für die Pilot- und Blindabnahmen. [Android Debug Bridge](https://developer.android.com/tools/adb) · [ADB-Quellcode](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/client/commandline.cpp)
