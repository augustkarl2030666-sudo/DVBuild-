# ADR 005: Gemeinsamer ViewPort und kopierte Preview-Abbildung

Entscheidungsdatum 2026-11-22. Weiterführung von ADR 004, unveränderter Produktvertrag. Diese Stufe bereitet ein späteres geometrisch geprüftes Raster vor; sie erkennt oder wertet keine Scheibe und keinen Dart.

## Fehlende Verbindung und Entscheidung

Der bisherige FrameContract kennt den Analyse-Crop, aber keine Zuordnung seiner Pixel zur Vorschau. Kamera-UseCases sind unabhängig gebunden. Ein Bufferpunkt darf deshalb nicht durch bloßes Strecken auf die Viewgröße zu einem Overlaypunkt werden: Rotation, Crop und FIT_CENTER-Letterboxing würden falsch behandelt.

Preview und ImageAnalysis werden als eine UseCaseGroup mit dem tatsächlich gemessenen PreviewView-ViewPort gebunden. Erst Attach/Layout und eine gültige Größe erlauben die Bindung. CameraX erhält für beide UseCases dieselbe Display-Targetrotation. Die Vorschau nutzt weiterhin FIT_CENTER; COMPATIBLE liefert eine einheitliche TextureView-Darstellung. Geänderte Viewgröße/Layout-Richtung oder Displayrotation invalidieren die alte Bindung/Generation, bevor eine neue Abbildung veröffentlicht wird.

Für jeden analysierten Frame wird dessen Sensor→Buffer-Matrix kopiert, bevor ImageProxy geschlossen wird. Auf Main wird die aktuelle Sensor→View-Matrix gelesen. Die Abbildung ist mathematisch:

Analyse→View = Sensor→View × inverse(Sensor→Analysebuffer).

Rotation und Crop werden dabei nicht ein zweites Mal manuell angewandt. PreviewProjection hält eigene unveränderliche Matrixwerte, Crop, Viewgröße und Generation. Ungültige/singuläre Matrizen, fremde Generationen, Punkte außerhalb Crop/View und inverse Punkte in Letterbox-Bereichen liefern kein Ergebnis. Nicht verfügbare CameraX-Transformationen bleiben explizit unbekannt (null); sie werden nicht durch eine erfundene Identity oder Streckung ersetzt. Vorschau-/Statusbetrieb allein darf weiterlaufen.

Diese Pixelabbildung enthält keine Board-Homographie, keine Objektivkorrektur und keine physisch bildsynchrone Zoom-/Kalibrierungsbestätigung. Bei unbekannten Transformationen oder neuer Generation kann ein späterer Detector keine alte Overlay-Abbildung weiterverwenden. Kamera bleibt ohne Verbindung zu einem Score-Commit. Es werden weiterhin keine realen Kameraaufnahmen automatisch gespeichert.

## Geprüfte Primärquellen und Alternativen

- [CameraX PreviewView](https://developer.android.com/reference/androidx/camera/view/PreviewView): ViewPort hängt von gemessener Größe, Richtung, Skalierung und Displayrotation ab. Sensor→View ist auf Main abzufragen und vor Bereitschaft null. Der aktuelle Wert ist für eine Koordinatentransformation maßgeblich. Benutzerdefinierte View-Transformationen sind darin nicht enthalten; solche setzt NEO nicht.
- [CameraX ImageInfo](https://developer.android.com/reference/androidx/camera/core/ImageInfo): Sensor→Buffer beschreibt das konkrete ImageProxy-Koordinatensystem. Der Adapter kopiert die Matrix innerhalb der gültigen Frame-Lebensdauer. Die Matrixkomposition wird mit eigenen unabhängigen Testwerten geprüft; Beispielcode wird nicht blind übernommen.
- [ViewPort](https://developer.android.com/reference/androidx/camera/core/ViewPort): gemeinsame UseCaseGroup liefert Cropbereiche desselben Sensorbereichs. FIT_CENTER allein ist kein Ersatz für diese Bindung.
- [CoordinateTransform](https://developer.android.com/reference/androidx/camera/view/transform/CoordinateTransform) und [ImageProxyTransformFactory](https://developer.android.com/reference/androidx/camera/view/transform/ImageProxyTransformFactory) sind Alternativen. Factory-Schalter ändern das Koordinatensystem abhängig davon, ob ein Detector den Crop/Rotation bereits angewendet hat. Der aktuelle Vertrag verwendet ausdrücklich rohe Bufferkoordinaten; die direkte Sensor-Matrixkomposition vermeidet eine weitere Crop-Ursprung-/Rotationskonvention.

Die APIs wurden im vorhandenen CameraX-1.6.2-AAR per JDK-javap geprüft; kein Upgrade und keine neue Abhängigkeit/Installation. Implementierung und Matrixarithmetik sind eigener Code, keine Drittcodeübernahme.

## Abnahmestufen und Grenzen

Test zuerst: neue JVM-Vertragsfälle sollen vor Vorhandensein der API kompilierend noch nicht ausführbar sein; der fehlende Vertrag wird als Testkompilierungsfehler protokolliert, nicht als Laufzeitmessung. Danach synthetische unabhängige Matrizen: nichtnulliger Crop, 90°-Rotation, gleichmäßige Skalierung mit Letterbox, inverse Abbildung, Spiegelung, Aliasing, ungültige Geometrie und Generation. Android: tatsächlicher virtueller Frame, zentrierte gleichmäßig skalierte Crop-Abbildung, inverse Konsistenz, Rebind und Größenänderung mit neuer Generation. Alte UI-/Journaltests bleiben bestehen.

Diese Stufen belegen Software-Koordinaten und Lebenszyklus unter den getesteten Bedingungen. Physische Pixel-/Overlay-Ausrichtung mit bekannten Mustern, Rotation/Zoom auf mehreren Kameras, Fokus/Torch, Linsenmodell und echte Scheibenlandmarken bleiben G09/G12-Arbeit. Keine Aussage über reale Erkennungsgenauigkeit, Hitze oder autonomes Scoring. Rohbelege und konkrete Ausgaben gehören in den zugehörigen Zyklusbericht, Release ROT.
