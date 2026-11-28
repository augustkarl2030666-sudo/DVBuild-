# ADR 004: Frame-Vertrag und getrennte Statusbereiche

Entscheidungsdatum 2026-11-22. Produktvertrag unverändert. Dies ist ein vorbereitender Vision-Schritt, keine Board-/Dartspitzenerkennung oder Kalibrierungsfreigabe.

## Beobachteter Fehler

Der Berechtigungs-Negativtest des vorherigen Zyklus belegt: Der Kamerafehler überschreibt die Runden-/Dartzeile. Umgekehrt kann ein Spiel-Refresh den Kamerafehler überschreiben. Kamera und Spiel brauchen getrennte feste Textbereiche, deren Änderungen die Vorschaugeometrie nicht verschieben. Die Ausgangsbelege liegen unter `evidence/2026-11-22/camera-denied-195241-260126/`.

Der bisherige Analyzer trägt keine Frame-ID, Kamera-ID, Crop-/Rotationsbeschreibung oder Generation. Zwar wird ein veralteter Provider-Bindauftrag abgefangen, aber bereits laufende Analyse-/UI-Callbacks sind nach `stop()` nicht vollständig zugeordnet. Zoom setzt zudem den angeforderten Wert sofort als vermeintlich angewandten Zustand.

## Schrittweise Entscheidung

Ein reines JVM-Frame-Modul beschreibt Buffergröße, tatsächliches `ImageProxy.cropRect`, notwendige Rotation im Uhrzeigersinn, Kamera-ID, Kamera-Zeitstempel, fortlaufende Frame-ID und Konfigurationsgeneration. Die Transformation dieses Schrittes gilt ausschließlich vom unrotierten Buffer zum aufrechten normierten Crop. Sie ist **keine** Analyse→Preview-/Sensor-/Objektivtransformation. Außerhalb liegende/ungültige Punkte werden zurückgewiesen. Ein Metadatensatz enthält keine Pixelreferenz und bleibt nach `ImageProxy.close()` verwendbar.

Der Adapter isoliert Bind-/Stop- und Kontrolländerungen durch Generationen. Alte Analyse-/UI-Ergebnisse dürfen keine aktuelle Status-/Frameausgabe überschreiben. Zoom-/Lichtanforderungen werden asynchron bestätigt oder sichtbar als Fehler behandelt. Ein ZoomState-Wert wird ausdrücklich als CameraX-Steuerzustand bezeichnet; er ist kein zum Bild synchronisierter CaptureResult-/Optiknachweis. Übergangsphasen werden nicht als stabile Beobachtungen ausgegeben. Diese Sperren sind eine Voraussetzung für spätere Evidenzprüfung; sie geben keine automatische Buchung frei.

Die grobe Helligkeits-/Varianzprüfung verwendet nur Luma innerhalb des Frame-Crops und respektiert Zeilen-/Pixelabstände. Sie belegt weder Scheibensuche noch Fokusqualität, Bewegung oder Kalibrierung. Der frühere Unterschied zweier Bildmittelwerte wird nicht als geometrischer Bewegungsdetektor ausgegeben. Keine Bilder automatisch speichern oder übertragen; Frame-Metadaten bleiben flüchtig. Diagnoseaufnahmen realer Kameras benötigen weiterhin Zustimmung.

Die gelbe Ausrichtungshilfe bleibt ausdrücklich unkalibriert. Gemeinsamer ViewPort, tatsächliche Preview-Matrix, Linsenverzeichnung/Intrinsics und Rotation/Zoom auf physischen Geräten sind weitere G09/G12-Arbeit. Gleicher FIT_CENTER-Stil allein reicht nicht. Es wird keine fertige Overlay-Geometrie behauptet.

## Primärquellen und Versionsprüfung

- [CameraX Transform output](https://developer.android.com/media/camera/camerax/transform-output): Crop und Rotation gehören zum Buffer; PreviewView handhabt seine Darstellung. Erkannte Analysekoordinaten brauchen für die Vorschau eine eigene Transformation. Hier wird kein passendes Raster vorgetäuscht.
- [ViewPort](https://developer.android.com/reference/androidx/camera/core/ViewPort): UseCases einer Gruppe können über denselben ViewPort denselben Sensorbereich verwenden. Die aktuelle unabhängige Bindung ersetzt diesen Nachweis nicht.
- [Image analysis](https://developer.android.com/media/camera/camerax/analyze): KEEP_ONLY_LATEST verhindert endlosen Rückstau; jedes ImageProxy muss geschlossen werden. Metadaten werden kopiert, keine geschlossenen Pixelbuffer nach außen gegeben.
- [CameraControl.setZoomRatio](https://developer.android.com/reference/androidx/camera/core/CameraControl#setZoomRatio(float)): ZoomState wird sofort aktualisiert, die Kameraänderung erfolgt asynchron. Der Future bestätigt den angeforderten Zoom im Repeating-Request-Ergebnis; ein ZoomState-Snapshot allein ist kein Beleg für die Optik eines einzelnen Frames.
- [Camera2CameraInfo](https://developer.android.com/reference/androidx/camera/camera2/interop/Camera2CameraInfo): liefert die logische Kamera-ID, kann je nach interner Konfiguration wechseln; kein Beleg für eine bestimmte physische Linse. Die aktuelle Online-Dokumentation nennt eine Deprecation ab 1.7.0. Das Projekt bleibt bei gepinntem CameraX 1.6.2; die tatsächlich vorhandenen Methoden wurden im lokalen AAR per JDK `javap` überprüft. Kein unbegründetes Dependency-Upgrade.

Es werden weder Drittcode noch Modellgewichte übernommen und keine neuen Pakete installiert. Eigene Implementierung, bestehende CameraX-/Kotlin-Abhängigkeiten. Tests, rohe Fehler und konkrete Build-/Emulator-Ausgaben kommen in einen eigenen Frame-Zyklusbericht. Reale Hardware, physische Transform-/Zoom-/Fokus-/Torch-Evaluation und spätere blinde Erkennungsdaten bleiben notwendig. Release ROT.
