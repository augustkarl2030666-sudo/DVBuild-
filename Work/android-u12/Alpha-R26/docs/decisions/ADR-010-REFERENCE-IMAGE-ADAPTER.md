# ADR010 - Reale Referenzpixel ohne erfundene Kameraidentitaet

23.11.2026. Status: lokaler Import/Android-Dekodierung/Adapter und Regression
getestet. Reale Board-Erkennung auf dem neuen Foto nicht erfolgreich.
Keine Produktvereinfachung; No-touch,1-8 Spieler,17 Modi, Vision ohne ARCore
und optional echter ARCore bleiben verbindlich. Release ROT.

## Quelle und Rechte

Die alten Wikimedia-Originale bleiben gedrosselt: erneuter regulaerer Abruf
nach5654Sekunden seit dem vorigen Versuch lieferte429/Retry-After120; keine
weiteren Abrufe dieser Dateien. Statt Proxy/Umgehung wurde eine andere,
unabhaengige Fotografie mit eigener Autorenquelle recherchiert.

- Titel: dartboard. Urheber: friggy_30.
- Primaerseite: https://www.flickr.com/photos/lovethedaisy/3202965544/ .
- Offizielle Primaermetadaten:
  https://www.flickr.com/services/oembed/?url=https%3A%2F%2Fwww.flickr.com%2Fphotos%2Flovethedaisy%2F3202965544%2F&format=json .
- Der Anbieter liefert dort Autor, Titel, CC BY2.0 mit Lizenz-URL, Bild-ID,
  Download-URL und1024x972. Die Antwort ist unveraendert erhalten;
  Embed-HTML/Skript wird nicht ausgefuehrt. Der Web-Textparser konnte die
  Foto-Webseite nicht rendern; die primaere API-Antwort wurde direkt gelesen.
- Primaere Lizenzbedingungen: https://creativecommons.org/licenses/by/2.0/ .
  Urheber-/Titel-/Quellen-/Lizenzhinweis und Kennzeichnung der publizierten
  Bildgroesse werden mitgefuehrt. Keine Unterstuetzung/Empfehlung durch
  Urheber behauptet. Gesamt-SBOM/Modell-/Releasefragen bleiben offen.
- Historische Bestaetigung, nicht Ersatz der aktuellen Primaerantwort:
  https://commons.wikimedia.org/wiki/File:Dartboard_(3202965544).jpg nennt
  dieselbe Flickr-ID/CC BY2.0 und historischen Lizenzreview.

Die ueber die vom Anbieter gelieferte offizielle CDN-URL geladenen310813Bytes
haben SHA256 e8f542abd8801f527346d8cb83aea1157f457b26fb8205ee7fa0dc725c22e4ef.
Das ist eine publizierte1024er-Bildgroesse, kein Kameraoriginal. Das Modell
erfindet keinen publizierten Hash, keine Sensor-/Frame-/Zeitwerte. Die Datei
wurde nach Hashpruefung tatsaechlich betrachtet: keine Personen sichtbar,
abgenutzte fast einfarbige20-Sektor-Scheibe mit einem sichtbaren Dart.
Agentenbeobachtung, keine menschliche Annotation oder Validierungsabnahme.

## Entscheidung und Integration

Der bestehende Commons-Vertrag bleibt als Schema1 erhalten. Ein explizites
Schema2 prueft Flickr-oEmbed als eigenen Publisher. Herkunft und CDN-ID,
Lizenz/Urheber/Titel, Groesse und erhaltene Metadaten werden gebunden; weder
beliebige Hosts noch vorgeschuetzte Kameraoriginale werden erlaubt. Acht
neue synthetische Negativ-/Publisherfaelle ergaenzen die bisherige46er-Suite.
Der erste Fail-first-Lauf wies Schema2 ab. Dabei wurden18 importierte
Testklassenfaelle zusaetzlich entdeckt; der Fixture-Import wurde auf ein
Modul umgestellt, sodass im finalen Lauf keine Doppelzaehlung entsteht.

Eine rechtlich dokumentierte, personensichtgepruefte oeffentliche
Fotoreferenz wird bewusst als Testasset versioniert. Die vier Dateien
liegen nur im Test-APK und sind gegen Zeilenendenkonvertierung geschuetzt;
ZIP-Bytevergleich belegt identischen Inhalt und Abwesenheit im Haupt-APK.
Keine privaten Nutzerbilder, Trainingsdatenfreigabe oder automatische
Fotoaufnahme wurde hinzugefuegt. Attribute und Lizenz bleiben am Bild.

BoardCandidateDetector besitzt nun einen pixelgeometrischen Eingang,
`detect(bitmap, FrameGeometry) -> BoardImageObservation`. Der bestehende
Liveeingang `detect(bitmap, FramePacket) -> BoardObservation` bindet genau
diese Ausgabe an den echten Frame. Crop-/Zustands-/Anzahlpruefungen liegen
gemeinsam im neuen Bildmodell; Listen sind weiterhin kopiert. Der
Referenzpfad erzeugt keinen FramePacket. Der Livepfad bewahrt die originale
Frame-Instanz/Generation. Algorithmus, Farbschwellen und Kalibrierungs-/
Scoringsperren sind unveraendert. Vier neue JVM-Faelle und ein nativer
Adaptervergleich an positivem eigenem Raster pruefen diese Kopplung.

## Tatsaechlicher Erkenntnisgewinn

59 JVM/38 Android/54 Python PASS, aktuelle APK a9fbc3ac... (vollstaendiger
Hash und Rohbelege im Zyklusbericht). Android38 umfasst JPEG-Dekodierung,
Original-/Manifest-/Quellen-/Attributionshash und den Adaptervergleich;
es ist keine Erkennungsquote. JNI-Engine war nachweislich verfuegbar.

Der exportierte echte Native-Ausgang fuer das Foto ist NO_COLOR_PATTERN,
0 Kandidaten/0 Landmarken/keine Kalibrierung. Das bestaetigt eine konkrete
Grenze des bisherigen Farbringansatzes. Ein sicheres Nichtbuchen ersetzt
keine universelle Board-Erkennung: farbunabhaengige Strukturmerkmale und
weitere echte unabhaengige Referenzen sind noetig. Nicht einfach Schwellen
senken oder das Foto zum akzeptierten Blindtest/Trainingsbeweis umetikettieren.
Eine einzelne gemessene Emulatorlaufzeit ist kein P95-/Hardwarebenchmark.

Die erste Testkompilierung scheiterte erwartungsgemaess an der fehlenden
Bild-API. Ein vor Bootabschluss gestarteter Emulator-Aufruf wurde vom
Boot-Guard ohne Installation/Tests abgewiesen; dieselbe VM wurde bis zum
nachgewiesenen Bootabschluss weiterbeobachtet, nicht dupliziert/neugestartet.
Alle Fehler-/Wartebelege bleiben erhalten. Weitere aktuelle Hostregressionen
und Restarbeit stehen im Zyklusbericht. Physische Kamera/Darts/TTS/AR offen.
